-- ══════════════════════════════════════════════════════════════════
-- Qoshul.az — TƏMİZ TƏMƏL (2026-11-29, sıfırdan yenidənqurma)
-- Qaydalar: hər şey `public` sxemində; hər cədvəldə PK + RLS;
-- FK-lar auth.users (Supabase) + daxili cədvəllərə.
-- ══════════════════════════════════════════════════════════════════
-- Miqrasiya ledqeri (idempotent kitabça)
CREATE TABLE IF NOT EXISTS public._qoshul_migrations (
    filename text PRIMARY KEY,
    applied_at timestamptz NOT NULL DEFAULT now()
);
-- Daxili köməkçi funksiyalar (cədvəllər/trigerlər üçün)
CREATE OR REPLACE FUNCTION public.fn_ensure_profile() RETURNS trigger
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
declare
  v_meta        jsonb := coalesce(new.raw_user_meta_data, '{}'::jsonb);
  v_full_name   text  := coalesce(
                           v_meta ->> 'full_name',
                           v_meta ->> 'name'
                         );
  v_first       text;
  v_last        text;
  v_meta_full   text;
begin
  -- adın hissələri: "Ad Soyad" → first/last (tək söz → yalnız ad)
  if v_full_name is not null and btrim(v_full_name) <> '' then
    v_first := split_part(btrim(v_full_name), ' ', 1);
    v_last  := nullif(
                 btrim(substr(btrim(v_full_name), length(v_first) + 1)), '');
  end if;
  v_meta_full := coalesce(v_first, '') || ' ' || coalesce(v_last, '');

  -- (a) profil sətri yoxdursa YARAT (login-time hesab bərpası)
  insert into public.profiles (id, first_name, last_name)
  values (
    new.id,
    coalesce(v_first, ''),
    coalesce(v_last, '')
  )
  on conflict (id) do nothing;

  -- (b) profil VARDIRSA və ad hələ istifadəçi tərəfindən doldurulmayıbsa
  --     (first/last boşdur / default qalığıdır) → metadata adını yaz.
  --     Doldurulmuş ada TOXUNMUR (klient win).
  if v_first is not null or v_last is not null then
    update public.profiles
      set first_name = case when btrim(first_name) = '' then coalesce(v_first, first_name) else first_name end,
          last_name  = case when btrim(last_name)  = '' then coalesce(v_last,  last_name)  else last_name  end,
          updated_at = now()
      where id = new.id
        and (btrim(first_name) = '' or btrim(last_name) = '');
  end if;

  -- (c) bildiriş tercihləri — idempotent seed (hər login-də tamamlanır)
  insert into public.notification_settings (profile_id, notif_type)
  select new.id, t from unnest(array[
    'MATCH','MESSAGE','EVENT_JOIN','EVENT_APPROVAL','EVENT_REMINDER',
    'RESV_UPDATE','RESV_REMINDER','LEVEL_UP','COUPON_EXPIRING',
    'NEARBY_EVENT','MARKETING']) as t
  on conflict do nothing;
  return new;
end;
$$;
REVOKE ALL ON FUNCTION public.fn_ensure_profile() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_ensure_profile() TO service_role;
CREATE OR REPLACE FUNCTION public.ulid() RETURNS text
    LANGUAGE plpgsql STABLE
    SET search_path TO 'public', 'extensions'
    AS $$
declare
  ts_ms bigint; enc text; rnd text; g bytea;
  alphabet text := '0123456789ABCDEFGHJKMNPQRSTVWXYZ';
  i int;
begin
  ts_ms := (extract(epoch from clock_timestamp()) * 1000)::bigint;
  enc := '';
  for i in reverse 47..0 by 5 loop
    enc := substr(alphabet, ((ts_ms >> i) & 31)::int + 1, 1) || enc;
  end loop;                            -- 10 simvol / 48 bit
  g := gen_random_bytes(16);           -- tək çağırış: 90 → 16 bayt istehsal
  rnd := '';
  for i in 1..16 loop                  -- 16 simvol / 80 bit (əvvəl 10 idi)
    rnd := rnd || substr(alphabet, (get_byte(g, i - 1) & 31)::int + 1, 1);
  end loop;
  return enc || rnd;                   -- 26 simvol (github.com/ulid/spec)
end;
$$;
REVOKE ALL ON FUNCTION public.ulid() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.ulid() TO service_role;
CREATE OR REPLACE FUNCTION public.fn_guard_profile_columns() RETURNS trigger
    LANGUAGE plpgsql
    SET search_path TO 'public', 'extensions'
    AS $$
begin
  if current_user = 'authenticated' then
    if new.xp is distinct from old.xp
       or new.restricted_until is distinct from old.restricted_until
       or new.restriction_reason is distinct from old.restriction_reason
       or new.no_show_count is distinct from old.no_show_count
       or new.phone_verified is distinct from old.phone_verified
       or new.login_streak is distinct from old.login_streak
       or new.last_login_day is distinct from old.last_login_day
       or new.role is distinct from old.role then
      raise exception 'QORUNAN_SUTUN: bu sahələr yalnız server funksiyaları ilə dəyişir';
    end if;
  end if;
  return new;
end;
$$;
REVOKE ALL ON FUNCTION public.fn_guard_profile_columns() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_guard_profile_columns() TO service_role;
CREATE OR REPLACE FUNCTION public.fn_touch_updated_at() RETURNS trigger
    LANGUAGE plpgsql
    SET search_path TO 'public', 'extensions'
    AS $$
begin
  new.updated_at := now();
  return new;
end;
$$;
REVOKE ALL ON FUNCTION public.fn_touch_updated_at() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_touch_updated_at() TO service_role;
CREATE OR REPLACE FUNCTION public.gen_random_bytes(n integer) RETURNS bytea
    LANGUAGE sql STRICT
    SET search_path TO 'extensions'
    AS $$ select extensions.gen_random_bytes(n) $$;
REVOKE ALL ON FUNCTION public.gen_random_bytes(integer) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.gen_random_bytes(integer) TO service_role;

-- Cədvəllər (asılılıq sırası ilə — pg_dump qaydası)
CREATE TABLE public.reports (
    id text DEFAULT public.ulid() NOT NULL,
    reporter_id uuid NOT NULL,
    target_type text NOT NULL,
    target_profile_id uuid,
    target_event_id text,
    target_venue_id text,
    target_review_id text,
    reason text NOT NULL,
    note text DEFAULT ''::text NOT NULL,
    status text DEFAULT 'OPEN'::text NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT reports_status_check CHECK ((status = ANY (ARRAY['OPEN'::text, 'RESOLVED'::text, 'DISMISSED'::text]))),
    CONSTRAINT reports_target_type_check CHECK ((target_type = ANY (ARRAY['USER'::text, 'EVENT'::text, 'VENUE'::text, 'REVIEW'::text])))
);
CREATE TABLE public.blocks (
    blocker_id uuid NOT NULL,
    blocked_id uuid NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT blocks_check CHECK ((blocker_id <> blocked_id))
);
CREATE TABLE public.coupons_offers (
    id text NOT NULL,
    venue_id text NOT NULL,
    label text NOT NULL,
    percent integer DEFAULT 0 NOT NULL,
    fixed_azn integer DEFAULT 0 NOT NULL,
    min_rank_index integer DEFAULT 0 NOT NULL,
    xp_price integer DEFAULT 0 NOT NULL,
    validity_days integer DEFAULT 14 NOT NULL,
    auto_by_level boolean DEFAULT false NOT NULL,
    active boolean DEFAULT true NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT coupons_offers_fixed_azn_check CHECK ((fixed_azn >= 0)),
    CONSTRAINT coupons_offers_min_rank_index_check CHECK (((min_rank_index >= 0) AND (min_rank_index <= 5))),
    CONSTRAINT coupons_offers_percent_check CHECK (((percent >= 0) AND (percent <= 100))),
    CONSTRAINT coupons_offers_validity_days_check CHECK ((validity_days > 0))
);
CREATE TABLE public.event_participants (
    event_id text NOT NULL,
    profile_id uuid NOT NULL,
    status text DEFAULT 'JOINED'::text NOT NULL,
    joined_at timestamp with time zone DEFAULT now() NOT NULL,
    checked_in_at timestamp with time zone,
    checkin_xp_awarded boolean DEFAULT false NOT NULL,
    CONSTRAINT event_participants_status_check CHECK ((status = ANY (ARRAY['PENDING'::text, 'JOINED'::text, 'DECLINED'::text, 'LEFT'::text])))
);
CREATE TABLE public.events (
    id text DEFAULT public.ulid() NOT NULL,
    title text NOT NULL,
    category text NOT NULL,
    city text NOT NULL,
    location text DEFAULT ''::text NOT NULL,
    location_geo extensions.geography(Point,4326),
    epoch_day bigint NOT NULL,
    event_time text NOT NULL,
    event_date date NOT NULL,
    capacity integer DEFAULT 10 NOT NULL,
    description text DEFAULT ''::text NOT NULL,
    price_azn integer,
    age_limit text DEFAULT 'Hamı üçün'::text NOT NULL,
    language text DEFAULT 'Azərbaycan dili'::text NOT NULL,
    level text DEFAULT 'Hamı üçün'::text NOT NULL,
    format text DEFAULT 'Oflayn'::text NOT NULL,
    approval boolean DEFAULT false NOT NULL,
    recurring text DEFAULT 'Bir dəfəlik'::text NOT NULL,
    tags jsonb DEFAULT '[]'::jsonb NOT NULL,
    image text DEFAULT 'friends'::text NOT NULL,
    host_profile_id uuid NOT NULL,
    venue_id text,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT events_capacity_check CHECK ((capacity > 0)),
    CONSTRAINT events_format_check CHECK ((format = ANY (ARRAY['Oflayn'::text, 'Onlayn'::text])))
);
CREATE TABLE public.friendships (
    requester_id uuid NOT NULL,
    addressee_id uuid NOT NULL,
    status text DEFAULT 'PENDING'::text NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT friendships_status_check CHECK ((status = ANY (ARRAY['PENDING'::text, 'ACCEPTED'::text, 'DECLINED'::text])))
);
CREATE TABLE public.group_members (
    group_id text NOT NULL,
    profile_id uuid NOT NULL,
    role text DEFAULT 'member'::text NOT NULL,
    joined_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT group_members_role_check CHECK ((role = ANY (ARRAY['owner'::text, 'member'::text])))
);
CREATE TABLE public.groups (
    id text DEFAULT public.ulid() NOT NULL,
    username text NOT NULL,
    name text NOT NULL,
    bio text DEFAULT ''::text NOT NULL,
    city text DEFAULT ''::text NOT NULL,
    created_by uuid NOT NULL,
    member_count integer DEFAULT 1 NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT groups_bio_check CHECK ((char_length(bio) <= 500)),
    CONSTRAINT groups_name_check CHECK (((char_length(btrim(name)) >= 3) AND (char_length(btrim(name)) <= 60))),
    CONSTRAINT groups_username_format CHECK ((username ~ '^[a-z0-9][a-z0-9_]{2,29}$'::text))
);
CREATE TABLE public.matches (
    id text DEFAULT public.ulid() NOT NULL,
    a_id uuid NOT NULL,
    b_id uuid NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT matches_check CHECK ((a_id < b_id))
);
CREATE TABLE public.messages (
    id text DEFAULT public.ulid() NOT NULL,
    kind text NOT NULL,
    event_id text,
    sender_id uuid NOT NULL,
    recipient_id uuid,
    body text NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    group_id text,
    CONSTRAINT messages_body_check CHECK (((char_length(body) >= 1) AND (char_length(body) <= 2000))),
    CONSTRAINT messages_check CHECK ((((kind = 'EVENT'::text) AND (event_id IS NOT NULL)) OR ((kind = 'PERSONAL'::text) AND (recipient_id IS NOT NULL)) OR ((kind = 'GROUP'::text) AND (group_id IS NOT NULL))))
);
CREATE TABLE public.notifications (
    id text DEFAULT public.ulid() NOT NULL,
    profile_id uuid NOT NULL,
    notif_type text NOT NULL,
    title text NOT NULL,
    body text NOT NULL,
    read boolean DEFAULT false NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT notifications_notif_type_check CHECK ((notif_type = ANY (ARRAY['MATCH'::text, 'MESSAGE'::text, 'EVENT_JOIN'::text, 'EVENT_APPROVAL'::text, 'EVENT_REMINDER'::text, 'RESV_UPDATE'::text, 'RESV_REMINDER'::text, 'LEVEL_UP'::text, 'COUPON_EXPIRING'::text, 'NEARBY_EVENT'::text, 'MARKETING'::text])))
);
CREATE TABLE public.profiles (
    id uuid NOT NULL,
    role text DEFAULT 'USER'::text NOT NULL,
    first_name text,
    last_name text DEFAULT ''::text NOT NULL,
    birth_date date,
    gender text DEFAULT ''::text NOT NULL,
    bio text DEFAULT ''::text NOT NULL,
    photo_count integer DEFAULT 1 NOT NULL,
    photo_urls jsonb DEFAULT '[]'::jsonb NOT NULL,
    phone_verified boolean DEFAULT false NOT NULL,
    city text,
    status text,
    university text DEFAULT ''::text NOT NULL,
    work_field text DEFAULT ''::text NOT NULL,
    languages jsonb DEFAULT '["Azərbaycan dili"]'::jsonb NOT NULL,
    goals jsonb DEFAULT '[]'::jsonb NOT NULL,
    personality jsonb,
    availability jsonb DEFAULT '[]'::jsonb NOT NULL,
    group_size text DEFAULT 'Kiçik qrup (3–6)'::text NOT NULL,
    budget text DEFAULT '10 AZN-ə qədər'::text NOT NULL,
    map_visibility text DEFAULT 'EVERYONE'::text NOT NULL,
    show_distance boolean DEFAULT true NOT NULL,
    xp integer DEFAULT 0 NOT NULL,
    login_streak integer DEFAULT 0 NOT NULL,
    last_login_day bigint,
    restricted_until timestamp with time zone,
    restriction_reason text DEFAULT ''::text NOT NULL,
    no_show_count integer DEFAULT 0 NOT NULL,
    last_location extensions.geography(Point,4326),
    location_updated_at timestamp with time zone,
    onboarded boolean DEFAULT false NOT NULL,
    profile_completed boolean DEFAULT false NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    cover_image_key text,
    username text,
    CONSTRAINT profiles_bio_check CHECK ((char_length(bio) <= 150)),
    CONSTRAINT profiles_map_visibility_check CHECK ((map_visibility = ANY (ARRAY['EVERYONE'::text, 'FRIENDS'::text, 'OFF'::text]))),
    CONSTRAINT profiles_no_show_count_check CHECK ((no_show_count >= 0)),
    CONSTRAINT profiles_photo_count_check CHECK (((photo_count >= 0) AND (photo_count <= 6))),
    CONSTRAINT profiles_role_check CHECK ((role = ANY (ARRAY['USER'::text, 'PARTNER'::text, 'MODERATOR'::text, 'ADMIN'::text]))),
    CONSTRAINT profiles_username_format CHECK (((username IS NULL) OR (username ~ '^[a-z0-9]([a-z0-9.]{0,28}[a-z0-9])?$'::text))),
    CONSTRAINT profiles_xp_check CHECK ((xp >= 0))
);
CREATE TABLE public.reservations (
    id text DEFAULT public.ulid() NOT NULL,
    profile_id uuid NOT NULL,
    venue_id text NOT NULL,
    event_id text,
    resv_date date NOT NULL,
    resv_time text NOT NULL,
    party integer NOT NULL,
    note text DEFAULT ''::text NOT NULL,
    coupon_id text,
    status text DEFAULT 'PENDING'::text NOT NULL,
    qr_code text NOT NULL,
    share_token text,
    reminder_24h_sent_at timestamp with time zone,
    reminder_2h_sent_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    venue_name text DEFAULT ''::text,
    venue_image text DEFAULT 'friends'::text,
    CONSTRAINT reservations_party_check CHECK ((party > 0)),
    CONSTRAINT reservations_status_check CHECK ((status = ANY (ARRAY['PENDING'::text, 'CONFIRMED'::text, 'USED'::text, 'CANCELLED'::text, 'NO_SHOW'::text, 'REJECTED'::text])))
);
CREATE TABLE public.saved_events (
    profile_id uuid NOT NULL,
    event_id text NOT NULL,
    saved_at timestamp with time zone DEFAULT now() NOT NULL
);
CREATE TABLE public.user_coupons (
    id text DEFAULT public.ulid() NOT NULL,
    profile_id uuid NOT NULL,
    offer_id text NOT NULL,
    venue_id text NOT NULL,
    code text NOT NULL,
    status text DEFAULT 'ACTIVE'::text NOT NULL,
    purchased_at timestamp with time zone DEFAULT now() NOT NULL,
    expires_at timestamp with time zone NOT NULL,
    used_at timestamp with time zone,
    venue_name text DEFAULT ''::text,
    label text DEFAULT ''::text,
    CONSTRAINT user_coupons_check CHECK ((expires_at > purchased_at)),
    CONSTRAINT user_coupons_status_check CHECK ((status = ANY (ARRAY['ACTIVE'::text, 'USED'::text, 'EXPIRED'::text])))
);
CREATE TABLE public.user_interests (
    profile_id uuid NOT NULL,
    category_slug text NOT NULL
);
CREATE TABLE public.venue_reviews (
    id text DEFAULT public.ulid() NOT NULL,
    venue_id text NOT NULL,
    author_id uuid NOT NULL,
    stars integer NOT NULL,
    text text DEFAULT ''::text NOT NULL,
    status text DEFAULT 'PENDING'::text NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT venue_reviews_stars_check CHECK (((stars >= 1) AND (stars <= 5))),
    CONSTRAINT venue_reviews_status_check CHECK ((status = ANY (ARRAY['PENDING'::text, 'APPROVED'::text, 'REJECTED'::text])))
);
CREATE TABLE public.venue_slots (
    id text DEFAULT public.ulid() NOT NULL,
    venue_id text NOT NULL,
    slot_date date NOT NULL,
    slot_time text NOT NULL,
    capacity integer DEFAULT 8 NOT NULL,
    CONSTRAINT venue_slots_capacity_check CHECK ((capacity > 0))
);
CREATE TABLE public.venue_xp_accounts (
    id text DEFAULT public.ulid() NOT NULL,
    profile_id uuid NOT NULL,
    venue_id text NOT NULL,
    balance integer DEFAULT 0 NOT NULL,
    CONSTRAINT venue_xp_accounts_balance_check CHECK ((balance >= 0))
);
CREATE TABLE public.venues (
    id text NOT NULL,
    name text NOT NULL,
    category text NOT NULL,
    address text DEFAULT ''::text NOT NULL,
    city text NOT NULL,
    deal text,
    hours text DEFAULT ''::text NOT NULL,
    image text DEFAULT 'friends'::text NOT NULL,
    price_range text DEFAULT '₼₼'::text NOT NULL,
    auto_accept boolean DEFAULT true NOT NULL,
    rating numeric(2,1) DEFAULT 4.6 NOT NULL,
    reviews_count integer DEFAULT 12 NOT NULL,
    open_from integer DEFAULT 9 NOT NULL,
    open_to integer DEFAULT 22 NOT NULL,
    discount_percent integer DEFAULT 0 NOT NULL,
    location extensions.geography(Point,4326) NOT NULL,
    xp_per_azn integer DEFAULT 20 NOT NULL,
    max_discount_percent integer DEFAULT 25 NOT NULL,
    min_bill_azn integer DEFAULT 0 NOT NULL,
    managed_by uuid,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    image_url text,
    CONSTRAINT venues_discount_percent_check CHECK (((discount_percent >= 0) AND (discount_percent <= 100))),
    CONSTRAINT venues_max_discount_percent_check CHECK (((max_discount_percent >= 1) AND (max_discount_percent <= 100))),
    CONSTRAINT venues_min_bill_azn_check CHECK ((min_bill_azn >= 0)),
    CONSTRAINT venues_open_from_check CHECK (((open_from >= 0) AND (open_from <= 23))),
    CONSTRAINT venues_open_to_check CHECK (((open_to >= 1) AND (open_to <= 24))),
    CONSTRAINT venues_xp_per_azn_check CHECK ((xp_per_azn > 0))
);
CREATE TABLE public.xp_card_nonces (
    nonce text NOT NULL,
    profile_id uuid NOT NULL,
    venue_id text NOT NULL,
    fallback_code text NOT NULL,
    issued_at timestamp with time zone DEFAULT now() NOT NULL,
    expires_at timestamp with time zone NOT NULL,
    used_at timestamp with time zone,
    CONSTRAINT xp_card_nonces_check CHECK ((expires_at > issued_at))
);
CREATE TABLE public.admin_actions (
    id text DEFAULT public.ulid() NOT NULL,
    actor_id uuid NOT NULL,
    action text NOT NULL,
    target_type text NOT NULL,
    target_id text NOT NULL,
    note text DEFAULT ''::text NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL
);
CREATE TABLE public.ai_api_keys (
    id text DEFAULT public.ulid() NOT NULL,
    provider text NOT NULL,
    key_encrypted text NOT NULL,
    is_active boolean DEFAULT true NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT ai_api_keys_provider_check CHECK ((provider = ANY (ARRAY['GEMINI'::text, 'OPENAI'::text, 'ANTHROPIC'::text])))
);
CREATE TABLE public.categories (
    slug text NOT NULL,
    title text NOT NULL,
    group_title text NOT NULL,
    sort integer DEFAULT 0 NOT NULL
);
CREATE TABLE public.invites (
    code text NOT NULL,
    inviter_id uuid NOT NULL,
    invitee_id uuid,
    registered_at timestamp with time zone,
    first_checkin_at timestamp with time zone,
    xp_awarded boolean DEFAULT false NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL
);
CREATE TABLE public.levels (
    rank_index integer NOT NULL,
    name text NOT NULL,
    rank_max integer NOT NULL,
    badge text DEFAULT ''::text NOT NULL,
    CONSTRAINT levels_rank_index_check CHECK (((rank_index >= 0) AND (rank_index <= 5)))
);
CREATE TABLE public.notification_settings (
    profile_id uuid NOT NULL,
    notif_type text NOT NULL,
    enabled boolean DEFAULT true NOT NULL,
    CONSTRAINT notification_settings_notif_type_check CHECK ((notif_type = ANY (ARRAY['MATCH'::text, 'MESSAGE'::text, 'EVENT_JOIN'::text, 'EVENT_APPROVAL'::text, 'EVENT_REMINDER'::text, 'RESV_UPDATE'::text, 'RESV_REMINDER'::text, 'LEVEL_UP'::text, 'COUPON_EXPIRING'::text, 'NEARBY_EVENT'::text, 'MARKETING'::text])))
);
CREATE TABLE public.push_tokens (
    id text DEFAULT public.ulid() NOT NULL,
    profile_id uuid NOT NULL,
    token text NOT NULL,
    platform text DEFAULT 'android'::text NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT push_tokens_platform_check CHECK ((platform = ANY (ARRAY['android'::text, 'ios'::text, 'web'::text])))
);
CREATE TABLE public.rate_limit_buckets (
    bucket_key text NOT NULL,
    window_start timestamp with time zone NOT NULL,
    window_end timestamp with time zone NOT NULL,
    hit_count integer DEFAULT 0 NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL
);
CREATE TABLE public.reviews (
    id text DEFAULT public.ulid() NOT NULL,
    event_id text NOT NULL,
    author_id uuid NOT NULL,
    rating integer NOT NULL,
    body text DEFAULT ''::text NOT NULL,
    status text DEFAULT 'PENDING'::text NOT NULL,
    xp_awarded boolean DEFAULT false NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    moderated_at timestamp with time zone,
    CONSTRAINT reviews_rating_check CHECK (((rating >= 1) AND (rating <= 5))),
    CONSTRAINT reviews_status_check CHECK ((status = ANY (ARRAY['PENDING'::text, 'APPROVED'::text, 'REJECTED'::text])))
);
CREATE TABLE public.share_claims (
    id text DEFAULT public.ulid() NOT NULL,
    reservation_id text NOT NULL,
    claimed_by uuid NOT NULL,
    claimed_at timestamp with time zone DEFAULT now() NOT NULL
);
CREATE TABLE public.swipes (
    id text DEFAULT public.ulid() NOT NULL,
    swiper_id uuid NOT NULL,
    target_id uuid NOT NULL,
    action text NOT NULL,
    day date DEFAULT CURRENT_DATE NOT NULL,
    xp_awarded boolean DEFAULT false NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT swipes_action_check CHECK ((action = ANY (ARRAY['LIKE'::text, 'PASS'::text])))
);
CREATE TABLE public.venue_xp_ledger (
    id text DEFAULT public.ulid() NOT NULL,
    account_id text NOT NULL,
    is_grant boolean NOT NULL,
    amount integer NOT NULL,
    balance_after integer NOT NULL,
    note text DEFAULT ''::text NOT NULL,
    idempotency_key text NOT NULL,
    at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT venue_xp_ledger_amount_check CHECK ((amount > 0)),
    CONSTRAINT venue_xp_ledger_balance_after_check CHECK ((balance_after >= 0))
);
CREATE TABLE public.xp_events (
    id text DEFAULT public.ulid() NOT NULL,
    profile_id uuid NOT NULL,
    key text NOT NULL,
    amount integer NOT NULL,
    note text DEFAULT ''::text NOT NULL,
    at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT xp_events_amount_check CHECK ((amount > 0))
);

-- Məhdudiyyətlər (FK / CHECK / UNIQUE)
ALTER TABLE public.admin_actions
    ADD CONSTRAINT admin_actions_pkey PRIMARY KEY (id);
ALTER TABLE public.ai_api_keys
    ADD CONSTRAINT ai_api_keys_pkey PRIMARY KEY (id);
ALTER TABLE public.ai_api_keys
    ADD CONSTRAINT ai_api_keys_provider_key UNIQUE (provider);
ALTER TABLE public.blocks
    ADD CONSTRAINT blocks_pkey PRIMARY KEY (blocker_id, blocked_id);
ALTER TABLE public.categories
    ADD CONSTRAINT categories_pkey PRIMARY KEY (slug);
ALTER TABLE public.coupons_offers
    ADD CONSTRAINT coupons_offers_pkey PRIMARY KEY (id);
ALTER TABLE public.event_participants
    ADD CONSTRAINT event_participants_pkey PRIMARY KEY (event_id, profile_id);
ALTER TABLE public.events
    ADD CONSTRAINT events_pkey PRIMARY KEY (id);
ALTER TABLE public.friendships
    ADD CONSTRAINT friendships_pkey PRIMARY KEY (requester_id, addressee_id);
ALTER TABLE public.group_members
    ADD CONSTRAINT group_members_pkey PRIMARY KEY (group_id, profile_id);
ALTER TABLE public.groups
    ADD CONSTRAINT groups_pkey PRIMARY KEY (id);
ALTER TABLE public.groups
    ADD CONSTRAINT groups_username_unique UNIQUE (username);
ALTER TABLE public.invites
    ADD CONSTRAINT invites_pkey PRIMARY KEY (code);
ALTER TABLE public.levels
    ADD CONSTRAINT levels_pkey PRIMARY KEY (rank_index);
ALTER TABLE public.matches
    ADD CONSTRAINT matches_a_id_b_id_key UNIQUE (a_id, b_id);
ALTER TABLE public.matches
    ADD CONSTRAINT matches_pkey PRIMARY KEY (id);
ALTER TABLE public.messages
    ADD CONSTRAINT messages_pkey PRIMARY KEY (id);
ALTER TABLE public.notification_settings
    ADD CONSTRAINT notification_settings_pkey PRIMARY KEY (profile_id, notif_type);
ALTER TABLE public.notifications
    ADD CONSTRAINT notifications_pkey PRIMARY KEY (id);
ALTER TABLE public.profiles
    ADD CONSTRAINT profiles_pkey PRIMARY KEY (id);
ALTER TABLE public.push_tokens
    ADD CONSTRAINT push_tokens_pkey PRIMARY KEY (id);
ALTER TABLE public.push_tokens
    ADD CONSTRAINT push_tokens_profile_id_token_key UNIQUE (profile_id, token);
ALTER TABLE public.rate_limit_buckets
    ADD CONSTRAINT rate_limit_buckets_pkey PRIMARY KEY (bucket_key);
ALTER TABLE public.reports
    ADD CONSTRAINT reports_pkey PRIMARY KEY (id);
ALTER TABLE public.reservations
    ADD CONSTRAINT reservations_pkey PRIMARY KEY (id);
ALTER TABLE public.reservations
    ADD CONSTRAINT reservations_qr_code_key UNIQUE (qr_code);
ALTER TABLE public.reservations
    ADD CONSTRAINT reservations_share_token_key UNIQUE (share_token);
ALTER TABLE public.reviews
    ADD CONSTRAINT reviews_pkey PRIMARY KEY (id);
ALTER TABLE public.saved_events
    ADD CONSTRAINT saved_events_pkey PRIMARY KEY (profile_id, event_id);
ALTER TABLE public.share_claims
    ADD CONSTRAINT share_claims_pkey PRIMARY KEY (id);
ALTER TABLE public.share_claims
    ADD CONSTRAINT share_claims_reservation_id_claimed_by_key UNIQUE (reservation_id, claimed_by);
ALTER TABLE public.swipes
    ADD CONSTRAINT swipes_pkey PRIMARY KEY (id);
ALTER TABLE public.swipes
    ADD CONSTRAINT swipes_swiper_id_target_id_day_key UNIQUE (swiper_id, target_id, day);
ALTER TABLE public.user_coupons
    ADD CONSTRAINT user_coupons_code_key UNIQUE (code);
ALTER TABLE public.user_coupons
    ADD CONSTRAINT user_coupons_pkey PRIMARY KEY (id);
ALTER TABLE public.user_interests
    ADD CONSTRAINT user_interests_pkey PRIMARY KEY (profile_id, category_slug);
ALTER TABLE public.venue_reviews
    ADD CONSTRAINT venue_reviews_pkey PRIMARY KEY (id);
ALTER TABLE public.venue_slots
    ADD CONSTRAINT venue_slots_pkey PRIMARY KEY (id);
ALTER TABLE public.venue_slots
    ADD CONSTRAINT venue_slots_venue_id_slot_date_slot_time_key UNIQUE (venue_id, slot_date, slot_time);
ALTER TABLE public.venue_xp_accounts
    ADD CONSTRAINT venue_xp_accounts_pkey PRIMARY KEY (id);
ALTER TABLE public.venue_xp_accounts
    ADD CONSTRAINT venue_xp_accounts_profile_id_venue_id_key UNIQUE (profile_id, venue_id);
ALTER TABLE public.venue_xp_ledger
    ADD CONSTRAINT venue_xp_ledger_idempotency_key_key UNIQUE (idempotency_key);
ALTER TABLE public.venue_xp_ledger
    ADD CONSTRAINT venue_xp_ledger_pkey PRIMARY KEY (id);
ALTER TABLE public.venues
    ADD CONSTRAINT venues_pkey PRIMARY KEY (id);
ALTER TABLE public.xp_card_nonces
    ADD CONSTRAINT xp_card_nonces_pkey PRIMARY KEY (nonce);
ALTER TABLE public.xp_events
    ADD CONSTRAINT xp_events_pkey PRIMARY KEY (id);
ALTER TABLE public.xp_events
    ADD CONSTRAINT xp_events_profile_id_key_key UNIQUE (profile_id, key);
ALTER TABLE public.admin_actions
    ADD CONSTRAINT admin_actions_actor_id_fkey FOREIGN KEY (actor_id) REFERENCES public.profiles(id) ON DELETE CASCADE;
ALTER TABLE public.blocks
    ADD CONSTRAINT blocks_blocked_id_fkey FOREIGN KEY (blocked_id) REFERENCES public.profiles(id) ON DELETE CASCADE;
ALTER TABLE public.blocks
    ADD CONSTRAINT blocks_blocker_id_fkey FOREIGN KEY (blocker_id) REFERENCES public.profiles(id) ON DELETE CASCADE;
ALTER TABLE public.coupons_offers
    ADD CONSTRAINT coupons_offers_venue_id_fkey FOREIGN KEY (venue_id) REFERENCES public.venues(id) ON DELETE CASCADE;
ALTER TABLE public.event_participants
    ADD CONSTRAINT event_participants_event_id_fkey FOREIGN KEY (event_id) REFERENCES public.events(id) ON DELETE CASCADE;
ALTER TABLE public.event_participants
    ADD CONSTRAINT event_participants_profile_id_fkey FOREIGN KEY (profile_id) REFERENCES public.profiles(id) ON DELETE CASCADE;
ALTER TABLE public.events
    ADD CONSTRAINT events_host_profile_id_fkey FOREIGN KEY (host_profile_id) REFERENCES public.profiles(id) ON DELETE CASCADE;
ALTER TABLE public.events
    ADD CONSTRAINT events_venue_id_fkey FOREIGN KEY (venue_id) REFERENCES public.venues(id) ON DELETE SET NULL;
ALTER TABLE public.friendships
    ADD CONSTRAINT friendships_addressee_id_fkey FOREIGN KEY (addressee_id) REFERENCES public.profiles(id) ON DELETE CASCADE;
ALTER TABLE public.friendships
    ADD CONSTRAINT friendships_requester_id_fkey FOREIGN KEY (requester_id) REFERENCES public.profiles(id) ON DELETE CASCADE;
ALTER TABLE public.group_members
    ADD CONSTRAINT group_members_group_id_fkey FOREIGN KEY (group_id) REFERENCES public.groups(id) ON DELETE CASCADE;
ALTER TABLE public.group_members
    ADD CONSTRAINT group_members_profile_id_fkey FOREIGN KEY (profile_id) REFERENCES public.profiles(id) ON DELETE CASCADE;
ALTER TABLE public.groups
    ADD CONSTRAINT groups_created_by_fkey FOREIGN KEY (created_by) REFERENCES public.profiles(id) ON DELETE CASCADE;
ALTER TABLE public.invites
    ADD CONSTRAINT invites_invitee_id_fkey FOREIGN KEY (invitee_id) REFERENCES public.profiles(id) ON DELETE SET NULL;
ALTER TABLE public.invites
    ADD CONSTRAINT invites_inviter_id_fkey FOREIGN KEY (inviter_id) REFERENCES public.profiles(id) ON DELETE CASCADE;
ALTER TABLE public.matches
    ADD CONSTRAINT matches_a_id_fkey FOREIGN KEY (a_id) REFERENCES public.profiles(id) ON DELETE CASCADE;
ALTER TABLE public.matches
    ADD CONSTRAINT matches_b_id_fkey FOREIGN KEY (b_id) REFERENCES public.profiles(id) ON DELETE CASCADE;
ALTER TABLE public.messages
    ADD CONSTRAINT messages_event_id_fkey FOREIGN KEY (event_id) REFERENCES public.events(id) ON DELETE CASCADE;
ALTER TABLE public.messages
    ADD CONSTRAINT messages_group_id_fkey FOREIGN KEY (group_id) REFERENCES public.groups(id) ON DELETE CASCADE;
ALTER TABLE public.messages
    ADD CONSTRAINT messages_recipient_id_fkey FOREIGN KEY (recipient_id) REFERENCES public.profiles(id) ON DELETE CASCADE;
ALTER TABLE public.messages
    ADD CONSTRAINT messages_sender_id_fkey FOREIGN KEY (sender_id) REFERENCES public.profiles(id) ON DELETE CASCADE;
ALTER TABLE public.notification_settings
    ADD CONSTRAINT notification_settings_profile_id_fkey FOREIGN KEY (profile_id) REFERENCES public.profiles(id) ON DELETE CASCADE;
ALTER TABLE public.notifications
    ADD CONSTRAINT notifications_profile_id_fkey FOREIGN KEY (profile_id) REFERENCES public.profiles(id) ON DELETE CASCADE;
ALTER TABLE public.profiles
    ADD CONSTRAINT profiles_id_fkey FOREIGN KEY (id) REFERENCES auth.users(id) ON DELETE CASCADE;
ALTER TABLE public.push_tokens
    ADD CONSTRAINT push_tokens_profile_id_fkey FOREIGN KEY (profile_id) REFERENCES public.profiles(id) ON DELETE CASCADE;
ALTER TABLE public.reports
    ADD CONSTRAINT reports_reporter_id_fkey FOREIGN KEY (reporter_id) REFERENCES public.profiles(id) ON DELETE CASCADE;
ALTER TABLE public.reports
    ADD CONSTRAINT reports_target_event_id_fkey FOREIGN KEY (target_event_id) REFERENCES public.events(id) ON DELETE CASCADE;
ALTER TABLE public.reports
    ADD CONSTRAINT reports_target_profile_id_fkey FOREIGN KEY (target_profile_id) REFERENCES public.profiles(id) ON DELETE CASCADE;
ALTER TABLE public.reports
    ADD CONSTRAINT reports_target_review_id_fkey FOREIGN KEY (target_review_id) REFERENCES public.reviews(id) ON DELETE SET NULL;
ALTER TABLE public.reports
    ADD CONSTRAINT reports_target_venue_id_fkey FOREIGN KEY (target_venue_id) REFERENCES public.venues(id) ON DELETE SET NULL;
ALTER TABLE public.reservations
    ADD CONSTRAINT reservations_coupon_id_fkey FOREIGN KEY (coupon_id) REFERENCES public.user_coupons(id) ON DELETE SET NULL;
ALTER TABLE public.reservations
    ADD CONSTRAINT reservations_event_id_fkey FOREIGN KEY (event_id) REFERENCES public.events(id) ON DELETE SET NULL;
ALTER TABLE public.reservations
    ADD CONSTRAINT reservations_profile_id_fkey FOREIGN KEY (profile_id) REFERENCES public.profiles(id) ON DELETE CASCADE;
ALTER TABLE public.reservations
    ADD CONSTRAINT reservations_venue_id_fkey FOREIGN KEY (venue_id) REFERENCES public.venues(id) ON DELETE CASCADE;
ALTER TABLE public.reviews
    ADD CONSTRAINT reviews_author_id_fkey FOREIGN KEY (author_id) REFERENCES public.profiles(id) ON DELETE CASCADE;
ALTER TABLE public.reviews
    ADD CONSTRAINT reviews_event_id_fkey FOREIGN KEY (event_id) REFERENCES public.events(id) ON DELETE CASCADE;
ALTER TABLE public.saved_events
    ADD CONSTRAINT saved_events_event_id_fkey FOREIGN KEY (event_id) REFERENCES public.events(id) ON DELETE CASCADE;
ALTER TABLE public.saved_events
    ADD CONSTRAINT saved_events_profile_id_fkey FOREIGN KEY (profile_id) REFERENCES public.profiles(id) ON DELETE CASCADE;
ALTER TABLE public.share_claims
    ADD CONSTRAINT share_claims_claimed_by_fkey FOREIGN KEY (claimed_by) REFERENCES public.profiles(id) ON DELETE CASCADE;
ALTER TABLE public.share_claims
    ADD CONSTRAINT share_claims_reservation_id_fkey FOREIGN KEY (reservation_id) REFERENCES public.reservations(id) ON DELETE CASCADE;
ALTER TABLE public.swipes
    ADD CONSTRAINT swipes_swiper_id_fkey FOREIGN KEY (swiper_id) REFERENCES public.profiles(id) ON DELETE CASCADE;
ALTER TABLE public.swipes
    ADD CONSTRAINT swipes_target_id_fkey FOREIGN KEY (target_id) REFERENCES public.profiles(id) ON DELETE CASCADE;
ALTER TABLE public.user_coupons
    ADD CONSTRAINT user_coupons_offer_id_fkey FOREIGN KEY (offer_id) REFERENCES public.coupons_offers(id) ON DELETE CASCADE;
ALTER TABLE public.user_coupons
    ADD CONSTRAINT user_coupons_profile_id_fkey FOREIGN KEY (profile_id) REFERENCES public.profiles(id) ON DELETE CASCADE;
ALTER TABLE public.user_coupons
    ADD CONSTRAINT user_coupons_venue_id_fkey FOREIGN KEY (venue_id) REFERENCES public.venues(id) ON DELETE CASCADE;
ALTER TABLE public.user_interests
    ADD CONSTRAINT user_interests_category_slug_fkey FOREIGN KEY (category_slug) REFERENCES public.categories(slug) ON DELETE CASCADE;
ALTER TABLE public.user_interests
    ADD CONSTRAINT user_interests_profile_id_fkey FOREIGN KEY (profile_id) REFERENCES public.profiles(id) ON DELETE CASCADE;
ALTER TABLE public.venue_reviews
    ADD CONSTRAINT venue_reviews_author_id_fkey FOREIGN KEY (author_id) REFERENCES public.profiles(id) ON DELETE CASCADE;
ALTER TABLE public.venue_reviews
    ADD CONSTRAINT venue_reviews_venue_id_fkey FOREIGN KEY (venue_id) REFERENCES public.venues(id) ON DELETE CASCADE;
ALTER TABLE public.venue_slots
    ADD CONSTRAINT venue_slots_venue_id_fkey FOREIGN KEY (venue_id) REFERENCES public.venues(id) ON DELETE CASCADE;
ALTER TABLE public.venue_xp_accounts
    ADD CONSTRAINT venue_xp_accounts_profile_id_fkey FOREIGN KEY (profile_id) REFERENCES public.profiles(id) ON DELETE CASCADE;
ALTER TABLE public.venue_xp_accounts
    ADD CONSTRAINT venue_xp_accounts_venue_id_fkey FOREIGN KEY (venue_id) REFERENCES public.venues(id) ON DELETE CASCADE;
ALTER TABLE public.venue_xp_ledger
    ADD CONSTRAINT venue_xp_ledger_account_id_fkey FOREIGN KEY (account_id) REFERENCES public.venue_xp_accounts(id) ON DELETE CASCADE;
ALTER TABLE public.venues
    ADD CONSTRAINT venues_managed_by_fkey FOREIGN KEY (managed_by) REFERENCES public.profiles(id) ON DELETE SET NULL;
ALTER TABLE public.xp_card_nonces
    ADD CONSTRAINT xp_card_nonces_profile_id_fkey FOREIGN KEY (profile_id) REFERENCES public.profiles(id) ON DELETE CASCADE;
ALTER TABLE public.xp_card_nonces
    ADD CONSTRAINT xp_card_nonces_venue_id_fkey FOREIGN KEY (venue_id) REFERENCES public.venues(id) ON DELETE CASCADE;
ALTER TABLE public.xp_events
    ADD CONSTRAINT xp_events_profile_id_fkey FOREIGN KEY (profile_id) REFERENCES public.profiles(id) ON DELETE CASCADE;

-- İndekslər
CREATE INDEX categories_group_idx ON public.categories USING btree (group_title, sort);
CREATE INDEX coupons_offers_venue_idx ON public.coupons_offers USING btree (venue_id, active);
CREATE INDEX event_participants_profile_idx ON public.event_participants USING btree (profile_id);
CREATE INDEX events_city_idx ON public.events USING btree (city, epoch_day);
CREATE INDEX events_epoch_day_idx ON public.events USING btree (epoch_day);
CREATE INDEX events_host_idx ON public.events USING btree (host_profile_id);
CREATE INDEX events_location_gist ON public.events USING gist (location_geo);
CREATE INDEX friendships_addressee_idx ON public.friendships USING btree (addressee_id, status);
CREATE INDEX group_members_profile_idx ON public.group_members USING btree (profile_id);
CREATE INDEX groups_username_idx ON public.groups USING btree (username);
CREATE INDEX invites_invitee_idx ON public.invites USING btree (invitee_id);
CREATE INDEX matches_a_idx ON public.matches USING btree (a_id);
CREATE INDEX matches_b_idx ON public.matches USING btree (b_id);
CREATE INDEX messages_created_idx ON public.messages USING btree (created_at);
CREATE INDEX messages_event_idx ON public.messages USING btree (event_id, created_at);
CREATE INDEX messages_group_idx ON public.messages USING btree (group_id, created_at);
CREATE INDEX messages_personal_idx ON public.messages USING btree (sender_id, recipient_id, created_at);
CREATE INDEX notifications_created_idx ON public.notifications USING btree (created_at DESC);
CREATE INDEX notifications_profile_idx ON public.notifications USING btree (profile_id, created_at DESC);
CREATE INDEX profiles_city_idx ON public.profiles USING btree (city);
CREATE INDEX profiles_location_gist ON public.profiles USING gist (last_location);
CREATE UNIQUE INDEX profiles_username_key ON public.profiles USING btree (username) WHERE (username IS NOT NULL);
CREATE INDEX profiles_xp_idx ON public.profiles USING btree (xp DESC);
CREATE INDEX reminders_idx ON public.reservations USING btree (resv_date, resv_time) WHERE (status = ANY (ARRAY['PENDING'::text, 'CONFIRMED'::text]));
CREATE INDEX reports_reporter_idx ON public.reports USING btree (reporter_id);
CREATE INDEX reports_target_idx ON public.reports USING btree (target_type, status);
CREATE INDEX reservations_profile_idx ON public.reservations USING btree (profile_id, status);
CREATE INDEX reservations_venue_idx ON public.reservations USING btree (venue_id, resv_date);
CREATE INDEX reviews_event_idx ON public.reviews USING btree (event_id, status);
CREATE UNIQUE INDEX reviews_one_per_event_author ON public.reviews USING btree (event_id, author_id);
CREATE INDEX saved_events_profile_idx ON public.saved_events USING btree (profile_id);
CREATE INDEX swipes_swiper_idx ON public.swipes USING btree (swiper_id, day);
CREATE INDEX user_coupons_profile_idx ON public.user_coupons USING btree (profile_id, status);
CREATE INDEX venue_reviews_venue_idx ON public.venue_reviews USING btree (venue_id, status);
CREATE INDEX venue_xp_ledger_account_idx ON public.venue_xp_ledger USING btree (account_id, at DESC);
CREATE INDEX venues_city_idx ON public.venues USING btree (city);
CREATE INDEX venues_location_gist ON public.venues USING gist (location);
CREATE INDEX venues_managed_by_idx ON public.venues USING btree (managed_by);
CREATE INDEX xp_card_nonces_profile_idx ON public.xp_card_nonces USING btree (profile_id, issued_at DESC);

-- Trigerlər
CREATE TRIGGER events_touch_updated_at BEFORE UPDATE ON public.events FOR EACH ROW EXECUTE FUNCTION public.fn_touch_updated_at();
CREATE TRIGGER profiles_guard_columns BEFORE UPDATE ON public.profiles FOR EACH ROW EXECUTE FUNCTION public.fn_guard_profile_columns();
CREATE TRIGGER profiles_touch_updated_at BEFORE UPDATE ON public.profiles FOR EACH ROW EXECUTE FUNCTION public.fn_touch_updated_at();
CREATE TRIGGER reservations_touch_updated_at BEFORE UPDATE ON public.reservations FOR EACH ROW EXECUTE FUNCTION public.fn_touch_updated_at();
CREATE TRIGGER venues_touch_updated_at BEFORE UPDATE ON public.venues FOR EACH ROW EXECUTE FUNCTION public.fn_touch_updated_at();
-- auth.users → profil bərpası (qeydiyyatda AVTOMATİK + login-də metadata
-- bərpası — D-180: ad boşdursa raw_user_meta_data-dan doldurulur;
-- UPDATE qolu: Google hesabına ad əlavə olunanda profil də yenilənir)
DROP TRIGGER IF EXISTS on_auth_user_created ON auth.users;
CREATE TRIGGER on_auth_user_created
    AFTER INSERT OR UPDATE OF raw_user_meta_data, email ON auth.users
    FOR EACH ROW EXECUTE FUNCTION public.fn_ensure_profile();

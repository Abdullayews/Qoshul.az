-- ═══════════════════════════════════════════════════════════════════
-- 0101_schema.sql — BÜTÜN cədvəllər (tək, koherent dizayn).
--
-- Dizayn qaydaları (arxivdəki 46 miqrasiyanın dərsləri):
--  * app birbaşa SELECT edən cədvəllərin adı/sütunları DƏYİŞMİR
--    (kontrakt); daxili struktura təmizlənir.
--  * yazmalar yalnız SECURITY DEFINER RPC-lərlə — app rolları cədvəllərə
--    yalnız SELECT edir (D-222/D-223 least-privilege modeli).
--  * köhnə ikili sistemlər LƏĞV: v1 chat cədvəli (messages) VIEW-a çevrilib,
--    invites/xp_card QR/qr_tokens sistemləri saxlanılıb (app kontraktı).
--  * media_moves — YENİ: storage-da username/event-slug köçürmə növbəsi.
-- ═══════════════════════════════════════════════════════════════════

-- ───────────────────────────── Profil ─────────────────────────────

create table public.profiles (
  id               uuid primary key references auth.users (id) on delete cascade,
  app_role         text not null default 'USER'
                     check (app_role in ('USER', 'PARTNER', 'MODERATOR', 'ADMIN')),
  first_name       text,
  last_name        text not null default '',
  birth_date       date,
  gender           text not null default '',
  bio              text not null default '' check (char_length(bio) <= 150),
  photo_count      int  not null default 1 check (photo_count between 0 and 6),
  photo_urls       jsonb not null default '[]',
  city             text,
  status           text,
  university       text not null default '',
  work_field       text not null default '',
  languages        jsonb not null default '["Azərbaycan dili"]',
  goals            jsonb not null default '[]',
  personality      jsonb,
  availability     jsonb not null default '[]',
  group_size       text not null default 'Kiçik qrup (3–6)',
  budget           text not null default '10 AZN-ə qədər',
  map_visibility   text not null default 'EVERYONE'
                     check (map_visibility in ('EVERYONE', 'FRIENDS', 'OFF')),
  show_distance    boolean not null default true,
  xp               int  not null default 0 check (xp >= 0),
  login_streak     int  not null default 0,
  last_login_day   bigint,
  restricted_until timestamptz,
  restriction_reason text not null default '',
  no_show_count    int  not null default 0,
  last_location    extensions.geography (point, 4326),
  location_updated_at timestamptz,
  onboarded        boolean not null default false,
  profile_completed boolean not null default false,
  created_at       timestamptz not null default now(),
  updated_at       timestamptz not null default now(),
  cover_image_key  text,
  username         text check (username ~ '^[a-z0-9]([a-z0-9.]{0,28}[a-z0-9])?$'),
  height_cm        int check (height_cm between 120 and 250),
  weight_kg        int check (weight_kg between 30 and 300),
  deletion_scheduled_at timestamptz,
  -- xəritə üçün YUVARLAŞDIRILMIŞ koordinat (~1.1 km dəqiqliyi) — dəqiq
  -- last_location heç vaxt app-ə çıxmır (D-225).
  map_lat          numeric generated always as (
                     case when map_visibility = 'OFF' then null
                          else round(extensions.st_y(last_location::extensions.geometry)::numeric, 2) end) stored,
  map_lng          numeric generated always as (
                     case when map_visibility = 'OFF' then null
                          else round(extensions.st_x(last_location::extensions.geometry)::numeric, 2) end) stored,
  intent_badge     text check (intent_badge in
                     ('Dostluq üçün buradayam', 'Tədbir axtarıram', 'Səyahət yoldaşı axtarıram')),
  social_links     jsonb not null default '{}',
  last_seen_at     timestamptz,
  ui_lang          text not null default 'az' check (ui_lang in ('az', 'ru', 'en'))
);
alter table public.profiles enable row level security;
create unique index profiles_username_key on public.profiles (username)
  where username is not null;
create index profiles_city_idx on public.profiles (city);
create index profiles_location_gix on public.profiles using gist (last_location);
create index profiles_xp_idx on public.profiles (xp desc);
create index profiles_onboarded_idx on public.profiles (onboarded, updated_at desc);
create index profiles_deletion_due_idx on public.profiles (deletion_scheduled_at)
  where deletion_scheduled_at is not null;
create index profiles_last_seen_idx on public.profiles (last_seen_at desc)
  where last_seen_at is not null;

-- updated_at toxunma triggeri
create trigger trg_profiles_touch before update on public.profiles
  for each row execute function public.touch_updated_at();

create table public.categories (
  slug       text primary key,
  title      text not null,
  group_title text not null,
  sort       int  not null default 0
);
alter table public.categories enable row level security;
create index categories_group_idx on public.categories (group_title, sort);

create table public.levels (
  rank_index int primary key check (rank_index between 0 and 5),
  name      text not null,
  rank_max  int  not null,
  badge     text not null default ''
);
alter table public.levels enable row level security;

create table public.user_interests (
  profile_id     uuid not null references public.profiles (id) on delete cascade,
  category_slug  text not null references public.categories (slug) on delete cascade,
  primary key (profile_id, category_slug)
);
alter table public.user_interests enable row level security;
create index user_interests_slug_idx on public.user_interests (category_slug);

create table public.notification_settings (
  profile_id uuid not null references public.profiles (id) on delete cascade,
  notif_type text not null check (notif_type in
    ('MATCH', 'MESSAGE', 'EVENT_JOIN', 'EVENT_APPROVAL', 'EVENT_REMINDER',
     'RESV_UPDATE', 'RESV_REMINDER', 'LEVEL_UP', 'COUPON_EXPIRING',
     'NEARBY_EVENT', 'MARKETING', 'REFERRAL', 'QR_CHECKIN', 'COUPON_USED',
     'ACCOUNT', 'SYSTEM', 'TOUR')),
  enabled boolean not null default true,
  primary key (profile_id, notif_type)
);
alter table public.notification_settings enable row level security;

create table public.push_tokens (
  id         text primary key default public.ulid(),
  profile_id uuid not null references public.profiles (id) on delete cascade,
  token      text not null,
  platform   text not null default 'android' check (platform in ('android', 'ios', 'web')),
  updated_at timestamptz not null default now(),
  unique (profile_id, token)
);
alter table public.push_tokens enable row level security;

create table public.notifications (
  id         text primary key default public.ulid(),
  profile_id uuid references public.profiles (id) on delete cascade,
  notif_type text not null check (notif_type in
    ('MATCH', 'MESSAGE', 'EVENT_JOIN', 'EVENT_APPROVAL', 'EVENT_REMINDER',
     'RESV_UPDATE', 'RESV_REMINDER', 'LEVEL_UP', 'COUPON_EXPIRING',
     'NEARBY_EVENT', 'MARKETING', 'REFERRAL', 'QR_CHECKIN', 'COUPON_USED',
     'ACCOUNT', 'SYSTEM', 'TOUR')),
  title      text not null,
  body       text not null,
  read       boolean not null default false,
  created_at timestamptz not null default now()
);
alter table public.notifications enable row level security;
create index notifications_profile_idx on public.notifications (profile_id, created_at desc);
create index notifications_recent_idx on public.notifications (created_at desc);

-- ─────────────────────── Sosial qraf ──────────────────────────────

create table public.friendships (
  requester_id uuid not null references public.profiles (id) on delete cascade,
  addressee_id uuid not null references public.profiles (id) on delete cascade,
  status       text not null default 'PENDING'
                 check (status in ('PENDING', 'ACCEPTED', 'DECLINED')),
  created_at   timestamptz not null default now(),
  primary key (requester_id, addressee_id)
);
alter table public.friendships enable row level security;
create index friendships_addressee_idx on public.friendships (addressee_id, status);

create table public.blocks (
  blocker_id uuid not null references public.profiles (id) on delete cascade,
  blocked_id uuid not null references public.profiles (id) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (blocker_id, blocked_id),
  check (blocker_id <> blocked_id)
);
alter table public.blocks enable row level security;

create table public.swipes (
  id         text primary key default public.ulid(),
  swiper_id  uuid not null references public.profiles (id) on delete cascade,
  target_id  uuid not null references public.profiles (id) on delete cascade,
  action     text not null check (action in ('LIKE', 'PASS')),
  day        date not null default current_date,
  xp_awarded boolean not null default false,
  created_at timestamptz not null default now(),
  unique (swiper_id, target_id, day)
);
alter table public.swipes enable row level security;
create index swipes_swiper_day_idx on public.swipes (swiper_id, day);

create table public.matches (
  id         text primary key default public.ulid(),
  a_id       uuid not null references public.profiles (id) on delete cascade,
  b_id       uuid not null references public.profiles (id) on delete cascade,
  created_at timestamptz not null default now(),
  unique (a_id, b_id),
  check (a_id < b_id)
);
alter table public.matches enable row level security;
create index matches_a_idx on public.matches (a_id);
create index matches_b_idx on public.matches (b_id);

-- ─────────────────────────── Qruplar ─────────────────────────────

create table public.groups (
  id           text primary key default public.ulid(),
  username      text not null check (username ~ '^[A-Za-z0-9_-]{3,32}$'),
  name          text not null check (char_length(btrim(name)) between 3 and 60),
  bio           text not null default '' check (char_length(bio) <= 500),
  city          text not null default '',
  created_by    uuid not null references public.profiles (id) on delete cascade,
  member_count  int  not null default 1,
  created_at    timestamptz not null default now()
);
alter table public.groups enable row level security;
create unique index groups_username_key on public.groups (lower(username));

create table public.group_members (
  group_id    text not null references public.groups (id) on delete cascade,
  profile_id  uuid not null references public.profiles (id) on delete cascade,
  group_role   text not null default 'member' check (group_role in ('owner', 'member')),
  joined_at   timestamptz not null default now(),
  primary key (group_id, profile_id)
);
alter table public.group_members enable row level security;
create index group_members_profile_idx on public.group_members (profile_id);

-- ─────────────────────────── Məkanlar ────────────────────────────

create table public.venues (
  id            text primary key,
  name          text not null,
  category      text not null,
  address       text not null default '',
  city          text not null,
  deal          text,
  hours         text not null default '',
  image         text not null default 'friends',
  image_url     text,
  photo_urls    jsonb not null default '[]',
  price_range   text not null default '₼₼',
  auto_accept   boolean not null default true,
  rating        numeric(2, 1) not null default 4.6,
  reviews_count int  not null default 12,
  open_from     int  not null default 9  check (open_from between 0 and 23),
  open_to       int  not null default 22 check (open_to between 1 and 24),
  discount_percent int not null default 0 check (discount_percent between 0 and 100),
  location      extensions.geography (point, 4326) not null,
  xp_per_azn    int  not null default 20 check (xp_per_azn > 0),
  max_discount_percent int not null default 25 check (max_discount_percent between 1 and 100),
  min_bill_azn  int  not null default 0 check (min_bill_azn >= 0),
  managed_by    uuid references public.profiles (id) on delete set null,
  created_at    timestamptz not null default now(),
  updated_at    timestamptz not null default now()
);
alter table public.venues enable row level security;
create index venues_city_idx on public.venues (city);
create index venues_location_gix on public.venues using gist (location);
create index venues_managed_by_idx on public.venues (managed_by);

create trigger trg_venues_touch before update on public.venues
  for each row execute function public.touch_updated_at();

create table public.venue_slots (
  id        text primary key,
  venue_id  text not null references public.venues (id) on delete cascade,
  slot_date date not null,
  slot_time text not null,
  capacity  int  not null default 8 check (capacity > 0),
  unique (venue_id, slot_date, slot_time)
);
alter table public.venue_slots enable row level security;

create table public.venue_reviews (
  id         text primary key default public.ulid(),
  venue_id   text not null references public.venues (id) on delete cascade,
  author_id  uuid not null references public.profiles (id) on delete cascade,
  stars      int  not null check (stars between 1 and 5),
  text       text not null default '',
  status     text not null default 'PENDING'
               check (status in ('PENDING', 'APPROVED', 'REJECTED')),
  created_at timestamptz not null default now()
);
alter table public.venue_reviews enable row level security;
create index venue_reviews_venue_idx on public.venue_reviews (venue_id, status);

create table public.venue_category_groups (
  venue_category text primary key,
  group_title    text not null
);
alter table public.venue_category_groups enable row level security;

-- ─────────────────────────── Tədbirlər ───────────────────────────

create table public.events (
  id               text primary key default public.ulid(),
  slug             text not null default '',
  title            text not null,
  category         text not null,
  city             text not null,
  location          text not null default '',
  location_geo      extensions.geography (point, 4326),
  epoch_day         bigint not null,
  event_time        text not null,
  event_date        date not null,
  capacity          int  not null default 10 check (capacity > 0),
  description       text not null default '',
  price_azn         int,
  age_limit         text not null default 'Hamı üçün',
  language          text not null default 'Azərbaycan dili',
  level             text not null default 'Hamı üçün',
  format            text not null default 'Oflayn' check (format in ('Oflayn', 'Onlayn')),
  approval          boolean not null default false,
  recurring         text not null default 'Bir dəfəlik',
  tags              jsonb not null default '[]',
  image             text not null default 'friends',
  image_url         text,
  media_urls        jsonb not null default '[]',
  video_url         text,
  duration_minutes  int check (duration_minutes between 15 and 1440),
  host_profile_id   uuid not null references public.profiles (id) on delete cascade,
  venue_id          text references public.venues (id) on delete set null,
  created_at        timestamptz not null default now(),
  updated_at        timestamptz not null default now()
);
alter table public.events enable row level security;
create unique index events_slug_key on public.events (slug) where slug <> '';
create index events_city_day_idx on public.events (city, epoch_day);
create index events_day_idx on public.events (epoch_day);
create index events_host_idx on public.events (host_profile_id);
create index events_geo_gix on public.events using gist (location_geo);

create trigger trg_events_touch before update on public.events
  for each row execute function public.touch_updated_at();

create table public.event_participants (
  event_id   text not null references public.events (id) on delete cascade,
  profile_id uuid not null references public.profiles (id) on delete cascade,
  status     text not null default 'JOINED'
               check (status in ('PENDING', 'JOINED', 'DECLINED', 'LEFT')),
  joined_at  timestamptz not null default now(),
  checked_in_at timestamptz,
  checkin_xp_awarded boolean not null default false,
  primary key (event_id, profile_id)
);
alter table public.event_participants enable row level security;
create index event_participants_profile_idx on public.event_participants (profile_id);

create table public.saved_events (
  profile_id uuid not null references public.profiles (id) on delete cascade,
  event_id   text not null references public.events (id) on delete cascade,
  saved_at   timestamptz not null default now(),
  primary key (profile_id, event_id)
);
alter table public.saved_events enable row level security;
create index saved_events_profile_idx on public.saved_events (profile_id);

create table public.reviews (
  id          text primary key default public.ulid(),
  event_id    text not null references public.events (id) on delete cascade,
  author_id   uuid not null references public.profiles (id) on delete cascade,
  rating      int  not null check (rating between 1 and 5),
  body        text not null default '',
  status      text not null default 'PENDING'
                check (status in ('PENDING', 'APPROVED', 'REJECTED')),
  xp_awarded  boolean not null default false,
  created_at  timestamptz not null default now(),
  moderated_at timestamptz,
  unique (event_id, author_id)
);
alter table public.reviews enable row level security;
create index reviews_event_status_idx on public.reviews (event_id, status);

-- ─────────────────────────── Turlar ──────────────────────────────

create table public.tours (
  id               text primary key default ('tur' || substr(public.ulid(), 9, 10)),
  organizer_id     uuid not null references public.profiles (id) on delete cascade,
  organizer_type   text not null default 'community_user'
                    check (organizer_type in ('tour_company', 'community_user')),
  title            varchar(120) not null,
  category         text not null default 'Tur',
  company          varchar(120) not null default '',
  description      varchar(2000) not null default '',
  route_points     jsonb not null default '[]',
  duration_text    varchar(60) not null default '',
  start_datetime   timestamptz not null,
  price_azn        int not null default 0 check (price_azn >= 0),
  deposit_azn      int not null default 0 check (deposit_azn >= 0),
  included_services jsonb not null default '[]',
  max_participants int not null default 10 check (max_participants between 2 and 100),
  bus_type         varchar(60) not null default '',
  seat_count       int not null default 0,
  phone            varchar(40) not null default '',
  whatsapp         varchar(40) not null default '',
  start_point      varchar(160) not null default '',
  lat              double precision,
  lng              double precision,
  chat_room_id     uuid,
  cancelled        boolean not null default false,
  created_at       timestamptz not null default now()
);
alter table public.tours enable row level security;
create index tours_start_idx on public.tours (start_datetime);
create index tours_organizer_idx on public.tours (organizer_id);

create table public.tour_participants (
  tour_id    text not null references public.tours (id) on delete cascade,
  profile_id uuid not null references public.profiles (id) on delete cascade,
  joined_at  timestamptz not null default now(),
  primary key (tour_id, profile_id)
);
alter table public.tour_participants enable row level security;

-- ─────────────────────────── Çat (v2/v3/v4) ──────────────────────

create table public.conversations (
  id              uuid primary key default gen_random_uuid(),
  kind            text not null check (kind in ('DM', 'EVENT', 'GROUP')),
  dm_key          text unique,
  event_id        text,
  group_id        text,
  tour_id         text references public.tours (id) on delete set null,
  community_key   text,
  title           text,
  last_message_at timestamptz,
  created_at      timestamptz not null default now(),
  check (
    (kind = 'DM' and dm_key is not null) or
    (kind = 'EVENT' and event_id is not null) or
    (kind = 'GROUP' and (group_id is not null or tour_id is not null or community_key is not null))
  )
);
alter table public.conversations enable row level security;
create unique index conversations_event_key on public.conversations (event_id)
  where event_id is not null;
create unique index conversations_group_key on public.conversations (group_id)
  where group_id is not null;
create index conversations_community_idx on public.conversations (community_key);
create index conversations_last_msg_idx on public.conversations (last_message_at desc);

create table public.conversation_participants (
  conversation_id uuid not null references public.conversations (id) on delete cascade,
  profile_id      uuid not null references public.profiles (id) on delete cascade,
  last_read_at    timestamptz not null default now(),
  cleared_before  bigint not null default 0,
  joined_at       timestamptz not null default now(),
  primary key (conversation_id, profile_id)
);
alter table public.conversation_participants enable row level security;
create index conversation_participants_profile_idx on public.conversation_participants (profile_id);

create table public.chat_messages (
  id              bigint generated always as identity primary key,
  conversation_id uuid not null references public.conversations (id) on delete cascade,
  sender_id       uuid not null references public.profiles (id) on delete cascade,
  body            text not null check (char_length(btrim(body)) between 1 and 2000),
  kind            text not null default 'TEXT' check (kind in ('TEXT', 'SYSTEM')),
  created_at      timestamptz not null default now(),
  deleted_at      timestamptz
);
alter table public.chat_messages enable row level security;
create index chat_messages_conv_idx on public.chat_messages (conversation_id, id desc);
create index chat_messages_sender_idx on public.chat_messages (sender_id, created_at desc);

-- ────────────────────── Kupon / rezervasiya ──────────────────────

create table public.coupons_offers (
  id            text primary key,
  venue_id      text not null references public.venues (id) on delete cascade,
  label         text not null,
  percent       int  not null default 0 check (percent between 0 and 100),
  fixed_azn     int  not null default 0 check (fixed_azn >= 0),
  min_rank_index int not null default 0 check (min_rank_index between 0 and 5),
  xp_price      int  not null default 0,
  validity_days int  not null default 14 check (validity_days > 0),
  auto_by_level boolean not null default false,
  active        boolean not null default true,
  created_at    timestamptz not null default now()
);
alter table public.coupons_offers enable row level security;

create table public.user_coupons (
  id            text primary key default public.ulid(),
  profile_id    uuid not null references public.profiles (id) on delete cascade,
  offer_id      text not null references public.coupons_offers (id) on delete cascade,
  venue_id      text not null references public.venues (id) on delete cascade,
  code          text not null unique,
  status        text not null default 'ACTIVE'
                  check (status in ('ACTIVE', 'USED', 'EXPIRED')),
  purchased_at  timestamptz not null default now(),
  expires_at    timestamptz not null check (expires_at > purchased_at),
  used_at       timestamptz,
  venue_name    text not null default '',
  label         text not null default ''
);
alter table public.user_coupons enable row level security;
create index user_coupons_profile_idx on public.user_coupons (profile_id, status);
create index user_coupons_used_retention_idx on public.user_coupons (used_at)
  where status = 'USED';

create table public.reservations (
  id            text primary key default public.ulid(),
  profile_id    uuid not null references public.profiles (id) on delete cascade,
  venue_id      text references public.venues (id) on delete cascade,
  event_id      text references public.events (id) on delete set null,
  resv_date     date not null,
  resv_time     text not null,
  party         int  not null check (party > 0),
  note          text not null default '',
  coupon_id     text references public.user_coupons (id) on delete set null,
  status        text not null default 'PENDING'
                  check (status in ('PENDING', 'CONFIRMED', 'USED', 'CANCELLED', 'NO_SHOW', 'REJECTED')),
  qr_code       text not null unique,
  share_token   text unique,
  reminder_24h_sent_at timestamptz,
  reminder_2h_sent_at  timestamptz,
  created_at    timestamptz not null default now(),
  updated_at    timestamptz not null default now(),
  venue_name    text not null default '',
  venue_image   text not null default 'friends'
);
alter table public.reservations enable row level security;
create index reservations_profile_idx on public.reservations (profile_id, status);
create index reservations_venue_idx on public.reservations (venue_id, resv_date);
create index reservations_reminder_24h_idx on public.reservations (id)
  where status in ('PENDING', 'CONFIRMED') and reminder_24h_sent_at is null;
create index reservations_reminder_2h_idx on public.reservations (id)
  where status in ('PENDING', 'CONFIRMED') and reminder_2h_sent_at is null;

create trigger trg_reservations_touch before update on public.reservations
  for each row execute function public.touch_updated_at();

create table public.share_claims (
  id             text primary key default public.ulid(),
  reservation_id text not null references public.reservations (id) on delete cascade,
  claimed_by     uuid not null references public.profiles (id) on delete cascade,
  claimed_at     timestamptz not null default now(),
  unique (reservation_id, claimed_by)
);
alter table public.share_claims enable row level security;

-- ────────────────────── Venue XP (məkan qəpikləri) ────────────────

create table public.venue_xp_accounts (
  id         text primary key default public.ulid(),
  profile_id uuid not null references public.profiles (id) on delete cascade,
  venue_id   text not null references public.venues (id) on delete cascade,
  balance    int  not null default 0 check (balance >= 0),
  unique (profile_id, venue_id)
);
alter table public.venue_xp_accounts enable row level security;

create table public.venue_xp_ledger (
  id             text primary key default public.ulid(),
  account_id     text not null references public.venue_xp_accounts (id) on delete cascade,
  is_grant       boolean not null,
  amount         int  not null check (amount > 0),
  balance_after  int  not null check (balance_after >= 0),
  note           text not null default '',
  idempotency_key text not null unique,
  at             timestamptz not null default now()
);
alter table public.venue_xp_ledger enable row level security;
create index venue_xp_ledger_account_idx on public.venue_xp_ledger (account_id, at desc);

-- ────────────────────── XP kartı (60 s) ──────────────────────────

create table public.xp_card_nonces (
  nonce         text primary key,
  profile_id    uuid not null references public.profiles (id) on delete cascade,
  venue_id      text not null references public.venues (id) on delete cascade,
  fallback_code text not null,
  issued_at     timestamptz not null default now(),
  expires_at    timestamptz not null,
  used_at       timestamptz
);
alter table public.xp_card_nonces enable row level security;
create index xp_card_nonces_active_idx on public.xp_card_nonces (profile_id, issued_at desc)
  where used_at is null;

-- ────────────────────── XP / Coin defteri ────────────────────────

-- Vahid həqiqət mənbəyi: unikal (profile_id, key) = idempotensiya açarı.
create table public.xp_events (
  id         text primary key default public.ulid(),
  profile_id uuid not null references public.profiles (id) on delete cascade,
  key        text not null,
  amount     int  not null check (amount > 0),
  note       text not null default '',
  at         timestamptz not null default now(),
  unique (profile_id, key)
);
alter table public.xp_events enable row level security;
create index xp_events_profile_idx on public.xp_events (profile_id, at desc);

-- ────────────────────── QR (ticket / kupon) ──────────────────────

-- AI açarları — yalnız M4 (service_role) oxuyur; RLS aktiv, app-a grant YOX.
create table public.ai_api_keys (
  id            text primary key default public.ulid(),
  provider      text not null check (provider in ('GEMINI', 'OPENAI')),
  key_encrypted text not null,
  is_active     boolean not null default true,
  created_at    timestamptz not null default now()
);
alter table public.ai_api_keys enable row level security;

create table public.qr_secrets (
  id     int primary key,
  secret text not null
);
alter table public.qr_secrets enable row level security;

create table public.qr_tokens (
  id         uuid primary key default gen_random_uuid(),
  profile_id uuid not null references public.profiles (id) on delete cascade,
  purpose    text not null check (purpose in ('ticket', 'coupon')),
  ref        text not null,
  code       text not null check (code ~ '^[0-9]{6}$'),
  issued_at  timestamptz not null default now(),
  expires_at timestamptz not null,
  used_at    timestamptz,
  sig        text not null
);
alter table public.qr_tokens enable row level security;
create index qr_tokens_profile_idx on public.qr_tokens (profile_id, purpose, ref);
create unique index qr_tokens_live_code_key on public.qr_tokens (purpose, code)
  where used_at is null;

-- ────────────────────── Referral ────────────────────────────────

create table public.referral_links (
  id         uuid primary key default gen_random_uuid(),
  code       text not null unique,
  inviter_id uuid not null references public.profiles (id) on delete cascade,
  created_at timestamptz not null default now()
);
alter table public.referral_links enable row level security;
create index referral_links_inviter_idx on public.referral_links (inviter_id);

create table public.referral_claims (
  id          bigint generated always as identity primary key,
  link_id     uuid not null references public.referral_links (id) on delete cascade,
  inviter_id  uuid not null references public.profiles (id) on delete cascade,
  invitee_id  uuid not null references public.profiles (id) on delete cascade,
  status      text not null default 'PENDING'
                check (status in ('PENDING', 'CONFIRMED', 'REJECTED')),
  claimed_at  timestamptz not null default now(),
  confirmed_at timestamptz,
  unique (invitee_id)
);
alter table public.referral_claims enable row level security;

-- ─────────────────── Təhlükəsizlik / moderasiya ──────────────────

create table public.reports (
  id                text primary key default public.ulid(),
  reporter_id       uuid references public.profiles (id) on delete cascade,
  target_type       text not null check (target_type in ('USER', 'EVENT', 'VENUE', 'REVIEW')),
  target_profile_id uuid references public.profiles (id) on delete cascade,
  target_event_id   text references public.events (id) on delete cascade,
  target_venue_id   text references public.venues (id) on delete cascade,
  target_review_id  text,
  reason            text not null,
  note              text not null default '',
  status            text not null default 'OPEN'
                      check (status in ('OPEN', 'RESOLVED', 'DISMISSED')),
  created_at        timestamptz not null default now()
);
alter table public.reports enable row level security;
create index reports_status_idx on public.reports (status, created_at);

create table public.admin_actions (
  id          text primary key default public.ulid(),
  actor_id    uuid references public.profiles (id) on delete set null,
  action      text not null,
  target_type text,
  target_id   text,
  note        text not null default '',
  created_at  timestamptz not null default now()
);
alter table public.admin_actions enable row level security;

create table public.rate_limit_buckets (
  bucket_key   text primary key,
  window_start timestamptz not null,
  window_end   timestamptz not null,
  hit_count    int not null default 0,
  updated_at   timestamptz not null default now()
);
alter table public.rate_limit_buckets enable row level security;

create table public.activity_log (
  id          bigint generated always as identity primary key,
  profile_id  uuid references public.profiles (id) on delete cascade,
  category    text,
  action      text,
  entity_type text not null default '',
  entity_id   text not null default '',
  meta        jsonb not null default '{}',
  created_at  timestamptz not null default now()
);
alter table public.activity_log enable row level security;
create index activity_log_profile_idx on public.activity_log (profile_id, id desc);

create table public.analytics_events (
  id          bigint generated always as identity primary key,
  profile_id  uuid,
  session_id  text not null default '',
  event_name  text not null,
  screen      text not null default '',
  props       jsonb not null default '{}',
  app_version text not null default '',
  platform    text not null default 'android',
  created_at  timestamptz not null default now()
);
alter table public.analytics_events enable row level security;
create index analytics_events_created_idx on public.analytics_events (created_at);
create index analytics_events_name_idx on public.analytics_events (event_name, created_at);
create index analytics_events_profile_idx on public.analytics_events (profile_id, created_at);

-- ────────────────────── V2 ekosistem ────────────────────────────

create table public.user_notes (
  id          uuid primary key default gen_random_uuid(),
  user_id     uuid not null references public.profiles (id) on delete cascade,
  user_name   text not null default '',
  user_avatar text not null default '',
  text        varchar(60) not null,
  audience    text not null default 'friends'
                check (audience in ('friends', 'close_friends')),
  created_at  timestamptz not null default now(),
  expires_at  timestamptz not null default now() + interval '24 hours'
);
alter table public.user_notes enable row level security;
create index user_notes_expires_idx on public.user_notes (expires_at);

create table public.ship_shak_snaps (
  id                uuid primary key default gen_random_uuid(),
  sender_id         uuid not null references public.profiles (id) on delete cascade,
  sender_name       text not null default '',
  sender_avatar     text not null default '',
  media_url         text not null check (media_url like 'https://%'),
  caption           varchar(80) not null default '',
  linked_event_id   text references public.events (id) on delete set null,
  linked_venue_id   text references public.venues (id) on delete set null,
  allowed_viewer_ids uuid[] not null default '{}',
  viewed_by         jsonb not null default '[]',
  created_at        timestamptz not null default now(),
  expires_at        timestamptz not null
                     check (expires_at <= created_at + interval '24 hours')
);
alter table public.ship_shak_snaps enable row level security;
create index snaps_sender_idx on public.ship_shak_snaps (sender_id, created_at desc);
create index snaps_expires_idx on public.ship_shak_snaps (expires_at);

create table public.community_posts (
  id               text primary key default public.ulid(),
  author_id        uuid not null references public.profiles (id) on delete cascade,
  content_text     varchar(2000) not null,
  media_urls       jsonb not null default '[]',
  linked_event_id  text references public.events (id) on delete set null,
  linked_venue_id  text references public.venues (id) on delete set null,
  likes_count      int not null default 0,
  liked_by         uuid[] not null default '{}',
  replies_count    int not null default 0,
  reposts_count    int not null default 0,
  created_at       timestamptz not null default now()
);
alter table public.community_posts enable row level security;
create index community_posts_created_idx on public.community_posts (created_at desc);
create index community_posts_author_idx on public.community_posts (author_id, created_at desc);

create table public.community_post_replies (
  id          text primary key default public.ulid(),
  post_id     text not null references public.community_posts (id) on delete cascade,
  author_id   uuid not null references public.profiles (id) on delete cascade,
  body        varchar(1000) not null,
  created_at  timestamptz not null default now()
);
alter table public.community_post_replies enable row level security;
create index community_post_replies_post_idx on public.community_post_replies (post_id, created_at);
create index community_post_replies_author_idx on public.community_post_replies (author_id, created_at);

create table public.community_post_bookmarks (
  post_id    text not null references public.community_posts (id) on delete cascade,
  profile_id uuid not null references public.profiles (id) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (post_id, profile_id)
);
alter table public.community_post_bookmarks enable row level security;

-- ────────────────────── Media idarəetməsi (YENİ) ─────────────────
--
-- Storage obyekt köçürmə növbəsi. Növbəni RPC-lər doldurur (username
-- dəyişimi, event yaradılışı), M4 servisi gecikməsiz icra edir
-- (storage /move API) və `media_rewrite_refs` ilə istinadları yeniləyir.
--
--   kind='prefix' → old_path/new_path qovluq prefiksi (sonda '/');
--                     bütün obyektlər köçürülür (username rename)
--   kind='path'   → dəqiq obyekt yolu (event-media staging → slug)
--   kind='purge'  → old_path prefiksinə görə SİLİNİŞ (hesab ləğvi)

create table public.media_moves (
  id           bigint generated always as identity primary key,
  bucket       text not null check (bucket in
                 ('avatars', 'covers', 'event-media', 'snaps', 'posts')),
  kind         text not null default 'path' check (kind in ('path', 'prefix', 'purge')),
  old_path     text not null,
  new_path     text not null default '',
  status       text not null default 'PENDING'
                 check (status in ('PENDING', 'RUNNING', 'DONE', 'FAILED')),
  attempts     int  not null default 0,
  last_error   text not null default '',
  created_at   timestamptz not null default now(),
  processed_at timestamptz
);
alter table public.media_moves enable row level security;
create index media_moves_pending_idx on public.media_moves (id)
  where status in ('PENDING', 'RUNNING');
create index media_moves_status_idx on public.media_moves (status, created_at desc);

-- ────────────────────── Miqrasiya reyestri ───────────────────────
-- (_qoshul_migrations cədvəlini migrate_selfhost.sh ÖZÜ yaradır —
--  zəncir burada təkrar yaratmır, D-086 idempotensiya kontraktı.)

-- ═══════════════════════════════════════════════════════════════════
-- 0100_extensions.sql — Qoshul.az backend, SIFIRDAN YENİDƏNQURMA (v0.107)
--
-- Bu fayl: genişlənmələr (PostGIS, pgcrypto), ID/köməkçi funksiyalar.
-- Zəncir 0100-dan başlayır — 0000-0045 arxiv zəncirini ƏVƏZ edir.
-- Tətbiq qaydası: mövcud serverdə scripts/reset_selfhost.sh (tam sıfırlama)
-- VƏ YA yeni serverdə scripts/migrate_selfhost.sh.
-- ═══════════════════════════════════════════════════════════════════

-- PostGIS coğrafiyyası və pgcrypto (gen_random_bytes) — hamısı
-- `extensions` sxemasında (Supabase konvensiyası; RLS qarışmaz).
-- (Supabase platforması bu sxemanı özü yaradır; buradakı
-- create-if-not-exists təzə qurularda zəmanət verir.)
create schema if not exists extensions;
create extension if not exists postgis with schema extensions;
create extension if not exists pgcrypto with schema extensions;

-- ULID tipli unikal ID: 12 hex (epoch ms) + 14 təsadüfi hex = 26 simvol.
-- Cədvəllərdə default kimi istifadə olunur; vaxt-sıralıdır (kursorlar üçün).
create or replace function public.ulid() returns text
language sql volatile set search_path to public, extensions as $$
  select lpad(to_hex((extract(epoch from clock_timestamp()) * 1000)::bigint), 12, '0')
      || rpad(encode(extensions.gen_random_bytes(8), 'hex'), 14, md5(random()::text));
$$;

-- updated_at toxunma triggeri (events/profiles/reservations/venues).
create or replace function public.touch_updated_at() returns trigger
language plpgsql as $$
begin
  new.updated_at := now();
  return new;
end;
$$;

-- Azərbaycan transliterasiyası: mətndən [a-z0-9-] slug.
-- İstifadə: event slug-ları (media qovluq adları) və username törətmə.
create or replace function public.az_slugify(p_text text, p_max_len int default 40)
returns text
language plpgsql immutable as $$
declare
  s text;
begin
  s := lower(translate(coalesce(p_text, ''), 'əƏöÖüÜıİığĞşŞçÇ', 'eEoOuUiIigGsScC'));
  s := regexp_replace(s, '[^a-z0-9]+', '-', 'g');
  s := btrim(s, '-');
  if char_length(s) > p_max_len then
    s := btrim(left(s, p_max_len), '-');
  end if;
  return nullif(s, '');
end;
$$;

-- Azərbaycan tarixi (AZT = UTC+4, DST yoxdur) — gündəlik mükafat
-- açarları və streak hesabı üçün server tərəfli sərhəd.
create or replace function public.az_today() returns date
language sql stable as $$
  select ((now() at time zone 'utc') + interval '4 hours')::date;
$$;

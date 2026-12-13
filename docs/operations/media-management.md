# Media idarəetməsi (v0.111+)

## Qovluq konvensiyası

| Bucket | Yol | Nə |
|---|---|---|
| `avatars` | `avatars/{username}/avatar-{ts}.jpg` | profil şəkli |
| `avatars` | `avatars/{username}/photo-{ts}.jpg` | qalereya |
| `covers` | `covers/{username}/cover-{ts}.jpg` | profil cover |
| `snaps` | `snaps/{username}/snap-{ts}-{i}.jpg` | Şip-Şak (24 saat) |
| `posts` | `posts/{username}/post-{ts}-{i}.jpg` | icma paylaşımı |
| `event-media` | `event-media/{username}/staging-event-{ts}-{i}.jpg` | yükləmə (staging) |
| `event-media` | `event-media/e/{slug}/foto-01.jpg`, `video-01.mp4` | yekun tədbir media |

`slug` = `{YYYYMMDD}-{başlıq-slug}-{id6}` (məs. `20261220-icseriseher-gezintisi-a3f9c2`).

Qaydalar:
- İstifadəçi YALNIZ öz `uid`/`username` qovluğuna yaza bilər (storage
  siyasətləri, 0112). `event-media/e/…` yalnız service_role yaradır.
- Onboarding zamanı (username hələ yoxdursa) uid qovluğuna yüklənir;
  username təyin olunan kimi `media_moves` növbəsi hər şeyi birləşdirir.

## `media_moves` növbəsi

`save_profile` username dəyişəndə avtomatik `prefix` köçürmə sətirləri
yaradır ({uid}/ və {köhnə-username}/ → {yeni-username}/, bütün 5 bucket).
`create_event` staging obyektləri `path` sətirləri ilə `e/{slug}/`-a
daşıyır. Hesab silinməsi `purge` sətirləri yaradır.

M4 servisi (jobs dövrü, `src/media.rs`) hər keçiddə:
1. PENDING sətirləri götürür → RUNNING,
2. Storage API `/object/move` (və ya `/object/{key}` DELETE) icra edir,
3. `media_rewrite_refs(old, new)` RPC bütün DB istinadlarını yeniləyir
   (photo_urls, cover_image_key, events.media_urls/video_url, snaps,
   notes, posts), 4. statusu DONE/FAILED yazır.

Admin: `GET /m4/admin/media` — növbə statusu; `media_retry_move(id)`
RPC-u FAILED sətri yenidən PENDING edir; `media_orphans_scan()` istinadsız
köhnə obyektləri siyahılayır.

## Əməliyyat qeydləri

- Fayllar diskdə: `docker volume supabase_storage_data` →
  `/var/lib/storage/v1/{bucket}/…` (adlar DB-dəki ilə eynidir).
- Backup: storage volume + pg_dump birlikdə alınmalıdır.
- Username dəyişimi nəticəsində köhnə URL-lər M4 işləyənə qədər (~1
  dəq) yenidən yönlənmir — app hər açılışda `load_home`-dan təzə URL alır.

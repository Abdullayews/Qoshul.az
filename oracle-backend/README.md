# qoshul-oracle

Loop 79 — Qoshul.az backend-in Oracle-only yenidən yazılışı (sahib direktivi
2026-12-26). Supabase stack-i əvəzinə: axum + oracle crate (ODPI-C).

## Struktur
- `src/db.rs` — DbProvider trait (bütün modullar bu interfeyslə danışır)
- `src/mem_db.rs` — InMemoryProvider (CI/test: Oracle Client tələb etmir)
- `src/oracle_db.rs` — REAL Oracle (feature `oracle-db`, spawn_blocking)
- `src/auth.rs` — argon2 + JWT (GoTrue əvəzi)
- `src/chat.rs` — /chat/send + /chat/history (qaydalar SERVERDƏ)
- `sql/001_init.sql` — DDL + CHAT_PKG (rate-limit/spam paketi)

## Test (Oracle lazım deyil)
```
cargo test
```

## REAL Oracle deploy (VPS)
```
docker run -d --name oracle-xe ... container-registry.oracle.com/database/free
sqlplus system @ sql/001_init.sql
ORACLE_USER=... ORACLE_PASSWORD=... cargo run --features oracle-db
```

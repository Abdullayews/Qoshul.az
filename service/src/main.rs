//! Qoshul.az M4 mikroservisi — bin (D-082). Lib: qoshul_service.

use qoshul_service::config::Config;
use qoshul_service::fcm::FcmSender;
use qoshul_service::supabase::SupabaseClient;
use qoshul_service::{build_router, AppState};
use std::sync::Arc;

#[tokio::main]
async fn main() {
    let cfg = Config::from_env();
    let db = Arc::new(SupabaseClient::new(
        &cfg.supabase_url,
        &cfg.service_role_key,
    ));
    let fcm = Arc::new(FcmSender::new(&cfg.fcm_service_account));
    let admin_token = std::env::var("ADMIN_TOKEN")
        .ok()
        .filter(|v| !v.is_empty())
        .unwrap_or_else(|| "PLACEHOLDER".into());

    // D-191: Google OAuth doğrulama (GOOGLE_CLIENT_IDS + GoogleVerifier)
    // SİLİNDİ — auth mərkəzi Supabase-dir; app Google id_token-ı birbaşa
    // GoTrue signInWith(IDToken) ilə təsdiqləyir. Rust-da ayrıca Google
    // OAuth backend qadağandır (sahib direktivi, 2026-11-29).
    // GoTrue admin: YALNIZ token doğrulama (/ai/chat auth) — istifadəçi
    // yaratma/sessiya açma metodu yoxdur (D-191).
    // SUPABASE_URL=http://api-gw:8000 oldugundan auth servisine birbasa
    // (http://supabase-auth:9999) gedirik — Envoy'e ehtiyac yoxdur.
    let google_web_client_id = std::env::var("GOOGLE_WEB_CLIENT_ID")
        .ok()
        .filter(|v| !v.is_empty() && v != "PLACEHOLDER");
    let gotrue_admin = if cfg.supabase_ready() {
        let auth_base = std::env::var("GOTRUE_ADMIN_URL")
            .unwrap_or_else(|_| "http://supabase-auth:9999".into());
        Some(Arc::new(qoshul_service::auth::GoTrueAdmin::new(
            &auth_base,
            &cfg.service_role_key,
        )))
    } else {
        None
    };

    let state = Arc::new(AppState {
        db,
        fcm,
        admin_token,
        cfg: cfg.clone(),
        google_web_client_id,
        gotrue_admin,
    });

    // Job dövrü (cron əvəzinə interval — hər tur idempotentdir)
    {
        let st = state.clone();
        tokio::spawn(async move {
            loop {
                tokio::time::sleep(st.cfg.jobs_interval).await;
                let now = chrono::Utc::now();
                match qoshul_service::jobs::run_reminders(st.db.as_ref(), st.fcm.as_ref(), now)
                    .await
                {
                    Ok(n) if n > 0 => println!("[jobs] reminders: {n} göndərildi"),
                    Ok(_) => {}
                    Err(e) => eprintln!("[jobs] reminders xətası: {e}"),
                }
                match qoshul_service::jobs::run_moderation(st.db.as_ref()).await {
                    Ok((d, a, x)) if d + a + x > 0 => {
                        println!(
                            "[jobs] moderasiya: {d} dismissed, {a} approved, {x} kupon expired"
                        )
                    }
                    Ok(_) => {}
                    Err(e) => eprintln!("[jobs] moderasiya xətası: {e}"),
                }
                // Loop 33 (0018): hesab silmə cron-u — 14 günü keçən
                // deletion_scheduled_at profilləri qalıcı silinir
                match qoshul_service::jobs::run_account_deletion(st.db.as_ref()).await {
                    Ok(n) if n > 0 => println!("[jobs] hesab silmə: {n} profil qalıcı silindi"),
                    Ok(_) => {}
                    Err(e) => eprintln!("[jobs] hesab silmə xətası: {e}"),
                }
                // V2 (Addım 2): 24 saatı bitmiş qeydlər + Şip-Şak snapları
                match qoshul_service::jobs::run_ecosystem_purge(st.db.as_ref()).await {
                    Ok((n, s)) if n + s > 0 => {
                        println!("[jobs] ekosistem təmizliyi: {n} qeyd, {s} snap silindi")
                    }
                    Ok(_) => {}
                    Err(e) => eprintln!("[jobs] ekosistem təmizliyi xətası: {e}"),
                }
                // v0.111: media_moves növbəsi — username dəyişimi / event-slug
                // köçürmələri / hesab-purge faylları (storage API + ref rewrite)
                let rep = qoshul_service::media::run_media_job(
                    &st.cfg.supabase_url,
                    &st.cfg.service_role_key,
                )
                .await;
                if rep.processed > 0 {
                    println!(
                        "[jobs] media: {} əməliyyat ({} köçürülüb, {} silinib, {} xəta)",
                        rep.processed, rep.moved, rep.purged, rep.failed
                    );
                }
            }
        });
    }

    let app = build_router(state.clone());
    let addr = format!("0.0.0.0:{}", cfg.port);
    println!(
        "qoshul-service {addr} — supabase: {}, fcm: {}, admin: {}",
        cfg.supabase_ready(),
        state.fcm.enabled(),
        state.admin_ok()
    );
    let listener = tokio::net::TcpListener::bind(addr).await.unwrap();
    axum::serve(listener, app).await.unwrap();
}

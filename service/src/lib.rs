//! Qoshul.az M4 mikroservisi (D-082) — axum 0.8.9 (lib).
//!
//! PLACEHOLDER konfiq (D-079): /health və sxematik cavablar; DB/FCM
//! əməliyyatları degrade — crash YOX.
//!
//! Endpointlər:
//!   GET  /health
//!   POST /jobs/reminders/run     (idempotent — DB sütunları)
//!   POST /jobs/moderation/run
//!   POST /jobs/deletion/run       (Loop 33: 14g keçmiş hesabları qalıcı silir)
//!   GET  /admin/reports?status=   (X-Admin-Token: ADMIN_TOKEN env)
//!   POST /admin/reports/{id}      {action: RESOLVED|DISMISSED}
//!   POST /admin/profiles/{id}     {days, reason} | {unrestrict: true}
//!   POST /admin/reviews/{id}      {approve: bool}
//!   GET  /admin/actions
//!   GET  /admin-ui                (Loop 83: web idarə paneli — statik HTML)

pub mod admin;
pub mod ai_chat;
pub mod auth;
pub mod chat_send;
pub mod config;
mod crash;
pub mod fcm;
pub mod jobs;
pub mod mail;
pub mod supabase;

pub use config::Config;

use axum::http::StatusCode;
use axum::response::IntoResponse;
use axum::routing::{get, post};
use axum::{Json, Router};
use serde_json::json;
use std::sync::Arc;

pub struct AppState {
    pub db: Arc<dyn supabase::SupabaseRest>,
    pub fcm: Arc<fcm::FcmSender>,
    pub admin_token: String,
    pub cfg: Config,
    /// D-156: WEB tipli klient ID — /config ilə APK-ya dinamik ötürülür
    /// (istifadəçi Console-da ID yaratdıqda yeni APK tələb olunmur).
    pub google_web_client_id: Option<String>,
    /// D-187/D-191: GoTrue admin API — YALNIZ access token doğrulama
    /// (`GET /user`). İstifadəxi yaratma/sessiya açma D-191-də silindi:
    /// auth mərkəzi Supabase-dir, Rust ayrıca auth backend DEYİL.
    pub gotrue_admin: Option<Arc<auth::GoTrueAdmin>>,
}

impl AppState {
    /// ADMIN_TOKEN PLACEHOLDER-dır → panel qapalı (yalnız /health açıq).
    pub fn admin_ok(&self) -> bool {
        self.admin_token != "PLACEHOLDER" && !self.admin_token.is_empty()
    }
}

/// Sabit-vaxt müqayisə (timing attack qarşısı) — admin.rs ilə eyni semantika.
pub(crate) fn constant_time_eq(a: &str, b: &str) -> bool {
    if a.len() != b.len() {
        return false;
    }
    a.bytes()
        .zip(b.bytes())
        .fold(0u8, |acc, (x, y)| acc | (x ^ y))
        == 0
}

/// F7 (audit 2026-11-14): /jobs/* və /admin/* üçün ORTAQ token qoruması.
/// Köhnə layoutda job route-ları heç bir auth qatından keçmirdi — servis
/// 0.0.0.0-a bind olunduğundan xarici tetikləmə mümkün idi. Middleware
/// hər iki qrupu əhatə edir; /health açıq qalır (D-082 degrade kontraktı).
async fn require_admin_token(
    axum::extract::State(st): axum::extract::State<Arc<AppState>>,
    req: axum::extract::Request,
    next: axum::middleware::Next,
) -> axum::response::Response {
    let ok = st.admin_ok()
        && req
            .headers()
            .get("x-admin-token")
            .and_then(|v| v.to_str().ok())
            .map(|v| constant_time_eq(v, &st.admin_token))
            .unwrap_or(false);
    if ok {
        next.run(req).await
    } else {
        (StatusCode::FORBIDDEN, Json(json!({"error": "FORBIDDEN"}))).into_response()
    }
}

pub fn build_router(state: Arc<AppState>) -> Router {
    // F7: /health AÇIQ qalır (D-082 degrade kontraktı — CI health yoxlaması
    // token göndərmir); /jobs/* və /admin/* ümumi token qoruması altında.
    // İki ayrı sub-router birləşdirilir — route_layer yalnız qorunana düşür.
    let public_routes = Router::new()
        .route("/health", get(health))
        // §9.6 (delivery spec): liveness/readiness ayrımı — /health
        // uyğunluq üçün qalır (D-082 degrade kontraktı, CI 200 gözləyir);
        // /health/live = proses diridir; /health/ready = qorunan
        // marşrutlar qəbul edilə bilər (supabase + admin konfiqi).
        .route("/health/live", get(health_live))
        .route("/health/ready", get(health_ready))
        // D-191: /auth/google/verify SİLİNDİ — Google id_token doğrulaması
        // artıq YALNIZ Supabase GoTrue-da (app → signInWith(IDToken));
        // Rust ayrıca Google OAuth backend OLMAMALI (sahib direktivi).
        // D-156: dinamik klient konfiqi — google_web_client_id APK-ya
        // build-time deyil, run-time ötürülür (28444 xətası çözümü).
        .route("/config", get(auth::public_config))
        // D-187 (sahib direktivi: Gemini API məntiqi): „Qoşa“ proksi —
        // açar ai_api_keys cədvəlində (yalnız M4 oxuyur), JWT qorumalı.
        .route("/ai/chat", post(ai_chat::ai_chat))
        // Loop 77 (sahib direktivi): „mesaj göndərmə sistemi üçün bizim
        // serverdə xüsusi bir sistem yarat“ — JWT GoTrue-da doğrulanır,
        // chat_send RPC service-role ilə (qaydalar serverdə qalır)
        .route("/chat/send", post(chat_send::chat_send))
        // Loop 65: crash report qəbulu (anonim + JWT-lı; app-in
        // növbəti-açılış yükləmə axını) — DB-yə yazır.
        .route("/crash", post(crash::crash_report))
        // Loop 83 (sahib direktivi: „backendi apkdan əlavə webdən də idarə
        // edə bilmək üçün web projesi başlat“): WEB İDARƏ PANELİ — tək
        // self-contained HTML (inline CSS/JS, build addımı YOX) Rust
        // binary-nin ÖZÜNDƏN servis edilir (include_str! — Docker imajına
        // əlavə fayl qatmanı lazım deyil). Səhifənin YÜKLƏNMƏSİ açıqdır
        // (yalnız statik shell); bütün data əməliyyatları /admin/* və
        // /jobs/* route-larına gedir və x-admin-token qorumasından keçir.
        // CORS lazım DEYİL: panel də, API də eyni origin-dən (m4) xidmət
        // olunur — brauzer cross-origin sorğu göndərmir.
        .route(
            "/admin-ui",
            get(|| async {
                (
                    [(axum::http::header::CONTENT_TYPE, "text/html; charset=utf-8")],
                    include_str!("../static/admin-ui.html"),
                )
            }),
        )
        .with_state(state.clone());
    let protected_routes = Router::new()
        .route("/jobs/reminders/run", post(run_reminders_now))
        .route("/jobs/moderation/run", post(run_moderation_now))
        // Loop 33 (0018): 14 günlük gözləməsi keçmiş hesabları qalıcı silən
        // cron işi — manual tetikləmə üçün açıq endpoint (job dövrü də çağırır).
        .route("/jobs/deletion/run", post(run_deletion_now))
        .route("/admin/reports", get(admin::list_reports))
        .route("/admin/reports/{id}", post(admin::resolve_report))
        .route("/admin/profiles/{id}", post(admin::restrict_profile))
        .route("/admin/reviews/{id}", post(admin::moderate_review))
        .route("/admin/actions", get(admin::list_actions))
        .route_layer(axum::middleware::from_fn_with_state(
            state.clone(),
            require_admin_token,
        ))
        .with_state(state);
    public_routes.merge(protected_routes)
}

/// §9.6 Liveness — proses cavab verirmi? (konfiqdən asılı deyil, həmişə 200)
async fn health_live() -> impl IntoResponse {
    (
        StatusCode::OK,
        Json(json!({
            "ok": true,
            "service": "qoshul-m4",
            "version": env!("CARGO_PKG_VERSION"),
        })),
    )
}

/// §9.6 Readiness — qorunan marşrutlar (/jobs/*, /admin/*) təhlükəsiz
/// qəbul edilə bilərmi? Core asılılıqlar: supabase konfiqi + admin token.
/// Konfiq yoxdursa 503 (dürüst readiness — D-082 degrade kontraktı yalnız
/// /health və /health/live üçün keçərlidir). Sirləri açmır — yalnız status.
async fn health_ready(
    axum::extract::State(st): axum::extract::State<Arc<AppState>>,
) -> impl IntoResponse {
    let supabase = st.cfg.supabase_ready();
    let admin = st.admin_ok();
    let body = json!({
        "ok": supabase && admin,
        "service": "qoshul-m4",
        "version": env!("CARGO_PKG_VERSION"),
        "checks": {
            "supabase": supabase,
            "admin_api": admin,
            "fcm": st.fcm.enabled(),
        },
    });
    if supabase && admin {
        (StatusCode::OK, Json(body))
    } else {
        (StatusCode::SERVICE_UNAVAILABLE, Json(body))
    }
}

async fn health(
    axum::extract::State(st): axum::extract::State<Arc<AppState>>,
) -> impl IntoResponse {
    (
        StatusCode::OK,
        Json(json!({
            "ok": true,
            "service": "qoshul-m4",
            "version": env!("CARGO_PKG_VERSION"),
            "supabase": if st.cfg.supabase_ready() { "CONFIGURED" } else { "PLACEHOLDER" },
            "fcm": if st.fcm.enabled() { "CONFIGURED" } else { "PLACEHOLDER" },
            "admin_api": if st.admin_ok() { "CONFIGURED" } else { "PLACEHOLDER" },
        })),
    )
}

async fn run_reminders_now(
    axum::extract::State(st): axum::extract::State<Arc<AppState>>,
) -> axum::response::Response {
    let now = chrono::Utc::now();
    match jobs::run_reminders(st.db.as_ref(), st.fcm.as_ref(), now).await {
        Ok(n) => (StatusCode::OK, Json(json!({"reminders_sent": n}))).into_response(),
        Err(e) => (StatusCode::BAD_GATEWAY, Json(json!({"error": e}))).into_response(),
    }
}

async fn run_moderation_now(
    axum::extract::State(st): axum::extract::State<Arc<AppState>>,
) -> axum::response::Response {
    match jobs::run_moderation(st.db.as_ref()).await {
        Ok((d, a, x)) => (
            StatusCode::OK,
            Json(json!({"dismissed": d, "approved": a, "coupons_expired": x})),
        )
            .into_response(),
        Err(e) => (StatusCode::BAD_GATEWAY, Json(json!({"error": e}))).into_response(),
    }
}

/// Loop 33 (0018): purge_scheduled_accounts — 14 günü keçmiş silinmə
/// istəyli profilləri qalıcı silir (storage + auth.users CASCADE).
async fn run_deletion_now(
    axum::extract::State(st): axum::extract::State<Arc<AppState>>,
) -> axum::response::Response {
    match jobs::run_account_deletion(st.db.as_ref()).await {
        Ok(n) => (StatusCode::OK, Json(json!({"accounts_purged": n}))).into_response(),
        Err(e) => (StatusCode::BAD_GATEWAY, Json(json!({"error": e}))).into_response(),
    }
}

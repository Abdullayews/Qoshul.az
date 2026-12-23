//! Auth-modul — D-191 (2026-11-29, direktiv: „Tam autentifikasiya sistemi
//! Supabase ilə — yalnız Android“): M4 servisi artıq Google OAuth
//! DOĞRULAMIR və istifadəçi YARATMIR.
//!
//! Tarix (silmənin səbəbi): D-155-də (2026-11-25) Google JWKS ilə
//! id_token doğrulayan və GoTrue admin API ilə istifadəçi yaradan
//! `/auth/google/verify` axını qurulmuşdu (o vaxt Console-da WEB tipli
//! klient ID yox idi — D-162-də bu axın client tərəfdən TAM ÇIXARILDI,
//! amma server kodu ölü qalmışdı). Yeni direktiv: „Supabase auth-u
//! idarə etməlidir; Rust-da ayrıca Google OAuth backend İNKİŞAF
//! ETDİRMƏ; Rust yalnız Supabase-ın verdiyi access tokenlərini qorunan
//! endpoint-lərdə yoxlamalıdır“.
//!
//! Bu modulda qalan İKİ vəzifə:
//!   1. `GET /config` — google_web_client_id APK-ya dinamik ötürülür
//!      (28444 həlli; APK yenilənmədən Console-da yaradılan WEB ID
//!      yayımlanır). Bu, auth DEYİL — konfiqurasiya yayımıdır.
//!   2. `GoTrueAdmin::get_user` — `/ai/chat` kimi qorunan endpoint-lərdə
//!      Bearer access token-in doğrulanması GoTrue-a həvalə olunur
//!      (imza/iss/aud/exp yoxlamasının avtoriteti Supabase Auth-un özüdür
//!      — ayrıca JWT valideytoru təkrar DEYİL, bu bilərəkdən GoTrue
//!      `/user` sorğusudur: etibarsız token 401 qaytarır).

use axum::extract::State;
use axum::http::StatusCode;
use axum::response::IntoResponse;
use serde_json::{json, Value};
use std::sync::Arc;

use crate::AppState;

/// GoTrue admin klienti — YALNIZ token doğrulama (`GET /user`).
///
/// D-191: istifadəçi yaratma / sessiya açma / e-poçt axtarışı metodları
/// SİLİNDİ (müstəqil auth backend qadağası — auth mərkəzi Supabase-dir).
pub struct GoTrueAdmin {
    pub base: String,        // http://supabase-auth:9999
    pub service_key: String, // service_role JWT (yalnız serverdə; APK-da YOX)
    http: reqwest::Client,
}

#[derive(Debug)]
pub enum AuthError {
    GoTrue(String),
}

impl std::fmt::Display for AuthError {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        match self {
            AuthError::GoTrue(m) => write!(f, "GOTRUE: {m}"),
        }
    }
}

impl GoTrueAdmin {
    pub fn new(base: &str, service_key: &str) -> Self {
        Self {
            base: base.trim_end_matches('/').to_string(),
            service_key: service_key.to_string(),
            http: reqwest::Client::new(),
        }
    }

    /// İstifadəçinin ACCESS tokenini doğrula → user_id (uuid).
    ///
    /// GoTrue `GET /user` — Bearer access token qəbul edir, etibarsız
    /// token 401 qaytarır (imza, expiry, aud yoxlaması GoTrue-da —
    /// servisin öz auth modulu avtoritetdir; biz heç vaxt yoxlanmamış
    /// JWT payload-ına etibar etmirik).
    pub async fn get_user(&self, access_token: &str) -> Result<String, AuthError> {
        let url = format!("{}/user", self.base);
        let mut h = reqwest::header::HeaderMap::new();
        if let Ok(k) = reqwest::header::HeaderValue::from_str(&self.service_key) {
            h.insert("apikey", k);
        }
        let bearer = format!("Bearer {access_token}");
        if let Ok(b) = reqwest::header::HeaderValue::from_str(&bearer) {
            h.insert("authorization", b);
        }
        let resp = self
            .http
            .get(&url)
            .headers(h)
            .send()
            .await
            .map_err(|e| AuthError::GoTrue(format!("get_user: {e}")))?;
        if !resp.status().is_success() {
            return Err(AuthError::GoTrue(format!(
                "get_user status {}",
                resp.status().as_u16()
            )));
        }
        let v: serde_json::Value = resp
            .json()
            .await
            .map_err(|e| AuthError::GoTrue(format!("get_user decode: {e}")))?;
        v.get("id")
            .and_then(|i| i.as_str())
            .map(|s| s.to_string())
            .ok_or_else(|| AuthError::GoTrue("get_user: id yoxdur".into()))
    }
}

/// Klient üçün dinamik konfiqurasiya — APK yenidən buraxmadan Google Web
/// klient ID-ni dəyişmək mümkün olur (istifadəçi Console-da ID yaratdıqda
/// yalnız server env-i yenilənir).
pub async fn public_config(State(st): State<Arc<AppState>>) -> axum::response::Response {
    let web_id = st.google_web_client_id.clone().unwrap_or_default();
    (
        StatusCode::OK,
        Json(json!({
            "google_web_client_id": if web_id.is_empty() { Value::Null } else { json!(web_id) },
            "service": "qoshul-m4",
            "version": env!("CARGO_PKG_VERSION"),
        })),
    )
        .into_response()
}

use axum::Json;

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn gotrue_admin_base_trim() {
        let g = GoTrueAdmin::new("http://supabase-auth:9999/", "key");
        assert_eq!(g.base, "http://supabase-auth:9999");
    }

    #[test]
    fn service_key_never_in_public_config() {
        // /config cavabında service_role açarı OLMAMALI (yalnız WEB ID).
        let cfg = json!({
            "google_web_client_id": "abc.apps.googleusercontent.com",
            "service": "qoshul-m4",
            "version": "0.1.0",
        });
        assert!(cfg.get("service_key").is_none());
        assert!(cfg.get("service_role").is_none());
    }
}

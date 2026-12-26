//! Konfiqurasiya — bütün dəyərlər ENV-dən (hardcode YOX — ODPI-C
//! dərsi: credentials yalnız environment).

use serde_json::json;

#[derive(Clone, Debug)]
pub struct Config {
    pub port: u16,
    pub db_user: String,
    pub db_password: String,
    pub db_conn: String, // host:port/service
    pub jwt_secret_hex: String,
    pub jwt_expiry_secs: i64,
    pub refresh_expiry_secs: i64,
    pub google_web_client_id: Option<String>,
}

impl Config {
    pub fn from_env() -> Self {
        Self {
            port: env_or("PORT", "8081").parse().unwrap_or(8081),
            db_user: env_or("ORACLE_USER", "qoshul"),
            db_password: env_or("ORACLE_PASSWORD", ""),
            db_conn: env_or("ORACLE_CONN", "localhost:1521/FREEPDB1"),
            jwt_secret_hex: env_or("JWT_SECRET_HEX", ""),
            jwt_expiry_secs: env_or("JWT_EXPIRY_SECS", "900").parse().unwrap_or(900),
            refresh_expiry_secs: env_or("REFRESH_EXPIRY_SECS", "2592000")
                .parse()
                .unwrap_or(2592000),
            google_web_client_id: std::env::var("GOOGLE_WEB_CLIENT_ID").ok(),
        }
    }
}

pub fn env_or(key: &str, default: &str) -> String {
    std::env::var(key).unwrap_or_else(|_| default.to_string())
}

/// GET /config — APK-ya dinamik klient ID (M4 pariteti).
pub async fn public_config(
    axum::extract::State(st): axum::extract::State<crate::state::AppState>,
) -> axum::Json<serde_json::Value> {
    axum::Json(json!({
        "google_web_client_id": st.cfg.google_web_client_id,
        "issuer": "qoshul-oracle",
    }))
}

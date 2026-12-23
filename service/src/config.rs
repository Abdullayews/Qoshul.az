//! M4 (D-082): konfiqurasiya — BÜTÜN dəyərlər PLACEHOLDER ilə başlayır
//! (istifadəçi direktivi: „keçici placeholder qoy"). Service PLACEHOLDER
//! halında DEQRADE işləyir: FCM söndürülür, Supabase əməliyyatları xəta
//! qaytarır — amma /health və admin API sxematik cavab verir; crash YOX.

use std::time::Duration;

pub const PLACEHOLDER: &str = "PLACEHOLDER";

#[derive(Debug, Clone)]
pub struct Config {
    /// 0.0.0.0:8080 (container) — PORT env ilə dəyişilir.
    pub port: u16,
    pub supabase_url: String,
    /// YALNız mikroservisdə istifadə olunur — tətbiqə heç vaxt düşmür.
    pub service_role_key: String,
    /// FCM service-account JSON (PLACEHOLDER → push söndürülür).
    pub fcm_service_account: String,
    /// Loop 31: Brevo mail API açarı (PLACEHOLDER → mail söndürülür;
    /// inteqrasiya nöqtəsi src/mail.rs).
    pub brevo_api_key: String,
    /// Jobların işə düşmə periodu (cron əvəzinə interval — sadə determinizm).
    pub jobs_interval: Duration,
}

impl Config {
    pub fn from_env() -> Self {
        Self {
            port: env_or("PORT", "8080").parse().unwrap_or(8080),
            supabase_url: env_or("SUPABASE_URL", PLACEHOLDER),
            service_role_key: env_or("SUPABASE_SERVICE_ROLE_KEY", PLACEHOLDER),
            // Loop 65b: FCM service-account JSON iki mənbədən oxuna bilir:
            //   1) FCM_SERVICE_ACCOUNT_JSON env (dotenv '+' işarəsində çökür
            //      — private_keydə '+', '$' işarələri var);
            //   2) FCM_JSON_FILE faylı (docker mount /fcm.json) — etibarlı yol.
            fcm_service_account: match std::env::var("FCM_JSON_FILE") {
                Ok(path) if !path.is_empty() => {
                    std::fs::read_to_string(&path).unwrap_or_else(|_| PLACEHOLDER.to_string())
                }
                _ => env_or("FCM_SERVICE_ACCOUNT_JSON", PLACEHOLDER),
            },
            brevo_api_key: env_or("BREVO_API_KEY", PLACEHOLDER),
            jobs_interval: Duration::from_secs(
                env_or("JOBS_INTERVAL_SECS", "60").parse().unwrap_or(60),
            ),
        }
    }

    pub fn supabase_ready(&self) -> bool {
        self.supabase_url != PLACEHOLDER && self.service_role_key != PLACEHOLDER
    }

    pub fn fcm_ready(&self) -> bool {
        self.fcm_service_account != PLACEHOLDER
    }

    /// Loop 31: Brevo transactional mail hazırdırmı?
    pub fn brevo_ready(&self) -> bool {
        self.brevo_api_key != PLACEHOLDER
    }
}

fn env_or(key: &str, default: &str) -> String {
    std::env::var(key)
        .ok()
        .filter(|v| !v.is_empty())
        .unwrap_or_else(|| default.to_string())
}

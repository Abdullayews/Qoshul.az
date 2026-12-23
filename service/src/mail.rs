//! BREVO MAIL — İNTEQRASİYA NÖQTƏSİ (Loop 31, sahib direktivi 2026-12-04:
//! „google ads və brevo mail əlavə olunacaq sonradan“).
//!
//! Bu modul SONRADAN Brevo (Sendinblue) REST API-si qoşulanda aktivləşəcək.
//! Hazırda: `send_transactional()` degrade olunur (`MailError::NotConfigured`)
//! — çağırış axını pozulmur, xəta səssiz udulur.
//!
//! BREVO QOŞULANDA (addımlar):
//!   1. `.env.m4` → `BREVO_API_KEY=<xüsusi açar>` (infra/selfhost/.env.example
//!      və service/.env.example artıq PLACEHOLDER sətri gözləyir).
//!   2. Bu faylda `send_transactional` gövdəsindəki İNTEQRASİYA NÖQTƏSİ
//!      blokunu aç: POST https://api.brevo.com/v3/smtp/email
//!      (header: `api-key`, body: sender/to/subject/htmlContent).
//!   3. İstifadə yerləri ( hazırda NotConfigured → no-op ):
//!      - referral təsdiqi bildirişi (0015 confirm_referral — indi DB-only)
//!      - OTP e-poçtları (GoTrue SMTP Brevo SMTP-nə yönəldilir:
//!        GOTRUE_SMTP_HOST=smtp-relay.brevo.com, port 587, GOTRUE_SMTP_USER/
//!        PASS = Brevo SMTP açarları, GOTRUE_MAILER_TEMPLATES_* → {{ .Token }}
//!        şablonları — recovery/signup kodları KOD kimi çatır).
//!
//! QEYD: OTP kodlarının e-poçta KOD kimi getməsi üçün GoTrue recovery/signup
//! şablonlarında {{ .ConfirmationURL }} yerinə {{ .Token }} olmalıdır
//! (selfhost: infra/selfhost/README.md „OTP şablonları“ bölməsi).

use serde_json::json;

/// Brevo mail xətası — NotConfigured = hələ qoşulmayıb (degrade).
#[derive(Debug)]
pub enum MailError {
    /// BREVO_API_KEY hələ PLACEHOLDER/dolmayıb — göndərmə YOX.
    NotConfigured,
    /// Brevo API xətası (status + gövdə).
    Api(u16, String),
}

impl std::fmt::Display for MailError {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        match self {
            MailError::NotConfigured => write!(f, "BREVO_NOT_CONFIGURED"),
            MailError::Api(code, body) => write!(f, "BREVO_API_{code}: {body}"),
        }
    }
}

/// Brevo transactional e-poçt göndərişi.
///
/// HAZIRDA (inteqrasiya nöqtəsi): açar PLACEHOLDER olanda `NotConfigured`
/// qaytarır — heç bir HTTP çağırışı getmir. Brevo qoşulanda aşağıdakı
/// İNTEQRASİYA NÖQTƏSİ blokunu doldur (reqwest burada asılılıqdadır —
/// ai_chat.rs ilə eyni client patterni).
pub async fn send_transactional(
    http: Option<&reqwest::Client>,
    api_key: &str,
    to_email: &str,
    to_name: &str,
    subject: &str,
    html: &str,
) -> Result<(), MailError> {
    if api_key.is_empty() || api_key == crate::config::PLACEHOLDER {
        return Err(MailError::NotConfigured);
    }
    let http = match http {
        Some(c) => c,
        None => return Err(MailError::NotConfigured),
    };

    // ═══ İNTEQRASİYA NÖQTƏSİ (Brevo REST API v3): ═══
    // POST https://api.brevo.com/v3/smtp/email
    //   headers: { "api-key": api_key, "content-type": "application/json",
    //              "accept": "application/json" }
    //   body: { "sender": {"name": "Qoshul.az", "email": "no-reply@qoshul.az"},
    //           "to": [{"email": to_email, "name": to_name}],
    //           "subject": subject, "htmlContent": html }
    let body = json!({
        "sender": {"name": "Qoshul.az", "email": "no-reply@qoshul.az"},
        "to": [{"email": to_email, "name": to_name}],
        "subject": subject,
        "htmlContent": html,
    });
    let resp = http
        .post("https://api.brevo.com/v3/smtp/email")
        .header("api-key", api_key)
        .header("content-type", "application/json")
        .header("accept", "application/json")
        .json(&body)
        .send()
        .await
        .map_err(|e| MailError::Api(0, e.to_string()))?;
    let status = resp.status().as_u16();
    if (200..300).contains(&status) {
        Ok(())
    } else {
        let text = resp.text().await.unwrap_or_default();
        Err(MailError::Api(status, text))
    }
}

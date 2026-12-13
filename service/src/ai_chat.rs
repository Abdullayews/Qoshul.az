//! D-187 (sahib direktivi: „sistemdə Gemini API məntiqi əlavə et … keyi
//! databasedə saxla“): „Qoşa“ köməkçisi üçün GEMINI PROKSİ.
//!
//! Axın: app → `POST /ai/chat` (Bearer = istifadəçinin Supabase JWT-si)
//! → M4: (1) JWT imzası GoTrue üzərində doğrulanır (admin getUser),
//! (2) Gemini açarı `public.ai_api_keys` cədvəlindən oxunur (yalnız
//! M4 service-role konteksti oxuya bilir — RLS klient rollarına bağlı;
//! açar klientə HEÇ VAXT qayıtmır), (3) Gemini generateContent çağırılır,
//! (4) cavab mətni `{"reply": "..."}` formatında qayıdır.
//!
//! Degrade kontraktı (D-082): açar yoxdursa / xəta olsa 503 + `{"error"}`
//! — app fallback RPC-yə (assistant_reply) düşür, crash YOX.

use crate::supabase::{RestError, SupabaseRest};
use axum::extract::State;
use axum::http::StatusCode;
use axum::response::IntoResponse;
use axum::Json;
use serde::Deserialize;
use serde_json::json;
use std::sync::Arc;

use crate::AppState;

/// Loop 18: bütün /ai/chat sorğuları üçün vahid HTTP klienti.
static GEMINI_HTTP: std::sync::OnceLock<reqwest::Client> = std::sync::OnceLock::new();

#[derive(Deserialize)]
pub struct AiChatRequest {
    pub query: String,
    /// 0047: SESSİYA YADDAŞI — klientin cari söhbətinin son mesajları
    /// (role: "user"|"model", content). YOXDURSA DB-dəki yaddaş oxunur.
    #[serde(default)]
    pub history: Option<Vec<ChatTurn>>,
}

#[derive(Deserialize, Clone)]
pub struct ChatTurn {
    pub role: String,
    pub content: String,
}

/// Gemini-yə göndəriləcək kontekst dərinliyi (son N mesaj).
const AI_CONTEXT_TURNS: usize = 12;

/// Gemini modeli — FALLBACK ZƏNCİRİ (D-187 testi, 2026-11-28):
/// `gemini-flash-lite-latest` (testdə STABİL cavab verdi), sonra
/// `gemini-flash-latest` və `gemma-4-26b-a4b-it` (503 „high demand“
/// hallarında ehtiyat). Hamısı eyni API + eyni açar; ListModels ilə
/// təsdiq: server regionunda mövcud generateContent modelləri.
const GEMINI_MODELS: [&str; 3] = [
    "gemini-flash-lite-latest",
    "gemini-flash-latest",
    "gemma-4-26b-a4b-it",
];
const GEMINI_URL_BASE: &str = "https://generativelanguage.googleapis.com/v1beta/models";

/// „Qoşa“ personajı — sistem təlimatı (Qoshul.az konteksti, Azərbaycan
/// dili, qısa dost cavabları). [TƏDBİR] JSON bloku kontraktı saxlanılır.
const QOSHA_SYSTEM_PROMPT: &str = concat!(
    "Sən „Qoşa“san — Qoshul.az Azərbaycan sosial platformasının köməkçi ",
    "asistanısan. Həmişə Azərbaycan dilində, isti və qısa cavab ver (2-4 ",
    "cümlə). İstifadəçilər maraqlarına görə yeni insanlarla tanış olur, ",
    "tədbir qurur və görüşür. Tədbir TƏKLİFİ lazım olsa, cavabın SONUNA ",
    "əlavə et: [TƏDBİR]{\"title\":\"...\",\"category\":\"...\",\"city\":",
    "\"Bakı\",\"date\":\"Bu gün|Sabah\",\"time\":\"18:00\",\"capacity\":",
    "10,\"price\":0,\"description\":\"...\"} — JSON Azərbaycan hərfləri ilə. ",
    "Təhlükəsizlik: şəxsi məlumat istəmə, tibbi/hüquqi məsləhət vermə, ",
    "görüş üçün ictimai yerlər tövsiyə et."
);

/// `POST /ai/chat` — Gemini proksi.
pub async fn ai_chat(
    State(st): State<Arc<AppState>>,
    headers: axum::http::HeaderMap,
    Json(body): Json<AiChatRequest>,
) -> axum::response::Response {
    // 1) AUTH: Bearer JWT — GoTrue admin getUser ilə doğrulanır.
    //    (Bu endpoint istifadəçi məzmunu daşıyır — anonim çağırış YOX.)
    let token = headers
        .get("authorization")
        .and_then(|v| v.to_str().ok())
        .and_then(|v| v.strip_prefix("Bearer "))
        .map(|s| s.to_string());
    let token = match token {
        Some(t) if !t.is_empty() => t,
        _ => {
            return (
                StatusCode::UNAUTHORIZED,
                Json(json!({"error": "UNAUTHORIZED"})),
            )
                .into_response()
        }
    };
    let user_id = match st.gotrue_admin.as_ref() {
        Some(admin) => match admin.get_user(&token).await {
            Ok(uid) => uid,
            Err(_) => {
                return (
                    StatusCode::UNAUTHORIZED,
                    Json(json!({"error": "INVALID_TOKEN"})),
                )
                    .into_response()
            }
        },
        None => {
            return (
                StatusCode::SERVICE_UNAVAILABLE,
                Json(json!({"error": "GOTRUE_NOT_CONFIGURED"})),
            )
                .into_response()
        }
    };

    // 2) Sualın hazırlanması (boş/uzun input qorunması)
    let query = body.query.trim().to_string();
    if query.is_empty() || query.chars().count() > 2000 {
        return (
            StatusCode::BAD_REQUEST,
            Json(json!({"error": "INVALID_INPUT"})),
        )
            .into_response();
    }

    // 3) Gemini açarı DB-dən (ai_api_keys; RLS — yalnız service role oxuyur)
    let key = match read_gemini_key(st.db.as_ref()).await {
        Ok(k) => k,
        Err(_) => {
            return (
                StatusCode::SERVICE_UNAVAILABLE,
                Json(json!({"error": "AI_KEY_NOT_CONFIGURED"})),
            )
                .into_response()
        }
    };

    // 4) Gemini generateContent çağırışı — MODEL FALLBACK zənciri:
    //    404 (model köhnəlib) / 503 (yüksək tələb) → növbəti model.
    // Loop 18 (kod yoxlaması — server yükü): reqwest::Client PAYLAŞILIR.
    // Əvvəl hər /ai/chat sorğusu YENİ klient qururdu — bağlantı hovuzu
    // (keep-alive/TLS) hər sorğuda itirdiyindən Gemini-yə hər dəfə yeni
    // əl sıxması gedirdi. OnceLock: proses ömrü boyu bir klient.
    let http = GEMINI_HTTP.get_or_init(reqwest::Client::new);

    // 0047: SÖHBƏT YADDAŞI — (a) klientin göndərdiyi sessiya tarixçəsi,
    // yoxdursa (b) DB-dəki son mesajlar (yeni sessiyada bərpa).
    // ROLLAR: "user" → "user", "model"/"assistant" → "model".
    let mut turns: Vec<ChatTurn> = body
        .history
        .unwrap_or_default()
        .into_iter()
        .filter(|c| !c.content.trim().is_empty() && c.content.len() < 4000)
        .collect();
    if turns.is_empty() {
        turns = load_ai_memory(st.db.as_ref(), &user_id).await;
    }
    let turns: Vec<ChatTurn> = turns
        .into_iter()
        .rev()
        .take(AI_CONTEXT_TURNS)
        .rev()
        .collect();
    let mut contents: Vec<serde_json::Value> = turns
        .iter()
        .map(|c| {
            json!({
                "role": if c.role == "user" { "user" } else { "model" },
                "parts": [{"text": c.content}]
            })
        })
        .collect();
    contents.push(json!({
        "role": "user",
        "parts": [{"text": query}]
    }));
    let payload = json!({
        "system_instruction": {
            "parts": [{"text": QOSHA_SYSTEM_PROMPT}]
        },
        "contents": contents,
        "generationConfig": {
            "temperature": 0.7,
            "maxOutputTokens": 512
        }
    });
    let mut reply = String::new();
    let mut last_err = String::new();
    for model in GEMINI_MODELS {
        let url = format!("{GEMINI_URL_BASE}/{model}:generateContent");
        let gemini_resp = match http
            .post(&url)
            .header("x-goog-api-key", &key)
            .json(&payload)
            .send()
            .await
        {
            Ok(r) => r,
            Err(e) => {
                last_err = format!("http: {e}");
                tracing_warn(&format!("gemini {model} {last_err}"));
                continue;
            }
        };
        let status = gemini_resp.status();
        if !status.is_success() {
            last_err = format!("status {}", status.as_u16());
            tracing_warn(&format!("gemini {model} {last_err}"));
            continue; // növbəti model
        }
        let parsed: serde_json::Value = match gemini_resp.json().await {
            Ok(v) => v,
            Err(e) => {
                last_err = format!("decode: {e}");
                continue;
            }
        };
        reply = parsed
            .pointer("/candidates/0/content/parts/0/text")
            .and_then(|v| v.as_str())
            .unwrap_or("")
            .trim()
            .to_string();
        if !reply.is_empty() {
            break; // uğurlu model tapıldı
        }
        last_err = "empty reply".into();
    }
    if reply.is_empty() {
        return (
            StatusCode::BAD_GATEWAY,
            Json(json!({"error": format!("GEMINI_FAILED_{last_err}")})),
        )
            .into_response();
    }

    // 5) Uğur — cavabı DB YADDAŞINA yaz (0047; log-only yazma xətası
    //    cavabı pozmamalıdır) və qaytar (user_id yalnız audit üçün).
    let save_user = query.clone();
    let save_reply = reply.clone();
    let save_uid = user_id.clone();
    let db = st.db.clone();
    tokio::spawn(async move {
        let _ = save_ai_memory(db.as_ref(), &save_uid, &save_user, &save_reply).await;
    });
    tracing_info(&format!("ai/chat ok user={user_id} len={}", reply.len()));
    (StatusCode::OK, Json(json!({ "reply": reply }))).into_response()
}

/// 0047: istifadəçinin son söhbət yaddaşı (DB) — Gemini konteksti üçün.
async fn load_ai_memory(db: &dyn SupabaseRest, user_id: &str) -> Vec<ChatTurn> {
    let q = format!(
        "select=role,content&profile_id=eq.{user_id}&order=created_at.desc&limit={AI_CONTEXT_TURNS}"
    );
    let Ok(rows) = db.select("ai_chat_messages", &q).await else {
        return Vec::new();
    };
    let mut turns: Vec<ChatTurn> = rows
        .iter()
        .filter_map(|r| {
            let role = r.get("role")?.as_str()?.to_string();
            let content = r.get("content")?.as_str()?.to_string();
            Some(ChatTurn { role, content })
        })
        .collect();
    turns.reverse(); // DESC → xronoloji
    turns
}

/// 0047: sual+cavab cütünü yaz (service-role; xəta CAVABI POZMUR).
async fn save_ai_memory(
    db: &dyn SupabaseRest,
    user_id: &str,
    query: &str,
    reply: &str,
) -> Result<(), RestError> {
    let rows = vec![
        json!({"profile_id": user_id, "role": "user", "content": query}),
        json!({"profile_id": user_id, "role": "model", "content": reply}),
    ];
    db.insert("ai_chat_messages", serde_json::Value::Array(rows))
        .await?;
    Ok(())
}

/// ai_api_keys cədvəlindən AKTİV GEMINI açarı (service role konteksti).
async fn read_gemini_key(db: &dyn SupabaseRest) -> Result<String, RestError> {
    // PostgREST: ?select=key_encrypted&provider=eq.GEMINI&is_active=eq.true
    let rows = db
        .select(
            "ai_api_keys",
            "select=key_encrypted&provider=eq.GEMINI&is_active=eq.true&limit=1",
        )
        .await?;
    let key = rows
        .first()
        .and_then(|r| r.get("key_encrypted"))
        .and_then(|v| v.as_str())
        .unwrap_or("");
    if key.is_empty() {
        return Err(RestError::NotConfigured);
    }
    Ok(key.to_string())
}

// M4-də tracing crate yoxdur (asılılıq minimumu) — sadə stderr loqları.
fn tracing_warn(msg: &str) {
    eprintln!("[m4:warn] {msg}");
}
fn tracing_info(msg: &str) {
    eprintln!("[m4:info] {msg}");
}

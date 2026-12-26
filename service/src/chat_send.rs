//! Loop 77 (sahib direktivi: „mesaj göndərmə sistemi üçün bizim
//! serverdə xüsusi bir sistem yarat“): `POST /chat/send` — öz serverdə
//! xüsusi mesaj göndərmə yolu.
//!
//! Axın: app → M4 (Bearer = istifadəçinin Supabase access token-i) →
//! (1) JWT GoTrue admin `get_user` ilə doğrulanır (imza/expiry/aud
//! GoTrue-da — xam payload-a etibar YOX), (2) `chat_send` RPC
//! service-role konteksti ilə çağırılır (məhz o funksiya serverdə
//! 1-2000 simvol, saatda 60 mesaj rate-limit, 60 s eyni-mətn spam
//! qapısı, blok/qapı yoxlaması aparır — 0015), (3) RPC nəticəsi
//! `{"ok":..., "conversation_id":..., "message_id":..., "error":...}`
//! formatında klientə qayıdır. M4 burada YALNIZ etibarlı proksidir:
//! biznes qaydaları dəyişmir, autentikasiya öz serverdə təsdiqlənir.
//!
//! Degrade kontraktı: GoTrue çatmırsa 503, xəta 502 + `{"error"}` —
//! klient köhnə birbaşa-RPC yoluna düşür (çift yol, funksionallıq
//! heç vaxt sönük qalmır).

use crate::supabase::RestError;
use axum::Json;
use axum::extract::State;
use axum::http::StatusCode;
use axum::response::IntoResponse;
use serde::Deserialize;
use serde_json::json;
use std::sync::Arc;

use crate::AppState;

#[derive(Deserialize)]
pub struct ChatSendRequest {
    pub kind: String,
    pub body: String,
    #[serde(default)]
    pub event_id: Option<String>,
    #[serde(default)]
    pub recipient_id: Option<String>,
    #[serde(default)]
    pub group_id: Option<String>,
}

/// `POST /chat/send` — öz serverdə mesaj göndərmə proksisi.
pub async fn chat_send(
    State(st): State<Arc<AppState>>,
    headers: axum::http::HeaderMap,
    Json(req): Json<ChatSendRequest>,
) -> axum::response::Response {
    // 1) JWT doğrulaması (GoTrue admin) — xam payload-a etibar YOX
    let token = match extract_bearer(&headers) {
        Some(t) => t,
        None => {
            return (
                StatusCode::UNAUTHORIZED,
                Json(json!({"error": "MISSING_TOKEN"})),
            )
                .into_response();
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
                    .into_response();
            }
        },
        None => {
            return (
                StatusCode::SERVICE_UNAVAILABLE,
                Json(json!({"error": "GOTRUE_NOT_CONFIGURED"})),
            )
                .into_response();
        }
    };

    // 2) Input sanitariyası — serverdə birbaşa RPC öz qapısını da saxlayır
    let body = req.body.trim().to_string();
    let kind = req.kind.trim().to_string();
    if body.is_empty() || body.chars().count() > 2000 || body.contains('\u{0000}') {
        return (
            StatusCode::BAD_REQUEST,
            Json(json!({"error": "INVALID_INPUT"})),
        )
            .into_response();
    }
    if kind.is_empty() || kind.chars().count() > 16 {
        return (
            StatusCode::BAD_REQUEST,
            Json(json!({"error": "INVALID_KIND"})),
        )
            .into_response();
    }

    // 3) chat_send RPC — service_role konteksti (qaydalar SERVERDƏ)
    let params = json!({
        "p_kind": kind,
        "p_body": body,
        "p_event_id": req.event_id.clone().unwrap_or_default(),
        // uuid parametr: null YA VALID uuid — boş sətir cast xətasıdır
        "p_recipient_id": match req.recipient_id.as_deref() {
            Some(r) if !r.is_empty() && looks_uuid(r) => json!(r),
            _ => serde_json::Value::Null,
        },
        "p_group_id": req.group_id.clone().unwrap_or_default(),
    });
    // AppState.db: Arc<dyn SupabaseRest> — həmişə mövcuddur
    // Loop 77: user JWT konteksti — RPC auth.uid() dolu olsun deyə
    let rpc_res = st.db.rpc_user_ctx("chat_send", params, &token).await;
    let rows = match rpc_res {
        Ok(v) => v,
        Err(e) => {
            // RestError 401/403 → RATE_LIMITED/blok RPC-nin öz error
            // mətnini itirməmək üçün xam statusu ötürürük
            let msg = match e {
                RestError::Http(m) => m,
                RestError::Decode(m) => m,
                other => format!("{other:?}"),
            };
            tracing_warn(&format!("chat_send rpc failed: {msg}"));
            return (
                StatusCode::BAD_GATEWAY,
                Json(json!({"error": format!("RPC_FAILED_{msg}")})),
            )
                .into_response();
        }
    };

    // 4) RPC nəticəsi — `[{"ok":..., "conversation_id":...,
    //    "message_id":..., "error":...}]` (0015 funksiyası bu formada
    //    qaytarır) → obyektə çevirib klientə ötürürük
    let row = rows
        .as_array()
        .and_then(|a| a.first())
        .cloned()
        .unwrap_or(json!({}));
    let ok = row.get("ok").and_then(|v| v.as_bool()).unwrap_or(false)
        || row
            .get("ok")
            .and_then(|v| v.as_str())
            .map(|s| s == "true")
            .unwrap_or(false);
    let conversation_id = row
        .get("conversation_id")
        .and_then(|v| v.as_str())
        .unwrap_or("")
        .to_string();
    let message_id = row.get("message_id").and_then(|v| v.as_i64()).unwrap_or(0);
    let error = row
        .get("error")
        .and_then(|v| v.as_str())
        .unwrap_or("")
        .to_string();

    if !ok {
        tracing_warn(&format!("chat_send rejected user={user_id}: {error}"));
        return (
            StatusCode::OK, // biznes rədd = uğursuz əməliyyat, protokol xətası deyil
            Json(json!({
                "ok": false,
                "conversation_id": conversation_id,
                "message_id": message_id,
                "error": if error.is_empty() { "SEND_REJECTED".to_string() } else { error },
            })),
        )
            .into_response();
    }
    tracing_info(&format!(
        "chat/send ok user={user_id} conv={conversation_id} msg={message_id}"
    ));
    (
        StatusCode::OK,
        Json(json!({
            "ok": true,
            "conversation_id": conversation_id,
            "message_id": message_id,
            "error": "",
        })),
    )
        .into_response()
}

/// Bearer token — `Authorization: Bearer <jwt>` başlığından.
fn extract_bearer(headers: &axum::http::HeaderMap) -> Option<String> {
    let v = headers.get(axum::http::header::AUTHORIZATION)?;
    let s = v.to_str().ok()?;
    let t = s
        .strip_prefix("Bearer ")
        .or_else(|| s.strip_prefix("bearer "))?;
    if t.is_empty() {
        None
    } else {
        Some(t.to_string())
    }
}

/// Sadə uuid format yoxlaması (36 simvol, 8-4-4-4-12) — boş/sətir
/// parametri RPC-yə getməzdən əvvəl filtrlənir.
fn looks_uuid(s: &str) -> bool {
    let b = s.as_bytes();
    b.len() == 36
        && b.iter().enumerate().all(|(i, ch)| {
            if i == 8 || i == 13 || i == 18 || i == 23 {
                *ch == b'-'
            } else {
                ch.is_ascii_hexdigit()
            }
        })
}

/// Loop 17 helperləri (ai_chat.rs pariteti): stdout-a qısa iz qeydləri.
fn tracing_info(msg: &str) {
    println!("[info] {msg}");
}

fn tracing_warn(msg: &str) {
    println!("[warn] {msg}");
}

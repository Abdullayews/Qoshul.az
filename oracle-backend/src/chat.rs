//! Chat endpointləri — /api/v1/chat/send + history. JWT doğrulama
//! auth::auth_claims (alg allowlist). Qaydalar SERVERDƏ.

use crate::auth::{Claims, auth_claims};
use crate::db::ChatMessageRow;
use crate::errors::AppError;
use crate::state::AppState;
use axum::{
    Json,
    extract::{Path, State},
    http::HeaderMap,
};
use serde::Deserialize;

#[derive(Deserialize)]
pub struct SendReq {
    pub receiver_id: i64,
    pub body: String,
}

pub async fn send(
    State(st): State<AppState>,
    headers: HeaderMap,
    Json(req): Json<SendReq>,
) -> Result<Json<ChatMessageRow>, AppError> {
    let bearer = headers
        .get("authorization")
        .and_then(|v| v.to_str().ok())
        .and_then(|s| s.strip_prefix("Bearer "))
        .ok_or_else(|| AppError::Unauthorized("Bearer token yoxdur".into()))?;
    let claims: Claims = auth_claims(&st, bearer)?;
    let sender: i64 = claims
        .sub
        .parse()
        .map_err(|_| AppError::Unauthorized("sub".into()))?;
    let row = st.db.chat_send(sender, req.receiver_id, &req.body).await?;
    Ok(Json(row))
}

pub async fn history(
    State(st): State<AppState>,
    headers: HeaderMap,
    Path(peer): Path<i64>,
) -> Result<Json<Vec<ChatMessageRow>>, AppError> {
    let bearer = headers
        .get("authorization")
        .and_then(|v| v.to_str().ok())
        .and_then(|s| s.strip_prefix("Bearer "))
        .ok_or_else(|| AppError::Unauthorized("Bearer token yoxdur".into()))?;
    let claims: Claims = auth_claims(&st, bearer)?;
    let user: i64 = claims
        .sub
        .parse()
        .map_err(|_| AppError::Unauthorized("sub".into()))?;
    // limit yuxarı həddi (prompt §6.6) — 50 ilə məhdudlaşdır
    let rows = st.db.chat_history(user, peer, 50).await?;
    Ok(Json(rows))
}

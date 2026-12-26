//! Chat endpointləri — /chat/send (rate-limit/spam qapıları SERVERDƏ),
//! /chat/history/{peer}. JWT doğrulanır; mesaj Oracle-a (və ya InMemory)
//! yazılır.

use crate::auth::Claims;
use crate::db::{ChatMessageRow, DbError};
use crate::state::AppState;
use axum::{
    extract::{Path, State},
    http::{HeaderMap, StatusCode},
    Json,
};
use jsonwebtoken::{decode, Algorithm, DecodingKey, Validation};
use serde::Deserialize;

#[derive(Deserialize)]
pub struct SendReq {
    pub receiver_id: i64,
    pub body: String,
}

fn auth_claims(st: &AppState, headers: &HeaderMap) -> Result<Claims, (StatusCode, String)> {
    let bearer = headers
        .get("authorization")
        .and_then(|v| v.to_str().ok())
        .and_then(|s| s.strip_prefix("Bearer "))
        .ok_or((StatusCode::UNAUTHORIZED, "Bearer token yoxdur".into()))?;
    let secret = hex::decode(&st.cfg.jwt_secret_hex)
        .unwrap_or_else(|_| st.cfg.jwt_secret_hex.as_bytes().to_vec());
    let mut val = Validation::new(Algorithm::HS256);
    val.iss = Some(["qoshul-oracle".to_string()].into_iter().collect());
    decode::<Claims>(bearer, &DecodingKey::from_secret(&secret), &val)
        .map(|d| d.claims)
        .map_err(|e| (StatusCode::UNAUTHORIZED, format!("token: {}", e)))
}

fn map_db_err(e: DbError) -> (StatusCode, String) {
    crate::auth::map_db_err_pub(e)
}

pub async fn send(
    State(st): State<AppState>,
    headers: HeaderMap,
    Json(req): Json<SendReq>,
) -> Result<Json<ChatMessageRow>, (StatusCode, String)> {
    let claims = auth_claims(&st, &headers)?;
    let sender: i64 = claims
        .sub
        .parse()
        .map_err(|_| (StatusCode::UNAUTHORIZED, "sub".into()))?;
    let row = st
        .db
        .chat_send(sender, req.receiver_id, &req.body)
        .await
        .map_err(map_db_err)?;
    Ok(Json(row))
}

pub async fn history(
    State(st): State<AppState>,
    headers: HeaderMap,
    Path(peer): Path<i64>,
) -> Result<Json<Vec<ChatMessageRow>>, (StatusCode, String)> {
    let claims = auth_claims(&st, &headers)?;
    let user: i64 = claims
        .sub
        .parse()
        .map_err(|_| (StatusCode::UNAUTHORIZED, "sub".into()))?;
    let rows = st
        .db
        .chat_history(user, peer, 50)
        .await
        .map_err(map_db_err)?;
    Ok(Json(rows))
}

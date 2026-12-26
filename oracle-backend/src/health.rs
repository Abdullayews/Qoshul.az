//! Health qapıları — /health (DB ping), /health/live, /health/ready.

use crate::state::AppState;
use axum::{Json, extract::State};
use serde_json::json;

pub async fn health(State(st): State<AppState>) -> Json<serde_json::Value> {
    let ok = st.db.ping().await.is_ok();
    Json(json!({ "ok": ok, "service": "qoshul-oracle", "db": if ok { "oracle" } else { "down" } }))
}

pub async fn live() -> Json<serde_json::Value> {
    Json(json!({ "ok": true }))
}

pub async fn ready(State(st): State<AppState>) -> Json<serde_json::Value> {
    let ok = st.db.ping().await.is_ok();
    Json(json!({ "ready": ok }))
}

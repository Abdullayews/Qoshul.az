//! Qoshul.az Oracle backend — publikum API (axum router).
//!
//! Arxitektura (hesabat §5): DbProvider trait — hər modul DB-yə
//! trait üzərindən danışır; oracle-db feature-i REAL Oracle pool-unu
//! qoşur, default halda InMemoryProvider test/CI üçün.

pub mod auth;
pub mod chat;
pub mod config;
pub mod db;
pub mod health;
pub mod mem_db;
#[cfg(feature = "oracle-db")]
pub mod oracle_db;
pub mod state;

use axum::{
    routing::{get, post},
    Router,
};
use state::AppState;

pub fn build_router(state: AppState) -> Router {
    Router::new()
        // Auth — GoTrue əvəzinə öz JWT dövriyyəmiz
        .route("/auth/signup", post(auth::signup))
        .route("/auth/token", post(auth::token))
        .route("/auth/refresh", post(auth::refresh))
        // Chat — PostgREST RPC əvəzinə typed endpoint
        .route("/chat/send", post(chat::send))
        .route("/chat/history/{peer}", get(chat::history))
        // Health — CI/deploy qapıları
        .route("/health", get(health::health))
        .route("/health/live", get(health::live))
        .route("/health/ready", get(health::ready))
        // Konfiqurasiya klientə (M4 /config pariteti)
        .route("/config", get(config::public_config))
        .with_state(state)
}

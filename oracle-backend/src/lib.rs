//! Qoshul.az Oracle backend — Loop 80: /api/v1 + middleware qatları
//! (tower-http 0.7: Trace/Timeout/RequestBodyLimit/CORS məhdud),
//! problem+json xətalar, JWT alg allowlist (HS256 — alg:none bağlı).

pub mod auth;
pub mod chat;
pub mod config;
pub mod db;
pub mod errors;
pub mod health;
pub mod mem_db;
#[cfg(feature = "oracle-db")]
pub mod oracle_db;
pub mod state;

use axum::{
    Router,
    routing::{get, post},
};
use state::AppState;
use std::time::Duration;
use tower_http::{
    cors::CorsLayer, limit::RequestBodyLimitLayer, timeout::TimeoutLayer, trace::TraceLayer,
};

pub fn build_router(state: AppState) -> Router {
    // CORS məhdud — permissive YOX (prompt §4.6); yalnız bizim origin
    let origin: axum::http::HeaderValue = "https://qoshul.az"
        .parse()
        .unwrap_or_else(|_| axum::http::HeaderValue::from_static("https://qoshul.az"));
    let cors = CorsLayer::new()
        .allow_origin(tower_http::cors::AllowOrigin::exact(origin))
        .allow_methods([axum::http::Method::GET, axum::http::Method::POST]);

    let api_v1 = Router::new()
        .route("/auth/signup", post(auth::signup))
        .route("/auth/token", post(auth::token))
        .route("/auth/refresh", post(auth::refresh))
        .route("/chat/send", post(chat::send))
        .route("/chat/history/{peer}", get(chat::history))
        .with_state(state.clone());

    Router::new()
        .route("/health", get(health::health))
        .route("/health/live", get(health::live))
        .route("/health/ready", get(health::ready))
        .route("/config", get(config::public_config))
        .nest("/api/v1", api_v1)
        .layer((
            TraceLayer::new_for_http(),
            TimeoutLayer::with_status_code(
                axum::http::StatusCode::REQUEST_TIMEOUT,
                Duration::from_secs(30),
            ),
            RequestBodyLimitLayer::new(1024 * 64), // 64 KiB — JSON API üçün
            cors,
        ))
        .with_state(state)
}

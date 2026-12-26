//! Vahid xəta idarəetməsi — RFC 9457 problem+json (prompt §7).
//! Daxili detallar klientə sızmır; yalnız stabil maşın kodları.

use axum::http::StatusCode;
use axum::response::{IntoResponse, Response};
use serde_json::json;

#[derive(Debug, thiserror::Error)]
pub enum AppError {
    #[error("not_found")]
    NotFound,
    #[error("conflict")]
    Conflict,
    #[error("rate_limited")]
    RateLimited,
    #[error("spam")]
    Spam,
    #[error("unauthorized: {0}")]
    Unauthorized(String),
    #[error("bad_request: {0}")]
    BadRequest(String),
    #[error("internal")]
    Internal,
}

impl AppError {
    fn problem(&self) -> serde_json::Value {
        let (status, title, code) = match self {
            AppError::NotFound => (404, "Not Found", "NOT_FOUND"),
            AppError::Conflict => (409, "Conflict", "HANDLE_TAKEN"),
            AppError::RateLimited => (429, "Too Many Requests", "RATE_LIMITED"),
            AppError::Spam => (422, "Unprocessable Entity", "SPAM_BLOCKED"),
            AppError::Unauthorized(_) => (401, "Unauthorized", "AUTH_REQUIRED"),
            AppError::BadRequest(_) => (400, "Bad Request", "INVALID_INPUT"),
            AppError::Internal => (500, "Internal Server Error", "INTERNAL"),
        };
        let detail = match self {
            AppError::Unauthorized(m) | AppError::BadRequest(m) => m.clone(),
            _ => self.to_string(),
        };
        json!({
            "type": format!("https://qoshul.az/errors/{code}"),
            "title": title,
            "status": status,
            "detail": detail,
            "code": code,
        })
    }
}

impl IntoResponse for AppError {
    fn into_response(self) -> Response {
        let status = match &self {
            AppError::NotFound => StatusCode::NOT_FOUND,
            AppError::Conflict => StatusCode::CONFLICT,
            AppError::RateLimited => StatusCode::TOO_MANY_REQUESTS,
            AppError::Spam => StatusCode::UNPROCESSABLE_ENTITY,
            AppError::Unauthorized(_) => StatusCode::UNAUTHORIZED,
            AppError::BadRequest(_) => StatusCode::BAD_REQUEST,
            AppError::Internal => StatusCode::INTERNAL_SERVER_ERROR,
        };
        // Daxili detal server loguna; klientə yalnız problem+json
        if status.is_server_error() {
            tracing::error!(code = %self.problem()["code"], "server xətası");
        }
        (
            status,
            [("content-type", "application/problem+json")],
            self.problem().to_string(),
        )
            .into_response()
    }
}

impl From<crate::db::DbError> for AppError {
    fn from(e: crate::db::DbError) -> Self {
        match e {
            crate::db::DbError::NotFound => AppError::NotFound,
            crate::db::DbError::Conflict => AppError::Conflict,
            crate::db::DbError::RateLimited => AppError::RateLimited,
            crate::db::DbError::Spam => AppError::Spam,
            crate::db::DbError::Backend(m) => {
                tracing::error!(detail = %m, "DB backend xətası");
                AppError::Internal
            }
        }
    }
}

impl From<jsonwebtoken::errors::Error> for AppError {
    fn from(_: jsonwebtoken::errors::Error) -> Self {
        AppError::Unauthorized("token etibarsız".into())
    }
}

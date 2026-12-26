//! DbProvider trait — bütün modullar DB-yə bu interfeys üzərindən
//! danışır. oracle-db feature-i real ODPI-C pool qoşur; test/CI üçün
//! InMemoryProvider (mem_db.rs). Bu, CI-da Oracle Client olmadan
//! 720 testin işləməsinin qarantıyasıdır (hesabat §7).

use chrono::{DateTime, Utc};

#[derive(Debug, Clone, serde::Serialize)]
pub struct ProfileRow {
    pub id: i64,
    pub handle: String,
    pub password_hash: String,
    pub first_name: String,
}

#[derive(Debug, Clone, serde::Serialize)]
pub struct ChatMessageRow {
    pub id: i64,
    pub sender_id: i64,
    pub receiver_id: i64,
    pub body: String,
    pub created_at: DateTime<Utc>,
}

#[derive(Debug)]
pub enum DbError {
    NotFound,
    Conflict,
    RateLimited,
    Spam,
    Backend(String),
}

impl std::fmt::Display for DbError {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        match self {
            DbError::NotFound => write!(f, "not_found"),
            DbError::Conflict => write!(f, "conflict"),
            DbError::RateLimited => write!(f, "rate_limited"),
            DbError::Spam => write!(f, "spam"),
            DbError::Backend(e) => write!(f, "backend: {e}"),
        }
    }
}

impl std::error::Error for DbError {}

#[async_trait::async_trait]
pub trait DbProvider: Send + Sync {
    async fn ping(&self) -> Result<(), DbError>;
    async fn signup(
        &self,
        handle: &str,
        password_hash: &str,
        first_name: &str,
    ) -> Result<ProfileRow, DbError>;
    async fn find_by_handle(&self, handle: &str) -> Result<Option<ProfileRow>, DbError>;
    async fn save_refresh(
        &self,
        user_id: i64,
        token_hash: &str,
        expires_at: DateTime<Utc>,
    ) -> Result<(), DbError>;
    async fn revoke_refresh(&self, user_id: i64, token_hash: &str) -> Result<(), DbError>;
    /// chat_send qaydaları SERVERDƏ (M4 dili): 1..=2000 simvol, 60/saat,
    /// 60s eyni-mətn spam.
    async fn chat_send(
        &self,
        sender: i64,
        receiver: i64,
        body: &str,
    ) -> Result<ChatMessageRow, DbError>;
    async fn chat_history(
        &self,
        user: i64,
        peer: i64,
        limit: u32,
    ) -> Result<Vec<ChatMessageRow>, DbError>;
}

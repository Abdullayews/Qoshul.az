//! InMemoryProvider — CI/test provayderi (Oracle Client tələb etmir).
//! chat_send qaydaları burada DA işləyir: rate-limit və spam
//! avtomatik olaraq test olunur (hesabat §7).

use crate::db::*;
use chrono::{DateTime, Utc};
use std::collections::HashMap;
use std::sync::Mutex;

#[derive(Default)]
struct Inner {
    profiles: Vec<ProfileRow>,
    refresh_tokens: Vec<(i64, String, DateTime<Utc>)>,
    messages: Vec<ChatMessageRow>,
    hour_counter: HashMap<i64, u32>,
    last_body: HashMap<i64, (String, DateTime<Utc>)>,
    next_id: i64,
}

pub struct InMemoryProvider {
    inner: Mutex<Inner>,
}

impl Default for InMemoryProvider {
    fn default() -> Self {
        Self::new()
    }
}

impl InMemoryProvider {
    pub fn new() -> Self {
        Self {
            inner: Mutex::new(Inner {
                next_id: 1,
                ..Default::default()
            }),
        }
    }
}

#[async_trait::async_trait]
impl DbProvider for InMemoryProvider {
    async fn ping(&self) -> Result<(), DbError> {
        Ok(())
    }

    async fn signup(
        &self,
        handle: &str,
        password_hash: &str,
        first_name: &str,
    ) -> Result<ProfileRow, DbError> {
        let mut g = self.inner.lock().unwrap();
        if g.profiles.iter().any(|p| p.handle == handle) {
            return Err(DbError::Conflict);
        }
        let row = ProfileRow {
            id: {
                g.next_id += 1;
                g.next_id - 1
            },
            handle: handle.to_string(),
            password_hash: password_hash.to_string(),
            first_name: first_name.to_string(),
        };
        g.profiles.push(row.clone());
        Ok(row)
    }

    async fn find_by_handle(&self, handle: &str) -> Result<Option<ProfileRow>, DbError> {
        Ok(self
            .inner
            .lock()
            .unwrap()
            .profiles
            .iter()
            .find(|p| p.handle == handle)
            .cloned())
    }

    async fn save_refresh(
        &self,
        user_id: i64,
        token_hash: &str,
        expires_at: DateTime<Utc>,
    ) -> Result<(), DbError> {
        self.inner.lock().unwrap().refresh_tokens.push((
            user_id,
            token_hash.to_string(),
            expires_at,
        ));
        Ok(())
    }

    async fn revoke_refresh(&self, user_id: i64, token_hash: &str) -> Result<(), DbError> {
        self.inner
            .lock()
            .unwrap()
            .refresh_tokens
            .retain(|(u, h, _)| !(*u == user_id && h == token_hash));
        Ok(())
    }

    async fn chat_send(
        &self,
        sender: i64,
        receiver: i64,
        body: &str,
    ) -> Result<ChatMessageRow, DbError> {
        if body.is_empty() || body.len() > 2000 {
            return Err(DbError::Backend("invalid_len".into()));
        }
        let mut g = self.inner.lock().unwrap();
        if !g.profiles.iter().any(|p| p.id == sender) {
            return Err(DbError::NotFound);
        }
        if !g.profiles.iter().any(|p| p.id == receiver) {
            return Err(DbError::NotFound);
        }
        let now = Utc::now();
        let n = g.hour_counter.entry(sender).or_insert(0);
        if *n >= 60 {
            return Err(DbError::RateLimited);
        }
        *n += 1;
        if let Some((prev, t)) = g.last_body.get(&sender) {
            if prev == body && (now - *t).num_seconds() < 60 {
                return Err(DbError::Spam);
            }
        }
        g.last_body.insert(sender, (body.to_string(), now));
        g.next_id += 1;
        let row = ChatMessageRow {
            id: g.next_id - 1,
            sender_id: sender,
            receiver_id: receiver,
            body: body.to_string(),
            created_at: now,
        };
        g.messages.push(row.clone());
        Ok(row)
    }

    async fn chat_history(
        &self,
        user: i64,
        peer: i64,
        limit: u32,
    ) -> Result<Vec<ChatMessageRow>, DbError> {
        Ok(self
            .inner
            .lock()
            .unwrap()
            .messages
            .iter()
            .filter(|m| {
                (m.sender_id == user && m.receiver_id == peer)
                    || (m.sender_id == peer && m.receiver_id == user)
            })
            .cloned()
            .chain(std::iter::empty())
            .take(limit as usize)
            .collect::<Vec<_>>()
            .into_iter()
            .rev()
            .collect())
    }
}

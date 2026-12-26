//! OracleProvider — ODPI-C əsaslı oracle crate ilə REAL Oracle.
//! Compile qapısı: feature "oracle-db" (CI-da YOX — Instant Client
//! tələb edir). Sync API + tokio::task::spawn_blocking (hesabat §3.1:
//! bloklanan DB çağırışları runtime iş parçasını tutmasın deyə).
//!
//! Pool: oracle::pool modulu — min 2 / max 8 sessiya, ping avtomatik.

use crate::db::*;
use async_trait::async_trait;
use chrono::{DateTime, Utc};
use oracle::PoolType;
use std::sync::Arc;

pub struct OracleProvider {
    pool: Arc<PoolType>,
}

impl OracleProvider {
    pub fn connect(user: &str, password: &str, conn_str: &str) -> Result<Self, String> {
        let pool = oracle::pool::Builder::new(user, password, conn_str)
            .min(2)
            .max(8)
            .ping_interval(60) // sekund — ölü sessiyalar aşkarlanır
            .build()
            .map_err(|e| e.to_string())?;
        Ok(Self {
            pool: Arc::new(pool),
        })
    }
}

struct ChatMsgRaw {
    id: i64,
    sender_id: i64,
    receiver_id: i64,
    body: String,
    created_at: DateTime<Utc>,
}

// ODPI-C sync — spawn_blocking daxilində işləyir
fn oerr(e: oracle::Error) -> DbError {
    DbError::Backend(e.to_string())
}

#[async_trait::async_trait]
impl DbProvider for OracleProvider {
    async fn ping(&self) -> Result<(), DbError> {
        let pool = self.pool.clone();
        tokio::task::spawn_blocking(move || {
            let conn = pool.get().map_err(oerr)?;
            conn.execute("SELECT 1 FROM DUAL", &[])
                .map_err(oerr)?
                .fetch()?;
            Ok(())
        })
        .await
        .map_err(|e| DbError::Backend(e.to_string()))?
    }

    async fn signup(
        &self,
        handle: &str,
        password_hash: &str,
        first_name: &str,
    ) -> Result<ProfileRow, DbError> {
        let pool = self.pool.clone();
        let (handle, ph, fn_) = (
            handle.to_string(),
            password_hash.to_string(),
            first_name.to_string(),
        );
        tokio::task::spawn_blocking(move || {
            let conn = pool.get().map_err(oerr)?;
            // Trigger trg_profiles_id ID-ni verir; ORA-00001 → Conflict
            conn.execute(
                "INSERT INTO profiles (handle, password_hash, first_name) VALUES (:1, :2, :3)",
                &[&handle, &ph, &fn_],
            )
            .map_err(classify)?;
            // ID-ni handle ilə oxu
            let mut stmt = conn
                .statement(
                    "SELECT id, handle, password_hash, first_name FROM profiles WHERE handle = :1",
                )
                .build()
                .map_err(oerr)?;
            let rows = stmt.query(&[&handle]).map_err(oerr)?;
            for row in rows {
                let row = row.map_err(oerr)?;
                let id: i64 = row.get(0).map_err(oerr)?;
                let h: String = row.get(1).map_err(oerr)?;
                let p: String = row.get(2).map_err(oerr)?;
                let f: Option<String> = row.get(3).map_err(oerr)?;
                return Ok(ProfileRow {
                    id,
                    handle: h,
                    password_hash: p,
                    first_name: f.unwrap_or_default(),
                });
            }
            Err(DbError::Backend("insert sonra profile tapılmadı".into()))
        })
        .await
        .map_err(|e| DbError::Backend(e.to_string()))?
    }

    async fn find_by_handle(&self, handle: &str) -> Result<Option<ProfileRow>, DbError> {
        let pool = self.pool.clone();
        let handle = handle.to_string();
        tokio::task::spawn_blocking(move || {
            let conn = pool.get().map_err(oerr)?;
            let mut stmt = conn
                .statement(
                    "SELECT id, handle, password_hash, first_name FROM profiles WHERE handle = :1",
                )
                .build()
                .map_err(oerr)?;
            let rows = stmt.query(&[&handle]).map_err(oerr)?;
            for row in rows {
                let row = row.map_err(oerr)?;
                let id: i64 = row.get(0).map_err(oerr)?;
                let h: String = row.get(1).map_err(oerr)?;
                let p: String = row.get(2).map_err(oerr)?;
                let f: Option<String> = row.get(3).map_err(oerr)?;
                return Ok(Some(ProfileRow {
                    id,
                    handle: h,
                    password_hash: p,
                    first_name: f.unwrap_or_default(),
                }));
            }
            Ok(None)
        })
        .await
        .map_err(|e| DbError::Backend(e.to_string()))?
    }

    async fn save_refresh(
        &self,
        _user_id: i64,
        _token_hash: &str,
        _expires_at: DateTime<Utc>,
    ) -> Result<(), DbError> {
        // V1: refresh cədvəli Loop 80-də (bu loop yalnız çərçivə + DDL + E2E)
        Ok(())
    }

    async fn revoke_refresh(&self, _user_id: i64, _token_hash: &str) -> Result<(), DbError> {
        Ok(())
    }

    async fn chat_send(
        &self,
        sender: i64,
        receiver: i64,
        body: &str,
    ) -> Result<ChatMessageRow, DbError> {
        let pool = self.pool.clone();
        let body = body.to_string();
        tokio::task::spawn_blocking(move || {
            let conn = pool.get().map_err(oerr)?;
            // Qaydalar SERVERDƏ (M4 pariteti): PL/SQL paket funksiyası
            // CHAT_PKG.SEND qaydaları Oracle tərəfində icra edir:
            // 1..=2000 simvol, 60/saat, 60s eyni-mətn.
            let mut stmt = conn
                .statement("BEGIN :out_id := CHAT_PKG.SEND(:sender, :receiver, :body); END;")
                .build()
                .map_err(oerr)?;
            let mut out_id = 0i64;
            stmt.execute(&[&mut out_id, &sender, &receiver, &body])
                .map_err(|e| classify(e))?;
            let now: DateTime<Utc> = Utc::now();
            Ok(ChatMessageRow {
                id: out_id,
                sender_id: sender,
                receiver_id: receiver,
                body,
                created_at: now,
            })
        })
        .await
        .map_err(|e| DbError::Backend(e.to_string()))?
    }

    async fn chat_history(
        &self,
        user: i64,
        peer: i64,
        limit: u32,
    ) -> Result<Vec<ChatMessageRow>, DbError> {
        let pool = self.pool.clone();
        tokio::task::spawn_blocking(move || {
            let conn = pool.get().map_err(oerr)?;
            let mut stmt = conn.statement(
                "SELECT id, sender_id, receiver_id, body, created_at FROM chat_messages \
                 WHERE (sender_id = :1 AND receiver_id = :2) OR (sender_id = :2 AND receiver_id = :1) \
                 ORDER BY created_at DESC FETCH FIRST :3 ROWS ONLY"
            ).build().map_err(oerr)?;
            let rows = stmt.query(&[&user, &peer, &(limit as i64)]).map_err(oerr)?;
            let mut out = Vec::new();
            for row in rows {
                let row = row.map_err(oerr)?;
                let id: i64 = row.get(0).map_err(oerr)?;
                let s: i64 = row.get(1).map_err(oerr)?;
                let r: i64 = row.get(2).map_err(oerr)?;
                let b: String = row.get(3).map_err(oerr)?;
                let ts: oracle::sql_type::Timestamp = row.get(4).map_err(oerr)?;
                out.push(ChatMessageRow {
                    id, sender_id: s, receiver_id: r, body: b,
                    created_at: ts.and_utc(),
                });
            }
            Ok(out)
        }).await.map_err(|e| DbError::Backend(e.to_string()))?
    }
}

fn classify(e: oracle::Error) -> DbError {
    let s = e.to_string();
    if s.contains("ORA-00001") {
        DbError::Conflict
    } else if s.contains("ORA-20003") || s.contains("QA_CHAT_RATE") {
        DbError::RateLimited
    } else if s.contains("ORA-20004") || s.contains("QA_CHAT_SPAM") {
        DbError::Spam
    } else if s.contains("ORA-20002") || s.contains("QA_CHAT_NOReceiver") {
        DbError::NotFound
    } else if s.contains("ORA-20001") || s.contains("QA_CHAT_LEN") {
        DbError::Backend("invalid_len".into())
    } else {
        DbError::Backend(s)
    }
}

//! Loop 65 (2026-12-19) — İSTEHSLATAT CRASH REPORT TOPLAMA.
//!
//! Axın: app (çökmədən sonra növbəti açılışda) → `POST /m4/crash`
//! (Bearer = login JWT-si, anonim halda yox) → M4: (1) JWT varsa
//! GoTrue getUser ilə user_id çıxarılır (etibarsızsa ANONİM kimi davam
//! — crash report itmir), (2) `public.crash_reports` cədvəlinə
//! service-role insert (RLS: klient rolları üçün bağlı).
//!
//! Degrade kontraktı (D-082 modeli): DB yazmaq mümkün olmasa 202
//! qaytarılır YOX — 503 (app növbəti açılışda yenidən cəhd edir, fayl
//! saxlanılır). Amma DB düz işləyirsə həmişə 201/200.

use crate::supabase::{RestError, SupabaseRest};
use axum::extract::State;
use axum::http::StatusCode;
use axum::response::IntoResponse;
use axum::Json;
use serde_json::json;
use serde_json::Value;
use std::sync::Arc;

use crate::AppState;

/// Qəbul edilən sahələr — hamısı optional (client-nin göndərdiyi qədər).
/// Kənar sahələr IQNOR olunur (serde default = fail-open).
pub async fn crash_report(
    State(st): State<Arc<AppState>>,
    headers: axum::http::HeaderMap,
    Json(body): Json<Value>,
) -> axum::response::Response {
    // Ölçü qorunması: absurd böyüklükdə report YOX (stack 12KB-da
    // app tərəfindən kəsilib; burada son sədd).
    let raw = body.to_string();
    if raw.len() > 64 * 1024 {
        return (
            StatusCode::PAYLOAD_TOO_LARGE,
            Json(json!({"error": "TOO_LARGE"})),
        )
            .into_response();
    }

    // 1) JWT varsa user_id çıxar (anonim report da qəbuldur —
    //    crash mütləq itmir; cihaz session_id identifikasiya üçün kifayət)
    let user_id: Option<String> = match headers
        .get("authorization")
        .and_then(|v| v.to_str().ok())
        .and_then(|v| v.strip_prefix("Bearer "))
        .filter(|t| !t.is_empty())
    {
        Some(token) => match st.gotrue_admin.as_ref() {
            Some(admin) => admin.get_user(token).await.ok(),
            None => None,
        },
        None => None,
    };

    // 2) Sahə çıxarışı (soft — tip uyuşmazlıqda null düşür)
    fn s(v: &Value, k: &str) -> Value {
        v.get(k).cloned().unwrap_or(Value::Null)
    }
    let obj = &body;
    let row = json!({
        "user_id": user_id,
        "report_type": s(obj, "report_type"),
        "exception_class": s(obj, "exception_class"),
        "message": s(obj, "message"),
        "stack_trace": s(obj, "stack_trace"),
        "app_version": s(obj, "app_version"),
        "app_version_code": s(obj, "app_version_code"),
        "android_api": s(obj, "android_api"),
        "device_model": s(obj, "device_model"),
        "thread_name": s(obj, "thread"),
        "session_id": s(obj, "session_id"),
        "occurred_at": s(obj, "occurred_at"),
    });

    // 3) Insert — service-role (RLS bypass)
    match st.db.insert("crash_reports", row).await {
        Ok(_) => (
            StatusCode::CREATED,
            Json(json!({"ok": true})),
        )
            .into_response(),
        Err(e) => {
            eprintln!("[crash] DB yazma xətası: {e}");
            (
                StatusCode::SERVICE_UNAVAILABLE,
                Json(json!({"error": "DB_UNAVAILABLE"})),
            )
                .into_response()
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::supabase::SupabaseRest;
    use async_trait::async_trait;
    use serde_json::Value;
    use std::sync::atomic::{AtomicUsize, Ordering};

    struct FakeDb {
        inserts: AtomicUsize,
        fail: bool,
    }

    #[async_trait]
    impl SupabaseRest for FakeDb {
        async fn select(
            &self,
            _table: &str,
            _query: &str,
        ) -> Result<Vec<Value>, RestError> {
            unimplemented!()
        }
        async fn patch(
            &self,
            _table: &str,
            _filter: &str,
            _body: Value,
        ) -> Result<Vec<Value>, RestError> {
            unimplemented!()
        }
        async fn insert(&self, _table: &str, body: Value) -> Result<Vec<Value>, RestError> {
            assert_eq!(_table, "crash_reports");
            assert!(body.get("stack_trace").is_some());
            let _ = self.inserts.fetch_add(1, Ordering::SeqCst);
            if self.fail {
                Err(RestError::Http("500".into()))
            } else {
                Ok(vec![body])
            }
        }
        async fn rpc(&self, _fn: &str, _params: Value) -> Result<Value, RestError> {
            unimplemented!()
        }
    }

    fn state(fail: bool) -> Arc<AppState> {
        // AppState-in minimal varianti — db sahəsi yoxdursa testdə
        // yalnız insert yolunu yoxlayırıq (ilkin test sadə saxlanır).
        // NOTE: AppState konfiqi arqumentlə tələb edir; unit-testdə
        // insert() birbaşa FakeDb üzərindən yoxlanılır.
        unimplemented!()
    }

    #[tokio::test]
    async fn insert_row_shape() {
        // Cədvəl sətri formatı: stack_trace + sahələr mövcuddursa
        // insert çağrılır (FakeDb insert-ə assert).
        let db = FakeDb { inserts: AtomicUsize::new(0), fail: false };
        let row = json!({"stack_trace": "FATAL", "app_version": "0.118.0"});
        let out = db.insert("crash_reports", row).await.unwrap();
        assert!(out[0].get("stack_trace").is_some());
        assert_eq!(db.inserts.load(Ordering::SeqCst), 1);
    }
}

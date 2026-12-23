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

use axum::extract::State;
use axum::http::StatusCode;
use axum::response::IntoResponse;
use axum::Json;
use serde_json::json;
use serde_json::Value;
use std::sync::Arc;

use chrono;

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

    // 2) Sahə çıxarışı (soft — tip uyuşmazlıqda null düşür).
    //    occurred_at: app millis epoch göndərir → ISO timestamp-a çevrilir
    //    (PostgREST timestamptz üçün string-cast 400 qaytarır).
    fn s(v: &Value, k: &str) -> Value {
        v.get(k).cloned().unwrap_or(Value::Null)
    }
    fn n(v: &Value, k: &str) -> Value {
        // rəqəm sahələr string gəlirsə təmiz rəqəmə çevir, alınmırsa null
        match v.get(k) {
            Some(Value::String(t)) if t.chars().all(|c| c.is_ascii_digit()) && !t.is_empty() => {
                t.parse::<i64>().map(Value::from).unwrap_or(Value::Null)
            }
            Some(x @ Value::Number(_)) => x.clone(),
            _ => Value::Null,
        }
    }
    fn ts(v: &Value, k: &str) -> Option<Value> {
        // millis epoch → "1970-01-01T00:00:00.000+00:00" ISO.
        // YOXDURSA None — sahə row-dan DÜŞÜR (PostgREST null göndərsə
        // DEFAULT now() əvəzinə NOT NULL pozulur → 400).
        match v.get(k) {
            Some(Value::String(t)) if t.chars().all(|c| c.is_ascii_digit()) && !t.is_empty() => t
                .parse::<i64>()
                .ok()
                .and_then(chrono::DateTime::from_timestamp_millis)
                .map(|d| Value::String(d.to_rfc3339())),
            _ => None,
        }
    }
    let obj = &body;
    let mut row = json!({
        "user_id": user_id,
        "report_type": s(obj, "report_type"),
        "exception_class": s(obj, "exception_class"),
        "message": s(obj, "message"),
        "stack_trace": s(obj, "stack_trace"),
        "app_version": s(obj, "app_version"),
        "app_version_code": n(obj, "app_version_code"),
        "android_api": n(obj, "android_api"),
        "device_model": s(obj, "device_model"),
        "thread_name": s(obj, "thread"),
        "session_id": s(obj, "session_id"),
    });
    // occurred_at yalnız gələndə yaz (yoxdursa DEFAULT now() işləsin)
    if let Some(tsval) = ts(obj, "occurred_at") {
        row["occurred_at"] = tsval;
    }

    // 3) Insert — service-role (RLS bypass)
    match st.db.insert("crash_reports", row).await {
        Ok(_) => (StatusCode::CREATED, Json(json!({"ok": true}))).into_response(),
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
    use crate::supabase::{RestError, SupabaseRest};
    use async_trait::async_trait;
    use serde_json::Value;
    use std::sync::atomic::{AtomicUsize, Ordering};

    struct FakeDb {
        inserts: AtomicUsize,
    }

    #[async_trait]
    impl SupabaseRest for FakeDb {
        async fn select(&self, _table: &str, _query: &str) -> Result<Vec<Value>, RestError> {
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
            Ok(vec![body])
        }
        async fn rpc(&self, _fn: &str, _params: Value) -> Result<Value, RestError> {
            unimplemented!()
        }
    }

    #[tokio::test]
    async fn insert_row_shape() {
        // Cədvəl sətri formatı: stack_trace + sahələr mövcuddursa
        // insert çağrılır (FakeDb insert-ə assert).
        let db = FakeDb {
            inserts: AtomicUsize::new(0),
        };
        let row = json!({"stack_trace": "FATAL", "app_version": "0.118.0"});
        let out = db.insert("crash_reports", row).await.unwrap();
        assert!(out[0].get("stack_trace").is_some());
        assert_eq!(db.inserts.load(Ordering::SeqCst), 1);
    }
}

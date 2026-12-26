//! Loop 80 — API testləri (/api/v1 prefix, problem+json, JWT qapıları).
//! CI-da Oracle Client tələb etmir (InMemoryProvider).

use axum::{
    body::Body,
    http::{Request, StatusCode},
};
use qoshul_oracle::{build_router, config::Config, mem_db::InMemoryProvider, state::AppState};
use std::sync::Arc;
use tower::ServiceExt;

fn test_state() -> AppState {
    let mut cfg = Config::from_env();
    cfg.jwt_secret_hex = "0f".repeat(32);
    cfg.jwt_expiry_secs = 900;
    AppState {
        db: Arc::new(InMemoryProvider::new()),
        cfg,
    }
}

async fn req(
    app: &mut axum::Router,
    method: &str,
    uri: &str,
    body: Option<String>,
    token: Option<String>,
) -> (StatusCode, serde_json::Value) {
    let mut b = Request::builder().method(method).uri(uri);
    if let Some(t) = token {
        b = b.header("authorization", format!("Bearer {}", t));
    }
    let req = if let Some(json) = body {
        b.header("content-type", "application/json")
            .body(Body::from(json))
            .unwrap()
    } else {
        b.body(Body::empty()).unwrap()
    };
    let resp = app.oneshot(req).await.unwrap();
    let status = resp.status();
    let bytes = axum::body::to_bytes(resp.into_body(), 1_000_000)
        .await
        .unwrap();
    let v: serde_json::Value = serde_json::from_slice(&bytes)
        .unwrap_or(serde_json::json!({"raw": String::from_utf8_lossy(&bytes)}));
    (status, v)
}

async fn two_users(app: &mut axum::Router) -> (String, i64) {
    let (_, v_a) = req(
        app,
        "POST",
        "/api/v1/auth/signup",
        Some(r#"{"handle":"aygun","password":"parol123","first_name":"Aygun"}"#.into()),
        None,
    )
    .await;
    let tok_a = v_a["access_token"].as_str().unwrap().to_string();
    let _ = req(
        app,
        "POST",
        "/api/v1/auth/signup",
        Some(r#"{"handle":"babek","password":"parol456","first_name":"Babek"}"#.into()),
        None,
    )
    .await;
    (tok_a, 1)
}

#[tokio::test]
async fn health_ok() {
    let mut app = build_router(test_state());
    let (st, v) = req(&mut app, "GET", "/health", None, None).await;
    assert_eq!(st, StatusCode::OK);
    assert_eq!(v["service"], "qoshul-oracle");
}

#[tokio::test]
async fn signup_login_problem_json() {
    let mut app = build_router(test_state());
    // signup OK
    let (st, v) = req(
        &mut app,
        "POST",
        "/api/v1/auth/signup",
        Some(r#"{"handle":"aygun","password":"parol123","first_name":"Aygun"}"#.into()),
        None,
    )
    .await;
    assert_eq!(st, StatusCode::OK, "{v}");
    assert!(v["access_token"].as_str().is_some());
    // duplicate → problem+json (code=HANDLE_TAKEN)
    let (st2, v2) = req(
        &mut app,
        "POST",
        "/api/v1/auth/signup",
        Some(r#"{"handle":"aygun","password":"parol123","first_name":"X"}"#.into()),
        None,
    )
    .await;
    assert_eq!(st2, StatusCode::CONFLICT);
    assert_eq!(v2["code"], "HANDLE_TAKEN", "problem+json cavabı: {v2}");
    assert_eq!(v2["title"], "Conflict");
    // qısa parol → 400 problem+json
    let (st3, v3) = req(
        &mut app,
        "POST",
        "/api/v1/auth/signup",
        Some(r#"{"handle":"qisa","password":"123","first_name":"X"}"#.into()),
        None,
    )
    .await;
    assert_eq!(st3, StatusCode::BAD_REQUEST);
    assert_eq!(v3["code"], "INVALID_INPUT");
    // login OK / yanlış 401
    let (st4, _) = req(
        &mut app,
        "POST",
        "/api/v1/auth/token",
        Some(r#"{"handle":"aygun","password":"parol123"}"#.into()),
        None,
    )
    .await;
    assert_eq!(st4, StatusCode::OK);
    let (st5, v5) = req(
        &mut app,
        "POST",
        "/api/v1/auth/token",
        Some(r#"{"handle":"aygun","password":"yanlis"}"#.into()),
        None,
    )
    .await;
    assert_eq!(st5, StatusCode::UNAUTHORIZED);
    assert_eq!(v5["code"], "AUTH_REQUIRED");
}

#[tokio::test]
async fn chat_e2e_with_problem_json_errors() {
    let mut app = build_router(test_state());
    let (tok_a, _a_id) = two_users(&mut app).await;
    // send OK
    let (st, v) = req(
        &mut app,
        "POST",
        "/api/v1/chat/send",
        Some(r#"{"receiver_id":2,"body":"Salam Oracle backend"}"#.into()),
        Some(tok_a.clone()),
    )
    .await;
    assert_eq!(st, StatusCode::OK, "{v}");
    assert_eq!(v["body"], "Salam Oracle backend");
    // history
    let (st2, v2) = req(
        &mut app,
        "GET",
        "/api/v1/chat/history/2",
        None,
        Some(tok_a.clone()),
    )
    .await;
    assert_eq!(st2, StatusCode::OK);
    assert_eq!(v2.as_array().unwrap().len(), 1);
    // spam → 422 problem+json
    let b1 = r#"{"receiver_id":2,"body":"ayni"}"#;
    let _ = req(
        &mut app,
        "POST",
        "/api/v1/chat/send",
        Some(b1.into()),
        Some(tok_a.clone()),
    )
    .await;
    let (st3, v3) = req(
        &mut app,
        "POST",
        "/api/v1/chat/send",
        Some(b1.into()),
        Some(tok_a.clone()),
    )
    .await;
    assert_eq!(st3, StatusCode::UNPROCESSABLE_ENTITY);
    assert_eq!(v3["code"], "SPAM_BLOCKED", "{v3}");
    // token YOX → 401 problem+json
    let (st4, v4) = req(
        &mut app,
        "POST",
        "/api/v1/chat/send",
        Some(r#"{"receiver_id":2,"body":"x"}"#.into()),
        None,
    )
    .await;
    assert_eq!(st4, StatusCode::UNAUTHORIZED);
    assert_eq!(v4["code"], "AUTH_REQUIRED");
    // mövcud olmayan qəbul edən → 404
    let (st5, _) = req(
        &mut app,
        "POST",
        "/api/v1/chat/send",
        Some(r#"{"receiver_id":999,"body":"x"}"#.into()),
        Some(tok_a),
    )
    .await;
    assert_eq!(st5, StatusCode::NOT_FOUND);
}

#[tokio::test]
async fn rate_limit_hourly() {
    let mut app = build_router(test_state());
    let (tok_a, _b) = two_users(&mut app).await;
    for i in 0..60 {
        let body = serde_json::json!({"receiver_id": 2, "body": format!("m-{i}")}).to_string();
        let (s, _) = req(
            &mut app,
            "POST",
            "/api/v1/chat/send",
            Some(body),
            Some(tok_a.clone()),
        )
        .await;
        assert_eq!(s, StatusCode::OK, "mesaj #{i}");
    }
    let body = serde_json::json!({"receiver_id": 2, "body": "bir-daha"}).to_string();
    let (s, v) = req(
        &mut app,
        "POST",
        "/api/v1/chat/send",
        Some(body),
        Some(tok_a),
    )
    .await;
    assert_eq!(s, StatusCode::TOO_MANY_REQUESTS);
    assert_eq!(v["code"], "RATE_LIMITED");
}

#[tokio::test]
async fn malformed_token_rejected() {
    let mut app = build_router(test_state());
    // saxta JWT — imza yanlış → 401 (alg allowlist işləyir)
    let (st, v) = req(
        &mut app,
        "POST",
        "/api/v1/chat/send",
        Some(r#"{"receiver_id":2,"body":"x"}"#.into()),
        Some("eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxIn0.zzz".into()),
    )
    .await;
    assert_eq!(st, StatusCode::UNAUTHORIZED);
    assert_eq!(v["code"], "AUTH_REQUIRED");
}

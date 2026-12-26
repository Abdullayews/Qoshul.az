//! Loop 79 — qoshul-oracle API testləri (InMemoryProvider).
//! CI-da Oracle Client tələb etmir (hesabat §7 — DbProvider trait).

use axum::{
    body::Body,
    http::{Request, StatusCode},
};
use qoshul_oracle::{build_router, config::Config, mem_db::InMemoryProvider, state::AppState};
use std::sync::Arc;
use tower::ServiceExt; // oneshot

fn test_state() -> AppState {
    let mut cfg = Config::from_env();
    cfg.jwt_secret_hex = "0f".repeat(32); // test açarı — 64 hex
    cfg.jwt_expiry_secs = 900;
    AppState {
        db: Arc::new(InMemoryProvider::new()),
        cfg,
    }
}

async fn json_req(
    app: &mut axum::Router,
    method: &str,
    uri: &str,
    body: Option<String>,
    token: Option<String>,
) -> (StatusCode, serde_json::Value) {
    let mut b = Request::builder().method(method).uri(uri);
    if let Some(t) = token.clone() {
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

async fn signup_pair(app: &mut axum::Router) -> (String, i64, String, i64) {
    // iki istifadəçi — A (Aygun) və B (Babək)
    let (st_a, v_a) = json_req(
        app,
        "POST",
        "/auth/signup",
        Some(r#"{"handle":"aygun","password":"parol123","first_name":"Aygun"}"#.into()),
        None,
    )
    .await;
    assert_eq!(st_a, StatusCode::OK, "signup A: {v_a}");
    let a_tok = v_a["access_token"].as_str().unwrap().to_string();
    let (st_b, v_b) = json_req(
        app,
        "POST",
        "/auth/signup",
        Some(r#"{"handle":"babek","password":"parol456","first_name":"Babek"}"#.into()),
        None,
    )
    .await;
    assert_eq!(st_b, StatusCode::OK, "signup B: {v_b}");
    let b_tok = v_b["access_token"].as_str().unwrap().to_string();
    (a_tok, 1, b_tok, 2) // InMemory id-lər 1 və 2
}

#[tokio::test]
async fn health_ok() {
    let app = build_router(test_state());
    let (st, v) = json_req(&mut app.clone(), "GET", "/health", None, None).await;
    assert_eq!(st, StatusCode::OK);
    assert_eq!(v["service"], "qoshul-oracle");
    assert_eq!(v["ok"], true);
}

#[tokio::test]
async fn signup_and_login_flow() {
    let mut app = build_router(test_state());
    // signup
    let (st, v) = json_req(
        &mut app,
        "POST",
        "/auth/signup",
        Some(r#"{"handle":"aygun","password":"parol123","first_name":"Aygun"}"#.into()),
        None,
    )
    .await;
    assert_eq!(st, StatusCode::OK, "{v}");
    assert!(v["access_token"].as_str().is_some(), "JWT qayıtdı");
    // duplicate handle → 409
    let (st2, _) = json_req(
        &mut app,
        "POST",
        "/auth/signup",
        Some(r#"{"handle":"aygun","password":"x123456","first_name":"Aygun2"}"#.into()),
        None,
    )
    .await;
    assert_eq!(st2, StatusCode::CONFLICT);
    // login düzgün parol
    let (st3, v3) = json_req(
        &mut app,
        "POST",
        "/auth/token",
        Some(r#"{"handle":"aygun","password":"parol123"}"#.into()),
        None,
    )
    .await;
    assert_eq!(st3, StatusCode::OK, "{v3}");
    // login yanlış parol → 401
    let (st4, _) = json_req(
        &mut app,
        "POST",
        "/auth/token",
        Some(r#"{"handle":"aygun","password":"yanlis"}"#.into()),
        None,
    )
    .await;
    assert_eq!(st4, StatusCode::UNAUTHORIZED);
}

#[tokio::test]
async fn chat_send_and_history_e2e() {
    let mut app = build_router(test_state());
    let (a_tok, _a_id, _b_tok, b_id) = signup_pair(&mut app).await;
    // mesaj göndər
    let (st, v) = json_req(
        &mut app,
        "POST",
        "/chat/send",
        Some(format!(
            r#"{{"receiver_id":{},"body":"Salam Babək, bu Oracle backend testidir"}}"#,
            b_id
        )),
        Some(a_tok.clone()),
    )
    .await;
    assert_eq!(st, StatusCode::OK, "chat/send: {v}");
    assert!(
        v["id"].as_i64().is_some(),
        "mesaj ID Oracle tərəfindən verildi"
    );
    assert_eq!(v["body"], "Salam Babək, bu Oracle backend testidir");
    // tarixçə
    let (st2, v2) = json_req(
        &mut app,
        "GET",
        &format!("/chat/history/{}", b_id),
        None,
        Some(a_tok),
    )
    .await;
    assert_eq!(st2, StatusCode::OK);
    let arr = v2.as_array().unwrap();
    assert_eq!(arr.len(), 1, "bir mesaj: {v2}");
    assert_eq!(arr[0]["body"], "Salam Babək, bu Oracle backend testidir");
}

#[tokio::test]
async fn chat_rules_server_side() {
    let mut app = build_router(test_state());
    let (a_tok, _a, _b_tok, b_id) = signup_pair(&mut app).await;
    // spam: eyni mətn 2 dəfə < 60s → 422
    let b1 = format!(r#"{{"receiver_id":{},"body":"ayni-metn"}}"#, b_id);
    let (s1, _) = json_req(
        &mut app,
        "POST",
        "/chat/send",
        Some(b1.clone()),
        Some(a_tok.clone()),
    )
    .await;
    assert_eq!(s1, StatusCode::OK);
    let (s2, _) = json_req(
        &mut app,
        "POST",
        "/chat/send",
        Some(b1),
        Some(a_tok.clone()),
    )
    .await;
    assert_eq!(
        s2,
        StatusCode::UNPROCESSABLE_ENTITY,
        "spam qaydası: eyni mətn 60s"
    );
    // 2000+ simvol → 500 invalid_len (Backend variantı)
    let long = "x".repeat(2001);
    let body = serde_json::json!({"receiver_id": b_id, "body": long}).to_string();
    let (s3, _) = json_req(
        &mut app,
        "POST",
        "/chat/send",
        Some(body),
        Some(a_tok.clone()),
    )
    .await;
    assert_eq!(s3, StatusCode::INTERNAL_SERVER_ERROR, "uzunluq qaydası");
    // token YOX → 401
    let (s4, _) = json_req(
        &mut app,
        "POST",
        "/chat/send",
        Some(format!(r#"{{"receiver_id":{},"body":"s"}}"#, b_id)),
        None,
    )
    .await;
    assert_eq!(s4, StatusCode::UNAUTHORIZED, "JWT qapısı");
    // mövcud olmayan qəbul edən → 404
    let body = serde_json::json!({"receiver_id": 999, "body": "salam"}).to_string();
    let (s5, _) = json_req(&mut app, "POST", "/chat/send", Some(body), Some(a_tok)).await;
    assert_eq!(s5, StatusCode::NOT_FOUND);
}

#[tokio::test]
async fn rate_limit_hourly() {
    let mut app = build_router(test_state());
    let (a_tok, _a, _b_tok, b_id) = signup_pair(&mut app).await;
    // 60 mesaj — hamısı OK (fərqli mətnlər, spam qaçır)
    for i in 0..60 {
        let body =
            serde_json::json!({"receiver_id": b_id, "body": format!("mesaj-{i}")}).to_string();
        let (s, _) = json_req(
            &mut app,
            "POST",
            "/chat/send",
            Some(body),
            Some(a_tok.clone()),
        )
        .await;
        assert_eq!(s, StatusCode::OK, "mesaj #{i} göndərilməli idi");
    }
    // 61-ci → 429 rate-limit
    let body = serde_json::json!({"receiver_id": b_id, "body": "bir-daha"}).to_string();
    let (s, v) = json_req(&mut app, "POST", "/chat/send", Some(body), Some(a_tok)).await;
    assert_eq!(s, StatusCode::TOO_MANY_REQUESTS, "61-ci mesaj: {v}");
}

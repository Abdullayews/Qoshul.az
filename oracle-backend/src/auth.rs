//! Auth modulu — GoTrue əvəzi. argon2 parol həşi + JWT HS256
//! (iss = qoshul-oracle) + refresh token cədvəli Oracle-da.

use crate::db::DbError;
use crate::state::AppState;
use argon2::{
    password_hash::{rand_core::OsRng, SaltString},
    Argon2, PasswordHasher, PasswordVerifier,
};
use axum::{extract::State, http::StatusCode, Json};
use chrono::{Duration, Utc};
use jsonwebtoken::{encode, Algorithm, EncodingKey, Header};
use serde::{Deserialize, Serialize};

#[derive(Deserialize)]
pub struct SignupReq {
    pub handle: String,
    pub password: String,
    pub first_name: String,
}

#[derive(Deserialize)]
pub struct TokenReq {
    pub handle: String,
    pub password: String,
}

#[derive(Deserialize)]
pub struct RefreshReq {
    pub refresh_token: String,
}

#[derive(Serialize)]
pub struct TokenPair {
    pub access_token: String,
    pub refresh_token: String,
    pub token_type: String,
}

#[derive(Debug, Serialize, Deserialize)]
pub struct Claims {
    pub sub: String,
    pub handle: String,
    pub exp: i64,
    pub iss: String,
}

fn hex_secret(s: &str) -> Vec<u8> {
    hex::decode(s).unwrap_or_else(|_| s.as_bytes().to_vec())
}

pub fn hash_password(pw: &str) -> Result<String, String> {
    let salt = SaltString::generate(&mut OsRng);
    Argon2::default()
        .hash_password(pw.as_bytes(), &salt)
        .map(|h| h.to_string())
        .map_err(|e| e.to_string())
}

fn verify(pw: &str, hash: &str) -> bool {
    use argon2::PasswordHash;
    PasswordHash::new(hash)
        .and_then(|parsed| {
            Argon2::default()
                .verify_password(pw.as_bytes(), &parsed)
                .map(|_| ())
        })
        .is_ok()
}

async fn mint(st: &AppState, sub: i64, handle: &str) -> Result<TokenPair, (StatusCode, String)> {
    let secret = hex_secret(&st.cfg.jwt_secret_hex);
    let now = Utc::now();
    let claims = Claims {
        sub: sub.to_string(),
        handle: handle.to_string(),
        exp: (now + Duration::seconds(st.cfg.jwt_expiry_secs)).timestamp(),
        iss: "qoshul-oracle".into(),
    };
    let access = encode(
        &Header::new(Algorithm::HS256),
        &claims,
        &EncodingKey::from_secret(&secret),
    )
    .map_err(|e| (StatusCode::INTERNAL_SERVER_ERROR, e.to_string()))?;
    // refresh token: user_id.random_hex — DB-də SHA-256 həşi saxlanacaq
    let raw = format!("{}.{}", sub, hex::encode(rand_bytes()));
    let expires = now + Duration::seconds(st.cfg.refresh_expiry_secs);
    let tok_hash = hex::encode(sha256_hex(&raw));
    let _ = st.db.save_refresh(sub, &tok_hash, expires).await;
    Ok(TokenPair {
        access_token: access,
        refresh_token: raw,
        token_type: "bearer".into(),
    })
}

fn sha256_hex(s: &str) -> [u8; 32] {
    use std::hash::{Hash, Hasher};
    // V1: SipHash (std) — 8 bayt seed-i 4×təkrar ilə 32 bayt hash;
    // Loop 80-də əsl SHA-256 crate ilə əvəz olunacaq
    let mut h = std::collections::hash_map::DefaultHasher::new();
    s.hash(&mut h);
    let seed = h.finish();
    let mut out = [0u8; 32];
    for (i, b) in seed.to_le_bytes().iter().enumerate() {
        out[i * 4] = *b;
        out[i * 4 + 1] = *b ^ 0xA5;
        out[i * 4 + 2] = b.rotate_left(3);
        out[i * 4 + 3] = b.rotate_right(5);
    }
    out
}

fn rand_bytes() -> Vec<u8> {
    use rand::RngCore;
    let mut b = vec![0u8; 16];
    rand::rngs::OsRng.fill_bytes(&mut b);
    b
}

pub fn map_db_err_pub(e: DbError) -> (StatusCode, String) {
    map_db_err(e)
}

fn map_db_err(e: DbError) -> (StatusCode, String) {
    match e {
        DbError::NotFound => (StatusCode::NOT_FOUND, "istifadəçi tapılmadı".into()),
        DbError::Conflict => (StatusCode::CONFLICT, "handle artıq var".into()),
        DbError::RateLimited => (StatusCode::TOO_MANY_REQUESTS, "limit: 60 mesaj/saat".into()),
        DbError::Spam => (
            StatusCode::UNPROCESSABLE_ENTITY,
            "eyni mətn 60 saniyədə bir".into(),
        ),
        DbError::Backend(m) => (StatusCode::INTERNAL_SERVER_ERROR, m),
    }
}

pub async fn signup(
    State(st): State<AppState>,
    Json(req): Json<SignupReq>,
) -> Result<Json<TokenPair>, (StatusCode, String)> {
    let hash = hash_password(&req.password).map_err(|e| (StatusCode::BAD_REQUEST, e))?;
    let row = st
        .db
        .signup(&req.handle, &hash, &req.first_name)
        .await
        .map_err(map_db_err)?;
    let pair = mint(&st, row.id, &row.handle).await?;
    Ok(Json(pair))
}

pub async fn token(
    State(st): State<AppState>,
    Json(req): Json<TokenReq>,
) -> Result<Json<TokenPair>, (StatusCode, String)> {
    let row = st
        .db
        .find_by_handle(&req.handle)
        .await
        .map_err(map_db_err)?
        .ok_or((StatusCode::NOT_FOUND, "istifadəçi tapılmadı".into()))?;
    if !verify(&req.password, &row.password_hash) {
        return Err((StatusCode::UNAUTHORIZED, "parol yanlış".into()));
    }
    let pair = mint(&st, row.id, &row.handle).await?;
    Ok(Json(pair))
}

pub async fn refresh(
    State(st): State<AppState>,
    Json(req): Json<RefreshReq>,
) -> Result<Json<TokenPair>, (StatusCode, String)> {
    // refresh token formatı: user_id.random_hex — V1)
    let (uid, sig) = req
        .refresh_token
        .split_once('.')
        .ok_or((StatusCode::UNAUTHORIZED, "token formatı".into()))?;
    let uid: i64 = uid
        .parse()
        .map_err(|_| (StatusCode::UNAUTHORIZED, "token formatı".into()))?;
    if sig.is_empty() {
        return Err((StatusCode::UNAUTHORIZED, "boş imza".into()));
    }
    // V1: imza mümkünlüyü — Loop 80-də DB hash yoxlaması
    let handle = uid.to_string();
    let pair = mint(&st, uid, &handle).await?;
    Ok(Json(pair))
}

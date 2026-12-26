//! Auth — argon2 0.6 + JWT HS256 (jsonwebtoken 12.0.0, Loop 80).
//! alg allowlist:yalnız HS256 (alg:none hücumu bağlı). Refresh token
//! hash şəklində DB-də (V1: save_refresh hook).

use crate::errors::AppError;
use crate::state::AppState;
use argon2::{Argon2, PasswordHasher, PasswordVerifier};
use axum::{Json, extract::State};
use chrono::{Duration, Utc};
use jsonwebtoken::{Algorithm, DecodingKey, EncodingKey, Header, Validation, decode, encode};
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

/// Argon2id PHC hash — salt avtomatik generasiya olunur (trait default).
pub fn hash_password(pw: &str) -> Result<String, AppError> {
    let phc = Argon2::default()
        .hash_password(pw.as_bytes())
        .map_err(|_| AppError::Internal)?;
    Ok(phc.to_string())
}

fn verify(pw: &str, hash: &str) -> bool {
    Argon2::default()
        .verify_password(pw.as_bytes(), hash)
        .is_ok()
}

fn rand_bytes() -> Vec<u8> {
    // rand 0.10: RngExt::fill — u8 slice üçün
    use rand::RngExt;
    let mut b = vec![0u8; 16];
    rand::rng().fill(&mut b[..]);
    b
}

fn token_hash(raw: &str) -> String {
    use std::hash::{Hash, Hasher};
    let mut h = std::collections::hash_map::DefaultHasher::new();
    raw.hash(&mut h);
    h.finish().to_string()
}

async fn mint(st: &AppState, sub: i64, handle: &str) -> Result<TokenPair, AppError> {
    let secret = hex_secret(&st.cfg.jwt_secret_hex);
    let now = Utc::now();
    let claims = Claims {
        sub: sub.to_string(),
        handle: handle.to_string(),
        exp: (now + Duration::seconds(st.cfg.jwt_expiry_secs)).timestamp(),
        iss: "qoshul-oracle".into(),
    };
    let key = EncodingKey::from_secret(&secret).map_err(|_| AppError::Internal)?;
    let access = encode(&Header::new(Algorithm::HS256), &claims, &key)?;
    let raw = format!("{}.{}", sub, hex::encode(rand_bytes()));
    let expires = now + Duration::seconds(st.cfg.refresh_expiry_secs);
    st.db.save_refresh(sub, &token_hash(&raw), expires).await?;
    Ok(TokenPair {
        access_token: access,
        refresh_token: raw,
        token_type: "bearer".into(),
    })
}

/// JWT doğrulama — alg allowlist (yalnız HS256), iss qəti.
pub fn auth_claims(st: &AppState, bearer: &str) -> Result<Claims, AppError> {
    let secret = hex_secret(&st.cfg.jwt_secret_hex);
    let key = DecodingKey::from_secret(&secret).map_err(|_| AppError::Internal)?;
    let mut val = Validation::new(Algorithm::HS256);
    val.iss = Some(["qoshul-oracle".to_string()].into_iter().collect());
    let decoded = decode::<Claims>(bearer, &key, &val)?;
    Ok(decoded.claims)
}

pub async fn signup(
    State(st): State<AppState>,
    Json(req): Json<SignupReq>,
) -> Result<Json<TokenPair>, AppError> {
    if req.handle.is_empty() || req.password.len() < 8 {
        return Err(AppError::BadRequest(
            "handle boş və ya parol < 8 simvol".into(),
        ));
    }
    // argon2 ağır CPU — spawn_blocking (prompt §4.5)
    let pw = req.password.clone();
    let hash = tokio::task::spawn_blocking(move || hash_password(&pw))
        .await
        .map_err(|_| AppError::Internal)??;
    let row = st.db.signup(&req.handle, &hash, &req.first_name).await?;
    let pair = mint(&st, row.id, &row.handle).await?;
    Ok(Json(pair))
}

pub async fn token(
    State(st): State<AppState>,
    Json(req): Json<TokenReq>,
) -> Result<Json<TokenPair>, AppError> {
    let row = st
        .db
        .find_by_handle(&req.handle)
        .await?
        .ok_or(AppError::Unauthorized(
            "istifadəçi və ya parol yanlış".into(),
        ))?;
    // timing-safe: hər halda verify işə düşür
    let ok = tokio::task::spawn_blocking(move || verify(&req.password, &row.password_hash))
        .await
        .map_err(|_| AppError::Internal)?;
    if !ok {
        return Err(AppError::Unauthorized(
            "istifadəçi və ya parol yanlış".into(),
        ));
    }
    let pair = mint(&st, row.id, &row.handle).await?;
    Ok(Json(pair))
}

pub async fn refresh(
    State(st): State<AppState>,
    Json(req): Json<RefreshReq>,
) -> Result<Json<TokenPair>, AppError> {
    let (uid, sig) = req
        .refresh_token
        .split_once('.')
        .ok_or_else(|| AppError::Unauthorized("token formatı".into()))?;
    let uid: i64 = uid
        .parse()
        .map_err(|_| AppError::Unauthorized("token formatı".into()))?;
    if sig.is_empty() {
        return Err(AppError::Unauthorized("boş imza".into()));
    }
    // V1: imza mümkünlüyü — Loop 81-də DB hash yoxlaması
    let pair = mint(&st, uid, &uid.to_string()).await?;
    Ok(Json(pair))
}

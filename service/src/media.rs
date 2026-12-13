//! Media idarəetməsi (v0.107): `media_moves` növbəsini icra edir.
//!
//! Növbə RPC-lər tərəfindən doldurulur (username dəyişimi → prefix
//! köçürmə, tədbir yaradılışı → staging→slug, hesab silinməsi → purge).
//! Burada obyektlər Storage API ilə daşıyır/silir və
//! `media_rewrite_refs` RPC-si DB istinadlarını yeniləyir.

use serde_json::json;

#[derive(Debug, serde::Deserialize)]
struct MediaMove {
    id: i64,
    bucket: String,
    #[serde(rename = "kind")]
    kind: String,
    #[serde(rename = "oldPath")]
    old_path: String,
    #[serde(rename = "newPath", default)]
    new_path: String,
}

#[derive(Debug, Default, serde::Serialize)]
pub struct MediaJobReport {
    pub processed: u32,
    pub moved: u32,
    pub purged: u32,
    pub failed: u32,
}

const MAX_MOVES_PER_PASS: usize = 25;
const MAX_OBJECTS_PER_PREFIX: usize = 200;

/// Növbədəki PENDING sətirləri icra edir (idempotent, təkrar çağırıla bilər).
pub async fn run_media_job(supabase_url: &str, service_key: &str) -> MediaJobReport {
    let mut report = MediaJobReport::default();
    let http = reqwest::Client::new();
    let rest = format!("{}/rest/v1", supabase_url.trim_end_matches('/'));
    let storage = format!("{}/storage/v1", supabase_url.trim_end_matches('/'));

    let moves: Vec<MediaMove> = match http
        .get(format!(
            "{rest}/media_moves?status=eq.PENDING&order=id&limit={MAX_MOVES_PER_PASS}"
        ))
        .header("apikey", service_key)
        .header("Authorization", format!("Bearer {service_key}"))
        .send()
        .await
    {
        Ok(r) => r.json().await.unwrap_or_default(),
        Err(_) => return report,
    };

    for m in moves {
        // RUNNING kimi işarələ (başqa keçid eyni sətri götürməsin)
        let _ = http
            .patch(format!("{rest}/media_moves?id=eq.{}", m.id))
            .header("apikey", service_key)
            .header("Authorization", format!("Bearer {service_key}"))
            .header("Prefer", "return=minimal")
            .json(&json!({"status": "RUNNING", "attempts": 1}))
            .send()
            .await;

        let outcome = match m.kind.as_str() {
            "path" => {
                move_object(
                    &http,
                    &storage,
                    service_key,
                    &m.bucket,
                    &m.old_path,
                    &m.new_path,
                )
                .await
            }
            "prefix" => {
                move_prefix(
                    &http,
                    &storage,
                    service_key,
                    &m.bucket,
                    &m.old_path,
                    &m.new_path,
                )
                .await
            }
            "purge" => purge_prefix(&http, &storage, service_key, &m.bucket, &m.old_path).await,
            _ => Err(format!("bilinməyən növ: {}", m.kind)),
        };

        let (status, _n_done) = match outcome {
            Ok(n) => {
                report.moved += n.min(1) as u32;
                report.purged += n.saturating_sub(1) as u32;
                // DB istinadlarını yenilə (yalnız köçürmədə; purge-da ehtiyac yoxdur)
                if m.kind != "purge" {
                    let _ = http
                        .post(format!("{rest}/rpc/media_rewrite_refs"))
                        .header("apikey", service_key)
                        .header("Authorization", format!("Bearer {service_key}"))
                        .json(&json!({"p_old": m.old_path, "p_new": m.new_path}))
                        .send()
                        .await;
                }
                ("DONE", n)
            }
            Err(e) => {
                report.failed += 1;
                let _ = http
                    .patch(format!("{rest}/media_moves?id=eq.{}", m.id))
                    .header("apikey", service_key)
                    .header("Authorization", format!("Bearer {service_key}"))
                    .json(&json!({"status": "FAILED", "last_error": e}))
                    .send()
                    .await;
                report.processed += 1;
                continue;
            }
        };
        let _ = http
            .patch(format!("{rest}/media_moves?id=eq.{}", m.id))
            .header("apikey", service_key)
            .header("Authorization", format!("Bearer {service_key}"))
            .json(&json!({"status": status, "processed_at": "now()"}))
            .send()
            .await;
        report.processed += 1;
    }
    report
}

async fn storage_ok(resp: reqwest::Response) -> Result<(), String> {
    if resp.status().is_success() {
        Ok(())
    } else {
        Err(format!("HTTP {}", resp.status()))
    }
}

async fn move_object(
    http: &reqwest::Client,
    storage: &str,
    key: &str,
    bucket: &str,
    from: &str,
    to: &str,
) -> Result<usize, String> {
    storage_ok(
        http.post(format!("{storage}/object/move/{bucket}"))
            .header("apikey", key)
            .header("Authorization", format!("Bearer {key}"))
            .json(&json!({"sourceKey": from, "destinationKey": to}))
            .send()
            .await
            .map_err(|e| e.to_string())?,
    )
    .await?;
    Ok(1)
}

async fn list_prefix(
    http: &reqwest::Client,
    storage: &str,
    key: &str,
    bucket: &str,
    prefix: &str,
) -> Result<Vec<String>, String> {
    let rows: Vec<serde_json::Value> = http
        .post(format!("{storage}/object/list/{bucket}"))
        .header("apikey", key)
        .header("Authorization", format!("Bearer {key}"))
        .json(
            &json!({"prefix": prefix, "limit": MAX_OBJECTS_PER_PREFIX, "offset": 0, "search": ""}),
        )
        .send()
        .await
        .map_err(|e| e.to_string())?
        .json()
        .await
        .map_err(|e| e.to_string())?;
    Ok(rows
        .into_iter()
        .filter_map(|o| o.get("name").and_then(|n| n.as_str()).map(str::to_owned))
        .collect())
}

async fn move_prefix(
    http: &reqwest::Client,
    storage: &str,
    key: &str,
    bucket: &str,
    old_prefix: &str,
    new_prefix: &str,
) -> Result<usize, String> {
    let names = list_prefix(http, storage, key, bucket, old_prefix).await?;
    let mut done = 0;
    for name in names {
        let tail = name.strip_prefix(old_prefix).unwrap_or(&name);
        let dest = format!("{new_prefix}{tail}");
        if move_object(http, storage, key, bucket, &name, &dest)
            .await
            .is_ok()
        {
            done += 1;
        }
    }
    Ok(done.max(1)) // boş qovluq da "uğurlu" hesab olunur
}

async fn purge_prefix(
    http: &reqwest::Client,
    storage: &str,
    key: &str,
    bucket: &str,
    prefix: &str,
) -> Result<usize, String> {
    let names = list_prefix(http, storage, key, bucket, prefix).await?;
    let mut done = 1;
    for name in &names {
        let resp = http
            .delete(format!("{storage}/object/{bucket}/{name}"))
            .header("apikey", key)
            .header("Authorization", format!("Bearer {key}"))
            .send()
            .await
            .map_err(|e| e.to_string())?;
        if resp.status().is_success() {
            done += 1;
        }
    }
    Ok(done)
}

//! qoshul-oracle — giriş nöqtəsi (Loop 80: graceful shutdown).
//! Feature qapısı: default → InMemory (CI), oracle-db → REAL Oracle.

use qoshul_oracle::{build_router, config::Config, state::AppState};
use std::sync::Arc;

#[tokio::main]
async fn main() -> anyhow::Result<()> {
    tracing_subscriber::fmt().with_env_filter("info").init();
    let cfg = Config::from_env();

    #[cfg(feature = "oracle-db")]
    let provider: Arc<dyn qoshul_oracle::db::DbProvider> = {
        let p = qoshul_oracle::oracle_db::OracleProvider::connect(
            &cfg.db_user,
            &cfg.db_password,
            &cfg.db_conn,
        )?;
        Arc::new(p)
    };

    #[cfg(not(feature = "oracle-db"))]
    let provider: Arc<dyn qoshul_oracle::db::DbProvider> = {
        tracing::warn!("oracle-db feature deaktiv — InMemoryProvider (CI/test rejimi)");
        Arc::new(qoshul_oracle::mem_db::InMemoryProvider::new())
    };

    let state = AppState {
        db: provider,
        cfg: cfg.clone(),
    };
    let app = build_router(state);

    let addr = format!("0.0.0.0:{}", cfg.port);
    let listener = tokio::net::TcpListener::bind(&addr).await?;
    tracing::info!("qoshul-oracle {} ünvanında dinləyir", addr);
    // Graceful shutdown — Ctrl+C / SIGTERM (prompt §4.7)
    axum::serve(listener, app)
        .with_graceful_shutdown(shutdown_signal())
        .await?;
    Ok(())
}

async fn shutdown_signal() {
    let ctrl_c = async {
        tokio::signal::ctrl_c().await.ok();
    };
    #[cfg(unix)]
    let terminate = async {
        tokio::signal::unix::signal(tokio::signal::unix::SignalKind::terminate())
            .expect("SIGTERM handler")
            .recv()
            .await;
    };
    #[cfg(not(unix))]
    let terminate = std::future::pending::<()>();
    tokio::select! {
        _ = ctrl_c => {},
        _ = terminate => {},
    }
}

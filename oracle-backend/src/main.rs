//! qoshul-oracle — giriş nöqtəsi. Feature qapısı:
//! default → InMemoryProvider (CI/test), oracle-db → REAL Oracle pool.
//! VPS deploy: ORACLE_USER/PASSWORD/CONN env-ləri.

use qoshul_oracle::{build_router, config::Config, state::AppState};
use std::sync::Arc;

#[tokio::main]
async fn main() {
    tracing_subscriber::fmt().with_env_filter("info").init();
    let cfg = Config::from_env();

    #[cfg(feature = "oracle-db")]
    let provider: Arc<dyn qoshul_oracle::db::DbProvider> = {
        let p = qoshul_oracle::oracle_db::OracleProvider::connect(
            &cfg.db_user,
            &cfg.db_password,
            &cfg.db_conn,
        )
        .expect("Oracle bağlantısı (ORACLE_USER/PASSWORD/CONN env-ləri)");
        Arc::new(p)
    };

    #[cfg(not(feature = "oracle-db"))]
    let provider: Arc<dyn qoshul_oracle::db::DbProvider> = {
        tracing::warn!("oracle-db featurei deaktiv — InMemoryProvider (CI/test rejimi)");
        Arc::new(qoshul_oracle::mem_db::InMemoryProvider::new())
    };

    let state = AppState {
        db: provider,
        cfg: cfg.clone(),
    };
    let app = build_router(state);

    let addr = format!("0.0.0.0:{}", cfg.port);
    let listener = tokio::net::TcpListener::bind(&addr)
        .await
        .expect("port bind");
    tracing::info!("qoshul-oracle {} ünvanında dinləyir", addr);
    axum::serve(listener, app).await.expect("serve");
}

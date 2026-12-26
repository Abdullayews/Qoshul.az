//! AppState — DbProvider-in Arc + konfiq.
use crate::config::Config;
use crate::db::DbProvider;
use std::sync::Arc;

#[derive(Clone)]
pub struct AppState {
    pub db: Arc<dyn DbProvider>,
    pub cfg: Config,
}

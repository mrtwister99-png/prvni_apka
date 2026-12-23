/// Zpráva je česky a dá se rovnou ukázat uživateli.
#[derive(Debug, thiserror::Error, uniffi::Error)]
#[uniffi(flat_error)]
pub enum CoreError {
    #[error("{0}")]
    Invalid(String),
    #[error("{0}")]
    NotFound(String),
    #[error("Chyba databáze: {0}")]
    Database(#[from] rusqlite::Error),
    #[error("Zálohu nelze načíst: {0}")]
    Backup(String),
}

pub(crate) type Result<T> = std::result::Result<T, CoreError>;

pub(crate) fn invalid<T>(message: &str) -> Result<T> {
    Err(CoreError::Invalid(message.to_string()))
}

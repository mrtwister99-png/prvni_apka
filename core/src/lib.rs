//! Jádro appky knendlik: data, pravidla a výpočty.
//! Peníze jsou všude v haléřích (`i64`), čas v milisekundách od 1. 1. 1970 (UTC).

mod backup;
mod db;
mod error;
mod model;
mod movements;
mod notes;
mod overview;
mod pockets;
mod stock;
mod trash;

pub use db::Finapp;
pub use error::CoreError;
pub use model::*;

uniffi::setup_scaffolding!();

use std::collections::BTreeMap;

use rusqlite::params;
use serde::{Deserialize, Serialize};

use crate::db::{Finapp, now_ms, set_meta};
use crate::error::{CoreError, Result};
use crate::model::*;
use crate::movements::{MOVEMENT_COLUMNS, movement_from_row};
use crate::notes::{NOTE_COLUMNS, note_from_row};
use crate::overview::all_closings;
use crate::pockets::{POCKET_COLUMNS, pocket_from_row};
use crate::stock::{ensure_not_negative, stock_from_row};

const FORMAT: &str = "knendlik-zaloha";
const VERSION: u32 = 1;

#[derive(Serialize, Deserialize)]
struct Backup {
    format: String,
    version: u32,
    exported_at: i64,
    meta: BTreeMap<String, String>,
    pockets: Vec<Pocket>,
    stock_moves: Vec<StockMove>,
    movements: Vec<Movement>,
    notes: Vec<Note>,
    closings: Vec<Closing>,
}

fn broken(message: impl ToString) -> CoreError {
    CoreError::Backup(message.to_string())
}

#[uniffi::export]
impl Finapp {
    /// Celá databáze (včetně koše) jako čitelný JSON. Soubor zapisuje Kotlin.
    pub fn export_backup(&self) -> Result<String> {
        self.read(|c| {
            macro_rules! all {
                ($sql:expr, $map:expr) => {
                    c.prepare($sql.as_ref())?
                        .query_map([], $map)?
                        .collect::<rusqlite::Result<Vec<_>>>()?
                };
            }
            let meta = c
                .prepare("SELECT key, value FROM meta WHERE key <> 'revision'")?
                .query_map([], |r| Ok((r.get(0)?, r.get(1)?)))?
                .collect::<rusqlite::Result<_>>()?;
            let backup = Backup {
                format: FORMAT.into(),
                version: VERSION,
                exported_at: now_ms(),
                meta,
                pockets: all!(format!("SELECT {POCKET_COLUMNS} FROM pocket ORDER BY id"), pocket_from_row),
                stock_moves: all!(
                    "SELECT id, delta, note, at, deleted_at FROM stock_move ORDER BY id",
                    stock_from_row
                ),
                movements: all!(
                    format!("SELECT {MOVEMENT_COLUMNS} FROM movement m ORDER BY m.id"),
                    movement_from_row
                ),
                notes: all!(format!("SELECT {NOTE_COLUMNS} FROM note ORDER BY id"), note_from_row),
                closings: all_closings(c)?,
            };
            serde_json::to_string_pretty(&backup).map_err(broken)
        })
    }

    /// Nahradí všechna data obsahem zálohy. Když je záloha vadná, nezmění se nic.
    pub fn import_backup(&self, json: String) -> Result<()> {
        let b: Backup = serde_json::from_str(&json).map_err(broken)?;
        if b.format != FORMAT {
            return Err(broken("tohle není záloha téhle appky"));
        }
        if b.version != VERSION {
            return Err(broken("záloha je z jiné verze appky"));
        }
        if b.pockets.iter().filter(|p| p.kind == PocketKind::Cash && p.deleted_at.is_none()).count() != 1 {
            return Err(broken("chybí hotovost"));
        }
        // Porušená pravidla databáze jsou u importu vada zálohy.
        let bad = |e: rusqlite::Error| broken(e);
        self.write(|tx| {
            tx.execute_batch(
                "DELETE FROM movement; DELETE FROM stock_move; DELETE FROM pocket;
                 DELETE FROM note; DELETE FROM closing; DELETE FROM meta WHERE key <> 'revision';",
            )?;
            for (key, value) in b.meta.iter().filter(|(k, _)| *k != "revision") {
                set_meta(tx, key, value)?;
            }
            for p in &b.pockets {
                tx.execute(
                    "INSERT INTO pocket VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10)",
                    params![p.id, p.kind.as_str(), p.name, p.category, p.target, p.due,
                        p.favorite_slot, p.created_at, p.deleted_at, p.purged],
                )
                .map_err(bad)?;
            }
            for s in &b.stock_moves {
                tx.execute(
                    "INSERT INTO stock_move VALUES (?1, ?2, ?3, ?4, ?5)",
                    params![s.id, s.delta, s.note, s.at, s.deleted_at],
                )
                .map_err(bad)?;
            }
            for m in &b.movements {
                tx.execute(
                    "INSERT INTO movement VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10)",
                    params![m.id, m.from_id, m.to_id, m.amount, m.title, m.note, m.opening,
                        m.at, m.stock_move_id, m.deleted_at],
                )
                .map_err(bad)?;
            }
            for n in &b.notes {
                tx.execute(
                    "INSERT INTO note VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9)",
                    params![n.id, n.kind.as_str(), n.title, n.detail, n.done, n.favorite,
                        n.created_at, n.updated_at, n.deleted_at],
                )
                .map_err(bad)?;
            }
            for c in &b.closings {
                tx.execute(
                    "INSERT INTO closing VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7)",
                    params![c.id, c.from_ms, c.to_ms, c.income, c.expense, c.stock_value, c.saved_at],
                )
                .map_err(bad)?;
            }
            ensure_not_negative(tx)
        })
    }
}

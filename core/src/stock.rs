use rusqlite::{Connection, params};

use crate::db::{Finapp, now_ms};
use crate::error::{CoreError, Result, invalid};
use crate::model::*;
use crate::movements::insert_movement;

const MAX_PIECES: i64 = 1_000_000;
/// Kus na skladě má pevně 1 200 Kč.
const PIECE_PRICE: i64 = 120_000;

pub(crate) fn stock_count(c: &Connection) -> Result<i64> {
    Ok(c.query_row(
        "SELECT COALESCE(SUM(delta), 0) FROM stock_move WHERE deleted_at IS NULL",
        [],
        |r| r.get(0),
    )?)
}

/// Volá se uvnitř transakce; chyba vrátí celou změnu zpět.
pub(crate) fn ensure_not_negative(c: &Connection) -> Result<()> {
    if stock_count(c)? < 0 {
        return invalid("Na skladě není tolik kusů.");
    }
    Ok(())
}

pub(crate) fn stock_value(c: &Connection) -> Result<i64> {
    stock_count(c)?
        .checked_mul(PIECE_PRICE)
        .ok_or_else(|| CoreError::Invalid("Hodnota skladu je příliš velká.".into()))
}

fn insert_stock(c: &Connection, delta: i64, note: &str, at: i64) -> Result<i64> {
    if delta == 0 || delta.unsigned_abs() > MAX_PIECES as u64 {
        return invalid("Neplatný počet kusů.");
    }
    c.execute(
        "INSERT INTO stock_move (delta, note, at) VALUES (?1, ?2, ?3)",
        params![delta, note.trim(), at],
    )?;
    let id = c.last_insert_rowid();
    ensure_not_negative(c)?;
    Ok(id)
}

#[uniffi::export]
impl Finapp {
    /// Přidání (kladné) nebo ubrání (záporné) kusů bez peněz.
    pub fn change_stock(&self, delta: i64, note: String, at: i64) -> Result<()> {
        self.write(|tx| insert_stock(tx, delta, &note, at).map(|_| ()))
    }

    /// Prodej: ubere kusy a peníze připíše do kapsy `to_id`.
    /// Bez `amount` se použije počet × cena za kus.
    pub fn sell_stock(
        &self,
        count: i64,
        to_id: i64,
        amount: Option<i64>,
        note: String,
        at: i64,
    ) -> Result<()> {
        if count <= 0 || count > MAX_PIECES {
            return invalid("Neplatný počet kusů.");
        }
        self.write(|tx| {
            let amount = match amount {
                Some(a) => a,
                None => count * PIECE_PRICE,
            };
            let stock_id = insert_stock(tx, -count, &note, at)?;
            let movement = NewMovement {
                from_id: None,
                to_id: Some(to_id),
                amount,
                title: format!("Prodej ze skladu ({count} ks)"),
                note: note.clone(),
                at,
            };
            insert_movement(tx, &movement, false, Some(stock_id))?;
            Ok(())
        })
    }

    pub fn stock_history(&self) -> Result<Vec<StockMove>> {
        self.read(|c| {
            let mut stmt = c.prepare(
                "SELECT id, delta, note, at, deleted_at FROM stock_move
                 WHERE deleted_at IS NULL ORDER BY at DESC, id DESC",
            )?;
            let rows = stmt.query_map([], stock_from_row)?;
            Ok(rows.collect::<rusqlite::Result<_>>()?)
        })
    }

    pub fn stock_summary(&self, from_ms: Option<i64>, to_ms: Option<i64>) -> Result<StockSummary> {
        self.read(|c| {
            let range = "deleted_at IS NULL AND (?1 IS NULL OR at >= ?1) AND (?2 IS NULL OR at < ?2)";
            let period_change = c.query_row(
                &format!("SELECT COALESCE(SUM(delta), 0) FROM stock_move WHERE {range}"),
                params![from_ms, to_ms],
                |r| r.get(0),
            )?;
            let sold_amount = c.query_row(
                &format!(
                    "SELECT COALESCE(SUM(amount), 0) FROM movement
                     WHERE stock_move_id IS NOT NULL AND {range}"
                ),
                params![from_ms, to_ms],
                |r| r.get(0),
            )?;
            Ok(StockSummary {
                count: stock_count(c)?,
                piece_price: PIECE_PRICE,
                value: stock_value(c)?,
                sold_amount,
                period_change,
            })
        })
    }

    /// Smaže ruční změnu skladu. Prodej se maže přes jeho peněžní záznam.
    pub fn delete_stock_move(&self, id: i64) -> Result<()> {
        self.write(|tx| {
            let linked: bool = tx.query_row(
                "SELECT EXISTS(SELECT 1 FROM movement WHERE stock_move_id = ?1)",
                [id],
                |r| r.get(0),
            )?;
            if linked {
                return invalid("Tohle je prodej, smaž jeho záznam o penězích.");
            }
            let changed = tx.execute(
                "UPDATE stock_move SET deleted_at = ?2 WHERE id = ?1 AND deleted_at IS NULL",
                params![id, now_ms()],
            )?;
            if changed == 0 {
                return Err(CoreError::NotFound("Záznam skladu neexistuje.".into()));
            }
            ensure_not_negative(tx)
        })
    }
}

pub(crate) fn stock_from_row(r: &rusqlite::Row) -> rusqlite::Result<StockMove> {
    Ok(StockMove {
        id: r.get(0)?,
        delta: r.get(1)?,
        note: r.get(2)?,
        at: r.get(3)?,
        deleted_at: r.get(4)?,
    })
}

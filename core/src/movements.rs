use rusqlite::{Connection, OptionalExtension, Row, params};

use crate::db::{Finapp, now_ms};
use crate::error::{CoreError, Result, invalid};
use crate::model::*;
use crate::pockets::live_pocket;

/// Deset bilionů korun; součty se tak nepřiblíží přetečení `i64`.
pub(crate) const MAX_AMOUNT: i64 = 1_000_000_000_000_000;

// Příjem a výdaj jsou jen peníze zvenku a ven. Pohyby dlužníka proti „ven“
// (odpuštěný nebo ručně navýšený dluh) peníze nejsou.
pub(crate) const IS_INCOME: &str = "m.from_id IS NULL AND m.opening = 0 AND m.to_id IN
    (SELECT id FROM pocket WHERE kind <> 'debtor')";
pub(crate) const IS_EXPENSE: &str = "m.to_id IS NULL AND m.opening = 0 AND m.from_id IN
    (SELECT id FROM pocket WHERE kind <> 'debtor')";

pub(crate) const MOVEMENT_COLUMNS: &str =
    "m.id, m.from_id, m.to_id, m.amount, m.title, m.note, m.opening, m.at, m.stock_move_id, m.deleted_at";

pub(crate) fn movement_from_row(r: &Row) -> rusqlite::Result<Movement> {
    Ok(Movement {
        id: r.get(0)?,
        from_id: r.get(1)?,
        to_id: r.get(2)?,
        amount: r.get(3)?,
        title: r.get(4)?,
        note: r.get(5)?,
        opening: r.get(6)?,
        at: r.get(7)?,
        stock_move_id: r.get(8)?,
        deleted_at: r.get(9)?,
    })
}

fn live_movement(c: &Connection, id: i64) -> Result<Movement> {
    c.query_row(
        &format!("SELECT {MOVEMENT_COLUMNS} FROM movement m WHERE m.id = ?1 AND m.deleted_at IS NULL"),
        [id],
        movement_from_row,
    )
    .optional()?
    .ok_or_else(|| CoreError::NotFound("Záznam neexistuje nebo je v koši.".into()))
}

fn check(title: &str, amount: i64) -> Result<String> {
    let title = title.trim();
    if title.is_empty() {
        return invalid("Název nesmí být prázdný.");
    }
    if amount <= 0 || amount > MAX_AMOUNT {
        return invalid("Částka musí být větší než 0.");
    }
    Ok(title.to_string())
}

pub(crate) fn insert_movement(
    c: &Connection,
    new: &NewMovement,
    opening: bool,
    stock_move_id: Option<i64>,
) -> Result<i64> {
    let title = check(&new.title, new.amount)?;
    if new.from_id == new.to_id {
        return invalid("Vyber, odkud a kam peníze jdou.");
    }
    for id in [new.from_id, new.to_id].into_iter().flatten() {
        live_pocket(c, id)?;
    }
    c.execute(
        "INSERT INTO movement (from_id, to_id, amount, title, note, opening, at, stock_move_id)
         VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8)",
        params![new.from_id, new.to_id, new.amount, title, new.note.trim(), opening, new.at, stock_move_id],
    )?;
    Ok(c.last_insert_rowid())
}

pub(crate) fn query_movements(
    c: &Connection,
    q: &MovementQuery,
    skip_opening: bool,
) -> Result<Vec<MovementView>> {
    let direction = match (q.pocket_id, q.direction) {
        (Some(_), Direction::Both) => "(m.from_id = ?1 OR m.to_id = ?1)",
        (Some(_), Direction::In) => "m.to_id = ?1",
        (Some(_), Direction::Out) => "m.from_id = ?1",
        (None, Direction::Both) => "?1 IS NULL",
        (None, Direction::In) => &format!("?1 IS NULL AND {IS_INCOME}"),
        (None, Direction::Out) => &format!("?1 IS NULL AND {IS_EXPENSE}"),
    };
    let order = match q.sort {
        SortOrder::Newest => "m.at DESC, m.id DESC",
        SortOrder::Oldest => "m.at, m.id",
        SortOrder::Highest => "m.amount DESC, m.at DESC",
        SortOrder::Lowest => "m.amount, m.at DESC",
    };
    let opening = if skip_opening { "AND m.opening = 0" } else { "" };
    let sql = format!(
        "SELECT {MOVEMENT_COLUMNS},
            f.id, f.kind, f.name, f.category, t.id, t.kind, t.name, t.category
         FROM movement m
         LEFT JOIN pocket f ON f.id = m.from_id
         LEFT JOIN pocket t ON t.id = m.to_id
         WHERE m.deleted_at IS NULL AND {direction} {opening}
           AND (?2 IS NULL OR m.at >= ?2) AND (?3 IS NULL OR m.at < ?3)
         ORDER BY {order} LIMIT ?4"
    );
    let pocket_ref = |r: &Row, at: usize| -> rusqlite::Result<Option<PocketRef>> {
        let Some(id) = r.get::<_, Option<i64>>(at)? else { return Ok(None) };
        Ok(Some(PocketRef {
            id,
            kind: PocketKind::parse(&r.get::<_, String>(at + 1)?),
            name: r.get(at + 2)?,
            category: r.get(at + 3)?,
        }))
    };
    let mut stmt = c.prepare(&sql)?;
    let limit = q.limit.map_or(-1, i64::from);
    let rows = stmt.query_map(params![q.pocket_id, q.from_ms, q.to_ms, limit], |r| {
        Ok(MovementView {
            movement: movement_from_row(r)?,
            from: pocket_ref(r, 10)?,
            to: pocket_ref(r, 14)?,
        })
    })?;
    Ok(rows.collect::<rusqlite::Result<_>>()?)
}

#[uniffi::export]
impl Finapp {
    pub fn add_movement(&self, new: NewMovement) -> Result<Movement> {
        self.write(|tx| {
            let id = insert_movement(tx, &new, false, None)?;
            live_movement(tx, id)
        })
    }

    pub fn update_movement(
        &self,
        id: i64,
        title: String,
        note: String,
        amount: i64,
        at: i64,
    ) -> Result<Movement> {
        let title = check(&title, amount)?;
        self.write(|tx| {
            live_movement(tx, id)?;
            tx.execute(
                "UPDATE movement SET title = ?2, note = ?3, amount = ?4, at = ?5 WHERE id = ?1",
                params![id, title, note.trim(), amount, at],
            )?;
            live_movement(tx, id)
        })
    }

    pub fn movements(&self, query: MovementQuery) -> Result<Vec<MovementView>> {
        self.read(|c| query_movements(c, &query, false))
    }

    /// Do koše. U prodeje ze skladu se vrátí i kusy.
    pub fn delete_movement(&self, id: i64) -> Result<()> {
        self.write(|tx| {
            let movement = live_movement(tx, id)?;
            let now = now_ms();
            tx.execute("UPDATE movement SET deleted_at = ?2 WHERE id = ?1", params![id, now])?;
            if let Some(stock_id) = movement.stock_move_id {
                tx.execute(
                    "UPDATE stock_move SET deleted_at = ?2 WHERE id = ?1",
                    params![stock_id, now],
                )?;
                crate::stock::ensure_not_negative(tx)?;
            }
            Ok(())
        })
    }
}

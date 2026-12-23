use rusqlite::{Connection, OptionalExtension, Row, params};

use crate::db::{Finapp, now_ms};
use crate::error::{CoreError, Result, invalid};
use crate::model::*;
use crate::movements::{MAX_AMOUNT, insert_movement};

impl PocketKind {
    pub(crate) fn as_str(self) -> &'static str {
        match self {
            Self::Cash => "cash",
            Self::Account => "account",
            Self::Debtor => "debtor",
            Self::Goal => "goal",
        }
    }

    pub(crate) fn parse(s: &str) -> Self {
        // Jiné hodnoty nepustí CHECK v databázi.
        match s {
            "account" => Self::Account,
            "debtor" => Self::Debtor,
            "goal" => Self::Goal,
            _ => Self::Cash,
        }
    }
}

pub(crate) const POCKET_COLUMNS: &str =
    "id, kind, name, category, target, due, favorite_slot, created_at, deleted_at, purged";

pub(crate) fn pocket_from_row(r: &Row) -> rusqlite::Result<Pocket> {
    Ok(Pocket {
        id: r.get(0)?,
        kind: PocketKind::parse(&r.get::<_, String>(1)?),
        name: r.get(2)?,
        category: r.get(3)?,
        target: r.get(4)?,
        due: r.get(5)?,
        favorite_slot: r.get(6)?,
        created_at: r.get(7)?,
        deleted_at: r.get(8)?,
        purged: r.get(9)?,
    })
}

/// Kapsa, která není v koši.
pub(crate) fn live_pocket(c: &Connection, id: i64) -> Result<Pocket> {
    c.query_row(
        &format!("SELECT {POCKET_COLUMNS} FROM pocket WHERE id = ?1 AND deleted_at IS NULL"),
        [id],
        pocket_from_row,
    )
    .optional()?
    .ok_or_else(|| CoreError::NotFound("Položka neexistuje nebo je v koši.".into()))
}

pub(crate) fn balances(c: &Connection, kind: PocketKind) -> Result<Vec<PocketBalance>> {
    let mut stmt = c.prepare(&format!(
        "SELECT {POCKET_COLUMNS},
            COALESCE((SELECT SUM(amount) FROM movement m WHERE m.to_id = p.id AND m.deleted_at IS NULL), 0)
          - COALESCE((SELECT SUM(amount) FROM movement m WHERE m.from_id = p.id AND m.deleted_at IS NULL), 0)
         FROM pocket p WHERE p.kind = ?1 AND p.deleted_at IS NULL ORDER BY p.id"
    ))?;
    let rows = stmt.query_map([kind.as_str()], |r| {
        Ok(PocketBalance { pocket: pocket_from_row(r)?, balance: r.get(10)? })
    })?;
    Ok(rows.collect::<rusqlite::Result<_>>()?)
}

/// Zkontroluje a upraví jméno, kategorii, cílovou částku a termín.
fn check_fields(
    kind: PocketKind,
    name: &str,
    category: u8,
    target: Option<i64>,
    due: Option<String>,
) -> Result<(String, Option<i64>, Option<String>)> {
    let name = name.trim();
    if name.is_empty() {
        return invalid("Název nesmí být prázdný.");
    }
    if category > 2 {
        return invalid("Neznámá kategorie.");
    }
    if kind != PocketKind::Goal {
        return Ok((name.to_string(), None, None));
    }
    match target {
        Some(t) if t > 0 && t <= MAX_AMOUNT => Ok((name.to_string(), Some(t), due)),
        _ => invalid("Cílová částka musí být větší než 0."),
    }
}

#[uniffi::export]
impl Finapp {
    /// Id jediné hotovostní kapsy.
    pub fn cash_id(&self) -> Result<i64> {
        self.read(|c| {
            Ok(c.query_row("SELECT id FROM pocket WHERE kind = 'cash'", [], |r| r.get(0))?)
        })
    }

    pub fn create_pocket(&self, new: NewPocket) -> Result<Pocket> {
        if new.kind == PocketKind::Cash {
            return invalid("Hotovost je jen jedna.");
        }
        let (name, target, due) =
            check_fields(new.kind, &new.name, new.category, new.target, new.due)?;
        if new.opening_balance.unsigned_abs() > MAX_AMOUNT as u64 {
            return invalid("Počáteční stav je mimo rozsah.");
        }
        self.write(|tx| {
            let now = now_ms();
            tx.execute(
                "INSERT INTO pocket (kind, name, category, target, due, created_at)
                 VALUES (?1, ?2, ?3, ?4, ?5, ?6)",
                params![new.kind.as_str(), name, new.category, target, due, now],
            )?;
            let id = tx.last_insert_rowid();
            if new.opening_balance != 0 {
                let positive = new.opening_balance > 0;
                let movement = NewMovement {
                    from_id: (!positive).then_some(id),
                    to_id: positive.then_some(id),
                    amount: new.opening_balance.abs(),
                    title: "Počáteční stav".into(),
                    note: String::new(),
                    at: now,
                };
                insert_movement(tx, &movement, true, None)?;
            }
            live_pocket(tx, id)
        })
    }

    pub fn update_pocket(
        &self,
        id: i64,
        name: String,
        category: u8,
        target: Option<i64>,
        due: Option<String>,
    ) -> Result<Pocket> {
        self.write(|tx| {
            let kind = live_pocket(tx, id)?.kind;
            let (name, target, due) = check_fields(kind, &name, category, target, due)?;
            tx.execute(
                "UPDATE pocket SET name = ?2, category = ?3, target = ?4, due = ?5 WHERE id = ?1",
                params![id, name, category, target, due],
            )?;
            live_pocket(tx, id)
        })
    }

    /// Jedno místo pro oblíbené drží v rámci druhu jen jednu kapsu.
    pub fn set_favorite(&self, id: i64, slot: Option<u8>) -> Result<()> {
        self.write(|tx| {
            let kind = live_pocket(tx, id)?.kind;
            tx.execute(
                "UPDATE pocket SET favorite_slot = NULL WHERE kind = ?1 AND favorite_slot = ?2",
                params![kind.as_str(), slot],
            )?;
            tx.execute("UPDATE pocket SET favorite_slot = ?2 WHERE id = ?1", params![id, slot])?;
            Ok(())
        })
    }

    pub fn pockets(&self, kind: PocketKind, sort: SortOrder) -> Result<Vec<PocketBalance>> {
        let mut list = self.read(|c| balances(c, kind))?;
        match sort {
            SortOrder::Newest => list.reverse(),
            SortOrder::Oldest => {}
            SortOrder::Highest => list.sort_by_key(|p| std::cmp::Reverse(p.balance)),
            SortOrder::Lowest => list.sort_by_key(|p| p.balance),
        }
        Ok(list)
    }

    /// „Celkem u vybraných“.
    pub fn selected_total(&self, kind: PocketKind, ids: Vec<i64>) -> Result<i64> {
        let list = self.read(|c| balances(c, kind))?;
        Ok(list.iter().filter(|p| ids.contains(&p.pocket.id)).map(|p| p.balance).sum())
    }

    /// Do koše. Pohyby zůstávají, takže ostatní zůstatky se nezmění.
    pub fn delete_pocket(&self, id: i64) -> Result<()> {
        self.write(|tx| {
            if live_pocket(tx, id)?.kind == PocketKind::Cash {
                return invalid("Hotovost nejde smazat.");
            }
            tx.execute(
                "UPDATE pocket SET deleted_at = ?2, favorite_slot = NULL WHERE id = ?1",
                params![id, now_ms()],
            )?;
            Ok(())
        })
    }
}

use crate::db::Finapp;
use crate::error::{CoreError, Result};
use crate::model::*;
use crate::stock::ensure_not_negative;

#[uniffi::export]
impl Finapp {
    pub fn trash(&self) -> Result<Vec<TrashItem>> {
        self.read(|c| {
            let mut stmt = c.prepare(
                "SELECT 0, id, name, NULL, deleted_at FROM pocket
                   WHERE deleted_at IS NOT NULL AND purged = 0
                 UNION ALL SELECT 1, id, title, amount, deleted_at FROM movement
                   WHERE deleted_at IS NOT NULL
                 UNION ALL SELECT 2, id, 'Sklad ' || delta || ' ks', NULL, deleted_at FROM stock_move s
                   WHERE deleted_at IS NOT NULL
                     AND NOT EXISTS (SELECT 1 FROM movement m WHERE m.stock_move_id = s.id)
                 UNION ALL SELECT 3, id, title, NULL, deleted_at FROM note
                   WHERE deleted_at IS NOT NULL
                 ORDER BY 5 DESC, 2 DESC",
            )?;
            let rows = stmt.query_map([], |r| {
                Ok(TrashItem {
                    kind: match r.get::<_, i64>(0)? {
                        0 => TrashKind::Pocket,
                        1 => TrashKind::Movement,
                        2 => TrashKind::StockMove,
                        _ => TrashKind::Note,
                    },
                    id: r.get(1)?,
                    title: r.get(2)?,
                    amount: r.get(3)?,
                    deleted_at: r.get(4)?,
                })
            })?;
            Ok(rows.collect::<rusqlite::Result<_>>()?)
        })
    }

    pub fn restore(&self, kind: TrashKind, id: i64) -> Result<()> {
        let table = match kind {
            TrashKind::Pocket => "pocket",
            TrashKind::Movement => "movement",
            TrashKind::StockMove => "stock_move",
            TrashKind::Note => "note",
        };
        self.write(|tx| {
            let extra = if kind == TrashKind::Pocket { "AND purged = 0" } else { "" };
            let changed = tx.execute(
                &format!(
                    "UPDATE {table} SET deleted_at = NULL
                     WHERE id = ?1 AND deleted_at IS NOT NULL {extra}"
                ),
                [id],
            )?;
            if changed == 0 {
                return Err(CoreError::NotFound("V koši to není.".into()));
            }
            if kind == TrashKind::Movement {
                tx.execute(
                    "UPDATE stock_move SET deleted_at = NULL
                     WHERE id = (SELECT stock_move_id FROM movement WHERE id = ?1)",
                    [id],
                )?;
            }
            ensure_not_negative(tx)
        })
    }

    /// Nevratně vysype koš. Smazaná kapsa s historií zůstane skrytá kvůli jménu.
    pub fn empty_trash(&self) -> Result<()> {
        self.write(|tx| {
            tx.execute_batch(
                "DELETE FROM movement WHERE deleted_at IS NOT NULL;
                 DELETE FROM stock_move WHERE deleted_at IS NOT NULL;
                 DELETE FROM note WHERE deleted_at IS NOT NULL;
                 DELETE FROM pocket WHERE deleted_at IS NOT NULL AND id NOT IN (
                     SELECT from_id FROM movement WHERE from_id IS NOT NULL
                     UNION SELECT to_id FROM movement WHERE to_id IS NOT NULL);
                 UPDATE pocket SET purged = 1 WHERE deleted_at IS NOT NULL;",
            )?;
            Ok(())
        })
    }
}

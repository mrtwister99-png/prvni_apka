use rusqlite::{Connection, params};

use crate::db::{Finapp, now_ms};
use crate::error::{Result, invalid};
use crate::model::*;
use crate::movements::{IS_EXPENSE, IS_INCOME, query_movements};
use crate::pockets::balances;
use crate::stock::{stock_count, stock_value};

fn total(c: &Connection, kind: PocketKind) -> Result<i64> {
    Ok(balances(c, kind)?.iter().map(|p| p.balance).sum())
}

fn period_totals(c: &Connection, from_ms: Option<i64>, to_ms: Option<i64>) -> Result<(i64, i64)> {
    let sum = |condition: &str| -> Result<i64> {
        Ok(c.query_row(
            &format!(
                "SELECT COALESCE(SUM(m.amount), 0) FROM movement m
                 WHERE m.deleted_at IS NULL AND {condition}
                   AND (?1 IS NULL OR m.at >= ?1) AND (?2 IS NULL OR m.at < ?2)"
            ),
            params![from_ms, to_ms],
            |r| r.get(0),
        )?)
    };
    Ok((sum(IS_INCOME)?, sum(IS_EXPENSE)?))
}

#[uniffi::export]
impl Finapp {
    /// Vše pro obrazovku Home. Období (`from_ms..to_ms`) platí pro příjmy a výdaje;
    /// zůstatky jsou vždy aktuální.
    pub fn overview(&self, from_ms: Option<i64>, to_ms: Option<i64>) -> Result<Overview> {
        self.read(|c| {
            let cash = total(c, PocketKind::Cash)?;
            let accounts = total(c, PocketKind::Account)?;
            let goals = total(c, PocketKind::Goal)?;
            let actual = cash + accounts + goals;
            let value = stock_value(c)?;
            let (income, expense) = period_totals(c, from_ms, to_ms)?;
            let recent = MovementQuery {
                pocket_id: None,
                direction: Direction::Both,
                from_ms: None,
                to_ms: None,
                sort: SortOrder::Newest,
                limit: Some(3),
            };
            Ok(Overview {
                actual,
                potential: actual.saturating_add(value),
                cash,
                accounts,
                debts: total(c, PocketKind::Debtor)?,
                goals,
                stock_count: stock_count(c)?,
                stock_value: value,
                income,
                expense,
                recent: query_movements(c, &recent, true)?,
            })
        })
    }

    /// Uloží souhrn období. Záznamy zůstávají.
    pub fn save_closing(&self, from_ms: i64, to_ms: i64) -> Result<Closing> {
        if from_ms >= to_ms {
            return invalid("Období je prázdné.");
        }
        self.write(|tx| {
            let (income, expense) = period_totals(tx, Some(from_ms), Some(to_ms))?;
            let mut closing = Closing {
                id: 0,
                from_ms,
                to_ms,
                income,
                expense,
                stock_value: stock_value(tx)?,
                saved_at: now_ms(),
            };
            tx.execute(
                "INSERT INTO closing (from_ms, to_ms, income, expense, stock_value, saved_at)
                 VALUES (?1, ?2, ?3, ?4, ?5, ?6)",
                params![from_ms, to_ms, income, expense, closing.stock_value, closing.saved_at],
            )?;
            closing.id = tx.last_insert_rowid();
            Ok(closing)
        })
    }

    /// Příjmy a výdaje za období podle druhu kapsy a kategorie.
    pub fn stats(&self, from_ms: Option<i64>, to_ms: Option<i64>) -> Result<Stats> {
        self.read(|c| {
            let (income, expense) = period_totals(c, from_ms, to_ms)?;
            let groups = |condition: &str, side: &str| -> Result<Vec<StatGroup>> {
                let mut stmt = c.prepare(&format!(
                    "SELECT p.kind, p.category, SUM(m.amount)
                     FROM movement m JOIN pocket p ON p.id = m.{side}
                     WHERE m.deleted_at IS NULL AND {condition}
                       AND (?1 IS NULL OR m.at >= ?1) AND (?2 IS NULL OR m.at < ?2)
                     GROUP BY p.kind, p.category
                     ORDER BY SUM(m.amount) DESC, p.kind, p.category"
                ))?;
                let rows = stmt.query_map(params![from_ms, to_ms], |r| {
                    Ok(StatGroup {
                        kind: PocketKind::parse(&r.get::<_, String>(0)?),
                        category: r.get(1)?,
                        amount: r.get(2)?,
                    })
                })?;
                Ok(rows.collect::<rusqlite::Result<_>>()?)
            };
            Ok(Stats {
                income,
                expense,
                balance: income - expense,
                income_groups: groups(IS_INCOME, "to_id")?,
                expense_groups: groups(IS_EXPENSE, "from_id")?,
            })
        })
    }

    pub fn closings(&self) -> Result<Vec<Closing>> {
        self.read(all_closings)
    }

    pub fn delete_closing(&self, id: i64) -> Result<()> {
        self.write(|tx| {
            tx.execute("DELETE FROM closing WHERE id = ?1", [id])?;
            Ok(())
        })
    }
}

pub(crate) fn all_closings(c: &Connection) -> Result<Vec<Closing>> {
    let mut stmt = c.prepare(
        "SELECT id, from_ms, to_ms, income, expense, stock_value, saved_at
         FROM closing ORDER BY saved_at DESC, id DESC",
    )?;
    let rows = stmt.query_map([], |r| {
        Ok(Closing {
            id: r.get(0)?,
            from_ms: r.get(1)?,
            to_ms: r.get(2)?,
            income: r.get(3)?,
            expense: r.get(4)?,
            stock_value: r.get(5)?,
            saved_at: r.get(6)?,
        })
    })?;
    Ok(rows.collect::<rusqlite::Result<_>>()?)
}

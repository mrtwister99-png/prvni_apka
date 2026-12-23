use std::sync::{Arc, Mutex};
use std::time::{SystemTime, UNIX_EPOCH};

use rusqlite::{Connection, OptionalExtension, Transaction, params};

use crate::error::{Result, invalid};

const SCHEMA_VERSION: i64 = 1;

const SCHEMA: &str = "
CREATE TABLE meta (key TEXT PRIMARY KEY, value TEXT NOT NULL);
CREATE TABLE pocket (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    kind TEXT NOT NULL CHECK (kind IN ('cash','account','debtor','goal')),
    name TEXT NOT NULL,
    category INTEGER NOT NULL CHECK (category BETWEEN 0 AND 2),
    target INTEGER,
    due TEXT,
    favorite_slot INTEGER,
    created_at INTEGER NOT NULL,
    deleted_at INTEGER,
    purged INTEGER NOT NULL DEFAULT 0
);
CREATE TABLE stock_move (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    delta INTEGER NOT NULL CHECK (delta <> 0),
    note TEXT NOT NULL,
    at INTEGER NOT NULL,
    deleted_at INTEGER
);
CREATE TABLE movement (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    from_id INTEGER REFERENCES pocket(id),
    to_id INTEGER REFERENCES pocket(id),
    amount INTEGER NOT NULL CHECK (amount > 0),
    title TEXT NOT NULL,
    note TEXT NOT NULL,
    opening INTEGER NOT NULL,
    at INTEGER NOT NULL,
    stock_move_id INTEGER REFERENCES stock_move(id),
    deleted_at INTEGER,
    CHECK (from_id IS NOT to_id)
);
CREATE INDEX movement_from ON movement(from_id);
CREATE INDEX movement_to ON movement(to_id);
CREATE INDEX movement_at ON movement(at);
CREATE TABLE note (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    kind TEXT NOT NULL CHECK (kind IN ('note','task')),
    title TEXT NOT NULL,
    detail TEXT NOT NULL,
    done INTEGER NOT NULL,
    favorite INTEGER NOT NULL,
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL,
    deleted_at INTEGER
);
CREATE TABLE closing (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    from_ms INTEGER NOT NULL,
    to_ms INTEGER NOT NULL,
    income INTEGER NOT NULL,
    expense INTEGER NOT NULL,
    stock_value INTEGER NOT NULL,
    saved_at INTEGER NOT NULL
);
";

/// Jediný vstup do jádra. Kotlin drží jednu instanci po celou dobu běhu appky.
#[derive(uniffi::Object)]
pub struct Finapp {
    conn: Mutex<Connection>,
}

#[uniffi::export]
impl Finapp {
    /// Otevře (nebo založí) databázi v souboru `path`.
    #[uniffi::constructor]
    pub fn open(path: String) -> Result<Arc<Self>> {
        let mut conn = Connection::open(path)?;
        conn.pragma_update(None, "foreign_keys", true)?;
        migrate(&mut conn)?;
        Ok(Arc::new(Self { conn: Mutex::new(conn) }))
    }

    /// Roste s každou změnou dat; podle něj appka pozná, že má zálohovat.
    pub fn revision(&self) -> Result<i64> {
        self.read(|c| Ok(meta_i64(c, "revision")?.unwrap_or(0)))
    }

    /// Volby vzhledu a chování, kterým jádro nemusí rozumět.
    pub fn setting(&self, key: String) -> Result<Option<String>> {
        self.read(|c| meta(c, &format!("ui.{key}")))
    }

    pub fn set_setting(&self, key: String, value: String) -> Result<()> {
        self.write(|tx| set_meta(tx, &format!("ui.{key}"), &value))
    }
}

impl Finapp {
    pub(crate) fn read<T>(&self, f: impl FnOnce(&Connection) -> Result<T>) -> Result<T> {
        // Po panice zůstává spojení použitelné, rozpracovaná transakce se vrátila sama.
        let conn = self.conn.lock().unwrap_or_else(|e| e.into_inner());
        f(&conn)
    }

    /// Vše v jedné transakci: buď se uloží celé, nebo nic.
    pub(crate) fn write<T>(&self, f: impl FnOnce(&Transaction) -> Result<T>) -> Result<T> {
        let mut conn = self.conn.lock().unwrap_or_else(|e| e.into_inner());
        let tx = conn.transaction()?;
        let value = f(&tx)?;
        tx.execute(
            "INSERT INTO meta VALUES ('revision', '1')
             ON CONFLICT(key) DO UPDATE SET value = CAST(value AS INTEGER) + 1",
            [],
        )?;
        tx.commit()?;
        Ok(value)
    }
}

fn migrate(conn: &mut Connection) -> Result<()> {
    let version: i64 = conn.query_row("PRAGMA user_version", [], |r| r.get(0))?;
    if version > SCHEMA_VERSION {
        return invalid("Databázi vytvořila novější verze appky.");
    }
    if version == 0 {
        let tx = conn.transaction()?;
        tx.execute_batch(SCHEMA)?;
        tx.execute(
            "INSERT INTO pocket (kind, name, category, created_at) VALUES ('cash', 'Hotovost', 0, ?1)",
            [now_ms()],
        )?;
        tx.pragma_update(None, "user_version", SCHEMA_VERSION)?;
        tx.commit()?;
    }
    Ok(())
}

pub(crate) fn now_ms() -> i64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0)
}

pub(crate) fn meta(c: &Connection, key: &str) -> Result<Option<String>> {
    Ok(c.query_row("SELECT value FROM meta WHERE key = ?1", [key], |r| r.get(0))
        .optional()?)
}

fn meta_i64(c: &Connection, key: &str) -> Result<Option<i64>> {
    Ok(c.query_row("SELECT CAST(value AS INTEGER) FROM meta WHERE key = ?1", [key], |r| r.get(0))
        .optional()?)
}

pub(crate) fn set_meta(c: &Connection, key: &str, value: &str) -> Result<()> {
    c.execute(
        "INSERT INTO meta VALUES (?1, ?2) ON CONFLICT(key) DO UPDATE SET value = ?2",
        params![key, value],
    )?;
    Ok(())
}

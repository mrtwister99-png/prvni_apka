use rusqlite::{Connection, OptionalExtension, Row, params};

use crate::db::{Finapp, now_ms};
use crate::error::{CoreError, Result, invalid};
use crate::model::*;

impl NoteKind {
    pub(crate) fn as_str(self) -> &'static str {
        match self {
            Self::Note => "note",
            Self::Task => "task",
        }
    }
}

pub(crate) const NOTE_COLUMNS: &str =
    "id, kind, title, detail, done, favorite, created_at, updated_at, deleted_at";

pub(crate) fn note_from_row(r: &Row) -> rusqlite::Result<Note> {
    Ok(Note {
        id: r.get(0)?,
        kind: if r.get::<_, String>(1)? == "task" { NoteKind::Task } else { NoteKind::Note },
        title: r.get(2)?,
        detail: r.get(3)?,
        done: r.get(4)?,
        favorite: r.get(5)?,
        created_at: r.get(6)?,
        updated_at: r.get(7)?,
        deleted_at: r.get(8)?,
    })
}

fn live_note(c: &Connection, id: i64) -> Result<Note> {
    c.query_row(
        &format!("SELECT {NOTE_COLUMNS} FROM note WHERE id = ?1 AND deleted_at IS NULL"),
        [id],
        note_from_row,
    )
    .optional()?
    .ok_or_else(|| CoreError::NotFound("Poznámka neexistuje nebo je v koši.".into()))
}

#[uniffi::export]
impl Finapp {
    pub fn add_note(&self, kind: NoteKind, title: String, detail: String) -> Result<Note> {
        let title = title.trim().to_string();
        if title.is_empty() {
            return invalid("Název nesmí být prázdný.");
        }
        self.write(|tx| {
            tx.execute(
                "INSERT INTO note (kind, title, detail, done, favorite, created_at, updated_at)
                 VALUES (?1, ?2, ?3, 0, 0, ?4, ?4)",
                params![kind.as_str(), title, detail, now_ms()],
            )?;
            live_note(tx, tx.last_insert_rowid())
        })
    }

    pub fn update_note(&self, id: i64, title: String, detail: String) -> Result<Note> {
        let title = title.trim().to_string();
        if title.is_empty() {
            return invalid("Název nesmí být prázdný.");
        }
        self.write(|tx| {
            live_note(tx, id)?;
            tx.execute(
                "UPDATE note SET title = ?2, detail = ?3, updated_at = ?4 WHERE id = ?1",
                params![id, title, detail, now_ms()],
            )?;
            live_note(tx, id)
        })
    }

    pub fn set_note_flags(&self, id: i64, done: bool, favorite: bool) -> Result<Note> {
        self.write(|tx| {
            live_note(tx, id)?;
            tx.execute(
                "UPDATE note SET done = ?2, favorite = ?3, updated_at = ?4 WHERE id = ?1",
                params![id, done, favorite, now_ms()],
            )?;
            live_note(tx, id)
        })
    }

    /// Oblíbené nahoře, pak naposledy upravené.
    pub fn notes(&self, filter: NoteFilter) -> Result<Vec<Note>> {
        self.read(|c| {
            let mut stmt = c.prepare(&format!(
                "SELECT {NOTE_COLUMNS} FROM note WHERE deleted_at IS NULL
                 ORDER BY favorite DESC, updated_at DESC, id DESC"
            ))?;
            let all = stmt
                .query_map([], note_from_row)?
                .collect::<rusqlite::Result<Vec<_>>>()?;
            Ok(all
                .into_iter()
                .filter(|n| match n.kind {
                    NoteKind::Note => filter.notes,
                    NoteKind::Task => filter.tasks,
                })
                .filter(|n| if n.done { filter.done } else { filter.active })
                .filter(|n| !filter.favorites_only || n.favorite)
                .collect())
        })
    }

    pub fn delete_note(&self, id: i64) -> Result<()> {
        self.write(|tx| {
            live_note(tx, id)?;
            tx.execute("UPDATE note SET deleted_at = ?2 WHERE id = ?1", params![id, now_ms()])?;
            Ok(())
        })
    }
}

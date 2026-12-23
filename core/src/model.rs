use serde::{Deserialize, Serialize};

/// Kde peníze leží.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, uniffi::Enum)]
pub enum PocketKind {
    Cash,
    Account,
    Debtor,
    Goal,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize, uniffi::Record)]
pub struct Pocket {
    pub id: i64,
    pub kind: PocketKind,
    pub name: String,
    /// 0..=2, určuje barvu a značku.
    pub category: u8,
    /// Jen u cíle.
    pub target: Option<i64>,
    /// Jen u cíle, `RRRR-MM-DD`.
    pub due: Option<String>,
    pub favorite_slot: Option<u8>,
    pub created_at: i64,
    pub deleted_at: Option<i64>,
    /// Vysypané z koše; řádek zůstává jen kvůli jménu v historii.
    pub purged: bool,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct NewPocket {
    pub kind: PocketKind,
    pub name: String,
    pub category: u8,
    pub target: Option<i64>,
    pub due: Option<String>,
    /// Počáteční stav. U dlužníka kolik už dluží.
    pub opening_balance: i64,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct PocketBalance {
    pub pocket: Pocket,
    /// Přišlo minus odešlo. U dlužníka kolik mi dluží.
    pub balance: i64,
}

#[derive(Debug, Clone, Copy, uniffi::Enum)]
pub enum SortOrder {
    Newest,
    Oldest,
    Highest,
    Lowest,
}

/// Pohyb peněz odněkud někam. `None` znamená „zvenku“ nebo „ven“.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize, uniffi::Record)]
pub struct Movement {
    pub id: i64,
    pub from_id: Option<i64>,
    pub to_id: Option<i64>,
    pub amount: i64,
    pub title: String,
    pub note: String,
    /// Počáteční stav, nepočítá se jako příjem ani výdaj.
    pub opening: bool,
    pub at: i64,
    /// Vyplněné u prodeje ze skladu.
    pub stock_move_id: Option<i64>,
    pub deleted_at: Option<i64>,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct NewMovement {
    pub from_id: Option<i64>,
    pub to_id: Option<i64>,
    pub amount: i64,
    pub title: String,
    pub note: String,
    pub at: i64,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct PocketRef {
    pub id: i64,
    pub kind: PocketKind,
    pub name: String,
    pub category: u8,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct MovementView {
    pub movement: Movement,
    pub from: Option<PocketRef>,
    pub to: Option<PocketRef>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum Direction {
    Both,
    /// U kapsy to, co přišlo; bez kapsy příjmy.
    In,
    /// U kapsy to, co odešlo; bez kapsy výdaje.
    Out,
}

/// Časové rozmezí je `from_ms <= at < to_ms`; `None` = bez omezení.
#[derive(Debug, Clone, uniffi::Record)]
pub struct MovementQuery {
    pub pocket_id: Option<i64>,
    pub direction: Direction,
    pub from_ms: Option<i64>,
    pub to_ms: Option<i64>,
    pub sort: SortOrder,
    pub limit: Option<u32>,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct Overview {
    /// Hotovost + účty + cíle.
    pub actual: i64,
    /// Aktuální částka + hodnota skladu.
    pub potential: i64,
    pub cash: i64,
    pub accounts: i64,
    pub debts: i64,
    pub goals: i64,
    pub stock_count: i64,
    pub stock_value: i64,
    pub income: i64,
    pub expense: i64,
    pub recent: Vec<MovementView>,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize, uniffi::Record)]
pub struct StockMove {
    pub id: i64,
    pub delta: i64,
    pub note: String,
    pub at: i64,
    pub deleted_at: Option<i64>,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct StockSummary {
    pub count: i64,
    pub piece_price: i64,
    /// Aktuální částka skladu: počet × cena za kus.
    pub value: i64,
    /// Peníze z prodaných kusů ve zvoleném období.
    pub sold_amount: i64,
    /// Změna počtu kusů ve zvoleném období.
    pub period_change: i64,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, uniffi::Enum)]
pub enum NoteKind {
    Note,
    Task,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize, uniffi::Record)]
pub struct Note {
    pub id: i64,
    pub kind: NoteKind,
    pub title: String,
    pub detail: String,
    pub done: bool,
    pub favorite: bool,
    pub created_at: i64,
    pub updated_at: i64,
    pub deleted_at: Option<i64>,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct NoteFilter {
    pub notes: bool,
    pub tasks: bool,
    pub done: bool,
    pub active: bool,
    pub favorites_only: bool,
}

/// Uložené období.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize, uniffi::Record)]
pub struct Closing {
    pub id: i64,
    pub from_ms: i64,
    pub to_ms: i64,
    pub income: i64,
    pub expense: i64,
    pub stock_value: i64,
    pub saved_at: i64,
}

/// Skupina příjmů nebo výdajů podle druhu kapsy a kategorie.
#[derive(Debug, Clone, uniffi::Record)]
pub struct StatGroup {
    pub kind: PocketKind,
    pub category: u8,
    pub amount: i64,
}

/// Příjmy a výdaje za období, rozdělené podle druhu kapsy.
#[derive(Debug, Clone, uniffi::Record)]
pub struct Stats {
    pub income: i64,
    pub expense: i64,
    pub balance: i64,
    pub income_groups: Vec<StatGroup>,
    pub expense_groups: Vec<StatGroup>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum TrashKind {
    Pocket,
    Movement,
    StockMove,
    Note,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct TrashItem {
    pub kind: TrashKind,
    pub id: i64,
    pub title: String,
    pub amount: Option<i64>,
    pub deleted_at: i64,
}

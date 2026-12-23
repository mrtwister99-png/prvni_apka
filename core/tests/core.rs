use std::sync::Arc;

use finapp_core::*;
use tempfile::TempDir;

/// Částka v korunách převedená na haléře.
fn kc(value: i64) -> i64 {
    value * 100
}

fn app() -> (TempDir, Arc<Finapp>) {
    let dir = tempfile::tempdir().unwrap();
    let app = open(&dir);
    (dir, app)
}

fn open(dir: &TempDir) -> Arc<Finapp> {
    Finapp::open(dir.path().join("test.db").to_str().unwrap().into()).unwrap()
}

fn pocket(app: &Finapp, kind: PocketKind, name: &str, opening: i64) -> i64 {
    app.create_pocket(NewPocket {
        kind,
        name: name.into(),
        category: 0,
        target: (kind == PocketKind::Goal).then_some(kc(25_000)),
        due: None,
        opening_balance: opening,
    })
    .unwrap()
    .id
}

fn movement(from: Option<i64>, to: Option<i64>, amount: i64, at: i64) -> NewMovement {
    NewMovement { from_id: from, to_id: to, amount, title: "test".into(), note: String::new(), at }
}

fn everything() -> MovementQuery {
    MovementQuery {
        pocket_id: None,
        direction: Direction::Both,
        from_ms: None,
        to_ms: None,
        sort: SortOrder::Newest,
        limit: None,
    }
}

fn balance(app: &Finapp, kind: PocketKind, id: i64) -> i64 {
    app.selected_total(kind, vec![id]).unwrap()
}

#[test]
fn transfer_to_account_is_not_counted_twice() {
    let (_dir, app) = app();
    let cash = app.cash_id().unwrap();
    let account = pocket(&app, PocketKind::Account, "Hlavní účet", 0);
    app.add_movement(movement(None, Some(cash), kc(5_000), 1)).unwrap();
    app.add_movement(movement(Some(cash), Some(account), kc(2_000), 2)).unwrap();

    let o = app.overview(None, None).unwrap();
    assert_eq!((o.cash, o.accounts, o.actual), (kc(3_000), kc(2_000), kc(5_000)));
    assert_eq!((o.income, o.expense), (kc(5_000), 0));
}

#[test]
fn loan_lowers_actual_and_repayment_returns_it() {
    let (_dir, app) = app();
    let cash = app.cash_id().unwrap();
    let petr = pocket(&app, PocketKind::Debtor, "Petr", 0);
    app.add_movement(movement(None, Some(cash), kc(1_000), 1)).unwrap();
    app.add_movement(movement(Some(cash), Some(petr), kc(400), 2)).unwrap();
    let o = app.overview(None, None).unwrap();
    assert_eq!((o.actual, o.debts, o.expense), (kc(600), kc(400), 0));

    app.add_movement(movement(Some(petr), Some(cash), kc(400), 3)).unwrap();
    let o = app.overview(None, None).unwrap();
    assert_eq!((o.actual, o.debts, o.income), (kc(1_000), 0, kc(1_000)));
}

#[test]
fn opening_balances_and_goals() {
    let (_dir, app) = app();
    pocket(&app, PocketKind::Goal, "Telefon", kc(8_500));
    pocket(&app, PocketKind::Debtor, "Martin", kc(12_000));
    pocket(&app, PocketKind::Account, "Kontokorent", kc(-300));
    let o = app.overview(None, None).unwrap();
    assert_eq!((o.goals, o.debts, o.accounts), (kc(8_500), kc(12_000), kc(-300)));
    assert_eq!(o.actual, kc(8_200));
    assert_eq!((o.income, o.expense), (0, 0));
    assert!(o.recent.is_empty(), "počáteční stavy nejsou transakce");
}

#[test]
fn stock_is_count_times_1200_and_only_in_potential() {
    let (_dir, app) = app();
    let cash = app.cash_id().unwrap();
    app.change_stock(5, String::new(), 1).unwrap();
    let o = app.overview(None, None).unwrap();
    assert_eq!((o.stock_count, o.stock_value, o.actual, o.potential), (5, kc(6_000), 0, kc(6_000)));

    app.sell_stock(2, cash, None, String::new(), 2).unwrap();
    let o = app.overview(None, None).unwrap();
    assert_eq!((o.stock_count, o.actual, o.potential), (3, kc(2_400), kc(6_000)));
    assert_eq!(app.stock_summary(None, None).unwrap().sold_amount, kc(2_400));

    assert!(app.change_stock(-4, String::new(), 3).is_err());
    assert!(app.sell_stock(4, cash, None, String::new(), 3).is_err());
    assert_eq!(app.stock_summary(None, None).unwrap().count, 3);
}

#[test]
fn deleting_and_restoring_a_sale_moves_pieces_back() {
    let (_dir, app) = app();
    let cash = app.cash_id().unwrap();
    app.change_stock(2, String::new(), 1).unwrap();
    app.sell_stock(2, cash, None, String::new(), 2).unwrap();
    let sale = app.movements(everything()).unwrap()[0].movement.clone();

    app.delete_movement(sale.id).unwrap();
    let o = app.overview(None, None).unwrap();
    assert_eq!((o.stock_count, o.cash), (2, 0));
    assert_eq!(app.trash().unwrap().len(), 1);

    app.restore(TrashKind::Movement, sale.id).unwrap();
    let o = app.overview(None, None).unwrap();
    assert_eq!((o.stock_count, o.cash), (0, kc(2_400)));
}

#[test]
fn period_is_half_open_and_sorting_works() {
    let (_dir, app) = app();
    let cash = app.cash_id().unwrap();
    for (amount, at) in [(kc(10), 100), (kc(30), 200), (kc(20), 300)] {
        app.add_movement(movement(None, Some(cash), amount, at)).unwrap();
    }
    assert_eq!(app.overview(Some(100), Some(300)).unwrap().income, kc(40));

    let mut q = everything();
    q.sort = SortOrder::Highest;
    q.limit = Some(2);
    let amounts: Vec<i64> = app.movements(q).unwrap().iter().map(|m| m.movement.amount).collect();
    assert_eq!(amounts, [kc(30), kc(20)]);

    let mut q = everything();
    q.direction = Direction::Out;
    assert!(app.movements(q).unwrap().is_empty());
}

#[test]
fn invalid_input_is_rejected() {
    let (_dir, app) = app();
    let cash = app.cash_id().unwrap();
    assert!(app.add_movement(movement(None, None, kc(1), 1)).is_err());
    assert!(app.add_movement(movement(Some(cash), Some(cash), kc(1), 1)).is_err());
    assert!(app.add_movement(movement(None, Some(cash), 0, 1)).is_err());
    assert!(app.add_movement(movement(None, Some(999), kc(1), 1)).is_err());
    assert!(app.delete_pocket(cash).is_err());
    assert!(app.movements(everything()).unwrap().is_empty());
}

#[test]
fn deleted_pocket_keeps_history_even_after_emptying_trash() {
    let (_dir, app) = app();
    let cash = app.cash_id().unwrap();
    let petr = pocket(&app, PocketKind::Debtor, "Petr", 0);
    let empty = pocket(&app, PocketKind::Account, "Prázdný", 0);
    app.add_movement(movement(Some(cash), Some(petr), kc(500), 1)).unwrap();
    app.delete_pocket(petr).unwrap();
    app.delete_pocket(empty).unwrap();
    app.empty_trash().unwrap();

    assert!(app.trash().unwrap().is_empty());
    assert!(app.restore(TrashKind::Pocket, petr).is_err());
    let o = app.overview(None, None).unwrap();
    assert_eq!((o.cash, o.debts), (kc(-500), 0));
    assert_eq!(o.recent[0].to.as_ref().unwrap().name, "Petr");
}

#[test]
fn notes_filter_and_order() {
    let (_dir, app) = app();
    let note = app.add_note(NoteKind::Note, "Nákup".into(), String::new()).unwrap();
    let task = app.add_note(NoteKind::Task, "Zaplatit".into(), String::new()).unwrap();
    app.set_note_flags(note.id, false, true).unwrap();
    app.set_note_flags(task.id, true, false).unwrap();
    let all = NoteFilter { notes: true, tasks: true, done: true, active: true, favorites_only: false };
    assert_eq!(app.notes(all.clone()).unwrap()[0].id, note.id);
    let done = NoteFilter { active: false, ..all };
    assert_eq!(app.notes(done).unwrap()[0].id, task.id);
}

#[test]
fn stats_group_income_and_expense_by_pocket_kind() {
    let (_dir, app) = app();
    let cash = app.cash_id().unwrap();
    let account = pocket(&app, PocketKind::Account, "Hlavní účet", 0);
    let goal = pocket(&app, PocketKind::Goal, "Telefon", 0);
    app.add_movement(movement(None, Some(account), kc(30_000), 10)).unwrap();
    app.add_movement(movement(None, Some(cash), kc(1_000), 11)).unwrap();
    app.add_movement(movement(Some(cash), None, kc(250), 12)).unwrap();
    app.add_movement(movement(Some(account), Some(goal), kc(5_000), 13)).unwrap();

    let s = app.stats(None, None).unwrap();
    assert_eq!((s.income, s.expense, s.balance), (kc(31_000), kc(250), kc(30_750)));
    let income: Vec<(PocketKind, i64)> = s.income_groups.iter().map(|g| (g.kind, g.amount)).collect();
    assert_eq!(income, vec![(PocketKind::Account, kc(30_000)), (PocketKind::Cash, kc(1_000))]);
    let expense: Vec<(PocketKind, i64)> = s.expense_groups.iter().map(|g| (g.kind, g.amount)).collect();
    assert_eq!(expense, vec![(PocketKind::Cash, kc(250))]);

    let period = app.stats(Some(10), Some(13)).unwrap();
    assert_eq!((period.income, period.expense), (kc(31_000), kc(250)));
    let early = app.stats(Some(10), Some(12)).unwrap();
    assert_eq!((early.income, early.expense), (kc(31_000), 0));
}

#[test]
fn backup_round_trip_and_broken_backup_changes_nothing() {
    let (_dir, source) = app();
    let cash = source.cash_id().unwrap();
    let goal = pocket(&source, PocketKind::Goal, "Výlet", kc(100));
    source.add_movement(movement(None, Some(cash), kc(50), 1)).unwrap();
    source.change_stock(3, "a".into(), 2).unwrap();
    source.sell_stock(1, cash, None, String::new(), 3).unwrap();
    source.add_note(NoteKind::Task, "úkol".into(), "detail".into()).unwrap();
    source.save_closing(0, 10).unwrap();
    source.set_setting("theme".into(), "dark".into()).unwrap();
    let json = source.export_backup().unwrap();

    let (_dir2, target) = app();
    target.import_backup(json.clone()).unwrap();
    assert_eq!(balance(&target, PocketKind::Goal, goal), kc(100));
    assert_eq!(target.overview(None, None).unwrap().actual, source.overview(None, None).unwrap().actual);
    assert_eq!(target.setting("theme".into()).unwrap().as_deref(), Some("dark"));
    assert_eq!(target.closings().unwrap(), source.closings().unwrap());

    let before = target.revision().unwrap();
    for bad in ["nesmysl".to_string(), json.replacen("\"amount\": 10000", "\"amount\": -1", 1)] {
        assert!(target.import_backup(bad).is_err());
    }
    assert_eq!(target.revision().unwrap(), before);
    assert_eq!(balance(&target, PocketKind::Goal, goal), kc(100));
}

#[test]
fn data_survive_reopening() {
    let (dir, first) = app();
    let cash = first.cash_id().unwrap();
    first.add_movement(movement(None, Some(cash), kc(70), 1)).unwrap();
    drop(first);
    assert_eq!(open(&dir).overview(None, None).unwrap().cash, kc(70));
}

package cz.knendlik.finapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import cz.knendlik.finapp.data.Group
import cz.knendlik.finapp.data.Screen
import cz.knendlik.finapp.data.Store
import cz.knendlik.finapp.system.Backup
import cz.knendlik.finapp.system.Lock
import cz.knendlik.finapp.ui.AddSheet
import cz.knendlik.finapp.ui.BottomBar
import cz.knendlik.finapp.ui.CalculatorSheet
import cz.knendlik.finapp.ui.CashDialog
import cz.knendlik.finapp.ui.DarkPalette
import cz.knendlik.finapp.ui.Header
import cz.knendlik.finapp.ui.HomeScreen
import cz.knendlik.finapp.ui.HotovostScreen
import cz.knendlik.finapp.ui.LightPalette
import cz.knendlik.finapp.ui.LockedScreen
import cz.knendlik.finapp.ui.NoteDialog
import cz.knendlik.finapp.ui.NotesScreen
import cz.knendlik.finapp.ui.PocketDialog
import cz.knendlik.finapp.ui.PocketsScreen
import cz.knendlik.finapp.ui.QuickNoteSheet
import cz.knendlik.finapp.ui.QuickSheet
import cz.knendlik.finapp.ui.SettingsScreen
import cz.knendlik.finapp.ui.StatsScreen
import cz.knendlik.finapp.ui.appGestures
import cz.knendlik.finapp.ui.pocketKind
import uniffi.finapp_core.NoteKind
import uniffi.finapp_core.PocketKind

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as App
        setContent {
            KnendlikApp(app.store, app.backup)
        }
    }

    override fun onStop() {
        super.onStop()
        (application as App).backup.autoBackup()
    }
}

private fun neighbor(screen: Screen, step: Int): Screen {
    val list = Screen.entries
    val i = list.indexOf(screen)
    return list[(i + step + list.size) % list.size]
}

@Composable
fun KnendlikApp(store: Store, backup: Backup) {
    val dark = store.dark
    val pal = if (dark) DarkPalette else LightPalette
    val screen = store.screen
    val locked = store.locked
    val activity = LocalContext.current as ComponentActivity
    val lock = remember { Lock(activity) { msg -> store.message(msg) } }
    var openGroup by remember { mutableStateOf<Group?>(null) }
    var addSheet by remember { mutableStateOf(false) }
    var addExpense by remember { mutableStateOf(false) }
    var pocketDialog by remember { mutableStateOf<PocketDialog?>(null) }
    var cashDialog by remember { mutableStateOf<CashDialog?>(null) }
    var noteDialog by remember { mutableStateOf<NoteDialog?>(null) }
    var quickSheet by remember { mutableStateOf<QuickSheet?>(null) }

    // Po přepnutí stránky zavři rozdělaný formulář.
    LaunchedEffect(screen) {
        openGroup = null
        pocketDialog = null
        cashDialog = null
        noteDialog = null
        quickSheet = null
    }

    val unlock = { lock.unlock { store.unlock() } }

    val pickFolder = androidx.activity.compose.rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            backup.chooseFolder(uri)
        }
    }
    val pickBackup = androidx.activity.compose.rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            backup.restore(uri)
        }
    }

    Box(Modifier.fillMaxSize().background(pal.bg)) {
        Column(Modifier.fillMaxSize()) {
            Header(
                store, pal, dark,
                locked = locked,
                onLock = {
                    if (locked) {
                        unlock()
                    } else {
                        openGroup = null
                        pocketDialog = null
                        cashDialog = null
                        noteDialog = null
                        addSheet = false
                        quickSheet = null
                        store.lock()
                    }
                },
            )
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (locked) {
                    LockedScreen(pal, onUnlock = unlock)
                } else {
                    val gesturesOn = quickSheet == null && !addSheet &&
                        pocketDialog == null && cashDialog == null && noteDialog == null
                    Box(
                        Modifier.fillMaxSize().appGestures(
                            enabled = gesturesOn,
                            onCalculator = { quickSheet = QuickSheet.Calculator },
                            onQuickNote = { quickSheet = QuickSheet.QuickNote },
                            onLeft = { store.go(neighbor(screen, 1)) },
                            onRight = { store.go(neighbor(screen, -1)) },
                        ),
                    ) {
                        when (screen) {
                            Screen.Home -> HomeScreen(store, pal, dark)
                            Screen.Hotovost -> HotovostScreen(
                                store = store,
                                pal = pal,
                                dark = dark,
                                dialog = cashDialog,
                                onDialog = { cashDialog = it },
                            )
                            Screen.Poznamky -> NotesScreen(
                                store = store,
                                pal = pal,
                                dark = dark,
                                dialog = noteDialog,
                                onDialog = { noteDialog = it },
                            )
                            Screen.Stats -> StatsScreen(store, pal, dark)
                            Screen.Nastaveni -> SettingsScreen(
                                store = store,
                                backup = backup,
                                pal = pal,
                                dark = dark,
                                onPickFolder = { pickFolder.launch(null) },
                                onRestore = { pickBackup.launch(arrayOf("application/json", "text/plain", "*/*")) },
                                onLock = { store.lock() },
                            )
                            Screen.Ucty, Screen.Dluhy, Screen.Cile -> PocketsScreen(
                                store = store,
                                pal = pal,
                                dark = dark,
                                kind = screen.pocketKind() ?: PocketKind.ACCOUNT,
                                dialog = pocketDialog,
                                onDialog = { pocketDialog = it },
                            )
                        }
                        // Když je otevřená skupina v menu, klepnutí kamkoli ji zavře.
                        if (openGroup != null) {
                            Box(
                                Modifier.fillMaxSize().clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) { openGroup = null },
                            )
                        }
                    }
                }
            }
            if (!locked) {
                BottomBar(
                    store = store,
                    pal = pal,
                    dark = dark,
                    openGroup = openGroup,
                    onGroup = { openGroup = it },
                    onPlus = { expense ->
                        when (store.screen) {
                            Screen.Home -> {
                                addExpense = expense
                                addSheet = true
                            }
                            Screen.Hotovost -> {
                                cashDialog = CashDialog.Add(expense)
                            }
                            Screen.Ucty, Screen.Dluhy, Screen.Cile -> {
                                // Klepnutí = přidat částku, podržení = nová položka.
                                pocketDialog = if (expense) PocketDialog.Edit(null) else PocketDialog.Move(null, false)
                            }
                            Screen.Poznamky -> {
                                // Klepnutí = nová poznámka, podržení = nový úkol.
                                noteDialog = NoteDialog.New(if (expense) NoteKind.TASK else NoteKind.NOTE)
                            }
                            Screen.Stats -> {
                                addExpense = expense
                                addSheet = true
                            }
                            Screen.Nastaveni -> store.message(
                                if (store.stockStepPlus()) "Sklad odemčen."
                                else "Přidávat záznamy můžeš na Home nebo v peněžních sekcích.",
                            )
                        }
                    },
                    modifier = Modifier.navigationBarsPadding(),
                )
            }
        }
        if (addSheet && !locked) {
            AddSheet(store, pal, dark, addExpense, onDismiss = { addSheet = false })
        }
        if (!locked) {
            when (quickSheet) {
                QuickSheet.Calculator -> CalculatorSheet(store, pal, onDismiss = { quickSheet = null })
                QuickSheet.QuickNote -> QuickNoteSheet(store, pal, onDismiss = { quickSheet = null })
                null -> {}
            }
        }
    }
}

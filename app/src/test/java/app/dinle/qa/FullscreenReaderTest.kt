package app.dinle.qa

import android.app.Activity
import android.graphics.Rect
import android.view.View
import android.view.WindowInsets
import androidx.activity.compose.setContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.core.graphics.Insets
import androidx.core.view.DisplayCutoutCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.dinle.DinleApp
import app.dinle.MainActivity
import app.dinle.R
import app.dinle.core.model.Book
import app.dinle.core.model.BookId
import app.dinle.data.AccentPalette
import app.dinle.data.AppLanguage
import app.dinle.data.AppTheme
import app.dinle.data.PageFlipMode
import app.dinle.data.Settings
import app.dinle.importer.ImportResult
import app.dinle.qa.ScreenAudit.flatten
import app.dinle.qa.ScreenAudit.spokenLabel
import app.dinle.qa.ScreenAudit.textLayout
import app.dinle.ui.reader.ReaderMode
import app.dinle.ui.reader.ReaderScreen
import app.dinle.ui.reader.ReaderViewModel
import app.dinle.ui.theme.DinleTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment

/** Issue #75, on the app's own reader with a real book: what moves, what a tap does, and what is given back. */
@RunWith(AndroidJUnit4::class)
class FullscreenReaderTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app: DinleApp get() = ApplicationProvider.getApplicationContext()
    private val imported = ArrayList<BookId>()

    @Before
    fun setUp() = QaDevice.setUp()

    @After
    fun tearDown() {
        try {
            runBlocking {
                imported.forEach { app.container.epubImporter.delete(it) }
                app.container.settingsRepository.update { Settings() }
            }
        } finally {
            RuntimeEnvironment.setQualifiers("+w360dp-h740dp-port")
            QaDevice.reset()
        }
    }

    // --- D14: the chrome never moves the text ---

    @Test
    fun theTextNeverMovesWithTheChrome() {
        for (flip in PageFlipMode.entries) for (arabic in listOf(false, true)) for (scale in listOf(1f, 2f)) {
            val case = "$flip arabic=$arabic $scale"
            open(if (arabic) AppLanguage.AR else AppLanguage.EN, scale, arabic, Settings(pageFlipMode = flip)) {
                phone()
                compose.waitUntil(15_000) { // paginated in the background
                    compose.waitForIdle()
                    counter() != null
                }
                val full = text()
                val pageOf = counter()!!.spokenLabel()
                val cutout = CUTOUT_DP * density.density
                assertTrue("$case: text under the cutout: $full", full.minOf { it.top } >= cutout.toInt())
                repeat(2) {
                    assertTrue(case, chromeShown())
                    tapPage()
                    assertFalse("$case: a tap hides the chrome", chromeShown())
                    assertEquals("$case: hidden", full, text())
                    assertEquals("$case: the counter stays, on the same count", pageOf, counter()?.spokenLabel())
                    phone(swiped = true)
                    assertEquals("$case: an edge swipe", full, text())
                    phone()
                    tapPage()
                    assertEquals("$case: shown", full, text())
                }
                for (mode in listOf(R.string.reader_mode_sync, R.string.reader_mode_listen, R.string.reader_mode_read)) {
                    mode(mode)
                    if (mode != R.string.reader_mode_listen) assertEquals("$case: a mode switch", full, text())
                }
            }
        }
    }

    // --- Split screen ---

    @Test
    fun inSplitScreenTheBarsStayAndTheTextKeepsClearOfThem() = open(AppLanguage.EN, 1f, false, Settings()) {
        scenario.onActivity { it.onMultiWindowModeChanged(true, it.resources.configuration) }
        phone(cutout = false)
        val split = text()
        assertTrue("under the status bar: $split", split.minOf { it.top } >= (BAR_DP * density.density).toInt())
        tapPage()
        assertFalse(chromeShown())
        assertTrue("the bars stay", barsRequested())
        assertEquals(split, text())
    }

    // --- Sync's list: tap and long-press ---

    @Test
    fun syncsTapTogglesTheChromeAndTheLongPressKeepsTheSentence() = open(AppLanguage.EN, 1f, false, Settings()) {
        mode(R.string.reader_mode_sync)
        tapPage()
        assertFalse(chromeShown())
        assertNull("a tap selects nothing", vm.state.value.selectedSegment)
        page { longClick(center) }
        assertNotNull(vm.state.value.actionSegment)
        assertFalse(chromeShown())
        compose.runOnIdle { vm.closeSentenceActions() }
        compose.waitForIdle()
        tapPage()
        assertTrue(chromeShown())
    }

    // --- No tap falls through the chrome ---

    @Test
    fun aTapOnTheChromesOwnGapsReachesNoPage() = open(AppLanguage.EN, 1f, false, Settings()) {
        mode(R.string.reader_mode_sync)
        val root = compose.onAllNodes(isRoot())[0].fetchSemanticsNode().size
        val dp = density.density
        val back = described(R.string.action_back)!!.boundsInRoot
        // The title's place, the strip between the sun and the slider's end, and the edge under the mode bar.
        for (gap in listOf(Offset(root.width / 2f, back.center.y), Offset(2 * dp, back.bottom + 30 * dp), Offset(root.width / 2f, root.height - 2f))) {
            compose.onAllNodes(isRoot())[0].performTouchInput { click(gap) }
            compose.waitForIdle()
            assertTrue("$gap", chromeShown())
        }
    }

    // --- TalkBack ---

    @Test
    fun withTheChromeHiddenTalkBackHasAButtonAndEveryBlockAnAction() = open(AppLanguage.EN, 1f, false, Settings()) {
        val label = app.getString(R.string.cd_toggle_reader_controls)
        tapPage()
        compose.onNode(hasContentDescription(label)).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        assertTrue(chromeShown())
        assertNull("no spare button beside the real ones", described(R.string.cd_toggle_reader_controls))
        val block = blocks().first { n -> n.config.getOrNull(SemanticsActions.CustomActions).orEmpty().any { it.label == label } }
        compose.runOnIdle { block.config[SemanticsActions.CustomActions].first { it.label == label }.action() }
        compose.waitForIdle()
        assertFalse(chromeShown())
    }

    // --- Overlay layout, both directions, both font scales, both ways up ---

    @Test
    fun theOverlayIsWholeOrderedAndWithoutOverlaps() {
        val found = ArrayList<String>()
        for (landscape in listOf(false, true)) for (language in LANGUAGES) for (scale in listOf(1f, 2f)) for (flip in PageFlipMode.entries) {
            RuntimeEnvironment.setQualifiers(if (landscape) "+w740dp-h360dp-land" else "+w360dp-h740dp-port")
            val rtl = language == AppLanguage.AR
            open(language, scale, rtl, Settings(pageFlipMode = flip)) {
                phone()
                for (mode in listOf(R.string.reader_mode_sync, R.string.reader_mode_read)) {
                    mode(mode)
                    val root = compose.onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes()[0]
                    val merged = compose.onAllNodes(isRoot()).fetchSemanticsNodes()[0]
                    val transport = listOf(R.string.cd_previous_sentence, R.string.cd_play, R.string.cd_next_sentence).map { string(it) }
                    // The page lies under the chrome on purpose, and its first header is cut at 2.0x as it always was.
                    val under = listOf(MARK, MARK_AR, title, CHAPTER, string(R.string.chapter_of).substringBefore('%').trim())
                    val findings = ScreenAudit.layout(root, density, userText = setOf(title, CHAPTER)).filter { f -> !f.startsWith("overlap") || under.none { "\"$it" in f } } +
                        ScreenAudit.accessibility(merged, density, rtl, alwaysLtr = transport.toSet())
                    found += findings.map { "${language.tag} $scale $flip landscape=$landscape ${string(mode)}: $it" }
                }
            }
        }
        assertEquals("", found.joinToString("\n"))
    }

    // --- System bars ---

    @Test
    fun theBarsComeWithTheChromeInListenAtStopAndOnLeaving() = open(AppLanguage.EN, 1f, false, Settings()) {
        for (mode in listOf(R.string.reader_mode_read, R.string.reader_mode_sync)) {
            mode(mode)
            assertTrue("clock and battery with the controls", barsRequested())
            tapPage()
            assertFalse("hidden with them", barsRequested())
            tapPage()
            assertTrue("back with them", barsRequested())
        }
        mode(R.string.reader_mode_listen)
        assertTrue("shown in Listen", barsRequested())
        mode(R.string.reader_mode_sync)
        tapPage()
        assertFalse(barsRequested())
        scenario.moveToState(Lifecycle.State.CREATED)
        assertTrue("shown once stopped", barsRequested())
        scenario.moveToState(Lifecycle.State.RESUMED)
        compose.waitForIdle()
        assertFalse("hidden on return", barsRequested())
        scenario.onActivity { it.setContent {} }
        compose.waitForIdle()
        assertTrue("shown after leaving", barsRequested())
    }

    // --- Helpers ---

    private inner class Reader(val scenario: ActivityScenario<MainActivity>, val density: Density, val vm: ReaderViewModel, val title: String) {
        fun string(id: Int): String {
            lateinit var s: String
            scenario.onActivity { s = it.getString(id) }
            return s
        }

        fun blocks(): List<SemanticsNode> = compose.onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes()[0].flatten()
            .filter { it.layoutInfo.isPlaced } // a lazy list keeps a few unplaced ones
            .filter { n -> n.textLayout()?.layoutInput?.text?.text.orEmpty().let { MARK in it || MARK_AR in it } }

        /** Every visible piece of the book: where it is and how it is broken into lines. */
        fun text(): List<Rect> {
            compose.waitUntil(15_000) { blocks().isNotEmpty() }
            compose.waitForIdle()
            return blocks().map { n -> n.positionInRoot.let { p -> Rect(p.x.toInt(), p.y.toInt(), n.size.width, n.size.height) } }
        }

        fun described(id: Int): SemanticsNode? = string(id).let { label ->
            compose.onAllNodes(isRoot()).fetchSemanticsNodes()[0].flatten().firstOrNull { it.spokenLabel() == label }
        }

        fun counter(): SemanticsNode? = Regex(Regex.escape(string(R.string.reader_page_of)).replace("%1\$d", "\\E[0-9٠-٩]+\\Q").replace("%2\$d", "\\E[0-9٠-٩]+\\Q"))
            .let { page -> compose.onAllNodes(isRoot()).fetchSemanticsNodes()[0].flatten().firstOrNull { page.matches(it.spokenLabel()) } }

        fun chromeShown(): Boolean = described(R.string.action_back) != null

        fun page(gesture: androidx.compose.ui.test.TouchInjectionScope.() -> Unit) {
            compose.onAllNodes(isRoot())[0].performTouchInput(gesture)
            compose.waitForIdle()
        }

        fun tapPage() = page { click(center) }

        fun mode(label: Int) {
            compose.onNode(hasText(string(label)) and androidx.compose.ui.test.hasClickAction()).performClick()
            compose.waitForIdle()
        }

        /**
         * From here on a phone with a punch-hole: 24 dp bars where the app asked for them (or an edge was [swiped]),
         * reported as zero while hidden, and a [cutout] that is always there but in a split window. The content view
         * answers every dispatch, so Robolectric's own insets, which know no cutout, never reach the reader.
         */
        fun phone(cutout: Boolean = true, swiped: Boolean = false) {
            scenario.onActivity { activity ->
                fun px(dp: Int) = (dp * density.density).toInt()
                val content = activity.findViewById<View>(android.R.id.content)
                ViewCompat.setOnApplyWindowInsetsListener(content) { _, _ ->
                    val shown = swiped || activity.barsRequested()
                    WindowInsetsCompat.Builder().apply {
                        val bars = mapOf(
                            WindowInsetsCompat.Type.statusBars() to Insets.of(0, px(BAR_DP), 0, 0),
                            WindowInsetsCompat.Type.navigationBars() to Insets.of(0, 0, 0, px(BAR_DP)),
                        )
                        for ((type, size) in bars) {
                            setInsets(type, if (shown) size else Insets.NONE)
                            setInsetsIgnoringVisibility(type, size)
                            setVisible(type, shown)
                        }
                        if (!cutout) return@apply
                        val hole = Insets.of(0, px(CUTOUT_DP), 0, 0)
                        setInsets(WindowInsetsCompat.Type.displayCutout(), hole)
                        setInsetsIgnoringVisibility(WindowInsetsCompat.Type.displayCutout(), hole)
                        setDisplayCutout(DisplayCutoutCompat(Rect(0, px(CUTOUT_DP), 0, 0), listOf(Rect(px(160), 0, px(200), px(CUTOUT_DP)))))
                    }.build()
                }
                ViewCompat.requestApplyInsets(content)
            }
            compose.waitForIdle()
        }

        fun barsRequested(): Boolean {
            var shown = false
            scenario.onActivity { shown = it.barsRequested() }
            return shown
        }
    }

    private fun Activity.barsRequested(): Boolean {
        val types = window.insetsController!!.let { c -> c.javaClass.getMethod("getRequestedVisibleTypes").invoke(c) as Int }
        return types and WindowInsets.Type.systemBars() == WindowInsets.Type.systemBars()
    }

    private fun open(language: AppLanguage, scale: Float, arabic: Boolean, settings: Settings, check: Reader.() -> Unit) {
        QaDevice.configure(language, scale)
        val title = "Fullscreen ${System.nanoTime()}"
        val lines = List(40) { i -> if (arabic) "$MARK_AR $i كان يصعد السلم كل مساء. ثم يشعل المصباح قبل الغروب ويكتب رسالة طويلة." else "$MARK $i climbed the stairs every evening. He lit the lamp before the sun had set, and wrote a long letter." }
        val book: Book = runBlocking {
            app.container.settingsRepository.update { settings }
            val file = Fixtures.epub(title, if (arabic) "ar" else "en", lines)
            val id = (app.container.epubImporter.importFrom("f.epub") { file.inputStream() } as ImportResult.Imported).id
            imported += id
            checkNotNull(app.container.bookRepository.book(id))
        }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            lateinit var reader: Reader
            scenario.onActivity { activity ->
                activity.setContent {
                    DinleTheme(AppTheme.PAPER, AccentPalette.TERRACOTTA) { ReaderScreen(app.container, book.id, onBack = {}, onOpenModels = {}) }
                }
            }
            compose.waitForIdle()
            scenario.onActivity { activity ->
                val vm = ViewModelProvider(activity)["reader-${book.id.value}", ReaderViewModel::class.java]
                reader = Reader(scenario, Density(activity.resources.displayMetrics.density, scale), vm, title)
            }
            compose.waitUntil(15_000) { reader.vm.settings.value.let { it.pageFlipMode == settings.pageFlipMode } && reader.vm.mode.value == ReaderMode.READ }
            reader.text()
            reader.check()
        }
    }

    private companion object {
        const val BAR_DP = 24
        const val CUTOUT_DP = 36
        const val CHAPTER = "Chapter 1" // the fixture's heading
        const val MARK = "Keeper"
        const val MARK_AR = "الحارس"
        val LANGUAGES = listOf(AppLanguage.EN, AppLanguage.DE, AppLanguage.AR)
    }
}

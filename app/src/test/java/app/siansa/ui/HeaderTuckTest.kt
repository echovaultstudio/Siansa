package app.siansa.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** A page's title tucks away as the page scrolls and is back as soon as it's moved down, and what scrolls fades under it. */
@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [35], qualifiers = "w360dp-h640dp")
class HeaderTuckTest {
    @get:Rule val compose = createComposeRule()
    private val scroll = ScrollState(0)
    private var saves = 0

    private fun page(tall: Int, titleStays: Boolean = false) = compose.setContent {
        Screen("The title", nav = null, titleStays = titleStays, actions = { Box(Modifier.testTag("save").clickable { saves++ }) { Text("Save") } }) { padding ->
            Column(Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize().testTag("page").pageScroll(scroll)) {
                Box(Modifier.fillMaxWidth().height(tall.dp))
            }
        }
    }

    /** The finger moves the page by [dp], up below 0, in small steps with no fling at the end. */
    private fun drag(dp: Int, tag: String = "page") {
        compose.onNodeWithTag(tag).performTouchInput {
            down(center)
            val step = (dp / 20f).dp.toPx()
            repeat(20) { moveBy(Offset(0f, step), 30) }
            advanceEventTime(400)
            up()
        }
        compose.waitForIdle()
    }

    private fun top(tag: String = "page") = compose.onNodeWithTag(tag).getUnclippedBoundsInRoot().top.value

    @Test fun theTitleTucksAwayAndComesBack() {
        page(3_000)
        val rest = top()
        compose.onNodeWithText("The title").assertIsDisplayed()
        drag(-200)
        compose.onNodeWithText("The title").assertIsNotDisplayed()
        assertEquals("The page goes up to just under the status bar", Space.Small.value, top(), 0.6f)
        assertTrue("and scrolls on", scroll.value > 0)
        val at = scroll.value
        drag(100)
        compose.onNodeWithText("The title").assertIsDisplayed()
        assertEquals(rest, top(), 0.6f)
        assertTrue("before the page is back at its top", scroll.value in 1 until at)
        compose.onNodeWithTag("save").performClick()
        assertEquals("Its buttons work again", 1, saves)
    }

    @Test fun letGoHalfWayItSettles() {
        page(3_000)
        val rest = top()
        drag(-30)
        assertEquals("Hardly moved, it's all there again", rest, top(), 0.6f)
    }

    @Test fun broughtToItsTopAPageHasItsTitle() {
        page(3_000)
        drag(-300)
        compose.onNodeWithText("The title").assertIsNotDisplayed()
        compose.runOnIdle { runBlocking { scroll.scrollTo(0) } }
        compose.waitForIdle()
        compose.onNodeWithText("The title").assertIsDisplayed()
    }

    /** Just far enough for the title to go, with the list still at its top. */
    @Test fun aTapOnTheTabBringsTheTitleBack() {
        val list = LazyListState()
        compose.setContent {
            Screen("The title", nav = null) { padding ->
                OnTabTappedAgain("tuck-test") { list.animateScrollToItem(0) }
                LazyColumn(Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize().testTag("page").underHeader(list), list) {
                    items(60) { Box(Modifier.fillMaxWidth().height(60.dp)) }
                }
            }
        }
        tuckOnly()
        assertEquals(0, list.firstVisibleItemIndex + list.firstVisibleItemScrollOffset)
        TabScrollToTop.request("tuck-test")
        compose.waitForIdle()
        compose.onNodeWithText("The title").assertIsDisplayed()
    }

    /** The scroll bar at the page's edge, taken to its top with the list there already. */
    @Test fun theScrollBarBringsTheTitleBack() {
        val list = LazyListState()
        compose.setContent {
            Screen("The title", nav = null) { padding ->
                ListScrollBox(list, Modifier.fillMaxSize().testTag("box"), top = padding.calculateTopPadding()) {
                    LazyColumn(Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize().testTag("page").underHeader(list), list) {
                        items(60) { Box(Modifier.fillMaxWidth().height(60.dp)) }
                    }
                }
            }
        }
        tuckOnly()
        compose.onNodeWithTag("box").performTouchInput {
            down(Offset(right - 8.dp.toPx(), centerY))
            repeat(20) { moveBy(Offset(0f, -15.dp.toPx()), 30) }
            up()
        }
        compose.waitForIdle()
        assertEquals(0, list.firstVisibleItemIndex + list.firstVisibleItemScrollOffset)
        compose.onNodeWithText("The title").assertIsDisplayed()
    }

    /** A list that gives way to a line of text, as a search that finds nothing. */
    @Test fun theTitleIsBackWhenTheListGoes() {
        var found by mutableStateOf(true)
        compose.setContent {
            Screen("The title", nav = null) { padding ->
                Box(Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize().testTag("page")) {
                    if (found) Column(Modifier.fillMaxSize().pageScroll(scroll)) { Box(Modifier.fillMaxWidth().height(3_000.dp)) }
                }
            }
        }
        tuckOnly()
        compose.runOnIdle { found = false }
        compose.waitForIdle()
        compose.onNodeWithText("The title").assertIsDisplayed()
    }

    /** A list looked through by name, now with too few left to scroll. */
    @Test fun theTitleIsBackWithAnotherFilter() {
        val list = LazyListState()
        var find by mutableStateOf("")
        compose.setContent {
            Screen("The title", nav = null) { padding ->
                TitleBackWith(find)
                LazyColumn(Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize().testTag("page").underHeader(list), list) {
                    items(if (find.isEmpty()) 60 else 2) { Box(Modifier.fillMaxWidth().height(60.dp)) }
                }
            }
        }
        tuckOnly()
        compose.runOnIdle { find = "a" }
        compose.waitForIdle()
        compose.onNodeWithText("The title").assertIsDisplayed()
    }

    /** A glide that ends just after the title was brought back, as when the filter changes while the list still moves. */
    @Test fun aGlideThatEndsLeavesTheTitleComingBack() {
        var header: HeaderTuck? = null
        compose.setContent {
            Screen("The title", nav = null) { padding ->
                header = LocalHeaderTuck.current
                Column(Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize().testTag("page").pageScroll(scroll)) { Box(Modifier.fillMaxWidth().height(3_000.dp)) }
            }
        }
        tuckOnly()
        compose.runOnIdle {
            header!!.show()
            header!!.settle(atEnd = false)
        }
        compose.waitForIdle()
        compose.onNodeWithText("The title").assertIsDisplayed()
    }

    /** A page's list shown as a grid, which may fit where the list scrolled. */
    @Test fun theTitleIsBackWhenAListBecomesAGrid() {
        val albums = List(12) { app.siansa.data.Album(id = "$it", name = "Album $it", artist = "Someone") }
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        context.getSharedPreferences("view_mode", android.content.Context.MODE_PRIVATE).edit().putBoolean("tuck-test", false).commit()
        compose.setContent {
            CompositionLocalProvider(LocalCoverDraw provides { _, _, modifier, _, _ -> Box(modifier) }) {
                Screen("The title", nav = null) { padding ->
                    AlbumsGridOrList(albums, "tuck-test", onOpen = {}, modifier = Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize())
                }
            }
        }
        drag(-55, "albumsGridOrList")
        compose.onNodeWithText("The title").assertIsNotDisplayed()
        compose.onNodeWithTag("gridListToggle").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("The title").assertIsDisplayed()
    }

    private fun tuckOnly() {
        // The finger's first bit is the slop, which moves nothing.
        drag(-55)
        compose.onNodeWithText("The title").assertIsNotDisplayed()
    }

    /** A part swiped away while it glides leaves the name of the next one alone. */
    @Test fun aPartOutOfViewLeavesTheHeader() {
        var inView by mutableStateOf(true)
        compose.setContent {
            CompositionLocalProvider(LocalPageInView provides { inView }) {
                Screen("The title", nav = null) { padding ->
                    Column(Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize().testTag("page").pageScroll(scroll)) { Box(Modifier.fillMaxWidth().height(3_000.dp)) }
                }
            }
        }
        compose.runOnIdle { inView = false }
        drag(-300)
        assertTrue(scroll.value > 0)
        compose.onNodeWithText("The title").assertIsDisplayed()
    }

    /** A page only a little too long for the screen: its end stays in view when the finger lets go. */
    @Test fun aPageALittleTooLongKeepsItsEndInView() {
        var tall by mutableStateOf(3_000.dp)
        compose.setContent {
            Screen("The title", nav = null) { padding ->
                Column(Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize().testTag("page").pageScroll(scroll)) { Box(Modifier.fillMaxWidth().height(tall)) }
            }
        }
        compose.runOnIdle { tall -= with(compose.density) { scroll.maxValue.toDp() } - 10.dp }
        compose.waitForIdle()
        assertTrue("It scrolls, a little", scroll.canScrollForward)
        drag(-60)
        assertTrue("Its end is in view", !scroll.canScrollForward)
        compose.onNodeWithText("The title").assertIsNotDisplayed()
        drag(60)
        compose.onNodeWithText("The title").assertIsDisplayed()
    }

    @Test fun aPageThatFitsKeepsItsTitle() {
        page(100)
        val rest = top()
        drag(-200)
        compose.onNodeWithText("The title").assertIsDisplayed()
        assertEquals(rest, top(), 0.1f)
    }

    @Test fun aTitleBarWithSaveStays() {
        page(3_000, titleStays = true)
        val rest = top()
        drag(-300)
        compose.onNodeWithText("The title").assertIsDisplayed()
        compose.onNodeWithTag("save").performClick()
        assertEquals(1, saves)
        assertEquals(rest, top(), 0.1f)
    }

    /** The Portal's name goes, its marks stay, and another part comes with its name. */
    @Test fun thePortalsMarksStay() {
        val lists = PortalPanel.entries.map { LazyListState() }
        compose.setContent {
            PortalPages(rememberPagerState { PortalPanel.entries.size }) { panel, top ->
                val state = lists[panel.ordinal]
                LazyColumn(Modifier.fillMaxSize().testTag("list-${panel.id}").belowHeader(top).underHeader(state), state) {
                    items(60) { Box(Modifier.fillMaxWidth().height(60.dp).testTag("row-${panel.id}-$it")) }
                }
            }
        }
        val id = PortalPanel.entries.first().id
        val rest = top("portalMarks")
        assertEquals("The list begins under the marks", compose.onNodeWithTag("portalMarks").getUnclippedBoundsInRoot().bottom.value, top("row-$id-0"), 0.6f)
        drag(-300, "list-$id")
        assertEquals("The marks go up under the status bar", Space.Small.value, top("portalMarks"), 0.6f)
        drag(120, "list-$id")
        assertEquals(rest, top("portalMarks"), 0.6f)
    }

    @Test fun theFade() {
        assertEquals("None at the top", 0f, HeaderEdge.amount(0f, 24f), 0f)
        assertEquals("All of it a little further", 1f, HeaderEdge.amount(24f, 24f), 0f)
        assertTrue("A page at its top is whole", HeaderEdge.shades(0f).all { it == 1f })
        val shades = HeaderEdge.shades(1f)
        assertEquals("Nothing at the header's edge", 0f, shades.first(), 0f)
        assertEquals("All of it at the end", 1f, shades.last(), 0f)
        assertEquals("Ever more on the way", shades.sorted(), shades)
        assertEquals("The title is gone before it gets to the clock", 0f, HeaderEdge.title(0.7f), 0f)
        assertEquals(56f, HeaderEdge.settled(30f, 56f), 0f)
        assertEquals(0f, HeaderEdge.settled(20f, 56f), 0f)
    }
}

/** Every page with a title bar that stays fades under it, never at a straight line. */
class HeaderTuckPolicyTest {
    private val ui = listOf(File("src/main/java/app/siansa/ui"), File("app/src/main/java/app/siansa/ui")).first { it.isDirectory }

    /** Its list is in a frame of its own, under its own heading; or there's nothing to scroll. */
    private val others = setOf("ArrangeHome.kt", "HomeSections.kt:Not found")

    private val fades = Regex("""\.(pageScroll|underHeader)\(|(?<![\w.])(AlbumsGridOrList|ArtistsGridOrList|CoverRowsPage|DiscoverBody|BrowseGrid)\(""")

    @Test fun everyPageFadesUnderItsTitleBar() {
        val pages = ui.listFiles()!!.filter { it.extension == "kt" }.flatMap { f ->
            val text = f.readText()
            Regex("""(?m)^ +Screen\(""").findAll(text).map { m ->
                val title = Regex("""Screen\(\s*(?:title = )?"?([^",\n)]*)""").find(text, m.range.first)!!.groupValues[1].trim()
                Triple(f.name, "${f.name}:$title", text.substring(m.range.first, text.indexOf("\n}\n", m.range.first).let { if (it < 0) text.length else it }))
            }
        }
        assertTrue("found the pages (${pages.size})", pages.size > 40)
        val hard = pages.filter { (file, named, code) -> file !in others && named !in others && !fades.containsMatchIn(code) }.map { it.second }
        assertEquals("These pages stop at a straight line under their title bar: use pageScroll() or underHeader()", emptyList<String>(), hard)
    }

    @Test fun theSharedListsFadeToo() {
        mapOf("GridOrList.kt" to 2, "CoverRowsCard.kt" to 1, "SearchScreen.kt" to 3, "ArtistDiscovery.kt" to 1, "YourLibrary.kt" to 2, "PortalScreen.kt" to 1, "DscvrScreen.kt" to 1, "TimeMachineScreen.kt" to 1)
            .forEach { (file, lists) -> assertEquals(file, lists, Regex("""\.underHeader\(""").findAll(File(ui, file).readText()).count()) }
    }
}

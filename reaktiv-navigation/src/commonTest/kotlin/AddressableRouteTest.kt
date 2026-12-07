import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import io.github.syrou.reaktiv.core.Store
import io.github.syrou.reaktiv.core.createStore
import io.github.syrou.reaktiv.navigation.NavigationModule
import io.github.syrou.reaktiv.navigation.NavigationState
import io.github.syrou.reaktiv.navigation.createNavigationModule
import io.github.syrou.reaktiv.navigation.definition.Graph
import io.github.syrou.reaktiv.navigation.definition.Modal
import io.github.syrou.reaktiv.navigation.definition.Screen
import io.github.syrou.reaktiv.navigation.exception.RouteNotFoundException
import io.github.syrou.reaktiv.navigation.extension.navigateDeepLink
import io.github.syrou.reaktiv.navigation.extension.navigation
import io.github.syrou.reaktiv.navigation.extension.openLink
import io.github.syrou.reaktiv.navigation.history.UrlStyle
import io.github.syrou.reaktiv.navigation.link.LinkAccess
import io.github.syrou.reaktiv.navigation.link.LinkOutcome
import io.github.syrou.reaktiv.navigation.link.appLinkPaths
import io.github.syrou.reaktiv.navigation.model.GuardResult
import io.github.syrou.reaktiv.navigation.param.Params
import io.github.syrou.reaktiv.navigation.transition.NavTransition
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.DurationUnit
import kotlin.time.toDuration

private object NoAddressWizard : Graph {
    override val route = "wizard"
    override val addressable = false
}

private fun screenWithoutAddress(route: String): Screen = object : Screen {
    override val route = route
    override val enterTransition = NavTransition.None
    override val exitTransition = NavTransition.None
    override val addressable = false

    @Composable
    override fun Content(params: Params) {
        Text(route)
    }
}

private fun modalWithoutAddress(route: String): Modal = object : Modal {
    override val route = route
    override val enterTransition = NavTransition.None
    override val exitTransition = NavTransition.None
    override val addressable = false

    @Composable
    override fun Content(params: Params) {
        Text(route)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class AddressableRouteTest {

    private val home = historyScreen("home")
    private val settings = historyScreen("settings")
    private val missing = historyScreen("missing")
    private val dashboard = historyScreen("dashboard")
    private val details = historyScreen("details")
    private val intro = historyScreen("intro")
    private val review = historyScreen("review")
    private val update = screenWithoutAddress("update")
    private val confirm = modalWithoutAddress("confirm")
    private var decision: GuardResult = GuardResult.Allow

    private fun navigationModule(
        withNotFound: Boolean = false,
        browser: FakeBrowser? = null,
        aliasTarget: String? = null
    ): NavigationModule = createNavigationModule {
        if (browser != null) browserHistoryForTesting(browser, UrlStyle.Hash)
        if (withNotFound) notFoundScreen(missing)
        if (aliasTarget != null) deepLinkAliases { alias("promo", aliasTarget) }
        rootGraph {
            start(home)
            screens(home, settings, update)
            modals(confirm)
            graph("shop") {
                start(details)
                screens(details)
            }
            graph(NoAddressWizard) {
                start(intro)
                screens(intro, details)
                graph("checkout") {
                    start(review)
                    screens(review)
                }
            }
            intercept(guard = { _ -> decision }) {
                graph("admin") {
                    start(dashboard)
                    screens(dashboard)
                }
            }
        }
    }

    private fun TestScope.store(withNotFound: Boolean = false, browser: FakeBrowser? = null) = createStore {
        module(navigationModule(withNotFound, browser))
        coroutineContext(StandardTestDispatcher(testScheduler))
    }

    private suspend fun Store.currentPath(): String = selectState<NavigationState>().first().currentEntry.path

    private fun assertNoAddress(outcome: LinkOutcome) {
        val notFound = assertIs<LinkOutcome.NotFound>(outcome)
        assertTrue("has no address" in notFound.reason, notFound.reason)
    }

    @Test
    fun `a link to a screen without an address lands on the not found screen`() =
        runTest(timeout = 5.toDuration(DurationUnit.SECONDS)) {
            val store = store(withNotFound = true)
            advanceUntilIdle()

            val outcome = store.openLink("update")
            advanceUntilIdle()

            assertNoAddress(outcome)
            assertEquals(listOf("missing"), store.locations())
        }

    @Test
    fun `a link to a screen or modal without an address is not found without a not found screen`() =
        runTest(timeout = 5.toDuration(DurationUnit.SECONDS)) {
            val store = store()
            advanceUntilIdle()

            assertNoAddress(store.openLink("update"))
            assertNoAddress(store.openLink("confirm"))
            val error = assertFailsWith<RouteNotFoundException> { store.navigateDeepLink("update") }
            assertTrue("has no address" in error.message.orEmpty(), error.message)
            advanceUntilIdle()

            assertEquals(listOf("home"), store.locations())
        }

    @Test
    fun `a graph without an address covers its own path and everything nested in it`() =
        runTest(timeout = 5.toDuration(DurationUnit.SECONDS)) {
            val store = store()
            advanceUntilIdle()

            for (link in listOf("wizard", "wizard/intro", "wizard/details", "wizard/checkout", "wizard/checkout/review")) {
                assertNoAddress(store.openLink(link))
            }
            advanceUntilIdle()

            assertEquals(listOf("home"), store.locations())
        }

    @Test
    fun `a screen in two graphs opens by link only at the path that has an address`() =
        runTest(timeout = 5.toDuration(DurationUnit.SECONDS)) {
            val store = store()
            advanceUntilIdle()

            assertNoAddress(store.openLink("wizard/details"))
            val outcome = store.openLink("shop/details")
            advanceUntilIdle()

            assertEquals(LinkOutcome.Landed("shop/details"), outcome)
            assertEquals("shop/details", store.currentPath())
        }

    @Test
    fun `a link without an address at cold start ends where an unknown link does`() =
        runTest(timeout = 5.toDuration(DurationUnit.SECONDS)) {
            for (withNotFound in listOf(false, true)) {
                val unknown = store(withNotFound)
                val unknownOutcome = unknown.openLink("no/such/place")
                advanceUntilIdle()
                val closed = store(withNotFound)
                val closedOutcome = closed.openLink("wizard/intro")
                advanceUntilIdle()

                assertIs<LinkOutcome.NotFound>(unknownOutcome)
                assertNoAddress(closedOutcome)
                assertEquals(unknown.locations(), closed.locations())
                assertEquals(if (withNotFound) listOf("missing") else listOf("home"), closed.locations())
            }
        }

    @Test
    fun `the app itself navigates to destinations without an address`() =
        runTest(timeout = 5.toDuration(DurationUnit.SECONDS)) {
            val store = store()
            advanceUntilIdle()

            store.navigation { navigateTo(update) }
            store.navigation { navigateTo("wizard/checkout/review") }
            store.navigation { navigateTo(confirm) }
            advanceUntilIdle()
            assertEquals(listOf("home", "update", "wizard/checkout/review", "confirm"), store.locations())

            store.navigation { navigateBack() }
            store.navigation { popUpTo("update") }
            advanceUntilIdle()
            assertEquals(listOf("home", "update"), store.locations())

            store.navigation { navigateTo("wizard") }
            advanceUntilIdle()
            assertEquals("wizard/intro", store.currentPath())
        }

    @Test
    fun `a guard can send a link on to a screen without an address`() =
        runTest(timeout = 5.toDuration(DurationUnit.SECONDS)) {
            decision = GuardResult.RedirectTo(update)
            val store = store()
            advanceUntilIdle()

            val outcome = store.openLink("admin/dashboard")
            advanceUntilIdle()

            assertIs<LinkOutcome.Redirected>(outcome)
            assertEquals("update", store.currentPath())
        }

    @Test
    fun `a start destination without an address still opens`() =
        runTest(timeout = 5.toDuration(DurationUnit.SECONDS)) {
            val store = createStore {
                module(
                    createNavigationModule {
                        rootGraph {
                            start(update)
                            screens(update, home)
                        }
                    }
                )
                coroutineContext(StandardTestDispatcher(testScheduler))
            }
            advanceUntilIdle()

            assertEquals(listOf("update"), store.locations())
        }

    @Test
    fun `an alias to a route without an address fails when the module is built`() {
        for (target in listOf("update", "wizard", "wizard/checkout/review")) {
            val module = navigationModule(aliasTarget = target)

            val error = assertFailsWith<IllegalArgumentException> { module.getAllFullPaths() }

            assertTrue("alias target for 'promo' '$target' leads to a route that has no address" in error.message.orEmpty(), error.message)
        }
        navigationModule(aliasTarget = "shop/details").getAllFullPaths()
    }

    @Test
    fun `the link map marks routes and graphs without an address internal`() {
        val map = navigationModule().linkMap()
        val routes = map.routes.associate { it.path to it.access }
        val graphs = map.graphs.associate { it.id to it.access }

        assertEquals(LinkAccess.Internal, routes["update"])
        assertEquals(LinkAccess.Internal, routes["confirm"])
        assertEquals(LinkAccess.Internal, routes["wizard/intro"])
        assertEquals(LinkAccess.Internal, routes["wizard/details"])
        assertEquals(LinkAccess.Internal, routes["wizard/checkout/review"])
        assertEquals(LinkAccess.Linkable, routes["shop/details"])
        assertEquals(LinkAccess.Linkable, routes["settings"])
        assertEquals(LinkAccess.Internal, graphs["wizard"])
        assertEquals(LinkAccess.Internal, graphs["checkout"])
        assertEquals(LinkAccess.Linkable, graphs["shop"])
        assertEquals(
            listOf("home", "settings", "shop/details", "admin/dashboard", "shop", "admin"),
            map.appLinkPaths("/").map { it.path }
        )
    }

    @Test
    fun `the browser address and history skip screens without an address`() =
        runTest(timeout = 5.toDuration(DurationUnit.SECONDS)) {
            val browser = fakeBrowser()
            val store = store(browser = browser)
            advanceUntilIdle()

            store.navigation { navigateTo("settings") }
            store.navigation { navigateTo("wizard") }
            store.navigation { navigateTo("wizard/checkout/review") }
            store.navigation { navigateTo(update) }
            advanceUntilIdle()

            assertEquals(listOf("home", "settings", "wizard/intro", "wizard/checkout/review", "update"), store.locations())
            assertEquals(listOf("#/home", "#/settings"), browser.urls)
            assertEquals(listOf("home", "settings"), store.historyEntry(browser)?.snapshot?.entries?.map { it.path })
        }

    @Test
    fun `a reload in the middle of a flow without an address reopens the last entry before it`() =
        runTest(timeout = 5.toDuration(DurationUnit.SECONDS)) {
            val browser = fakeBrowser()
            val first = store(browser = browser)
            advanceUntilIdle()
            first.navigation { navigateTo("settings") }
            first.navigation { navigateTo("wizard") }
            first.navigation { navigateTo("wizard/checkout/review") }
            advanceUntilIdle()
            first.cleanup()
            browser.reload()

            val second = store(browser = browser)
            advanceUntilIdle()

            assertEquals(listOf("home", "settings"), second.locations())
            assertEquals("#/settings", browser.currentHash)
        }

    @Test
    fun `a history entry that names a screen without an address restores from its url`() =
        runTest(timeout = 5.toDuration(DurationUnit.SECONDS)) {
            val browser = fakeBrowser()
            val first = store(browser = browser)
            advanceUntilIdle()
            first.navigation { navigateTo("settings") }
            advanceUntilIdle()
            first.cleanup()
            browser.corruptCurrentState(
                """{"reaktiv":1,"i":1,"d":"x","t":[],"s":{"v":1,"e":[{"p":"home","q":{}},{"p":"update","q":{}}]}}"""
            )
            browser.reload()

            val second = store(browser = browser)
            advanceUntilIdle()

            assertEquals(listOf("home", "settings"), second.locations())
        }

    @Test
    fun `editing the address to a screen without one keeps the app where it was`() =
        runTest(timeout = 5.toDuration(DurationUnit.SECONDS)) {
            val browser = fakeBrowser()
            val store = store(browser = browser)
            advanceUntilIdle()
            store.navigation { navigateTo("settings") }
            advanceUntilIdle()

            browser.typeUrl("#/wizard/intro")
            advanceUntilIdle()

            assertEquals(listOf("home", "settings"), store.locations())
            assertEquals("#/settings", browser.currentHash)
        }

    @Test
    fun `a cold web address without one lands on the start`() =
        runTest(timeout = 5.toDuration(DurationUnit.SECONDS)) {
            val browser = fakeBrowser(FakeBrowser.ORIGIN + "/#/update")
            val store = store(browser = browser)
            advanceUntilIdle()

            assertEquals(listOf("home"), store.locations())
            assertEquals(listOf("#/home"), browser.urls)
        }

    @Test
    fun `a cold web address without one keeps the typed url on the not found screen`() =
        runTest(timeout = 5.toDuration(DurationUnit.SECONDS)) {
            val browser = fakeBrowser(FakeBrowser.ORIGIN + "/#/wizard/intro")
            val store = store(withNotFound = true, browser = browser)
            advanceUntilIdle()

            assertEquals(listOf("missing"), store.locations())
            assertEquals(listOf("#/wizard/intro"), browser.urls)
        }
}

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import io.github.syrou.reaktiv.core.Module
import io.github.syrou.reaktiv.core.ModuleAction
import io.github.syrou.reaktiv.core.ModuleLogic
import io.github.syrou.reaktiv.core.ModuleState
import io.github.syrou.reaktiv.core.Store
import io.github.syrou.reaktiv.core.StoreAccessor
import io.github.syrou.reaktiv.core.createStore
import io.github.syrou.reaktiv.core.util.selectState
import io.github.syrou.reaktiv.navigation.NavigationState
import io.github.syrou.reaktiv.navigation.createNavigationModule
import io.github.syrou.reaktiv.navigation.definition.BackstackLifecycle
import io.github.syrou.reaktiv.navigation.definition.Screen
import io.github.syrou.reaktiv.navigation.extension.navigateBack
import io.github.syrou.reaktiv.navigation.extension.navigation
import io.github.syrou.reaktiv.navigation.model.GuardResult
import io.github.syrou.reaktiv.navigation.model.NavigationGuard
import io.github.syrou.reaktiv.navigation.param.Params
import io.github.syrou.reaktiv.navigation.transition.NavTransition
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.Serializable
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.DurationUnit
import kotlin.time.toDuration

@OptIn(ExperimentalCoroutinesApi::class)
class GuardDecidesAgainTest {

    @Serializable
    data class PlanState(
        val hasFeature: Boolean = false,
        val needsPick: Boolean = true,
        val visits: Int = 0
    ) : ModuleState

    sealed class PlanAction : ModuleAction(PlanModule::class) {
        data class SetFeature(val hasFeature: Boolean) : PlanAction()
        data class SetNeedsPick(val needsPick: Boolean) : PlanAction()
        data object Visit : PlanAction()
    }

    object PlanModule : Module<PlanState, PlanAction> {
        override val initialState = PlanState()
        override val reducer: (PlanState, PlanAction) -> PlanState = { state, action ->
            when (action) {
                is PlanAction.SetFeature -> state.copy(hasFeature = action.hasFeature)
                is PlanAction.SetNeedsPick -> state.copy(needsPick = action.needsPick)
                PlanAction.Visit -> state.copy(visits = state.visits + 1)
            }
        }
        override val createLogic: (StoreAccessor) -> ModuleLogic = { object : ModuleLogic() {} }
    }

    private val calls = mutableListOf<String>()
    private val lifecycles = mutableListOf<String>()

    private fun screen(
        route: String,
        guard: NavigationGuard? = null,
        decidesAgainOn: ((ModuleAction) -> Boolean)? = null
    ): Screen = object : Screen {
        override val route = route
        override val enterTransition = NavTransition.None
        override val exitTransition = NavTransition.None
        override val guard: NavigationGuard? = guard
        override val guardDecidesAgainOn: ((ModuleAction) -> Boolean)? = decidesAgainOn

        override suspend fun onLifecycleCreated(lifecycle: BackstackLifecycle) {
            lifecycles += route
        }

        @Composable
        override fun Content(params: Params) {
            Text(route)
        }
    }

    private val home = screen("home")
    private val feature = screen("feature")
    private val confirmation = screen("confirmation")
    private val offer = screen(
        route = "offer",
        guard = { store ->
            calls += "offer:${params.getString("itemId")}"
            if (store.selectState<PlanState>().value.hasFeature) GuardResult.RedirectTo(feature) else GuardResult.Allow
        },
        decidesAgainOn = { it is PlanAction.SetFeature }
    )
    private val prompt = screen(
        route = "prompt",
        guard = { store ->
            calls += "prompt"
            if (store.selectState<PlanState>().value.needsPick) GuardResult.Allow else GuardResult.Reject
        },
        decidesAgainOn = { it is PlanAction.SetNeedsPick }
    )

    private fun TestScope.store(): Store = createStore {
        module(PlanModule)
        module(
            createNavigationModule {
                rootGraph {
                    start(home)
                    screens(home, feature, confirmation, prompt)
                    intercept(
                        guard = { _ ->
                            calls += "zone"
                            GuardResult.Allow
                        }
                    ) {
                        screens(offer)
                    }
                }
            }
        )
        coroutineContext(StandardTestDispatcher(testScheduler))
    }

    private suspend fun Store.navigationState(): NavigationState = selectState<NavigationState>().first()

    private suspend fun Store.routes(): List<String> = navigationState().backStack.map { it.route }

    @Test
    fun `a redirect replaces the current entry once an action its screen names is applied`() =
        runTest(timeout = 5.toDuration(DurationUnit.SECONDS)) {
            val store = store()
            advanceUntilIdle()
            store.navigation { navigateTo("offer?itemId=7") }
            advanceUntilIdle()
            assertEquals(listOf("home", "offer"), store.routes())

            store.dispatch(PlanAction.SetFeature(true))
            advanceUntilIdle()

            assertEquals(listOf("home", "feature"), store.routes())
            assertEquals(listOf("zone", "offer:7", "offer:7"), calls)
        }

    @Test
    fun `an entry beneath the top decides again once it is the current entry`() =
        runTest(timeout = 5.toDuration(DurationUnit.SECONDS)) {
            val store = store()
            advanceUntilIdle()
            store.navigation { navigateTo("offer?itemId=7") }
            advanceUntilIdle()
            store.navigation { navigateTo("confirmation") }
            advanceUntilIdle()

            store.dispatch(PlanAction.SetFeature(true))
            advanceUntilIdle()
            assertEquals(listOf("home", "offer", "confirmation"), store.routes())

            store.navigateBack()
            advanceUntilIdle()

            assertEquals(listOf("home", "feature"), store.routes())
        }

    @Test
    fun `an allow keeps the entry and its lifecycle`() =
        runTest(timeout = 5.toDuration(DurationUnit.SECONDS)) {
            val store = store()
            advanceUntilIdle()
            store.navigation { navigateTo("offer?itemId=7") }
            advanceUntilIdle()
            val entry = store.navigationState().currentEntry

            store.dispatch(PlanAction.SetFeature(false))
            advanceUntilIdle()

            assertEquals(entry, store.navigationState().currentEntry)
            assertEquals(listOf("zone", "offer:7", "offer:7"), calls)
            assertEquals(1, lifecycles.count { it == "offer" })
        }

    @Test
    fun `a rejection steps back from the entry`() =
        runTest(timeout = 5.toDuration(DurationUnit.SECONDS)) {
            val store = store()
            advanceUntilIdle()
            store.navigation { navigateTo("prompt") }
            advanceUntilIdle()

            store.dispatch(PlanAction.SetNeedsPick(false))
            advanceUntilIdle()

            assertEquals(listOf("home"), store.routes())
        }

    @Test
    fun `an action the screen does not name runs no guard`() =
        runTest(timeout = 5.toDuration(DurationUnit.SECONDS)) {
            val store = store()
            advanceUntilIdle()
            store.navigation { navigateTo("offer?itemId=7") }
            advanceUntilIdle()

            store.dispatch(PlanAction.Visit)
            store.dispatch(PlanAction.SetNeedsPick(false))
            advanceUntilIdle()

            assertEquals(listOf("zone", "offer:7"), calls)
            assertEquals(listOf("home", "offer"), store.routes())
        }

    @Test
    fun `an entry that leaves the back stack before it is current again leaves no mark behind`() =
        runTest(timeout = 5.toDuration(DurationUnit.SECONDS)) {
            val store = store()
            advanceUntilIdle()
            store.navigation { navigateTo("offer?itemId=7") }
            advanceUntilIdle()
            store.navigation { navigateTo("confirmation") }
            advanceUntilIdle()
            store.dispatch(PlanAction.SetFeature(true))
            advanceUntilIdle()

            store.navigation { popUpTo("home") }
            advanceUntilIdle()
            store.dispatch(PlanAction.SetFeature(false))
            advanceUntilIdle()
            store.navigation { navigateTo("offer?itemId=7") }
            advanceUntilIdle()
            store.navigation { navigateTo("confirmation") }
            advanceUntilIdle()
            store.navigateBack()
            advanceUntilIdle()

            assertEquals(listOf("home", "offer"), store.routes())
            assertEquals(listOf("zone", "offer:7", "zone", "offer:7"), calls)
        }
}

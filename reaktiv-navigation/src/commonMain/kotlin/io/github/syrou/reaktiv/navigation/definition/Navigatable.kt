package io.github.syrou.reaktiv.navigation.definition

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import io.github.syrou.reaktiv.core.util.ReaktivDebug
import io.github.syrou.reaktiv.core.ModuleAction
import io.github.syrou.reaktiv.core.ModuleLogic
import io.github.syrou.reaktiv.core.ModuleState
import io.github.syrou.reaktiv.core.StoreAccessor
import io.github.syrou.reaktiv.core.util.selectLogic
import io.github.syrou.reaktiv.core.util.selectState
import io.github.syrou.reaktiv.navigation.NavigationState
import io.github.syrou.reaktiv.navigation.alias.ActionResource
import io.github.syrou.reaktiv.navigation.alias.TitleResource
import io.github.syrou.reaktiv.navigation.layer.RenderLayer
import io.github.syrou.reaktiv.navigation.transition.TransitionSpec
import io.github.syrou.reaktiv.navigation.model.NavigationEntry
import io.github.syrou.reaktiv.navigation.model.DEFAULT_GUARD_LOADING_THRESHOLD
import io.github.syrou.reaktiv.navigation.model.NavigationGuard
import io.github.syrou.reaktiv.navigation.param.Params
import io.github.syrou.reaktiv.navigation.transition.GestureAxis
import io.github.syrou.reaktiv.navigation.transition.NavTransition
import io.github.syrou.reaktiv.navigation.transition.presentationAxis
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * Reason why an entry is being removed from the backstack.
 *
 * Passed to [BackstackLifecycle.invokeOnRemoval] handlers so they can
 * distinguish between normal navigation removal and a full store reset.
 */
public enum class RemovalReason {
    /** Entry was removed via normal navigation (back, popUpTo, replace, etc.) */
    NAVIGATION,

    /** Entry was removed because [io.github.syrou.reaktiv.core.StoreAccessor.reset] was called */
    RESET
}

/**
 * Lifecycle manager for a screen in the backstack.
 *
 * Provides access to visibility status, state selection, action dispatching,
 * and a coroutine scope tied to the entry's lifecycle. Coroutines launched
 * via this scope are automatically cancelled when the entry is removed
 * from the backstack.
 *
 * ## Lifecycle Flow
 *
 * **Normal Navigation:**
 * 1. Screen added to backstack -> [Navigatable.onLifecycleCreated] called once
 * 2. Screen remains in backstack -> No lifecycle events (observe [visibility] for changes)
 * 3. Screen removed from backstack -> [invokeOnRemoval] handlers called once, then scope cancelled
 *
 * **With Store.reset():**
 * 1. `Store.reset()` cancels every lifecycle scope, then runs [invokeOnRemoval] handlers with
 *    [RemovalReason.RESET] for every entry, including one whose exit transition is still playing
 * 2. Observation restarts -> [Navigatable.onLifecycleCreated] called once for each backstack entry
 * 3. Fresh lifecycle instances created with clean state
 *
 * Each reset is idempotent - multiple resets follow the same pattern.
 *
 * ## Example Usage
 *
 * ```kotlin
 * override suspend fun onLifecycleCreated(lifecycle: BackstackLifecycle) {
 *     // Check current visibility
 *     if (lifecycle.visibility.value) {
 *         lifecycle.dispatch(MyAction.LoadData)
 *     }
 *
 *     // Observe visibility changes - auto-cancelled when entry is removed
 *     lifecycle.launch {
 *         lifecycle.visibility.collect { isVisible ->
 *             println("Visibility changed: $isVisible")
 *         }
 *     }
 *
 *     // Register cleanup when removed from backstack
 *     lifecycle.invokeOnRemoval {
 *         // `this` is StoreAccessor, a non-suspend context
 *         // Must use launch for suspend work (fire-and-forget)
 *         launch {
 *             val logic = selectLogic<SomeLogic>()
 *             logic.cleanup()
 *             dispatch(SomeAction.Removed)
 *         }
 *     }
 * }
 * ```
 *
 * @property entry The navigation entry for this navigatable
 * @property visibility StateFlow indicating whether this entry is currently visible. Use .value for current state or collect for changes.
 */
@OptIn(ExperimentalAtomicApi::class)
public class BackstackLifecycle(
    public val entry: NavigationEntry,
    navigationStateFlow: StateFlow<NavigationState>,
    @PublishedApi internal val storeAccessor: StoreAccessor,
    lifecycleScope: CoroutineScope
) : CoroutineScope by lifecycleScope {

    public val visibility: StateFlow<Boolean> = navigationStateFlow
        .map { state -> state.showsEntry(entry) }
        .stateIn(
            scope = lifecycleScope,
            started = SharingStarted.Eagerly,
            initialValue = navigationStateFlow.value.showsEntry(entry)
        )

    public val params: Params get() = entry.params
    public val route: String get() = entry.route

    public fun dispatch(action: ModuleAction): Unit = storeAccessor.dispatch(action)

    public suspend inline fun <reified S : ModuleState> selectState(): StateFlow<S> = storeAccessor.selectState()

    public suspend inline fun <reified L : ModuleLogic> selectLogic(): L = storeAccessor.selectLogic<L>()

    private val removalHandlers = mutableListOf<StoreAccessor.(RemovalReason) -> Unit>()

    private val removalHandlersRan = AtomicBoolean(false)

    internal val isRemoved: Boolean
        get() = removalHandlersRan.load()

    /**
     * Register a callback to be invoked when this entry is removed from the backstack.
     *
     * ## When Handlers Are Called
     *
     * Removal handlers execute in two scenarios:
     * 1. **Normal removal** - When navigating back/away and the entry leaves the backstack. An
     *    entry with an exit transition runs them once that transition has finished
     * 2. **Store reset** - When `Store.reset()` is called, for every entry that has a lifecycle,
     *    including one that is still leaving
     *
     * Each lifecycle runs its handlers exactly once. On normal removal they run **before** the
     * lifecycle scope is cancelled, so work launched on the lifecycle still runs. On reset the
     * scope has already been cancelled, so `launch` on the lifecycle does nothing, while
     * [StoreAccessor.launch] runs in the new generation. Multiple handlers can be registered and
     * all will execute.
     *
     * ## Handler Execution
     *
     * - Handlers are non-suspend functions (synchronous)
     * - Use [StoreAccessor.launch] for suspend/async work (fire-and-forget)
     * - The [RemovalReason] parameter indicates why the entry is being removed
     * - Handlers receive [StoreAccessor] as receiver for dispatch, state access, etc.
     *
     * ## Example
     *
     * ```kotlin
     * lifecycle.invokeOnRemoval { reason ->
     *     // `this` is StoreAccessor, reason indicates NAVIGATION or RESET
     *     if (reason == RemovalReason.NAVIGATION) {
     *         launch {
     *             val logic = selectLogic<SomeLogic>()
     *             logic.cleanup()
     *         }
     *     }
     * }
     * ```
     *
     * @param handler Callback invoked with [StoreAccessor] as receiver and [RemovalReason] as parameter.
     */
    public fun invokeOnRemoval(handler: StoreAccessor.(RemovalReason) -> Unit) {
        removalHandlers.add(handler)
    }

    /**
     * Executes all registered removal handlers with the [storeAccessor] as receiver.
     * Called internally by [NavigationLogic] before cancelling the lifecycle scope.
     *
     * @param reason Why the entry is being removed
     */
    internal fun runRemovalHandlers(reason: RemovalReason) {
        if (!removalHandlersRan.compareAndSet(expectedValue = false, newValue = true)) return
        removalHandlers.forEach { handler ->
            try {
                handler(storeAccessor, reason)
            } catch (e: Exception) {
                ReaktivDebug.warn("A removal handler for ${entry.path} failed: ${e.message}")
            }
        }
    }
}

public interface Navigatable : NavigationNode, TransitionSpec {
    public val titleResource: TitleResource?
    public val actionResource: ActionResource?

    /** A screen always has an arrival, so these narrow the nullable spec to non-null. */
    override val enterTransition: NavTransition
    override val exitTransition: NavTransition
    override val popEnterTransition: NavTransition?
    override val popExitTransition: NavTransition?

    /**
     * Which layer this navigatable should render in
     */
    public val renderLayer: RenderLayer
        get() = RenderLayer.CONTENT

    /**
     * Elevation within the layer (higher = on top)
     */
    public val elevation: Float
        get() = 0f

    public val backGestureEnabled: Boolean
        get() = true

    @Deprecated(
        "Declare dismissal instead. DismissAction.Ignore on Dismissal.swipe replaces swipeToDismiss = false, and Dismissal.Blocking replaces it together with a no-op onDismissRequest.",
        level = DeprecationLevel.WARNING
    )
    public val swipeToDismiss: Boolean
        get() = enterTransition.presentationAxis() == GestureAxis.Vertical

    public val showsDismissIndicator: Boolean
        get() = true

    public val dismissIndicatorPlacement: DismissIndicatorPlacement
        get() = DismissIndicatorPlacement.OutermostChrome

    public val contentInsets: ContentInsets
        get() = ContentInsets.Fullscreen

    public val dismissIndicatorColor: Color
        get() = Color.Unspecified

    public val dismissIndicatorBackground: Color
        get() = Color.Unspecified

    @Deprecated(
        "Declare dismissal instead. Dismissal.Blocking replaces a no-op handler, Dismissal.Dismissable replaces a handler that pops, and DismissAction.Run keeps a custom handler for the sources that need it.",
        level = DeprecationLevel.WARNING
    )
    public val onDismissRequest: (suspend StoreAccessor.() -> Unit)?
        get() = null

    @Suppress("DEPRECATION")
    public val dismissal: Dismissal
        get() = Dismissal.fromLegacy(onDismissRequest, swipeToDismiss)

    public val hiddenUrlParams: Set<String>
        get() = emptySet()

    /**
     * Whether a link, a web address or a restored browser history entry can open this screen or modal.
     *
     * Set it to `false` for a destination that only the app itself navigates to, such as a forced update page or a
     * step of a flow that has to start inside the app. A link to it lands where a link to an unknown path would, and
     * the browser address and history skip it. A [Graph] whose [Graph.addressable] is `false` takes the address away
     * from everything inside it, whatever this says.
     */
    public val addressable: Boolean
        get() = true

    /**
     * A guard this screen or modal runs every time a navigation enters it, after the guards of every
     * `intercept` around it, with the params it is entered with.
     *
     * Use it for what this destination itself needs, such as access to its feature or the item its params name,
     * and `intercept` for a rule that covers a whole area. It runs for a `navigateTo`, a link, a pending navigation
     * that resumes and a restored history entry alike, but not when the user goes back to the screen, unless
     * [guardDecidesAgainOn] names an action applied meanwhile, and not for the destination a guard redirects to. A
     * screen with a guard is never built beneath a destination from its path, since nothing has checked it.
     */
    public val guard: NavigationGuard?
        get() = null

    /**
     * The actions after which [guard] decides again, for a guard that reads state which can change while this screen
     * or modal stays in the back stack, such as access a purchase made from the screen itself grants.
     *
     * Once an action this answers `true` for is applied while the entry is in the back stack, Reaktiv runs [guard]
     * again with the params the entry holds as soon as it is the current entry, through the same navigation lock and
     * loading threshold as entering it. It carries out the answer as entering would: an allow keeps the entry, a
     * redirect replaces it with the destination, and a rejection steps back from it when anything is beneath it. The
     * `intercept` guards around the entry are not asked again, since it is already past them. Name the action that
     * reports the change, not every action that touches the state, since each one runs the guard again.
     */
    public val guardDecidesAgainOn: ((ModuleAction) -> Boolean)?
        get() = null

    /**
     * How long [guard] may take before the loading modal shows, as `intercept` sets it for its own guard. Raise it for
     * a guard that often needs the network, so a check that answers soon after a tap shows no loading at all.
     */
    public val guardLoadingThreshold: Duration
        get() = DEFAULT_GUARD_LOADING_THRESHOLD

    /**
     * Called when this navigatable is added to the backstack.
     *
     * ## When This Is Called
     *
     * This method is invoked exactly **once** per lifecycle:
     * - When navigating to this screen and it's added to the backstack
     * - After `Store.reset()` for entries that remain in the backstack (new lifecycle instance)
     *
     * ## What You Can Do Here
     *
     * - Dispatch initial actions (e.g., load data)
     * - Launch coroutines (automatically cancelled when entry is removed)
     * - Register cleanup handlers via [BackstackLifecycle.invokeOnRemoval]
     * - Observe state changes using [BackstackLifecycle.selectState]
     * - Check/observe visibility via [BackstackLifecycle.visibility]
     *
     * ## Cleanup Options
     *
     * 1. **Recommended**: Use [BackstackLifecycle.invokeOnRemoval] for cleanup logic
     * 2. Alternative: Use try/finally in launched coroutines (runs when scope is cancelled)
     *
     * ## Example
     *
     * ```kotlin
     * object ProfileScreen : Screen {
     *     override suspend fun onLifecycleCreated(lifecycle: BackstackLifecycle) {
     *         // Dispatch initial action if visible
     *         if (lifecycle.visibility.value) {
     *             lifecycle.dispatch(ProfileAction.LoadProfile)
     *         }
     *
     *         // Launch coroutine (auto-cancelled on removal)
     *         lifecycle.launch {
     *             lifecycle.selectState<UserState>().collect { state ->
     *                 if (!lifecycle.visibility.value) return@collect
     *                 lifecycle.dispatch(ProfileAction.Update(state))
     *             }
     *         }
     *
     *         // Register cleanup handler
     *         lifecycle.invokeOnRemoval {
     *             launch {
     *                 val logic = selectLogic<ProfileLogic>()
     *                 logic.cleanup()
     *             }
     *         }
     *     }
     * }
     * ```
     *
     * @param lifecycle Provides entry info, visibility, dispatch, selectState, and coroutine scope
     */
    public suspend fun onLifecycleCreated(lifecycle: BackstackLifecycle) {}

    @Composable
    public fun Content(params: Params)
}

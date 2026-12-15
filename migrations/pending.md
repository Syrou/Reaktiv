# Pending API Changes

This file accumulates breaking changes and significant additions introduced since
the last release. On release: rename this file to `v{old}-to-v{new}.md` and reset
it to this header only.

See `migrations/README.md` for the canonical entry format and field rules.

---

## Breaking Changes

<!-- Append BC-NN entries below, incrementing from the last BC ID in this section -->

### [BC-01] ModuleLogic generic type parameter removed

**Type:** Breaking

**Grep:** `ModuleLogic<`
**File glob:** `**/*.kt`

**Before:**
```kotlin
class CounterLogic(private val dispatch: Dispatch) : ModuleLogic<CounterAction>() {
    override suspend fun invoke(action: CounterAction) {
        when (action) {
            is CounterAction.Increment -> { ... }
        }
    }
}
```

**After:**
```kotlin
class CounterLogic(val storeAccessor: StoreAccessor) : ModuleLogic() {
    suspend fun increment() { ... }
}
```

**Notes:** `ModuleLogic` no longer takes a type parameter and no longer has an `invoke()`
method to override. The constructor parameter changes from a `Dispatch` lambda to a
`StoreAccessor`. Apply this change before BC-02.

---

### [BC-02] Logic invoke() handler replaced by public suspend methods

**Type:** Breaking

**Grep:** `override suspend fun invoke(`
**File glob:** `**/*.kt`

**Before:**
```kotlin
override suspend fun invoke(action: MyAction) {
    when (action) {
        is MyAction.DoWork -> performWork()
    }
}
```

**After:**
```kotlin
suspend fun doWork() {
    performWork()
}
```

**Notes:** Remove the entire `invoke()` override. Each handled action becomes its own
public `suspend fun` on the Logic class. Callers that previously dispatched an action to
trigger side effects must now call the method directly via `selectLogic<MyLogic>()` — see
AD-01. Apply after BC-01.

---

### [BC-03] Module.createLogic signature change — Dispatch replaced by StoreAccessor

**Type:** Breaking

**Grep:** `createLogic = { dispatch`
**File glob:** `**/*.kt`

**Before:**
```kotlin
override val createLogic = { dispatch: Dispatch -> MyLogic(dispatch) }
```

**After:**
```kotlin
override val createLogic = { storeAccessor: StoreAccessor -> MyLogic(storeAccessor) }
```

**Notes:** The `createLogic` lambda now receives a `StoreAccessor` instead of a `Dispatch`
function. The `StoreAccessor` exposes `.dispatch()`, `.selectState<T>()`, `.selectLogic<L>()`,
and `.launch { }` so all previous capabilities are still available.

---

### [BC-04] entry(screen), entry{lambda}, startGraph(), startScreen() deprecated in favour of start()

**Type:** Deprecation-removal

**Grep:** `entry(` `startGraph(` `startScreen(`
**File glob:** `**/*.kt`

**Before:**
```kotlin
rootGraph {
    entry(homeScreen)
    screens(homeScreen)
    graph("workspace") {
        startGraph("workspace/home")
    }
    graph("content") {
        entry(route = { store -> if (store.selectState<ContentState>().value.ready) homeScreen else loadingScreen })
        screens(homeScreen, loadingScreen)
    }
}
```

**After:**
```kotlin
rootGraph {
    start(homeScreen)
    screens(homeScreen)
    graph("workspace") {
        start("workspace/home")
    }
    graph("content") {
        start(route = { store -> if (store.selectState<ContentState>().value.ready) homeScreen else loadingScreen })
        screens(homeScreen, loadingScreen)
    }
}
```

**Notes:** All four methods now delegate to the unified `start()` overloads and carry
`@Deprecated` annotations with `ReplaceWith`. See AD-07 for the new API. The deprecated
methods will be removed in a future release.

---

### [BC-05] `Modal.dismissable` and `Modal.tapOutsideToDismiss` removed

**Type:** Breaking

**Grep:** `dismissable\|tapOutsideToDismiss`
**File glob:** `**/*.kt`

**Before:**
```kotlin
object MandatoryModal : Modal {
    override val dismissable = false
    override val tapOutsideToDismiss = false
}
```

**After:**
```kotlin
object MandatoryModal : Modal {
    override val tapOutsideClick = null
}
```

**Notes:** Both flags are replaced by a single `tapOutsideClick` lambda on `Modal`.
`navigateBack()` is now always allowed (except during a `LoadingModal`). To dismiss on
tap-outside, provide a lambda; to block it, set `null` (the default). See AD-12.

---

### [BC-06] `StoreAccessor.resumePendingNavigation()` removed

**Type:** Breaking

**Grep:** `resumePendingNavigation()`
**File glob:** `**/*.kt`

**Before:**
```kotlin
store.resumePendingNavigation()
```

**After:**
```kotlin
store.navigation {
    clearBackStack()
    resumePendingNavigation()
}
```

**Notes:** The standalone extension is removed. Use `resumePendingNavigation()` inside a
`navigation { }` block where order of operations (e.g. `clearBackStack()` before or after)
is explicit. See AD-13.

---

### [BC-63] `FINDING_QUEUE_WAIT_WARN_MS` deprecated

**Type:** Deprecation

**Grep:** `FINDING_QUEUE_WAIT_WARN_MS`
**File glob:** `**/*.kt`

**Before:**
```kotlin
if (waitMs >= FINDING_QUEUE_WAIT_WARN_MS) { }
```

**After:**
```kotlin
if (waitMs >= DISPATCH_QUEUE_WAIT_WARN_MS) { }
```

**Notes:** The two constants always carried the same 100ms threshold under two names, so a
change to one silently disagreed with the other. `FINDING_QUEUE_WAIT_WARN_MS` now delegates to
`DISPATCH_QUEUE_WAIT_WARN_MS` and warns. It is removed in a later release. See AD-100 for the
related trace-class constants.

---

### [BC-64] `ClientManager.getCurrentPublisher()` deprecated

**Type:** Deprecation

**Grep:** `getCurrentPublisher()`
**File glob:** `**/*.kt`

**Before:**
```kotlin
val publisherId = clientManager.getCurrentPublisher()
```

**After:**
```kotlin
val publisherId = clientManager.currentPublisher()
```

**Notes:** Both were the same one-line body. `getCurrentPublisher()` now delegates to
`currentPublisher()` and warns. It is removed in a later release.

---

### [BC-65] The screen underneath a modal resolves through one lookup

**Type:** Behavioural

**Grep:** `originalUnderlyingScreenEntry`
**File glob:** `**/*.kt`

**Notes:** Two implementations answered "which screen is underneath this modal". The reducer
matched a modal context by path and fell back to scanning the back stack, while the logic layer
took whichever modal context happened to be first and compared entries by full data-class
equality (so a differing `stackPosition` missed a match). Both now use the reducer's rule.

The visible difference is confined to one case: with more than one active modal context, the
context belonging to the modal being asked about is used instead of an arbitrary one. No source
change is required.

---

### [BC-66] The unused parameter-encoding surface is deprecated

**Type:** Deprecation

**Grep:** `encodeTypeSafe|decodeTypeSafe|encodeMixed|encodeStepParameters|encodeSimpleQueryString|encodeTypeSafeQueryString|Params.fromUrl|toQueryString`
**File glob:** `**/*.kt`

**Notes:** Only one path through `DualNavigationParameterEncoder` was ever reached in
production: `Params.getString` decodes a value through `decodeSimple`. Nothing encoded through
this class, so nine public methods on it are now deprecated and warn:
`encodeSimpleQueryString`, `encodeTypeSafe` (both overloads), `decodeTypeSafe` (both overloads),
`encodeTypeSafeQueryString`, `encodeMixed`, `encodeMixedQueryString` and `encodeStepParameters`.
`Params.fromUrl` is deprecated for the same reason.

`Params.toQueryString` was `internal` with no callers and is removed outright, so no consumer
code can refer to it.

The `encoder` parameter on the `NavigationBuilder` constructor and the `parameterEncoder`
parameter on the `NavigationLogic` constructor were never read. Both keep their signatures and
default values, so no call site changes, but the arguments are ignored and both parameters are
removed in a later release. `NavigationLogic` no longer forwards an encoder into the six
`NavigationBuilder` instances it creates.

---

### [BC-67] Redundant navigation accessors deprecated

**Type:** Deprecation

**Grep:** `renderableEntries|effectiveDepth|navigatableRoute|getEffectiveGraphId`
**File glob:** `**/*.kt`

**Before:**
```kotlin
val entries = navState.renderableEntries
val depth = navState.effectiveDepth
val route = entry.navigatableRoute
```

**After:**
```kotlin
val entries = navState.visibleLayers
val depth = navState.backStack.size
val route = entry.route
```

**Notes:** All four had no callers anywhere in the repository. `renderableEntries` was an alias
of `visibleLayers`, `effectiveDepth` read `backStack.size`, and `navigatableRoute` was an alias
of `route`. `RouteResolution.getEffectiveGraphId()` is deprecated without a direct replacement:
it existed to reconcile `targetGraphId` and `navigationGraphId`, which is the identity problem
being removed rather than a value worth computing. Read whichever of the two the call site
actually means.

---

### [BC-68] `PersistenceManager.copy()` deprecated

**Type:** Deprecation

**Grep:** `PersistenceManager(...).copy(`
**File glob:** `**/*.kt`

**Notes:** No callers. Construct a `PersistenceManager` directly instead. Removed in a later
release.

---

### [BC-69] `NavigationState` derived values grouped into `NavigationProjection`

**Type:** Breaking

**Grep:** `NavigationState(`
**File glob:** `**/*.kt`

**Before:**
```kotlin
NavigationState(
    currentEntry = entry,
    backStack = stack,
    lastNavigationAction = null,
    screenRetentionDuration = duration,
    visibleLayers = layers,
    currentFullPath = path,
    currentGraphHierarchy = hierarchy,
    breadcrumbs = crumbs,
    isCurrentModal = false,
    isCurrentScreen = true,
    hasModalsInStack = false,
    contentLayerEntries = content,
    globalOverlayEntries = overlays,
    systemLayerEntries = system,
    underlyingScreen = null,
    modalsInStack = emptyList(),
    activeModalContexts = emptyMap()
)
```

**After:**
```kotlin
NavigationState(
    currentEntry = entry,
    backStack = stack,
    screenRetentionDuration = duration,
    derived = NavigationProjection(
        visibleLayers = layers,
        currentFullPath = path,
        currentGraphHierarchy = hierarchy,
        breadcrumbs = crumbs,
        isCurrentModal = false,
        isCurrentScreen = true,
        hasModalsInStack = false,
        contentLayerEntries = content,
        globalOverlayEntries = overlays,
        systemLayerEntries = system,
        underlyingScreen = null,
        modalsInStack = emptyList()
    ),
    activeModalContexts = emptyMap()
)
```

**Notes:** **Reading is unchanged.** `navState.visibleLayers`, `navState.breadcrumbs`,
`navState.isCurrentModal` and the other eleven still resolve, now as accessors over
[AD-101] `NavigationProjection`. Only construction moves, and the old parameter list survives
as a deprecated secondary constructor that builds the projection for you, so existing code
compiles with a warning.

Fourteen values that are pure functions of the back stack were previously declared in four
places each: the state class, an internal holder, and two construction sites that listed all
fourteen by hand. Adding one meant editing four places and was a standing source of state that
drifted from the stack it described. They now have one declaration site.

The fourteen are now properties with getters rather than stored fields, so they cannot be
smart cast. This affects only code compiled together with `reaktiv-navigation`, because Kotlin
already refuses to smart cast a `val` declared in another module. Use `?.` or bind a local:

```kotlin
val underlying = navState.underlyingScreen ?: return
underlying.route
```

The serialized shape changes: the fourteen fields move under a `derived` object. Nothing in the
repository reads them by JSON key, and `NavigationStatePatch` only touches `isBootstrapping`
and `isEvaluatingNavigation`, which are still top level. Session exports written by an older
release will not deserialize into this shape.

---

### [BC-70] Special navigatables are registered before the route resolver is built

**Type:** Behavioural

**Grep:** `notFoundScreen|crashScreen|loadingModal`
**File glob:** `**/*.kt`

**Notes:** The notFound screen, crash screen and loading modal are not discovered by walking the
graph tree, so they were registered separately. That registration ran *after*
`RouteResolver.create` had already been handed a snapshot of the lookup maps, so the resolver
never knew about any of the three, while `PrecomputedNavigationData` (snapshotted afterwards)
did. Two copies of the same relation disagreed depending on which one a call site happened to
read.

They are now registered before the resolver is built, so `routeResolver.resolve(...)` finds
them. Resolving a crash screen or loading modal by route previously fell through to the
notFound screen and now returns the screen asked for. Registration uses `getOrPut`, so a screen
also declared inside a graph keeps its graph-derived path and does not trip the route-collision
check.

---

### [BC-71] `PrecomputedNavigationData.allNavigatables` deprecated

**Type:** Deprecation

**Grep:** `allNavigatables`
**File glob:** `**/*.kt`

**Before:**
```kotlin
val navigatable = precomputedData.allNavigatables[fullPath]
```

**After:**
```kotlin
val navigatable = precomputedData.routeToNavigatable[fullPath]
```

**Notes:** Both maps are keyed by full path and, since BC-70, hold exactly the same entries.
`allNavigatables` is now an accessor returning `routeToNavigatable` and warns. It is no longer a
constructor parameter, so code that built a `PrecomputedNavigationData` by hand rather than
through `PrecomputedNavigationData.create` drops that argument. Removed in a later release.

Note that `routeToNavigatable` is keyed by full path rather than by route, despite its name.
That naming is corrected when the lookup maps are consolidated into one registry.

---

### [BC-72] External state arrives as a dispatched action

**Type:** Breaking | Behavioural

**Grep:** `applyExternalStates`
**File glob:** `**/*.kt`

**Before:**
```kotlin
storeAccessor.asInternalOperations()?.applyExternalStates(
    mapOf("com.example.CounterState" to CounterState(value = 42))
)
```

**After:**
```kotlin
storeAccessor.dispatchAndAwait(
    StoreAction.Hydrate(
        states = mapOf("com.example.CounterState" to CounterState(value = 42)),
        origin = "DevTools"
    )
)
```

**Notes:** `applyExternalStates` wrote `MutableStateFlow.value` directly from whichever coroutine
called it. The store's dispatch loop is a single ordered consumer, so those writes raced it: a
follower receiving a projection while an exempt action was mid-reduce had no ordering guarantee
between the two. It also meant state could change without the pipeline, and therefore without
instrumentation, ever seeing it.

External state is now a dispatched action, so it is serialised against every other dispatch and
is visible to instrumentation. `applyExternalStates` still works, now delegating to the action,
and warns. It is removed in a later release. See AD-102.

`Store.loadState()` restores persisted state through the same action, so persistence and
replication no longer have separate write paths.

**This is not action replay.** The action carries state, not intent, so no module logic runs and
no side effect is repeated. Re-dispatching the original actions would do both, which is why
replication projects state.

---

### [BC-73] A top-level entry no longer reports itself as its own enclosing graph

**Type:** Behavioural

**Grep:** `graphChain`
**File glob:** `**/*.kt`

**Notes:** The internal `NavigationEntry.graphChain()` derived the enclosing graphs by stripping
the route off the end of the path. For a top-level entry the path *is* the route, so
`removeSuffix("/route")` matched nothing and the entry reported its own route as an enclosing
graph.

Both callers hid it by looking the result up in `graphDefinitions` and getting null, so it was
invisible until a top-level screen shared a name with a graph. Navigating from a root screen
`auth` into a graph also called `auth`, `presentationSourceFor` computed
`firstOrNull { it !in from.graphChain() }`, saw `"auth"` in both chains, and returned null, so
the graph's presentation transition was skipped and the screen's own transition ran instead.

A top-level entry now reports an empty chain. If a root screen and a graph share a name, entering
that graph animates as the graph rather than the screen.

---

### [BC-74] `RouteResolver.resolve` returns null when a route does not resolve

**Type:** Breaking | Behavioural

**Grep:** `routeResolver.resolve(`
**File glob:** `**/*.kt`

**Before:**
```kotlin
val resolution = routeResolver.resolve(route)
```

**After:**
```kotlin
val resolution = routeResolver.resolve(route)
    ?: routeResolver.notFoundResolution()
```

**Notes:** `resolve` used to answer an unresolvable route with a resolution pointing at the
configured notFound screen, so it was effectively non-null whenever a notFound screen existed.
Callers could not tell "resolved" from "did not resolve", and the codebase worked around that in
both directions: `resolveForBackstackSynthesis` compared the result against the notFound screen
to undo it, while `?: throw RouteNotFoundException` and `?: return null` branches elsewhere were
unreachable.

`resolve` now returns null when nothing matches. Where an unresolvable route must still land
somewhere, apply [AD-104] `notFoundResolution()` explicitly, which is what the navigation entry
sites now do, so the behaviour a user sees is unchanged.

Two branches that were previously unreachable now run. `resolveForBackstackSynthesis` no longer
needs its undo, and the `?: run { }` fallback in `NavigationModule`'s handling of a
`StartDestination.GraphReference` (which covers a referenced graph with a dynamic entry) becomes
live rather than dead.

---

### [BC-75] `Middleware` is a functional interface rather than a typealias

**Type:** Breaking

**Grep:** `: Middleware`
**File glob:** `**/*.kt`

**Before:**
```kotlin
public typealias Middleware = suspend (ModuleAction, ..., suspend (ModuleAction) -> ModuleState) -> Unit
```

**After:**
```kotlin
public fun interface Middleware {
    public suspend operator fun invoke(
        action: ModuleAction,
        getAllStates: suspend () -> Map<String, ModuleState>,
        storeAccessor: StoreAccessor,
        updatedState: suspend (ModuleAction) -> ModuleState,
    )
}
```

**Notes:** Source compatible in both directions. A lambda assigned to something declared
`: Middleware` converts through SAM, and the abstract method is `operator fun invoke`, so
`middleware(action, getAllStates, accessor, updatedState)` still reads the same. Recompile
against this release rather than swapping the artifact, since the type changed.

A typealias for a function type cannot be named or implemented. Every middleware was therefore an
anonymous lambda class, and the dispatch tracer, which labels phases with
`middleware::class.simpleName`, could only ever produce `middleware[0]`, `middleware[1]` and so
on. A middleware declared as a named object or class now reports its own name in traces and
findings.

It also makes `Middleware` an extension point that can be documented and implemented like the
rest of the framework rather than a bare function shape. See the Framework Invariants section in
`CLAUDE.md`, rule I6.

---

### [BC-76] `interceptedRoutes` split into `interceptsByPath` and `interceptsByGraphId`

**Type:** Breaking

**Grep:** `interceptedRoutes`
**File glob:** `**/*.kt`

**Before:**
```kotlin
val def = precomputedData.interceptedRoutes[someKey]
```

**After:**
```kotlin
val def = precomputedData.interceptsByPath[fullPath]
    ?: precomputedData.interceptsByGraphId[graphId]
```

**Notes:** One map held two kinds of key. A graph's intercept went in under the graph id, while a
navigatable's went in under its full path. A caller holding a string could not know which space
it belonged to, so the guard lookup guessed:

```kotlin
val zoneKey = listOfNotNull(targetRoute, canonicalGraphId, navigationGraphId, targetGraphId)
    .firstOrNull { interceptedRoutes.containsKey(it) }
```

Four candidates tried in order until one hit, with no way to tell whether a hit meant "this exact
destination is intercepted" or "some graph with a colliding name is". A navigatable whose full
path equalled a graph id would have resolved to the wrong intercept.

The maps are now named for their key space, and the guard resolves a path intercept first, then a
graph intercept, which states the precedence that the ordering of the old chain only implied.
`isAlreadyInZone` reads `interceptsByPath` directly, since a back stack entry always carries a
full path.

Three names for "which graph" remain in the graph branch (`canonicalGraphId`,
`navigationGraphId`, `targetGraphId`). Collapsing those is the remaining half of this rule, and
it needs `RouteResolution` to carry one graph identity rather than two. See the Framework
Invariants section in `CLAUDE.md`, rule I1.

---

### [BC-77] `RouteResolution` graph IDs renamed to say which is which

**Type:** Breaking

**Grep:** `targetGraphId|navigationGraphId|isGraphReference`
**File glob:** `**/*.kt`

**Before:**
```kotlin
RouteResolution(
    targetNavigatable = screen,
    targetGraphId = "addons",
    extractedParams = Params.empty(),
    navigationGraphId = "wizard"
)
```

**After:**
```kotlin
RouteResolution(
    targetNavigatable = screen,
    owningGraphId = "addons",
    extractedParams = Params.empty(),
    requestedGraphId = "wizard"
)
```

**Notes:** Reads keep working. `targetGraphId` and `navigationGraphId` survive as deprecated
accessors that warn. Construction moves to the new names.

The two answer different questions and the old names did not say so, which is why a
`getEffectiveGraphId()` existed to reconcile them and why the guard lookup tried both plus a
third derived id. `requestedGraphId` is the graph the caller named. `owningGraphId` is the graph
that turned out to own the destination. They differ whenever a graph's start destination is
itself a graph reference: asking for `wizard` whose start is `wizard/addons` whose start is
`addons/review` resolves to `review`, owned by `addons`, requested as `wizard`. A guard declared
on `wizard` must fire for that navigation, so both are load-bearing and neither can be dropped.

`isGraphReference` is set at nine sites and read only by the deprecated, zero-caller
`getEffectiveGraphId()`. It is documented as unused and removed in a later release together with
that function.

---

### [BC-78] A guard rejecting the start destination no longer falls through to it

**Type:** Breaking | Behavioural

**Grep:** `GuardResult.Reject`
**File glob:** `**/*.kt`

**Before:** during bootstrap, a guard returning `Reject` for the root graph's start destination
navigated to the notFound screen when one was configured, and **to the rejected destination
itself** when one was not.

**After:** the notFound screen is still used when configured. Without one, bootstrap fails with

```
A guard rejected the start destination '<path>' and no notFoundScreen is configured, so there
is nowhere to land. Configure notFoundScreen(), or have the guard return RedirectTo or
PendAndRedirectTo instead of Reject.
```

**Notes:** Normal navigation answers `Reject` with `NavigationOutcome.Rejected` and goes nowhere.
Bootstrap re-implemented the same decision inline and its `Reject` arm disagreed, so the same
guard result meant "denied" during navigation and "allowed" during startup. A guard silently
becoming a no-op is worse than a startup failure, so the misconfiguration is now impossible to
ship unnoticed.

This path had no test coverage: `ProtectedRoutesTest` guards a nested graph, never the root
graph's start destination. Two tests now cover it, with and without a configured notFound screen.

If an app relies on the old fall-through, configure a `notFoundScreen`, or return `RedirectTo`
or `PendAndRedirectTo` from the guard, which express "send them somewhere else" directly.

---

### [BC-79] Findings uses the shared main-thread predicate

**Type:** Behavioural

**Grep:** `isMainThread`
**File glob:** `**/*.kt`

**Notes:** Two rules for "is this the main thread" existed and disagreed. `isMainThread` in
`LogicTraceStats` normalises and matches `main`, a `main ` prefix, or `main thread`, while
`computeFindings` inlined `thread.contains("main", ignoreCase = true)`. A thread named
`domain-worker` or `MainlineExecutor` matched the second and not the first, so the Findings panel
could name a background thread as the culprit for a main-thread stall while the Performance lens
excluded it.

Findings now calls `isMainThread`. Stall culprits are attributed consistently across both lenses.

---

### [BC-80] `RouteResolver.resolve` no longer needs `availableNavigatables`

**Type:** Deprecation

**Grep:** `resolve\(.*availableNavigatables`
**File glob:** `**/*.kt`

**Before:**
```kotlin
routeResolver.resolve(route, precomputedData.availableNavigatables)
```

**After:**
```kotlin
routeResolver.resolve(route)
```

**Notes:** The parameter cannot change the answer. `availableNavigatables` holds root-graph
destinations keyed by short route, and a root destination's full path *is* its route, so
`routeToNavigatable` holds the same key and value. `resolve` consults `routeToNavigatable` near
the top and `availableNavigatables` only after every other lookup has missed, so the branch is
unreachable for any caller passing the registry's own map.

Eight internal call sites passed it and five did not, which read as two behaviours and was in
fact one behaviour plus a no-op argument. All thirteen now call the single-argument form.

The parameter and `PrecomputedNavigationData.availableNavigatables` are removed in a later
release. An external caller supplying its own map of routes not present in the registry still
gets the old fallback until then.

---

### [BC-81] `StoreAccessor.getAllStates()`

**Type:** Breaking | Addition

**Grep:** `getAllStates`
**File glob:** `**/*.kt`

**Example:**
```kotlin
val snapshot = storeAccessor.getAllStates()
```

**Notes:** `Store.getAllStates()` was private, and the only way to reach a full state snapshot
from outside was the closure handed to a `Middleware`. `DevToolsService` therefore installed a
middleware that intercepted nothing, captured that closure into a field, and invoked it later
from `sendFullStateSync` and the session baseline, long after the dispatch it belonged to had
returned.

The snapshot is now a normal read on `StoreAccessor`, alongside `getRegisteredModules` and
`getStateFlowForModule`, and that middleware is deleted.

`StoreAccessor` gains an abstract member, so anything subclassing it must implement
`getAllStates()`. `Store` is the only implementation in this repository, and subclassing
`StoreAccessor` is not an intended extension point.

Each module owns its own state flow, so the snapshot reads each in turn rather than giving a
transactional view of the whole tree. That was equally true of the closure it replaces.

---

### [BC-82] The Performance and Findings tabs report the same warnings

**Type:** Behavioural

**Grep:** `PerformancePanel\(`
**File glob:** `**/*.kt`

**Notes:** Both tabs derived warnings from `computeFindings`, but with different inputs.
`FindingsPanel` passed state-size stats, churn and network events. `PerformancePanel` passed
sizes and then `emptyList()` for churn, leaving network to its default. The two therefore
disagreed for the same session: the Performance tab's "Warnings N" chip could show fewer
warnings than the Findings tab's badge, and neither was wrong on its own terms.

`PerformancePanel` now takes the findings as a parameter, and `DevToolsApp` passes the single
`rememberFindings` result it already computes for the Findings tab. One computation, one answer.

`PerformancePanel` keeps its own state-size stats, which it still renders. They are fed
incrementally there and rebuilt from scratch inside `rememberFindings`, which produces the same
snapshot by a different route. Collapsing that remaining duplication needs the size tracker to
have one owner, which is a larger change.

---

### [BC-83] `navigateBack()` refuses while bootstrap is unresolved

**Type:** Behavioural

**Grep:** `navigateBack\(`
**File glob:** `**/*.kt`

**Notes:** "Can this state accept a back" was answered in two places that disagreed.
`canHandleBack`, which the gesture recognisers and platform back handler use, refuses when
`isBootstrapping`, when `isEvaluatingNavigation`, when the stack cannot go back, and when a
`LoadingModal` is current. `NavigationLogic.navigateBack` re-implemented three of those four and
omitted `isBootstrapping`.

So a programmatic `navigateBack()` was permitted during bootstrap while the user's back gesture
and the platform back button were ignored, which is reachable once bootstrap has synthesised more
than one entry.

`navigateBack` now asks `canHandleBack`, so every back path answers the same question. An app
calling `navigateBack()` before bootstrap resolves now gets a no-op rather than popping a
half-built stack.

---

### [BC-84] The transition settle gate measures the transition that actually runs

**Type:** Behavioural

**Grep:** `determineAnimationDecision`
**File glob:** `**/*.kt`

**Notes:** After executing a navigation, `NavigationLogic` starts a timer that the next
navigation joins, so a queued navigation does not begin mid-animation. That timer read
`startEntry.navigatable.exitTransition` and `arrivingEntry.navigatable.enterTransition` directly,
which is not what the renderer animates. It disagreed in three ways:

- On a back navigation the renderer uses `popExitSpec`, which is the departing entry's
  **`enterTransition` played in reverse**, falling back to `exitTransition`. The timer always
  read `exitTransition`.
- On a forward navigation the renderer prefers the arriving entry's `popExitTransition` through
  `pushExitSpec`. The timer only ever read the covered entry's `exitTransition`.
- When a graph presents itself the renderer resolves through `presentationSourceFor` and animates
  the graph's transition. The timer read the screen's.

Whenever those durations differed, the gate expired early or late, so the next navigation could
begin while the previous transition was still on screen.

The gate now derives its duration from `determineAnimationDecision`, the same resolution the
renderer uses, and treats a non-animating side as zero rather than timing a transition that will
not play.

The duration is unchanged for the common case where a destination declares matching enter and
exit transitions and no graph presents itself.

---

### [BC-85] `DevToolsMessage.LogBatch` carries `CapturedLog`

**Type:** Breaking

**Grep:** `DeviceLogEntry`
**File glob:** `**/*.kt`

**Before:**
```kotlin
DevToolsMessage.LogBatch(clientId = id, entries = listOf(DeviceLogEntry(level, category, message, ts)))
```

**After:**
```kotlin
DevToolsMessage.LogBatch(clientId = id, entries = listOf(CapturedLog(level, category, message, ts)))
```

**Notes:** The log wire and the captured session now share one type, so a log line that streams to
a connected UI is the same shape as one read back from an export. `DeviceLogEntry` is deprecated
and removed in a later release. See AD-108.

---

### [BC-86] `SessionCapture.clear()` is ordered against the capture worker

**Type:** Behavioural

**Grep:** `SessionCapture(...).clear\(\)|capture.clear\(\)`
**File glob:** `**/*.kt`

**Notes:** `clear()` used to flush, then wipe storage from the calling thread while the worker was
still free to write to it. Anything enqueued between the wipe and the following flush was written
after the wipe and survived a clear it should not have.

Clearing is now a record the worker applies in order. On seeing it the worker drops the lines it
has buffered for the current batch, wipes storage and resets its own state, so everything enqueued
before a clear is discarded and everything after is kept. A clear on a capture that is not started
still wipes directly, since there is no worker to order against.

Nothing changes for callers. The window this closes was narrow, but the log lane added by AD-108
made it far easier to hit, because every `ReaktivDebug` emission is now a record.

---

### [BC-192] A navigation can no longer leave a modal as the only back stack entry

**Type:** Behavioural

**Grep:** `navigateTo(.*Modal`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// A modal reached with nothing beneath it stayed the only entry, and back did nothing
// because a back stack of one cannot be popped. The sheet could not be closed.
navigation {
    clearBackStack()
    navigateTo(NewReleaseModal)
}
// [NewReleaseModal]
```

**After:**
```kotlin
// The nearest declared start walking up the modal's own path is anchored beneath it,
// falling back to the root start. Dismissal needs no special case.
navigation {
    clearBackStack()
    navigateTo(NewReleaseModal)
}
// [Dashboard, NewReleaseModal]
```

**Notes:** Applies to every path that adds an entry, not only deep links: a `navigateTo`, a
`navigateTo(replaceCurrent = true)` and a link that synthesizes its back stack all anchor the
same entry. Nothing changes when something is already beneath the modal. A modal cannot be
declared as a root destination for the same reason, see AD-194.

---

### [BC-193] Graph.startAnchorsChildren deprecated in favour of rootDestinations()

**Type:** Deprecation

**Grep:** `startAnchorsChildren`
**File glob:** `**/*.kt`

**Before:**
```kotlin
object HomeGraph : Graph {
    override val route = "home"
    override val startAnchorsChildren = false
}
```

**After:**
```kotlin
object HomeGraph : Graph {
    override val route = "home"
}

graph(HomeGraph) {
    start(route = { _ -> DashboardScreen })
    rootDestinations(DashboardScreen, CatalogueGraph, InsightsGraph, WalletGraph)
}
```

**Notes:** `startAnchorsChildren` keeps its meaning and is still honoured on a host that declares
no root destinations, so nothing has to change at once. It decided for a whole host, which is
wrong for a host that holds both peer destinations and things that belong on top of its start:
`false` dropped the anchor under the host's own modals and sections too, which left them
unreachable back stacks, and `true` put the host start under every peer. A host that declares
root destinations ignores the flag. See AD-194 for the replacement.

---

### [BC-194] The modal backdrop is a labelled dismiss action or an inert node

**Type:** Behavioural

**Grep:** `hasClickAction()`
**File glob:** `**/*Test.kt`

**Before:**
```kotlin
// The full-screen backdrop behind every modal exposed an unlabelled click action,
// even when tapOutside was DismissAction.Ignore.
composeTestRule.onAllNodes(hasClickAction()).assertCountEquals(1)
```

**After:**
```kotlin
// tapOutside allows dismissal and Modal.dismissLabel is set: the backdrop is labelled with it and clicking it dismisses.
composeTestRule.onNode(hasContentDescription("Close") and hasClickAction())
    .performSemanticsAction(SemanticsActions.OnClick)

// tapOutside is DismissAction.Ignore, or dismissLabel is null: the backdrop has no action and is not a screen reader stop.
composeTestRule.onAllNodes(hasClickAction()).assertCountEquals(0)
```

**Notes:** Like the Material 3 `ModalBottomSheet` scrim, read after the modal content. The modal
exposes no semantics until its enter animation finishes, then the content and the backdrop appear
together, so VoiceOver keeps its focus while the modal slides in and then moves to the first element
of the content instead of the backdrop. Tests that query the backdrop or the content must let the
enter animation finish first. The backdrop covers the screen behind, so TalkBack cannot swipe into
it while the modal is open. VoiceOver reaches the backdrop after the content, so on iOS dismissal
mainly relies on the escape gesture. When the modal leaves, TalkBack and VoiceOver focus returns to
the element that had it when the modal opened, with no code in the app. On iOS that element is found
again by its exact frame. Focus only returns when the modal closes back to the entry it was opened
from, at the same stack position, so a modal that navigates elsewhere leaves focus to the new screen.
A screen behind the modal that carries a `paneTitle` can make TalkBack override that return. See AD-196.

---

### [BC-195] On Apple platforms an edge swipe that cannot move the screen still goes back

**Type:** Behavioural

**Grep:** `NavigationRender(`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// iOS: the top entry is a modal, or a screen that arrived with SlideUpBottom.
// A swipe from the left edge did nothing, because the interactive edge swipe never starts there.
NavigationRender()
```

**After:**
```kotlin
// iOS: the same swipe, released past the commit point, goes back through the top entry's
// dismissal, or through an enabled InterceptBack on it. Nothing moves while the finger drags.
NavigationRender()
```

**Notes:** This matches the iOS system edge swipe, which Compose Multiplatform turns on whenever a
`navigationevent` back handler is enabled, so an app that drops its own handlers in favour of
`InterceptBack` keeps the edge swipe it had. It uses the same distance and speed as the swipe that
moves the screen, and it respects `dismissal`, so a `Dismissal.Blocking` modal stays open. It
applies to Apple targets only. Android back and the web are unchanged. A screen with
`backGestureEnabled = false` gets no edge swipe at all, as before. See AD-198. Replaced by BC-196.

---

### [BC-196] Platform back on iOS, the web and desktop goes through navigationevent

**Type:** Behavioural

**Grep:** `NavigationRender(`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// iOS, web, desktop: NavigationRender registered no platform back handler.
// Escape did nothing, and the iOS system edge swipe only worked if the app enabled its own
// navigationevent handler, which then went back without consulting dismissal.
NavigationRender()
```

**After:**
```kotlin
// NavigationRender registers a navigationevent back handler, as it already did on Android
// through PredictiveBackHandler. The iOS system edge swipe moves the screen with the finger,
// and Escape goes back. Both follow InterceptBack and then the top entry's dismissal.
NavigationRender()
```

**Notes:** Compose Multiplatform delivers the iOS system edge swipe and Escape (iOS hardware
keyboards, the web, desktop) through `navigationevent`. `NavigationRender` now listens to them
whenever it can go back or an `InterceptBack` is enabled, with Compose's own thresholds for
completing the swipe. An edge swipe or Escape on a modal, or on a screen that arrived vertically,
goes back through `dismissal` without moving anything, so a `Dismissal.Blocking` entry stays put.
This replaces the edge swipe request from BC-195. An app `NavigationBackHandler` composed inside a
screen still takes precedence, as on Android, but Reaktiv's swipes do not see it, so move it to
`InterceptBack` (AD-198). Pass `handlePlatformBack = false` to keep handling platform back yourself.
The browser back button is unchanged and still arrives through history.

---

## Additions

<!-- Append AD-NN entries below, incrementing from the last AD ID in this section -->

### [AD-01] Public suspend methods on Logic + selectLogic<>() call pattern

**Type:** Replaces-deprecated

**Grep:** `selectLogic<`
**File glob:** `**/*.kt`

**Replaces:** `override suspend fun invoke(action: T)` dispatching into Logic via action

**Example:**
```kotlin
// Define public methods on the Logic class
class OrderLogic(val storeAccessor: StoreAccessor) : ModuleLogic() {

    suspend fun submitOrder(orderId: String) {
        val result = api.submit(orderId)
        storeAccessor.dispatch(OrderAction.OrderSubmitted(result))
    }

    suspend fun cancelOrder(orderId: String) {
        storeAccessor.dispatch(OrderAction.Cancelled(orderId))
    }
}

// Call from another Logic class
class CheckoutLogic(val storeAccessor: StoreAccessor) : ModuleLogic() {
    suspend fun checkout(orderId: String) {
        val orderLogic = storeAccessor.selectLogic<OrderLogic>()
        orderLogic.submitOrder(orderId)
    }
}

// Call from application code — must be inside a coroutine scope
storeAccessor.launch {
    val orderLogic = storeAccessor.selectLogic<OrderLogic>()
    orderLogic.submitOrder("order-123")
}
```

**Notes:** `selectLogic<L>()` is a suspend function and must be called inside a coroutine
scope (e.g. `storeAccessor.launch { }`, another `suspend fun`, or a Compose
`LaunchedEffect`). The Logic instance is the canonical location for all business logic and
side effects — keep reducers as pure state transformations. See BC-01 and BC-02 for the
removal of the old `invoke()` pattern.

---

### [AD-02] StoreAccessor.getRegisteredModules() for Swift/Obj-C interop

**Type:** Addition

**Grep:** `getRegisteredModules`
**File glob:** `**/*.kt`

**Example:**
```kotlin
// Kotlin — prefer the reified overload instead
val navModule = storeAccessor.getModule<NavigationModule>()
```

```swift
// Swift — KClass cannot be constructed from Swift, use getRegisteredModules() instead
let navModule = store.getRegisteredModules()
    .first { $0 is NavigationModule } as? NavigationModule
```

**Notes:** The recommended primary approach for Swift interop is to expose module instances
as typed properties on your SDK class and pass them directly to `ReaktivState` /
`ReaktivLogic` property wrappers. `getRegisteredModules()` is a fallback for cases where a
direct reference is not available. From Kotlin, always prefer `getModule<M>()` or
`getModule(moduleClass: KClass<M>)`.

---

### [AD-03] Nested `intercept {}` blocks now chain guards (outer-first)

**Type:** Addition

**Grep:** `intercept(`
**File glob:** `**/*.kt`

**Example:**
```kotlin
// Three-level chain: startup -> auth -> premium.
// Guards run outermost-first. Navigation proceeds only when every guard returns Allow.
// The first non-Allow result stops evaluation; inner guards are never called.
createNavigationModule {
    rootGraph {
        entry(startScreen)
        screens(startScreen, loginScreen)
        intercept(
            guard = { store ->
                if (store.selectState<AppState>().value.startupReady) GuardResult.Allow
                else GuardResult.Reject
            }
        ) {
            intercept(
                guard = { store ->
                    if (store.selectState<AuthState>().value.isAuthenticated) GuardResult.Allow
                    else GuardResult.RedirectTo(loginScreen)
                }
            ) {
                // Free workspace — auth only
                graph("workspace") {
                    entry(homeScreen)
                    screens(homeScreen)
                }

                // Premium workspace — auth + premium check (independent chain)
                intercept(
                    guard = { store ->
                        if (store.selectState<AuthState>().value.hasPremium) GuardResult.Allow
                        else GuardResult.RedirectTo(upgradeScreen)
                    }
                ) {
                    graph("premium") {
                        entry(premiumHome)
                        screens(premiumHome)
                    }
                }
            }
        }
    }
}
```

**Notes:** Previously, nesting two `intercept {}` blocks caused the outer guard to silently
overwrite the inner one — only the outermost guard ever ran. Now guards are chained in
declaration order (outermost first) at any nesting depth. Each wrapped graph accumulates
only the guards that apply to it, so side-by-side `intercept {}` blocks at the same level
are fully independent. The change is backwards-compatible: single-level intercepts behave
identically to before.

The chain is built in two places:
- **`NavigationGraphBuilder.intercept()`** — uses `prependOuter` when stamping a guard onto
  a graph that already carries an inner guard, preserving the full accumulated chain.
- **`NavigationModule.collectGraphs()`** — uses `prependOuter` when propagating a parent
  graph's guard down to nested child graphs.

---

### [AD-04] currentActionResource() composable for screen-defined toolbar actions

**Type:** Addition

**Grep:** `currentActionResource`
**File glob:** `**/*.kt`

**Example:**
```kotlin
// On your Screen, define the action resource
object EditScreen : Screen {
    override val route = "edit"
    override val actionResource: ActionResource = {
        IconButton(onClick = { /* save */ }) {
            Icon(Icons.Default.Check, contentDescription = "Save")
        }
    }

    @Composable
    override fun Content(params: Params) { ... }
}

// In your scaffold or top bar, consume it
@Composable
fun AppTopBar() {
    val actionResource = currentActionResource()
    TopAppBar(
        actions = {
            actionResource?.invoke()
        }
    )
}
```

**Notes:** `currentActionResource()` must be called inside a composable that is a descendant
of `NavigationRender`. It returns the `actionResource` of the currently visible screen, or
`null` if the screen does not define one. Screens that define no `actionResource` leave the
toolbar actions area empty. The value updates automatically whenever navigation changes.

---

### [AD-05] Deep link backstack synthesis anchors root graph entry

**Type:** Addition

**Grep:** `navigateDeepLink`
**File glob:** `**/*.kt`

**Example:**
```kotlin
// Given a module with a root graph (static or dynamic entry) and nested graphs:
createNavigationModule {
    rootGraph {
        entry(splashScreen)
        screens(splashScreen)
        graph("workspace") {
            entry(workspaceHome)
            screens(workspaceHome, workspaceDetail)
        }
    }
}

// Deep linking to a nested screen now synthesizes the full backstack:
// [splashScreen -> workspaceHome -> workspaceDetail]
store.navigation { navigateDeepLink("workspace/detail") }
```

**Notes:** `navigateDeepLink` now always places the root graph's entry screen at the bottom
of the synthesized backstack before adding intermediate graph entries and the target
destination. This ensures the user can always navigate back to the start of the application.

Dynamic `entry { route = { ... } }` lambdas are evaluated during synthesis, so graphs with
async entry conditions (e.g. feature flags, auth checks) are supported. A root graph that
uses only a dynamic `entry` lambda (no static `startDestination`) requires a `loadingModal`
at the module level to provide the initial app state before synthesis runs.

---

### [AD-07] Unified start() DSL for graph entry configuration

**Type:** Replaces-deprecated

**Grep:** `start(`
**File glob:** `**/*.kt`

**Replaces:** `entry(screen)`, `entry { lambda }`, `startGraph()`, `startScreen()` — see BC-04

**Example:**
```kotlin
createNavigationModule {
    loadingModal(MyLoadingModal)
    rootGraph {
        // Static screen
        start(homeScreen)
        screens(homeScreen, loginScreen)

        graph("workspace") {
            // Static graph reference — forwards entry to the "dashboard" graph
            start("dashboard")
            graph("dashboard") {
                start(dashboardScreen)
                screens(dashboardScreen)
            }
        }

        graph("content") {
            // Dynamic — evaluated at navigation time; loadingModal shown if > 200ms
            start(route = { store ->
                val state = store.selectState<ContentState>().value
                if (state.ready) contentScreen else emptyScreen
            })
            screens(contentScreen, emptyScreen)
        }
    }
}
```

**Notes:** Three overloads replace the old API:
- `start(screen: Screen)` — static screen, replaces `entry(screen)` and `startScreen(screen)`
- `start(graphId: String)` — static graph reference, replaces `startGraph(graphId)`
- `start(route: suspend (StoreAccessor) -> NavigationNode, loadingThreshold: Duration = 200ms)` — dynamic, replaces `entry { }`

`start(graphId)` now correctly handles the case where the referenced graph itself uses a
dynamic `start { }` lambda. A `loadingModal` at the module level is required in that case
so there is a concrete screen to display while the entry condition is evaluated at startup.

---

### [AD-08] Dynamic graph entry lambdas run only on first entry, not on re-entry or synthesis

**Type:** Addition

**Grep:** `start(route =`
**File glob:** `**/*.kt`

**Example:**
```kotlin
graph(Route.Home) {
    start(route = { store ->
        // This lambda now runs ONCE — when the user first enters Home.
        // Navigating between screens inside Home, deep linking into Home,
        // or calling resumePendingNavigation() will NOT re-invoke it.
        val hasArtist = store.selectState<ArtistState>().first().currentArtist != null
        if (hasArtist) releasesScreen else artistOverviewScreen
    })
    screens(releasesScreen, artistOverviewScreen)
}
```

**Notes:** Previously, dynamic `start { route = { ... } }` lambdas on nested graphs were
re-invoked in three situations that should be no-ops:

- **Synthesis** (`resumePendingNavigation`, `navigateDeepLink`): if the graph was already in
  the backstack, the lambda ran again — causing loading screens to reappear and side effects
  (network calls, state waits) to repeat.
- **Re-navigation to the graph route**: calling `navigateTo("home")` while already inside
  the home graph re-invoked the lambda instead of being a no-op.

Both are now fixed. The lambda is invoked only when the backstack contains no entries
belonging to the target graph (first visit). Subsequent navigations within the graph, or
synthesis passes that encounter an already-visited graph, reuse the existing backstack entry.

---

### [AD-09] intercept guard is a gateway — evaluated once per zone entry, not per navigation

**Type:** Addition

**Grep:** `intercept(`
**File glob:** `**/*.kt`

**Example:**
```kotlin
intercept(guard = { store ->
    if (store.selectState<AuthState>().value.isLoggedIn) GuardResult.Allow
    else GuardResult.PendAndRedirectTo(Route.Login)
}) {
    graph(Route.Home) { ... }
    graph(Route.Settings) { ... }
}
```

**Notes:** The `intercept` guard now runs **once** when the user first enters the protected
zone (any graph or screen covered by the `intercept` block). Subsequent navigations between
screens and graphs within the same zone skip the guard entirely — treating it as a gateway
rather than a per-navigation validator.

The guard re-arms in two ways:
- The user navigates **out** of the zone (backstack no longer contains any zone entries),
  then navigates back in — guard runs again.
- `store.reset()` is called — all module states are cleared including the navigation
  backstack, so the zone is considered unvisited.

**Contract for state-change scenarios (e.g. logout):** If auth state changes while the user
is still physically inside the protected zone, the application must navigate the user out
of the zone to force the guard to re-evaluate on next entry:

```kotlin
// On logout: navigate out of the zone so the guard re-arms
store.dispatch(AuthAction.Logout)
store.navigation {
    clearBackStack()
    navigateTo(Route.Login)
}
// Next navigateTo(Route.Home) will run the guard again
```

---

### [AD-10] Deep link alias patterns support path parameter extraction and full URL patterns

**Type:** Addition

**Grep:** `alias(`
**File glob:** `**/*.kt`

**Example:**
```kotlin
deepLinkAliases {
    alias(
        pattern = "{scheme}://{host}/invitations/team/confirm/{token}",
        targetRoute = "workspace/invite/{token}"
    ) { params ->
        Params.of("token" to (params["token"] as? String ?: ""))
    }
}

store.navigateDeepLink("https://staging.example.com/invitations/team/confirm/eyJhbGci...")
```

**Notes:** Previously, alias pattern matching used exact string equality — patterns containing
`{param}` placeholders would never match an incoming URL. Patterns are now compiled to regex
using the same `createRouteRegex` / `extractRouteParameterNames` utilities that power
`RouteResolver`'s parameterized route matching.

Path parameters captured from the pattern (e.g. `{scheme}`, `{host}`, `{token}`) are
extracted and merged with any query parameters before being passed to `paramsMapping`.
Query parameters take precedence when the same key appears in both.

Existing exact-string patterns (no placeholders) continue to work without changes.

---

### [AD-06] Entry chain resolution for dynamic entry lambdas returning NavigationPath

**Type:** Addition

**Grep:** `entry(route =`
**File glob:** `**/*.kt`

**Example:**
```kotlin
// A dynamic entry that delegates to another graph's entry
createNavigationModule {
    rootGraph {
        entry(homeScreen)
        screens(homeScreen)
        graph("workspace") {
            // Returns a NavigationPath — system follows the chain
            entry(route = { _ -> NavigationPath("projects") })
            screens(workspaceScreen)
            graph("projects") {
                entry(route = { _ -> projectHomeScreen })
                screens(projectHomeScreen, projectDetail)
            }
        }
    }
}

// Navigating to "workspace" resolves the full chain and lands on projectHomeScreen
store.navigation { navigateTo("workspace") }
```

**Notes:** Previously, navigating to a graph whose dynamic `entry` lambda returned a
`NavigationPath` pointing to another graph would stop at that path without evaluating the
target graph's own entry. The system now follows the chain — evaluating each graph's dynamic
entry in turn — until it reaches a concrete `Navigatable`. Cycle detection prevents infinite
loops if graphs accidentally reference each other.

---

### [AD-12] `Modal.tapOutsideClick` replaces `dismissable` + `tapOutsideToDismiss`

**Type:** Replaces-deprecated

**Grep:** `tapOutsideClick`
**File glob:** `**/*.kt`

**Replaces:** `Modal.dismissable` and `Modal.tapOutsideToDismiss` — see BC-05

**Example:**
```kotlin
// Dismiss on tap-outside
object InfoModal : Modal {
    override val tapOutsideClick: (suspend StoreAccessor.() -> Unit) = { navigateBack() }
}

// No tap-outside dismiss (default)
object MandatoryModal : Modal {
    // tapOutsideClick is null by default — nothing happens on outside tap
}

// Custom behaviour on tap-outside
object UnsavedChangesModal : Modal {
    override val tapOutsideClick: (suspend StoreAccessor.() -> Unit) = {
        navigation { navigateTo(DiscardWarningModal) }
    }
}
```

**Notes:** `navigateBack()` now always works for all modals (user back gesture, programmatic
code). The only exception is `LoadingModal` — back is blocked while async guard evaluation
is in progress to prevent state corruption. The tap-capturing layer is always present
regardless of `shouldDimBackground`, so `tapOutsideClick` fires even on non-dimmed modals.

---

### [AD-13] `resumePendingNavigation()` chainable inside `navigation { }` DSL

**Type:** Addition

**Grep:** `resumePendingNavigation`
**File glob:** `**/*.kt`

**Example:**
```kotlin
// Equivalent to old store.resumePendingNavigation()
store.navigation {
    clearBackStack()
    resumePendingNavigation()
}

// Resume but keep existing backstack as base
store.navigation {
    navigateTo("home")
    resumePendingNavigation()
}

// Post-login: dismiss modal then resume
store.navigation {
    navigateBack()
    clearBackStack()
    resumePendingNavigation()
}
```

**Notes:** `resumePendingNavigation()` is now a `NavigationOperation.ResumePending` step
that expands inline at execution time using the simulated backstack at that point in the
chain. It synthesizes the pending route's full path hierarchy on top of whatever the
simulated stack contains — order of preceding operations (e.g. `clearBackStack()`) directly
determines the final stack shape. No-op when `NavigationState.pendingNavigation` is null.

---

### [AD-14] All navigation DSL operations now preserved when navigateTo targets a dynamic graph

**Type:** Addition

**Grep:** `navigateTo.*workspace\|clearBackStack.*navigateTo\|navigateTo.*resumePending`
**File glob:** `**/*.kt`

**Example:**
```kotlin
store.navigation {
    clearBackStack()
    navigateTo(Route.Home) {
        param("ref", SubscriptionReferenceType.Signup.name)
    }
    resumePendingNavigation()
}
```

**Notes:** Previously, when a `navigation { }` block targeted a dynamic graph (one whose
`start` is an async lambda), only the resolved `navigateTo` step was executed — all
surrounding operations (`clearBackStack`, `navigateBack`, `popUpTo`,
`resumePendingNavigation`, secondary `navigateTo`) were silently dropped.

The root cause was that the dynamic-graph resolution path constructed a brand-new
`NavigationBuilder` containing only the resolved Navigate step instead of preserving the
original operation sequence. The fix rebuilds the full sequence around the resolved step:
operations before the primary Navigate are copied verbatim, the graph navigation is
replaced with its resolved screen, and all operations after are appended unchanged.

Any combination of DSL operations may now appear before or after a `navigateTo(dynamicGraph)`
call in the same block.

---

### [AD-15] `resumePendingNavigation()` no longer injects root graph entry into non-empty backStack

**Type:** Addition

**Grep:** `resumePendingNavigation`
**File glob:** `**/*.kt`

**Example:**
```kotlin
store.navigation {
    clearBackStack()
    navigateTo(Route.Workspace)
    resumePendingNavigation()
}
```

**Notes:** Previously, `resumePendingNavigation()` always added the root graph's resolved
start entry at the bottom of the synthesized backStack, even when the backStack already
contained entries. This caused the root start screen (e.g. a splash or loading screen) to
be re-injected after the user had intentionally navigated past it.

The root entry is now only synthesized when `simulatedBackStack` is empty at the point
`resumePendingNavigation()` executes. If the backStack already has entries — whether from a
preceding `navigateTo`, a `popUpTo` that kept some history, or entries from before the block
— those serve as the anchor and the root start is not added.

`navigateDeepLink` is unaffected: it always clears the backStack first, so synthesis starts
from empty and the root entry is still anchored at the bottom as documented in AD-05.

---

### [AD-11] Modals and screens registered directly inside intercept { } are now guarded

**Type:** Addition

**Grep:** `intercept.*modals\|modals.*intercept`
**File glob:** `**/*.kt`

**Example:**
```kotlin
createNavigationModule {
    rootGraph {
        start(startScreen)
        screens(startScreen, loginScreen)
        intercept(
            guard = { store ->
                if (store.selectState<AuthState>().value.isLoggedIn) GuardResult.Allow
                else GuardResult.PendAndRedirectTo(loginScreen)
            }
        ) {
            // Modals placed here (not inside a named graph) are now guarded
            modals(InvitationModal)
            graph("workspace") {
                start(homeScreen)
                screens(homeScreen)
            }
        }
    }
}
```

**Notes:** Previously, navigatables (modals, screens) registered directly inside an
`intercept { }` block — rather than inside a named nested `graph { }` block — were promoted
to the parent graph without retaining their intercept context. Navigation to those routes
would succeed without evaluating the guard. This is fixed via a new `navigatableIntercepts`
carrier on `NavigationGraph` that associates directly-nested navigatables with their guard
and is consumed during precomputation to register the correct `interceptedRoutes` entry.
No API change is required — existing `intercept { modals(...) }` usage now behaves correctly.

---

### [BC-07] Remove NavigationAction.RemoveLoadingModals

**Type:** Breaking

**Grep:** `RemoveLoadingModals`
**File glob:** `**/*.kt`

**Before:**
```kotlin
storeAccessor.dispatchAndAwait(NavigationAction.RemoveLoadingModals)
```

**After:**
```kotlin
storeAccessor.dispatchAndAwait(NavigationAction.SetEvaluating(false))
```

**Notes:** Loading modals are no longer pushed to the navigation backstack during guard/entry
evaluation. The evaluation overlay is now controlled by `NavigationState.isEvaluatingNavigation`.
Direct dispatch of `RemoveLoadingModals` is no longer needed. See AD-16 for the new API.

---

### [AD-16] NavigationState.isEvaluatingNavigation and NavigationAction.SetEvaluating

**Type:** Addition

**Grep:** `isEvaluatingNavigation`
**File glob:** `**/*.kt`

**Example:**
```kotlin
val state by selectState<NavigationState>().collectAsState()
if (state.isEvaluatingNavigation) {
    // guard or entry-definition is being evaluated; loading overlay is visible
}
```

**Notes:** The evaluation overlay (loading modal shown during guard/entry-definition evaluation)
is now a pure boolean flag rather than a backstack entry. This eliminates the flash of the
previous screen when navigating through a guarded route. `NavigationRender` renders the
`LoadingModal` directly as a `zIndex(9001f)` overlay when `isEvaluatingNavigation` is `true`.
See BC-07 for the removed `RemoveLoadingModals` action.

---
### [BC-08] navigateBack() is a no-op while isEvaluatingNavigation is true

**Type:** Behavioural

**Grep:** `navigateBack`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// navigateBack() during guard/entry evaluation dispatched Back and could
// corrupt the backstack that the in-flight evaluation was about to commit against
store.navigateBack()
```

**After:**
```kotlin
// Same call, now silently ignored while NavigationState.isEvaluatingNavigation
// is true. No code change needed unless you relied on back landing mid-evaluation.
store.navigateBack()
```

**Notes:** `navigateBack()` bypasses the navigation mutex by design. Previously only a
`LoadingModal` backstack entry blocked it, but since the evaluation overlay became a boolean
(see AD-16), that check no longer covered evaluation. The new gate closes the window where a
Back dispatched during async guard evaluation interleaved with the pending forward navigation.

---

### [BC-09] Toolchain modernised: Kotlin 2.4.10, Gradle 9.6.1, AGP 9.3.0, Compose Multiplatform 1.12.0

**Type:** Behavioural

**Grep:** `io.github.syrou:reaktiv`
**File glob:** `**/build.gradle.kts`

**Before:**
```kotlin
// Consumers on Kotlin 2.2.x / Compose Multiplatform 1.8.x
```

**After:**
```kotlin
// Consumers should upgrade to Kotlin 2.4+ and Compose Multiplatform 1.12+,
// Android Gradle Plugin 9.1+ and compileSdk 37.
// Native/wasm klibs produced by Kotlin 2.4.10 are not consumable by older compilers.
```

**Notes:** Library artifacts are now built with Kotlin 2.4.10 and Compose Multiplatform 1.12.0.
Compose Multiplatform 1.12.0 resolves androidx-compose 1.12.0, which requires Android Gradle
Plugin 9.1.0 or higher and `compileSdk = 37`, so Android consumers must raise both.
JVM/Android consumers on slightly older Kotlin generally keep working (metadata n+1 rule), but
KMP native/wasm consumers must be on a compiler able to read 2.4 klibs. kotlinx dependency
floors: coroutines 1.11.0, serialization 1.11.0, kotlinx-datetime 0.8.0.

---

### [BC-10] macosX64 target removed from reaktiv-compose, reaktiv-navigation, reaktiv-devtools

**Type:** Breaking

**Grep:** `macosX64`
**File glob:** `**/build.gradle.kts`

**Before:**
```kotlin
kotlin {
    macosX64()
    sourceSets.commonMain.dependencies {
        implementation("io.github.syrou:reaktiv-navigation:<version>")
    }
}
```

**After:**
```kotlin
kotlin {
    // macosX64 no longer supported by Compose-dependent Reaktiv modules;
    // Apple Silicon (macosArm64) remains supported.
    macosArm64()
}
```

**Notes:** Compose Multiplatform 1.11 no longer publishes macosX64 artifacts, so the
Compose-dependent modules had to drop the target. reaktiv-core and reaktiv-introspection
still publish macosX64. The reaktiv-devtools server no longer ships an Intel-mac executable.

---
### [BC-11] NavigationAnimations.AnimatedEntry is now internal

**Type:** Breaking

**Grep:** `NavigationAnimations.AnimatedEntry`
**File glob:** `**/*.kt`

**Before:**
```kotlin
NavigationAnimations.AnimatedEntry(entry, type, decision, w, h) { content() }
```

**After:**
```kotlin
NavigationRender()
```

**Notes:** AnimatedEntry was accidental public surface: a low-level rendering detail consumed
only by the library's own layer renderers. Apps should render through NavigationRender. If you
were composing entries manually, open an issue describing the use case.

---
### [AD-17] Interactive iOS-style edge-swipe back gesture in NavigationRender

**Type:** Addition

**Grep:** `NavigationRender`
**File glob:** `**/*.kt`

**Example:**
```kotlin
StoreProvider(store) {
    NavigationRender()
}
```

**Notes:** NavigationRender now recognises a left-edge (RTL: right-edge) horizontal drag on
content screens and scrubs an interactive pop: the current screen follows the finger while the
previous backstack entry renders underneath with a parallax reveal. Release past 30% progress
or with a fast fling commits the back navigation (exactly one Back action); otherwise the
gesture cancels and the screen settles back with its state intact. The scrub transforms are
derived by reversing the push: popExitTransition/popEnterTransition win when set, otherwise
the enter/exit transitions are played backwards, and transitionless screens fall back to the
IOSSlideIn/IOSSlideOut pair. The gesture arms only when the stack can pop, no modal is on top,
no evaluation/bootstrap is in flight and the revealed entry would not restore a modal context.

Horizontally scrollable content coordinates with the back gesture through nested scrolling,
using the same rule as the vertical dismiss: while the content is scrolled to its start, a
backward drag's unconsumed leftover hands off to the back scrub from anywhere over the
content; content scrolled forward consumes the drag normally and never pops until it returns
to its start.

The preview works across layout-graph boundaries (e.g. popping from a sub graph with its own
chrome back to a parent-graph screen): shared layout chrome renders once and stays static,
while each screen scrubs wrapped in its own unique chrome, mirroring the strategy the timed
renderer uses. Caveat: for cross-hierarchy pairs the screens compose into dedicated preview
slots, so a cancelled gesture recomposes the top screen fresh; same-hierarchy pairs keep
composition state through arm, cancel and commit.

The gesture is platform-scoped with no configuration knob: active on Apple and desktop
targets. On Android it follows the system navigation mode, detected via
WindowInsets.systemGestures: under gesture navigation the OS owns the edges and the system
predictive back gesture (AD-21) provides the interactive pop, so the in-app recognizer stays
off; under 2- or 3-button navigation the edges are free and the in-app edge swipe activates,
giving button-navigation users an interactive pop they otherwise never get. Conflict
arbitration follows Compose's deepest-child-wins pointer model: screen content (pagers,
carousels, sliders) consumes drags before the navigation gesture, and the navigation gesture
consumes before app chrome such as drawers. At the stack root the gesture never arms, so a
ModalNavigationDrawer receives edge drags there untouched. Apps that want Material-style
drawer-everywhere priority on gesture platforms flip it with their existing drawer:

```kotlin
val navState by composeState<NavigationState>()
ModalNavigationDrawer(
    gesturesEnabled = drawerState.isOpen || !navState.canGoBack,
    ...
)
```

Per-screen opt-out remains `backGestureEnabled = false` (AD-18).

The gesture also respects the presentation axis: screens whose pop motion is vertical
(SlideUpBottom/SlideOutBottom/StackPush/StackPop via popExitTransition or enterTransition)
never arm the horizontal edge swipe; they dismiss with the vertical swipe instead (AD-19),
matching iOS where the interactive pop applies only to horizontal pushes and vertically
presented screens dismiss downward. Custom transitions classify as neutral (edge swipe arms
with the IOS fallback pair); override backGestureEnabled/swipeToDismiss for vertical Custom
transitions.

---

### [AD-18] Navigatable.backGestureEnabled

**Type:** Addition

**Grep:** `backGestureEnabled`
**File glob:** `**/*.kt`

**Example:**
```kotlin
object MapScreen : Screen {
    override val route = "map"
    override val backGestureEnabled = false

    @Composable
    override fun Content(params: Params) { MapView() }
}
```

**Notes:** Defaults to true. Set to false on screens whose content owns horizontal drags
(maps, carousels) or that must not be interactively popped (login). Disables only the
interactive scrub; Android system back still works through the commit-only path. See AD-17.

---

### [AD-19] Navigatable.swipeToDismiss

**Type:** Addition

**Grep:** `swipeToDismiss`
**File glob:** `**/*.kt`

**Example:**
```kotlin
object FilterSheet : Screen {
    override val route = "filters"
    override val enterTransition = NavTransition.SlideUpBottom
    override val exitTransition = NavTransition.SlideOutBottom
    override val swipeToDismiss = true

    @Composable
    override fun Content(params: Params) { FilterContent() }
}
```

**Notes:** Available on both Screens and Modals. Defaults follow iOS conventions: Modals are
swipe-dismissable by default (like UIKit sheets with isModalInPresentation = false), Screens
default to false (like full-screen pushes), and LoadingModal is never dismissable. Override
per navigatable to change. A downward drag scrubs the navigatable through its exit transition
(fallback SlideOutBottom) while the underlying screen animates forward beneath it, iOS
card-stack style: popEnterTransition wins when set, otherwise the underlying screen's own
exit transition plays backwards, otherwise it recedes back from 94% to full scale as the
sheet departs. The modal dimmer follows the drag. Commit dispatches through the dismiss
funnel (see AD-20).
Scrollable content inside a dismissable screen or modal coordinates with the gesture through
nested scrolling, matching iOS sheet behaviour and Material's ModalBottomSheet: while the
content is scrolled to the top, further downward drag hands off to the dismiss scrub; pulling
back up reduces the scrub to zero before scrolling resumes; mid-content drags scroll normally
and never trigger dismissal.
A downward drag starting in the top 32dp of the screen always dismisses, regardless of what
the content underneath does with drags: the vertical analogue of the horizontal edge-swipe
zone. This guarantees dismissability even when a component owns at-top downward drags in a
way nested scrolling cannot observe, such as `PullToRefreshBox`, without any per-screen
wiring. Taps and horizontal drags in the zone pass through untouched; content pulls below
the zone still refresh.
On platforms where the in-app edge swipe is active (Apple, desktop, Android button
navigation), the horizontal back pan also arms from anywhere on the screen when no child
claims the drag, matching modern iOS full-surface interactive pop: scrollables and other
drag consumers always win, the edge zone still steals over horizontal scrollables, and
mid-position horizontal scrollables hand off to the back scrub when they reach their start.

---

### [AD-20] Navigatable.onDismissRequest unified dismiss funnel

**Type:** Replaces-deprecated

**Grep:** `onDismissRequest`
**File glob:** `**/*.kt`

**Replaces:** `Modal.tapOutsideClick` (removed, see BC-29)

**Example:**
```kotlin
object EditorSheet : Screen {
    override val route = "editor"
    override val swipeToDismiss = true
    override val onDismissRequest: (suspend StoreAccessor.() -> Unit) = {
        val state = selectState<EditorState>().first()
        if (!state.hasUnsavedChanges) navigateBack()
    }

    @Composable
    override fun Content(params: Params) { Editor() }
}
```

**Notes:** One optional handler invoked by every dismiss input: edge-swipe commit, swipe-down
commit, Android system back and (for modals) tap-outside. When null, gestures and system back
default to navigateBack() and tap-outside does nothing. If the handler declines (navigation
state unchanged), the scrubbed screen animates back into place. The deprecated tapOutsideClick
it replaced has since been removed (see BC-29).

---

### [AD-21] Automatic platform back handling and NavigationRender(handlePlatformBack)

**Type:** Addition

**Grep:** `handlePlatformBack`
**File glob:** `**/*.kt`

**Example:**
```kotlin
NavigationRender(handlePlatformBack = false)
```

**Notes:** On Android, NavigationRender now installs a PredictiveBackHandler that drives the
same interactive transition controller as the edge-swipe gesture: on Android 14+ the system
predictive-back gesture scrubs the pop preview, and on older devices or 3-button navigation
the flow completes commit-only with a normal animated pop. Remove app-level BackHandler blocks
that called navigateBack(), or pass handlePlatformBack = false to keep them. Adding the
defaulted parameter is source-compatible but binary-breaking (acceptable pre-1.0). Apple and
desktop targets are no-ops (the edge swipe is the mechanism there).

---

### [BC-12] ReaktivDebug mode and category helpers removed

**Type:** Breaking

**Grep:** `ReaktivDebug.(developmentMode|productionMode|enableOnly|compose|state|action|debug)`
**File glob:** `**/*.kt`

**Before:**
```kotlin
ReaktivDebug.developmentMode()
ReaktivDebug.enableOnly("NAV", "STATE")
ReaktivDebug.debug("CUSTOM", "message")
```

**After:**
```kotlin
ReaktivDebug.enable()
ReaktivDebug.general("message")
```

**Notes:** The category-filtering mechanism is gone; `enable()`/`disable()` is the only toggle
and no longer prints a confirmation line. Remaining loggers: `nav`, `store`, `general`,
`trace`, `warn`, `error`.

---

### [BC-13] Compose select() delegate removed

**Type:** Breaking

**Grep:** `select<`
**File glob:** `**/*.kt`

**Before:**
```kotlin
val count by select<TodoState, Int> { state -> state.items.size }
```

**After:**
```kotlin
val state by composeState<TodoState>()
val count = state.items.size
```

**Notes:** `StoreSelect.kt` was removed entirely. `composeState` is the single state
observation API for Compose.

---

### [BC-14] onActiveValueChange removed

**Type:** Breaking

**Grep:** `onActiveValueChange`
**File glob:** `**/*.kt`

**Before:**
```kotlin
onActiveValueChange<NavigationState, String>(
    selector = { it.currentEntry.path }
) { route -> analytics.trackScreenView(route) }
```

**After:**
```kotlin
val state by composeState<NavigationState>()
LaunchedEffect(state.currentEntry.path) {
    analytics.trackScreenView(state.currentEntry.path)
}
```

---

### [BC-15] Preview overloads composeState(initialValue)/selectState(initialValue) removed

**Type:** Breaking

**Grep:** `composeState\(initialValue|selectState\(initialValue|composeState\([^)]|selectState\([^)]`
**File glob:** `**/*.kt`

**Before:**
```kotlin
val state by composeState<CounterState>(initialValue = CounterState(count = 42))
```

**After:**
```kotlin
val state by composeState<CounterState>()
```

**Notes:** For previews, wrap the preview content in a `StoreProvider` with a store built
from the module's real initial state instead of passing a detached initial value.

---

### [BC-16] Deprecated entry()/startScreen()/startGraph() removed

**Type:** Deprecation-removal

**Grep:** `entry\(|startScreen\(|startGraph\(`
**File glob:** `**/*.kt`

**Before:**
```kotlin
graph("home") {
    startScreen(HomeScreen)
    graph("news") {
        startGraph("feed")
    }
    entry(SplashScreen)
    entry(route = { storeAccessor -> resolveStart(storeAccessor) })
}
```

**After:**
```kotlin
graph("home") {
    start(HomeScreen)
    graph("news") {
        start("feed")
    }
    start(SplashScreen)
    start(route = { storeAccessor -> resolveStart(storeAccessor) })
}
```

**Notes:** Completes the deprecation from BC-04; `start()` (AD-07) is the single entry-point
DSL. All overloads map one-to-one.

---

### [BC-17] Modal.tapOutsideClick removed

**Type:** Deprecation-removal

**Grep:** `tapOutsideClick`
**File glob:** `**/*.kt`

**Before:**
```kotlin
object MyModal : Modal {
    override val tapOutsideClick: (suspend StoreAccessor.() -> Unit) = { navigateBack() }
}
```

**After:**
```kotlin
object MyModal : Modal {
    override val onDismissRequest: (suspend StoreAccessor.() -> Unit) = { navigateBack() }
}
```

**Notes:** `onDismissRequest` (AD-20) unifies tap-outside, swipe-to-dismiss and system back
into one dismiss funnel. Tap-outside now only triggers `onDismissRequest`.

---

### [BC-18] DevToolsLogic.exportSessionJson/exportCrashSessionJson removed

**Type:** Breaking

**Grep:** `exportSessionJson|exportCrashSessionJson`
**File glob:** `**/*.kt`

**Before:**
```kotlin
val json = devToolsLogic.exportSessionJson()
val crashJson = devToolsLogic.exportCrashSessionJson(throwable)
```

**After:**
```kotlin
val json = introspectionLogic.exportSessionJson()
val crashJson = introspectionLogic.exportCrashSessionJson(throwable)
```

**Notes:** Session export belongs to introspection; the devtools copies were unused
duplicates of the `IntrospectionLogic` methods backed by the same shared `SessionCapture`.

---

### [AD-22] Shared core utilities: currentTimeMillis() and reaktivJson()

**Type:** Addition

**Grep:** `currentTimeMillis\(\)|reaktivJson\(`
**File glob:** `**/*.kt`

**Example:**
```kotlin
import io.github.syrou.reaktiv.core.util.currentTimeMillis
import io.github.syrou.reaktiv.core.util.reaktivJson

val timestamp = currentTimeMillis()
val json = reaktivJson(store.serializersModule)
val exportJson = reaktivJson(encodeDefaults = true)
```

**Notes:** `currentTimeMillis()` replaces scattered `Clock.System.now().toEpochMilliseconds()`
call sites and hides the `ExperimentalTime` opt-in. `reaktivJson()` is the single factory for
`Json` instances across all Reaktiv modules (`ignoreUnknownKeys = true` always; optional
`serializersModule`, `encodeDefaults`, `prettyPrint`).

---

### [BC-19] LogicTracer.pendingCallCount() removed; notifications are no-ops with zero observers

**Type:** Breaking | Behavioural

**Grep:** `pendingCallCount`
**File glob:** `**/*.kt`

**Before:**
```kotlin
assertEquals(0, LogicTracer.pendingCallCount())
```

**After:**
```kotlin
// No replacement needed: the tracer no longer tracks in-flight calls at all,
// so there is nothing to leak. Assert on observerCount() or captured events instead.
```

**Notes:** The tracer's observer registry is now thread-safe (copy-on-write) and all
notify methods bail out immediately when no observer is registered: `notifyMethodStart`
returns an empty call ID and allocates nothing. `LogicMethodCompleted`/`LogicMethodFailed`
gained a `timestampMs` field. The tracer no longer prints to stdout.

---

### [AD-23] LogicTracer.active fast-path flag

**Type:** Addition

**Grep:** `LogicTracer.active`
**File glob:** `**/*.kt`

**Example:**
```kotlin
if (LogicTracer.active) {
    expensiveDiagnostics()
}
```

**Notes:** True while at least one observer is registered. Compiler-injected tracing code
checks this before stringifying method parameters and results, so traced methods cost
almost nothing in production builds where no devtools/introspection observer is attached.
See BC-19.

---

### [BC-20] Tracing event types unified across core, introspection, and devtools

**Type:** Breaking

**Grep:** `CapturedLogicStart|CapturedLogicComplete|CapturedLogicFailed|toCaptured|fromCaptured|ActionStateEvent`
**File glob:** `**/*.kt`

**Before:**
```kotlin
val captured = event.toCaptured(clientId)
sessionCapture.captureLogicStarted(captured)
val message = DevToolsMessage.LogicMethodStarted.fromCaptured(captured)
```

**After:**
```kotlin
sessionCapture.captureLogicStarted(event)
val message = DevToolsMessage.LogicMethodStarted(clientId, event)
```

**Notes:** The core tracing events (`LogicMethodStart`/`LogicMethodCompleted`/`LogicMethodFailed`)
are now `@Serializable` and are the single canonical event shapes. Introspection's
`CapturedLogic*` mirror types, `EventConverters`, and the devtools UI `ActionStateEvent`
were deleted. `SessionData`/`SessionHistory` embed the core types; `SessionExport` format
version is now `"3.0"` (v2 exports do not import). DevTools wire messages wrap
`(clientId, event)`; `SessionHistorySync` carries a `SessionHistory`;
`StateSync.orchestrated` was removed. `IntrospectionLogicObserver` no longer takes a
clientId parameter.

---

### [BC-21] SessionCapture is asynchronous; export API consolidated

**Type:** Breaking | Behavioural

**Grep:** `exportSessionWithCrash|captureCrashFromLogicFailure|captureCrashFromThrowable|captureInitialState|getSessionHistory\(\)|exportSession\(\)`
**File glob:** `**/*.kt`

**Before:**
```kotlin
capture.captureCrashFromThrowable(throwable)
val json = capture.exportSessionWithCrash(crashInfo)
val history = capture.getSessionHistory()
```

**After:**
```kotlin
capture.reportCrash(throwable)
val json = capture.exportSession(crashInfo)
val history = capture.getSessionHistory()
```

**Notes:** Capture calls now enqueue records; a background worker performs JSON encoding
and batched storage writes off the dispatch path. `exportSession(crash)`,
`getSessionHistory()`, `clear()`, `stop()`, and `exportCrashSession(throwable)` are now
suspend and flush or drain pending records first; use `flush()` in tests before asserting
on side channels. `captureInitialState` takes the state map instead of pre-encoded JSON.
`captureCrashFromLogicFailure` (which dropped the stack trace) and
`captureCrashFromThrowable` were replaced by `reportCrash`; the traced-failure path now
preserves the full stack trace. `IntrospectionLogic` export methods and
`IntrospectionLogic.cleanup()`/`DevToolsLogic.cleanup()` are suspend accordingly.

---

### [BC-22] CrashModule removed; install CrashHandler directly

**Type:** Breaking

**Grep:** `CrashModule|CrashLogic|CrashState|CrashAction`
**File glob:** `**/*.kt`

**Before:**
```kotlin
val store = createStore {
    module(IntrospectionModule(config, sessionCapture, platformContext))
    module(CrashModule(platformContext, sessionCapture))
}
```

**After:**
```kotlin
val store = createStore {
    module(IntrospectionModule(config, sessionCapture, platformContext))
}
CrashHandler(platformContext, sessionCapture).install()
```

**Notes:** The module existed only to flip an `isInstalled` boolean nothing read.

---

### [BC-23] DevTools action streaming consumes the SessionCapture nexus

**Type:** Behavioural

**Grep:** `DevToolsMiddleware`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// DevToolsMiddleware independently serialized state per action when PUBLISHER
```

**After:**
```kotlin
// The middleware collects SessionCapture.actions and forwards them; state is
// serialized exactly once by the capture worker. IntrospectionModule (or another
// starter of the shared SessionCapture) is required for action streaming.
```

**Notes:** `DevToolsMessage.CrashReport` now carries the canonical `CrashInfo` envelope
and is emitted by collecting `SessionCapture.crashes`; the hand-rolled crash export in
`DevToolsLogicObserver` was removed.

---

### [AD-24] SessionCapture crash/event nexus

**Type:** Addition

**Grep:** `reportCrash|capture\.actions|capture\.crashes|captureDispatchedAction`
**File glob:** `**/*.kt`

**Example:**
```kotlin
val capture = SessionCapture()
capture.start("client", "MyApp", "Android")

capture.reportCrash(throwable)

scope.launch {
    capture.crashes.collect { crash -> uploadCrash(crash) }
}
scope.launch {
    capture.actions.collect { event -> forwardToTooling(event) }
}
```

**Notes:** `SessionCapture` is the single nexus for tooling signals: middleware enqueues
actions via `captureDispatchedAction(action, state)`, observers enqueue traced logic
events, and every crash source funnels through `reportCrash`, fanning out to storage,
`crashes` subscribers (devtools socket), and session exports. See BC-21/BC-23.

---

### [AD-25] Canonical serializable tracing events

**Type:** Addition

**Grep:** `LogicMethodStart\(|LogicMethodCompleted\(|LogicMethodFailed\(|toCrashInfo`
**File glob:** `**/*.kt`

**Example:**
```kotlin
val crashInfo = failedEvent.toCrashInfo()
val sync = DevToolsMessage.SessionHistorySync(clientId, capture.getSessionHistory())
```

**Notes:** Core tracing events are `@Serializable`, carry `timestampMs`, and flow
unconverted from the compiler-injected call site through session storage, the devtools
wire protocol, and the WASM UI. `LogicMethodFailed.toCrashInfo()` builds the canonical
crash envelope with the full stack trace. See BC-20.

---

### [BC-24] NavigationAction.SetCurrentTitle and NavigationState.currentTitle removed

**Type:** Breaking

**Grep:** `SetCurrentTitle|currentTitle`
**File glob:** `**/*.kt`

**Before:**
```kotlin
Text(navigationState.currentTitle ?: "Home")
```

**After:**
```kotlin
Text(currentTitle() ?: "Home")
```

**Notes:** The dispatch round-trip that copied the resolved title into state is gone.
Titles are read directly from the navigatable bound to the current entry; see AD-26.
`currentActionResource()` no longer requires being under `NavigationRender` (the backing
CompositionLocal was removed), only under `StoreProvider`.

---

### [AD-26] NavigationEntry.navigatable direct access and title/action accessors

**Type:** Addition | Replaces-deprecated

**Grep:** `entry\.navigatable|currentNavigatable\(\)|currentTitle\(\)`
**File glob:** `**/*.kt`

**Replaces:** the `SetCurrentTitle` action + `NavigationState.currentTitle` round-trip (see BC-24)
and the `resolveNavigatable(entry)` lookups (see BC-25)

**Example:**
```kotlin
val title = navigationState.currentEntry.titleResource?.invoke()
val action = navigationState.currentEntry.actionResource
val navigatable = navigationState.currentEntry.navigatable

@Composable
fun TitleBar() {
    Text(currentTitle() ?: "Home")
    currentActionResource()?.invoke()
}
```

**Notes:** `NavigationEntry` holds a non-null direct reference to its `Navigatable`; titles
and action resources are read straight off the entry with no resolution step and no
null-handling. `currentNavigatable()`, `currentTitle()`, and `currentActionResource()` are
composables usable anywhere under `StoreProvider`. Screens and modals are never serialized;
see BC-25 for how entries persist.

---

### [BC-25] NavigationEntry is a runtime type; resolveNavigatable removed

**Type:** Breaking

**Grep:** `resolveNavigatable|NavigationEntry\(|NavigationEntry\.serializer`
**File glob:** `**/*.kt`

**Before:**
```kotlin
val navigatable = navModule.resolveNavigatable(entry) ?: return
val entry = NavigationEntry(path = path, params = params, stackPosition = 0)
```

**After:**
```kotlin
val navigatable = entry.navigatable
val entry = screen.toNavigationEntry(path = path, params = params)
```

**Notes:** `NavigationEntry` is no longer `@Serializable` itself and its constructor requires
the non-null `navigatable` as the first parameter (prefer `Navigatable.toNavigationEntry`).
`navigatableRoute` is now derived from the navigatable. Persistence uses
`NavigationEntrySerializer`, registered contextually by `NavigationModule` via
`CustomTypeRegistrar`: it stores `(path, params, stackPosition)` and rehydrates the
navigatable from the route registry on restore, falling back to `notFoundScreen` for paths
that no longer exist (a `SerializationException` is thrown when there is no fallback).
Serializing entries outside the store requires a `Json` built with the store's
`serializersModule`. `NavigationModule.resolveNavigatable` and
`StoreAccessor.resolveNavigatable` were removed.

---

### [BC-26] Screens beneath vertically dismissible screens stay composed

**Type:** Behavioural

**Grep:** `swipeToDismiss`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// Navigating from HostScreen to a SlideUpBottom sheet disposed HostScreen:
// its DisposableEffect onDispose fired, LaunchedEffects were cancelled.
```

**After:**
```kotlin
// HostScreen stays composed beneath the sheet: effects keep running, state is
// preserved, and the dismiss gesture reveals it with zero composition cost.
```

**Notes:** Applies whenever the current content-layer entry arms the vertical swipe
dismiss (same predicate as the gesture). Matches modal semantics and iOS sheet
behaviour, where the presenting screen stays alive beneath the sheet. The premounted
hierarchy is hidden from accessibility/semantics while at rest and shielded from
pointer input, so it cannot be interacted with until revealed. Screens relying on
`DisposableEffect` disposal when a sheet opens must move that logic to navigation
callbacks instead. `currentTitle()`, `currentActionResource()` and
`currentNavigatable()` are now scoped: inside a rendered entry's subtree they resolve
to that entry, and during a committed dismiss/back gesture they resolve to the target
entry as soon as the finger lifts, so shared toolbars update immediately instead of
after the settle animation.

The content layer renders every entry through a single hosting slot keyed by
`stableKey`, so the screen beneath a sheet keeps one continuous composition from the
sheet's enter transition, through the premount, to the dismiss commit: its effects run
once when it first appears and are not re-triggered by the sheet's lifecycle, and its
state survives gesture cancels and commits. Push/pop navigation is unaffected:
returning to a popped-back screen still recomposes it and re-runs its effects.

---

### [BC-27] Navigations queue instead of being dropped

**Type:** Behavioural

**Grep:** `NavigationOutcome.Dropped`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// navigate {} returned NavigationOutcome.Dropped when another navigation was in
// flight (e.g. during slow guard evaluation): the user's tap silently did nothing.
```

**After:**
```kotlin
// navigate {} suspends until the in-flight navigation completes, then executes.
// NavigationOutcome.Dropped is no longer returned.
```

**Notes:** Navigations are serialized in arrival order. Re-entrant navigations issued
from inside an in-flight navigation (a guard or entry lambda navigating) execute
inline as before. Code branching on `NavigationOutcome.Dropped` is now dead and can
be removed.

---

### [BC-28] Navigation stack math unified; popUpTo fallback resets the back stack

**Type:** Behavioural

**Grep:** `popUpTo\(.*fallback`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// popUpTo with an unmatched route and a fallback dispatched a plain Navigate:
// the fallback destination was appended on top of the existing back stack.
```

**After:**
```kotlin
// The fallback now clears the back stack and navigates: the resulting stack is
// exactly [fallback destination], matching the documented intent.
```

**Notes:** The reducer and the navigation builder's execution simulation now share one
set of pure stack-transition functions, so their semantics can no longer diverge. Two
latent divergences were fixed in the process: the fallback behaviour above, and `back()`
inside a `navigation { }` block now models modal-context restoration identically to the
reducer, so multi-step blocks that go back over a modal compute subsequent steps against
the correct stack.

---

### [AD-27] Dismiss zone with default indicator

**Type:** Addition

**Grep:** `showsDismissIndicator`
**File glob:** `**/*.kt`

**Example:**
```kotlin
object FullBleedSheet : Screen {
    override val route = "full-bleed"
    override val enterTransition = NavTransition.SlideUpBottom
    override val exitTransition = NavTransition.SlideOutBottom

    override val showsDismissIndicator: Boolean = false
}
```

**Notes:** Vertically dismissible screens reserve a dismiss zone at the top of the
screen's own content area: a 28dp slot with a default grabber pill
(`testTag("reaktiv-dismiss-indicator")`) that takes real layout space and shifts the
screen content down. The slot renders below any graph layout chrome (toolbars from
`layout { }` graphs); on screens without layout chrome it sits at the absolute top,
padded by `WindowInsets.statusBars` so it never collides with system bars or the
Android notification shade. A downward drag starting in the slot always dismisses,
regardless of what the content does with drags (works over `PullToRefreshBox` and any
other consuming content, with no per-screen wiring); the zone is derived from the
pill's measured position, so it is exact in any hierarchy. Anything below the slot
belongs to the content. The slot lives inside the entry's subtree, so it follows the
sheet during gesture scrubs. Opt out per navigatable with
`showsDismissIndicator = false`; a 32dp invisible band below the status bar inset then
remains as the dismiss zone fallback.

---

### [BC-29] Modal.tapOutsideClick removed

**Type:** Deprecation-removal

**Grep:** `tapOutsideClick`
**File glob:** `**/*.kt`

**Before:**
```kotlin
object FilterModal : Modal {
    override val route = "filters"
    override val tapOutsideClick: (suspend StoreAccessor.() -> Unit) = {
        navigateBack()
    }
}
```

**After:**
```kotlin
object FilterModal : Modal {
    override val route = "filters"
    override val onDismissRequest: (suspend StoreAccessor.() -> Unit) = {
        navigateBack()
    }
}
```

**Notes:** Pure rename for the tap-outside case: a null handler still does nothing on
outside tap, matching the old default. One semantic difference: onDismissRequest is
declared on Navigatable and is the unified dismiss funnel, so a custom handler now also
fires for edge-swipe commits, swipe-down commits and Android system back, not only
tap-outside. A handler that must react differently per input should inspect its own
state rather than assume the tap-outside origin. Replacement API documented in AD-20.

---
### [BC-30] Pop transition resolution unified across timed and gesture paths

**Type:** Behavioural

**Grep:** `popEnterTransition|popExitTransition`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// Three sites resolved pop transitions with three different conventions, so a
// button back, a predictive back and an edge swipe over the same pair of
// screens could animate differently. Modal also defaulted the pop transitions
// to None (non-null), silently disabling declared enter/exit animations for
// overlay modals.
```

**After:**
```kotlin
// One shared resolver defines the semantics everywhere. A screen declares how
// the screen underneath it behaves:
// - popExitTransition belongs to the ARRIVING screen and drives how the screen
//   it covers exits on a forward push
// - popEnterTransition belongs to the POPPED screen and drives how the screen
//   it reveals enters on a pop
// - fallback: the pop plays the opposite transition in reverse, so the popped
//   screen reverses its enterTransition and the revealed screen reverses its
//   exitTransition, then the same-side transition mirrored
// - explicit NavTransition.None disables that animation on timed paths, while
//   gestures fall back to their kind default because a finger always needs
//   something to drag
object DetailScreen : Screen {
    override val route = "detail"
    override val enterTransition = NavTransition.SlideInRight
    // how the screen under detail exits when detail is pushed on top
    override val popExitTransition = NavTransition.SlideOutLeft
    // how the screen under detail enters when detail is popped off
    override val popEnterTransition = NavTransition.Fade
}
```

**Notes:** A screen declares how the screen underneath it behaves, in both
directions. Button back, system back, predictive back and edge-swipe gestures
resolve transitions through the same functions, so they can no longer diverge.
AnimationDecision gained enterReversed and exitReversed fields. Modal
popEnterTransition/popExitTransition defaults changed from None to null, so
overlay modals now animate with their declared enter/exit transitions. Forward
navigation consults the arriving screen's popExitTransition for the covered
screen's exit. Apps that placed popEnterTransition on the screen being returned
to must move it to the screen being popped, and popExitTransition moves from the
popped screen to the screen being pushed.

---
### [BC-31] invokeOnRemoval fires after the screen is visually gone

**Type:** Behavioural

**Grep:** `invokeOnRemoval`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// Removal handlers ran the instant the backstack state changed, while the
// exit animation still had the removed screen composed on the UI side.
// Cleanup that tore down state the screen was rendering could glitch the
// exit animation.
```

**After:**
```kotlin
// Removal handlers (and the entry's lifecycle scope cancellation) are
// deferred by the entry's resolved pop exit duration, the same value the
// renderer animates with via the unified pop transition resolution (BC-30).
// Screens with no pop transition keep the previous immediate behaviour.
lifecycle.invokeOnRemoval { reason ->
    // now runs after the exit animation completes
}
```

**Notes:** RESET-reason handlers still run immediately during store reset, since
no animation plays there. Gesture-committed backs already have the screen
off-screen at dispatch, so handlers run slightly after the visual removal, never
before. Tests using virtual time pass unchanged; tests asserting a handler ran
synchronously after dispatch for a screen with a pop transition must advance the
scheduler past the transition duration.

---
### [BC-32] Navigation lifecycle is action-driven

**Type:** Behavioural

**Grep:** `onLifecycleCreated|invokeOnRemoval`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// Lifecycle callbacks fired from an observer collecting the NavigationState
// flow: ANY backstack change, including externally applied state (DevTools
// listener sync, persistence restore), triggered onLifecycleCreated and
// invokeOnRemoval side effects.
```

**After:**
```kotlin
// Lifecycle is invoked by the navigation module's dispatch middleware, only
// when a NavigationAction is reduced. The logic diffs the reduced backstack
// against its own lifecycle bookkeeping, so the mechanism is idempotent and
// self-healing. Externally applied states (applyExternalStates) and
// Store.loadState() persistence restores no longer fire lifecycle hooks.
// To initialize lifecycles for a restored backstack explicitly:
storeAccessor.selectLogic<NavigationLogic>().adoptCurrentBackstack()
```

**Notes:** Side effects belong to the action pipeline in MVLI; state-flow
collectors should be render-pure. This makes session replication and DevTools
listener sync structurally incapable of triggering screen side effects. Store
reset semantics are unchanged (RESET-reason handlers still run via
beforeReset). See AD-28 for the adoption API.

---

### [AD-28] NavigationLogic.adoptCurrentBackstack

**Type:** Addition

**Grep:** `adoptCurrentBackstack`
**File glob:** `**/*.kt`

**Example:**
```kotlin
store.loadState()
store.selectLogic<NavigationLogic>().adoptCurrentBackstack()
```

**Notes:** Initializes lifecycles (onLifecycleCreated and removal handler
registration) for every entry in the current backstack that does not already
have one. Needed after restoring persisted navigation state, since restores
bypass the action pipeline and therefore no longer fire creation hooks
(see BC-32). Idempotent: entries with live lifecycles are untouched.

---
### [AD-29] Session quality: metadata, redaction, consent, full-session retention

**Type:** Addition

**Grep:** `ClientMetadata|StateRedactor|droppedRecords|suggestFileName`
**File glob:** `**/*.kt`

**Example:**
```kotlin
val config = IntrospectionConfig(
    platform = "Android 15",
    autoStart = false,
    clientMetadata = ClientMetadata(appVersion = "1.4.2", osVersion = "15"),
    redactor = StateRedactor { moduleName, state -> state }
)
```

**Notes:** SessionExport is now format 3.1 (3.0 files still decode): ExportedClientInfo
carries ClientMetadata and SessionExport carries droppedRecords. SessionCapture
retention caps are optional and default unbounded;
the enqueue channel is unlimited with a 50k high-water valve that drops new records
and counts them, so droppedRecords is zero in every healthy session. The redactor
runs on the capture worker against both the initial snapshot and every per-action
delta. autoStart=false plus IntrospectionLogic.startCapture()/stopCapture() enable
consent-gated production capture. Export file names follow
reaktiv_{crash|session}_{client}_{appVersion}_{timestamp}.json via
SessionCapture.suggestFileName.

---

### [BC-33] IntrospectionModule replaced by createToolingModule

**Type:** Breaking

**Grep:** `IntrospectionModule|IntrospectionLogic|IntrospectionAction|IntrospectionState`
**File glob:** `**/*.kt`

**Before:**
```kotlin
val sessionCapture = SessionCapture()
val store = createStore {
    module(IntrospectionModule(introspectionConfig, sessionCapture, platformContext))
}
CrashHandler(platformContext, sessionCapture).install()
```

**After:**
```kotlin
val store = createStore {
    module(createToolingModule(introspectionConfig, platformContext))
}
```

**Notes:** ToolingModule owns its SessionCapture internally (reach it via
selectLogic<ToolingLogic>().getSessionCapture()) and installs the platform
CrashHandler automatically (opt out with installCrashHandler = false). Export
methods and startCapture/stopCapture live on ToolingLogic. See AD-30/AD-31.

---

### [BC-34] Device-side DevToolsModule replaced by DevToolsService

**Type:** Breaking

**Grep:** `DevToolsModule|DevToolsMiddleware|DevToolsAction|DevToolsState|DevToolsLogic`
**File glob:** `**/*.kt`

**Before:**
```kotlin
module(DevToolsModule(DevToolsConfig(introspectionConfig, serverUrl), scope, sessionCapture))
dispatch(DevToolsAction.Connect("ws://host:8080/ws"))
```

**After:**
```kotlin
module(createToolingModule(introspectionConfig, platformContext) {
    install(DevToolsService(DevToolsConfig(serverUrl = "ws://host:8080/ws", autoConnect = false)))
})
dispatch(DevToolsCommands.connect(role = ClientRole.PUBLISHER))
```

**Notes:** DevToolsConfig no longer wraps IntrospectionConfig (identity comes from
the tooling module) and gains autoConnect. Connection status surfaces in
ToolingState.services under "devtools" instead of DevToolsState. Runtime control is
typed: DevToolsCommands.connect/disconnect/reconnect/follow/unfollow build
ToolingAction.ServiceCommand carrying the DevToolsCommand enum. Programmatic use:
storeAccessor.toolingService("devtools") as DevToolsService.

---

### [AD-30] createToolingModule DSL

**Type:** Replaces-deprecated

**Grep:** `createToolingModule`
**File glob:** `**/*.kt`

**Replaces:** hand-wired IntrospectionModule + DevToolsModule sharing a SessionCapture

**Example:**
```kotlin
val store = createStore {
    module(createToolingModule(config, platformContext) {
        install(DevToolsService(DevToolsConfig(serverUrl = "ws://host:8080/ws")))
    })
}
```

**Notes:** One module owns the capture nexus, the capture middleware, service
lifecycle (started by ToolingLogic, stopped in beforeReset), and
ToolingState(isCapturing, services) for status UI. The nullable-module source-set
seam (fun toolingModule(context): Module<*, *>?) keeps production classpaths free
of tooling code.

---

### [AD-31] ToolingService contract with enum commands

**Type:** Addition

**Grep:** `ToolingService|ToolingCommand|ServiceCommand`
**File glob:** `**/*.kt`

**Example:**
```kotlin
enum class MyCommand : ToolingCommand { PING }

class MyService : ToolingService {
    override val name = "my-service"
    override suspend fun start(context: ToolingServiceContext) { context.setStatus(ServiceStatus(ServiceState.RUNNING)) }
    override suspend fun stop() {}
    override suspend fun onCommand(command: ToolingCommand, args: Map<String, String>) {}
}
```

**Notes:** Services may contribute middleware (outer, may block; the capture
middleware is innermost and always proceeds, so blocked actions are never captured
and projections never enter capture). Debug menus control services with plain
dispatch of ToolingAction.ServiceCommand(service, command: ToolingCommand, args);
commands are typed per-service enums implementing the ToolingCommand marker.

---
### [AD-32] Multi-device session replication (follower mode)

**Type:** Addition

**Grep:** `DevToolsCommands.follow|activeScrub|KeyframedReconstructor`
**File glob:** `**/*.kt`

**Example:**
```kotlin
dispatch(DevToolsCommands.follow())
dispatch(DevToolsCommands.unfollow())
```

**Notes:** A follower is a LISTENER-role device: local dispatch blocked (tooling
commands still pass), incoming StateSync projected via applyExternalStates, and
gesture scrubs mirrored through NavigationState.activeScrub (see AD-36). Exit
restores a clean state via store
reset. The wasm UI seeds newly attached ghost followers at the current timeline
position (bootstrapping flags patched via NavigationStatePatch), and its timeline
playback drives all subscribers. Publisher wire traffic conflates same-module
deltas in a 75ms window (the capture file keeps every record); ghost scrubbing uses
KeyframedReconstructor (keyframe every 500 actions) so seeking large sessions is
O(interval) instead of O(n). Large session histories sync in slices via
DevToolsMessage.SessionHistoryChunk (SessionHistory.chunked, 250 actions per chunk;
small sessions keep the single SessionHistorySync frame).

---

### [AD-34] StoreDSL.module accepts star-projected modules

**Type:** Addition

**Grep:** `Module<\*, \*>`
**File glob:** `**/*.kt`

**Example:**
```kotlin
fun toolingModule(context: Context): Module<*, *>? = ...

val store = createStore {
    toolingModule(context)?.let { module(it) }
}
```

**Notes:** Enables the variant source-set seam pattern where production source
sets return null and debug source sets return a real module: the erased overload
registers state serialization from the module's runtime state class, identical to
the reified path. See docs/tooling-attachment-android.md and
docs/tooling-attachment-ios.md.

---
### [AD-35] Field-level state deltas (export v3.2)

**Type:** Addition

**Grep:** `DeltaKind|mergeCapturedDeltas`
**File glob:** `**/*.kt`

**Example:**
```kotlin
val action: CapturedAction = ...
if (action.deltaKind == DeltaKind.FIELDS) {
    merged = mergeFieldJson(shadowJson, action.stateDeltaJson)
}
```

**Notes:** CapturedAction.stateDeltaJson now carries only the changed top-level
fields (plus the type discriminator) when deltaKind is FIELDS; the first capture
per module, class changes, and keyframes stay FULL. Capture encodes states with
encodeDefaults=true so a field reverting to its default is still expressed.
StateReconstructor gains an action-aware applyDelta that merges FIELDS into the
module entry; followers keep a JSON shadow per module, merge deltas, and decode
the merged object before applyExternalStates. Conflation merges pending deltas
(never drops: a delta chain is stateful) via mergeCapturedDeltas. The server only
synthesizes legacy per-module StateSync for FULL events, so old listeners degrade
gracefully instead of corrupting. Export format is 3.2; 3.0/3.1 files decode with
deltaKind defaulting to FULL. This is the groundwork for moving gesture scrub
state into NavigationState.

---
### [AD-36] Gesture scrubs are navigation state

**Type:** Addition

**Grep:** `activeScrub|ScrubUpdate|ScrubEnd`
**File glob:** `**/*.kt`

**Example:**
```kotlin
val scrubbing = selectState<NavigationState>().value.activeScrub != null
```

**Notes:** NavigationState.activeScrub (ScrubState: kind, topKey, revealedKey,
progress) mirrors live gesture scrubs into state, updated by
NavigationAction.ScrubUpdate/ScrubEnd. The leader's own rendering stays
controller-direct at full frequency; the controller dispatches throttled scrub
actions (16ms or 1 percent progress) so state is the transport truth. Any other
navigation action clears activeScrub, so a committed gesture's Back and the scrub
clearing arrive as one ordered state change, and followers drive their controller
from an activeScrub collector with handoffs armed at scrub begin: the
hold-until-projection machinery is gone because a single channel cannot
desynchronize. Scrub actions skip lifecycle sync and, being tiny FIELDS deltas
(AD-35), cost roughly forty bytes each on the wire and in session files. The
never-released interaction telemetry channel (InteractionTracer/Projector, the
Interaction wire message, capture interaction events) was removed in its favor.

---
### [AD-37] Unified crash representation with crash location

**Type:** Addition

**Grep:** `CrashOrigin|afterActionIndex|crashes`
**File glob:** `**/*.kt`

**Example:**
```kotlin
val export: SessionExport = reaktivJson().decodeFromString(json)
export.crashes.forEach { crash ->
    println("${crash.origin} at ${crash.route} after action #${crash.afterActionIndex}")
    println("in ${crash.logicClass}.${crash.methodName}")
}
```

**Notes:** CrashInfo is now the single canonical crash representation and carries
where the crash happened: origin (LOGIC_METHOD, UNCAUGHT, MANUAL), logicClass and
methodName (correlated from the traced method start via callId), route (read from
the NavigationState shadow the capture worker already keeps for deltas), and
afterActionIndex (the exact timeline index, from the worker's processed-action
count). SessionCapture stores every reported crash in its own JSONL storage;
SessionExport gains crashes: List<CrashInfo> with crash kept as the last-crash
convenience. exportCrashSession marks UNCAUGHT; reportCrash(throwable) accepts an
origin. The wasm UI CrashEventInfo now wraps the full CrashInfo, the crash card
and detail panel show location and origin, and state-at-crash reconstruction uses
afterActionIndex exactly instead of guessing by timestamp. Export format stays
3.2; older files decode with MANUAL origin and no location.

---
### [AD-38] Guard observability through logic tracing

**Type:** Addition

**Grep:** `NavigationGuards`
**File glob:** `**/*.kt`

**Example:**
```kotlin
LogicTracer.addObserver(object : LogicObserver {
    override fun onMethodStart(event: LogicMethodStart) {
        if (event.logicClass == "NavigationGuards") {
            println("evaluating ${event.methodName} for ${event.params["target"]}")
        }
    }
    override fun onMethodCompleted(event: LogicMethodCompleted) {}
    override fun onMethodFailed(event: LogicMethodFailed) {}
})
```

**Notes:** Navigation guard evaluations (intercept outer chains, primary guards)
and dynamic entry selections are now reported through LogicTracer as synthetic
logic events with logicClass "NavigationGuards". Method names identify the
evaluation site: guard(zone), outerGuard[i](zone), entry(graph); params carry the
target route; the completion result carries the decision (Allow, Reject,
RedirectTo(route), PendAndRedirectTo(route)) or the resolved entry route; a
throwing guard reports a failure event. Because these ride the existing logic
trace stream, session capture, DevTools streaming, the wasm UI timeline and
crash correlation all show guard decisions with no protocol change. Zero cost
when no observer is registered. Guards skipped because the backstack is already
inside the intercept zone are not reported (nothing was evaluated).

---
### [AD-39] Performance lens over logic traces

**Type:** Addition

**Grep:** `aggregateLogicStats|MethodStats`
**File glob:** `**/*.kt`

**Example:**
```kotlin
val stats = aggregateLogicStats(
    started = history.logicStarted,
    completed = history.logicCompleted,
    failed = history.logicFailed
)
stats.forEach { println("${it.methodIdentifier}: ${it.calls} calls, avg ${it.avgMs}ms, max ${it.maxMs}ms") }
```

**Notes:** reaktiv-devtools commonMain gains aggregateLogicStats folding a
session's logic trace events into per-method MethodStats (calls, finished,
failures, total/avg/max duration, inFlight), attributed via callId and sorted by
total time. The wasm UI right panel gains a State/Performance tab switch; the
Performance tab renders the aggregation live with relative total-time bars,
failure highlighting and a guard badge for NavigationGuards rows (AD-38), so
guard cost shows up beside logic method cost with no extra wiring.

---
### [AD-40] reaktiv-test artifact

**Type:** Addition

**Grep:** `reaktivTest|ReaktivTestScope`
**File glob:** `**/*Test*.kt`

**Example:**
```kotlin
@Test
fun `login updates auth state`() = reaktivTest(AuthModule) {
    dispatch(AuthAction.Login)
    assertTrue(currentState<AuthState>().isAuthenticated)
    assertNotDispatched<AuthAction.Logout>()
}
```

**Notes:** New io.github.syrou:reaktiv-test artifact (commonTest dependency).
reaktivTest(vararg modules, timeout, configure) creates the store on a
StandardTestDispatcher bound to the runTest scheduler, installs an
action-recording middleware and runs the body in ReaktivTestScope: dispatch
settles all follow-up effects before returning, settle drains the scheduler,
advanceTimeBy tests time-gated behavior (thresholds, debounces), currentState
and awaitState read module state, assertDispatched/assertNotDispatched assert
on the recorded action stream (including actions dispatched by logic and
middleware), and store gives direct access for extension APIs like
store.navigation. The configure block accepts the full StoreDSL for
middlewares and persistence.

---
### [AD-41] Composable state read tracking (recomposition blast radius)

**Type:** Addition

**Grep:** `StateReadTracker|StateRead`
**File glob:** `**/*.kt`

**Example:**
```kotlin
StateReadTracker.addObserver { read ->
    println("${read.composable} observes ${read.stateClass}")
}
val registry: Set<StateRead> = StateReadTracker.snapshot()
```

**Notes:** The reaktiv-tracing compiler plugin now instruments calls to the
compose selectState and composeState entry points inside @Composable functions,
reporting (state class, composable function) pairs to the new core
StateReadTracker. The tracker dedupes into a registry that accrues from app
start regardless of observers, and addObserver replays the seen set so
late-attaching tooling misses nothing. The tooling module captures reads into
the session (export v3.3, SessionData.stateReads; 3.x files decode with an
empty list), DevTools streams new pairs live (StateReadReport message, server
relay), and the wasm UI joins them with field-level deltas (AD-35): selecting
an action shows which composables recompose from that module's change.
Requires the tracing gradle plugin (reaktivTracing buildTypes gating applies,
so release builds carry zero instrumentation). Attribution is per composable
function on JVM/Android compilations; the read registry is class-level today,
field-level joins are a future refinement.

---
### [AD-42] DevTools connection loss recovery

**Type:** Addition | Behavioural

**Grep:** `autoReconnect`
**File glob:** `**/*.kt`

**Example:**
```kotlin
DevToolsConfig(
    serverUrl = "ws://192.168.1.100:8080/ws",
    autoReconnect = true
)
```

**Notes:** Platform connections now transition to DISCONNECTED when the server
closes the socket (previously the state stayed CONNECTED on a dead link).
DevToolsService monitors the active connection: on loss, a LISTENER drops its
role and the store resets to a clean local state (same semantics as unfollow),
then the service retries the last server URL with exponential backoff (1s
doubling to 30s cap) until connected or explicitly disconnected. A PUBLISHER
re-requests its role on reconnect; a former follower reconnects UNASSIGNED and
must follow again deliberately. autoReconnect (default true) disables the retry
loop when false; manual disconnect never triggers retries.

---
### [AD-43] Thread and dispatcher visibility with congestion warnings

**Type:** Addition | Breaking (LogicTracer.notifyMethodStart is now suspend)

**Grep:** `currentThreadName|aggregateThreadStats|notifyMethodStart`
**File glob:** `**/*.kt`

**Before:**
```kotlin
val callId = LogicTracer.notifyMethodStart(logicClass, methodName, params)
```

**After:**
```kotlin
suspend fun traced() {
    val callId = LogicTracer.notifyMethodStart(logicClass, methodName, params)
}
```

**Notes:** LogicMethodStart gains thread (captured via the new expect/actual
currentThreadName) and dispatcher (read from
coroutineContext[ContinuationInterceptor], which required notifyMethodStart to
become suspend; traced methods are always suspend so compiler-injected call
sites are unaffected, but any direct caller must now be in suspend context).
MethodStats gains threads, dispatchers and maxConcurrent (peak overlapping
calls computed by interval sweep); new aggregateThreadStats returns per-thread
calls, busy time and peak overlap; isMainThread and CONGESTION_PEAK_THRESHOLD
(3) are shared helpers. The Performance tab shows a red warning banner when any
logic method runs on the main thread, when a method peaks at 3 or more
concurrent calls (congestion), or when a thread runs that many overlapping
calls (contention); a thread summary lists calls, busy time and peak per
thread, and method cards carry on/via chips for threads and dispatchers.
Durations are attributed to the starting thread of each call; suspension-point
thread hops within a call are not tracked.

---
### [AD-44] Dispatch pipeline latency in the performance lens

**Type:** Addition

**Grep:** `StoreDispatch|aggregateDispatchStats`
**File glob:** `**/*.kt`

**Example:**
```kotlin
val dispatch = aggregateDispatchStats(history.logicStarted, history.logicCompleted, history.logicFailed)
println("avg queue wait ${dispatch?.avgQueueWaitMs}ms, max depth ${dispatch?.maxQueueDepth}")
```

**Notes:** The store worker emits synthetic StoreDispatch trace events per
processed action when LogicTracer has observers: method name is the action
type, params carry queueWaitMs (enqueue to dequeue) and queueDepth, duration is
middleware plus reducer time, and the result records Processed or Blocked; a
throwing reducer or middleware reports a failure event with the exception. Zero
cost with no observer. aggregateDispatchStats folds these into processed count,
avg/max queue wait, max depth and total reducer time; the Performance tab shows
a Dispatch queue summary and raises the warning banner when queue wait peaks
past 100ms. StoreDispatch pairs are excluded from the event timeline (they
mirror action cards) and from the main-thread banner check. The Performance tab
also gains a tri-state warning filter: All shows everything, Warnings shows
only flagged methods, threads and dispatch congestion, Hide suppresses warning
styling and the banner entirely.

---
### [AD-45] State size watchdog

**Type:** Addition

**Grep:** `StateSizeTracker|ModuleSizeStats`
**File glob:** `**/*.kt`

**Example:**
```kotlin
val tracker = StateSizeTracker()
tracker.feedInitial(session.initialStateJson)
session.actions.forEach { tracker.feed(it) }
tracker.snapshot().filter { it.isSuspicious }.forEach {
    println("${it.shortName} grew ${it.growthPercent}% to ${it.currentBytes} bytes")
}
```

**Notes:** StateSizeTracker (devtools commonMain) folds the existing delta
stream into per-module encoded-state sizes: field deltas merge into a JSON
shadow, full deltas replace it, and each update tracks current, max, session
growth percent and a consecutive-growth streak. A module is flagged suspicious
when it has grown for 10 straight updates and is up at least 50 percent this
session, the classic append-only leak signature. The Performance tab shows a
State size summary (current, max, growth per module) and the warning banner
calls out suspicious modules. Computed entirely UI-side from data the timeline
already has, so live sessions, ghosts and crash files all get it with no
capture or protocol change; the warning filter applies.

---
### [AD-46] Main-thread stall watchdog

**Type:** Addition

**Grep:** `StallWatchdog|installStallWatchdog|MainThreadWatchdog`
**File glob:** `**/*.kt`

**Example:**
```kotlin
IntrospectionConfig(
    platform = "Android",
    installStallWatchdog = true,
    stallThresholdMs = 300
)
```

**Notes:** The tooling module now runs a debug-only heartbeat on
Dispatchers.Main (100ms tick) with a monitor on Dispatchers.Default. When the
main thread stops beating past stallThresholdMs (default 300ms) and then
recovers, the watchdog reports a synthetic MainThreadWatchdog.stall trace event
whose duration is the freeze length, so UI freezes land on the same timeline as
actions, logic and crashes, in session files and live streams. The Performance
banner shows "UI frozen N time(s), worst Xms". Platforms without a usable Main
dispatcher (server natives, plain JVM tests) are detected with a synchronous
probe and the watchdog disables itself instead of failing into the store's
crash handling. Events are emitted at recovery time; a freeze the app never
recovers from is captured by the crash path instead.

---
### [AD-47] Navigation assertions for the test kit

**Type:** Addition

**Grep:** `assertCurrentRoute|assertBackStack|evaluateGuard`
**File glob:** `**/*Test*.kt`

**Example:**
```kotlin
@Test
fun `login flow lands on home`() = reaktivTest(AuthModule, navigationModule) {
    store.navigation { navigateTo("workspace/home") }
    assertCurrentRoute("home")
    assertBackStack("start", "home")
    assertEquals(GuardResult.Allow, evaluateGuard(requireAuth))
}
```

**Notes:** New io.github.syrou:reaktiv-test-navigation artifact (commonTest
dependency) with ReaktivTestScope extensions: assertCurrentRoute and
assertCurrentPath check the active entry, assertBackStack compares the full
stack in order, awaitRoute suspends until navigation lands, and evaluateGuard
runs a NavigationGuard directly against the test store for unit testing guard
logic without navigating. Packaged as a companion artifact rather than inside
reaktiv-test because reaktiv-navigation only targets the Compose platforms
(jvm, android, apple) while reaktiv-test covers every core target including
linux, mingw and wasm.

---
### [AD-48] Sensitive-key redaction on by default

**Type:** Addition | Behavioural

**Grep:** `sensitiveKeyRedactor|redactSensitiveKeys|DEFAULT_SENSITIVE_KEYS`
**File glob:** `**/*.kt`

**Example:**
```kotlin
IntrospectionConfig(
    platform = "Android",
    redactSensitiveKeys = true,
    redactor = sensitiveKeyRedactor(keys = DEFAULT_SENSITIVE_KEYS + "otp")
)
```

**Notes:** Captured state (the initial snapshot and every delta, so also crash
session files and the live stream) now masks values whose key looks sensitive
(password, token, secret, apiKey, authorization, credential, cvv, cardNumber,
ssn and similar) with "[REDACTED]" by default. Keys match case-insensitively and
ignore _ and - separators, so userPassword, api_key and access-token all match,
and a matched key masks its whole value including nested objects and arrays. It is on
by default via IntrospectionConfig.redactSensitiveKeys = true. A custom redactor
still runs, composed on top of the built-in (built-in first, then custom), so
setting redactor no longer silently disables password masking. Set
redactSensitiveKeys = false to turn the built-in off. sensitiveKeyRedactor()
builds a StateRedactor from a custom key set or mask for reuse. Behavioural: apps
that previously captured these fields verbatim will now see them masked, which is
what makes adding crash capture safe to ship in a debug build.

---
### [AD-49] Auto-generated crash diagnosis in the export

**Type:** Addition

**Grep:** `CrashDiagnosis|buildCrashDiagnosis|\.diagnosis`
**File glob:** `**/*.kt`

**Example:**
```kotlin
val export = json.decodeFromString<SessionExport>(crashFileJson)
println(export.diagnosis?.text)
```

**Notes:** Exported sessions that contain a crash now carry a diagnosis field
(CrashDiagnosis) synthesized from data already captured: the failing logic method
with source file and line (correlated by callId), the route, the action index and
triggering action, the recent action sequence, the state field changes just before
the crash, and heuristic suspects (for example a field that became null right
before a null-related failure). CrashDiagnosis.text is a ready to read and copy
rendering. It is produced by buildCrashDiagnosis in SessionCapture at export time,
so it appears in crash files, manual exports and the live stream with no new
capture and no new privacy surface. SessionExportFormat.VERSION is bumped to 3.4
(additive, older files still parse). The DevTools crash detail view renders it as
a copyable Crash Diagnosis panel, populated on both ghost import and live crash
reports.

---
### [AD-50] reaktiv-devtools supports iOS

**Type:** Addition

**Grep:** `reaktiv-devtools`
**File glob:** `**/*.gradle.kts`

**Example:**
```kotlin
kotlin.sourceSets.getByName("iosMain") {
    dependencies {
        implementation("io.github.syrou:reaktiv-introspection:$reaktivVersion")
        implementation("io.github.syrou:reaktiv-devtools:$reaktivVersion")
    }
}
```

**Notes:** reaktiv-devtools now publishes iosArm64 and iosSimulatorArm64 artifacts, so
the debug-only tooling wiring in docs/tooling-attachment-ios.md resolves. The client
uses the Darwin engine on Apple targets. DevToolsConnection is no longer an
expect/actual class: the transport now lives in commonMain and only the ktor engine is
platform specific, so its public API is unchanged and no call sites need updating. The
DevTools server (DevToolsServer, ClientManager, LocalFileContent, and the server main
entry point) stays restricted to linuxX64, linuxArm64, macosArm64 and mingwX64 because
ktor-server-cio has no iOS artifacts. Connecting from iOS requires cleartext opt-in in
a debug Info.plist (NSAppTransportSecurity/NSAllowsLocalNetworking, plus
NSLocalNetworkUsageDescription for LAN addresses on a physical device), see the iOS
Info.plist requirements section in reaktiv-devtools/module.md.

---
### [AD-51] External control mode for replicated stores

**Type:** Addition

**Grep:** `beginExternalControl|markExternallyDriven|onExternalControlChanged|ExternalControlExempt`
**File glob:** `**/*.kt`

**Example:**
```kotlin
val ops = storeAccessor.asInternalOperations()
ops?.beginExternalControl()
ops?.applyExternalStates(states)
ops?.endExternalControl()

class MyLogic(private val storeAccessor: StoreAccessor) : ModuleLogic() {
    override suspend fun onExternalControlChanged(externallyDriven: Boolean) {
        if (externallyDriven) cancelStartupWork()
    }
}

sealed class MyToolingAction : ModuleAction(MyModule::class), ExternalControlExempt
```

**Notes:** A store under external control has its state authored by a remote publisher
through applyExternalStates, and every dispatched action that is not
ExternalControlExempt is dropped and reported as DispatchResult.Blocked. Use this when
replicating one store into another so the two do not both author state.

Store.isExternallyDriven reports the current mode. beginExternalControl and
endExternalControl notify every ModuleLogic through onExternalControlChanged, entering
before the gate engages and leaving after it disengages, so a hook can still dispatch.
Neither may be called from inside action processing: the hook dispatches and the dispatch
loop is a single consumer, so doing so deadlocks.

markExternallyDriven is the synchronous variant for logic constructors, where no hooks
need notifying because no logic can have in-flight work yet. ToolingService gains
startsExternallyDriven for this: a service returning true makes ToolingLogic gate the
store before any module can begin start-up work. Treat it as one-shot, since logic is
rebuilt on every store reset and a standing true re-gates a store that just recovered.

A store reset always returns the store to local control. Related: BC-35.

---

### [BC-35] Followers no longer evaluate local navigation guards

**Type:** Behavioural

**Grep:** `defaultRole = ClientRole.LISTENER|DevToolsCommands.follow`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// A LISTENER client ran its own bootstrap: entry selectors and intercept guards were
// evaluated locally before any publisher state arrived.
```

**After:**
```kotlin
// A LISTENER client evaluates no entry selectors and no guards. Its navigation state
// comes entirely from the publisher through state projection.
```

**Notes:** No source change is required. The behaviour changes in three ways.

Guards and entry selectors no longer run on a follower, so their side effects (session
initialisation, network calls) no longer happen there. Guards that were relied upon to
perform work rather than only to decide will not fire on a follower.

NavigationLogic.navigate returns NavigationOutcome.Dropped on a follower instead of
executing, so local navigation cannot fight the incoming projection.

A client configured with autoConnect and defaultRole = LISTENER gates its store during
construction, before start-up work begins, and then waits for a publisher indefinitely. It
renders the navigation loading placeholder until the first projection arrives and never
falls back to booting itself, because configuring the role declares the intent to follow. A
client that should boot normally and choose later must start UNASSIGNED and call follow when
it is ready. A slow or absent publisher is reported as a DEGRADED status and the wait
continues.

The wait ends by itself. A listener that connects before any publisher is linked to one as
soon as it registers, and the server then asks that publisher for a baseline, so no polling
or rescanning is involved on either side.

Cross-platform replication requires both ends to register the same navigatables.
NavigationState is polymorphic over Screen, Modal and NavigationGraph, so a follower whose
graph does not declare every type the publisher sends cannot decode the state sync. That
failure now surfaces as a DEGRADED tooling status reading "state sync rejected", rather
than leaving the follower on a loading screen with only a debug-level warning. Related:
AD-51.

---
### [AD-52] reaktiv-devtools JVM target and embeddable server

**Type:** Addition

**Grep:** `DevToolsServer.startEmbedded|RunningDevToolsServer`
**File glob:** `**/*.kt`

**Example:**
```kotlin
val server = DevToolsServer.startEmbedded(port = 0)
try {
    val url = "ws://127.0.0.1:${server.port}/ws"
} finally {
    server.stop()
}
```

**Notes:** reaktiv-devtools now publishes a JVM variant alongside the existing android, iOS,
native and wasmJs ones. jvmMain shares desktopMain, so both the websocket client (ktor CIO)
and the DevTools server are available on the JVM. This makes it possible to embed the server
in a JVM or desktop host instead of only running the native binary, and it is what lets an
end-to-end test drive a real server, a real publisher and a real listener in one process
together with reaktiv-navigation, which has no native desktop target.

startEmbedded returns without blocking, unlike start, and reports the bound port so a caller
can pass port 0 and let the OS choose. RunningDevToolsServer.stop shuts the engine down.
DevToolsServer is an object, so a host that starts several servers over its lifetime should
call resetState between them to drop stale client and publisher bookkeeping.

---
### [AD-53] IntrospectionConfig.installLogicTracing

**Type:** Addition

**Grep:** `installLogicTracing`
**File glob:** `**/*.kt`

**Example:**
```kotlin
val config = IntrospectionConfig(
    platform = "JVM",
    installLogicTracing = false
)
```

**Notes:** Defaults to true, which is the previous behaviour. Setting it false stops
ToolingLogic and DevToolsService registering their LogicTracer observers, so no logic
method events are captured or sent. Use it to cut telemetry volume when only state
replication or state capture is wanted.

It is also required when two stores run in the same process. LogicTracer is a global
object, so every store's observer sees every other store's dispatches and reports them
under its own client id. That crosstalk produces a message storm that can crowd out state
deltas on the wire. Running more than one instrumented store per process is not a supported
configuration, and this flag is the way to keep the extra instances quiet.

---
### [AD-54] Observers receive a full state baseline on attach

**Type:** Addition

**Grep:** `ListenerAttached`
**File glob:** `**/*.kt`

**Example:**
```kotlin
DevToolsMessage.ListenerAttached(
    listenerId = "devtools-ui",
    role = ClientRole.ORCHESTRATOR
)
```

**Notes:** ListenerAttached gains a role field defaulting to ClientRole.LISTENER, so existing
publishers keep their previous behaviour. The server now emits it for an attaching
ORCHESTRATOR as well as an attaching LISTENER, and the publisher answers according to the
role: a full StateSync for a listener, which replicates state, and a SessionHistorySync for
an orchestrator, which needs the captured initial state plus the action history.

This is what lets the devtools UI show the full application state rather than only the
modules appearing in deltas. The UI reconstructs through
StateReconstructor.reconstructAtIndex(initialStateJson, history, index), which produced a
partial picture whenever initialStateJson was still "{}". A UI attaching after the publisher
had already announced itself never received a baseline at all, because the history was sent
once at role assignment.

Two supporting behaviours: the publisher substitutes its current state when the capture has
not recorded an initial state yet, which happens when no non-tooling action has been
dispatched, and the UI adopts a full-tree StateSync as its baseline when it has none, which
covers publishers predating the role field.

---
### [AD-55] Per-module state projection with named failures

**Type:** Addition | Behavioural

**Grep:** `applyStateSync|cannot replicate`
**File glob:** `**/*.kt`

**Notes:** A follower now decodes an incoming full state tree one module at a time, applies
every module it can reconstruct, and reports the ones it cannot as a DEGRADED tooling status
naming the module and the underlying reason.

Previously the tree was decoded in a single call, so one undecodable module aborted every
other module with it and the follower ended up with no replicated state at all. The status
message is the actionable part: it carries the original error, which for navigation names the
exact route path that could not be resolved.

This matters most across applications. NavigationEntry does not serialise the screen class,
it serialises the route path and rehydrates by resolving that path against the follower's own
graph. So replicating navigation requires the follower to declare the same routes as the
publisher, including graph nesting such as "home/detail". Screens may be entirely different
classes on each platform, but a route the follower never declared cannot be reconstructed and
navigation will report as degraded while all other modules continue to replicate.

---
### [BC-36] Redaction preserves JSON shape

**Type:** Behavioural

**Grep:** `REDACTED_PLACEHOLDER|sensitiveKeyRedactor|redactSensitiveKeys`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// Any value under a sensitive key became the mask string:
// {"hasHyperwalletToken": "[REDACTED]"}   // was Boolean
// {"confirmPassword": "[REDACTED]"}       // was an object
```

**After:**
```kotlin
// Strings are masked, numbers are zeroed only where the key itself is sensitive,
// and booleans are left alone:
// {"hasHyperwalletToken": true}
// {"confirmPassword": {"value": "[REDACTED]", "valid": true, "attempts": 3}}
// {"ssn": 0}
```

**Notes:** Strings are masked wherever they appear under a sensitive key. Numbers are zeroed
only where the key naming them is itself sensitive, which covers a secret held numerically
such as an SSN or card number stored as a Long while leaving an ordinary number that merely
sits inside a secret's object intact. Booleans are never masked, since a Boolean is a flag
about a secret rather than the secret, and reporting the opposite of the truth misleads anyone
reading a capture and makes a replicated follower behave differently from its publisher.
Objects and arrays are recursed into rather than replaced.

Masking only strings also makes redaction type-safe by construction. Substituting a value of a
different JSON type is invisible in a tree viewer but breaks anything decoding the capture back
into typed state, which is how one sensitive key used to make a whole module impossible to
replicate.

The polymorphic class discriminator, "type" by default and configurable through
sensitiveKeyRedactor, is preserved at any depth including inside a subtree being masked, since
replacing it leaves a type name no serializer can resolve.

Known gap: an enum serialises as a string and is indistinguishable from one in the JSON tree,
so an enum under a sensitive key is masked and will not decode. Rename the field or supply a
custom StateRedactor when that applies.

The old behaviour changed the JSON type of whatever it masked. That is invisible in a tree
viewer but fatal to anything decoding captured state back into typed state, so a single
sensitive key anywhere in a module made that module impossible to replicate or reconstruct.
Symptom was a follower that received deltas and applied none of them, reporting
"Expected valid boolean literal prefix, but had '[REDACTED]'".

Callers reading redacted output as text should note that a masked Boolean now reads "false"
rather than "[REDACTED]", so absence of the placeholder no longer proves a field was not
redacted.

Note that replication carries redacted values, so a follower holds the masked value rather
than the publisher's real one for sensitive keys. Set redactSensitiveKeys = false on both
ends when a faithful mirror matters more than masking.

---
### [AD-56] Publisher encodes state per module

**Type:** Addition | Behavioural

**Grep:** `cannot publish`
**File glob:** `**/*.kt`

**Notes:** A publisher now encodes its state tree one module at a time when answering an
attach, sends every module it can serialize, and names the ones it cannot in a DEGRADED
tooling status.

Previously the whole map was encoded in a single call, so one module that could not be
serialized threw and suppressed the entire baseline. The observer then received nothing and
reported "publisher sent no state", which pointed at the wrong end of the wire: the failure
was on the publisher, and only the publisher can fix it.

The usual cause is a sealed hierarchy whose subclasses are not serializable. Every direct
subclass of a serializable sealed class must itself be annotated, data objects included:

```kotlin
@Serializable
sealed class PaginationState {
    @Serializable data object Empty : PaginationState()
    @Serializable data object Idle : PaginationState()
}
```

Mirrors the receiving side, see AD-55.

---
### [AD-57] Waiting observers are linked when a publisher appears

**Type:** Addition

**Grep:** `attachWaitingObservers`
**File glob:** `**/*.kt`

**Notes:** The server links every observer that has no publisher to the current one after each
role assignment, and asks that publisher for a baseline for each observer it just linked. A
ghost publisher cannot answer, so for ghosts the request goes to its subscribers instead.

Running this after every assignment rather than only when a publisher registers makes the
linkage self-healing. Role assignments are handled concurrently, so a listener and a publisher
arriving together can interleave such that neither sees the other: the listener is assigned
while no publisher exists, and the publisher runs its auto-attach before the listener's role
has been recorded. Whichever assignment lands last now completes the linkage.

The baseline request must come after the role is assigned, since a publisher ignores an attach
notification until it knows it is the publisher. Related: AD-54.

---
### [BC-37] Queued navigations evaluate while the previous transition settles

**Type:** Behavioural

**Grep:** `navigation {`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// A navigation issued during another navigation's enter/exit animation waited
// for the full animation before its guards and entry selectors even started.
store.navigation { navigateTo(Route.Home) }
```

**After:**
```kotlin
// Same call. Guard and entry evaluation for a queued navigation now runs
// during the previous transition. The state commit is still paced: it lands
// only after the previous transition has settled, so animations are never
// interrupted mid-flight.
store.navigation { navigateTo(Route.Home) }
```

**Notes:** The navigation mutex is released right after the state commit instead of being
held through the transition-length delay. A suspended `navigate()` call still returns only
after its own transition has settled, so awaiting callers observe the same timing as before.
One observable difference: the tail wait is now cancellable, so cancelling the calling
coroutine after the commit no longer blocks on the animation. Cache-related: see AD-58 for
skipping guard bodies entirely.

---
### [AD-58] cacheKey on intercept() and start(route = ...) skips re-evaluation

**Type:** Addition

**Grep:** `cacheKey =`
**File glob:** `**/*.kt`

**Example:**
```kotlin
createNavigationModule {
    rootGraph {
        start(
            route = { store ->
                store.selectLogic<ConfigLogic>().initConfig()
                if (userSession.hasValidSession()) NavigationPath(Route.HOME)
                else NavigationPath(Route.START)
            },
            loadingThreshold = 200.milliseconds,
            cacheKey = { _ -> userSession.sessionId }
        )
        intercept(
            guard = { _ ->
                if (userSession.blockingHasValidSession()) GuardResult.Allow
                else GuardResult.PendAndRedirectTo(Route.START)
            },
            cacheKey = { _ -> userSession.sessionId to firebaseVariables.configVersion }
        ) {
            graph(Route.HOME) { ... }
        }
    }
}
```

**Notes:** When `cacheKey` is provided, the guard or entry selector result is cached against
the key value. On the next evaluation the key selector runs first: if it equals the cached
key (structural equality), the cached result is returned and the guard or selector body,
its loading threshold machinery and the loading modal are all skipped. A changed key
re-runs the body and replaces the cached result. The key selector runs on every evaluation,
so keep it cheap and synchronous-ish (a state read or a property access, never a network
call). Omitting `cacheKey` keeps the previous always-evaluate behaviour.

The cache is keyed by the guard or selector function instance, so an outer `intercept`
guard shared across nested zones through guard chaining hits the same cache entry no matter
which zone triggers it. All results (`Allow`, `Reject`, `RedirectTo`, `PendAndRedirectTo`)
are cached, correctness of the key is the application's contract. The cache is cleared on
`store.reset()`. Same-zone navigations never reach the cache: they are short-circuited
before guard evaluation as documented in AD-09.

---
### [BC-38] Nested dynamic-entry graphs are addressable by full path, leading slashes normalized

**Type:** Behavioural

**Grep:** `navigateDeepLink|navigateTo("`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// A graph with a dynamic start lambda nested inside another graph could only be
// reached by its bare graph id. The full path threw RouteNotFoundException, as
// did any deep link path with a leading slash.
store.navigateDeepLink("/home/insight")
store.navigation { navigateTo("home/insight") }
```

**After:**
```kotlin
// Same calls now evaluate the insight graph's start lambda and land on its
// resolved destination, with ancestor entries synthesized for deep links.
store.navigateDeepLink("/home/insight")
store.navigation { navigateTo("home/insight") }
```

**Notes:** Route strings passed to `navigateTo`, `navigateDeepLink`, alias targets, and
`GuardResult` redirects are now normalized (leading and trailing slashes stripped) and
canonicalized: a full nested path such as `home/insight` maps to its graph id before the
dynamic-entry, guard, and synthesis lookups run. Consequences:

- Deep links and deep link aliases can target a nested graph whose start is a dynamic
  lambda, by full path or bare id, with or without a leading slash.
- Intercept guards fire for full-path targets before the entry lambda is evaluated, so
  entry side effects never run for a navigation the guard rejects or pends.
- Backstack synthesis no longer silently skips nested dynamic-entry ancestor graphs.
- A pending navigation (`PendAndRedirectTo`) whose route is a dynamic-entry graph path is
  resolved through the entry lambda on `resumePendingNavigation()` instead of being
  silently dropped.
- Query parameters on non-alias deep links are now merged into the target params the same
  way the alias branch does.

New helpers `RouteResolver.canonicalGraphId(route)` and `RouteResolver.fullPathForGraph(graphId)`
back the canonicalization. No application code changes are required.

---
### [BC-39] Redaction is type aware and captured state always decodes

**Type:** Behavioural

**Grep:** `redactSensitiveKeys|sensitiveKeyRedactor|SessionCapture\(`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// Every string leaf under a sensitive key became the mask string, including
// string-serialized types, so the capture stopped decoding:
// {"secretLevel": "[REDACTED]"}   // was an enum, decode threw
// {"tokenIssuedAt": "[REDACTED]"} // was an Instant, decode threw
```

**After:**
```kotlin
// Masking is guided by the module state's SerialDescriptor and every decode
// path restores masked constrained values to valid ones:
// {"secretLevel": "[REDACTED]"}   // still masked on the wire and in exports
// a follower or reconstruction decodes it as a fallback constant instead of throwing
```

**Notes:** Closes the known gap documented in BC-36. The built-in sensitive-key pass no longer
runs as a blind JsonElement transform inside a composed StateRedactor. SessionCapture now
walks the encoded JSON in parallel with the state class's SerialDescriptor, so it knows
whether a string leaf is a plain String, an enum, or a custom string format, and every decode
path (follower replication, per-action deltas, single-module sync) restores the `[REDACTED]`
sentinel to a valid value before typed decoding. Enum fallbacks resolve in order: a constant
pinned with `@RedactedAs`, a constant named REDACTED, UNKNOWN, or UNSPECIFIED, null when the
property is nullable, otherwise the first constant. Custom string formats resolve through
`@RedactedAs`, nullability, then `RedactionFallbacks.formatFallbacks` (Instant, LocalDate,
Duration, Uuid and friends map to epoch-style values).

SessionCapture gained a `redactSensitiveKeys: Boolean = true` constructor parameter and the
config's custom `redactor` now runs after the built-in pass instead of being composed with it.
Output of a custom StateRedactor is also repaired on decode, so a legacy redactor that masks
an enum no longer breaks replication.

The capture worker now verification-decodes its own redacted output (every FULL delta, every
initial-state module, and a 1-in-100 sample of FIELDS deltas). A failure or an unrestorable
masked leaf is reported once per cause as a synthetic logic event with logicClass
`RedactionWatchdog` plus a `ReaktivDebug.error`, so an undecodable capture is loud on the
publisher instead of surfacing as a degraded follower.

Chars under a sensitive key now mask to `*` instead of the placeholder, since the placeholder
does not decode as a Char. Booleans remain untouched, numbers are still zeroed only where the
key naming them is itself sensitive.

---
### [AD-59] Redacted and RedactedAs annotations with symmetric restore

**Type:** Addition

**Grep:** `@Redacted|@RedactedAs|restoreRedactedModuleElement|RedactionFallbacks`
**File glob:** `**/*.kt`

**Example:**
```kotlin
import io.github.syrou.reaktiv.core.serialization.Redacted
import io.github.syrou.reaktiv.core.serialization.RedactedAs

@Serializable
data class VaultState(
    @Redacted val internalCode: Clearance = Clearance.HIGH,
    @RedactedAs("UNKNOWN") val tier: Clearance = Clearance.HIGH,
    val password: String = ""
) : ModuleState

// Tooling-owned decode paths repair sentinels before typed decoding:
val decodable = restoreRedactedModuleElement(json, capturedModuleJson)
```

**Notes:** `@Redacted` (reaktiv-tracing-runtime, package `core.serialization`) marks a property as sensitive
regardless of its name, so redaction no longer depends on key-name heuristics alone.
`@RedactedAs("VALUE")` additionally pins the value the decode side restores, an enum constant
name for enums or a literal for custom string formats, and implies `@Redacted`. Both are
SerialInfo annotations read from the descriptor, so publisher and follower agree by sharing
the same compiled state classes. They ship in reaktiv-tracing-runtime, which is release-safe
and auto-added by the tracing Gradle plugin, keeping reaktiv-core free of them while release
state classes still compile and their generated serializers still resolve the annotation class
at runtime.

`restoreRedactedModuleElement(json, element)` (reaktiv-introspection) is the single decode
choke point: it resolves the module state's concrete descriptor from the polymorphic
discriminator and replaces `[REDACTED]` sentinels with valid values. DevToolsService uses it
on every follower decode path. Any new code that decodes captured or replicated module state
must go through it rather than a raw Json decode, that convention is what keeps the
"redaction never produces undecodable state" invariant durable. `RedactionFallbacks` exposes
the built-in per-serialName fallback registry and the recognized enum fallback constant names.
See BC-39 for the behavioural side.

---
### [BC-40] Store dispatch tracing moved behind an instrumentation seam

**Type:** Breaking | Behavioural

**Grep:** `setDispatchInstrumentation|DispatchInstrumentation`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// Store emitted StoreDispatch spans directly through LogicTracer whenever
// any observer was registered, and core's dispatch path referenced LogicTracer.
```

**After:**
```kotlin
// Store holds only a nullable DispatchInstrumentation reference. The tooling
// module installs the LogicTracer-forwarding implementation:
// ToolingLogic calls store.setDispatchInstrumentation(DispatchTracingInstrumentation())
// when installLogicTracing is enabled, and clears it in beforeReset.
```

**Notes:** Core's `Store` no longer contains any tracing or measurement code.
`DispatchInstrumentation` (reaktiv-core) is a neutral SPI with callbacks for dispatch
start/completion/failure, external-control drops and transitions, and an optional
`DispatchStepDecorator` hook: Store hands each chain step (every middleware by name plus the
reducer) to the decorator for wrapping, and all timing, self-time math, thresholds, and span
emission live in the tooling-side decorator, not in Store. Without an installed instrumentation the dispatch path costs one
null check and emits nothing, so apps that never add the tooling dependency carry no dispatch
tracing. Consequence: StoreDispatch spans (queue wait, queue depth, AD-44) now appear only when
`createToolingModule` is installed. `DispatchTracingInstrumentation` (reaktiv-introspection)
reproduces the previous span shapes exactly, so downstream consumers (perf lens, capture) see
unchanged data.

---
### [AD-60] Dispatch phase self times and logic call trees

**Type:** Addition

**Grep:** `DispatchPhase|parentCallId`
**File glob:** `**/*.kt`

**Example:**
```kotlin
// The tooling decorator wraps every dispatch chain step and computes self
// times itself. With tooling installed, phases at or above 1ms become child spans:
// logicClass "DispatchPhase", methodName "reducer" or "<middleware>[index]",
// parented to the StoreDispatch span via LogicMethodStart.parentCallId.
```

**Notes:** `LogicMethodStart` gained `parentCallId: String? = null`. LogicTracer tracks a
per-coroutine-Job call stack, so any traced call started while another traced call is active in
the same coroutine records that caller as its parent. This links nested logic calls and parents
dispatch-phase spans under their dispatch, enabling flame-style rendering. Phase timings are
self times computed by the decorator's frame stack: a middleware's time excludes the chain
below it. Phase spans carry their true start timestamps, emit only at 4ms self time or more
(clock-tick noise stays silent), are hidden from the DevTools event stream like StoreDispatch
spans, and pipeline synthetics are excluded from per-thread contention stats so one nested
dispatch never reads as concurrent load. A slow reducer or middleware is
also surfaced as a Finding (see AD-63). Serialization is backward compatible, the field
defaults to null.

---
### [AD-61] Session markers

**Type:** Addition

**Grep:** `addMarker|SessionMarker|MarkerAdded`
**File glob:** `**/*.kt`

**Example:**
```kotlin
// On device, from a debug menu or report button:
store.selectLogic<ToolingLogic>().addMarker("saw the glitch", "list jumped to top")

// From the DevTools UI or any orchestrator, dropped remotely:
// DevToolsMessage.AddMarkerRequest(targetClientId, label, note)
```

**Notes:** `SessionMarker(id, label, note, timestampMs, afterActionIndex, route, source)` is
enriched by the capture worker with the current route and the action index at the moment of the
mark, exactly like crashes, so a marker pins a scrubbable position in the session. Markers
persist in capture storage, ride `SessionHistory` and `SessionExport` (format 3.5), stream live
as `DevToolsMessage.MarkerAdded`, and the server relays `AddMarkerRequest` to the publisher,
which records it with source "remote". `SessionCapture.addMarker(label, note, source)` is the
low-level API.

---
### [AD-62] Stall culprit sampling

**Type:** Addition

**Grep:** `hottestFrame|STACK_SAMPLE_LIMIT`
**File glob:** `**/*.kt`

**Example:**
```kotlin
// MainThreadWatchdog stall events now carry:
// params["stack"]        first stack captured at stall onset
// params["samples"]      number of stacks sampled during the stall
// params["hottestFrame"] most frequent top frame across samples
```

**Notes:** StallWatchdog samples the monitored thread's stack on every monitor tick while the
stall persists (capped at 50 samples) instead of once at onset, and reports the most frequent
top frame. On platforms without stack capture the findings layer falls back to correlating the
stall window against in-flight main-thread logic spans (AD-63). The constructor accepts an
injectable `stackCapturer` for tests.

---
### [AD-63] Findings, recomposition churn, and state growth field attribution

**Type:** Addition

**Grep:** `computeFindings|aggregateChurn|topGrowingField`
**File glob:** `**/*.kt`

**Example:**
```kotlin
val findings = computeFindings(
    starts = logicStarts,
    completions = logicCompletions,
    sizes = stateSizeTracker.snapshot(),
    churn = aggregateChurn(actions, stateReads)
)
```

**Notes:** All in reaktiv-devtools commonMain, computed UI-side from already-captured data with
zero protocol change. `computeFindings` produces a ranked triage list: main-thread stalls with
an exact culprit (hottest sampled frame, else the longest overlapping main-thread logic span
with its file, line, and GitHub link), capture redaction issues, dispatch queue-wait warnings
naming the worst action, slow dispatch phases (reducer at 8ms is critical, middleware at 16ms
warns), suspicious state growth naming the fastest-growing field
(`ModuleSizeStats.topGrowingField`, tracked per top-level JSON field), and recomposition churn.
`aggregateChurn` scores each composable by the change volume of the states it reads, joining
the AD-41 state-read stream with captured action counts.

---
### [BC-41] Tracing runtime extracted from reaktiv-core

**Type:** Breaking

**Grep:** `io.github.syrou.reaktiv.core.tracing`
**File glob:** `**/*.kt, **/build.gradle.kts`

**Before:**
```kotlin
// LogicTracer, LogicMethodStart/Completed/Failed, LogicObserver, StateRead,
// StateReadTracker and Obfuscation shipped inside reaktiv-core.
```

**After:**
```kotlin
// The same classes, same package io.github.syrou.reaktiv.core.tracing, now ship
// in the reaktiv-tracing-runtime artifact. Apps applying the tracing Gradle
// plugin get it automatically. Direct users add:
// implementation("io.github.syrou:reaktiv-tracing-runtime:<version>")
```

**Notes:** reaktiv-core now contains no tracing machinery at all: no tracer, no event types,
no observers. The only tracing-adjacent surface left in core is the neutral
`DispatchInstrumentation` seam from BC-40, which has zero dependencies. The package name is
unchanged, so source code, the compiler plugin's injected calls, and the JSON wire and export
formats are all unaffected, this is purely a dependency-graph change. The tracing Gradle
plugin auto-adds the runtime alongside the annotations artifact, so apps using `reaktivTracing`
need no change. reaktiv-introspection and reaktiv-devtools expose the event types in their
public APIs and declare the runtime as an api dependency, so their consumers also need no
change. reaktiv-navigation carries an implementation dependency on the runtime for guard
tracing (AD-38), which keeps guard observability zero-config, the artifact is a small inert
event bus that no-ops without observers. A consumer that imported these types while depending
only on reaktiv-core must add the dependency shown above.

---
### [AD-64] Trace annotation for suspend functions outside ModuleLogic

**Type:** Addition

**Grep:** `@Trace`
**File glob:** `**/*.kt`

**Example:**
```kotlin
import io.github.syrou.reaktiv.tracing.annotations.Trace

class NewsRepository {
    @Trace
    suspend fun fetchTopStories(): List<Story> = api.load()
}
```

**Notes:** ModuleLogic suspend methods are instrumented automatically. `@Trace`
(reaktiv-tracing-annotations) opts any other suspend function into the same instrumentation:
repositories, data sources, use-case helpers, and top-level suspend functions (attributed to
their file name as the logic class). Events carry the same duration, params, file, line, and
GitHub link, and nest under the calling traced method through `parentCallId`, so a traced
repository call appears as a child of the logic span that invoked it. The function must be
suspend, the compiler warns and skips otherwise. `@NoTrace` is not needed alongside it, simply
omit `@Trace`. Instrumentation only exists in build types where the tracing plugin applies.

---
### [AD-65] Dispatch call-site provenance and dispatch-storm findings

**Type:** Addition

**Grep:** `dispatchedFrom|DispatchOriginTracker|dispatch-storm`
**File glob:** `**/*.kt`

**Example:**
```kotlin
// With the tracing plugin applied, every dispatch call site is recorded:
// StoreDispatch span params gain
//   "dispatchedFrom" -> "com.example.NewsLogic.refresh (NewsLogic.kt:42)"
// covering store.dispatch(...), dispatchAndAwait(...), and injected Dispatch lambdas.
```

**Notes:** A new compiler transformer wraps dispatch call sites (member `dispatchAndAwait` on
Store or StoreAccessor, and `invoke` on anything named `dispatch`, which covers the `Dispatch`
property and constructor-injected dispatch lambdas) to record the enclosing function, file, and
line into `DispatchOriginTracker` (reaktiv-tracing-runtime) just before the call. The tracker
pairs origins to action instances by identity with FIFO queues, no-ops when the tracer is
inactive, and is bounded at 256 entries. `DispatchTracingInstrumentation` consumes the origin
in `onDispatchStarted` and attaches it as the `dispatchedFrom` param on the StoreDispatch span,
so every action in the devtools stream answers "who dispatched this" with a clickable location.
`computeFindings` gained a dispatch-storm detector: 20 or more dispatches of the same action
type within one second produces a warning naming the recorded origin of the burst, which is how
feedback-loop bugs surface. Verified end to end by instrumented tests in reaktiv-introspection
(its own test compilation runs the plugin) on JVM, mingwX64, and wasmJs.

---
### [AD-66] Device log forwarding and positioned markers

**Type:** Addition

**Grep:** `ReaktivLogSink|LogBatch|addMarker`
**File glob:** `**/*.kt`

**Example:**
```kotlin
// Any ReaktivDebug output on a publisher now streams to the DevTools UI:
ReaktivDebug.general("sync finished with 42 items")
// arrives batched as DevToolsMessage.LogBatch and renders as log rows in the stream

// Markers can pin an explicit moment instead of "now":
capture.addMarker("saw it here", timestampMs = actionTime, afterActionIndex = 17)
```

**Notes:** `ReaktivLogSink` is a neutral fan-out seam on `ReaktivDebug` (reaktiv-core), the same
pattern as `DispatchInstrumentation`: copy-on-write sink list, zero work with no sinks, sinks
receive lines even when console printing is disabled. `DevToolsService` registers a sink that
feeds a 512-entry drop-oldest channel, flushed every 300ms in batches of up to 100 as
`DevToolsMessage.LogBatch` only while the client is a connected publisher, so memory overhead
is bounded on every platform. The UI retains the newest 3000 lines and renders them as
level-colored rows merged into the event stream behind a Logs toggle.
`SessionCapture.addMarker` and `DevToolsMessage.AddMarkerRequest` gained optional
`timestampMs` and `afterActionIndex`, letting the DevTools UI drop a marker at the currently
selected action rather than at receive time. Historical markers skip route enrichment, since
the current route would be wrong for a past moment.

---

### [AD-67] Ktor network inspection with timeline and cURL export

**Type:** Addition

**Grep:** `ReaktivNetworkInspection`
**File glob:** `**/*.kt`

**Example:**
```kotlin
val client = HttpClient(engine) {
    install(ReaktivNetworkInspection) {
        maxBodyBytes = 64 * 1024
        redactedHeaders = setOf("Authorization", "Cookie", "Set-Cookie", "Proxy-Authorization")
        bodyRetentionCount = 50
    }
}
```

**Notes:** New module `reaktiv-network-ktor` provides a Ktor client plugin that captures
every request and response (method, url, headers, bodies, status, timing, errors) and emits
them through the new `NetworkTap` seam in reaktiv-introspection. The DevTools service
forwards captures from a publisher in batches (`DevToolsMessage.NetworkBatch`) using the
same buffered flush pipeline as device logs. In the WASM UI network requests appear as a
dedicated lane in the session timeline and as rows in the event stream, clicking one opens
the Network tab in the side panel with full headers, pretty printed bodies, copy as cURL
(`CurlFormatter.toCurl`), copy URL, and copy response. The originating client re-executes the
retained original request (with unredacted headers kept on device only) and tags the new
capture. Redaction applies before anything leaves the device. Bodies are
captured only for textual content types (json, xml, form, text, excluding event-stream),
truncated at `maxBodyBytes`, and skipped entirely above `hardBodyLimitBytes`. Capture is
inert until a listener attaches to `NetworkTap`, so an installed plugin without a connected
DevTools session does no work. Streaming reads through `prepare { }.execute { }` may be
read into memory by response body capture, set `captureBodies = false` or narrow
`shouldCaptureBody` for streaming-heavy clients.

---

### [BC-42] `@Sensitive` and `@PII` now actually redact traced parameters

**Type:** Behavioural

**Grep:** `@Sensitive|@PII`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// The annotations were documented as redacting, but the compiler plugin never read them.
// A traced call recorded the real value:
//   params = { "password": "hunter2" }
suspend fun signIn(@Sensitive password: String) { }
```

**After:**
```kotlin
// Same source, but the plugin now emits Obfuscation.redact() / Obfuscation.maskPII(value):
//   params = { "password": "[REDACTED]" }
suspend fun signIn(@Sensitive password: String) { }
```

**Notes:** No source change is required, but traces, session exports and DevTools output will
start showing `[REDACTED]` for `@Sensitive` parameters and partially masked values for `@PII`
where they previously showed the value in full. Anything asserting on traced parameter strings
must be updated. A `@Sensitive` parameter is never evaluated at the call site, so a costly
`toString` on a secret no longer runs. If the redaction runtime cannot be resolved the parameter
is redacted rather than traced. See AD-68.

---

### [BC-43] `Obfuscation.redact` takes no argument

**Type:** Breaking

**Grep:** `Obfuscation.redact(`
**File glob:** `**/*.kt`

**Before:**
```kotlin
val masked = Obfuscation.redact(value)
```

**After:**
```kotlin
val masked = Obfuscation.redact()
```

**Notes:** The argument was ignored, and taking one forced the call site to evaluate the secret
it was about to discard. See BC-42.

---

### [BC-44] DevTools server client bookkeeping is suspending

**Type:** Breaking

**Grep:** `DevToolsServer.resetState\(\)|RunningDevToolsServer|\.broadcastClientList\(|clientManager\.isGhost\(`
**File glob:** `**/*.kt`

**Before:**
```kotlin
DevToolsServer.resetState()
val server = DevToolsServer.startEmbedded(port = 0)
val url = "ws://127.0.0.1:${server.port}/ws"
```

**After:**
```kotlin
// resetState and port are suspending; call them from a coroutine
DevToolsServer.resetState()
val server = DevToolsServer.startEmbedded(port = 0)
val url = "ws://127.0.0.1:${server.port()}/ws"
```

**Notes:** `RunningDevToolsServer.port` became `suspend fun port()` because the previous
`by lazy { runBlocking { ... } }` deadlocks when first read from a dispatcher that cannot spare a
thread. `ClientManager.reset()` became suspending so it takes the same lock as every other
mutation. `ClientManager.broadcastClientList()` and `ClientManager.isGhost()` are gone:
broadcasting is now internal to each mutating operation, and `isGhostDevice()` was an identical
duplicate of `isGhost()`. `ConnectedClient.info` is a `val`; replace the map entry with `copy()`
instead of mutating in place.

---

### [AD-68] `CopyOnWriteRegistry` for lock-free listener lists

**Type:** Addition

**Grep:** `CopyOnWriteRegistry`
**File glob:** `**/*.kt`

**Example:**
```kotlin
import io.github.syrou.reaktiv.core.util.CopyOnWriteRegistry

private val observers = CopyOnWriteRegistry<MyObserver>()

fun addObserver(observer: MyObserver): Boolean = observers.add(observer)
fun removeObserver(observer: MyObserver): Boolean = observers.remove(observer)

fun notify(event: MyEvent) {
    observers.forEachCatching({ ReaktivDebug.warn("observer threw: ${it.message}") }) {
        it.onEvent(event)
    }
}
```

**Notes:** Replaces the copy-on-write CAS loop that was hand-written in `ReaktivDebug`,
`LogicTracer`, `StateReadTracker` and the Store's crash listeners, along with the duplicated
notify-and-swallow loop. Registration and notification are safe from any thread, and a listener
added or removed during a notification pass does not disturb the pass in flight.

---

### [BC-45] Store dispatch pipeline is ordered and single-consumer

**Type:** Behavioural

**Grep:** `store.dispatch\(|dispatchAndAwait|addCrashListener|\.cleanup\(\)`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// dispatch enqueued from a launched coroutine, so two calls could reach the reducer
// in either order, and high and low priority actions were consumed concurrently
store.dispatch(FirstAction)
store.dispatch(SecondAction)

// a test could read state immediately, because the enqueue hop gave collectors time to attach
val state = store.selectState<MyState>().value
```

**After:**
```kotlin
// dispatch enqueues inline: program order is preserved and one consumer applies every action
store.dispatch(FirstAction)
store.dispatch(SecondAction)

// nothing delays the reducer any more, so wait for the queue to drain before asserting
advanceUntilIdle()
val state = store.selectState<MyState>().value
```

**Notes:** Four behavioural changes, none of which need a source change outside tests.
Fire-and-forget `dispatch` now preserves program order. A single consumer drains both channels,
high priority first, so a `HighPriorityAction` and a normal action targeting the same module can
no longer interleave and lose an update. `Store.reset()` no longer clears registered
[CrashListener]s, so a listener installed at startup survives a reset. `Store.cleanup()` now
completes anything waiting in `dispatchAndAwait` with `DispatchResult.Error` instead of leaving
the caller suspended forever.

Tests that dispatched and then read state without settling the scheduler were relying on the old
enqueue hop; add `advanceUntilIdle()` (or await a `dispatchAndAwait`) before asserting. Note that
a `HighPriorityAction` used as a completion marker will overtake pending normal actions by design,
so use a normal-priority action when you need a FIFO marker.

---

### [BC-46] Session capture files are per-instance

**Type:** Behavioural

**Grep:** `SessionCapture\(|reaktiv-introspection`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// every SessionCapture in the process wrote to the same files:
//   <tmp>/reaktiv-introspection/actions.jsonl
//   <tmp>/reaktiv-introspection/crashes.jsonl
```

**After:**
```kotlin
// each instance gets its own set, discriminated by clock, per-process random value and counter:
//   <tmp>/reaktiv-introspection/<id>-actions.jsonl
//   <tmp>/reaktiv-introspection/<id>-crashes.jsonl
```

**Notes:** Two captures in one process, or two processes sharing the temporary directory, used to
append to the same file and corrupt each other's session. Nothing outside `SessionCapture` refers
to these paths, so no source change is needed. One consequence: files now accumulate in the
temporary directory when a process exits without calling `SessionCapture.stop()`, where
previously a fixed set of files was reused and overwritten.

---

### [BC-47] `CrashEventCard` removed from the DevTools web UI

**Type:** Breaking

**Grep:** `CrashEventCard`
**File glob:** `**/*.kt`

**Before:**
```kotlin
CrashEventCard(crashEvent, selected, onClick)
```

**After:**
```kotlin
// Render the crash inline. The two label helpers it used are still available:
Text("Origin: ${crashOriginLabel(crashEvent.info.origin)}")
crashLocationLabel(crashEvent.info)?.let { Text(it) }
```

**Notes:** The composable had no call sites anywhere; the crash panel in `StateViewer` renders its
own layout and only used the two label helpers, which now live in `CrashLabels.kt`. Only affects
the wasmJs target of `reaktiv-devtools`, which is the embedded web app rather than a consumed
library surface.

---

### [BC-48] `NavigationAction.Back` carries the entry it expects to pop

**Type:** Breaking

**Grep:** `NavigationAction\.Back(?![\w(])|navigateBack\(`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// object, so a reference was enough
store.dispatch(NavigationAction.Back)

// and the pop always applied to whatever was current at reduce time
```

**After:**
```kotlin
// data class with a defaulted parameter, so a reference becomes a call
store.dispatch(NavigationAction.Back())

// a caller that knows which entry it means to remove can say so, and the
// reducer drops the action if the stack has moved since
store.dispatch(NavigationAction.Back(expectedTopKey = entry.stableKey))
store.navigateBack(expectedTopKey = entry.stableKey)
```

**Notes:** Only value positions need the parentheses. Type positions are unchanged, so
`is NavigationAction.Back`, `mutableListOf<NavigationAction.Back>()` and
`filterIsInstance<NavigationAction.Back>()` all still compile as written.

`expectedTopKey` defaults to `null`, which pops whatever is current: hardware back, programmatic
back and `AtomicBatch` members keep their existing behaviour with no source change beyond the
parentheses.

Why it exists: an interactive gesture decides to go back when its settle animation ends, but the
pop happens later, in the reducer. Anything enqueued during the animation reduces first, so the
gesture could pop an entry the user never swiped. Checking the top before dispatching narrows that
window but cannot close it, because the check and the pop happen at different times. Naming the
expectation moves the decision into the reducer, which is the only place the state being popped is
the state actually in effect.

`NavigationLogic.navigateBack` and `StoreAccessor.navigateBack` gained the same defaulted
parameter. Wire format is unchanged: an object and a data class whose only field defaults to null
both serialize as `{}` with `encodeDefaults = false`. See AD-69.

---

### [AD-69] `completeInteractiveDismiss` replaces the two gesture completion functions

**Type:** Replaces-deprecated

**Grep:** `completeInteractiveDismiss|completeContentGesture|completeModalDismiss`
**File glob:** `**/*.kt`

**Replaces:** `completeContentGesture` and `completeModalDismiss`, which were near-identical copies.

**Example:**
```kotlin
// content back: an entry is revealed underneath
completeInteractiveDismiss(commit, progressVelocity, controller, store, top, revealed)

// modal dismiss: nothing is revealed, only the modal hands off
completeInteractiveDismiss(commit, progressVelocity, controller, store, entry, revealed = null)
```

**Notes:** Both are `internal`, so this affects no application code. They differed in three ways:
whether a revealed entry is marked and handed off, which handoff is armed, and how the pop was
issued. With BC-48 the third difference disappears, leaving `revealed` as the only variable, so
one function covers both. The unused `navModule` parameter is gone.

Companion to this, `ui/ScrubGesture.kt` now holds `ScrubAxis`, `trackScrub` and
`pumpInitialPassDrag`, shared by the four content recognisers in `BackGestureOverlay`.

---

### [AD-70] `ModuleShadow` folds captured deltas into per-module state

**Type:** Addition

**Grep:** `ModuleShadow`
**File glob:** `**/*.kt`

**Example:**
```kotlin
import io.github.syrou.reaktiv.introspection.protocol.ModuleShadow

val shadow = ModuleShadow(session.initialStateJson)
actions.forEach { shadow.apply(it) }
val fullStateJson = shadow.encode()
```

**Notes:** Replaces four hand-rolled copies of the same fold: `StateReconstructor`,
`KeyframedReconstructor`, `StateSizeTracker` and the follower shadow in `DevToolsService`. Three of
them round-tripped through a JSON string on every action, which is what made reconstructing a long
session quadratic; the shadow keeps the tree parsed and serializes only in `encode()`.

`apply` returns null when a `DeltaKind.FIELDS` delta arrives with no baseline, rather than treating
the partial object as the module's whole state. `StateSizeTracker` previously did treat it that
way, which under-reported the module's size and then compounded, since every later delta merged
onto that wrong base. This only differs on a malformed or truncated capture stream.

---

### [AD-71] `DevToolsMessage.FromClient` marks publisher-originated relays

**Type:** Addition

**Grep:** `DevToolsMessage.FromClient`
**File glob:** `**/*.kt`

**Example:**
```kotlin
when (message) {
    is DevToolsMessage.RoleAssignment -> { }
    is DevToolsMessage.FromClient -> clientManager.broadcastToListeners(message.clientId, message)
}
```

**Notes:** `LogicMethodStarted`, `LogicMethodCompleted`, `LogicMethodFailed`, `CrashReport`,
`StateReadReport`, `LogBatch`, `NetworkBatch`, `MarkerAdded`, `SessionHistorySync` and
`SessionHistoryChunk` implement it. All ten had their own branch in `DevToolsServer.handleMessage`
reducing to the same relay call. Purely additive: `clientId` was already declared on each of them
and is now an override.

---

### [AD-73] Gradle tasks for running the example app and the DevTools server

**Type:** Addition

**Grep:** `runDevToolsServer|runDebug`
**File glob:** `**/*.kts`

**Example:**
```bash
./gradlew :reaktiv-devtools:runDevToolsServer          # builds the WASM UI and serves it on 8080
./gradlew :reaktiv-devtools:runDevToolsServerHeadless  # websocket only, skips the WASM build

./gradlew :androidexample:runDebug        # assemble, install and launch
./gradlew :androidexample:reinstallDebug  # uninstall first, then the above
./gradlew :androidexample:stopDebug       # force-stop on device
```

**Notes:** `buildDevToolsServer` and `buildDevToolsServerFast` produced artifacts but nothing
served them, so getting a UI up meant running a native binary by hand with the distribution path
as an argument. `runDevToolsServer` runs the JVM target instead, so no native toolchain is needed
and the UI path is wired for you.

The Android tasks resolve `adb` from `ANDROID_HOME`, then `ANDROID_SDK_ROOT`, then `sdk.dir` in
`local.properties`, and fail with a clear message when none is set.

A new `reaktiv-network-ktor/module.md` documents the end to end wiring, and the stale setup
section in `reaktiv-devtools/module.md` was corrected: it still described `IntrospectionModule`
and `DevToolsModule`, which no longer exist.

---

### [AD-74] Chunked network body streaming

**Type:** Addition

**Grep:** `FetchNetworkBody|NetworkBodyChunk|bodyRetentionBytes|NetworkTap.bodySlice`
**File glob:** `**/*.kt`

**Example:**
```kotlin
val client = HttpClient(engine) {
    install(ReaktivNetworkInspection) {
        maxBodyBytes = 64 * 1024
        bodyRetentionBytes = 8L * 1024 * 1024
    }
}
```

**Notes:** `maxBodyBytes` still bounds the body carried inline on every `NetworkRequestCapture`,
so batches stay small. The device now also retains the full request and response bytes, bounded
by `bodyRetentionCount` entries and the new `bodyRetentionBytes` total, and serves them a slice at a
time. When the DevTools UI opens a request whose body was truncated it streams the remainder in
64 KB chunks and renders the reassembled body, so a large JSON response reaches the tree viewer
instead of failing to parse.

New public API in `reaktiv-introspection`: `NetworkBodyPart`, `NetworkBodySlice`,
`NetworkBodyProvider`, `ByteArray.sliceOnCharBoundary`, and `NetworkTap.addBodyProvider` /
`removeBodyProvider` / `bodySlice`. New wire messages in `reaktiv-devtools`:
`DevToolsMessage.FetchNetworkBody` and `DevToolsMessage.NetworkBodyChunk`.

Slices are cut on UTF-8 character boundaries, so a multi byte character is never split across
two chunks. `sliceOnCharBoundary` reports `nextOffset` and the caller uses it as the next offset,
rather than assuming a fixed stride.

A body evicted from the device reports `available = false` and the UI keeps showing the inline
preview with a retry.

---

### [AD-75] The timeline flag button drops a marker at the pinned time

**Type:** Addition

**Grep:** `onDropMarker`
**File glob:** `**/*.kt`

**Notes:** The flag button in the session timeline called `addMarkerOnPublisher` directly with a
label and no timestamp, so the device stamped the marker with its own clock and the marker landed
at the latest available time rather than the time the user pinned. It also skipped the label and
note dialog that the `m` shortcut opens. Both paths now go through the same `dropMarker` entry
point, so the flag opens the dialog and the resulting marker carries the pinned timestamp and the
nearest action index. The button remains gated on a pinned time, which is what makes the marker
meaningful.

---

### [BC-49] `ReaktivDebug.isEnabled` is read-only

**Type:** Breaking

**Grep:** `ReaktivDebug\.isEnabled\s*=`
**File glob:** `**/*.kt`

**Before:**
```kotlin
ReaktivDebug.isEnabled = true
ReaktivDebug.isEnabled = false
```

**After:**
```kotlin
ReaktivDebug.enable()
ReaktivDebug.disable()
```

**Notes:** `isEnabled` is a process-global flag read from every thread on every log call, and it
was a plain non-volatile `var`, so a write on one thread was not guaranteed to be visible to
another. It is now backed by an `AtomicBoolean` and exposed as a `val`, with `enable()` and
`disable()` as the writers. Both existed already (see BC-12), so the migration is mechanical.

Reading `ReaktivDebug.isEnabled` is unchanged.

---

### [BC-50] Recompile against this release: appended constructor parameters

**Type:** Breaking

**Grep:** `ModuleSizeStats\(|SessionHistory\(|SessionData\(|StallWatchdog\(|SessionCapture\(`
**File glob:** `**/*.kt`

**Notes:** No source change is required for any of the types below. Every new parameter is
appended at the end of the parameter list and has a default, so existing calls compile as
written. They are listed because the generated constructor and `copy` descriptors changed, which
is a binary break: a consumer compiled against an older Reaktiv and run against this one gets
`NoSuchMethodError` until it is recompiled. Rebuild rather than patch.

| Type | Gained |
|---|---|
| `SessionHistory` | `markers: List<SessionMarker> = emptyList()` |
| `SessionData` | `markers: List<SessionMarker> = emptyList()` |
| `ModuleSizeStats` | `topGrowingField: String? = null`, `topGrowingFieldGrowthBytes: Int = 0` |
| `SessionCapture` | a trailing `Boolean` capture flag |
| `StallWatchdog` | a trailing culprit-sampling lambda |

In the same category, `clientId` on `CrashReport`, `LogicMethodStarted`, `LogicMethodCompleted`,
`LogicMethodFailed`, `SessionHistorySync`, `SessionHistoryChunk` and `StateReadReport` went from
`final` to an override of `DevToolsMessage.FromClient.clientId` (see AD-71). Reading it is
unchanged in source.

---

### [AD-76] Network filtering, endpoint stats, HAR export and timing phases

**Type:** Addition

**Grep:** `applyNetworkFilter|endpointStats|toHar\(|waitMs|downloadMs`
**File glob:** `**/*.kt`

**Notes:** `NetworkRequestCapture` gained `waitMs` (request start to response headers) and
`downloadMs` (headers to body read). Ktor exposes no DNS or connect timing, so those phases are
absent rather than guessed. Both are nullable and default to null, so an adapter that cannot
measure them simply omits them.

The Network tab gained a query, a failures-only toggle, per-method chips and newest/slowest/largest
sorting, an "By endpoint" aggregate view (calls, failures, median, slowest, bytes), and HAR 1.2
export for sharing a capture or opening it in browser devtools.

---

### [AD-78] DevTools UI state carries a data revision

**Type:** Addition

**Grep:** `dataRevision`
**File glob:** `**/*.kt`

**Notes:** Derived values in the DevTools UI were cached on `list.size`, which does not change when
a list is refilled with different content by a publisher switch or a re-sync, and does not change
at all once a capped list such as `networkEvents` reaches its 2000 entry cap. Findings, churn,
size stats and the timeline range could therefore describe the previous device.

The reducer now derives `dataRevision` by comparing the identity of every data-bearing field
after each action, so any content change bumps it and no per-action bookkeeping can be forgotten.
All 22 cache keys use it and dropped their `.size` terms.

---

### [AD-79] DevTools UI selection is a sealed type

**Type:** Addition

**Grep:** `Selection\.(None|Action|LogicCall|Crash|NetworkRequest)`
**File glob:** `**/*.kt`

**Notes:** The four mutually exclusive selection fields became one `Selection` value, so the
invariant is structural instead of being hand-maintained by a `selectingOnly` helper. Existing
read sites are unchanged: `selectedActionIndex`, `selectedLogicMethodCallId`,
`selectedNetworkRequestId` and `crashSelected` remain as extension properties over the sealed type.

The UI state and reducer moved from `wasmJsMain` to `commonMain` as `internal`, which adds no
public API and makes the reducer testable on the JVM for the first time.

---

### [BC-51] `ReaktivDebug.isEnabled` and oversized response bodies

**Type:** Behavioural

**Grep:** `hardBodyLimitBytes`
**File glob:** `**/*.kt`

**Notes:** A response whose text exceeds `hardBodyLimitBytes` is no longer copied into a byte array
before being trimmed for display. It is now reported with a bounded preview taken from the string,
`responseBodyTruncated = true`, and the real size, instead of costing a full second copy of the
body in memory. The captured preview is unchanged for bodies under the limit.

See BC-49 for the `ReaktivDebug.isEnabled` change recorded alongside this work.

---
### [BC-52] `reaktiv-navigation` no longer brings `reaktiv-tracing-runtime` transitively

**Type:** Breaking

**Grep:** `io.github.syrou.reaktiv.core.tracing`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// build.gradle.kts — reaktiv-tracing-runtime arrived transitively via reaktiv-navigation
dependencies {
    implementation("io.github.syrou:reaktiv-navigation:$reaktivVersion")
}

// LogicTracer resolved without being declared
import io.github.syrou.reaktiv.core.tracing.LogicTracer
```

**After:**
```kotlin
dependencies {
    implementation("io.github.syrou:reaktiv-navigation:$reaktivVersion")
    implementation("io.github.syrou:reaktiv-tracing-runtime:$reaktivVersion")
}
```

**Notes:** `reaktiv-navigation` declared `implementation(project(":reaktiv-tracing-runtime"))` solely
to emit navigation guard and entry-selection spans. Because Kotlin Multiplatform places
`implementation` dependencies in `runtimeElements`, the tracing runtime landed on every consumer's
runtime classpath and was packaged into release artifacts with no way to exclude it. On Android,
R8 could not strip `LogicTracer`, `LogicObserver`, `LogicMethodEvents` or `CallRegistry`, because
navigation's guard tracing kept them reachable. On iOS there is no such pass at all, so the whole
module was linked into the framework.

Navigation now routes guard spans through the neutral `DispatchInstrumentation` seam in
`reaktiv-core`, and `reaktiv-introspection` supplies the forwarder that maps them onto `LogicTracer`.
Guard traces are unchanged when tooling is installed: the emitted `logicClass` is still
`"NavigationGuards"`, and the method names, `target` parameter, result strings and result types are
identical. With no tooling installed, nothing in the navigation module references tracing at all.

Only code that relied on resolving `reaktiv-tracing-runtime` transitively is affected. Declare it
directly, or depend on `reaktiv-introspection`, which exposes it as `api`. See AD-80 for the seam.

---

### [AD-80] Evaluation hooks on `DispatchInstrumentation`

**Type:** Addition

**Grep:** `onEvaluationStarted|activeDispatchInstrumentation`
**File glob:** `**/*.kt`

**Example:**
```kotlin
class MyInstrumentation : DispatchInstrumentation {

    override suspend fun onDispatchStarted(
        action: ModuleAction,
        queueWaitMs: Long,
        queueDepth: Long
    ): String = ""

    override fun onDispatchCompleted(token: String, applied: Boolean, durationMs: Long) = Unit
    override fun onDispatchFailed(token: String, error: Throwable, durationMs: Long) = Unit
    override suspend fun onDispatchDropped(action: ModuleAction) = Unit
    override suspend fun onExternalControlChanged(enabled: Boolean) = Unit

    override suspend fun onEvaluationStarted(
        scope: String,
        name: String,
        params: Map<String, String>
    ): String {
        println("$scope.$name started with $params")
        return "token-1"
    }

    override fun onEvaluationCompleted(
        token: String,
        result: String?,
        resultType: String,
        durationMs: Long
    ) {
        println("$token -> $result ($resultType) in ${durationMs}ms")
    }

    override fun onEvaluationFailed(token: String, error: Throwable, durationMs: Long) {
        println("$token failed: ${error.message}")
    }
}

store.setDispatchInstrumentation(MyInstrumentation())
```

**Notes:** `DispatchInstrumentation` covers work that happens inside the dispatch pipeline. The three
new methods cover suspending evaluations that happen outside it and still deserve a span, such as
navigation guards and dynamic entry selectors. All three have no-op defaults, so existing
implementers compile unchanged.

`onEvaluationStarted` returns a correlation token that is handed back to `onEvaluationCompleted` or
`onEvaluationFailed`. Returning an empty string is the convention for declining to trace a given
evaluation, and callers must tolerate it.

`Store.activeDispatchInstrumentation` is the matching read side. It returns the installed
instrumentation only when its `isActive` is true, so a caller can skip building span arguments
entirely when nothing is listening. This is how `reaktiv-navigation` keeps guard tracing at a single
null check when no tooling is attached.

Together these let a module emit spans without depending on any tracing artifact. See BC-52 for the
dependency this removed from `reaktiv-navigation`.

---
### [BC-53] `reaktivTracing.enabled` no longer defaults to true

**Type:** Breaking

**Grep:** `reaktivTracing`
**File glob:** `**/build.gradle.kts`

**Before:**
```kotlin
reaktivTracing {
    tracePrivateMethods.set(true)
}
```

**After:**
```kotlin
reaktivTracing {
    enableForTasksMatching("staging")
    enableForXcodeConfigurations("Debug")
    tracePrivateMethods.set(true)
}
```

**Notes:** `enabled` used to carry `convention(true)`, so applying the plugin without configuring it
instrumented every compilation, release and production builds included. The compiler plugin bakes
stringified parameters, source file paths, line numbers and the resolved GitHub URL into each traced
call site, and on Apple targets there is no shrinker to remove them, so an on-by-default codegen
plugin is the wrong polarity.

`enabled` now takes its convention from the declared activation criteria (see AD-81) and resolves to
false when none are declared, along with a configuration-time warning naming the project. Setting
`enabled` directly still works and still wins, so a build that already computes its own value is
unaffected.

`buildTypes` counts as a criterion, so a build that already declared
`buildTypes.set(setOf("debug"))` keeps instrumenting exactly the same compilations. Only a
`reaktivTracing { }` block that declares no criterion at all, or no block, changes behaviour.

`enabled.set(...)` keeps working exactly as it did and remains the escape hatch. An explicit value
overrides every criterion and bypasses the conflicting-task guard, so a build that cannot be
expressed declaratively, or that the criteria misjudge, can always take the decision over.

---

### [AD-81] Declarative activation for the tracing Gradle plugin

**Type:** Addition

**Grep:** `enableForTasksMatching|enableForXcodeConfigurations|conflictsWithTasksMatching`
**File glob:** `**/build.gradle.kts`

**Example:**
```kotlin
reaktivTracing {
    enableForTasksMatching("staging")
    conflictsWithTasksMatching("production")
    enableForXcodeConfigurations("Debug")
    tracePrivateMethods.set(true)
}
```

**Notes:** Instrumentation is a property of the build being run, not of the module holding the Logic
classes, so a library module that wants tracing had to hand-roll a provider chain over
`gradle.startParameter.taskNames` and the `CONFIGURATION` environment variable Xcode exports. Those
three helpers express the same thing declaratively and back `enabled`'s convention.

`enableForTasksMatching` activates when any requested task name contains one of the patterns, matched
case-insensitively. `enableForXcodeConfigurations` activates when Xcode's `CONFIGURATION` matches, so
a Debug build through a Run Script phase instruments the framework and an Archive does not. Either
signal activates on its own.

`conflictsWithTasksMatching` guards the case a compilation-scoped decision cannot express. A module
with a single compilation per target produces one artifact per invocation, so
`./gradlew testStagingUnitTest assembleProduction` would feed an instrumented build to the production
consumer. Declaring the conflicting pattern turns that into a configuration-time failure naming both
sides instead of a silently instrumented release artifact. It does not make the invocation work,
which requires per-consumer variant selection.

The underlying properties are `activatingTaskPatterns`, `conflictingTaskPatterns` and
`xcodeConfigurations`, all `SetProperty<String>` defaulting to empty. `buildTypes` keeps filtering
compilations as before and now also counts as an activation criterion, so a module that owns real
variants needs nothing beyond it. See BC-53 for the default change.

---
### [BC-54] `SessionFileExport.saveToDownloads` takes bytes, and exports are gzipped

**Type:** Breaking

**Grep:** `saveToDownloads`
**File glob:** `**/*.kt`

**Before:**
```kotlin
val json = capture.exportSession()
val path = SessionFileExport(platformContext).saveToDownloads(json, "session.json")
```

**After:**
```kotlin
val json = capture.exportSession()
val bytes = gzipCompress(json.encodeToByteArray())
val path = SessionFileExport(platformContext).saveToDownloads(bytes, "session.json.gz")
```

**Notes:** Session exports are now gzipped, so the writer takes bytes rather than a string.
`ToolingLogic.exportSessionToDownloads` and `exportCrashSessionToDownloads` compress for you and are
unchanged at the call site, as are the platform crash handlers. Only code calling `SessionFileExport`
directly needs updating.

`SessionCapture.suggestFileName` now returns a `.json.gz` name, and the Android writer reports
`application/gzip` for those. Import paths accept both, so files exported by earlier versions keep
loading, see AD-83.

---

### [AD-82] Network traffic is captured, exported and replayed

**Type:** Addition

**Grep:** `session.network|SessionHistory.*network|recordNetworkExchange`
**File glob:** `**/*.kt`

**Example:**
```kotlin
val export = json.decodeFromString<SessionExport>(sessionJson)

export.session.network.forEach { exchange ->
    println("${exchange.method} ${exchange.url} -> ${exchange.responseStatus}")
    println(exchange.responseBody)
}
```

**Notes:** `SessionCapture` subscribes to `NetworkTap` while started and persists exchanges to its
own storage lane, so `SessionData.network` and `SessionHistory.network` both carry them. Format
version is now 3.6.

Network was previously visible only through the live `NetworkBatch` push, which meant it was absent
from exported sessions entirely and absent from the history a late-attaching orchestrator receives.
Both now show the traffic that transpired.

Bodies are materialised when the exchange is recorded rather than when the session is exported. The
event carried by `NetworkTap` holds only a bounded preview, and the full body lives in the emitting
plugin's retention window, which evicts as later requests arrive. Pulling at export time would race
that eviction and silently produce a thinner export than the same session showed live.

Imported sessions feed the DevTools Network tab through `AppendNetworkEvents`, the same action the
live path uses, so a ghost behaves like a live publisher.

---

### [AD-83] Gzip codec for session exports

**Type:** Addition

**Grep:** `gzipCompress|gzipDecompress|decodeSessionBytes|isGzip`
**File glob:** `**/*.kt`

**Example:**
```kotlin
val bytes = gzipCompress(exportJson.encodeToByteArray())

val json = decodeSessionBytes(bytes)
```

**Notes:** Session JSON is dominated by repeated keys, urls, header names and JSON bodies, all of
which deflate compresses heavily, so exports are written and transferred gzipped. Implemented with
`java.util.zip` on JVM and Android, and `platform.zlib` through cinterop on every native target,
which ships with Kotlin/Native so no dependency is added.

`decodeSessionBytes` sniffs the gzip magic number and falls back to plain text, which is how exports
written before this change keep loading without a version check.

Both functions suspend, because the only gzip primitive a browser exposes is the asynchronous Web
Streams API. On wasmJs they throw: the DevTools UI inflates a session while it reads the file, on the
JavaScript side, so no byte array crosses the wasm boundary. `DecompressionStream` is required to
open a gzipped session in the browser, and the picker reports a clear error where it is missing.

---

### [AD-84] `ObservabilityOnly` messages reach orchestrators only

**Type:** Addition

**Grep:** `ObservabilityOnly|broadcastToObservers`
**File glob:** `**/*.kt`

**Example:**
```kotlin
public data class NetworkBatch(
    override val clientId: String,
    val events: List<NetworkRequestCapture>
) : DevToolsMessage(), ObservabilityOnly
```

**Notes:** `NetworkBatch` and `LogBatch` were relayed to every subscriber of a publisher, so each
attached listener received and deserialized batches it only discards. A listener replicates state,
it renders nothing.

`DevToolsMessage.ObservabilityOnly` marks a payload as UI-bound, and the server routes it through
`ClientManager.broadcastToObservers`, which filters the same subscription set to `ORCHESTRATOR`.
Marking the message rather than listing types in the server means a new observability message cannot
silently get replication routing.

---

### [BC-55] Ghost session payloads are pulled, not pushed

**Type:** Behavioural

**Grep:** `GhostSessionRestore|GhostSessionRequest`
**File glob:** `**/*.kt`

**Notes:** The server used to send `GhostSessionRestore`, carrying the whole session export, to every
client the moment it registered. At that point the client has no role yet, so a device connecting to
a server that already held an imported ghost was handed a payload it never reads. On Apple platforms
that exceeds `NSURLSessionWebSocketTask`'s default 1 MiB message limit and the connection stalls,
which presented as a listener stuck connecting whenever the ghost was imported before it connected.

Ghosts are already advertised through `ClientListUpdate`, so the payload is now requested. An
orchestrator that sees a ghost it does not hold sends `GhostSessionRequest`, and the server answers
that client alone. Combined with AD-89, which compresses the payload, the frame that crosses the
socket is both smaller and only sent to a client that asked for it.

---
### [AD-85] The capture lane serves bodies the emitting window has evicted

**Type:** Addition

**Grep:** `addBodyProvider|bodySlice`
**File glob:** `**/*.kt`

**Example:**
```kotlin
val slice = NetworkTap.bodySlice(requestId, NetworkBodyPart.RESPONSE, offset = 0, maxBytes = 65_536)
```

**Notes:** `ReaktivNetworkInspection` keeps a rolling window of full bodies, 50 exchanges and 8 MB by
default, so a live UI could inspect recent traffic but anything older was gone for good. Scrolling
back past the window returned nothing.

`SessionCapture` now registers as a fallback `NetworkBodyProvider` while it is started. `NetworkTap`
tries providers in turn, so a hot body still comes from the plugin and an evicted one is served from
the capture lane, which keeps everything it recorded. The last resolved body is cached so paging
through a large response does not rescan the lane per slice.

The practical effect is that a live session and an imported one now answer the same questions, and
raising `bodyRetentionCount` is no longer the only way to keep older bodies reachable.

---

### [AD-86] Markers on imported sessions

**Type:** Addition

**Grep:** `ReplaceMarker|updateMarker|analyst`
**File glob:** `**/*.kt`

**Example:**
```kotlin
logic.addMarkerOnPublisher(
    publisherClientId = activeGhostId,
    label = "checkout hang starts here",
    note = "token refresh returns 401",
    timestampMs = pinnedTime
)

logic.updateMarker(markerId, label = "root cause", note = "stale refresh token")
```

**Notes:** Markers were requested from the publisher and echoed back as `MarkerAdded`, so a ghost,
which has no device to ask, could not be annotated at all. `addMarkerOnPublisher` now detects that
the selected publisher is the active ghost and creates the marker locally instead, tagged
`source = "analyst"` rather than `"device"`, so post-session annotation stays distinguishable from
what the device recorded while it ran.

`updateMarker` and the new `ReplaceMarker` action edit a marker in place, keeping its id and
position. Only analyst markers are editable: a device marker records what the session did and stays
as the device wrote it, so re-exporting cannot quietly rewrite history.

Two related data losses are fixed alongside. Importing a ghost dropped `session.markers` entirely,
and `exportSessionAsGhost` had no `network` parameter, so re-exporting an imported session lost its
network traffic. Both now round trip, which is what makes annotate-then-reshare work.

---
### [AD-87] `onConflict` resolves mixed invocations instead of failing them

**Type:** Addition

**Grep:** `onConflict|TracingConflictPolicy`
**File glob:** `**/build.gradle.kts`

**Example:**
```kotlin
reaktivTracing {
    enableForTasksMatching("staging")
    conflictsWithTasksMatching("production")
    enableForXcodeConfigurations("Debug")
}
```

**Notes:** `conflictsWithTasksMatching` used to throw when one invocation requested both a tracing
build and a conflicting one. That made `./gradlew assembleProduction assembleStaging` fail, which is
a normal CI command, so detection alone was not enough.

`onConflict` now decides the outcome, and defaults to `TracingConflictPolicy.DISABLE`: tracing is
switched off for that invocation, the production artifact stays clean, the staging artifact simply
carries no traces, and the build succeeds with a lifecycle line saying so. `FAIL` restores the old
behaviour for teams that would rather split the invocation than get an untraced staging build, and
`INSTRUMENT_ALL` opts into instrumenting both, which is only safe when the non-tracing artifact is
not shipped.

Building the tracing variant on its own is unaffected and still produces traces. The conflict is
reported once per project rather than once per compilation.

None of this makes a single compilation serve both forms at once, which needs per-consumer variant
selection through Gradle attributes. It makes the choice explicit and safe by default.

---

### [AD-88] `reaktiv-navigation` targets wasmJs

**Type:** Addition

**Grep:** `reaktiv-navigation`
**File glob:** `**/build.gradle.kts`

**Example:**
```kotlin
kotlin {
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs { browser() }

    sourceSets {
        commonMain.dependencies {
            implementation("io.github.syrou:reaktiv-navigation:$reaktivVersion")
        }
    }
}
```

**Notes:** `reaktiv-navigation` now builds for wasmJs alongside jvm, android, iOS and macOS, so a
Compose Multiplatform app can share its navigation graph with a web target. `reaktiv-core` and
`reaktiv-compose` already targeted wasmJs, so navigation was the only gap in that chain.

The public API is identical on wasmJs: the klib dump gained the target with no signature changes.

`PlatformBackHandler` is a no-op on wasmJs, as it is on jvm. Browsers deliver back through history
navigation rather than a callback the Compose tree can intercept, so back is driven by the app,
through UI affordances or the edge swipe gesture, which is enabled. Wiring the browser history API
to navigation is a separate piece of work and is not included.

Compose gesture tests moved from `commonTest` to a new `uiTest` source set that jvm and apple test
compilations depend on and wasmJs does not. Those tests drive touch input against a live Store, and
a headless browser is a poor host for both halves: the viewport differs from every other target, and
a Store whose logic runs on `Dispatchers.Default` deadlocks under `wasmJsBrowserTest`. All 374 jvm
tests still run, including the 13 UI suites that moved.

`reaktiv-test-navigation` does not target wasmJs, so navigation testing utilities are unavailable
there for now.

---

### [AD-89] Session payloads are compressed on the wire

**Type:** Addition

**Grep:** `encodeSessionPayload|decodeSessionPayload|isPlainSessionJson`
**File glob:** `**/*.kt`

**Example:**
```kotlin
connection.send(
    DevToolsMessage.GhostDeviceRegistration(
        sessionId = export.sessionId,
        sessionExportJson = encodeSessionPayload(jsonString)
    )
)

val export = json.decodeFromString<GhostSessionExport>(
    decodeSessionPayload(message.sessionExportJson)
)
```

**Notes:** `GhostDeviceRegistration` and `GhostSessionRestore` carry a whole session inside a JSON
string field, so they travelled uncompressed while the file paths were already gzipped. They now
carry base64 of the gzipped JSON. Base64 costs a third over the compressed bytes, which against a
typical gzip ratio still leaves the payload far smaller than the JSON it replaces.

`decodeSessionPayload` returns anything starting with `{` untouched, so a client on an older version
still interoperates in both directions and no protocol version gate is needed.

The wasmJs implementation keeps only strings crossing the wasm boundary: the host does the gzip and
the base64 with `CompressionStream`, `DecompressionStream` and `btoa`/`atob`, bridged into a suspend
function with `suspendCoroutine` rather than Promise interop. Marshalling a `ByteArray` into a
`Uint8Array` element by element would be slower and easier to get subtly wrong. JVM and Android use
`java.util.Base64`, native uses `kotlin.io.encoding.Base64`, both over the existing gzip codec from
AD-83.

The server relays the field opaquely and needed no change.

---

### [AD-90] DevTools UI exports are gzipped and carry network traffic

**Type:** Addition

**Grep:** `downloadSession|exportSessionAsGhost`
**File glob:** `**/*.kt`

**Notes:** A session exported from the DevTools UI was written as plain `.json` while device exports
were gzipped, so the two were not interchangeable in size or naming. The UI now writes `.json.gz`
through `CompressionStream`, falling back to plain JSON where that API is missing, and the import
picker sniffs the gzip magic number either way.

More importantly, the UI export silently dropped all network traffic. `exportSessionAsGhost` gained a
`network` parameter in AD-82 with an `emptyList()` default, and the call site was never updated, so
every UI-exported session contained zero network exchanges. It now passes `state.networkEvents`
filtered to the selected publisher, so another attached device's traffic cannot leak into the export.

HAR export is unchanged and stays plain, since `.har` is consumed by browser devtools.

---

### [BC-56] Stall spans cover when the stall happened

**Type:** Behavioural

**Grep:** `MainThreadWatchdog`
**File glob:** `**/*.kt`

**Notes:** `StallWatchdog` emitted its trace span without a start timestamp, so `LogicTracer` stamped
it with the current time. A stall can only be reported once the main thread recovers, so the span was
anchored to recovery and then given the stall duration, placing its end that far into the future. On
the timeline it rendered as a stall that began in the future and never finished.

The span is now anchored to the last heartbeat before the freeze, so it covers the interval the main
thread was actually blocked. Sessions exported before this fix keep their future-dated spans, since
the timestamps are baked into the export.

---

### [AD-91] Imported sessions resolve network bodies locally

**Type:** Addition

**Grep:** `NetworkBodyNotFetchable|capturedOnly`
**File glob:** `**/*.kt`

**Notes:** The network detail panel fetches a body from the publisher whenever the capture marks it
truncated. An imported session has no device behind it, so the request was never answered and the
panel sat on "Waiting for the device to send the body." indefinitely, never rendering the JSON tree.

`fetchNetworkBody` now short-circuits when a ghost is active, dispatching `NetworkBodyNotFetchable`
to close the load as complete and unavailable. The panel falls back to the captured preview, which
renders as a tree when it parses.

`NetworkBodyLoad.capturedOnly` distinguishes the two reasons a body cannot be fetched, so an imported
session reads "This session did not capture the full body" while a live device that dropped its body
keeps "no longer retained on the device".

---

### [AD-92] Session history carries network through chunking

**Type:** Addition

**Grep:** `networkPerChunk`
**File glob:** `**/*.kt`

**Notes:** `SessionHistory` gained a `network` field in AD-82, but `SessionHistory.chunked` builds
each chunk explicitly and did not pass it, so the field defaulted to empty and network was dropped
from every chunk. The orchestrator side did not read it either, so a UI attaching to a live publisher
never received the traffic that happened before it connected.

`chunked` now slices network alongside actions and logic events, with its own `networkPerChunk`
defaulting to 50 because exchanges carry full bodies and are much heavier per entry. The count also
feeds the chunk total, so a history that is only network still splits. `appendHistorySlice` applies
each slice through `AppendNetworkEvents`, the same action the live push and ghost import use.

---

### [AD-93] One byte budget for everything that batches onto the wire

**Type:** Addition

**Grep:** `WireBudget|approximateWireBytes`
**File glob:** `**/*.kt`

**Example:**
```kotlin
val chunks = history.chunked()

var budget = WireBudget.MAX_PAYLOAD_BYTES
for (exchange in exchanges) {
    budget -= exchange.approximateWireBytes()
    if (budget <= 0) break
}
```

**Notes:** Every fan-out point that assembles a message from a variable number of records cut on
count: 250 actions, 1000 logic events, 50 network exchanges, 100 log lines. That was a reasonable
proxy while records were small and roughly uniform, and it stopped being one when network exchanges
began carrying full request and response bodies (AD-82). Fifty exchanges bounded by
`hardBodyLimitBytes` is a 200 MB frame in the worst case, on a path where only
`NetworkBodyChunk` was ever byte-aware.

`WireBudget.MAX_PAYLOAD_BYTES` is the shared ceiling, set at 1 MiB to stay inside the per-message
limits platform websocket clients impose. `approximateWireBytes` estimates an exchange from the
fields that vary by orders of magnitude, bodies, urls and headers, rather than serializing to
measure, which is accurate enough to decide where to cut.

`SessionHistory.chunked` now cuts network on whichever comes first, count or budget, and the
resulting group count feeds the chunk total so a history that is only network still splits correctly.
`forwardBatched` takes an optional `weigh` function, used by the live `NetworkBatch` path, so a burst
of large responses closes a batch early instead of riding in one frame. Light records still fill to
the count limit, so nothing gets slower in the common case.

A single record heavier than the whole budget still goes out on its own. Splitting it at this layer
would break the message it belongs to, and `FetchNetworkBody` already streams oversized bodies at
`WireBudget.BODY_CHUNK_BYTES`.

Ordering and completeness are unaffected: the same records go out in the same order, only the cut
points move.

---

### [BC-57] Graph layouts travel with their screen, and the dismiss affordance wraps them

**Type:** Behavioural

**Grep:** `decideLayoutSharing|DismissIndicatorSlot`
**File glob:** `**/*.kt`

**Notes:** Two defects in how a graph layout composed with its screens' transitions and gestures,
both visible on a screen that enters vertically over a screen that does not animate out.

`decideLayoutSharing` treated every layout of the arriving screen as shared chrome unless it was
lifting an animating exit. A vertical presentation is exactly the case where the outgoing screen
stays put, so `shouldAnimateExit` was false, no intersection with the previous layouts happened, and
a layout the previous screen never had was classified as already on screen. Shared layouts render
outside `animateNavTransition`, so the sheet appeared to slide up underneath chrome that had snapped
into place. A layout is now shared only when the screen being left actually had it.

`DismissIndicatorSlot` was nested inside `ApplyLayoutsHierarchy`, so the grab pill rendered below the
graph's own chrome and `indicatorCoordinates` measured the screen rather than the surface being
dismissed. It now wraps the layouts, so the affordance belongs to everything that arrived together.
The gesture recognizers themselves were always root level in `NavigationRender` and are unchanged.

The visible change is that a screen showing a dismiss indicator inside a graph layout now reserves
its indicator strip above the layout rather than inside it, shifting that layout's chrome down by the
strip height. Screens with no graph layout, or with no dismiss indicator, are unaffected.

`LayoutSharingTest` previously asserted the first defect as correct behaviour, expecting a layout the
exiting screen never had to be reported as shared. That expectation is corrected.

---

### [AD-94] `Graph` is declarable and can present itself

**Type:** Addition

**Grep:** `: Graph\b|graph\(([A-Z][A-Za-z0-9_]*)\)`
**File glob:** `**/*.kt`

**Example:**
```kotlin
object WizardGraph : Graph {
    override val route = "wizard"
    override val enterTransition = NavTransition.SlideUpBottom
}

createNavigationModule {
    rootGraph {
        start(HomeScreen)
        screens(HomeScreen)
        graph(WizardGraph) {
            start(WizardDetailsScreen)
            screens(WizardDetailsScreen, WizardPaymentScreen, WizardConfirmScreen)
            layout { content -> WizardLayout(content) }
        }
    }
}
```

**Notes:** A graph can now be a surface in its own right rather than only a grouping, declared the
same way `Screen` and `Modal` are. `graph(WizardGraph) { }` joins the existing `graph("wizard") { }`,
which is unchanged and still declares no presentation.

Alongside `route`, `Graph` carries `enterTransition`, `exitTransition`, `popEnterTransition`,
`popExitTransition`, `swipeToDismiss`, `showsDismissIndicator` and `onDismissRequest`. Every one has
a default, so implementing `Graph` with only a route is equivalent to the string form.

Transitions are nullable, and null means the graph has no opinion so the entering screen's own
transition is used. That is why existing graphs are unaffected. `NavTransition.None` is the
different statement that the graph arrives without animation.

A navigation animates the outermost boundary it crosses. Entering the graph animates the graph,
moving between screens already inside it animates the screen, which is what lets wizard steps slide
sideways inside a sheet that arrived from the bottom. The graph's declaration is reachable at
runtime through the new `NavigationGraph.declaration: Graph?`.

`swipeToDismiss` defaults to true only when the graph presents on a vertical axis, and
`showsDismissIndicator` follows it so a structural graph never offers a handle it cannot honour.
Committing the drag removes every entry belonging to the graph rather than popping one, so a wizard
dragged away from step three lands where it was opened from. See AD-95 and BC-58.

---

### [AD-95] `TransitionSpec` describes anything that arrives and leaves

**Type:** Addition

**Grep:** `TransitionSpec|presentsItself`
**File glob:** `**/*.kt`

**Example:**
```kotlin
fun describeArrival(spec: TransitionSpec): String =
    if (spec.presentsItself) "arrives as its own surface" else "defers to what it contains"
```

**Notes:** Both `Navigatable` and `Graph` now extend `TransitionSpec`, which holds the four
transition values. Transition resolution reads them from whichever node is the surface actually
moving, instead of each kind of node being handled separately.

`Navigatable` narrows `enterTransition` and `exitTransition` back to non-null, so `Screen` and
`Modal` implementations are unchanged and still must declare both. `Graph` leaves them nullable.

The `presentsItself` extension is the single question the renderer and the gesture predicates ask,
namely whether a node describes a surface of its own. Related to AD-94.

---

### [BC-58] Dismissing a presented graph collapses it, back still steps through it

**Type:** Behavioural

**Grep:** `swipeToDismiss|showsDismissIndicator|onDismissRequest`
**File glob:** `**/*.kt`

**Notes:** Only applies once a graph declares a presentation, so nothing changes for graphs declared
as `graph("id") { }` or for a `Graph` that overrides nothing but `route`.

Inside such a graph, dismissing and going back are now different intents. Only the drag unwinds the
whole graph. A system back press, and an edge swipe between two screens inside the graph, still pop
one entry each. Previously both gestures derived their own target at commit time and could disagree with what the user had been watching animate, so
a horizontal swipe between wizard steps could tear down the entire wizard.

The gesture axis is read from the surface that is actually leaving rather than always from the
current screen. On the first screen of a vertically presented graph, leaving means leaving the
graph, so the vertical drag arms and the horizontal swipe does not, even though that screen declares
horizontal transitions of its own. Between screens inside the graph no boundary is crossed, so the
screen decides and the horizontal swipe arms as before.

`UnifiedLayerRenderer` takes a fourth parameter, `evaluationOverlay: LoadingModal? = null`. Source
compatible because it is defaulted, binary incompatible, so recompile rather than swap the artifact.
Callers rendering their own layers can keep passing three arguments.

`MutableNavigationGraph` gained a `declaration` property in position six, shifting `componentN` for
the parameters after it. This affects destructuring only, which that builder type was never intended
for. Related to AD-94 and AD-95.

---

### [BC-59] System-layer navigations no longer wait for bootstrap

**Type:** Behavioural

**Grep:** `RenderLayer.SYSTEM`
**File glob:** `**/*.kt`

**Notes:** A navigatable on `RenderLayer.SYSTEM` is documented as sitting above everything, but it
could not reach the screen while the app was still deciding where to start. It waited for bootstrap
to complete, and bootstrap holds the navigation lock for the whole of its start-destination
evaluation, so an alert raised during a slow entry lambda or guard sat queued behind the very
loading screen it was meant to appear over.

System-layer navigations now skip both the bootstrap await and that lock. Every other navigation is
unchanged and still waits, so a modal or screen dispatched during startup continues to be applied
after the start destination resolves.

The practical effect is that a crash reporter, a forced-update prompt or a connectivity alert raised
during startup is now visible during startup. Bootstrap still completes and still reaches its start
destination, and the alert does not disturb where the app lands.

Anything already placed on the system layer inherits this. If a system-layer navigatable relied on
being deferred until the app had settled, move it off `RenderLayer.SYSTEM`.

---
### [BC-60] Clearing the backstack no longer takes system-layer entries with it

**Type:** Behavioural

**Grep:** `clearBackStack\(\)`
**File glob:** `**/*.kt`

**Notes:** `applyNavigate` already treated the system layer as a tail that content navigations are
inserted underneath, so an alert stays raised and stays current while the screen beneath it changes.
`applyClearBackstack` was the one operation that ignored that model and emptied the stack outright.

Clearing the backstack now keeps system-layer entries and drops everything else. The loading modal is
excluded, because it is navigation's own bootstrap placeholder rather than an app overlay, so it is
still cleared exactly as before.

The case this was found through: an alert raised while the app was still resolving its start
destination reached the screen (see BC-59) and was then destroyed the moment bootstrap finished,
because bootstrap clears the backstack before navigating to the start destination. The alert
disappeared on its own instead of waiting to be dismissed. It now outlives the loader it was raised
over, and dismissing it reveals the start destination underneath.

`currentEntry` after a clear is the topmost surviving system entry, or unchanged when none survive,
which is the same rule `applyNavigate` uses. Callers that clear the backstack while nothing is on the
system layer see no difference.

---
### [AD-96] Navigation supplies what a header needs

**Type:** Addition

**Grep:** `rememberNavigationChrome|previousTitle\(\)|showsNavigationChrome|LocalNavigationChromeInsets`
**File glob:** `**/*.kt`

**Example:**
```kotlin
object WizardGraph : Graph {
    override val route = "wizard"
    override val enterTransition = NavTransition.SlideUpBottom
}

@Composable
fun AppScaffold(content: @Composable () -> Unit) {
    val navigationState by composeState<NavigationState>()
    Scaffold(
        topBar = {
            if (navigationState.showsNavigationChrome) {
                val chrome = rememberNavigationChrome()
                TopAppBar(
                    title = { Text(chrome.title.orEmpty()) },
                    navigationIcon = {
                        chrome.onBack?.let { back ->
                            IconButton(back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null) }
                        }
                    }
                )
            }
        }
    ) { padding ->
        CompositionLocalProvider(LocalNavigationChromeInsets provides padding) {
            Box(Modifier.padding(padding)) { content() }
        }
    }
}
```

**Notes:** Four additions that answer questions only navigation can answer, so an app does not have
to reach into the backstack to build a header.

`rememberNavigationChrome()` returns a `NavigationChromeState` carrying the current route, the
resolved title, the title of whatever a back navigation would reveal, and a back action that is null
at the root. Titles resolve in composition, so a `titleResource` built from `stringResource` stays
localised, and the title follows an in flight gesture because it reads the same perceived entry the
renderer does. The back action routes through the same path as the system back button and the edge
swipe, so a header cannot disagree with them about what leaving means inside a presented graph.

`previousTitle()` exposes the back label on its own for callers that do not want the whole bundle.
It skips overlay and system entries, because a back control names the content you would return to
rather than whatever is layered above it.

`Graph.showsNavigationChrome` declares whether destinations inside a graph want a header at all,
defaulting to `!presentsItself`. A graph that arrives as its own surface already carries its own
chrome, so a sheet or wizard opts out with no configuration, and a structural graph keeps the
header. `NavigationState.showsNavigationChrome` resolves that across the whole current hierarchy and
is false while a modal is current.

`LocalNavigationChromeInsets` is declared so a screen and the layout framing it can agree on how much
room the header takes without depending on each other, which matters when they live in different
modules. Whatever draws the header provides the value.

Reaktiv deliberately ships no header. These are facts, not a design system, so the same values can
drive a Material app bar, an iOS styled one, or a native platform bar.

---
### [BC-61] A screen on its way out keeps its own chrome

**Type:** Behavioural

**Grep:** `layout \{`
**File glob:** `**/*.kt`

**Notes:** The exiting slot is rendered for the whole of a transition, but the layouts belonging to
it were only applied when the exit was being lifted, which happens only when the layout set changes
and the exit animates. Everywhere else the outgoing screen rendered with no layouts at all while
still visibly on screen.

The visible defect: navigating between two sibling graphs that declare different layouts, where the
screen being left does not animate out. Its header vanished the instant the navigation started, its
height changed, and its content jumped up to fill the space for the length of the transition.

An exiting screen now keeps whatever chrome it does not share with the screen replacing it,
regardless of whether the exit animates. Lifting still decides where the exiting surface is ordered
against the arriving one, it just no longer decides whether that surface is whole. The revealed slot
used during a gesture already worked this way, so the two are now consistent.

Nothing changes when both screens resolve to the same layouts, which is the common case of moving
between screens inside one graph, because a shared layout renders once outside both slots and the
exiting slot correctly adds nothing.

`LayoutSharingDecision` gained `exitingUniqueRoutes`, which is where this is now decided.

---
### [BC-62] `dismissModal()` dismisses a modal instead of popping whatever is on top

**Type:** Behavioural

**Grep:** `dismissModal\(\)`
**File glob:** `**/*.kt`

**Before:**
```kotlin
public suspend fun StoreAccessor.dismissModal() {
    navigateBack()
}
```

**After:**
```kotlin
public suspend fun StoreAccessor.dismissModal() {
    selectLogic<NavigationLogic>().dismissModal()
}
```

**Notes:** `dismissModal()` was an alias for `navigateBack()` and had no notion of a modal, so it
popped whatever was on top of the stack at the moment it ran.

Each one-shot extension is its own transaction, so a dismiss written before a navigation can still be
applied after it. When that happened the old behaviour was destructive rather than inert. With no
modal present it popped a screen, so

```kotlin
store.dismissModal()
store.navigate("subscription-upsell")
```

could land on the previous screen instead of the upsell. With the modal still beneath a newly pushed
screen it popped that screen and left the modal on display. Either way one of the two calls appeared
not to have happened.

The call now names what it dismisses. It removes the topmost modal wherever that modal sits, does
nothing at all when none is present, and when the modal is beneath entries that arrived after the
dismiss was requested it removes the modal and keeps the current entry. The pair above reaches the
same stack in either order.

Callers that were using `dismissModal()` as a general back, including where no modal was involved,
now get no movement. Use `navigateBack()` for that, which is what it always meant.

`NavigationLogic.dismissModal()` is the new public method behind it.

**Caveat:** when more than one entry sits above the modal, only the current entry is preserved.
Anything between the modal and the current entry is dropped, since the dismiss is expressed as a
`PopUpTo` with the current entry re-added.

---
### [AD-97] Every navigation attempt leaves a record

**Type:** Addition

**Grep:** `ReaktivDebug.enable|addSink`
**File glob:** `**/*.kt`

**Example:**
```kotlin
ReaktivDebug.enable()
ReaktivDebug.addSink { level, category, message ->
    println("$category $message")
}
```

**Notes:** Guards and entry-selection lambdas were traced individually, but the navigation around
them was not, so an attempt that never reached the screen left nothing behind. A caller could not
tell a rejected, dropped or cancelled navigation from one that worked.

Each navigation is now traced as a whole and logged under the `NAV` category with how it ended:
`Success`, `Dropped`, `Rejected` or `Redirected(route)`. A navigation cancelled while it waited for
the one in front of it is logged as cancelled rather than vanishing, since the transaction records
the failure before rethrowing.

Navigating to the screen you are already on is skipped by design, and that skip is now logged too.
It previously returned `Success` with nothing applied and no record, which read as a navigation that
had worked. The return value is unchanged, so nothing matching on `NavigationOutcome` has to be
updated.

Tooling sees these under the `Navigation` trace scope, alongside the existing `NavigationGuards`
scope used by guard and entry evaluation.

---

### [AD-98] Failed response decoding is attributed to the request that caused it

**Type:** Addition

**Grep:** `decodeError`
**File glob:** `**/*.kt`

**Example:**
```kotlin
val client = HttpClient(engine) {
    install(ContentNegotiation) {
        json()
    }
    install(ReaktivNetworkInspection)
}

val user: User = client.get("https://api.example.com/user").body()
```

**Notes:** `ReaktivNetworkInspection` previously wrapped only the send phase, so an exchange that
returned 200 and then failed to deserialize was recorded as a success. Content negotiation converts
at `HttpResponsePipeline.Transform`, which runs when the caller asks for `body<T>()`, long after the
send phase has already emitted.

The plugin now tags each request with its capture id and wraps the response pipeline at
`HttpResponsePipeline.Receive`, so a conversion failure is caught, attributed to the exchange and
rethrown untouched. Installing the plugin is the only wiring an application needs, and the failure
is recorded even when the call site swallows the exception.

`NetworkRequestCapture` gained `decodeError: String?`, carrying the deepest cause of the failure
rather than the `JsonConvertException` wrapper, so the message names the offending field. It counts
towards `isFailure`, so the failures-only filter and the endpoint stats include it. The exchange is
re-emitted with the same `id`, which the DevTools UI merges in place rather than appending, keeping
the captured response body next to the exception that the body caused.

The failure is also logged through `ReaktivDebug` under a new `NETWORK` category at `ERROR` level,
which puts it in the DevTools log lane, and it is reported as a `network-decode` finding. Repeated
failures on one endpoint with the same message collapse into a single finding carrying the count.

A capture is only taken while something is listening on `NetworkTap`, so this costs nothing when
neither `DevToolsService` nor `SessionCapture` is running. Decoding performed by hand, such as
`Json.decodeFromString(response.bodyAsText())`, happens outside the client pipeline and is not
covered.

No source change is needed anywhere, since `decodeError` is the last parameter and defaults to
null. The new field does move the generated constructor, `copy` and `component` signatures on
`NetworkRequestCapture`, and the same applies to the added `computeFindings` parameter, so anything
already compiled against the previous release has to be recompiled rather than swapped in.

---

### [AD-99] `ReaktivDebug.error` accepts a category

**Type:** Addition

**Grep:** `ReaktivDebug.error(`
**File glob:** `**/*.kt`

**Example:**
```kotlin
ReaktivDebug.error("NETWORK", "Failed to decode GET /user", cause)
```

**Notes:** The existing two-argument `error(message, throwable)` is unchanged and still reports
under `GENERAL`. The three-argument overload lets a subsystem file its errors under its own
category, which tooling uses to group and filter log lines. See AD-98 for the first caller.

---

### [AD-100] Named constants for every synthetic trace class

**Type:** Addition

**Grep:** `PHASE_TRACE_CLASS|REDACTION_TRACE_CLASS|GUARD_TRACE_CLASS`
**File glob:** `**/*.kt`

**Example:**
```kotlin
val appEvents = started.filter { it.logicClass !in SYNTHETIC_TRACE_CLASSES }
val phases = started.filter { it.logicClass == PHASE_TRACE_CLASS }
```

**Notes:** `SYNTHETIC_TRACE_CLASSES` already existed, but the individual names were retyped as
string literals at the sites that filtered on one of them, so a rename would have been missed in
some of them. `DISPATCH_TRACE_CLASS` and `STALL_TRACE_CLASS` were already named, and
`PHASE_TRACE_CLASS`, `REDACTION_TRACE_CLASS` and `GUARD_TRACE_CLASS` complete the set.
`SYNTHETIC_TRACE_CLASSES` is now built from the five constants.

---

### [AD-101] `NavigationProjection`

**Type:** Addition

**Grep:** `NavigationProjection`
**File glob:** `**/*.kt`

**Example:**
```kotlin
val navState by selectState<NavigationState>().collectAsState()

navState.visibleLayers
navState.showsNavigationChrome

navState.derived.visibleLayers
```

**Notes:** Groups the fourteen values that the reducer derives from the back stack, the active
modal contexts and the registered graphs. Read them through `NavigationState` as before. The
`derived` property is there because the reducer has to hand the computed projection to the
state, and because a future release can make it non-serialized once graph hierarchy is read
from the entry path rather than a lookup table. See BC-69.

---

### [AD-102] `StoreAction`, actions the store reduces itself

**Type:** Addition | Replaces-deprecated

**Grep:** `StoreAction.Hydrate`
**File glob:** `**/*.kt`

**Replaces:** `InternalStoreOperations.applyExternalStates`, which wrote state outside the
dispatch pipeline.

**Example:**
```kotlin
store.dispatchAndAwait(
    StoreAction.Hydrate(
        states = mapOf("com.example.CounterState" to CounterState(value = 42)),
        origin = "DevTools"
    )
)
```

**Notes:** A module action names the module that handles it. A `StoreAction` operates on the
whole state tree, so the store applies it directly instead of routing by module tag.

Store actions travel the ordered dispatch channel like everything else, and they are
`HighPriorityAction` and `ExternalControlExempt`, so a projection is not dropped by the
external-control gate and does not queue behind local work.

They do **not** pass through the middleware chain. `Middleware` is defined in terms of one
module's resulting state (`updatedState` returns a non-null `ModuleState` for the action's
module), and a store action has no single module, so admitting it would mean weakening that
contract for every middleware. A useful consequence is that a projection triggers no
middleware-driven work, which is what keeps navigation lifecycle hooks from firing on a
follower. That rule previously held only because projections bypassed the pipeline entirely.

Entries naming an unregistered module, or carrying a state of the wrong type, are skipped with a
warning rather than failing the dispatch, matching the previous behaviour.

**Write ordering.** The store applies the states synchronously inside the dispatch, and completes
the awaiting caller afterwards, so once `dispatchAndAwait` returns, `selectState().first()`
observes the new state. Collectors are notified asynchronously, exactly as for any other action.

**Two consequences of being a real dispatch.**

Hydrating from inside the dispatch pipeline deadlocks. The pipeline is a single consumer, so a
middleware or reducer that awaits a hydration waits for a consumer that is busy waiting for it.
Hydrate from a receive loop, a service callback or logic, never from a middleware or reducer.
The direct write this replaces had no such constraint.

A hydration that arrives during `reset()` is applied after the reset completes, because the
consumer waits for the store to re-initialise. Previously it raced `reset()` and could land on
either side of it, so this is the same situation made deterministic rather than a new one.

---

### [AD-103] `NavigationEntry.graphChain`

**Type:** Addition

**Grep:** `\.graphChain`
**File glob:** `**/*.kt`

**Example:**
```kotlin
val entry = navState.currentEntry
entry.graphChain
entry.graphId
```

**Notes:** The graph IDs enclosing an entry, outermost first, read from the entry's own path
rather than a lookup table, so it works for nested graphs without the caller holding the
hierarchy. Empty for a top-level entry.

`NavigationEntry.graphId` is now defined as `graphChain.lastOrNull() ?: "root"` rather than
repeating the path arithmetic, which is what made BC-73 possible to find: the two had computed
the same prefix by different means and disagreed about the top-level case.

---

### [AD-104] `RouteResolver.notFoundResolution()`

**Type:** Addition | Replaces-deprecated

**Grep:** `notFoundResolution\(\)`
**File glob:** `**/*.kt`

**Replaces:** the implicit notFound fallback that used to live inside `resolve`, see BC-74.

**Example:**
```kotlin
val resolution = routeResolver.resolve(route, availableNavigatables)
    ?: routeResolver.notFoundResolution()
    ?: throw RouteNotFoundException("Route not found: $route")
```

**Notes:** Returns the resolution for the configured notFound screen, or null when none is
configured. The fallback is now applied where it is chosen rather than hidden inside resolution,
so a call site can distinguish a route that resolved from one that did not.

---

### [AD-105] `mergeFields` for JSON field deltas

**Type:** Addition

**Grep:** `mergeFields\(`
**File glob:** `**/*.kt`

**Example:**
```kotlin
val merged = mergeFields(baseObject, deltaObject)
```

**Notes:** Field-delta merging existed three times: `mergeFieldJson`, an inline
`JsonObject(base + delta)` in `ModuleShadow`, and a call in `DevToolsService` that invoked
`mergeFieldJson` on a `JsonObject` it already held and then parsed the result back.

`mergeFields` is the one rule, expressed on `JsonObject`, which is what callers actually hold.
`mergeFieldJson` remains for the genuinely string-to-string cases (delta conflation and
reconstruction) and now delegates to it.

The follower path benefits most: applying one action delta went from serialise, parse, merge,
serialise, parse to a single map union, on the per-action hot path.

---

### [AD-106] Animation resolution accepts graph definitions

**Type:** Addition

**Grep:** `determineAnimationDecision\(|presentationSourceFor\(`
**File glob:** `**/*.kt`

**Example:**
```kotlin
val decision = determineAnimationDecision(
    previousEntry = from,
    currentEntry = to,
    graphDefinitions = precomputedData.graphDefinitions,
    isExplicitBackNavigation = isBack
)
```

**Notes:** `determineAnimationDecision` and `presentationSourceFor` only ever needed
`NavigationModule` to reach `getGraphDefinitions()`. They now also accept that map directly, so a
caller holding precomputed navigation data can resolve a transition without the module. The
existing `NavigationModule` overloads are unchanged and delegate to the new ones.

This is what lets the settle gate in BC-84 share the renderer's resolution rather than
approximating it.

---

### [AD-107] Synthetic trace-class names live with what emits them

**Type:** Addition

**Grep:** `DISPATCH_TRACE_CLASS|REDACTION_TRACE_CLASS|SYNTHETIC_TRACE_CLASSES`
**File glob:** `**/*.kt`

**Example:**
```kotlin
val appEvents = started.filter { it.logicClass !in SYNTHETIC_TRACE_CLASSES }
```

**Notes:** Several subsystems emit spans through `LogicTracer` under a synthetic `logicClass`, and
tooling filters them out of the narrative event stream by name. Those names are a contract between
the module that emits them and the module that reads them, and they were previously respelled on
both sides.

Each name now has one declaration, on its producer:

| Name | Declared on |
|---|---|
| `StoreDispatch` | `DispatchTracingInstrumentation.DISPATCH_TRACE_CLASS` (new) |
| `DispatchPhase` | `DispatchTracingInstrumentation.PHASE_TRACE_CLASS` |
| `MainThreadWatchdog` | `StallWatchdog.TRACE_CLASS` |
| `RedactionWatchdog` | `SessionCapture.REDACTION_TRACE_CLASS` |

`SessionCapture`'s companion was private, so its constant could not be read from another module.
It is now public and holds only that name. The three tuning constants that shared it
(`BODY_SLICE_BYTES`, `HIGH_WATER_MARK`, `VERIFY_SAMPLE_INTERVAL`) moved to private top-level
declarations, so making the vocabulary reachable did not also expose internal thresholds.

The devtools constants of the same names are unchanged in value and visibility, and now reference
the producer instead of repeating the string.

`GUARD_TRACE_CLASS` is the exception and stays duplicated on purpose. `reaktiv-navigation` emits
it and deliberately does not depend on the tracing runtime (BC-52), so it declares its own
constant. Both sides are documented as a string contract: changing one means changing the other.

---

### [AD-108] Device logs are part of the session

**Type:** Addition

**Grep:** `CapturedLog|SessionData.logs|SessionHistory.logs`
**File glob:** `**/*.kt`

**Example:**
```kotlin
val capture = SessionCapture(maxLogs = 5_000)
capture.start()

val export = Json.decodeFromString<SessionExport>(exported)
export.session.logs.forEach { println("[${it.category}] ${it.message}") }
```

**Notes:** Every other lane persisted. Logs did not. They streamed to a connected UI and were gone:
absent from every export, absent from every ghost, and invisible to a listener attaching
mid-session. A crash export showed the actions around the failure but none of the log lines the
developer had been reading.

`SessionCapture` now owns a log lane like markers and network. It installs a `ReaktivLogSink` on
start and removes it on stop, and `SessionHistory.logs` and `SessionData.logs` carry the result, so
logs replicate to a follower and survive into a ghost. Export format moves to **3.7**. Both fields
default to empty, so a 3.6 file still reads.

`maxLogs` on the `SessionCapture` constructor bounds the lane, defaulting to unbounded like the
other lanes. Logs are higher volume than actions, so setting it is worth considering.

**The self-capture loop.** A capture that logs while capturing logs can amplify: a failure to
encode a record would log, be captured, and be encoded again. Rather than a suppression flag,
which would drop unrelated lines emitted by other threads during the window, `SessionCapture`
files its own diagnostics under `SessionCapture.SELF_LOG_CATEGORY` and `captureLog` drops that
category. Its three internal reports moved from `warn` to `error` with that category, which also
reflects that they are failures rather than warnings.

One consequence worth knowing: AD-97 records every navigation attempt through `ReaktivDebug`, so
those records now survive into exports too, having previously been live-only.

---

### [AD-109] Navigation lens in the DevTools

**Type:** Addition

**Grep:** `parseNavigationState|buildNavigationLog|NAVIGATION_TRACE_CLASS`
**File glob:** `**/*.kt`

**Example:**
```kotlin
val snapshot = parseNavigationState(reconstructedStateJson)
snapshot?.backStack?.forEach { println("${it.route}  ${it.path}") }

val log = buildNavigationLog(starts, completions)
log.filter { it.diverted }.forEach { println("${it.target} -> ${it.outcome}") }
```

**Notes:** The DevTools had no navigation view at all. Navigation state appeared only as raw JSON
in the state tree, and guards surfaced as a badge in a method list, despite navigation being the
library's headline feature.

`parseNavigationState` reads the back stack, current path, graph chain, modal contexts and the
bootstrapping and evaluating flags out of a captured state tree. It works on JSON rather than the
real types, because the DevTools inspects arbitrary stores and does not depend on
`reaktiv-navigation`. A store with no navigation module yields null rather than failing.

`buildNavigationLog` pairs the spans `reaktiv-navigation` already emits with their verdicts:
`Navigation` spans for each navigate call and `NavigationGuards` spans for guard and entry
evaluation. An attempt still in flight appears with a null outcome rather than being omitted, so a
guard that never returns is visible instead of silently absent.

Both live in `commonMain` and are covered by `NavigationLensTest`, so the analysis is JVM-testable
the same way findings and trace stats are. The wasm UI adds a Navigation tab over them, reachable
by `5`, the command palette and the help overlay.

`NAVIGATION_TRACE_CLASS` mirrors what navigation emits and, like `GUARD_TRACE_CLASS`, cannot
reference its producer because of BC-52. See AD-107.

---

### [BC-87] Composition unwinds are no longer reported as crashes

**Type:** Behavioural

**Grep:** `onMethodFailed`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// Every throwable out of a traced method became a crash. A navigation started from a
// composable whose rememberCoroutineScope left the composition surfaced as:
//   Crash: ForgottenCoroutineScopeException
//   Where: Navigation.navigate, route wizard/confirm
```

**After:**
```kotlin
// Only LogicFailureKind.SCOPE_DISPOSED is suppressed: the scope that launched the call
// went away, which is ordinary lifecycle and never actionable. Thrown exceptions and
// ordinary cancellations are still reported as crashes, unchanged.
```

**Notes:** The suppressed set is `SCOPE_DISPOSAL_CANCELLATIONS`, currently
`ForgottenCoroutineScopeException` and `LeftCompositionCancellationException`. It is matched
by name because both are internal to the Compose runtime and cannot be referenced by type.
A suppressed call is still captured and still appears in the stream, marked "scope gone",
and is excluded from `MethodStats.failures`. See AD-110.

---

### [AD-110] LogicMethodFailed.kind and LogicFailureKind

**Type:** Addition

**Grep:** `LogicMethodFailed`
**File glob:** `**/*.kt`

**Example:**
```kotlin
override fun onMethodFailed(event: LogicMethodFailed) {
    when (event.kind) {
        LogicFailureKind.THROWN -> reportToCrashReporter(event)
        LogicFailureKind.CANCELLED -> reportToCrashReporter(event)
        LogicFailureKind.SCOPE_DISPOSED -> Unit
    }
}
```

**Notes:** Defaults to `THROWN`, so existing serialized sessions and custom `LogicObserver`
implementations keep working. Classified once in `LogicTracer.notifyMethodFailed`, where the
throwable is still in hand, and carried on the event so no consumer has to re-derive it from
an exception name. See BC-87.

---

### [BC-88] Intercept guards run again when a navigation clears the back stack

**Type:** Behavioural

**Grep:** `navigateDeepLink|clearBackStack`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// Once any entry in the back stack sat inside an intercepted zone, every navigation into
// that zone skipped the guard, including a deep link. The skip was decided on the stack the
// deep link was about to discard, so this re-entered "home" with no guard evaluation at all:
store.navigateDeepLink("studio/streams")
```

**After:**
```kotlin
// The skip is decided on the back stack the navigation actually starts from. A navigation
// that clears the stack starts from nothing, so it passes the guard again. Plain navigateTo
// deeper into a zone the stack is already inside still skips, as before.
store.navigateDeepLink("studio/streams")

// To keep a deep link from re-running an expensive guard whose inputs have not changed,
// give the intercept a cacheKey. The cached verdict answers as long as the key is equal.
intercept(
    guard = { store -> checkSession(store) },
    cacheKey = { store -> store.selectState<SessionState>().value.sessionId }
) { graph(HomeGraph) { ... } }
```

**Notes:** Affects `navigateDeepLink` and any `navigate { clearBackStack(); navigateTo(...) }`.
A guard that redirects now takes effect on such re-entries. `PendAndRedirectTo` is also
evaluated against the surviving stack, so a cleared stack never counts as already being at
the redirect target.

---

### [BC-89] A dismissable sheet reserves its grabber strip on every visit

**Type:** Behavioural

**Grep:** `showsDismissIndicator|swipeToDismiss|consumeWindowInsets`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// The strip above a sheet's content (status bar inset plus the grab pill) was only laid out
// when the dismiss gesture could arm at that moment. Presenting the same screen from a modal,
// where the gesture cannot arm, dropped the strip, so a layout that had offset its top bar to
// sit under the strip ended up under the status bar instead. The strip also collapsed while
// the screen was on its way out, jumping its content up by the strip's height.
```

**After:**
```kotlin
// A screen presented vertically, or living inside a Graph that is, reserves the strip
// whenever it is composed. Only the pill and the gesture still depend on whether a drag can
// arm right now. Layouts tuned to the strip see the same offset from a modal as from a screen.
```

**Notes:** Nothing to change in app code. If a layout had been compensating for the missing
strip specifically when presented over a modal, remove that compensation. The same rule now
governs where a screen-level sheet's graph layout is placed at rest: it travels with the
sheet, inside the strip, whether or not the dismiss gesture can arm. Before, a sheet reached
from a modal had its graph layout hoisted outside the strip because nothing was revealed
beneath it, which is how a `Scaffold` under that layout ended up above the strip instead of
below it. Graph-level sheets keep hoisting the strip above their shared chrome, unchanged.

---

### [BC-90] A guard redirect lands the way the navigation it replaced would have

**Type:** Behavioural

**Grep:** `RedirectTo|PendAndRedirectTo`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// RedirectTo from a deep link was a plain push: no clear, no ancestors. Deep linking to
// home/insight/insight-hub with a guard redirecting to the no-subscription screen landed on
//   [<whatever was showing>, home/insight/insight-no-subscription]
// and on a cold start that was the bootstrap placeholder with the redirect on top.
```

**After:**
```kotlin
// The redirect keeps the stack semantics of the navigation it intercepted: it clears when
// that one cleared and synthesizes ancestors when that one did. Synthesis stops at the
// guarded zone, so the zone's own start is never placed beneath the screen the guard chose:
//   [splash, home/home-start, home/insight/insight-no-subscription]
// An in-app navigateTo that gets redirected still pushes on the current stack, as before.
```

**Notes:** `PendAndRedirectTo` already cleared and keeps doing so. It now also synthesizes the
redirect target's ancestors when the intercepted navigation did. Use `intercept` rather than a
dynamic `start` when a graph must route every entry, including deep links to screens inside
it: a dynamic `start` only decides where entering the graph itself lands, and a deep link to a
screen inside the graph is not that. See the `start` KDoc in `NavigationGraphBuilder`.

---

### [AD-111] Graph.startAnchorsChildren

**Type:** Addition

**Grep:** `startAnchorsChildren`
**File glob:** `**/*.kt`

**Example:**
```kotlin
// A graph whose children are peers switched by a bottom bar. Its start is where entering the
// graph lands, not something that belongs beneath every screen inside it.
object HomeGraph : Graph {
    override val route = "home"
    override val startAnchorsChildren = false
}

graph(HomeGraph) {
    start(route = { store -> /* first tab */ })
    layout { content -> HomeScaffold(content) }
    graph(ArtistGraph) {
        start(ArtistOverview)
        screens(ArtistOverview, ArtistEdit)
    }
}

// Deep link synthesis then produces what a tab tap would have:
//   home/artist        -> [artist-overview]
//   home/artist/edit   -> [artist-overview, edit]
// instead of putting home's start beneath both.
```

**Notes:** Default true, so every existing graph keeps its behaviour. Only the declaring
graph's own start is affected: children inside it keep anchoring their descendants, so a
wizard inside a tab still lands with its first step beneath. The check applies on both routes
by which a host's start reaches the stack: the host as an enclosing graph of the target, and
the root's dynamic start resolving into the host. A deep link to a target outside the host is
unaffected. Graphs declared as `graph("id") { }` have no declaration object and keep the
default. This is the same mechanism BC-90 uses to keep a guarded zone's start from beneath a
redirect, fed here by a declaration instead of by an intercept. Ancestors are derived from the
resolved destination's full path rather than from the route as it was requested, so an alias or
a guard redirect that names a bare route gets the same stack as one that names the full path.

---

### [BC-91] A CONTENT-layer modal renders inside the graph layouts, over the screen beneath

**Type:** Behavioural

**Grep:** `RenderLayer.CONTENT`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// A Modal overriding renderLayer to CONTENT was handled by the content layer as a screen
// push: the underlying screen played its exit transition and was dropped, the modal's slot
// painted an opaque background, and no dimmer was drawn. Nothing was visible behind it.
object UserDowngradedScreen : Modal {
    override val renderLayer = RenderLayer.CONTENT
}
```

**After:**
```kotlin
// The content layer keeps the last screen as its current entry, as the original layering
// did, and hosts a trailing CONTENT modal inside that screen's slot, within all of its graph
// layouts. The modal gets the standard presentation (dimmer, tap outside, swipe) and the
// dimmer covers the layout's content area only, so a bottom bar or top bar outside it stays
// undimmed. GLOBAL_OVERLAY still covers every layout and SYSTEM still sits above everything.
```

**Notes:** Modal exit state now has a single owner. `rememberModalAnimationState` is
unchanged in signature but is backed by the holder the renderers use, and the renderers no
longer keep a second map of entry states beside it. Two consequences follow. A modal that
finishes its exit animation is removed rather than re-added from the stale copy, which is what
kept a CONTENT modal composed after dismissal. And the overlay layer is composed even while
empty, so the last GLOBAL_OVERLAY modal now plays its exit transition instead of vanishing
when the layer emptied. Set `exitTransition = NavTransition.None` on a modal that should
disappear immediately.

---

### [AD-112] Dismissal: one declaration for how a surface may be dismissed

**Type:** Replaces-deprecated

**Grep:** `Dismissal\.|DismissAction\.|override val dismissal`
**File glob:** `**/*.kt`

**Replaces:** `onDismissRequest` and `swipeToDismiss` on `Navigatable`, `Modal` and `Graph`,
now deprecated. Their meaning lived in absences: a `null` handler meant "pop on back and swipe,
ignore a tap outside", a no-op `{ }` meant "nothing dismisses this", and `swipeToDismiss` was a
second knob that only made sense together with the first.

**Example:**
```kotlin
// A dialog that must be answered. Back, swipe and tap outside all do nothing.
object UserDowngradedScreen : Modal {
    override val dismissal = Dismissal.Blocking
}

// A dialog that goes away however the user asks.
object ConfirmArtistsToActivate : Modal {
    override val dismissal = Dismissal.Dismissable
}

// Per source. Back asks first, the other two are inert.
object UnsavedChanges : Modal {
    override val dismissal = Dismissal(
        back = DismissAction.Run { navigate(Route.DISCARD_PROMPT) },
        tapOutside = DismissAction.Ignore,
        swipe = DismissAction.Ignore,
    )
}

// A sheet-presented graph that confirms before it is dragged away.
object WizardGraph : Graph {
    override val route = "wizard"
    override val enterTransition = NavTransition.SlideUpBottom
    override val dismissal = Dismissal(swipe = DismissAction.Run { navigate(Route.ABANDON_WIZARD) })
}
```

**Notes:** The framework reads only `dismissal`. Its default is derived from the deprecated
properties, so anything that declares neither behaves exactly as before, and anything that
declares `dismissal` wins. The mechanical migration is: `onDismissRequest = { }` becomes
`Dismissal.Blocking`, a handler that only pops becomes `Dismissal.Dismissable`, any other
handler becomes `DismissAction.Run(handler)` on the sources it should apply to, and
`swipeToDismiss = false` becomes `DismissAction.Ignore` on `swipe`. `Dismissal.Default` keeps
today's defaults, including that a tap on the dimmer is inert; `Dismissable` is the explicit
opt-in for that tap to pop. `showsDismissIndicator` on a `Graph` now follows `dismissal.swipe`.
On a graph, `back` and `swipe` apply when a gesture or back press leaves the graph, and a graph
whose action for that source is `Pop` defers to the current screen's own `dismissal`, which is
the precedence the two handlers had. The deprecated properties will be removed in a later
release.

---

### [BC-92] Deep links and alias targets must be full paths

**Type:** Breaking

**Grep:** `navigateDeepLink\(|alias\(`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// A bare route or a bare nested graph id was accepted through the simple-route fallback and
// landed with whatever stack that spelling produced, which was not the stack the full path
// produced. A mistyped alias target only failed when a user opened the link.
store.navigateDeepLink("release-overview")
alias("studio/wallet", "wallet/overview") { Params.empty() }
```

**After:**
```kotlin
// A deep link target is the full path from the root graph. Anything else lands on the
// notFoundScreen when one is configured, the way an unresolvable in-app navigation does, and
// otherwise throws RouteNotFoundException naming the registered paths that end with what was given.
store.navigateDeepLink("home/releases/release-overview")

// Alias targets are checked when the navigation module is built, so a wrong target fails at
// startup with IllegalArgumentException and the same hint, not on the first tap.
alias("studio/wallet", "home/wallet/overview") { Params.empty() }
```

**Notes:** A full path is a registered screen path, a parameterized screen path with its
values or its `{placeholder}` template, or a graph path. A root-level route is its own full
path, and a top-level graph id is its own graph path. Alias patterns are unchanged and stay
free-form, and a leading slash on either the pattern or the incoming link is ignored when
matching, so a path taken from a web URL matches a pattern written without one. `RouteResolver.isFullPath` and `fullPathSuggestions` are public for tooling. In-app
`navigateTo` is not affected by this entry. See AD-111 for why the stack is derived from the
resolved destination.

---

### [BC-93] Reset is an ordered fence on a live dispatch pipeline

**Type:** Behavioural

**Grep:** `\.reset\(\)|resetAsync\(\)|beforeReset`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// reset() cancelled the store's coroutines and moved on without waiting for them, paused the
// dispatch pipeline until the swap, and let everything queued before the reset land on the fresh
// state afterwards. Calling it from a store coroutine cancelled that coroutine too, so a logout
// had to fire and forget.
suspend fun logout() {
    api.logout()
    storeAccessor.resetAsync()
}
```

**After:**
```kotlin
// reset() suspends until the store is fresh, and the coroutine that awaits it survives, so a
// logout can hold a loading flag through the whole reset and continue afterwards. The initial
// state no longer carries the flag, and the line after reset() runs against the new generation.
suspend fun logout() {
    storeAccessor.dispatch(AuthAction.LoggingOut(true))
    api.logout()
    storeAccessor.reset()
    storeAccessor.selectState<NavigationState>().first { !it.isBootstrapping }
}
```

**Notes:** A reset now runs in phases. Every coroutine the retired generation launched through
the store is cancelled and then joined before `beforeReset` runs, so `beforeReset` never races
work that is still unwinding. The join is bounded at five seconds, after which a warning names
how many coroutines were still running and the reset proceeds without them. `beforeReset` itself
runs on the dispatch pipeline immediately before the swap, so it is also serialised against
middleware and lifecycle bookkeeping. `dispatchAndAwait` from there, or from any middleware, now
throws `IllegalStateException` instead of waiting for itself, and `selectLogic` on the pipeline
never waits for a reset to finish, since the pipeline is what finishes it. A `dispatch` from
`beforeReset` lands on the new generation. The coroutine that
awaits `reset()` is the one exception: it and its ancestors are left alive, everything beside
them is cancelled, so code after `reset()` runs and dispatches land on the fresh store. The
dispatch pipeline keeps running throughout, and `selectState` and `dispatchAndAwait` no longer
wait for the reset to finish, so `NonCancellable` cleanup that awaits a dispatch completes
instead of blocking the reset. `selectLogic` still waits for the new generation. Actions
enqueued before the reset are not applied to the fresh state any more: they complete with
`DispatchResult.Blocked` and are reported through `DispatchInstrumentation.onDispatchDropped`.
The state and logic swap itself runs on the dispatch consumer, so no action can interleave with
it. `reset()` awaited from inside middleware throws `IllegalStateException`, because the
pipeline is what completes it, use `resetAsync()` there. `resetAsync()` now runs beside the
generations rather than inside one, so its job completes normally instead of cancelled. An
exception from `beforeReset` is logged, the reset still completes, and the first such exception
is rethrown, so a failing cleanup no longer leaves the store uninitialised. A `reset()` call
made from inside a `NonCancellable` block in a store coroutine cannot be recognised as the
requester, so the drain waits out the timeout before continuing: call `reset()` outside
`NonCancellable`, or use `resetAsync()`.

---

### [BC-94] Navigation is cancelled by a reset and every entry gets its removal handlers once

**Type:** Behavioural

**Grep:** `invokeOnRemoval|RemovalReason\.RESET`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// A navigation ran NonCancellable end to end, so a reset could not stop it and its commit landed
// on the fresh state afterwards. A screen whose exit transition was still playing when the store
// reset never ran its removal handlers at all.
lifecycle.invokeOnRemoval { reason ->
    launch { selectLogic<DetailLogic>().release() }
}
```

**After:**
```kotlin
// A reset cancels a navigation that has not committed yet, and the caller sees
// CancellationException("Store Reset"). Once the commit is dispatched it is awaited without
// cancellation, so a navigation that landed reports Success even if a reset arrived meanwhile,
// and one whose commit the reset dropped reports the cancellation. Cancelling the caller, for
// example a composable leaving composition, still does not interrupt a navigation. Every entry runs its removal handlers exactly once, including an entry
// that is mid-exit when the store resets, which runs them with RemovalReason.RESET. On RESET the
// lifecycle scope is already cancelled, so launch on the lifecycle does nothing, while launch on
// the StoreAccessor runs in the new generation.
lifecycle.invokeOnRemoval { reason ->
    if (reason == RemovalReason.NAVIGATION) {
        launch { selectLogic<DetailLogic>().release() }
    }
}
```

**Notes:** `NavigationLogic` no longer keeps its own registry of pending removal jobs. All of its
background work, bootstrap, transition settle, pending removals and lifecycle scopes, hangs off
one per-instance job that the store's reset cancels and joins, which is what removed the
concurrent-modification crash in `beforeReset` on Kotlin/Native. A guard that suspends while the
store resets is cancelled there, so a slow guard can no longer hold a logout open or land after
it. See BC-93 for the store side.

---

### [AD-113] DispatchDropReason on the instrumentation seam

**Type:** Replaces-deprecated

**Grep:** `onDispatchDropped\(`
**File glob:** `**/*.kt`

**Replaces:** `DispatchInstrumentation.onDispatchDropped(action)`, which could not say why an action
was dropped. It is deprecated with a no-op default, and the new overload forwards to it by default,
so an implementation that still overrides the old form keeps receiving every drop until it moves.

**Example:**
```kotlin
override suspend fun onDispatchDropped(action: ModuleAction, reason: DispatchDropReason) {
    when (reason) {
        DispatchDropReason.EXTERNAL_CONTROL -> log("$action dropped while following a publisher")
        DispatchDropReason.RESET -> log("$action was queued before a reset and never applied")
    }
}
```

**Notes:** Reset drops are new with BC-93. The introspection tracer records them with a `reset`
parameter beside the existing `externalControl` one, so a DevTools stream shows which reset or
handoff discarded an action. The deprecated form will be removed in a later release.

---

### [AD-114] ReaktivDebug.log forwards an application logger into the DevTools log lane

**Type:** Addition

**Grep:** `ReaktivDebug\.log\(`
**File glob:** `**/*.kt`

**Example:**
```kotlin
// An application logging facade keeps printing wherever it did before, and additionally hands
// every line to Reaktiv with its own level and tag intact.
object MyAppLog {
    fun d(tag: String, message: String) {
        platformPrint(tag, message)
        ReaktivDebug.log("DEBUG", tag, message)
    }

    fun w(tag: String, message: String) {
        platformPrint(tag, message)
        ReaktivDebug.log("WARN", tag, message)
    }

    fun e(tag: String, message: String, throwable: Throwable? = null) {
        platformPrint(tag, message, throwable)
        ReaktivDebug.log("ERROR", tag, message, throwable)
    }
}
```

**Notes:** Every `ReaktivLogSink` receives the line: the DevTools service batches it into the log
lane of the wasm UI, and `SessionCapture` records it into exported sessions. Sinks receive lines
whether or not `ReaktivDebug.enable()` was called, and `log` never prints on its own, so a facade
that already prints does not print twice. The level is uppercased and stored as a free string. The
UI highlights `ERROR` and `WARN`, and its search matches level, category, and message, so any tag
scheme works. Do not call this from inside a `ReaktivLogSink`, that would feed a sink's own output
back into every sink.

---

### [AD-115] Exceptions escaping store coroutines reach the capture and DevTools

**Type:** Addition

**Grep:** `createToolingModule\(`
**File glob:** `**/*.kt`

**Example:**
```kotlin
// Nothing to adopt. With tooling enabled, an exception that escapes a coroutine launched on
// the store, for example inside a logic method or a lifecycle handler, is now reported as a
// crash with CrashOrigin.UNCAUGHT, shown in the DevTools findings, and written into the
// exported session. It was previously invisible on JVM and wasm, and only visible on Android
// when it was about to kill the process.
class ProfileLogic(private val storeAccessor: StoreAccessor) : ModuleLogic() {
    suspend fun refresh() {
        storeAccessor.launch {
            api.load()
        }
    }
}
```

**Notes:** The tooling logic registers a `CrashListener` on the store and returns `RETHROW`, so
it never changes the recovery decision another listener makes, such as a navigation crash
screen. Only suspend logic methods are wrapped by the tracing plugin, so a failure inside a
launched coroutine, a non-suspend method, or an `init` block never appears as a failed method
in the event stream, and this is the path that makes it visible. `SessionCapture` drops a
crash whose type, message, and stack trace match one recorded within the previous second, so a
traced method failure that then escapes to the store is reported once, with its method identity.

---

### [BC-95] A modal dismiss plays the same exit a popped screen does

**Type:** Behavioural

**Grep:** `: Modal`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// A modal declaring a slide-out exit jumped off screen on dismiss, slid back in from the bottom,
// and was then removed, because the overlay animator fed a presence value that runs from one
// to zero into an exit transition whose progress means how far gone the surface is.
object NotificationModal : Modal {
    override val enterTransition = NavTransition.SlideUpBottom
    override val exitTransition = NavTransition.SlideOutBottom
}
```

**After:**
```kotlin
// Unchanged declaration. The dismiss now slides the modal down from where it rests and removes it
// at the end, the way the same declaration behaves on a screen pop.
object NotificationModal : Modal {
    override val enterTransition = NavTransition.SlideUpBottom
    override val exitTransition = NavTransition.SlideOutBottom
}
```

**Notes:** The overlay animator now resolves a dismiss with the same rule as a screen pop: an
explicit `popExitTransition` plays forward, otherwise the `enterTransition` plays in reverse,
otherwise the `exitTransition` plays forward. A modal that declared an entering transition such as
`Fade` in the exit slot used to look right by accident and still does, since the reversed enter
wins. A modal that relied on `exitTransition` being different from its reversed enter now sees the
reversed enter on dismiss, and can declare `popExitTransition` to keep the old surface. Pinned by
`dismissingSlidingOverlayModalSlidesDownFromWhereItRests` in `ContentLayerModalUiTest`.

---

### [AD-116] Dismiss handle colours on Navigatable, Graph and the background provider

**Type:** Addition

**Grep:** `dismissIndicatorBackground|dismissIndicatorColor`
**File glob:** `**/*.kt`

**Example:**
```kotlin
// App level: the strip behind the handle and the pill follow the Material wrapper, provided in
// the same place as the container background.
NavigationBackgroundProvider(
    backgroundColor = MaterialTheme.colorScheme.background,
    dismissIndicatorBackground = MaterialTheme.colorScheme.surface
) {
    NavigationRender()
}

// A vertically presented screen that wants the screen beneath to show above its own surface keeps
// the drag zone and the swipe, but paints nothing behind the handle.
object PlayerSheet : Screen {
    override val route = "player"
    override val enterTransition = NavTransition.SlideUpBottom
    override val exitTransition = NavTransition.SlideOutBottom
    override val dismissIndicatorBackground = Color.Transparent
}
```

**Notes:** Two colours, each resolved in the same order: the dismiss boundary graph's
declaration, then the screen's, then the nearest `NavigationBackgroundProvider`
(`dismissIndicatorBackground` and `dismissIndicatorColor` parameters, alongside the container
background it already carried), then Material 3. `Color.Unspecified` at any level falls through.
With nothing declared the handle area is a Material 3 sheet header: the strip paints the
surrounding scheme's `surfaceContainerLow`, the container colour of Material's bottom sheet, and
the pill paints `onSurfaceVariant` at 40 percent opacity, the colour of its drag handle. Both read
the scheme at the point the handle is drawn, which is above the graph layouts, so a theme that
should reach it belongs around `NavigationRender` or in the provider. Before this the pill was a
fixed grey and the strip borrowed the slot background for a single screen and painted nothing for
a graph presented as a sheet. The slot no longer paints its background underneath the strip, so a
transparent strip is see-through rather than painted twice. The strip is still reserved and the
pill still the drag target whatever the colours, which is the difference from
`showsDismissIndicator = false`.

---

### [BC-96] A system-layer entry can be backed out of while bootstrap or an evaluation is in flight

**Type:** Behavioural

**Grep:** `RenderLayer.SYSTEM`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// An alert raised over the loading screen could be shown during bootstrap but not dismissed.
// navigateBack(), the platform back button and the swipe on a modal all refused until the start
// destination had resolved, so the alert's own Dismiss button did nothing until the app reached
// its first screen.
```

**After:**
```kotlin
// Nothing to change. Back on a RenderLayer.SYSTEM entry goes through whenever there is something
// beneath it, bootstrap or not, and reveals the loader the alert was raised over.
```

**Notes:** The refusal existed so that a back could not pull a screen out from under an
evaluation that is about to commit against it. A SYSTEM entry is not that screen: navigating to
one already bypasses the bootstrap wait, and the commit in flight applies deltas to the stack as it
is when it lands, so the entry leaving first is the same as it never having been raised. The loader
itself is still never backed out of, and a CONTENT screen or a normal modal beneath an evaluation
still waits, as before. The gate is all that changed: the entry's `dismissal` policy is applied
after it on every user path, so a `Dismissal.Blocking` alert still ignores the platform back and
a `DismissAction.Run` handler still runs in place of the pop. Before this the platform back handler
was disabled for the whole of bootstrap, so a back press with a blocking alert showing was handed
to the platform instead of being consumed.

---

### [BC-97] Clearing the back stack no longer re-runs a guard the app already passed

**Type:** Behavioural

**Grep:** `clearBackStack`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// Standing inside a guarded zone, resetting history and staying in it re-ran the guard, so an
// expensive guard flashed the loadingModal on an ordinary "back to home" button.
store.navigation {
    clearBackStack()
    navigateTo("home")
}
```

**After:**
```kotlin
// Nothing to change. The guard is skipped because the app is already inside the zone it protects,
// exactly as it is for a navigateTo() that keeps the stack.
store.navigation {
    clearBackStack()
    navigateTo("home")
}
```

**Notes:** A guard is skipped when the back stack the navigation starts from is already inside the
same protected zone, because passing the guard to get there is what earns the skip. That test used
to read the stack the navigation leaves behind, which is empty whenever the navigation clears, so
an in-app `clearBackStack()` looked identical to arriving from outside. It now reads the stack the
app actually navigated to. Two things still earn nothing, and both are unchanged: a deep link makes
its own case at the door however deep in the zone the app already is, and the stack the state is
constructed with was never navigated to, so bootstrap starts from an empty claim and so does the
first navigation out of a root `start()` that points into a guarded graph. A guard that must re-run
on every in-app entry regardless should say so through its own `cacheKey`, or live on the
destination rather than on the zone.

---

### [BC-98] A screen keeps its composition for as long as it is rendered

**Type:** Behavioural

**Grep:** `layout \{`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// A screen under a graph layout was disposed and composed again in the middle of its own life,
// once as a transition settled and once as the next screen animated in over it. Work that has to
// happen exactly once had to be moved out of the screen and into a module to survive.
graph("flow") {
    layout { content -> AppScaffold(content) }
    screens(FlowFirst, FlowSecond)
}

object FlowSecond : Screen {
    @Composable
    override fun Content(params: Params) {
        // Ran a second time a few hundred milliseconds after arriving.
        LaunchedEffect(Unit) { track("viewed") }
        // onDispose fired while the screen was still on screen.
        DisposableEffect(Unit) { onDispose { release() } }
        val draft = remember { mutableStateOf("") }
    }
}
```

**After:**
```kotlin
// Nothing to change. The same code now composes once and is disposed once, when the screen stops
// being rendered. remember, rememberScrollState, LaunchedEffect(Unit) and DisposableEffect all
// survive a transition settling and the arrival of the screen above.
```

**Notes:** Graph layouts used to be rendered in one of two places depending on whether the screens
on screen at that moment happened to share them, so a screen changed position in the composition
whenever the set of screens around it changed, and Compose rebuilt it. Layouts are now nested by
`buildLayoutTree` in one place: every screen sits under its own layout chain, and a layout two
screens have in common encloses both of them rather than being duplicated or hoisted. A screen's
path through the composition is a function of that screen alone, so nothing about its neighbours
moves it.

What plays a transition follows from the same nesting: the outermost layout enclosing only one
screen carries that screen's transition, so a graph that arrives as a unit still animates together
with its chrome, and steps taken inside a graph still animate underneath chrome that stays put.
The dismiss affordance is anchored the same way, at the outermost chrome that would leave with the
surface being dragged, so it sits above a sheet graph's own header and below chrome the revealed
screen keeps.

A screen that is no longer rendered is still disposed. Only the top two entries are composed, so
navigating forward twice disposes the first screen exactly as before.

---

### [BC-99] A start destination lambda that throws is reported instead of hanging silently

**Type:** Behavioural

**Grep:** `start(route =`
**File glob:** `**/*.kt`

**Before:**
```kotlin
rootGraph {
    start(route = { storeAccessor -> loadStartDestination() })
}
```

**After:**
```kotlin
rootGraph {
    start(route = { storeAccessor -> loadStartDestination() })
}
```

**Notes:** The DSL is unchanged, the runtime behaviour around it is not. A start destination lambda
that threw used to leave `NavigationState.isBootstrapping` set to `true` for the life of the store,
pinning the UI to the loading modal with nothing logged, because `NavigationAction.BootstrapComplete`
was only dispatched on the success path.

A lambda that throws with `crashScreen()` configured now completes bootstrap and dispatches the
crash screen, as any other logic crash does, so the store is no longer pinned. Without one, the
failure is reported through `ReaktivDebug.error` and navigation stays on the loading modal, because
there is no correct destination to invent, and it never lands on `notFoundScreen`, which is reserved
for routes that could not be resolved. Make sure a lambda that can fail either has a `crashScreen()`
or returns a destination of its own on failure.

Anything the lambda needs to wait for is the lambda's own business: it is a suspend function, so an
app that must not start loading until the device is usable can await that condition inside it.

---

### [BC-100] The dismiss handle is placed by the surface, not by what sits beneath it

**Type:** Behavioural

**Grep:** `showsDismissIndicator|dismissIndicatorBackground`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// Where the grab strip sat was decided by comparing the screen's graph layouts against those of
// whatever entry happened to sit beneath it on the back stack. Chrome the entry beneath did not
// also stand under counted as part of the arriving surface, so the strip was hoisted above that
// chrome and offset it. The same screen therefore offered its handle above the chrome when it was
// reached from outside it and inside the chrome when reached from a screen standing under it, and
// moved between the two while a transition was running.
graph("overlay") {
    layout { content -> OverlayScaffold(content) }
    screens(PickerScreen)
}

object PickerScreen : Screen {
    override val enterTransition = NavTransition.SlideUpBottom
}
```

**After:**
```kotlin
// The strip is now placed from the screen and the graph declarations alone. A screen dismissed on
// its own hoists its strip above the chrome enclosing it, which is where it sat before whenever the
// picker was reached from outside OverlayScaffold, and it now sits there whichever screen the
// picker was reached from. Declare the graph a presented surface when the drag should take the
// chrome too, and the strip moves above exactly that graph's layout for every step inside.
object OverlayGraph : Graph {
    override val route = "overlay"
    override val enterTransition = NavTransition.SlideUpBottom
    override val exitTransition = NavTransition.SlideOutBottom
}

graph(OverlayGraph) {
    layout { content -> OverlayScaffold(content) }
    screens(PickerScreen)
}
```

**Notes:** Only screens that present the handle are affected, meaning those whose `dismissal.swipe`
allows a dismiss (by default a vertical enter transition) or those inside a graph declaring one, and
only where a graph layout encloses them.

A graph presented as a sheet is unchanged in the ordinary case: its handle already sat above the
layout the graph declares, and it still does for every step taken inside it. It is also now correct
where it was not, namely when nothing sat beneath the graph or the entry beneath belonged to the
same graph, which used to drop the strip inside the graph's own chrome.

A screen-level sheet inside a graph layout keeps hoisting its strip above that layout, which is
where it sat whenever the screen was reached from outside the chrome. What changes is that it does
so every time rather than only then, so one screen no longer offers its handle in two places
depending on the route taken to it, and no longer moves it while a transition runs. Declare
`DismissIndicatorPlacement.Surface` on the screen to keep the strip inside the chrome instead, see
AD-120.

---

### [AD-118] A graph or screen can decline the grab handle and keep the drag

**Type:** Addition

**Grep:** `showsDismissIndicator`
**File glob:** `**/*.kt`

**Example:**
```kotlin
object CheckoutGraph : Graph {
    override val route = "checkout"
    override val enterTransition = NavTransition.SlideUpBottom
    override val exitTransition = NavTransition.SlideOutBottom
    override val showsDismissIndicator = false
}

object ComposerScreen : Screen {
    override val route = "composer"
    override val enterTransition = NavTransition.SlideUpBottom
    override val exitTransition = NavTransition.SlideOutBottom
    override val showsDismissIndicator = false
}
```

**Notes:** `showsDismissIndicator = false` turns off the pill and the strip reserved for it while
leaving the drag itself armed, so a vertically presented screen or graph keeps swipe to dismiss with
no grabber and no space taken above its content. To turn the gesture off as well, declare
`dismissal = Dismissal(swipe = DismissAction.Ignore)` instead.

`Graph.showsDismissIndicator` was declarable before but never read. It now decides for every step
taken inside the graph, because the graph is the surface a drag takes away. Nothing changes by
default: it derives from the graph's own `dismissal`, which allows the drag for any graph that can
be dragged.

Where the handle sits is a separate question, see BC-100.

---

### [AD-119] ContentInsets on Navigatable

**Type:** Addition

**Grep:** `contentInsets`
**File glob:** `**/*.kt`

**Example:**
```kotlin
object CameraScreen : Screen {
    override val route = "camera"
    override val enterTransition = NavTransition.Fade
    override val exitTransition = NavTransition.Fade
    override val contentInsets = ContentInsets.Fullscreen
}

object SettingsScreen : Screen {
    override val route = "settings"
    override val enterTransition = NavTransition.SlideInRight
    override val exitTransition = NavTransition.SlideOutLeft
    override val contentInsets = ContentInsets.SafeArea
}
```

**Notes:** Declares how far a screen's or modal's content is held clear of the window edges, applied
by the renderer around `Content` and inside the screen's transition, so the padding travels with the
screen rather than being a fixed frame it slides through.

`ContentInsets.Fullscreen` is the default and applies nothing, which is what every screen got before
this existed. `ContentInsets.SafeArea` pads clear of the system bars and the display cutout, so a
camera notch or a punch hole cannot cover the content. The IME is deliberately not included: a
screen that has to react to the keyboard usually wants to scroll rather than shrink.

The padding is applied with `windowInsetsPadding`, so it is consumed for everything the screen
composes. A screen that already pads itself keeps working, and `WindowInsets.safeDrawing` read
inside such a screen resolves to nothing left to pad rather than padding twice.

Nothing about insets changes for a screen that declares none, which is every screen that existed
before this. The grab strip reports the top inset it stands in only where the surface under it
declared `ContentInsets.SafeArea`, because that is the only case where the renderer would otherwise
pad for the status bar a second time. A screen handling its own insets keeps consuming
`WindowInsets.statusBars` by hand under the strip exactly as before, and a screen declaring
`SafeArea` no longer has to.

The strip reads that from the surface holding the grab affordance, so two surfaces standing under
one graph layout that disagree about their insets also disagree about what the strip reports while
one is animating over the other. Declare the same policy for the screens sharing a layout.

---

### [AD-120] DismissIndicatorPlacement on Navigatable and Graph

**Type:** Addition

**Grep:** `dismissIndicatorPlacement`
**File glob:** `**/*.kt`

**Example:**
```kotlin
object FiltersSheetScreen : Screen {
    override val route = "filters"
    override val enterTransition = NavTransition.SlideUpBottom
    override val exitTransition = NavTransition.SlideOutBottom
    override val dismissIndicatorPlacement = DismissIndicatorPlacement.Surface
}
```

**Notes:** Chooses where the grab strip is composed.
`DismissIndicatorPlacement.OutermostChrome` is the default on a screen and puts the strip above
every graph layout enclosing it, so a vertically presented screen offers the grabber at the top of
the window whatever the drag removes. That chrome is offset by the strip height while such a screen
is on top, and returns when it leaves.
`DismissIndicatorPlacement.Surface` puts it above exactly the chrome that leaves with the surface:
the layout of a graph presented as a sheet, or the screen's own content when the screen is dismissed
on its own and the graph layout around it stays. Declare it on a screen that should carry its handle
inside the chrome it was opened under.

`Surface` is the default on a graph, because the layout a presented graph declares is precisely the
chrome its drag takes away, and hoisting above an app scaffold standing outside the graph would
offset chrome the gesture never touches.

Declared by the surface the drag takes away, the same way `showsDismissIndicator` is: on the graph
for a graph presented as a sheet, where it decides for every step inside it, and on the screen
otherwise. Related: BC-100 for how placement is resolved, AD-118 for declining the handle outright.

---

### [AD-121] PopUpToTargetNotInBackStackException

**Type:** Addition

**Grep:** `PopUpToTargetNotInBackStackException`
**File glob:** `**/*.kt`

**Example:**
```kotlin
try {
    store.navigation { popUpTo<CheckoutScreen>() }
} catch (e: PopUpToTargetNotInBackStackException) {
    println("No ${e.targetRoute} entry in ${e.backStackPaths}")
}
```

**Notes:** popUpTo used to throw a plain RouteNotFoundException saying "No match found for route"
when the target was a valid route with no entry on the back stack. It now throws this subclass,
carrying the target and the current back stack paths. A target that is not a route in any graph
still throws a plain RouteNotFoundException. Existing catch blocks for RouteNotFoundException keep
working because this class extends it. Use the fallback parameter of popUpTo when the entry can
legitimately be absent.

---

### [BC-101] AnySerializer decodes fractions as Double and nested nulls as null

**Type:** Behavioural

**Grep:** `AnySerializer|StringAnyMap|getTyped<Float>`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// "lat" comes back as the Float 59.33459 and "tags" as listOf("a", "null")
val restored = Json.decodeFromString(AnySerializer, """{"lat":59.334591,"tags":["a",null]}""") as Map<*, *>
restored["lat"]
restored["tags"]
```

**After:**
```kotlin
// "lat" comes back as the Double 59.334591 and "tags" as listOf("a", null)
val restored = Json.decodeFromString(AnySerializer, """{"lat":59.334591,"tags":["a",null]}""") as Map<*, *>
restored["lat"]
restored["tags"]
```

**Notes:** A fractional number used to come back as a `Float`, so `59.334591` returned as
`59.33459` and `1e300` as `Infinity`. It now comes back as a `Double` with full precision. A `null`
nested in a list or map used to come back as the text `"null"` and now comes back as `null`. Whole
numbers are unchanged: an `Int` when they fit, otherwise a `Long`. A JSON `null` at the top level is
now reported as a `SerializationException` instead of becoming the text `"null"`, because the
serializer produces non-null values. Code that cast a restored value to `Float` should read it as a
`Number` or through `Params.getFloat`, which converts. This is what persisted navigation params,
DevTools replication and session restore all decode through.

---

### [BC-102] Typed navigation params are stored as their JSON and compare by value

**Type:** Behavioural

**Grep:** `withTyped|putTyped|SerializableParam|getTyped`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// getTyped returns null because the param was written as its toString() text
val params = Params.empty().withTyped("profile", Profile(id = 7, name = "Ada"))
val restored = json.decodeFromString(Params.serializer(), json.encodeToString(Params.serializer(), params))
restored.getTyped<Profile>("profile")
```

**After:**
```kotlin
// getTyped returns the Profile
val params = Params.empty().withTyped("profile", Profile(id = 7, name = "Ada"))
val restored = json.decodeFromString(Params.serializer(), json.encodeToString(Params.serializer(), params))
restored.getTyped<Profile>("profile")
```

**Notes:** A typed param used to be written as its `toString()` text, so it could never be read back
after persistence, DevTools replication or a browser reload, and `getTyped` returned `null`. It is
now written as the JSON its serializer produces, and `getTyped` decodes it again. `getTyped` also
converts numbers by the type asked for, so a `Long` that comes back as an `Int`, or a `Float` that
comes back as a `Double`, no longer throws `ClassCastException`. `getString` on a typed param returns
its JSON text instead of unreadable text. `SerializableParam` now compares by its value alone. It
used to include the serializer instance, so two navigations with the same `List` or `Map` param got
different `stableKey`s, which restarted the screen's lifecycle and defeated the "already the current
entry" check. A param whose serializer cannot encode it is still written as text, with a warning.

---

### [BC-103] put() in the navigation parameter builder keeps primitives as they are

**Type:** Behavioural

**Grep:** `navigateTo\(.*\) \{`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// currentFullPath is "stats/[SerializableParam(value=weekly, ...)]"
store.navigation {
    navigateTo("stats/{type}") { put("type", "weekly") }
}
```

**After:**
```kotlin
// currentFullPath is "stats/weekly"
store.navigation {
    navigateTo("stats/{type}") { put("type", "weekly") }
}
```

**Notes:** Inside the `navigateTo` parameter block, `put` wrapped every value in a
`SerializableParam`, including strings and numbers. `getString` then returned broken text, so the
example above produced a `currentFullPath` of `stats/[SerializableParam(value=weekly, ...)]` instead
of `stats/weekly`. `put` now stores `String`, `Int`, `Long`, `Double`, `Float` and `Boolean` as they
are, the same way `Params.withTyped` always has, and wraps only other types. Code that read
`params["type"] as SerializableParam<*>` should read the value directly or use `getTyped`.

---

### [BC-104] A screen declared inside intercept {} is guarded when reached by a concrete path

**Type:** Behavioural

**Grep:** `intercept\(`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// "user/31" skipped the guard, only the template "user/{id}" ran it
rootGraph {
    start(HomeScreen)
    intercept(guard = { store -> if (isSignedIn(store)) GuardResult.Allow else GuardResult.RedirectTo("login") }) {
        screens(ViewUserScreen)
    }
}
store.navigation { navigateTo("user/31") }
```

**After:**
```kotlin
// "user/31" and "user/{id}" both run the guard
rootGraph {
    start(HomeScreen)
    intercept(guard = { store -> if (isSignedIn(store)) GuardResult.Allow else GuardResult.RedirectTo("login") }) {
        screens(ViewUserScreen)
    }
}
store.navigation { navigateTo("user/31") }
```

**Notes:** This is a security fix. A screen or modal placed directly in an `intercept {}` block,
rather than in a graph inside it, is protected by a guard registered under its template path, for
example `user/{id}`. The guard lookup used the path exactly as requested, so a concrete path such as
`user/31` found no guard and the screen opened without one. The lookup now falls back to the
resolved screen's template when neither the requested path nor its graph has a guard, so the
concrete path is guarded the same way the template is. Screens in a guarded graph were never
affected, because their graph's guard was found either way. If a pending navigation was stored by
this guard, it keeps the concrete path it was asked for, so `resumePendingNavigation()` returns to
`user/31`. No code changes are needed, but an app that relied on reaching such a screen by a
concrete path without signing in will now be redirected.

---

### [BC-105] Path values are decoded once, and callers pass links in their encoded form

**Type:** Behavioural

**Grep:** `navigateDeepLink\(|\.path\b.*navigateDeepLink|getPath\(\)|uri\.path`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// A deep link to .../confirm/a%20b delivered the token "a%20b", and a "+" in a path became a space
val route = listOfNotNull(uri.path, uri.query?.let { "?$it" }).joinToString("")
store.navigateDeepLink(route)
```

**After:**
```kotlin
// The token is "a b", and a "+" in a path stays a "+"
val route = listOfNotNull(uri.encodedPath, uri.encodedQuery?.let { "?$it" }).joinToString("")
store.navigateDeepLink(route)
```

**Notes:** A value captured by a `{param}` in a route or in a deep link alias used to be handed over
exactly as it appeared in the string, so `%20` stayed `%20`. Every captured path value is now
decoded exactly once. A `+` in a path is a literal plus, as URLs define it, and only a `+` in the
query string still means a space. A `#fragment` is no longer part of the path or the last query
value. Pass links in their encoded form: on Android that is `Uri.encodedPath` and
`Uri.encodedQuery` rather than `getPath()` and `getQuery()`, which return already-decoded text that
would be decoded a second time. Values without `%` or `+`, such as ids, slugs and JWTs, are
unaffected.

---

### [AD-122] Route matching follows web router rules

**Type:** Addition

**Grep:** `route = "\{`
**File glob:** `**/*.kt`

**Example:**
```kotlin
object ArticleScreen : Screen {
    override val route = "{slug}"
    override val enterTransition = NavTransition.None
    override val exitTransition = NavTransition.None

    @Composable
    override fun Content(params: Params) {
        Text(params.getString("slug") ?: "")
    }
}

rootGraph {
    start(HomeScreen)
    screens(SettingsScreen, ArticleScreen)
}

store.navigation { navigateTo("settings") }
store.navigation { navigateTo("getting-started") }
```

**Notes:** A route may now start with a placeholder, such as `{slug}` or `{lang}/home`. Those
templates never matched before. When more than one parameterized route matches a path, the one with
a static segment earliest wins, so `en/{page}` beats `{lang}/home` for `en/home`. A route without
placeholders always wins over a parameterized one, so `settings` above still opens
`SettingsScreen`. Params are named from the whole template, and a segment can mix text and a
placeholder, such as `item-{id}`. Two parameterized routes of the same shape, such as `user/{id}`
and `user/{uid}`, now log a warning when the module is built, because a concrete path can only
reach the first. Related: BC-105 for how captured values are decoded.

---

### [BC-106] A concrete path names one back stack entry, not the newest entry of its screen

**Type:** Behavioural

**Grep:** `popUpTo\(|dismissModal\(|clearAllModals\(`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// Stack: start, player/1, stats, player/2, stats
// popUpTo("player/1") landed on player/2, the newest entry of that screen
store.navigation { popUpTo("player/1") }
```

**After:**
```kotlin
// Stack: start, player/1, stats, player/2, stats
// popUpTo("player/1") lands on player/1
store.navigation { popUpTo("player/1") }
```

**Notes:** `popUpTo` first looks for an entry whose `location` is the path it was given, so a
concrete path such as `player/1` or `user/John%20Doe` pops to exactly that entry. A template
(`player/{id}`), a screen type (`popUpTo<PlayerScreen>()`) or a short route still pops to the newest
matching entry, as before. `dismissModal(entry)` and `clearAllModals()` pop by location too, so they
remove the entry they were given instead of the newest modal built from the same template.

Two related behaviours change with it. In `navigation { navigateTo("player/3"); popUpTo("stats") }`,
the entry you navigated to used to be dropped when another entry of the same screen (for example
`player/1`) survived the pop. It is now kept, because it is a different entry. A short route that is
also the full path of a root screen, such as `settings`, now pops to that root screen even when a
nested screen with the route `settings` sits higher in the stack. Pass the nested screen's full path
to reach it.

---

### [BC-107] Replacing an entry with another entry of the same screen animates

**Type:** Behavioural

**Grep:** `replaceCurrent = true`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// Replacing users/42 with users/43 swapped the content with no transition
store.navigation { navigateTo("users/43", replaceCurrent = true) }
```

**After:**
```kotlin
// The screen's transition plays, because users/43 is a different entry
store.navigation { navigateTo("users/43", replaceCurrent = true) }
```

**Notes:** The animation decision treated two entries as the same when they had the same template
path and stack position, so moving from one value of a path param to another at the same depth
never animated. It now compares locations. Entries whose path params are equal and only other params
differ are still treated as the same entry. Set `NavTransition.None` on the screen if the swap
should stay instant.

---

### [AD-123] NavigationEntry.location and assertCurrentLocation

**Type:** Addition

**Grep:** `\.location\b|assertCurrentLocation`
**File glob:** `**/*.kt`

**Example:**
```kotlin
store.navigation { navigateTo("user/John%20Doe") }

val state = store.selectState<NavigationState>().first()
val location = state.currentEntry.location
val template = state.currentEntry.path
val readable = state.currentFullPath

reaktivTest(navigationModule) {
    store.navigation { navigateTo("user/John%20Doe") }
    assertCurrentLocation("user/John%20Doe")
    assertCurrentPath("user/{id}")
}
```

**Notes:** `location` is the entry's concrete path with every path param filled in and encoded,
here `user/John%20Doe`. It is derived from `path` and `params`, never stored. `path` keeps meaning the
template, `user/{id}`, and `currentFullPath` keeps its readable form, `user/John Doe`, for display
and breadcrumbs. Navigating to a location lands on the same screen with the same path params, so it
is the value to keep when you want to come back to an exact entry, for example with `popUpTo`. An
entry missing a path param keeps the literal `{name}` in its location. `assertCurrentLocation` in
`reaktiv-test-navigation` checks it. Related: BC-106.

---

### [BC-108] Navigating to a screen without all of its path params throws

**Type:** Behavioural

**Grep:** `navigateTo\(".*\{|navigateTo<`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// Succeeded, and currentFullPath read "home/leaderboard/player/{playerId}"
store.navigation { navigateTo("home/leaderboard/player/{playerId}") }
```

**After:**
```kotlin
store.navigation { navigateTo(PlayerProfileScreen, "playerId" to 7) }
```

**Notes:** A navigation whose destination route has a `{param}` with no value now throws
`MissingPathParamsException`, which names the path and the missing keys, instead of landing on an
entry whose path still contained the placeholder. The value can come from the path itself
(`home/leaderboard/player/7`), from the query string, from `params(...)`, from the parameter block, or
from the new `navigateTo(screen, "key" to value)` form. A pending navigation resumed after a guard is
checked the same way. Parents synthesized under a deep link are not checked. Search for navigations
to parameterized screens that relied on the placeholder staying in place and pass the value.

---

### [AD-124] Navigate to a screen and build its location from the screen object

**Type:** Addition

**Grep:** `navigateTo\([A-Za-z]+Screen, "|locationOf\(`
**File glob:** `**/*.kt`

**Example:**
```kotlin
object PlayerProfileScreen : Screen {
    override val route = "player/{playerId}"
    override val enterTransition = NavTransition.SlideInRight
    override val exitTransition = NavTransition.SlideOutLeft

    @Composable
    override fun Content(params: Params) {
        Text("Player ${params.getString("playerId")}")
    }
}

store.navigation { navigateTo(PlayerProfileScreen, "playerId" to 7) }

store.navigation {
    navigateTo(PlayerProfileScreen) { put("playerId", 7) }
}

val link = store.locationOf(PlayerProfileScreen, "playerId" to 7)
```

**Notes:** Callers no longer write the graph path by hand. `navigateTo(screen, "key" to value)`
resolves the screen's full path from the graph and fills its path params, so moving the screen to
another graph needs no change at the call site. Values may be strings or numbers, and any value not
named in the route stays an ordinary param. The block form takes the same parameter builder as
`navigateTo(path) { }`. `locationOf` on `StoreAccessor` and `NavigationModule` returns the encoded
location the navigation would land on, here `home/leaderboard/player/7`, which is the same string as
the entry's `location` afterwards. It throws `MissingPathParamsException` when a path param has no
value and `RouteNotFoundException` when the screen is not registered. Path params are plain strings,
as in every web router, and objects never go in a location. A path param given as a number is stored
as its text, so `params["playerId"]` reads `"7"` whether the screen was reached from its object, a
path, a deep link or a browser reload. Related: BC-108, AD-123.

---

### [BC-109] Parents synthesized under a deep link receive the link's path values

**Type:** Behavioural

**Grep:** `navigateDeepLink\(|synthesizeBackstack = true`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// Deep link to user/42/edit gave the stack splash, user/{id} with no id, user/42/edit
store.navigateDeepLink("user/42/edit")
```

**After:**
```kotlin
// The stack is splash, user/42, user/42/edit, and the parent has id = "42"
store.navigateDeepLink("user/42/edit")
```

**Notes:** When a deep link, or any navigation with `synthesizeBackstack = true`, builds the screens
beneath its destination, a parent whose route has path params used to be created with no params,
so going back landed on a screen that could not render its content. A parent now takes its values
from the matching part of the destination's location, so `user/42/edit` puts `user/42` beneath it.
Which parents are synthesized is unchanged. Only their params are filled in.

---

### [BC-110] A navigation block that only goes back or dismisses a modal never waits

**Type:** Behavioural

**Grep:** `navigation \{ navigateBack\(\) \}|navigation \{ dismissModal\(\) \}`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// Queued behind a navigation still evaluating its guard, and could pop while the loading modal showed
store.navigation { navigateBack() }
```

**After:**
```kotlin
// Runs at once, and is refused while bootstrap or an evaluation is in flight, like store.navigateBack() was
store.navigation { navigateBack() }
```

**Notes:** A `navigation { }` block whose only operation is `navigateBack()` or `dismissModal()` now
behaves exactly like the old `store.navigateBack()` and `store.dismissModal()` shortcuts. It does not
wait for a navigation that is still evaluating a guard. It follows the same rule the platform back
button follows: nothing happens at the root, while bootstrap is unresolved, while an evaluation is in
flight, or while a loading modal is on top. `navigateBack(expectedTopKey)` changes nothing when the
top entry is not the one named. A block with more than one operation keeps its current behaviour and
runs as one transaction behind any navigation in flight. This is what lets the shortcuts in AD-125 be
replaced mechanically without a change in behaviour.

---

### [BC-111] NavigationOperation and NavigationStep gain members

**Type:** Breaking

**Grep:** `NavigationOperation\.|NavigationStep\(`
**File glob:** `**/*.kt`

**Before:**
```kotlin
when (step.operation) {
    NavigationOperation.Navigate, NavigationOperation.Replace -> handleForward(step)
    NavigationOperation.Back, NavigationOperation.PopUpTo -> handleBackward(step)
    NavigationOperation.ClearBackStack, NavigationOperation.ResumePending -> handleReset(step)
}
```

**After:**
```kotlin
when (step.operation) {
    NavigationOperation.Navigate, NavigationOperation.Replace -> handleForward(step)
    NavigationOperation.Back, NavigationOperation.PopUpTo -> handleBackward(step)
    NavigationOperation.ClearBackStack, NavigationOperation.ResumePending -> handleReset(step)
    NavigationOperation.DismissModal, NavigationOperation.ClearModals -> handleBackward(step)
    NavigationOperation.DeepLink -> handleReset(step)
}
```

**Notes:** `NavigationOperation` has three new values for the operations added in AD-125, so an
exhaustive `when` over it no longer compiles until they are handled. `NavigationStep` has a new
`expectedTopKey` property with a default, which keeps source calls compiling but changes the
constructor signature for code compiled against an older release. Both types describe the inside of
a `navigation { }` block, so most apps never touch them.

---

### [AD-125] The navigation block covers every single-operation shortcut

**Type:** Replaces-deprecated

**Grep:** `navigation \{`
**File glob:** `**/*.kt`

**Replaces:** the single-operation `StoreAccessor` extensions `navigateBack`, `navigate`,
`navigate<T>`, `presentModal<T>`, `dismissModal`, `clearAllModals` and `navigateDeepLink`, which are
now deprecated.

**Example:**
```kotlin
store.navigation { navigateBack() }
store.navigation { navigateTo("profile", params) }
store.navigation { navigateTo<SettingsScreen>(params) }
store.navigation { navigateTo<InviteModal>() }
store.navigation { dismissModal() }
store.navigation { dismissModal(modalEntry) }
store.navigation { clearAllModals() }
store.navigation { navigateDeepLink("workspace/invite/abc123") }
```

**Notes:** `navigation { }` is the one way to navigate. Each deprecated shortcut carries a
`ReplaceWith`, so the IDE rewrites `store.navigateBack()` to `store.navigation { navigateBack() }`
and the same for the others, and the rewrite behaves identically (BC-110). The new block operations
are `navigateTo(path, params)`, `navigateTo<T>(params)`, `navigateBack(expectedTopKey)`,
`dismissModal()`, `dismissModal(entry)`, `clearAllModals()` and `navigateDeepLink(route, params)`.
`navigateDeepLink` replaces the whole back stack, so it must be the only operation in its block,
and a block that mixes it with other operations throws `IllegalArgumentException`. `dismissModal`,
`clearAllModals` and `navigateBack` can also be combined with other operations in one block, in
which case they run as part of that transaction. `presentModal<T> { ... }` with a config block has no
mechanical replacement: move the config operations into the same `navigation { }` block after
`navigateTo<T>()`. The deprecated shortcuts keep working and are removed in a later release.
Related: BC-110, BC-111.

---

### [BC-112] A modal's underlying screen is derived from the back stack

**Type:** Behavioural

**Grep:** `activeModalContexts|modalContext|navigatedAwayToRoute`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// Stack workspace, notification (modal), videos
store.navigation { navigateBack() }
store.navigation { navigateBack() }
// Showed the notification modal a second time, and a third back was needed to reach workspace
```

**After:**
```kotlin
// Stack workspace, notification (modal), videos
store.navigation { navigateBack() }
store.navigation { navigateBack() }
// Shows the notification modal over workspace, then workspace
```

**Notes:** The screen a modal is shown over used to be remembered in a map that navigation kept
rewriting, so it could fall out of step with the back stack. Going back twice after leaving a modal
re-opened it, dismissing a modal that a screen covered brought it back on the next back, and
replacing a modal on top left its record behind. It is now always the last screen below the modal
in the back stack, which is what the record held when the modal was opened. Every stack now shows
the modals it contains and nothing else. `NavigationState.activeModalContexts` is still filled in,
now from the back stack, keyed by each modal's path. `NavigationAction.Navigate.modalContext` is
ignored and deprecated, and `ModalContext.navigatedAwayToRoute` is always null and deprecated.

---

### [BC-113] popUpTo animates as a pop

**Type:** Behavioural

**Grep:** `popUpTo\(`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// Stack home, cart, shipping, payment. Popping to home played the push animation
store.navigation { popUpTo("home") }
```

**After:**
```kotlin
// The pop animation plays, the same one navigateBack() plays
store.navigation { popUpTo("home") }
```

**Notes:** A `popUpTo` that removes entries and navigates nowhere new is now a backward navigation,
so it plays the pop transitions: the revealed screen enters with its pop enter transition and the
removed screen leaves with its pop exit. It used to play the push transitions whenever the target was
the bottom of the stack. A `popUpTo` that follows a `navigateTo` in the same block, which re-adds the
navigated entry on top, still animates forward. The renderer and the timing the navigation waits
for before returning now use the same rule, taken from the last back-stack change in the block, so
a block such as `navigateBack(); navigateTo("x")` no longer times a pop while it renders a push.

---

### [BC-114] Every user back follows the same dismissal rules

**Type:** Behavioural

**Grep:** `rememberNavigationChrome|dismissal|onDismissRequest`
**File glob:** `**/*.kt`

**Before:**
```kotlin
object EditorScreen : Screen {
    override val route = "editor"
    override val enterTransition = NavTransition.SlideInRight
    override val exitTransition = NavTransition.SlideOutLeft
    override val dismissal = Dismissal(back = DismissAction.Run { confirmDiscard() })

    @Composable
    override fun Content(params: Params) {
        // The toolbar back button popped the editor without asking, only system back asked
        val chrome = rememberNavigationChrome()
        IconButton(onClick = { chrome.onBack?.invoke() }) { Icon(Icons.Default.ArrowBack, null) }
    }
}
```

**After:**
```kotlin
object EditorScreen : Screen {
    override val route = "editor"
    override val enterTransition = NavTransition.SlideInRight
    override val exitTransition = NavTransition.SlideOutLeft
    override val dismissal = Dismissal(back = DismissAction.Run { confirmDiscard() })

    @Composable
    override fun Content(params: Params) {
        // The toolbar back button asks too
        val chrome = rememberNavigationChrome()
        IconButton(onClick = { chrome.onBack?.invoke() }) { Icon(Icons.Default.ArrowBack, null) }
    }
}
```

**Notes:** System back, predictive back, the edge swipe, the swipe to dismiss, a tap outside a modal
and the toolbar back from `rememberNavigationChrome()` now reach one decision. Two things change as a
result. The toolbar back used to pop directly, ignoring `DismissAction.Ignore` and
`DismissAction.Run`. It now honours them like system back. System back used to read only the
screen's own policy. When it would leave a presented graph, the graph's `dismissal.back` now applies
first, as it already did for gestures. A tap outside a modal is also refused while bootstrap or a
guard evaluation is in flight, as back is. A back your own code asks for, with
`navigation { navigateBack() }`, is not a user gesture and still pops without consulting the policy.

---

### [BC-115] A cold-start deep link that does not land falls back to the start destination

**Type:** Behavioural

**Grep:** `navigateDeepLink\(`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// With a dynamic start and a guard that rejects the link, the app stayed on the loading modal
store.navigation { navigateDeepLink("admin") }
```

**After:**
```kotlin
// The app lands on the start destination its start { } picks
store.navigation { navigateDeepLink("admin") }
```

**Notes:** A deep link that arrives while the app is still starting takes over bootstrap, so the start
destination is not navigated to on its own. When the link then led nowhere, because a guard
rejected it or its navigation threw, nothing replaced the placeholder, and an app with a dynamic
`start { }` stayed on its loading modal for good. The default bootstrap now runs in that case, so the
app lands where it would have without the link. An exception from the link is still thrown to the
caller after the fallback. A link that a guard redirects, or that lands normally, is unaffected, and
so is a link that arrives after startup.

---

### [AD-126] The sensitive key list lives in reaktiv-core

**Type:** Replaces-deprecated

**Grep:** `DEFAULT_SENSITIVE_KEYS|isSensitiveKey`
**File glob:** `**/*.kt`

**Replaces:** `io.github.syrou.reaktiv.introspection.DEFAULT_SENSITIVE_KEYS`, which is now deprecated
and points at the core list.

**Example:**
```kotlin
import io.github.syrou.reaktiv.core.util.DEFAULT_SENSITIVE_KEYS
import io.github.syrou.reaktiv.core.util.isSensitiveKey

val redactor = sensitiveKeyRedactor(keys = DEFAULT_SENSITIVE_KEYS + "pin")

isSensitiveKey("accessToken")
isSensitiveKey("session-pin", DEFAULT_SENSITIVE_KEYS + "pin")
```

**Notes:** The list of key names treated as secrets moved from `reaktiv-introspection` to
`io.github.syrou.reaktiv.core.util`, so navigation can apply the same rule when it decides which params
may appear in a URL or be written to browser history. `isSensitiveKey` applies the matching rule the
redactor has always used: case and `_` and `-` are ignored, and a key matches when it contains a
listed name. The introspection constant keeps working and forwards to the core list.

---

### [BC-116] NavigationAction gains Traverse

**Type:** Breaking

**Grep:** `is NavigationAction\.`
**File glob:** `**/*.kt`

**Before:**
```kotlin
val label = when (action) {
    is NavigationAction.Navigate -> "push"
    is NavigationAction.Back, is NavigationAction.PopUpTo -> "pop"
    else -> "other"
}
val isStackChange = action is NavigationAction.Navigate || action is NavigationAction.Back ||
    action is NavigationAction.Replace || action is NavigationAction.PopUpTo ||
    action is NavigationAction.ClearBackstack
```

**After:**
```kotlin
val label = when (action) {
    is NavigationAction.Navigate -> "push"
    is NavigationAction.Back, is NavigationAction.PopUpTo -> "pop"
    is NavigationAction.Traverse -> if (action.direction == TraverseDirection.Back) "pop" else "push"
    else -> "other"
}
val isStackChange = action is NavigationAction.Navigate || action is NavigationAction.Back ||
    action is NavigationAction.Replace || action is NavigationAction.PopUpTo ||
    action is NavigationAction.ClearBackstack || action is NavigationAction.Traverse
```

**Notes:** `NavigationAction` has a new subclass, `Traverse` (AD-127), so an exhaustive `when` over
`NavigationAction` without an `else` branch no longer compiles until it is handled. Code that lists
the stack-changing actions by hand, for example a middleware or an analytics hook that reacts to
`lastNavigationAction`, should add `Traverse` to that list, or it will miss changes that arrive from
outside the app such as a browser back or forward. Nothing dispatches `Traverse` yet on Android, iOS
or desktop.

---

### [AD-127] Traverse sets the whole back stack in one step

**Type:** Addition

**Grep:** `NavigationAction\.Traverse|TraverseDirection|TraversePresentation`
**File glob:** `**/*.kt`

**Example:**
```kotlin
import io.github.syrou.reaktiv.navigation.NavigationAction
import io.github.syrou.reaktiv.navigation.NavigationState
import io.github.syrou.reaktiv.navigation.TraverseDirection
import io.github.syrou.reaktiv.navigation.TraversePresentation

store.selectState<NavigationState>().collect { state ->
    val action = state.lastNavigationAction
    if (action is NavigationAction.Traverse) {
        val wentBack = action.direction == TraverseDirection.Back
        val browserAnimated = action.presentation == TraversePresentation.AlreadyPresented
        analytics.track("traverse", mapOf("back" to wentBack, "animated" to !browserAnimated))
    }
}
```

**Notes:** `Traverse` replaces the back stack with `entries` in one reducer step. It is how the
navigation module applies a change that happened outside the app, such as a browser back, forward or
history menu jump, so it is dispatched by the library and has no public constructor. `direction` says
which way the renderer animates, and `presentation` is `AlreadyPresented` when the platform has
already played its own transition, in which case the destination is shown at rest with no enter or
exit animation. Entries that are in both the old and the new stack keep their lifecycle, and only the
dropped entries are removed. A SYSTEM layer entry on top of the old stack stays on top, and an active
scrub is cleared. When `expectedTopKey` is set and no longer matches the top entry, the action changes
nothing. Related: BC-116.

---

### [BC-117] Browser history is on by default for wasm apps in a top-level window

**Type:** Behavioural

**Grep:** `ComposeViewport|createNavigationModule`
**File glob:** `**/*.kt`

**Before:**
```kotlin
val navigation = createNavigationModule {
    rootGraph {
        start(HomeScreen)
        screens(HomeScreen, ProfileScreen)
    }
}
```

**After:**
```kotlin
val navigation = createNavigationModule {
    browserHistory { mode = BrowserHistoryMode.Off }
    rootGraph {
        start(HomeScreen)
        screens(HomeScreen, ProfileScreen)
    }
}
```

**Notes:** A wasm app running in a top-level browser window now keeps the address bar in step with
navigation, writes one browser history entry per navigation, follows the browser back and forward
buttons, restores the exact stack and params on reload, and opens a shared link on the screen it
names. Clean path URLs are used by default (`/profile/7`), so the server must answer every app path with
the app's page (see AD-128). Add `browserHistory { mode = BrowserHistoryMode.Off }`
to keep the previous behaviour, which is the "After" shown above. Two things are visible on the first
frame: a static root now opens on a blank placeholder while the browser location resolves, instead
of rendering its start screen first, and `NavigationState.isBootstrapping` stays `true` until that
location has landed. An app embedded in an iframe is unaffected unless it sets
`mode = BrowserHistoryMode.Always`. Android, iOS and desktop are unaffected. Related: AD-128, AD-129.

---

### [BC-118] Dismissing a modal while another navigation lands keeps that navigation

**Type:** Behavioural

**Grep:** `dismissModal\(\)`
**File glob:** `**/*.kt`

**Before:**
```kotlin
launch { store.navigation { dismissModal() } }
launch { store.navigation { navigateTo("upsell") } }
```

**After:**
```kotlin
launch { store.navigation { dismissModal() } }
launch { store.navigation { navigateTo("upsell") } }
```

**Notes:** No code change is needed. When the modal on top was dismissed while another navigation
committed a screen above it, the dismissal used to pop that new screen and leave the modal showing.
The dismissal now removes the modal it was aimed at and keeps whatever landed on top of it.

---

### [AD-128] browserHistory configures browser history for wasm apps

**Type:** Addition

**Grep:** `browserHistory \{`
**File glob:** `**/*.kt`

**Example:**
```kotlin
import io.github.syrou.reaktiv.navigation.history.BrowserHistoryMode
import io.github.syrou.reaktiv.navigation.history.UrlStyle

val navigation = createNavigationModule {
    browserHistory {
        urlStyle = UrlStyle.Path
        basePath = "/app/"
        mode = BrowserHistoryMode.TopLevelOnly
    }
    rootGraph {
        start(HomeScreen)
        screens(HomeScreen, ProfileScreen)
    }
}
```

**Notes:** `urlStyle` chooses between clean paths (`UrlStyle.Path`, the default) and hash URLs
(`UrlStyle.Hash`). Paths need the server to answer every app path with the app's page, for example
nginx `try_files $uri $uri/ /index.html` or `historyApiFallback = true` for the Kotlin dev server in
`webpack.config.d/devServer.js`. Without that a reload or a shared link gets a 404 from the server. In
path mode the whole query string belongs to the screen. Hash URLs work on any static host, including
ones that cannot rewrite such as GitHub Pages, and leave the page's own query string alone because
the app only owns the part after `#`. Prefer paths when signing in through OAuth, since providers
often refuse redirect addresses containing `#`. `basePath` is the path the app is served under. It defaults to the path of `document.baseURI`,
so a `<base href>` in the page is usually enough. `mode` is `TopLevelOnly` by default, which leaves
iframes alone, `Always` binds inside an iframe too and throws if another store on the page already owns
the browser history, and `Off` disables it. Only one store per page drives the browser history. The
config has no effect on Android, iOS or desktop. Related: BC-117, AD-129.

---

### [AD-129] hiddenUrlParams keeps chosen params out of the address bar

**Type:** Addition

**Grep:** `hiddenUrlParams`
**File glob:** `**/*.kt`

**Example:**
```kotlin
object SearchScreen : Screen {
    override val route = "search"
    override val enterTransition = NavTransition.SlideInRight
    override val exitTransition = NavTransition.SlideOutLeft
    override val hiddenUrlParams = setOf("draftQuery")

    @Composable
    override fun Content(params: Params) {
        SearchUi(params.getString("draftQuery"))
    }
}
```

**Notes:** Simple params (strings, numbers and booleans) that are not path params appear in the URL as
query parameters by default. Keys listed in `hiddenUrlParams` stay out of the URL but are still kept in
the browser history entry, so back, forward and reload restore them. Keys on the sensitive key list
(AD-126), such as tokens and passwords, never appear in the URL or in the history entry, with or without
this setting. Related: AD-128.

---

### [BC-119] Back gestures on the web leave the edges and the mouse to the browser

**Type:** Behavioural

**Grep:** `NavigationRender\(`
**File glob:** `**/*.kt`

**Before:**
```kotlin
NavigationRender()
```

**After:**
```kotlin
NavigationRender()
```

**Notes:** No code change is needed. In a wasm app a mouse drag no longer starts a back swipe, since
desktop browsers already have back buttons, keys and trackpad gestures. On touch devices, detected with
the `(pointer: coarse)` media query, the edge swipe is left to the browser, because iOS Safari and
Android Chrome already navigate back from the screen edge, and the full screen swipe ignores drags that
start within 32dp of the edge. A drag that starts further in still goes back as before. Android, iOS
and desktop behave exactly as they did.

---

### [AD-130] documentTitle sets the page title from the current screen

**Type:** Addition

**Grep:** `documentTitle =`
**File glob:** `**/*.kt`

**Example:**
```kotlin
val navigation = createNavigationModule {
    browserHistory {
        documentTitle = { title -> if (title == null) "My app" else "$title - My app" }
    }
    rootGraph {
        start(HomeScreen)
        screens(HomeScreen, ProfileScreen)
    }
}
```

**Notes:** While browser history is active, `NavigationRender` sets `document.title` from the
`titleResource` of the screen or modal the address bar names, so the browser tab and the history menu
show meaningful names. System layer entries such as alerts never change the title. The formatter
receives `null` for a screen without a title, and returning `null` leaves the current title alone.
The default passes the screen title through unchanged. Related: AD-128.

---

### [AD-131] A pending navigation survives leaving the page on the web

**Type:** Addition

**Grep:** `PendAndRedirectTo|resumePendingNavigation`
**File glob:** `**/*.kt`

**Example:**
```kotlin
intercept(guard = { store ->
    if (store.selectState<AuthState>().value.signedIn) GuardResult.Allow
    else GuardResult.PendAndRedirectTo(LoginScreen)
}) {
    graph("account") {
        start(AccountScreen)
        screens(AccountScreen, OrdersScreen)
    }
}

store.navigation {
    clearBackStack()
    resumePendingNavigation()
}
```

**Notes:** While browser history is active, the pending navigation a guard records is also kept in the
tab's `sessionStorage`. A sign in flow that leaves the page, such as an OAuth redirect, therefore
returns to an app that still knows where the visitor was going, and `resumePendingNavigation()` lands
there as it would without the round trip. Params and metadata whose keys look like secrets are not
kept, so carry such values through the sign in flow itself. Resuming, clearing the pending navigation
or resetting the store removes the stored copy. Other platforms are unaffected. Related: AD-128.

---
### [BC-120] Uncaught browser errors are captured as crashes on wasm

**Type:** Behavioural

**Grep:** `installCrashHandler|createToolingModule`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// wasmJs: CrashHandler.install() did nothing, so an exception thrown from a click handler
// or a rejected promise never reached the session or DevTools
createToolingModule(config, PlatformContext())
```

**After:**
```kotlin
// wasmJs: the same call now listens for window error and unhandledrejection events and
// reports each one to the session as an UNCAUGHT crash
createToolingModule(config, PlatformContext())

// opt out as on every other platform
createToolingModule(config.copy(installCrashHandler = false), PlatformContext())
```

**Notes:** `installCrashHandler` defaults to `true`, so every wasm app with the tooling module now
captures uncaught browser errors. The page keeps running after such an error, so unlike Android and
iOS nothing is written to disk. The crash shows up in the live DevTools stream and in the next export.
Installing again, for example after a store reset, reports to the newest capture without adding a
second set of listeners. Crashes inside store coroutines are still reported through the store crash
listener as before. Related: AD-134.

---

### [BC-121] The DevTools server keeps a client that reconnects under the same id

**Type:** Behavioural

**Grep:** `DevToolsServer.start|runDevToolsServer`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// A client reconnected with the same clientId before the server noticed its old socket
// closing. The late close then unregistered the new connection, and the device vanished
// from the client list while it was still connected and publishing.
```

**After:**
```kotlin
// A socket closing only unregisters the client when it is still that client's current
// connection, so the reconnected device stays listed.
```

**Notes:** This matters most for web clients using `browserIntrospectionConfig`, which keeps the
same client id across a page reload, and for automatic reconnects. `ClientManager.unregisterClient`
keeps its old behaviour for callers that remove a client explicitly. A publisher that reconnects
under its own id also keeps the publisher role, where it used to be demoted to unassigned because
"a publisher already exists" (itself). Another client still cannot take the role on its own.
Related: AD-132.

---

### [AD-132] browserIntrospectionConfig names a browser tab as a DevTools device

**Type:** Addition

**Grep:** `browserIntrospectionConfig`
**File glob:** `**/*.kt`

**Example:**
```kotlin
fun main() {
    val store = createStore {
        module(
            createToolingModule(
                config = browserIntrospectionConfig(appVersion = "1.4.0"),
                platformContext = PlatformContext()
            ) {
                install(DevToolsService(DevToolsConfig(serverUrl = devToolsServerUrlFromPage())))
            }
        )
    }
}
```

**Notes:** wasmJs only. Returns an `IntrospectionConfig` whose client name reads like
`Chrome 140 on Windows`, whose platform is `Web` (so the DevTools device list shows the web icon), and
whose metadata carries the operating system and the browser locale. The client id is kept in the tab's
`sessionStorage` and reused only when the page is reloaded, so a reload stays the same device while a
new tab or a duplicated tab becomes a new one. Use `copy()` to change any other setting, for example
`browserIntrospectionConfig().copy(maxActions = 500)`. Related: AD-133, BC-121.

---

### [AD-133] devToolsServerUrlFromPage reads the DevTools server from the page address

**Type:** Addition

**Grep:** `devToolsServerUrlFromPage`
**File glob:** `**/*.kt`

**Example:**
```kotlin
val serverUrl = devToolsServerUrlFromPage()

createToolingModule(browserIntrospectionConfig(), PlatformContext()) {
    install(
        DevToolsService(
            DevToolsConfig(
                serverUrl = serverUrl,
                autoConnect = serverUrl != null,
                defaultRole = ClientRole.PUBLISHER
            )
        )
    )
}
```

**Notes:** wasmJs only. Open the app as `https://my.app/?devtools=192.168.1.20:8090` (or with a full
`ws://` or `wss://` URL) and the function returns the websocket URL to connect to. A bare host and
port gets `ws://` (or `wss://` on an https page) and the `/ws` path. The value is kept in the tab's
`sessionStorage`, so it survives reloads and in-app navigation that rewrites the address. An empty
`?devtools=` forgets it, and without the parameter or a stored value the function returns `null`.
Pass another name to read a different parameter. In hash mode put the parameter before the `#`. In path
mode the parameter also becomes a param of the first screen and leaves the address on the next navigation,
which the stored copy covers.
Related: AD-132.

---

### [AD-134] Session exports download in the browser

**Type:** Addition

**Grep:** `exportSessionToDownloads|exportCrashSessionToDownloads|SessionFileExport|gzipCompress`
**File glob:** `**/*.kt`

**Example:**
```kotlin
Button(onClick = {
    scope.launch {
        val fileName = store.selectLogic<ToolingLogic>().exportSessionToDownloads()
        snackbarHostState.showSnackbar("Downloaded $fileName")
    }
}) {
    Text("Export session")
}
```

**Notes:** On wasmJs `SessionFileExport.saveToDownloads` used to throw and `gzipCompress` and
`gzipDecompress` threw as well, so no export path worked in a browser. The browser now downloads the
gzipped session under its suggested file name, and the function returns that name (the browser picks
the folder). It throws `UnsupportedOperationException` when there is no document to download from, for
example in a worker. Compression runs through the browser's `CompressionStream`. The download is typed
from the file extension (`.gz`, `.json`, `.xml`, anything else as `application/octet-stream`), so a
name without an extension such as `apple-app-site-association` is saved exactly as given. Related:
BC-120.

---

### [BC-122] The DevTools UI attaches to a publisher that was already running

**Type:** Behavioural

**Grep:** `runDevToolsServer|DevToolsService`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// Start a publisher (for example a web app opened with ?devtools=...), then open the DevTools UI.
// The UI listed the device as publishing but never became its orchestrator, so no history arrived
// and it kept showing "Waiting for a publisher" until the publisher reconnected.
```

**After:**
```kotlin
// The UI attaches as orchestrator as soon as it sees itself registered while a publisher is
// running, and the publisher sends its session history as it does when it connects after the UI.
```

**Notes:** Only the order changed what happened. Opening the UI first and connecting the device
afterwards always worked. Selecting a publisher in the Devices pane now goes through the same attach
step. Related: AD-133.

---

### [AD-135] linkMap and openLink describe and open every place the app can navigate to

**Type:** Addition

**Grep:** `linkMap()|openLink(`
**File glob:** `**/*.kt`

**Example:**
```kotlin
val navigation = createNavigationModule {
    rootGraph {
        start(HomeScreen)
        screens(HomeScreen, ProfileScreen)
    }
}

val map: NavigationLinkMap = navigation.linkMap()
map.routes
    .filter { it.access == LinkAccess.Linkable }
    .forEach { println("${it.path} opens ${it.screen}") }

val outcome = store.openLink("profile/{userId}", mapOf("userId" to "42"))
when (outcome) {
    is LinkOutcome.Landed -> println("landed on ${outcome.location}")
    is LinkOutcome.Redirected -> println("a guard sent the link to ${outcome.to}")
    is LinkOutcome.MissingParams -> println("fill in ${outcome.names}")
    else -> println(outcome)
}
```

**Notes:** `NavigationModule.linkMap()` returns a serializable `NavigationLinkMap`, a flat
description of every graph and route the module registers:
- **Routes:** full path template, own route, graph, screen class name, screen or modal, path params,
  guard chain and access.
- **Graphs:** path, parent, how it starts, and its guard chain.
- **Aliases:** each deep link alias with its pattern, target and params.
- **`webPrefix`:** the browser address prefix when browser history is active.

`access` says whether a link can land on a route:
- `Linkable`
- `Fallback`: the not found screen
- `Internal`: system layer screens, the loading modal, the crash screen, the root graph and graphs
  without a start
- `Shadowed`: another route with the same shape wins

Guards are anonymous lambdas, so each distinct guard gets a numeric id in the order it is met, and
routes sharing a guard share its id.

The map is useful without any tooling, for example to generate the files universal links and
Android App Links need (see AD-139).

`StoreAccessor.openLink(link, params)` opens a link the way a universal link is opened: parent screens
are built beneath it, guards and aliases apply, and the back stack is replaced. The link can be:
- a route template, whose placeholders are filled from `params`
- a concrete path
- a path with a query
- an alias address such as `myapp://example.com/p/42`
- a web address under the app's base path

It returns a `LinkOutcome` saying what happened: `Landed`, `Redirected`, `Rejected`, `NotFound`,
`MissingParams` or `Ignored`. A link that only reaches the not found screen reports `NotFound`.
`navigateDeepLink` is unchanged. Related: AD-137.

---
### [AD-136] Tooling services can attach extensions to sessions and answer requests

**Type:** Addition

**Grep:** `publishExtension|onRequest|SessionHistory.extensions|SessionExport.extensions`
**File glob:** `**/*.kt`

**Example:**
```kotlin
class BuildInfoService : ToolingService {
    override val name = "build-info"

    override suspend fun start(context: ToolingServiceContext) {
        context.publishExtension("build.info", buildJsonObject { put("commit", BuildConfig.COMMIT) })
    }

    override suspend fun stop() = Unit

    override suspend fun onRequest(request: String, payload: JsonElement): JsonElement? = when (request) {
        "ping" -> JsonPrimitive("pong")
        else -> null
    }
}

createToolingModule(config, platformContext) {
    install(BuildInfoService())
}
```

**Notes:** A tooling service can describe the app it runs in with
`ToolingServiceContext.publishExtension(key, json)`.

**Where extensions go:**
- `SessionHistory.extensions`, which reaches DevTools with the first history message.
- `SessionExport.extensions` in exported session files. The export format version is now `3.8`.
- Readers that do not know a key ignore it, and files written before `3.8` decode with no extensions.
- Publishing again under the same key replaces the value, which is what a service restarted by a
  store reset does.

**Requests:** `ToolingService.onRequest(request, payload)` lets a service answer a request addressed to
it by name. Return `null` for a request the service does not handle. The default handles none.
Related: AD-137, AD-138.

---

### [BC-123] Device logs survive a session history that is sent in chunks

**Type:** Behavioural

**Grep:** `SessionHistory.chunked|chunked(`
**File glob:** `**/*.kt`

**Before:**
```kotlin
val chunks = history.chunked()
// chunks.flatMap { it.logs } was empty once the history needed more than one chunk
```

**After:**
```kotlin
val chunks = history.chunked()
// chunks.flatMap { it.logs } == history.logs
```

**Notes:** `SessionHistory.chunked()` never passed the device logs on, so a history long enough to need
more than one chunk (more than 250 actions by default) reached DevTools without any logs. Logs are now
split across chunks by the same count as logic events, and together the chunks carry every log. A
history that fits one chunk is unchanged. Related: AD-136.

---
### [AD-137] NavigationLinks shows the app's link map in DevTools and opens links on the device

**Type:** Addition

**Grep:** `NavigationLinks(`
**File glob:** `**/*.kt`

**Example:**
```kotlin
// build.gradle.kts, usually for debug builds only
debugImplementation("io.github.syrou:reaktiv-navigation-tooling:<version>")

// where the tooling module is created
createToolingModule(config, platformContext) {
    install(DevToolsService(DevToolsConfig(serverUrl = "ws://192.168.1.20:8080/ws")))
    install(NavigationLinks())
}
```

**Notes:** `reaktiv-navigation-tooling` is a new optional artifact that connects navigation to the
tooling module without either depending on the other.
- **The map:** `NavigationLinks` publishes the navigation module's `linkMap()` as the
  `"navigation.links"` session extension (see AD-135 and AD-136). The DevTools Nav tab draws it, and
  exported session files carry it.
- **Opening links:** it answers `"open"` requests with `openLink`, so the DevTools UI can open a route
  on the device and see what happened.
- **Turning opening off:** `NavigationLinks(allowOpening = false)` answers every open request with
  `LinkOutcome.Ignored`.
- **No navigation module:** in a store without one, the service reports a degraded status and
  publishes nothing.

Install it next to `DevToolsService` in the builds where DevTools is used. Related: AD-138.

---
### [BC-124] A connected DevTools UI can ask the publisher's tooling services to act

**Type:** Behavioural

**Grep:** `DevToolsConfig(`
**File glob:** `**/*.kt`

**Before:**
```kotlin
DevToolsConfig(serverUrl = "ws://192.168.1.20:8080/ws")
// The DevTools UI could observe the publisher, add markers and time travel, but not ask it to act.
```

**After:**
```kotlin
DevToolsConfig(serverUrl = "ws://192.168.1.20:8080/ws")
// The DevTools UI can now send ServiceRequest messages that the publisher hands to the named
// tooling service, for example NavigationLinks opening a link on the device.

DevToolsConfig(serverUrl = "ws://192.168.1.20:8080/ws", allowRemoteRequests = false)
// keeps the old behaviour: every request is answered with an error
```

**Notes:**
- **How a request travels:** the new `DevToolsMessage.ServiceRequest` goes from an orchestrator
  through the server to the publisher. The publisher runs it on the tooling service with the given
  name (`ToolingService.onRequest`) and sends the result or an error back as a `ServiceReply`.
- **Who can send requests:** any DevTools UI connected to the same server. This is the same trust
  model as markers and time travel, and it only applies to builds that include `DevToolsService`.
- **Turning it off:** set `allowRemoteRequests = false` on the device. `NavigationLinks` also has its
  own `allowOpening` switch (AD-137).
- **Version skew:** the server has to be updated with the UI, because an older server cannot decode the
  new messages and drops them. The UI shows such a request as unanswered.
- **Exhaustive `when`:** code with an exhaustive `when` over `DevToolsMessage` needs branches for the two
  new messages. Related: AD-136, AD-138.

---
### [AD-138] The DevTools Nav tab maps every route, exports it as JSON and opens routes on the device

**Type:** Addition

**Grep:** `NavigationLinks(|ServiceRequest|ServiceReply|allowRemoteRequests`
**File glob:** `**/*.kt`

**Example:**
```kotlin
createToolingModule(config, platformContext) {
    install(DevToolsService(DevToolsConfig(serverUrl = "ws://10.0.2.2:8080/ws")))
    install(NavigationLinks())
}

// A tool of your own can ask a tooling service on the publisher to act
connection.send(
    DevToolsMessage.ServiceRequest(
        targetClientId = publisherId,
        requestId = "open-1",
        service = "navigation-links",
        request = "open",
        payload = buildJsonObject { put("link", "news/feed") }
    )
)
```

**Notes:** With `NavigationLinks` installed (AD-137), the DevTools Nav tab opens on a Map view of the
app's link map. It keeps the previous back stack and guard log one chip away, under Live.

**What the map shows:**
- Graphs are drawn as cards with their routes as rows.
- Guarded zones are drawn as bands, with modals and start routes marked.
- Routes a link cannot reach are dimmed.
- The current screen and the back stack are marked as the app navigates.

**Working with it:**
- **Moving around:** it zooms at the cursor, pans, fits and folds graphs. Zoomed far out it becomes an
  overview of graph names.
- **Search:** search highlights routes by path or screen name.
- **Export JSON:** the button and the command palette download the map as
  `navigation-map_<client>.json`, in the format `NavigationModule.linkMap()` produces.

**Inspecting and opening a route:** selecting a route shows its screen, kind, params, guards, aliases
and web path, with copy buttons. "Open on device" fills its params, sends a `ServiceRequest` to the
publisher and lists each attempt with its outcome:
- landed
- redirected
- rejected
- not found
- missing params
- refused
- no answer within 20 seconds

**New transport:** the generic `DevToolsMessage.ServiceRequest` and `ServiceReply` messages carry the
request and its answer (see BC-124). `DevToolsConfig.allowRemoteRequests` turns them off on a device.

**Sessions:** imported and re-exported session files keep the map, so a session file from any device
is enough to share its routes. Related: AD-135, AD-136, AD-137, BC-124.

---
### [AD-139] appLinkFiles generates the files for iOS universal links and Android App Links

**Type:** Addition

**Grep:** `appLinkFiles|appLinkPaths|AppLinksConfig`
**File glob:** `**/*.kt`

**Example:**
```kotlin
val files = navigationModule.linkMap().appLinkFiles(
    AppLinksConfig(
        host = "example.com",
        appleAppIds = listOf("ABCDE12345.com.example.app"),
        androidPackage = "com.example.app",
        androidCertFingerprints = listOf("14:6D:E9:83:..."),
        paths = setOf("home/leaderboard/player/*")
    )
)

File("site/.well-known/apple-app-site-association").writeText(files.appleAppSiteAssociation!!)
File("site/.well-known/assetlinks.json").writeText(files.assetLinks!!)
println(files.androidManifestIntentFilter)
```

**Notes:** `NavigationLinkMap.appLinkFiles(config)` produces three files:

| File | Contents | When it is generated |
|---|---|---|
| `apple-app-site-association` | Every chosen path for each iOS app ID | When at least one app ID is given |
| `assetlinks.json` | The Android package and its signing certificate fingerprints | When a package is given |
| `androidManifestIntentFilter` | The `<intent-filter android:autoVerify="true">` for the activity that handles the links | When at least one path is chosen |
| `androidDeepLinkIntentFilter` | The `<intent-filter>` for custom scheme deep links (AD-184) | When `deepLinkScheme` is given and at least one path is chosen |

`assetlinks.json` also lists the paths for Android 15 dynamic app links unless
`androidDynamicPaths = false`.

**Which paths are candidates:**
- every linkable route
- every graph with a start
- every deep link alias whose pattern is a web address or a plain path

Path params become `*`, and the web base path goes in front (`basePath`, or the base from
`browserHistory`).

**Choosing paths:** `paths` selects candidates by `AppLinkPath.path`, and `null` takes them all.
`appLinkPaths()` and `files.candidates` list every candidate so a tool can offer the choice. Related:
AD-135, AD-140.

---

### [AD-140] DevTools generates app link files for the routes you pick

**Type:** Addition

**Grep:** `NavigationLinks(`
**File glob:** `**/*.kt`

**Example:**
```kotlin
createToolingModule(config, platformContext) {
    install(DevToolsService(DevToolsConfig(serverUrl = "ws://10.0.2.2:8080/ws")))
    install(NavigationLinks())
}
// DevTools, Nav tab, Map view: App links
```

**Notes:** The Nav map's App links button, also in the command palette, opens a dialog for the host,
iOS app IDs, Android package and signing fingerprints. It then:
- shows a Routes tab listing every candidate path with a checkbox, all ticked at first, with Select
  all and Select none above the list
- regenerates the files whenever the selection changes
- shows `apple-app-site-association`, `assetlinks.json` and the manifest intent filter in a tab each,
  with a preview, a download and a copy button

The files are generated on the connected device by `appLinkFiles` (AD-139), through a new
`"app-links"` request that `NavigationLinks` answers, so the UI and an app's own test produce the same
output. It needs a live device, not an imported session. Related: AD-137, AD-138, AD-139.

---

### [BC-125] Every destination a navigation adds passes the guard of its zone

**Type:** Behavioural

**Grep:** `intercept(`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// Only the first navigateTo of a block was guarded, so the second one entered the zone unchecked.
store.navigation {
    navigateTo("about")
    navigateTo("workspace/settings")
}
```

**After:**
```kotlin
// The same block now asks the workspace guard, and a Reject or Redirect applies to the whole block.
store.navigation {
    navigateTo("about")
    navigateTo("workspace/settings")
}
```

**Notes:** A guard now runs for every entry a navigation adds, unless the app already passed that zone.
Several paths used to skip it:
- every Navigate and Replace in a block, not only the first
- a `popUpTo` fallback, when the fallback is used
- a dynamic `start(route = { ... })` that resolves into a different zone
- screens declared directly inside an `intercept { }` that sits in a guarded graph, which now pass the
  outer guard too
- a static root start inside a guarded zone, which now opens on the empty cold-start placeholder and
  runs the guard at cold start. Moving inside the zone after that does not ask again.

Synthesized ancestors are only placed when they belong to the destination's own zone or to a zone
already passed, so a public deep link no longer puts a guarded start one back press below it.

Zones compare by value, so screens that share a guard chain share a zone. A guard that navigates
while the app is starting no longer freezes navigation. A navigation now only lowers the loading
overlay it raised itself.

A screen registered in two graphs lands on the path that was asked for, see AD-141.

---

### [AD-141] RouteResolution carries the path it was resolved from

**Type:** Addition

**Grep:** `RouteResolution(`
**File glob:** `**/*.kt`

**Example:**
```kotlin
fun requestedPath(resolution: RouteResolution): String =
    resolution.path ?: resolution.targetNavigatable.route
```

**Notes:** `RouteResolution` has a new trailing `path: String? = null`. The resolver fills it with the
full path template it matched, so a navigatable registered in several graphs keeps the path that was
requested. Source compatible. Binary callers of the old constructor need a recompile. Related: BC-125.

---

### [BC-126] Navigation stack, link and lifecycle fixes

**Type:** Behavioural

**Grep:** `clearBackStack(|dismissModal(|replaceCurrent = true|onLifecycleCreated|invokeOnRemoval`
**File glob:** `**/*.kt`

**Before:**
```kotlin
store.navigation { clearBackStack() }             // left an empty back stack
navigationLogic.clearBackStack("settings")        // navigated, then cleared: empty again
```

**After:**
```kotlin
store.navigation { clearBackStack() }             // keeps the current screen, drops the history
navigationLogic.clearBackStack("settings")        // lands on settings alone
```

**Notes:** Each of these was a bug with a failing test before the fix.

- **Stack:**
  - A clear that nothing is navigated to after keeps what was current before it.
  - Replace, `popUpTo`, `clearAllModals` and `dismissModals()` keep a SYSTEM entry such as an alert on top instead
    of dropping it.
  - `dismissModal()` on a modal covered by screens removes only that modal, not every screen above it.
  - Navigating to the screen under a modal while dismissing modals no longer puts a second copy on the stack.
  - `visibleLayers` keeps a modal and its screen when a SYSTEM entry sits on top, so they stay mounted.
- **Dynamic starts:**
  - A graph's start selection is remembered while the app is inside the graph, rather than guessed from the
    first entry of that graph in the stack. Navigating to a graph entered somewhere else now runs its start.
  - `start("graphId")` pointing at a graph with a dynamic start now resolves through any depth of references,
    also at bootstrap.
  - `replaceCurrent = true` into such a graph replaces instead of pushing, and a guard redirect of a replace
    also replaces.
- **Links:**
  - A full hash style URL such as `https://host/#/profile` opens the route after the hash.
  - A link to the site root opens the start destination.
  - A path param now wins over a query param or an explicit param with the same name.
- **Results:**
  - `RouteResolver.resolve` returns null for a graph with no start instead of the notFound screen. Navigating
    to such a graph still lands on the notFound screen.
  - A navigation that a middleware blocks reports `NavigationOutcome.Dropped` instead of `Success`.
- **Lifecycle:**
  - `onLifecycleCreated` runs synchronously up to its first suspension and continues off the dispatch
    pipeline, so a slow hook no longer holds up every dispatch.
  - One failing removal handler no longer stops the others, and the lifecycle scope always ends.
  - An entry re-added while its old copy is still leaving runs the old removal handlers first.
  - The navigation crash listener is registered once per store generation, so a crash after resets runs
    `onCrash` once.
- **History:** browser snapshots and the stored pending navigation keep path params even when their name looks
  sensitive (`invite/{token}`), because they are part of the location.
- **Android:** the back handler stays enabled while the stack can pop. A press during a guard evaluation is
  consumed instead of closing the Activity.

---

### [BC-127] Core, capture, network and tracing plugin fixes

**Type:** Behavioural

**Grep:** `createLogic|setDispatchInstrumentation|AnySerializer|maxActions|maxLogicEvents|prepareGet|prepareRequest`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// A module whose createLogic throws left every dispatchAndAwait and selectState waiting forever.
store.dispatchAndAwait(SomeAction)
```

**After:**
```kotlin
// The same call now fails: the queued dispatch completes with DispatchResult.Error, and later calls throw.
store.dispatchAndAwait(SomeAction)
```

**Notes:** Each of these was a bug with a failing test before the fix.

- **Store:**
  - A `createLogic` that throws at construction closes the store's queues and fails pending and later
    dispatches, and `selectState` throws the cause. After a reset whose `createLogic` throws, `selectLogic`
    reports the failure instead of waiting.
  - A `DispatchInstrumentation` that throws is logged and skipped for that dispatch instead of stopping the
    dispatch loop.
  - A crash listener's `CancellationException` is no longer swallowed.
- **`AnySerializer`:** writes a top level `JsonElement` as JSON, as it already did for nested ones, instead of
  as a quoted string.
- **Session capture:**
  - The baseline is taken again after `Store.reset()`, `clear()` and a stop then start, so it no longer holds
    pre-reset state.
  - Marker and crash `afterActionIndex` point into the retained actions when `maxActions` trims them.
  - With `maxLogicEvents`, trimming drops whole calls, oldest first, so no completion is left without its
    start.
  - A dropped dispatch consumes its recorded origin and reports it.
  - With `autoStart`, the capture starts while the tooling logic is created, so a crash right after the store
    starts is captured instead of lost.
- **Ktor plugin:**
  - A response that ktor does not save (`prepareGet(...).execute { }` streaming) is no longer read by the
    plugin, so the caller can read it. Its body is not captured.
  - The retained exchange no longer keeps a second copy of the request headers.
- **Tracing compiler plugin:** a traced Unit method that returns early now reports completion. It used to
  look as if it was running forever and leaked its call entry.

---

### [BC-128] DevTools server routing, send results and session view fixes

**Type:** Behavioural

**Grep:** `DevToolsConnection|DevToolsService|ClientManager|attachWaitingObservers|broadcastToListeners`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// send returned Unit and swallowed every failure, so a caller could not tell a sent frame from a dropped one.
connection.send(message)
```

**After:**
```kotlin
// send reports whether the frame reached the socket. Cancellation is rethrown.
if (!connection.send(message)) {
    showNotConnected()
}
```

**Notes:** Each of these was a bug with a failing test before the fix.

- **`DevToolsConnection.send` and `DevToolsService.send`** now return `Boolean`: false when there is no open
  session or the frame could not be written. A `CancellationException` is rethrown instead of swallowed. Code
  that ignores the result keeps compiling.
- **Server routing:**
  - Who receives a publisher's messages is read from each observer's `publisherClientId`. There was a second
    subscription map that could disagree with it.
  - A follower of a publisher that disconnects, or of a ghost that is removed, waits for the next publisher and is
    attached to it with a fresh baseline. It used to stay stuck on the old id forever.
  - A publisher replaced by another is sent `RoleAssignment(UNASSIGNED)` and its followers move to the new one. It
    used to be demoted silently and kept publishing.
  - A publisher that asks for another role gives up publishing, so another client can take over. A client never
    follows itself.
  - Removing a ghost hands the publisher slot back to a live device that is still publishing.
  - Asking for the observer link you already have no longer requests a second baseline.
  - The server no longer sends a `StateSync` next to every full delta. Followers applied each full delta twice.
- **Publisher:** a delta that arrives while a batch is being sent is sent after it, instead of waiting for the
  next action. Deltas held when the service stops are dropped, and the follower's shadow state is cleared.
- **DevTools UI:**
  - Leaving an imported session ends it, including its time travel, so a live device's network bodies, links and
    markers work again.
  - While an imported session is in view, a live publisher in the client list no longer takes the view back.
  - Importing a session, or switching to another publisher, starts from an empty view instead of mixing the two
    sessions.
  - With several imported sessions, a client list change no longer flips the view to an older one.
  - Clear history keeps the state at the moment of clearing as the new baseline, so later deltas rebuild correctly.
  - A history resync no longer repeats log lines that are already shown.
  - An unreadable session file shows the reason in the import dialog.
  - A link or app links request fails at once when the server cannot be reached, instead of after 20 seconds.
  - The DevTools UI itself is never listed or counted as a device.

---

### [AD-142] Outside state writes are a store capability

**Type:** Replaces-deprecated

**Grep:** `externalState\(|ExternalStatePolicy|ExternalStateRequester|HydrateSource|onHydrated`
**File glob:** `**/*.kt`

**Replaces:** `InternalStoreOperations`, `StoreAccessor.asInternalOperations()`, `markExternallyDriven()`,
`StoreAction.Hydrate(states, origin)` and `NavigationLogic.adoptCurrentBackstack()` (see BC-130).

**Example:**
```kotlin
val store = createStore {
    module(counterModule)
    externalState(ExternalStatePolicy.OnRequest)
}

val access = store.externalState()
if (access != null) {
    access.beginControl()
    access.hydrate(
        mapOf(CounterState::class.qualifiedName!! to CounterState(value = 42)),
        HydrateSource.External("replay")
    )
    access.endControl()
}

object ReplicaModule : Module<ReplicaState, ReplicaAction>, ExternalStateRequester {
    override fun startsUnderExternalControl(): Boolean = startAsFollower
}

class CounterLogic : ModuleLogic() {
    override suspend fun onHydrated(source: HydrateSource) {
        if (source == HydrateSource.Restore) resumeWork()
    }
}
```

**Notes:**
- `ExternalStatePolicy` in `createStore { externalState(...) }`:
  - `OnRequest` is the default. The store grants outside writes when a registered module implements
    `ExternalStateRequester`. The tooling module does, so a build with tooling installed needs no extra line.
  - `Allow` grants them without a requester, for example for a production replication feature.
  - `Deny` refuses them even when tooling is installed. DevTools then refuses to follow and says why.
- `StoreAccessor.externalState()` returns `ExternalStateAccess`, or null when the store does not grant it.
  `hydrate` returns the `DispatchResult`.
- `ExternalStateRequester.startsUnderExternalControl()` is asked before any logic is created, on
  construction and after every reset. The answer no longer depends on module order.
- `HydrateSource` is `Restore`, `Replication` or `External(origin)`. `Store.loadState()` hydrates with
  `Restore`, which is never gated.
- `ModuleLogic.onHydrated(source)` runs on the dispatch pipeline for each module whose state a hydrate
  replaced. Navigation uses it to start the lifecycle of a restored back stack (see BC-131).
- `DispatchDropReason.EXTERNAL_STATE_DENIED` names a hydrate the store refused.
- This is a correctness guard, not a security boundary. Anyone who can modify the app can change any
  code. Keep tooling out of release builds and validate what matters on the server.

---

### [BC-129] Outside state writes need a store that grants them

**Type:** Behavioural

**Grep:** `StoreAction.Hydrate\(|applyExternalStates|beginExternalControl|markExternallyDriven|DispatchDropReason`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// Any store accepted a raw hydrate and external control.
store.dispatchAndAwait(StoreAction.Hydrate(states, "Import"))
```

**After:**
```kotlin
val store = createStore {
    module(counterModule)
    externalState(ExternalStatePolicy.Allow)
}
store.externalState()?.hydrate(states, HydrateSource.External("Import"))
```

**Notes:**
- A store with no `ExternalStateRequester` module and no `externalState(Allow)` now drops a raw
  `StoreAction.Hydrate` with `DispatchResult.Blocked` and `DispatchDropReason.EXTERNAL_STATE_DENIED`, and
  logs one warning naming the config line. The deprecated `beginExternalControl()` and
  `markExternallyDriven()` do nothing there. Stores with the tooling module installed behave as before.
- `Store.loadState()` is never affected.
- `DispatchDropReason` has a new entry, so an exhaustive `when` over it needs a branch for
  `EXTERNAL_STATE_DENIED`.
- `StoreAction.Hydrate` now holds `source: HydrateSource`. `origin` is kept as a property, and the
  `(states, origin)` constructor still works. `copy` and `component2` changed, so code that
  destructures a `Hydrate` needs updating.
- Bug fixed: a follower start used to depend on registering the tooling module before navigation. The
  store now asks before creating any logic. See AD-142.
- Bug fixed: `Store.saveState()` and `Store.loadState()` threw on Kotlin/Wasm and Kotlin/Native, because
  the state map was encoded without an explicit polymorphic serializer.

---

### [BC-130] Deprecated: the old outside write API

**Type:** Deprecation

**Grep:** `asInternalOperations|InternalStoreOperations|markExternallyDriven|adoptCurrentBackstack|Hydrate\(`
**File glob:** `**/*.kt`

**Before:**
```kotlin
storeAccessor.asInternalOperations()?.beginExternalControl()
storeAccessor.asInternalOperations()?.markExternallyDriven()
storeAccessor.dispatchAndAwait(StoreAction.Hydrate(states, "DevTools"))
store.loadState()
store.selectLogic<NavigationLogic>().adoptCurrentBackstack()
```

**After:**
```kotlin
storeAccessor.externalState()?.beginControl()
object FollowerModule : Module<FollowerState, FollowerAction>, ExternalStateRequester {
    override fun startsUnderExternalControl(): Boolean = true
}
storeAccessor.externalState()?.hydrate(states, HydrateSource.External("DevTools"))
store.loadState()
```

**Notes:** Deprecated with warnings and still working, removal is planned for the next release. The
replacements are in AD-142. `adoptCurrentBackstack()` is no longer needed after `loadState()`, see BC-131.

---

### [BC-131] Restoring persisted navigation starts the restored back stack's lifecycle

**Type:** Behavioural

**Grep:** `loadState\(\)|adoptCurrentBackstack|onLifecycleCreated`
**File glob:** `**/*.kt`

**Before:**
```kotlin
store.loadState()
store.selectLogic<NavigationLogic>().adoptCurrentBackstack()
```

**After:**
```kotlin
store.loadState()
```

**Notes:** `Store.loadState()` now runs `onLifecycleCreated` for the restored entries and adopts browser
history, through `ModuleLogic.onHydrated(HydrateSource.Restore)`. Correctness no longer depends on an
app remembering the second call. Calling `adoptCurrentBackstack()` as well is harmless, since entries
with a live lifecycle are skipped. Replication (`HydrateSource.Replication`) still fires no lifecycle
hooks.

---

### [BC-132] Deprecated: public API with no callers

**Type:** Deprecation

**Grep:** `ParamsBuilder|applyIf|requireFullPath|\.fullPath\b|rememberModalAnimationState|getAllNavigatables|findGraphContaining|findNestedGraph|resolveStartScreen|encodeSimple|decodeSimpleQueryString|screenRetentionDuration|toTraceString|getInitialStateJson|getClientId\(\)|captureAction|\bLogic\b|unregisterClient|getAllClients|getGhostDevice`
**File glob:** `**/*.kt`

**Before:**
```kotlin
store.navigation { navigateTo(store.requireFullPath(ToolsScreen)) }
createNavigationModule {
    rootGraph { start(HomeScreen) }
    screenRetentionDuration(10.seconds)
}
```

**After:**
```kotlin
store.navigation { navigateTo(ToolsScreen) }
createNavigationModule {
    rootGraph { start(HomeScreen) }
}
```

**Notes:** Deprecated with warnings and still working, removal is planned for the next release. Nothing in the
library, its tests or the example app used any of these.

- **Core:** the `Logic` marker interface. Use `ModuleLogic`.
- **Tracing runtime:** `Obfuscation.toTraceString`.
- **Introspection:** `SessionCapture.getInitialStateJson()` (read `getSessionHistory().initialStateJson`),
  `SessionCapture.getClientId()`, and `SessionCapture.captureAction()`, which only tests call and which becomes
  internal.
- **Navigation:**
  - `ParamsBuilder`, `Modifier.applyIf`, `StoreAccessor.requireFullPath` (use `getFullPath`) and
    `Navigatable.fullPath` inside `navigation { }` (navigate to the navigatable itself)
  - `rememberModalAnimationState`, and the unread `LayerAnimationState` fields `currentEntry`, `aliveEntries`,
    `isBackNavigation` and `hasAnimation`
  - `NavigationGraph.getAllNavigatables`, `findGraphContaining`, `findNestedGraph` and `resolveStartScreen`
  - `DualNavigationParameterEncoder.encodeSimple` and `decodeSimpleQueryString`, which only deprecated code
    reached
  - `screenRetentionDuration(...)` in the navigation builder and `NavigationState.screenRetentionDuration`.
    They never had an effect: no code retained screen content after it left the back stack, whatever the
    released guide said. Remove the call.
- **DevTools server:** `ClientManager.unregisterClient`, `assignRole`, `attachWaitingObservers`,
  `getAllClients` and `getGhostDevice`. The server uses internal versions, and these become internal.

---

### [BC-133] A dropped dispatch returns DispatchResult.Dropped with the reason

**Type:** Breaking | Behavioural

**Grep:** `DispatchResult.Blocked|is DispatchResult|when \(result\)`
**File glob:** `**/*.kt`

**Before:**
```kotlin
when (store.dispatchAndAwait(action)) {
    DispatchResult.Processed -> onApplied()
    DispatchResult.Blocked -> onNotApplied()
    is DispatchResult.Error -> onFailed()
}
```

**After:**
```kotlin
when (val result = store.dispatchAndAwait(action)) {
    DispatchResult.Processed -> onApplied()
    DispatchResult.Blocked -> onNotApplied()
    is DispatchResult.Dropped -> onNotApplied(result.reason)
    is DispatchResult.Error -> onFailed()
}
```

**Notes:**
- `Blocked` now only means a middleware did not pass the action on. An action the store discarded (queued
  before a reset, sent under external control, or a `Hydrate` the store does not accept) returns
  `Dropped(reason)` with the matching `DispatchDropReason`. Code that compared against `Blocked` to detect
  "not applied" should compare against `Processed` instead.
- An exhaustive `when` over `DispatchResult` needs the new branch.
- Navigation now treats any result other than `Processed` as not committed. A reducer that throws while
  committing a navigation used to count as committed and schedule a transition settle.

---

### [BC-134] A middleware that passes on a different action continues the chain

**Type:** Behavioural

**Grep:** `updatedState\(|next\(`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// The replacement was re-dispatched through the whole chain later. The original dispatch reported
// Blocked and updatedState returned the original module's unchanged state.
val rewrite = Middleware { action, _, _, next -> next(Mapped(action)) }
```

**After:**
```kotlin
// The replacement continues from this middleware to the reducer in the same dispatch. The dispatch reports
// Processed and updatedState returns the replacement's module state.
val rewrite = Middleware { action, _, _, next -> next(Mapped(action)) }
```

**Notes:** Middleware that pass the action they received are unaffected. To send a separate action through
the whole chain, dispatch it with `storeAccessor.dispatch(...)`.

---

### [AD-143] Store.close, accessor members for tooling, emitSpan, anonymous modules

**Type:** Addition

**Grep:** `\.close\(\)|serializersModule|activeDispatchInstrumentation|setDispatchInstrumentation|emitSpan`
**File glob:** `**/*.kt`

**Example:**
```kotlin
store.close()

val json = reaktivJson(storeAccessor.serializersModule)
val instrumentation = storeAccessor.activeDispatchInstrumentation

LogicTracer.emitSpan(
    logicClass = "Sync",
    methodName = "retry",
    params = mapOf("attempt" to "2"),
    result = "scheduled",
    resultType = "Unit"
)
```

**Notes:**
- `Store.close()` runs every logic's `beforeReset()` on the dispatch pipeline, then does what `cleanup()`
  does. Use it where the store's logic holds resources such as the tooling module's DevTools socket,
  tracer observers and capture files. `cleanup()` is unchanged and still skips the teardown.
- `StoreAccessor.serializersModule`, `activeDispatchInstrumentation` and `setDispatchInstrumentation` are
  open members, so code holding an accessor no longer casts to `Store`. A custom accessor returns null and
  ignores the setter.
- `LogicTracer.emitSpan` records an instant span (start and completion together) in one call.
- Fixed: a module declared as an anonymous object threw a `NullPointerException` when the store was built.
  The store now keys modules and logic by class and uses names only for `Hydrate` and `getAllStates()`.
- `DispatchOriginTracker` drops only the oldest recorded action when it is full, instead of forgetting every
  one.

---

### [BC-135] dismissModal waits for a navigation in progress

**Type:** Behavioural

**Grep:** `dismissModal\(\)`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// Called while another navigation was still evaluating (for example behind a slow guard), the dismiss
// could be refused and return having done nothing, leaving the modal under the new screen.
store.dismissModal()
```

**After:**
```kotlin
// The dismiss queues behind the navigation in progress, like every other navigation, and then removes
// the modal, also when that navigation has since covered it.
store.dismissModal()
```

**Notes:** Bug fix with a failing test first. `navigateBack()` is unchanged, so a back press during an
evaluation is still consumed without acting.

---

### [BC-136] Deprecated: PrecomputedNavigationData.availableNavigatables

**Type:** Deprecation

**Grep:** `availableNavigatables`
**File glob:** `**/*.kt`

**Before:**
```kotlin
val screen = precomputedData.availableNavigatables["home"]
```

**After:**
```kotlin
val screen = precomputedData.routeToNavigatable["home"]
```

**Notes:** Nothing read it. A root navigatable's full path is its route, so `routeToNavigatable` already
holds every entry it had. Removal is planned for the next release. The `availableNavigatables` parameter
of `RouteResolver.resolve` was already scheduled for removal in BC-80.

---

### [BC-137] Deprecated: NavigationStep.shouldClearBackStack and shouldReplaceWith

**Type:** Deprecation

**Grep:** `shouldClearBackStack|shouldReplaceWith`
**File glob:** `**/*.kt`

**Before:**
```kotlin
if (step.shouldReplaceWith) { }
```

**After:**
```kotlin
if (step.operation == NavigationOperation.Replace) { }
```

**Notes:** Both always equalled a check on `operation`. They are still set until the next release removes them.

---

### [BC-138] Guard redirects hold a NavigationTarget

**Type:** Breaking

**Grep:** `GuardResult.RedirectTo|GuardResult.PendAndRedirectTo`
**File glob:** `**/*.kt`

**Before:**
```kotlin
val redirect = GuardResult.RedirectTo(LoginScreen)
val moved = redirect.copy(route = "auth/login")
```

**After:**
```kotlin
val redirect = GuardResult.RedirectTo(LoginScreen)
val moved = redirect.copy(target = NavigationTarget.Path("auth/login"))
```

**Notes:**
- `RedirectTo` and `PendAndRedirectTo` now store `target: NavigationTarget`. The `String` and `Navigatable`
  constructors and the `route` property still work, so ordinary guards need no change.
- Only `copy(route = ...)` and destructuring the first component change.
- Fixed: a redirect to a screen object was equal to a redirect to its route string, and `copy()` dropped the
  screen, so the copy navigated by short route instead of by the screen's full path.

---

### [BC-139] Params.getString returns a non-string value's own text

**Type:** Behavioural

**Grep:** `getString\(`
**File glob:** `**/*.kt`

**Before:**
```kotlin
Params.of("point" to Point(1, 2)).getString("point")
```

**After:**
```kotlin
Params.of("point" to Point(1, 2)).getString("point")
```

**Notes:** The value used to be URL-decoded and split on commas and colons, so the example returned
`[Point(x=1, y=2)]`. It now returns `toString()`, here `Point(x=1, y=2)`. Numbers and booleans read the same
as before. String values are unchanged.

---

### [BC-140] start() or layout() inside intercept { } is rejected

**Type:** Behavioural

**Grep:** `intercept\(`
**File glob:** `**/*.kt`

**Before:**
```kotlin
rootGraph {
    intercept(guard = { GuardResult.Allow }) {
        start(HomeScreen)
        screens(HomeScreen)
    }
}
```

**After:**
```kotlin
rootGraph {
    start(HomeScreen)
    intercept(guard = { GuardResult.Allow }) {
        screens(HomeScreen)
    }
}
```

**Notes:** Both calls were silently dropped. Building the module now throws an `IllegalStateException` that
names the graph and says to declare them outside `intercept { }`.

---

### [AD-144] NavigationAction.PopUpTo carries the target entry's key

**Type:** Addition

**Grep:** `NavigationAction.PopUpTo\(`
**File glob:** `**/*.kt`

**Example:**
```kotlin
store.dispatch(NavigationAction.PopUpTo(route = "home", inclusive = false, entryToReAdd = null, targetKey = homeEntry.stableKey))
```

**Notes:** Navigation now records the `stableKey` of the entry it resolved, and the reducer pops to that exact
entry instead of matching the route again by location, route, path, resolution and suffix. A `PopUpTo`
without a key, such as one dispatched by app code, still matches by route. The three-argument constructor
is kept. `copy` gains the parameter.

---

### [BC-145] Every navigate step resolves and is guarded the same way

**Type:** Behavioural

**Grep:** `resumePendingNavigation\(|synthesizeBackstack = true`
**File glob:** `**/*.kt`

**Before:**
```kotlin
store.navigation {
    clearBackStack()
    resumePendingNavigation()
}
```

**After:**
```kotlin
store.navigation {
    clearBackStack()
    resumePendingNavigation()
}
```

**Notes:**
- `resumePendingNavigation()` now asks the guard of the pending route's zone again. It used to land without
  asking, so resuming before the guard allowed opened the protected screen. Resume after the condition the
  guard checks is met, as the guard KDoc already describes. A guard that still refuses stores the pending
  navigation again and redirects.
- A `navigateTo` of a graph with a dynamic `start(route = { ... })` lands on the selected start wherever it
  appears in a block, and so does a guard redirect to such a graph. Only the first navigate step of a block
  used to do this. The others fell back to the notFound screen or threw `RouteNotFoundException`.
- `synthesizeBackstack = true` puts the root graph's start beneath the destination only when the stack holds
  nothing but SYSTEM overlays, which is what `resumePendingNavigation()` already did. It used to insert the
  root start above an occupied stack, so going back from the synthesized entries passed through it before
  reaching the screens that were already there.

---

### [BC-146] A guard zone is the zone of the screen a navigation lands on

**Type:** Behavioural

**Grep:** `intercept\(`
**File glob:** `**/*.kt`

**Before:**
```kotlin
rootGraph {
    intercept(guard = requireLogin) {
        graph("ws") {
            start("admin")
            intercept(guard = requireAdmin) {
                graph("admin") { start(AdminPanel) }
            }
        }
    }
}
```

**After:**
```kotlin
rootGraph {
    intercept(guard = requireLogin) {
        graph("ws") {
            start("admin")
            intercept(guard = requireAdmin) {
                graph("admin") { start(AdminPanel) }
            }
        }
    }
}
```

**Notes:**
- `navigateTo("ws")` in the example now runs `requireLogin` and then `requireAdmin`, because it lands on
  `AdminPanel`. It used to run only `requireLogin`, the guard of the graph that was named, so the admin guard
  was skipped.
- A graph that is named but has nothing to land on, such as a graph without a start, is still guarded by its
  own zone.
- A guard redirect from a screen inside a guarded graph now stops synthesizing the redirect's history at that
  zone's boundary, as it already did when a graph was named.
- Guard trace spans are named after the zone's graph, for example `guard(ws)`, when the zone belongs to a graph.
  They used to carry the screen path when a screen was the target.

---

### [AD-147] Back and PopUpTo carry a presentation

**Type:** Addition

**Grep:** `NavigationAction.Back\(|NavigationAction.PopUpTo\(`
**File glob:** `**/*.kt`

**Example:**
```kotlin
val action = store.selectState<NavigationState>().first().lastNavigationAction
val animated = when (action) {
    is NavigationAction.Back -> action.presentation == TraversePresentation.Animate
    is NavigationAction.PopUpTo -> action.presentation == TraversePresentation.Animate
    else -> true
}
```

**Notes:**
- `presentation` says whether the renderer still has to animate the change. It is `Animate` unless the
  change lands what an active back or dismiss scrub was showing, in which case the reducer records
  `AlreadyPresented`. `Traverse` already had the same field.
- Existing constructor calls keep compiling. Code compiled against the old `copy` or the all-defaults
  constructor needs a recompile. See BC-148.

---

### [BC-148] A transition the user already saw is not animated or waited for again

**Type:** Behavioural

**Grep:** `NavigationAction.Back\(|NavigationAction.PopUpTo\(`
**File glob:** `**/*.kt`

**Before:**
```kotlin
store.navigation { popUpTo("home", inclusive = false) }
```

**After:**
```kotlin
store.navigation { popUpTo("home", inclusive = false) }
```

**Notes:**
- A back swipe that leaves a graph used to make the navigation wait for the exit animation the swipe had
  already played. It now returns as soon as the change commits. A back or dismiss that a custom back handler
  performs after a swipe is recognised the same way.
- A navigation whose guard raised the loading overlay no longer waits for a content animation, because the
  renderer never played one under the overlay.
- The renderer decides this from the committed state instead of remembering the previous frame, so a frame
  skipped under load no longer turns the skipped animation back on.
- Rebuild code that calls `copy` on `NavigationAction.Back` or `NavigationAction.PopUpTo`, or constructs
  `Back()` with no arguments, against this version. Source code needs no change.

---

### [AD-149] A failed start is recorded in state and can be retried

**Type:** Addition

**Grep:** `startFailure|retryStart\(`
**File glob:** `**/*.kt`

**Example:**
```kotlin
object AppLoading : LoadingModal {
    override val route = "loading"

    @Composable
    override fun Content(params: Params) {
        val state by selectState<NavigationState>().collectAsState()
        val store = rememberStore()
        val failure = state.startFailure
        if (failure == null) {
            CircularProgressIndicator()
        } else {
            Column {
                Text("Could not start: ${failure.exceptionMessage}")
                Button(onClick = { store.launch { store.selectLogic<NavigationLogic>().retryStart() } }) {
                    Text("Retry")
                }
            }
        }
    }
}
```

**Notes:**
- `NavigationState.startFailure` holds a `StartFailure(exceptionType, exceptionMessage)` when the start
  destination lambda, or the guard of a static start, failed. It is `null` otherwise.
- `NavigationLogic.retryStart()` runs the start again. It does nothing when the last start did not fail.
- `NavigationAction.SetStartFailure` is the action that sets and clears it. See BC-150.

---

### [BC-150] A failed start no longer freezes navigation

**Type:** Behavioural

**Grep:** `start\(route =|crashScreen\(`
**File glob:** `**/*.kt`

**Before:**
```kotlin
rootGraph {
    start(route = { store -> loadStartDestination(store) })
}
```

**After:**
```kotlin
rootGraph {
    start(route = { store -> loadStartDestination(store) })
}
```

**Notes:**
- A start lambda that threw used to leave `isBootstrapping` set and every later `navigate()` call waiting
  forever, which in a release build looked like a spinner that never ended. Bootstrap now always finishes,
  the loading modal stays up, `NavigationState.startFailure` records the failure, and navigation works.
  See AD-149 for showing a retry.
- With a crash screen configured, the failure now goes through the store's crash handling like any other
  logic crash. The `onCrash` handler runs once, and DevTools records the crash. When the handler returns
  `CrashRecovery.RETHROW`, the failure now propagates as that value documents. It used to be dropped
  silently, which also froze navigation.
- The cold-start loading placeholder is replaced by whatever lands next. A navigation or replace used to go
  beneath it, so a crash screen after a failed start stayed hidden under the loading modal.
- `NavigationAction` has a new subclass, `SetStartFailure`, so an exhaustive `when` over it needs a branch.

---

### [AD-151] AnimationDecision.durationMillis

**Type:** Addition

**Grep:** `durationMillis`
**File glob:** `**/*.kt`

**Example:**
```kotlin
val decision = determineAnimationDecision(previous, current, navModule)
val settlesAfter = decision.durationMillis
```

**Notes:** The longer of the enter and exit transitions that actually play, and 0 when neither does. The
renderer and the navigation logic both use it, so the time a screen stays composed and the time the next
navigation waits for can no longer disagree.

---

### [BC-152] A dismissed modal's removal handlers follow its own exit transition

**Type:** Behavioural

**Grep:** `popExitTransition`
**File glob:** `**/*.kt`

**Before:**
```kotlin
object Sheet : Modal {
    override val enterTransition = NavTransition.Custom(durationMillis = 400)
    override val popExitTransition = NavTransition.Custom(durationMillis = 100)
}
```

**After:**
```kotlin
object Sheet : Modal {
    override val enterTransition = NavTransition.Custom(durationMillis = 400)
    override val popExitTransition = NavTransition.Custom(durationMillis = 100)
}
```

**Notes:** The renderer already played a modal's `popExitTransition` when the modal was dismissed, but
`invokeOnRemoval` handlers waited for the reversed enter transition instead, so in the example they ran
300 ms after the sheet was gone. Both now read the same rule.

---

### [AD-153] ScrubState carries a ScrubType

**Type:** Replaces-deprecated

**Grep:** `ScrubType|ScrubState\(`
**File glob:** `**/*.kt`

**Replaces:** the `kind: String` of `ScrubState`, which held one of three fixed wire names

**Example:**
```kotlin
store.dispatch(NavigationAction.ScrubUpdate(ScrubState(ScrubType.Back, top.stableKey, revealed.stableKey, 0.4f)))
val backScrub = state.activeScrub?.type == ScrubType.Back
```

**Notes:** The JSON is unchanged: `type` is still written as `"kind"` with the same values, so replicated
state and recorded sessions decode as before. See BC-154.

---

### [BC-154] Deprecated: ScrubState(kind: String, ...) and ScrubState.kind

**Type:** Deprecation

**Grep:** `ScrubState\("|activeScrub\?\.kind|\.kind == "`
**File glob:** `**/*.kt`

**Before:**
```kotlin
val scrub = ScrubState("back-scrub", top.stableKey, revealed.stableKey, 0.4f)
if (state.activeScrub?.kind == "back-scrub") { }
```

**After:**
```kotlin
val scrub = ScrubState(ScrubType.Back, top.stableKey, revealed.stableKey, 0.4f)
if (state.activeScrub?.type == ScrubType.Back) { }
```

**Notes:**
- The string constructor and the `kind` property still work until the next release. The constructor
  throws for a name that is not one of `back-scrub`, `dismiss-scrub` or `modal-dismiss-scrub`.
- `copy(kind = ...)` no longer compiles. Use `copy(type = ...)`.
- See AD-153.

---

### [AD-155] NavigationState.revealedEntry and titledEntry

**Type:** Addition

**Grep:** `revealedEntry|titledEntry`
**File glob:** `**/*.kt`

**Example:**
```kotlin
val state = store.selectState<NavigationState>().first()
val backGoesTo = state.revealedEntry?.route
val documentTitleFrom = state.titledEntry?.navigatable?.titleResource
```

**Notes:** `revealedEntry` is the entry a back navigation reveals, the one beneath the top of the stack.
`titledEntry` is the topmost entry that is neither a system overlay nor the loading modal, which is the entry
a window or document title describes. Both are computed from `backStack` on read, so they cannot drift from
it. The back gesture, the platform back handler, browser history and `previousTitle()` all read them. See
BC-156.

---

### [BC-156] previousTitle() names the entry back reveals

**Type:** Behavioural

**Grep:** `previousTitle\(\)|backTitle`
**File glob:** `**/*.kt`

**Before:**
```kotlin
val chrome = rememberNavigationChrome()
Text(chrome.backTitle.orEmpty())
```

**After:**
```kotlin
val chrome = rememberNavigationChrome()
Text(chrome.backTitle.orEmpty())
```

**Notes:** `previousTitle()`, and so `NavigationChromeState.backTitle`, used to skip every entry outside the
content layer. With an overlay or a system alert on top of `[home, detail]` it named `home`, although back
dismisses the alert and reveals `detail`. It now names `detail`. With plain screens on top nothing changes.

---

### [BC-157] Sensitive data is masked when a session is exported, not while it is captured

**Type:** Behavioural

**Grep:** `redactSensitiveKeys|redactor =|@Sensitive|@PII|redactedHeaders`
**File glob:** `**/*.kt`

**Before:**
```kotlin
ToolingModule(IntrospectionConfig(platform = "Android", redactSensitiveKeys = true))
```

**After:**
```kotlin
ToolingModule(IntrospectionConfig(platform = "Android"))
```

**Notes:**
- Live DevTools and the capture now carry real values: module state, action payloads, parameters of traced
  methods annotated `@Sensitive` or `@PII`, and network headers. They used to be masked as they were
  captured, which also put two encodings on one stream, with raw baselines next to masked deltas.
- Every export masks them in one pass: `exportSession`, `exportCrashSession` and the crash files the
  platform handlers write. That pass covers module state (fields named by `IntrospectionConfig.sensitiveKeys`
  and every `@Redacted` field), action payloads, traced parameters (`@Sensitive` becomes `[REDACTED]`, `@PII`
  is partly masked, and parameters named by a sensitive key are masked too), return values, network headers,
  URL query parameters, JSON and form bodies, and `key=value` pairs in log lines.
- `@Redacted` fields are now masked in every export. `redactSensitiveKeys = false` used to switch that off
  along with key-name matching.
- A `StateRedactor` runs on exports only, and it can now receive a partial module object: the fields that
  changed in one action.
- The ktor plugin's `redactedHeaders` now names headers masked in exports, carried on each exchange as
  `NetworkRequestCapture.sensitiveHeaders`. Captured headers keep their values.
- Capture files on disk hold raw values. They stay in app-private storage and are deleted by `clear()` and
  `stop()`.
- See AD-158 and BC-159.

---

### [AD-158] Export redaction settings and markers

**Type:** Addition

**Grep:** `sensitiveKeys|ParamRedaction|sensitiveHeaders`
**File glob:** `**/*.kt`

**Example:**
```kotlin
val tooling = ToolingModule(
    IntrospectionConfig(
        platform = "Android",
        sensitiveKeys = DEFAULT_SENSITIVE_KEYS + "pin"
    )
)
```

**Notes:**
- `IntrospectionConfig.sensitiveKeys` and `SessionCapture(sensitiveKeys = ...)` choose the key names an
  export masks. `emptySet()` switches key-name matching off, while `@Redacted` still applies.
- `LogicMethodStart.redactions` maps a parameter name to its `ParamRedaction` (`Sensitive` or `Pii`), which the
  tracing plugin records instead of masking the value when the method is called.
- `NetworkRequestCapture.sensitiveHeaders` names the headers an export masks for that exchange.
- See BC-157.

---

### [BC-159] Deprecated: redactSensitiveKeys, sensitiveKeyRedactor and REDACTION_TRACE_CLASS

**Type:** Deprecation

**Grep:** `redactSensitiveKeys|sensitiveKeyRedactor|REDACTION_TRACE_CLASS`
**File glob:** `**/*.kt`

**Before:**
```kotlin
IntrospectionConfig(platform = "Android", redactSensitiveKeys = false, redactor = sensitiveKeyRedactor())
```

**After:**
```kotlin
IntrospectionConfig(platform = "Android", sensitiveKeys = emptySet())
```

**Notes:**
- `redactSensitiveKeys` still works until the next release: `false` behaves like `sensitiveKeys = emptySet()`.
- `sensitiveKeyRedactor()` still returns a working redactor, but every export already masks the same keys.
- `SessionCapture.REDACTION_TRACE_CLASS` is no longer emitted, because capture no longer redacts. Problems an
  export finds while masking are logged as warnings instead.
- See BC-157.

---

### [AD-160] SessionCapture.encodeStateTree and stateJson

**Type:** Addition

**Grep:** `encodeStateTree|capture.stateJson`
**File glob:** `**/*.kt`

**Example:**
```kotlin
val tree = capture.encodeStateTree(store.getAllStates())
tree.failed.forEach { (module, reason) -> println("cannot publish $module: $reason") }
send(tree.modules.toString())
```

**Notes:**
- `encodeStateTree` encodes a state tree one module at a time with the encoder the capture uses for its
  deltas, so a baseline built from it agrees with the deltas that follow, default values included. A module
  that cannot be encoded is left out and named in `failed` instead of failing the whole tree.
- `stateJson` is that encoder, with the store's serializers attached.
- The capture's own baseline now uses it too, so one module whose type was never registered no longer
  leaves the recorded baseline empty for every module.

---

### [AD-161] Network body providers declare their source

**Type:** Addition

**Grep:** `NetworkBodySource|originBody`
**File glob:** `**/*.kt`

**Example:**
```kotlin
NetworkTap.addBodyProvider(object : NetworkBodyProvider {
    override val source = NetworkBodySource.Archive
    override fun slice(requestId: String, part: NetworkBodyPart, offset: Int, maxBytes: Int) =
        archive.body(requestId, part)?.encodeToByteArray()?.sliceOnCharBoundary(offset, maxBytes)
})
val full = NetworkTap.originBody(requestId, NetworkBodyPart.RESPONSE)
```

**Notes:** A provider is `NetworkBodySource.Origin` by default, meaning it holds the body of an exchange it
emitted. The session capture registers itself as `Archive`. `NetworkTap.originBody` reads a whole body from
the origin providers only, which is how the capture records a body before the plugin's retention window
evicts it without ever reading its own archive.

---

### [BC-162] Crash handlers report to the current capture and keep the previous handler

**Type:** Behavioural

**Grep:** `NSSetUncaughtExceptionHandler|setUnhandledExceptionHook|setDefaultUncaughtExceptionHandler`
**File glob:** `**/*.kt`

**Before:**
```kotlin
NSSetUncaughtExceptionHandler(crashReporterHandler)
ToolingModule(IntrospectionConfig(platform = "iOS"))
```

**After:**
```kotlin
NSSetUncaughtExceptionHandler(crashReporterHandler)
ToolingModule(IntrospectionConfig(platform = "iOS"))
```

**Notes:**
- iOS: the crash handler used to replace an uncaught exception handler installed earlier, such as the one a
  crash reporter installs, so that reporter no longer saw the crash. It now saves the session and then calls
  the previous handler. It also saves the session for an uncaught Kotlin exception, through
  `setUnhandledExceptionHook`, and then calls the previous hook.
- Android: the handler was installed once per process and kept the capture it was installed with. It now
  saves the session of the most recently installed capture, so a second store or a recreated tooling module
  no longer writes the first one's session.

---

### [BC-163] Session payload functions are common, and one MIME mapping for exported files

**Type:** Behavioural

**Grep:** `encodeSessionPayload|decodeSessionPayload|SessionFileExport`
**File glob:** `**/*.kt`

**Before:**
```kotlin
val payload = encodeSessionPayload(json)
SessionFileExport(PlatformContext(context)).saveToDownloads(bytes, "session")
```

**After:**
```kotlin
val payload = encodeSessionPayload(json)
SessionFileExport(PlatformContext(context)).saveToDownloads(bytes, "session")
```

**Notes:**
- Source compatible. `encodeSessionPayload` and `decodeSessionPayload` were `expect` functions with one
  implementation per platform. They are now ordinary common functions over `gzipCompress` and
  `gzipDecompress`, and the output is the same standard Base64. On the JVM they moved from the
  `SessionPayload_jvmKt` facade class to `SessionCompressionKt`, so code compiled against an older Reaktiv
  needs a recompile rather than a swapped artifact.
- On Android, `gzipCompress` and `gzipDecompress` now live in the `SessionCompression_jvmKt` facade class that
  the JVM uses, instead of `SessionCompression_androidKt`. Recompile for the same reason.
- Android `saveToDownloads` now types the file the way the browser export does: `.gz` is `application/gzip`,
  `.json` is `application/json`, `.xml` is `application/xml`, and anything else is
  `application/octet-stream`. Before, every name that did not end in `.gz` was typed as JSON, so MediaStore
  could add `.json` to a name without an extension.
- In the browser, a gzip failure (for example a corrupt export) is still an `IllegalStateException` that
  carries the browser's own error message. The browser calls are now awaited as promises, so cancelling the
  coroutine that waits on them no longer leaves a callback behind.

---

### [AD-164] Each DevTools server owns its client bookkeeping, and targeted messages share one interface

**Type:** Replaces-deprecated

**Grep:** `RunningDevToolsServer|DevToolsMessage.Targeted|clientManager`
**File glob:** `**/*.kt`

**Replaces:** `DevToolsServer.getClientManager()` and `DevToolsServer.resetState()`, which reached one client
manager shared by every server the process started.

**Example:**
```kotlin
val server = DevToolsServer.startEmbedded(port = 0)
val publisher = server.clientManager.currentPublisher()
server.stop()

fun isForMe(message: DevToolsMessage, myId: String): Boolean =
    message !is DevToolsMessage.Targeted || message.targetClientId == myId
```

**Notes:** `RunningDevToolsServer.clientManager` is the bookkeeping of that server alone, so a test suite
that starts one server per test no longer resets shared state between them. `DevToolsMessage.Targeted` is
implemented by the messages addressed to one client: `RoleAssignment`, `FetchNetworkBody`,
`AddMarkerRequest` and `ServiceRequest`. See BC-165.

---

### [BC-165] The DevTools server decides and routes each message in one step

**Type:** Behavioural

**Grep:** `DevToolsServer.resetState|DevToolsServer.getClientManager|broadcastToListeners|broadcastToObservers|broadcastToOrchestrators|sendToPublisher|registerGhostDevice|removeGhostDevice|setPublisher|registerClient`
**File glob:** `**/*.kt`

**Before:**
```kotlin
DevToolsServer.resetState()
val server = DevToolsServer.startEmbedded(port = 0)
DevToolsServer.getClientManager().currentPublisher()
```

**After:**
```kotlin
val server = DevToolsServer.startEmbedded(port = 0)
server.clientManager.currentPublisher()
```

**Notes:**
- Every started server has its own `ClientManager`. `DevToolsServer.resetState()` and
  `DevToolsServer.getClientManager()` are deprecated and act on the most recently started server. The
  `ClientManager` methods the server used to call one by one (`registerClient`, `setPublisher`,
  `broadcastTo*`, `sendToPublisher`, `registerGhostDevice`, `removeGhostDevice`, `sendGhostSession`,
  `isGhostDevice`, `reset`) are deprecated and become internal next release. `currentPublisher()` and
  `getClient()` stay public.
- A role request is decided under one lock together with everything it causes, so two clients asking at the
  same moment can no longer interleave halfway through.
- A client's messages are delivered as coming from that client. A message sent as another client is
  dropped, unless the sender is an orchestrator observing that publisher, which is how time travel and a
  recorded session's playback reach its followers.
- Followers are sent actions and state only. Logic traces, crash reports, markers, session history, state
  reads and body chunks go to orchestrators. Followers ignored them before, so only bandwidth changes.
- The request for a recorded session's baseline goes to the orchestrators holding it, not to its followers.
- The server logs through `ReaktivDebug` instead of printing every message. The startup banner still prints.

---

### [BC-166] A DevTools crash report carries the diagnosis instead of a whole session export

**Type:** Breaking

**Grep:** `CrashReport\(|\.sessionJson`
**File glob:** `**/*.kt`

**Before:**
```kotlin
val diagnosis = report.sessionJson?.let { json.decodeFromString<SessionExport>(it).diagnosis }
```

**After:**
```kotlin
val diagnosis = report.diagnosis
```

**Notes:** `DevToolsMessage.CrashReport` used to carry a full session export on every crash, which the DevTools
UI decoded only to read its diagnosis. It now carries the `CrashDiagnosis` itself, built on the device from
the live capture, so a crash no longer sends megabytes over the socket. The device and the DevTools UI ship
in the same artifact and must be updated together. An export with the full session is still available from
the device's own export and from the DevTools UI. See AD-167.

---

### [AD-167] SessionCapture.diagnoseCrash

**Type:** Addition

**Grep:** `diagnoseCrash`
**File glob:** `**/*.kt`

**Example:**
```kotlin
val capture = toolingLogic.getSessionCapture()
val diagnosis = capture.diagnoseCrash(crash)
println(diagnosis.summary)
```

**Notes:** Builds the same `CrashDiagnosis` an export embeds, from the captured actions and logic events,
without encoding the session. Values are not redacted, since the diagnosis stays on the live path. See BC-166.

---

### [AD-168] SessionCapture streams logic events, logs and network exchanges

**Type:** Addition

**Grep:** `logicEvents|CapturedLogicEvent|capture.logs|capture.network`
**File glob:** `**/*.kt`

**Example:**
```kotlin
scope.launch {
    capture.logicEvents.collect { event ->
        when (event) {
            is CapturedLogicEvent.Started -> println("start ${event.event.methodName}")
            is CapturedLogicEvent.Completed -> println("done ${event.event.callId}")
            is CapturedLogicEvent.Failed -> println("failed ${event.event.callId}")
        }
    }
}
```

**Notes:** `logicEvents`, `logs` and `network` join `actions`, `crashes`, `stateReads` and `markers`. The capture
worker emits each record after storing it, so a flow is in the order the capture recorded, and a call's start
always comes before its completion. `network` carries the exchange as the tap reported it, with bounded body
previews. The capture keeps the full bodies for export. Slow collectors lose the oldest records, as with the
other flows. See BC-169.

---

### [BC-169] DevTools forwards logs, network and logic events from the session capture

**Type:** Behavioural

**Grep:** `DevToolsLogicObserver`
**File glob:** `**/*.kt`

**Before:**
```kotlin
LogicTracer.addObserver(DevToolsLogicObserver(clientId, scope, isConnected = { true }) { send(it) })
```

**After:**
```kotlin
capture.logicEvents.collect { event -> forward(event) }
```

**Notes:**
- `DevToolsService` used to add its own log sink, network listener and logic observer next to the ones the
  capture installs, and polled its buffers every 300 ms. It now forwards the capture's flows. Logic events
  go out in order from one collector, where each used to be sent from its own coroutine and could arrive
  out of order. Logs and network exchanges are batched when they arrive, so an idle device sends nothing.
- Logs, network exchanges and logic events now reach DevTools while the capture is running, the same as
  actions always did. Records produced while the device is not publishing are no longer held back and
  replayed later, since the session history a new observer receives already contains them.
- `DevToolsLogicObserver` is deprecated. Nothing installs it any more.
- The Ktor plugin no longer reports a cancelled response decode as a decode failure, and no longer swallows
  a cancellation while reading a body for the capture.

---

### [AD-170] DevTools protocol version handshake

**Type:** Addition

**Grep:** `DevToolsProtocol|protocolVersion|RegistrationRefused`
**File glob:** `**/*.kt`

**Example:**
```kotlin
DevToolsMessage.ClientRegistration(
    clientName = "Pixel 8",
    clientId = "pixel-8",
    platform = "Android 15",
    protocolVersion = DevToolsProtocol.VERSION
)
```

**Notes:** `DevToolsConnection` sends the version itself. A registration without it is read as
`DevToolsProtocol.LEGACY`. The server answers a client on another version with
`DevToolsMessage.RegistrationRefused` and closes the socket, and the device service shows the reason in its
status and stops reconnecting instead of retrying forever. See BC-171.

---

### [BC-171] Mixed DevTools versions are refused, and the wire drops its compatibility branches

**Type:** Breaking

**Grep:** `SessionHistorySync|NetworkBodyChunk|\.available|isGhost|\.success|crashException|eventCount|logicEventCount|moduleName`
**File glob:** `**/*.kt`

**Before:**
```kotlin
if (chunk.available) append(chunk.content)
```

**After:**
```kotlin
chunk.content?.let(::append)
```

**Notes:**
- A device, a DevTools server and a DevTools UI must run the same Reaktiv version. A client on another
  protocol version is refused at registration with a reason, where it used to connect and then fail to parse
  whatever the other side sent. Session files are unaffected: older exports still import.
- `NetworkBodyChunk.content` is null when the device no longer holds the body. `available` is deprecated and
  reads `content != null`.
- Session history always arrives as `SessionHistoryChunk`, a single chunk for a small history.
  `SessionHistorySync` is deprecated.
- Fields nothing reads any more are deprecated and no longer sent: `ClientRegistration.isGhost`,
  `RoleAcknowledgment.success`, `GhostDeviceRegistration.crashException`, `eventCount` and `logicEventCount`,
  and `StateSync.moduleName`.
- The DevTools server command line enables `ReaktivDebug`, so it prints registrations, role changes,
  disconnects and refusals. An embedded server stays quiet unless the host enables it.

---

### [BC-172] DevToolsCommand enum and string arguments deprecated

**Type:** Deprecation-removal

**Grep:** `DevToolsCommand\.|ServiceCommand\("devtools"`
**File glob:** `**/*.kt`

**Before:**
```kotlin
store.dispatch(
    ToolingAction.ServiceCommand(
        "devtools",
        DevToolsCommand.CONNECT,
        mapOf("url" to "ws://10.0.2.2:8080/ws", "role" to "PUBLISHER")
    )
)
```

**After:**
```kotlin
store.dispatch(DevToolsCommands.connect("ws://10.0.2.2:8080/ws", ClientRole.PUBLISHER))
```

**Notes:** The enum form keeps working and is mapped to the typed command. A role name that is not a
`ClientRole` still means no role, as before. The builders on `DevToolsCommands` did not change. See AD-173.

---

### [AD-173] Typed DevTools commands

**Type:** Replaces-deprecated

**Grep:** `DevToolsCommands\.(Connect|Disconnect|Reconnect|Follow|Unfollow)`
**File glob:** `**/*.kt`

**Replaces:** `DevToolsCommand` enum values carried with a `Map<String, String>` of arguments.

**Example:**
```kotlin
val command = DevToolsCommands.Follow(publisherClientId = "pixel-8")
store.dispatch(ToolingAction.ServiceCommand(DevToolsCommands.SERVICE_NAME, command))

when (command) {
    is DevToolsCommands.Connect -> println("connect to ${command.url}")
    is DevToolsCommands.Follow -> println("follow ${command.publisherClientId}")
    DevToolsCommands.Disconnect, DevToolsCommands.Reconnect, DevToolsCommands.Unfollow -> Unit
}
```

**Notes:** `DevToolsCommands.Command` is sealed, so a `when` over it is exhaustive. The builder functions return
these values. See BC-172.

---

### [BC-174] The DevTools UI exports the device's own session

**Type:** Behavioural

**Grep:** `allowRemoteRequests`
**File glob:** `**/*.kt`

**Before:**
```kotlin
DevToolsConfig(serverUrl = url, allowRemoteRequests = true)
```

**After:**
```kotlin
DevToolsConfig(serverUrl = url, allowRemoteRequests = true)
```

**Notes:**
- Exporting a live device from the DevTools UI used to rebuild a session file from what the UI had received,
  which left out the device logs, all but the last crash, and the device's redaction. The UI now asks the
  device for its own export, the same one `ToolingLogic.exportSessionJson()` produces, redacted the way the
  device is configured.
- An imported session is exported as it was imported, with the markers added in the UI since.
- A device that cannot answer, for example one with `allowRemoteRequests = false`, is still exported from
  what the UI observed, now including its logs. That file holds the values the live view showed, which are
  not redacted.

---

### [BC-175] DevToolsService control methods deprecated in favour of commands

**Type:** Deprecation-removal

**Grep:** `devToolsService\.(connect|disconnect|reconnect|follow|unfollow)\(`
**File glob:** `**/*.kt`

**Before:**
```kotlin
devToolsService.connect("ws://10.0.2.2:8080/ws", ClientRole.PUBLISHER)
devToolsService.follow()
```

**After:**
```kotlin
store.dispatch(DevToolsCommands.connect("ws://10.0.2.2:8080/ws", ClientRole.PUBLISHER))
store.dispatch(DevToolsCommands.follow())
```

**Notes:** The methods still work and forward to the same code the commands reach. A command goes through
the tooling module, so it is recorded like any other action and works from anywhere that can dispatch.
`send` and `isConnected` are unchanged. See AD-173.

---

### [BC-176] DevTools internals ask for an opt-in before they become internal

**Type:** Deprecation-removal

**Grep:** `DevToolsMessage|DevToolsConnection|ClientInfo|computeFindings|aggregateLogicStats|parseNavigationState|StateSizeTracker|CurlFormatter|GhostDevice|ConnectedClient`
**File glob:** `**/*.kt`

**Before:**
```kotlin
val findings = computeFindings(events)
```

**After:**
```kotlin
@OptIn(DevToolsInternalApi::class)
val findings = computeFindings(events)
```

**Notes:** The wire messages, `ClientInfo`, `DevToolsProtocol`, `DevToolsConnection`, the analysis helpers
(findings, logic, dispatch, thread and stall statistics, churn, state sizes, the navigation lens, the curl
formatter) and the server's `GhostDevice` and `ConnectedClient` are marked `@DevToolsInternalApi`. Using them
outside the DevTools module is a warning now and they become internal in the next release. `ClientRole`,
`DevToolsConfig`, `DevToolsService`, `DevToolsCommands`, `DevToolsServer` and the reads on `ClientManager`
stay public.

---

### [BC-177] StateReconstructor deprecated in favour of KeyframedReconstructor

**Type:** Deprecation-removal

**Grep:** `StateReconstructor`
**File glob:** `**/*.kt`

**Before:**
```kotlin
val state = StateReconstructor.reconstructAtIndex(initialStateJson, actions, index)
```

**After:**
```kotlin
val state = KeyframedReconstructor(initialStateJson, actions).stateAt(index)
```

**Notes:** Both apply the same deltas through the same module shadow. `KeyframedReconstructor` keeps a
snapshot every few hundred actions, so asking for many positions in a long session does not replay it from
the start each time. The DevTools UI now reads every position through one of them.

---

### [BC-178] DevTools performance warnings are the performance findings

**Type:** Behavioural

**Grep:** `computeFindings|aggregateStalls|stallCulprits|StallGroup`
**File glob:** `**/*.kt`

**Before:**
```kotlin
val groups = aggregateStalls(started, completed)
val findings = computeFindings(started, completed, sizes, churn, network)
```

**After:**
```kotlin
val findings = computeFindings(started, completed, sizes, churn, network, failed)
val warnings = findings.filter { it.category in PERFORMANCE_FINDING_CATEGORIES }
```

**Notes:**
- The Performance tab's "Warnings" chip counted every finding but opened a list it derived separately, so the
  number and the list could disagree. The list is now the performance findings themselves, and the chip
  counts exactly those.
- `computeFindings` takes the failed logic calls too and adds `congestion` (one method running three or more
  calls at once) and `contention` (several methods crowding one thread) findings, which the Findings tab now
  shows as well. The dispatch queue warning is the existing `dispatch-latency` finding, which used the same
  threshold.
- A `Finding` carries `advice` (meaning, impact and fix), the `culprits` it names and the `stacks` it was
  caught with. A stall finding keeps its own main thread stack.
- `aggregateStalls`, `stallCulprits` and `StallGroup` are deprecated. These are `@DevToolsInternalApi`.

---

### [BC-179] The tracing compiler plugin fails the build when its runtime does not match

**Type:** Behavioural

**Grep:** `io.github.syrou.reaktiv.tracing|reaktiv-tracing-compiler`
**File glob:** `**/*.gradle.kts`

**Before:**
```kotlin
// A missing or older reaktiv-tracing-runtime logged a warning and the module compiled untraced.
```

**After:**
```kotlin
// A missing or older reaktiv-tracing-runtime is a compile error naming the artifact or function.
dependencies {
    implementation("io.github.syrou:reaktiv-tracing-runtime:<the tracing plugin version>")
}
```

**Notes:**
- The Gradle plugin adds the runtime itself, so builds that apply it see no change. Only a build that wires the
  compiler plugin by hand, or pins a runtime of another version, now gets an error instead of silently losing
  its traces.
- Only classes that extend `ModuleLogic` are traced. A class whose supertype merely had "ModuleLogic" in its
  name was traced before.
- A dispatch origin is recorded for every call of a `Dispatch` value (`(ModuleAction) -> Unit`), whatever the
  variable is called. Before, only values named `dispatch` counted, and any one-argument function named
  `dispatch` counted even when it did not dispatch.
- The compiler plugin's `enabled` option is gone. The Gradle plugin only ever passed `true`, and a disabled
  build does not apply the compiler plugin at all.

---

### [BC-180] The tracing Gradle plugin knows its own version

**Type:** Behavioural

**Grep:** `reaktiv.tracing.version`
**File glob:** `**/*`

**Before:**
```kotlin
// The version of the added runtime came from the jar manifest, then -Dreaktiv.tracing.version,
// then `git describe` run in the consuming project, then 0.0.1-SNAPSHOT.
```

**After:**
```kotlin
// The runtime, annotations and compiler plugin always use the version the Gradle plugin was built with.
```

**Notes:**
- The `reaktiv.tracing.version` system property no longer overrides the version. To use another runtime, apply
  the Gradle plugin at that version.
- The tracing dependencies are added lazily instead of in `afterEvaluate`, and git is queried through
  `providers.exec`.

---

### [BC-181] The tooling's own methods are no longer traced

**Type:** Behavioural

**Grep:** `ToolingLogic`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// DevTools listed ToolingLogic.startCapture, stopCapture, addMarker and the export methods
// as traced logic calls next to the app's own.
```

**After:**
```kotlin
// Only the app's logic is traced. reaktiv-introspection applies the tracing plugin to its tests only.
```

**Notes:** The published reaktiv-introspection was compiled with the tracing compiler plugin, so the tooling's
own work showed up in the Performance tab and the logic trace. Nothing read those spans.

---

### [BC-182] Published dependencies match what each module exposes

**Type:** Behavioural

**Grep:** `kotlinx-datetime|components-resources|desktop.currentOs|ui-test-junit4|kotlinx-io`
**File glob:** `**/*.gradle.kts`

**Before:**
```kotlin
// reaktiv-navigation brought kotlinx-datetime, compose components-resources and, on the JVM, the Compose
// Desktop natives of the machine that published it plus ui-test-junit4, all unused at runtime.
// On the JVM, Android and wasm, reaktiv-core put coroutines and serialization on the runtime classpath only.
```

**After:**
```kotlin
dependencies {
    // Only if the app uses these itself and relied on Reaktiv to bring them.
    implementation("org.jetbrains.kotlinx:kotlinx-datetime:<version>")
    implementation("org.jetbrains.compose.components:components-resources:<version>")
}
```

**Notes:**
- Types from a dependency that appear in a module's public API are now `api` dependencies, so they are on
  the consumer's compile classpath: coroutines and kotlinx-serialization from reaktiv-core, reaktiv-core from
  every module whose API uses it, and the Compose runtime (plus foundation for reaktiv-navigation). Before,
  a JVM or Android app calling an API that returns a `StateFlow` failed to compile unless it declared
  coroutines itself.
- Removed because nothing used them: kotlinx-datetime and components-resources from reaktiv-navigation,
  components-resources from reaktiv-compose, a direct serialization dependency from reaktiv-network-ktor,
  and the explicit stdlib from reaktiv-tracing-annotations. The Android resource processing that
  reaktiv-compose and reaktiv-navigation switched on is off, since neither has resources, and the empty
  generated `Res` accessor classes are gone from their klib ABI.
- reaktiv-navigation's JVM artifact no longer depends on `compose.desktop.currentOs` (which resolved to the
  publishing machine's OS, for example `desktop-jvm-linux-x64`, on every consumer) or on `ui-test-junit4`.
  Both are test dependencies now. A desktop app declares `compose.desktop.currentOs` itself, as Compose
  Desktop requires.
- reaktiv-introspection asks for kotlinx-io 0.6.0 instead of 0.8.2, the version the Ktor 3.1 line Reaktiv
  targets uses, so it no longer upgrades kotlinx-io under an app that pins an older Ktor.
- No published module declares a strict version or a platform constraint. Every dependency is a plain
  minimum that Gradle resolves against the app's own versions.

---

### [BC-183] The DevTools UI left the published reaktiv-devtools artifact

**Type:** Behavioural

**Grep:** `reaktiv-devtools/build/dist|io.github.syrou.reaktiv.devtools.ui`
**File glob:** `**/*`

**Before:**
```kotlin
// reaktiv-devtools carried the DevTools web UI: every target depended on the Compose runtime, and the
// wasm artifact brought material3, material-icons-extended, components-resources, kotlinx-datetime and
// reaktiv-compose into any browser app that used the DevTools client.
// The UI bundle was built at reaktiv-devtools/build/dist/wasmJs/productionExecutable.
```

**After:**
```kotlin
// reaktiv-devtools is the client, protocol and server, with no Compose dependency on any target.
// The UI lives in the unpublished reaktiv-devtools-ui module:
// ./gradlew :reaktiv-devtools-ui:wasmJsBrowserDistribution
// reaktiv-devtools-ui/build/dist/wasmJs/productionExecutable
```

**Notes:**
- `./gradlew :reaktiv-devtools:runDevToolsServer` and `buildDevToolsServer` build and serve the UI from its new
  module as before. The bundle keeps its name (`reaktiv-devtools.js`), and the release packages copy it from
  the new path.
- The UI's classes were never meant as API. They were public in the wasm klib only because the UI compiled
  with explicit API off, and the Compose compiler added `$stable` fields to the JVM classes. Both are gone.
  An app that compiled Compose code against those `$stable` fields must recompile.
- `SpanKind`, `LogicMethodStart.kind`, `MethodStats.kind` and `SESSION_EXPORT_REQUEST` are public behind
  `@DevToolsInternalApi`, since the UI module reads them. They follow the other analysis helpers.
- On the JVM, reaktiv-devtools still carries the embeddable server, so it still depends on the Ktor server,
  CIO and kotlinx-io there. Moving the server into its own artifact would make server users add a
  dependency, so it waits for a release that can announce it.

---

### [AD-184] appLinkFiles generates the Android intent filter for custom scheme deep links

**Type:** Addition

**Grep:** `deepLinkScheme|androidDeepLinkIntentFilter`
**File glob:** `**/*.kt`

**Example:**
```kotlin
val files = navigationModule.linkMap().appLinkFiles(
    AppLinksConfig(
        host = "example.com",
        deepLinkScheme = "myapp",
        paths = setOf("home/leaderboard/player/*", "deeplink-demo")
    )
)

println(files.androidDeepLinkIntentFilter)
// <intent-filter>
//     <action android:name="android.intent.action.VIEW" />
//     <category android:name="android.intent.category.DEFAULT" />
//     <category android:name="android.intent.category.BROWSABLE" />
//     <data android:scheme="myapp" />
//     <data android:host="example.com" />
//     <data android:pathPattern="/home/leaderboard/player/.*" />
//     <data android:path="/deeplink-demo" />
// </intent-filter>
```

**Notes:**
- `AppLinksConfig` gains `deepLinkScheme` and `deepLinkHost`, and `AppLinkFiles` gains
  `androidDeepLinkIntentFilter`. The filter is generated when a scheme is given. It uses `deepLinkHost`,
  or `host` when that is not set.
- The scheme is trimmed, a trailing `://` is dropped and it is lowercased, because Android matches schemes
  case sensitively and expects them in lowercase.
- The paths are the chosen candidates without the web base path, since the app receives a custom scheme
  link's path as it is. The filter has no `autoVerify`, because Android does not verify custom schemes.
- `androidManifestIntentFilter` is now `null` when no path is chosen, and so is the deep link filter. A
  filter with a scheme and a host but no path opens the app for every address on that host.
- In DevTools, the App links dialog has a deep link scheme and host field, and the `AndroidManifest.xml`
  tab shows the App Links filter and the deep link filter, each with its own copy and download.
- The dialog's Generate button is now Generate and download. It saves every generated file once the device
  answers (`apple-app-site-association`, `assetlinks.json`, `AndroidManifest-app-links.xml`,
  `AndroidManifest-deep-links.xml`, whichever were generated). Before, it only filled the preview tabs.
  Ticking routes still only refreshes the preview. The browser may ask once to allow several downloads.
  Related: AD-139, AD-140.

---

### [BC-185] NavigationEntrySnapshot.params holds the entry's real params

**Type:** Behavioural

**Grep:** `NavigationEntrySnapshot|parseNavigationState`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// A captured entry's params read as one key wrapping the whole map:
parseNavigationState(stateJson)!!.backStack.last().params
// {values={"playerId":42}}
```

**After:**
```kotlin
parseNavigationState(stateJson)!!.backStack.last().params
// {playerId=42}
parseNavigationState(stateJson)!!.backStack.last().location
// home/leaderboard/player/42
```

**Notes:** The lens read an entry's `params` as a flat map, while `Params` has always been encoded as
`{"values": {...}}`. It now reads the values, with numbers and booleans as their own text and objects as
compact JSON. The DevTools Nav tab's Live view showed the wrapped form before this. `@DevToolsInternalApi`.
See AD-186.

---

### [AD-186] The DevTools navigation map shows the values the device's routes were opened with

**Type:** Addition

**Grep:** `NavigationEntrySnapshot.location|\.location`
**File glob:** `**/*.kt`

**Example:**
```kotlin
val entry = parseNavigationState(stateJson)!!.backStack.last()
entry.path
// home/leaderboard/player/{playerId}
entry.location
// home/leaderboard/player/42
```

**Notes:**
- `NavigationEntrySnapshot.location` fills the path params with the entry's values, encoded for a link.
  A param without a value stays a `{placeholder}`.
- In the Nav map, every route on the device's back stack draws its values in place of the
  placeholders, so the route showing `player/{playerId}` reads `player/42`.
- Selecting such a route adds an "On the device" section to the inspector. It says whether the route is
  showing or how far below the top it sits, shows the location and each param, and copies the location,
  every param, a single value, or `name=value`.
- Both follow the selected action and time travel, like the rest of the map. Related: BC-185, AD-138.

---

### [BC-187] Minified Android apps keep ModuleState class names

**Type:** Behavioural

**Grep:** `persistenceManager\(|loadState\(`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// A minified build persisted state under obfuscated names, which change with every release:
// {"e.b0":{"type":"com.example.FormState","text":"hello"}}
```

**After:**
```kotlin
// A minified build persists state under the names a debug build uses:
// {"com.example.FormState":{"type":"com.example.FormState","text":"hello"}}
// {"com.example.SettingsModule.SettingsState":{"type":"com.example.SettingsModule.SettingsState"}}
```

**Notes:**
- reaktiv-core's AAR now carries consumer keep rules as `proguard.txt`, which AGP applies automatically.
  They keep the names of classes implementing `ModuleState` or `Module` and of classes extending
  `ModuleAction` or `ModuleLogic`, the enclosing classes of nested state classes up to two levels, and the
  `InnerClasses` and `EnclosingMethod` attributes. Members are still shrunk and obfuscated. Every Reaktiv
  module depends on reaktiv-core, so the rules also cover navigation's and introspection's own modules.
- Why: the store keys persisted and hydrated state by `qualifiedName`. Under R8 the names were obfuscated
  and reassigned between releases, so `loadState()` silently dropped state saved by the previous release,
  and nested states were named `Outer$State` instead of `Outer.State`.
- Upgrading: state a minified app persisted with an earlier Reaktiv is stored under obfuscated keys. It does
  not restore after this upgrade (it would not have restored after the next release either). From the first
  save on, keys are stable.
- A state class nested more than two levels deep needs its enclosing classes kept by the app.

---

### [AD-188] Graphs can show their screens side by side on wider windows

**Type:** Addition

**Grep:** `paneLayout|PaneLayout\(|currentPaneColumn|windowWidthClass`
**File glob:** `**/*.kt`

**Example:**
```kotlin
object MailGraph : Graph {
    override val route = "mail"

    override val paneLayout = PaneLayout {
        expanded(
            column(InboxScreen),
            column(MessageScreen, ThreadScreen)
        ) { inbox, message ->
            Row(Modifier.fillMaxSize()) {
                inbox(Modifier.weight(0.4f))
                if (message.isShowing) {
                    VerticalDivider()
                    message(Modifier.weight(0.6f))
                }
            }
        }

        large(
            column(InboxScreen),
            column(MessageScreen, ThreadScreen),
            column(ReplyModal)
        ) { inbox, message, reply ->
            Row(Modifier.fillMaxSize()) {
                inbox(Modifier.weight(0.25f))
                if (message.isShowing) {
                    VerticalDivider()
                    message(Modifier.weight(0.45f))
                }
                if (reply.isShowing) {
                    VerticalDivider()
                    reply(Modifier.weight(0.3f))
                }
            }
        }
    }
}

graph(MailGraph) {
    start(InboxScreen)
    screens(InboxScreen, MessageScreen, ThreadScreen)
    modals(ReplyModal)
}
```

**Notes:**
- `Graph.paneLayout` is `null` by default, so existing graphs behave as before. The graph DSL is unchanged.
- Each block names a `WindowWidthClass` (`medium`, `expanded`, `large`, `extraLarge`, or `at(...)` for a list
  of columns) and gives a composable one `PaneSlot` per column. A window without its own block uses the
  nearest smaller one. Compact windows, and sizes below the smallest block, keep the single stack.
- A column shows the topmost of its navigatables, and the others stack inside it with their normal
  transitions and back gestures. `slot(modifier) { empty }` draws the column, `slot.isOpen` says whether
  anything is open in it.
- `slot.isShowing` is also true while a screen is still animating in or out of the column, or is being
  revealed by a back gesture. Wrap a slot in `if (slot.isShowing)` to show a detail column only after a
  navigation opens something in it. The other columns take its space until then, and on back it stays for
  the closing transition before it collapses.
- Modals keep showing on top as before. Only a modal placed in a column at the current width class is drawn
  inline in that column, and only at that size.
- There is one back stack at every width. Opening a navigatable that is already showing in the graph's panes
  replaces it and everything opened after it, on phones as well, so rotating or resizing never changes
  history.
- `NavigationRender` measures its own width and dispatches `NavigationAction.SetWindowWidthClass` when the
  class changes, only for modules that declare a pane layout. Content waits for that first measurement.
  `NavigationState.windowWidthClass`, `paneGraph` and `paneColumns` expose the result.
- `BackstackLifecycle.visibility` is true for every entry shown in a column while the current entry is one
  of them, and `visibleLayers` lists those entries.
- `currentPaneColumn()` returns the column a screen is drawn in, or `null` outside a pane layout. A screen
  can use it to hide its back arrow when the list sits beside it.
- `createNavigationModule` fails when a pane layout places a navigatable that is not registered inside that
  graph or a graph nested in it.

---

### [AD-189] Extensions published after a DevTools sync reach the UI

**Type:** Addition

**Grep:** `publishExtension|capture.extensions`
**File glob:** `**/*.kt`

**Example:**
```kotlin
val capture = toolingLogic.getSessionCapture()
capture.extensions.collect { extensions ->
    println(extensions.keys)
}
```

**Notes:**
- `SessionCapture.extensions` is a `StateFlow` of every extension published through
  `ToolingServiceContext.publishExtension`.
- The DevTools publisher sends its session history again when an extension arrives after a sync. Before,
  extensions only travelled with a sync, and tooling services start one after another. A UI that attached
  between the DevTools service starting to publish and `NavigationLinks` starting never received the
  navigation map. That is the race behind the CI-only `NavigationMapE2ETest` failure.

---
### [BC-190] Deprecated types removed: Logic, InternalStoreOperations, SessionHistorySync, DeviceLogEntry, StateReconstructor

**Type:** Deprecation-removal

**Grep:** `\bLogic\b|InternalStoreOperations|asInternalOperations|applyExternalStates|beginExternalControl|endExternalControl|markExternallyDriven|SessionHistorySync|DeviceLogEntry|StateReconstructor`
**File glob:** `**/*.kt`

**Before:**
```kotlin
class MyLogic : Logic

store.asInternalOperations()?.beginExternalControl()
store.applyExternalStates(states)
store.endExternalControl()

val state = StateReconstructor.reconstructAtIndex(initialStateJson, actions, index)
```

**After:**
```kotlin
class MyLogic : ModuleLogic()

store.externalState()?.beginControl()
store.externalState()?.hydrate(states, HydrateSource.External("DevTools"))
store.externalState()?.endControl()

val state = KeyframedReconstructor(initialStateJson, actions).stateAt(index)
```

**Notes:** Replacements are in AD-191.

- **Core:** the `Logic` marker interface is gone and `ModuleLogic` no longer implements it (deprecated in
  BC-132). `InternalStoreOperations` is gone, together with `StoreAccessor.asInternalOperations()` and the
  `Store` members `applyExternalStates`, `beginExternalControl`, `endExternalControl` and
  `markExternallyDriven` (deprecated in AD-142). Use `externalState()`, which is null unless the store grants
  outside state. Instead of `markExternallyDriven()`, implement `ExternalStateRequester` on a module and return
  true from `startsUnderExternalControl()`.
- **DevTools:** `DevToolsMessage.SessionHistorySync` is gone. History arrives as `SessionHistoryChunk`, one
  chunk for a small history. No client the server accepts sends it: publishers stopped in the release that
  introduced protocol version 2, and the server refuses other versions (BC-171). `DeviceLogEntry` is gone, logs
  travel as `CapturedLog` (BC-85).
- **Introspection:** `StateReconstructor` is gone (BC-177). `KeyframedReconstructor.stateAt` returns the
  initial state for a negative index, where `reconstructAtIndex` returned the state after the first action.
- Why now: Kotlin/Native 2.4.20 crashes when it links an app with a suspend extension function whose receiver
  type, or a supertype of it, is a class or interface deprecated with `ReplaceWith`. The crash is
  `IrConstructorCallImpl is not expected ... kotlin.ReplaceWith` in `linkReleaseFrameworkIosArm64`. `Logic` sat
  under every `ModuleLogic` subclass and `InternalStoreOperations` under `Store`, so `suspend fun MyLogic.load()`
  or `suspend fun Store.refresh()` broke iOS builds of apps on Kotlin 2.4.20 with Reaktiv 0.15.69 to 0.15.72.
  Only bodies that call another suspend function before their last expression crash. Upgrading Reaktiv is
  enough, no app change is needed.

---

### [AD-191] Replacements for the types removed in BC-190

**Type:** Replaces-deprecated

**Grep:** `externalState\(\)|ExternalStateRequester|KeyframedReconstructor|SessionHistoryChunk|CapturedLog`
**File glob:** `**/*.kt`

**Replaces:** `Logic`, `InternalStoreOperations` with `asInternalOperations()` and the `Store` external control
members, `DevToolsMessage.SessionHistorySync`, `DeviceLogEntry` and `StateReconstructor` (see BC-190).

**Example:**
```kotlin
class SyncLogic(private val storeAccessor: StoreAccessor) : ModuleLogic() {
    suspend fun mirror(states: Map<String, ModuleState>) {
        val access = storeAccessor.externalState() ?: return
        access.beginControl()
        access.hydrate(states, HydrateSource.External("Mirror"))
        access.endControl()
    }
}

object SyncModule : ModuleWithLogic<SyncState, SyncAction, SyncLogic>, ExternalStateRequester {
    override val initialState = SyncState()
    override val reducer: (SyncState, SyncAction) -> SyncState = { state, _ -> state }
    override val createLogic: (StoreAccessor) -> SyncLogic = { SyncLogic(it) }
    override fun startsUnderExternalControl(): Boolean = true
}

val reconstructor = KeyframedReconstructor(history.initialStateJson, history.actions)
val stateAtFive = reconstructor.stateAt(5)
```

**Notes:** All of these shipped before the removal: `externalState()` and `ExternalStateRequester` in AD-142,
`SessionHistoryChunk` in BC-171, `CapturedLog` in BC-85 and `KeyframedReconstructor` in BC-177. A module that
implements `ExternalStateRequester` makes a store with the default `ExternalStatePolicy.OnRequest` grant outside
state, which is what `externalState()` needs to return non-null.

---

### [AD-194] rootDestinations() declares a host's peer children

**Type:** Replaces-deprecated

**Grep:** `rootDestinations(`
**File glob:** `**/*.kt`

**Replaces:** `Graph.startAnchorsChildren`, which decided for a whole host rather than per child

**Example:**
```kotlin
graph(HomeGraph) {
    start(route = { _ -> DashboardScreen })
    screenGroup(HomeScreenGroup)
    modals(NewReleaseModal, InvitationModal)
    screens(NotificationManager)
    layout { content -> HomeScaffold(content) }
    graph(CatalogueGraph) {
        start(CatalogueScreen)
        screens(CatalogueScreen, ReleaseInfo)
    }
    graph(InsightsGraph) {
        start(route = { store -> if (store.ready()) Insights else Reason })
        screens(Insights, Reason)
    }
    graph(WalletGraph) {
        start(WalletOverview)
        screens(WalletOverview, UserWallet)
    }
    graph("account") {
        start(AccountOverview)
        screens(AccountOverview)
    }
    rootDestinations(DashboardScreen, CatalogueGraph, InsightsGraph, WalletGraph)
}
```

A root destination roots the back stack, so going back from one leaves the app. Anything else
on the host keeps the host start anchored beneath it:

```
home                                 -> [Dashboard]
home/insights                        -> [Insights], or [Reason]
home/catalogue/release-info?id=1     -> [Catalogue, ReleaseInfo]
home/wallet/wallet-overview          -> [WalletOverview]
home/wallet/user                     -> [WalletOverview, UserWallet]
home/new-release                     -> [Dashboard, NewReleaseModal]
home/invitation/team                 -> [Dashboard, InvitationModal]
home/account/account-overview        -> [Dashboard, AccountOverview]
home/notification-manager            -> [Dashboard, NotificationManager]
```

In-app navigation lands the same way, so a bottom bar can use a plain `navigateTo`:

```kotlin
navigation { navigateTo("home/insights") }
// from [Catalogue, ReleaseInfo]          -> [Insights]
// from [Insights, InsightsArtist]        -> [Insights], re-targeting pops to the root
navigation { navigateTo(UserWallet) }
// from [WalletOverview, AccountOverview] -> [WalletOverview, UserWallet]
// from [Catalogue, ReleaseInfo]          -> [UserWallet]
navigation { navigateTo(AccountOverview) }
// from [WalletOverview]                  -> [WalletOverview, AccountOverview], a section pushes
```

**Notes:** Declared on the graph builder rather than on the `Graph` object, so a graph declared
with the id-only `graph("id") { }` form can declare root destinations too. A child declared that
way has no object to name, so name it by the `NavigationGraph` the `graph("id") { }` call returns
or by `NavigationPath("id")`. Calls accumulate. Everything the host owns that is not a root
destination, and anything not inside one, behaves as it does on any other graph.

Entries of other root destinations are dropped when one is navigated to, and so is anything
outside the host, so the target's own chain is what remains. Entries already inside the root
destination being navigated to are kept, which is what makes an ordinary push inside a tab work
unchanged. A target already in the stack is still pushed rather than popped to unless it is the
root destination itself, since the same screen is legitimately pushed again with other params.

The decision is taken from the declaration alone, before any start selector runs, so a link to a
root destination evaluates neither the root start nor the host start. That matters when a start
has side effects such as config loading. Rejected when the module is built: a root destination
that is not registered inside the declaring graph, and a modal as one, which would be a back
stack whose only entry can never be dismissed (see BC-192). See AD-195 for marking the selected
item, and BC-193 for the flag this replaces.

---

### [AD-195] NavigationState.currentRootDestination

**Type:** Addition

**Grep:** `currentRootDestination`
**File glob:** `**/*.kt`

**Example:**
```kotlin
@Composable
fun HomeBottomBar() {
    val navState by selectState<NavigationState>().collectAsState()
    val dispatcher = rememberDispatcher()
    NavigationBar {
        Tabs.forEach { tab ->
            NavigationBarItem(
                selected = navState.currentRootDestination == tab.path,
                onClick = { dispatcher.launch { navigation { navigateTo(tab.path) } } },
                icon = { Icon(tab.icon, null) }
            )
        }
    }
}
```

**Notes:** The full path of the declared root destination the back stack sits on, or `null` when
it sits on none. It answers for the bottom of the stack rather than the current entry, so a
section or a modal opened over a root destination keeps that one marked. Named for the
declaration rather than for the current entry on purpose, so it is not read as Jetpack's
`NavController.currentDestination`. Derived by the reducer from the back stack and the
declarations, like every other value on `NavigationProjection`. Requires `rootDestinations()`,
see AD-194.

---

### [AD-196] Modal.dismissLabel

**Type:** Addition

**Grep:** `dismissLabel`
**File glob:** `**/*.kt`

**Example:**
```kotlin
object FilterSheet : Modal {
    override val route = "filters"
    override val enterTransition = NavTransition.SlideUpBottom
    override val exitTransition = NavTransition.SlideOutBottom
    override val dismissal = Dismissal.Dismissable
    override val dismissLabel: TitleResource = { stringResource(Res.string.close_filters) }

    @Composable
    override fun Content(params: Params) { /* sheet */ }
}
```

**Notes:** What a screen reader announces for the backdrop when `dismissal.tapOutside` allows
dismissal. Defaults to null, since the library ships no user-facing text. Without a label the
backdrop stays inert for screen readers, though tapping it still dismisses. See BC-194.

---

### [AD-197] composeState with a selector

**Type:** Addition

**Grep:** `composeState<\w+, `
**File glob:** `**/*.kt`

**Example:**
```kotlin
@Composable
fun BackStackDepth() {
    val depth by composeState<NavigationState, Int> { it.backStack.size }
    Text("Depth: $depth")
}
```

**Notes:** Observes one value of a module state and recomposes only when that value changes by
`equals`, so a reader of `NavigationState` that needs the back stack size is not recomposed by
every scrub frame or width change. A selector that captures changing values applies in the
composition where it changes, and a swapped store is followed the same way `composeState<S>()`
follows it. It is an overload of `composeState`, which stays the single state observation API
(BC-13 removed the separate `select` delegate). `composeState<S>()` itself is unchanged.

---

### [AD-198] InterceptBack

**Type:** Addition

**Grep:** `InterceptBack(`
**File glob:** `**/*.kt`

**Example:**
```kotlin
@Composable
fun TrackEditor(hasUnsavedChanges: Boolean) {
    val store = rememberStore()
    val scope = rememberCoroutineScope()
    InterceptBack(enabled = hasUnsavedChanges) {
        scope.launch { store.navigation { navigateTo("discard-changes") } }
    }
    TrackForm()
}
```

**Notes:** Lets UI inside a screen take back before the screen's own `dismissal` applies, for an
expanded sheet, a focused field or a prompt about unsaved changes. While it is enabled and the
entry it is composed in is on top, Android back and the Apple edge swipe (BC-195) call it instead
of going back, and the swipes that move the screen with the finger do not start, so the screen
does not slide out before the prompt shows. The most recently composed enabled interceptor wins.
One on a screen covered by another entry, such as a modal, waits until its screen is on top again.
Composed outside any screen it applies whatever is on top, and outside `NavigationRender` it does
nothing. How a screen itself leaves still belongs in `dismissal`. It replaces a
`navigationevent` `NavigationBackHandler` placed inside a screen, which Reaktiv's own back handling
does not see.

---

### [BC-199] Guards get the params of the screen being entered

**Type:** Breaking | Addition

**Grep:** `NavigationGuard|suspend \(StoreAccessor\) -> GuardResult|evaluateGuard\(`
**File glob:** `**/*.kt`

**Before:**
```kotlin
val requireAuth: suspend (StoreAccessor) -> GuardResult = { store ->
    if (store.selectState<AuthState>().value.isAuthenticated) GuardResult.Allow
    else GuardResult.RedirectTo(LoginScreen)
}
val result = requireAuth(store)
```

**After:**
```kotlin
val requireAuth: NavigationGuard = { store ->
    if (store.selectState<AuthState>().value.isAuthenticated) GuardResult.Allow
    else GuardResult.RedirectTo(LoginScreen)
}
val result = requireAuth(GuardContext(Params.empty()), store)

intercept(
    guard = { store ->
        val projectId = params.getString("projectId")
        if (projectId in store.selectState<ProjectState>().value.ownProjectIds) GuardResult.Allow
        else GuardResult.RedirectTo(ProjectListScreen)
    }
) {
    screens(ProjectScreen)
}
```

**Notes:** `NavigationGuard` is now `suspend GuardContext.(StoreAccessor) -> GuardResult`, and
`GuardContext.params` holds the params of the screen being entered, the same for a `navigateTo`,
a link and a pending navigation that resumes after sign in. A guard can then check the item a
navigation names, such as a project that has to belong to the signed in user. Guards written as
lambdas inside `intercept` compile unchanged. A guard declared with the old function type must be
declared as `NavigationGuard`, and code that calls a guard directly passes a `GuardContext` first.
`evaluateGuard` in reaktiv-test-navigation takes the params as an optional second argument. A guard
with a `cacheKey` now keeps its answer per params as well as per key, so it runs again when the
same zone is entered with other params. `CacheKeySelector` itself is unchanged, since dynamic start
selectors share it and run without params.

---

### [AD-200] A screen or modal can declare its own guard

**Type:** Addition

**Grep:** `override val guard`
**File glob:** `**/*.kt`

**Example:**
```kotlin
object ProjectSettingsScreen : Screen {
    override val route = "project-settings"
    override val enterTransition = NavTransition.SlideInRight
    override val exitTransition = NavTransition.SlideOutLeft
    override val guard: NavigationGuard = { store ->
        if (store.selectState<PlanState>().value.hasTeamFeatures) GuardResult.Allow
        else GuardResult.RedirectTo(UpgradeScreen, Params.of("source" to "project-settings"))
    }

    @Composable
    override fun Content(params: Params) { /* settings */ }
}
```

**Notes:** `Navigatable.guard` runs after every `intercept` guard around the destination, each time
a navigation enters it, with the params it is entered with (BC-199). A `navigateTo`, a link, a
resumed pending navigation and a restored history entry all run it. Going back to the screen does
not, and neither does the destination a guard redirects to, which also keeps two guards from
sending a navigation back and forth. A screen with a guard is not built beneath a destination from
its path, the same way an ancestor behind an `intercept` it has not passed is left out. Use it for
what one destination needs, such as access to its feature or the item its params name, and
`intercept` for a rule that covers an area. The link map lists it after the `intercept` guards
around the route, and tracing reports it as `screenGuard(route)`.

---

### [AD-201] Guard redirects can pass params to their target

**Type:** Addition

**Grep:** `RedirectTo\(|PendAndRedirectTo\(`
**File glob:** `**/*.kt`

**Example:**
```kotlin
GuardResult.RedirectTo(UpgradeScreen, Params.of("source" to "project-settings"))
GuardResult.PendAndRedirectTo(LoginScreen, params = Params.of("reason" to "session-expired"))
```

**Notes:** `RedirectTo` and `PendAndRedirectTo` take optional `params` that the redirect target
opens with, such as why an upgrade screen was shown. They default to none, so existing redirects
are unchanged.

---

### [BC-202] The loading modal of a slow guard shows inside the shared layout, and a new destination cancels it

**Type:** Behavioural | Addition

**Grep:** `loadingModal\(|isEvaluatingNavigation|SetEvaluating\(`
**File glob:** `**/*.kt`

**Before:**
```kotlin
// A slow guard covered the whole app with the loading modal, and a tap or back press waited
// behind it or did nothing.
```

**After:**
```kotlin
val state = store.selectState<NavigationState>().value
state.isEvaluatingNavigation // true while a slow guard runs
state.evaluatingInGraph // "tabs" when the screen on top and the destination share that layout
```

**Notes:** The loading modal now shows inside the deepest graph layout that the screen on top and
the destination share, so chrome such as a bottom bar stays on screen and usable while one of its
sections loads. With no shared layout, during bootstrap and when restoring browser history it
covers the whole app as before. `NavigationState.evaluatingInGraph` names the graph and
`NavigationAction.SetEvaluating` carries it. While the loading modal shows, a navigation to another
destination, a link or a browser history step cancels the one that waits instead of queueing behind
it, and a back press cancels it and stays on the current screen instead of doing nothing. Closing a
modal or going back from code does not, since apps often do that in the same tap that started the
navigation, and neither does an alert on the system layer, which shows over the loading modal. The
cancelled navigation returns
`NavigationOutcome.Dropped`, and a cancelled link `LinkOutcome.Ignored`. The platform back handler
stays enabled while a slow guard runs after bootstrap, so back cancels it on the first screen too.
A navigation behind a guard that answers within its threshold is never cancelled and queues as
before.

---

### [BC-203] A custom scheme link with only a host keeps its query

**Type:** Behavioural

**Grep:** `openLink\(`
**File glob:** `**/*.kt`

**Before:**
```kotlin
store.openLink("myapp://callback?result=failed") // the alias for myapp://callback got no params
```

**After:**
```kotlin
store.openLink("myapp://callback?result=failed") // the alias gets result=failed
```

**Notes:** A link with nothing between its host and its query lost the query, because only text
after a `/` was read as the path. Its query now reaches the alias it matches, the same as for
`myapp://callback/?result=failed`.

---

### [BC-204] A guard redirect keeps the steps before the screen it refuses

**Type:** Behavioural

**Grep:** `GuardResult.RedirectTo`
**File glob:** `**/*.kt`

**Before:**
```kotlin
store.navigation {
    popUpTo("list")
    navigateTo("guarded") // a guard redirects to "not-ready"
}
// back stack: home, list, detail, not-ready
```

**After:**
```kotlin
store.navigation {
    popUpTo("list")
    navigateTo("guarded") // a guard redirects to "not-ready"
}
// back stack: home, list, not-ready
```

**Notes:** A `RedirectTo` used to replace the whole navigation with the redirect target, so a
`popUpTo` that cleared a detail pane before opening something in it was lost, and the redirect target
stacked on top of what the pane held. The steps before the refused screen now apply and the redirect
target takes the refused screen's place. Steps after it are still dropped, since they were meant to
follow a screen that never opened. `PendAndRedirectTo` still reroutes the whole navigation.

---

### [AD-205] A screen's own guard sets its loading threshold

**Type:** Addition

**Grep:** `override val guard`
**File glob:** `**/*.kt`

**Example:**
```kotlin
object ArtistInsightsScreen : Screen {
    override val route = "artist-insights"
    override val enterTransition = NavTransition.SlideInRight
    override val exitTransition = NavTransition.SlideOutLeft
    override val guard: NavigationGuard = { store -> /* may need the network */ GuardResult.Allow }
    override val guardLoadingThreshold = 500.milliseconds

    @Composable
    override fun Content(params: Params) { /* insights */ }
}
```

**Notes:** `Navigatable.guardLoadingThreshold` is how long the screen's own `guard` (AD-200) may
take before the loading modal shows, as `intercept`'s `loadingThreshold` is for its guard. It
defaults to the same 200 ms. Raise it for a guard that often needs the network, so a check that
answers soon after a tap shows no loading at all.

---

### [AD-206] The loading modal stays up for a minimum time once shown

**Type:** Addition

**Grep:** `LoadingModal`
**File glob:** `**/*.kt`

**Example:**
```kotlin
object AppLoading : LoadingModal {
    override val route = "loading"
    override val enterTransition = NavTransition.Fade
    override val exitTransition = NavTransition.FadeOut
    override val minimumDisplay = 500.milliseconds

    @Composable
    override fun Content(params: Params) { /* spinner */ }
}
```

**Notes:** `LoadingModal.minimumDisplay` keeps the loading modal up for that long once a slow guard
or start has shown it, so a check that answers just after its loading threshold leaves a short
loading screen instead of a flash. It defaults to zero, which hides it as soon as the check is done,
as before. Startup is never held, since that would only delay the first screen, and neither is a
navigation another one cancelled, so the new one shows at once.

---

### [BC-207] Guards get the path params of the screen being entered

**Type:** Behavioural

**Grep:** `override val guard|intercept\(`
**File glob:** `**/*.kt`

**Before:**
```kotlin
object ProjectScreen : Screen {
    override val route = "project/{projectId}"
    override val guard: NavigationGuard = { store ->
        val projectId = params.getString("projectId")
        if (projectId in store.selectState<ProjectState>().value.ownProjectIds) GuardResult.Allow
        else GuardResult.RedirectTo(ProjectListScreen)
    }
    ...
}

store.openLink("project/42") // the guard read projectId as null and redirected
```

**After:**
```kotlin
store.openLink("project/42") // the guard reads projectId as "42", the same as the screen
```

**Notes:** `GuardContext.params` held only the params passed next to the route, so a guard read
null for a path param whenever the navigation named the screen by its path, such as a link, a
reloaded web URL, `navigateTo("project/42")` or a pending navigation that came from one of them. A
navigation that passed the value as a param worked. `intercept` guards and a screen's own guard now
get the params the screen is entered with: the navigation's params plus the values in its path, the
path winning when both name a key, and path params as text, so `navigateTo(ProjectScreen,
"projectId" to 42)` gives the guard `"42"` like the screen. A guard with a `cacheKey` keeps its
answer per these params, so it runs again for another value in the path. A navigation that lacks a
path param now fails with `MissingPathParamsException` before its guards run instead of after them.
Only guards that read a path param need review, and a workaround that read the value elsewhere,
such as from the current location, can go.

---

### [BC-208] A closed store cancels a dispatch and reports an awaited one as an error

**Type:** Behavioural

**Grep:** `\.close\(\)|\.cleanup\(\)|dispatchAndAwait`
**File glob:** `**/*.kt`

**Before:**
```kotlin
storeAccessor.launch {
    cache.write(entry) // the store closes while this runs
    storeAccessor.dispatch(CacheAction.Written) // IllegalStateException crashed the coroutine
}

val result = store.dispatchAndAwait(SomeAction) // threw once the store was closed
```

**After:**
```kotlin
storeAccessor.launch {
    cache.write(entry)
    storeAccessor.dispatch(CacheAction.Written) // CancellationException, so the coroutine ends as cancelled
}

val result = store.dispatchAndAwait(SomeAction) // DispatchResult.Error(IllegalStateException("Store is closed"))
```

**Notes:** An action still queued when the store closed already got `DispatchResult.Error` in
`dispatchAndAwait`, see BC-45, while one that reached the store just after it closed threw
`IllegalStateException`, so the outcome depended on timing. `dispatchAndAwait` now returns that
`DispatchResult.Error` either way, as its contract says. `dispatch` still fails when the store is
closed, but with `CancellationException("Store is closed")`, as sending to a cancelled channel does.
A coroutine of the store that `close()` cancelled while it was inside work that doesn't stop at
cancellation, such as a blocking write, used to crash once it dispatched, and now ends as cancelled.
`CancellationException` extends `IllegalStateException`, so code that caught the old exception still
catches it. Code that caught it around `dispatchAndAwait` reads the `DispatchResult.Error` instead.

---

### [BC-209] A typed param reads from text and writes as text through its serializer

**Type:** Behavioural

**Grep:** `getTyped<|withTyped\(|put\(`
**File glob:** `**/*.kt`

**Before:**
```kotlin
@Serializable
enum class Period {
    @SerialName("weekly")
    WEEKLY,

    @SerialName("all_time")
    ALL_TIME,
}

Params.of("period" to "all_time").getTyped<Period>("period") // null, only scalars read from text
Params.empty().withTyped("period", Period.ALL_TIME).getString("period") // "\"all_time\"", its JSON
navigateTo("stats/{type}") { put("type", Period.ALL_TIME) } // stats/"all_time"
```

**After:**
```kotlin
Params.of("period" to "all_time").getTyped<Period>("period") // Period.ALL_TIME
Params.empty().withTyped("period", Period.ALL_TIME).getString("period") // "all_time"
navigateTo("stats/{type}") { put("type", Period.ALL_TIME) } // stats/all_time
```

**Notes:** A param that arrives as text, such as a link's query or path param, now reaches the
type's serializer when the type isn't a scalar, so an enum reads by its serial name. Text that
names no entry still reads as null, and so does
the Kotlin name of an entry whose serial name differs, so the serial names are what a link spells.
A typed param whose JSON is a string reads as that string, so a typed enum fills a path parameter
and `getString` with its serial name instead of its quoted JSON, and reads back as itself. Objects
and lists still read as their JSON text. Code that stripped the quotes from `getString` of a typed
enum no longer needs to.

---

### [AD-210] A screen's own guard can decide again after an action

**Type:** Addition

**Grep:** `override val guard`
**File glob:** `**/*.kt`

**Example:**
```kotlin
object PlanOfferScreen : Screen {
    override val route = "plan-offer"
    override val enterTransition = NavTransition.Fade
    override val exitTransition = NavTransition.FadeOut
    override val guard: NavigationGuard = { store ->
        if (store.selectState<PlanState>().value.hasInsights) GuardResult.RedirectTo(InsightsScreen)
        else GuardResult.Allow
    }
    override val guardDecidesAgainOn: (ModuleAction) -> Boolean = { it is PlanAction.SetPlan }

    @Composable
    override fun Content(params: Params) { /* offers a plan */ }
}
```

**Notes:** `Navigatable.guardDecidesAgainOn` names the actions after which the screen's own
`guard` (AD-200) decides again. Once such an action is applied while the entry is in the back
stack, the guard runs again with the entry's params as soon as the entry is the current one,
through the navigation lock and the loading threshold (AD-205), and its answer is carried out as
on entering: an allow keeps the entry, a redirect replaces it with the destination, and a
rejection steps back from it. The `intercept` guards around it are not asked again. It is set off
by the dispatched action rather than by observing state, so name the action that reports the
change. Without it a guard still runs only when its screen is entered.

---

### [AD-211] The DevTools server asks the publisher's tooling services over HTTP

**Type:** Addition

**Grep:** `NavigationLinks.MAP_REQUEST`
**File glob:** `**/*.kt`

**Example:**
```kotlin
createToolingModule(config, platformContext) {
    install(DevToolsService(DevToolsConfig(serverUrl = "ws://10.0.2.2:8080/ws", defaultRole = ClientRole.PUBLISHER)))
    install(NavigationLinks())
}

// From a script on the machine running the server:
// curl http://localhost:8080/api/services/navigation-links/map
// curl -X POST -d '{"link":"news/article/kotlin"}' http://localhost:8080/api/services/navigation-links/open
```

**Notes:** `GET /api/services/{service}/{request}` sends the request to the tooling service on the
current publisher and answers with its result as JSON. `POST` does the same with the JSON body as the
payload. It answers 503 when no live device is publishing, 504 when the device does not answer within
15 seconds, 502 with the device's error when the service refuses, and 400 for a body that is not JSON.
Errors come as `{"error": "..."}`. The device must be the publisher and allow remote requests
(`DevToolsConfig.allowRemoteRequests`). `NavigationLinks` answers the new `map` request
(`NavigationLinks.MAP_REQUEST`) with `NavigationModule.linkMap()`, the same map it publishes to the UI,
so a script can read every route, alias and guard of the running app.

---

### [AD-212] A screen, modal or graph can have no address

**Type:** Addition

**Grep:** `override val addressable`
**File glob:** `**/*.kt`

**Example:**
```kotlin
object ForcedUpdateScreen : Screen {
    override val route = "forced-update"
    override val enterTransition = NavTransition.Fade
    override val exitTransition = NavTransition.FadeOut
    override val addressable = false

    @Composable
    override fun Content(params: Params) { /* asks for the update */ }
}

object CheckoutGraph : Graph {
    override val route = "checkout"
    override val addressable = false
}

rootGraph {
    start(HomeScreen)
    screens(HomeScreen, ForcedUpdateScreen)
    graph(CheckoutGraph) {
        start(CartScreen)
        screens(CartScreen, PaymentScreen)
    }
}
```

**Notes:** `Navigatable.addressable` and `Graph.addressable` default to `true`. A destination has an
address when its own flag is `true` and every graph on its full path has one, so a graph's `false`
covers everything nested in it, and a screen registered in two graphs has an address only at the
path whose graphs all have one. A link, a deep link, an alias or a web address that leads to a route
without an address, or names a graph without one, is handled like an unknown path: it lands on the
`notFoundScreen` when one is configured, and otherwise `openLink` reports `LinkOutcome.NotFound` and
`navigateDeepLink` throws `RouteNotFoundException`, with a reason that says the route has no address.
An alias whose target has no address fails when the navigation module is built. The browser address
and history skip these routes, as they skip system layer screens, so a reload reopens the last entry
before them that has an address, and `linkMap()` reports such routes and graphs as
`LinkAccess.Internal`. Navigation inside the app is unchanged, including `navigateTo` by object or
path, back, `popUpTo`, guard redirects and start destinations. System layer screens keep opening from
links as before and only stay out of the browser address. A graph declared by id alone always has an
address, so declare it from a `Graph` object to take its address away.

---

### [AD-213] The tracing plugin reports what it instruments only when asked

**Type:** Addition

**Grep:** `reaktivTracing {`
**File glob:** `**/build.gradle.kts`

**Example:**
```kotlin
reaktivTracing {
    enableForTasksMatching("staging")
    logTransformations.set(true)
}
```

**Notes:** The compiler plugin used to report every method and dispatch it instruments as an info line on every
compile. It now stays quiet unless `logTransformations` is set, which defaults to `false`. The project directory it
makes source paths relative to is no longer a compile input, so the same sources compile to the same output, which the
build cache can share, from any checkout.

---

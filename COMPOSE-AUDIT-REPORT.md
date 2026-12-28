# Jetpack Compose Audit Report

Target: `/Users/super/Development/real_time_ecommerce_app/kinetix-android`
Date: `2026-12-28`
Scope: `:app` module (`app/src/main/java/com/kinetix/shop/ui/**`, `viewmodels/**`, `repositories/**`, `di/CoreModule.kt`, `MainActivity.kt`, `KinetixApplication.kt`, `app/src/main/res/**`; includes uncommitted Phase 4c review UI on disk)
Excluded from scoring: `app/src/test/**` (JVM unit tests & fakes), `app/src/androidTest/**` (empty)
Confidence: `High` (full clean release Compose Compiler diagnostics generated across all 412 classes / 51 named composables, 16 screens and 34 shared components read, plus live runtime, layout, and `StrictMode` verification on `Pixel_10a` Android 17 emulator)
Overall Score: `61/100`

## Scorecard

| Category | Score | Weight | Status | Notes |
|----------|-------|--------|--------|-------|
| Performance | 6/10 | 35% | needs work | Capped at 6 by SSM-on table (instance-recreation churn across 6+ composables); per-frame `SkeletonBox` animation recomposition; missing lazy-list keys in Search & Home |
| State management | 7/10 | 25% | solid | Strong `StateFlow` + `collectAsStateWithLifecycle()` + type-safe Nav2; hurt by split form state with cache-to-live stale bug, full-screen skeleton wipes on refresh, and non-state-preserving bottom tabs |
| Side effects | 5/10 | 20% | needs work | Live `StrictMode`-confirmed 114–259 ms main-thread disk/SQLite IO in composition (`DeliveryMapPicker`, `CourierTrackingMap`), uncleaned `WebView` leak + stale callbacks in `TurnstileChallengeDialog`, swallowed `CancellationException` in 3 repos |
| Composable API quality | 6/10 | 20% | needs work | Good `modifier` adoption on most components and bilingual resources; hurt by 0 `@Preview`s, 205 raw `KinetixPalette.*` bypasses, 1,370-line `AppRootScreen`, `ErrorBannerBlock` param order, and wire enums leaking into UI |

## Critical Findings

1. **Side Effects (Blocker): Synchronous disk and SQLite IO runs directly inside `@Composable` bodies (empirically verified via `StrictMode`)**
   - Why it matters: `osmdroid` `Configuration.getInstance()` + `context.cacheDir` + `MapView(context)` run inside `remember(context) { ... }` on the composition/main UI thread (`remember` does not redeem IO in composition). Live `StrictMode` logs on `Pixel_10a` recorded `DiskReadViolation` (~130–259 ms) and `DiskWriteViolation` (~114 ms, opening `SqlTileWriter`'s SQLite database and scanning archive directories) every time `ProfileScreen` enters composition, stalling frame delivery. `DeliveryMapPicker` and `CourierTrackingMap` also call `mapView.onDetach()` in `DisposableEffect(lifecycleOwner, mapView)` while holding `mapView` in `remember(context)`, risking premature detachment if `lifecycleOwner` changes.
   - Evidence: `app/src/main/java/com/kinetix/shop/ui/components/DeliveryMapPicker.kt:66-75`, `app/src/main/java/com/kinetix/shop/ui/components/DeliveryMapPicker.kt:108-120`, `app/src/main/java/com/kinetix/shop/ui/components/CourierTrackingMap.kt:99-108`, `app/src/main/java/com/kinetix/shop/ui/components/CourierTrackingMap.kt:145-157`
   - Fix direction: Initialize `osmdroid` `Configuration` once off the main thread (`@IoDispatcher` during app startup or a lazy initializer), construct `MapView` inside `AndroidView(factory = ...)` rather than `remember(context)`, and move `mapView.onDetach()` into `AndroidView(onRelease = ...)` while keeping only `ON_RESUME`/`ON_PAUSE` in `DisposableEffect`. (Separately, defer `context.noBackupFilesDir` inside `di/CoreModule.kt:228` off the main thread — `StrictMode` also logged an ~817 ms cold-start `DiskReadViolation` there.)
   - References: <https://developer.android.com/develop/ui/compose/side-effects>, <https://developer.android.com/develop/ui/compose/performance/bestpractices>

2. **Performance (High): `SkeletonBox` reads animated infinite-transition state in composition every frame and spawns a separate transition per box**
   - Why it matters: `val progress by transition.animateFloat(...)` is evaluated in the composition body to compute `lerp(...)` and pass it into `Modifier.background(fillColor)`. Every single frame recomposes every `SkeletonBox` on screen (and `HomeCatalogSkeleton` renders ~40 `SkeletonBox` instances simultaneously, each spinning its own `rememberInfiniteTransition`). It also ignores system reduced-motion settings.
   - Evidence: `app/src/main/java/com/kinetix/shop/ui/components/SkeletonBox.kt:24-43`, `app/src/main/java/com/kinetix/shop/ui/components/HomeCatalogSkeleton.kt:41-106`
   - Fix direction: Hoist a single shared animated progress `State<Float>` (or `LocalSkeletonProgress`) per skeleton container, read `.value` inside `Modifier.drawBehind { drawRect(...) }` to defer per-frame updates strictly to the draw phase with zero recompositions, and render a static tonal surface when system animators are disabled.
   - References: <https://developer.android.com/develop/ui/compose/performance/phases>, <https://developer.android.com/develop/ui/compose/animation/value-based>

3. **Side Effects (High): `TurnstileChallengeDialog` leaks its `WebView` / JS bridge and captures stale callbacks**
   - Why it matters: `AndroidView(factory = { WebView(context).apply { ... } })` never supplies `onRelease` to remove `"TurnstileBridge"`, stop loading, and call `destroy()`, leaking native WebView resources when the dialog closes. It also captures `onToken` and `onError` directly inside `factory` without `rememberUpdatedState`, and posts to `mainHandler` without removing pending callbacks on disposal.
   - Evidence: `app/src/main/java/com/kinetix/shop/ui/components/TurnstileChallengeDialog.kt:42`, `app/src/main/java/com/kinetix/shop/ui/components/TurnstileChallengeDialog.kt:78-131`
   - Fix direction: Wrap `onToken` and `onError` with `rememberUpdatedState`, add `onRelease = { webView -> mainHandler.removeCallbacksAndMessages(null); webView.removeJavascriptInterface("TurnstileBridge"); webView.stopLoading(); webView.destroy() }` on `AndroidView`, and clear pending handler messages in a `DisposableEffect`.
   - References: <https://developer.android.com/develop/ui/compose/side-effects>

4. **Performance (High): Missing `key =` in `SearchScreen` and `HomeScreen` lazy lists plus per-recomposition list/object churn across 6+ hot composables**
   - Why it matters: `SearchScreen`'s main `LazyColumn` (`searchResult.hits`), suggestion strip, category facets, sort strip, and `HomeScreen`'s category strip omit stable `key =` arguments, forcing unnecessary item recomposition and broken item identity across search/filter changes. Alongside `darkColorScheme(...)` allocated inside `KinetixTheme` and fresh `listOf(...)`/`buildList(...)` allocations inside `SearchScreen`, `OrdersScreen`, `CheckoutScreen`, `WalletTopUpComposerCard`, and `HomeCatalogSkeleton`, this triggers the SSM-on performance ceiling (cap at 6).
   - Evidence: `app/src/main/java/com/kinetix/shop/ui/screens/search/SearchScreen.kt:118`, `app/src/main/java/com/kinetix/shop/ui/screens/search/SearchScreen.kt:130-304`, `app/src/main/java/com/kinetix/shop/ui/screens/catalog/HomeScreen.kt:131`, `app/src/main/java/com/kinetix/shop/ui/theme/KinetixTheme.kt:12`, `app/src/main/java/com/kinetix/shop/ui/screens/order/OrdersScreen.kt:61`, `app/src/main/java/com/kinetix/shop/ui/screens/checkout/CheckoutScreen.kt:550`
   - Fix direction: Add stable domain keys (`key = { it.sku.value }` on search hits, `key = { it.slug.value }` on home categories, `key = { it.value }` on facets, `key = { it }` on suggestions/sort options), hoist `KinetixDarkColorScheme` and static option lists to top-level/companion `val`s, and add `contentType =` to heterogeneous `LazyColumn`s in `WalletScreen` and `OrdersScreen`.
   - References: <https://developer.android.com/develop/ui/compose/lists>, <https://developer.android.com/develop/ui/compose/performance/stability/strongskipping>

5. **Side Effects (Medium): Suspend helpers swallow `CancellationException` in 3 repositories**
   - Why it matters: Catching `Exception` without rethrowing `CancellationException` inside `suspend` helpers breaks structured coroutine cancellation when screens leave composition or jobs are superseded.
   - Evidence: `app/src/main/java/com/kinetix/shop/repositories/profile/ProfileRepositoryImpl.kt:204-220`, `app/src/main/java/com/kinetix/shop/repositories/review/ReviewRepositoryImpl.kt:448-455`, `app/src/main/java/com/kinetix/shop/repositories/auth/SessionRepositoryImpl.kt:362-369`
   - Fix direction: Match `CatalogRepositoryImpl.kt:229-244` by explicitly catching `CancellationException` and rethrowing it before `catch (_: Exception)` in every suspend helper (including `OutboxProcessor.kt:209, 368`).
   - References: <https://developer.android.com/kotlin/coroutines/coroutines-best-practices>

## Adjacent Findings

### Android Launch UX

- Android 12+ splash icon status: **not configured / risky default** (no `androidx.core:core-splashscreen` dependency and no `windowSplashScreenAnimatedIcon` theme attribute in `res/values/themes.xml`).
- Evidence: `app/src/main/res/values/themes.xml:1-6` only defines `android:Theme.Material.NoActionBar` with `android:windowBackground = @color/kinetix_canvas`. Consequently, Android 12+ uses the launcher adaptive icon (`app/src/main/res/mipmap-anydpi/ic_launcher.xml` -> `app/src/main/res/drawable/ic_launcher_foreground.xml`), which is **both** a static `<vector>` (no `res/drawable-v31` `<animated-vector>` override, so API 31+ XHDPI+ devices route through `ImmobileIconDrawable` 108 dp pre-rendering and upscale blurrily) **and** still ships the stock Android Studio green robot template graphic instead of Kinetix's `ic_kinetix_mark` brand mark.
- Fix direction: Replace the stock template launcher icon with Kinetix's brand adaptive icon, adopt `androidx.core:core-splashscreen` with `windowSplashScreenBackground = @color/kinetix_canvas`, and resolve `windowSplashScreenAnimatedIcon` on API 31+ (`res/drawable-v31/`) to an `<animated-vector>` wrapper (even an empty `<animated-vector>` with no `<target>` animators flips the render path off `ImmobileIconDrawable`) referencing a separately-named vector drawable so it cannot self-reference loop.
- References: <https://developer.android.com/develop/ui/views/launch/splash-screen>, <https://developer.android.com/reference/androidx/core/splashscreen/SplashScreen>, <https://issuetracker.google.com/issues/520672537>

## Category Details

### Performance — 6/10

**Ceiling check**

- Strong Skipping: `on` (Kotlin `2.4.21`, Compose BOM `2026.09.00`, `app-module.json` reports `"StrongSkipping": true`, `"IntrinsicRemember": true`, `"PausableComposition": true`)
- Ceiling table applied: `SSM-on` (under Strong Skipping, named `skippable%` trends to 100%, so the ceiling is governed by instance-recreation churn, `equals()` cost/correctness on unstable params, and opt-outs)
- Module-wide `skippable%`: `295/554 = 53.2%` (`app/build/compose_audit/release/app-module.json`)
- Named-only `skippable%`: `50/50 = 100.0%` (`app/build/compose_audit/app-composables.csv`, filtering `isLambda == "0"`; zero-argument composable lambdas anchored the module-wide metric down to 53.2%)
- Unstable shared types from compiler: `70` unstable + `84` uncertain classes in `app/build/compose_audit/app-classes.txt` (`0` `@Stable`/`@Immutable` marked; 16 of the unstable classes are ViewModels; among shared UI component params, `Cart`, `PlacedOrder`, `TopUpPolicy`, `TrackedTopUpItem`, `ReviewDraftState`, `Failure`, and `List<CourierLocationUpdate>` are `runtime`/uncertain)
- SSM-on binding evidence: Widespread instance-recreation churn in hot composable bodies (`KinetixTheme.kt:12`, `SearchScreen.kt:118`, `OrdersScreen.kt:61`, `CheckoutScreen.kt:550`, `WalletTopUpComposerCard.kt:76`, `HomeCatalogSkeleton.kt:41`, `AppRootScreen.kt:376`) plus unguarded deep-list `equals()` on `List<CourierLocationUpdate>`, `PlacedOrder.items`, `Cart.items`, and `TopUpPolicy.methods`
- Qualitative score: `6/10`
- Ceiling: `cap at 6` (SSM-on table: widespread instance-recreation churn in hot composable bodies)
- Applied score: `6/10`

**What is working**

- Strong Skipping Mode active with `50/50 (100.0%)` named-only skippability and zero unjustified `@NonSkippableComposable` or `@DontMemoize` opt-outs (`app/build/compose_audit/app-composables.csv`).
- Zero mutable `var` fields inside `models/` or `state/` data classes, preventing broken `equals()` stale-skip bugs under SSM.
- First-party `enableEdgeToEdge(...)` in `MainActivity.kt:27` with zero deprecated Accompanist dependencies.
- Stable domain keys applied in `HomeScreen.kt:190` (`product.sku.value`), `OrdersScreen.kt:107, 251`, and `WalletScreen.kt:215, 234`.
- Primitive state factories (`mutableIntStateOf`) used for non-nullable primitive state (`ProductDetailScreen.kt:67`, `CourierTrackingMap.kt:70`).

**What is hurting the score**

- **Animation phase correctness**: `SkeletonBox.kt:24-43` reads per-frame animated `progress` in composition and passes the interpolated `Color` to `Modifier.background(fillColor)`, recomposing every `SkeletonBox` every frame instead of deferring to `Modifier.drawBehind`. Each box also allocates its own `rememberInfiniteTransition`.
- Missing `key =` in `SearchScreen` (`hits`, `suggestions`, `categoryFacets`, `sortOptions`) and `HomeScreen` (`categories`), plus missing `contentType =` on heterogeneous `LazyColumn`s in `WalletScreen.kt:169` and `OrdersScreen.kt:171`.
- Non-trivial collection/string work inside composable bodies (`CartScreen.kt:94, 225-229`, `WalletScreen.kt:166-167, 271`, `OrderReviewsScreen.kt:105`, `CourierTrackingMap.kt:179`, `SearchScreen.kt:328`).
- Instance-recreation churn in hot composable bodies (`KinetixTheme.kt:12`, `SearchScreen.kt:118`, `OrdersScreen.kt:61`, `CheckoutScreen.kt:550`, `WalletTopUpComposerCard.kt:76`, `HomeCatalogSkeleton.kt:41`, `AppRootScreen.kt:376`).
- Redundant state write inside `AndroidView.update` after reading the same state (`CourierTrackingMap.kt:200-216`: reads `recenterTrigger > 0` / `lastCenteredEventId` and writes `lastCenteredEventId = ...` / `recenterTrigger = 0`, immediately scheduling another recomposition + `update` pass).
- Release performance hygiene gaps: no Baseline Profile or `ProfileInstaller`, no `ReportDrawnWhen`, and `app/build.gradle.kts:85-93` narrows R8 `optimization.packageScope` to `androidx.**`, `kotlin.**`, `kotlinx.**` (leaving `com.kinetix.shop.**` unoptimized in release).

**Animation performance signals**

- Status: `risky`
- Composition-phase animated read in `SkeletonBox.kt:25-43` (`progress by transition.animateFloat(...)` feeding `Modifier.background(fillColor)`) causes per-frame recomposition of every skeleton placeholder rather than staying in the draw phase (`Modifier.drawBehind`), and spawns an independent `rememberInfiniteTransition` per box.

**Paging list signals**

- Status: `not present` (`androidx.paging` / `LazyPagingItems` is not used; pagination is manual page-based in `HomeScreen`, `SearchScreen`, and `OrdersViewModel`).

**Evidence**

- `app/src/main/java/com/kinetix/shop/ui/components/SkeletonBox.kt:24-43` — reads per-frame `rememberInfiniteTransition().animateFloat()` in composition for `Modifier.background(fillColor)` instead of `Modifier.drawBehind`, recomposing every frame · References: <https://developer.android.com/develop/ui/compose/performance/phases>, <https://developer.android.com/develop/ui/compose/animation/value-based>
- `app/src/main/java/com/kinetix/shop/ui/screens/search/SearchScreen.kt:118-304` — allocates `sortOptions = listOf(...)` in composition and omits `key =` on `items(sortOptions)`, `items(loadedState.suggestions)`, `items(categoryFacets)`, and `items(current.searchResult.hits)` · References: <https://developer.android.com/develop/ui/compose/lists>, <https://developer.android.com/develop/ui/compose/performance/stability/strongskipping>
- `app/src/main/java/com/kinetix/shop/ui/screens/catalog/HomeScreen.kt:131` — `LazyRow { items(current.categories) }` omits stable `key = { it.slug.value }` · References: <https://developer.android.com/develop/ui/compose/lists>
- `app/src/main/java/com/kinetix/shop/ui/theme/KinetixTheme.kt:12` — allocates a fresh `darkColorScheme(...)` inside `@Composable fun KinetixTheme` on every recomposition instead of hoisting a top-level `val` · References: <https://developer.android.com/develop/ui/compose/performance/stability>
- `app/src/main/java/com/kinetix/shop/ui/screens/cart/CartScreen.kt:94, 225-229` — computes `items.sumOf { it.quantity }` and per-item `split(" ").filter { ... }.take(2).joinToString(...)` inline during composition · References: <https://developer.android.com/develop/ui/compose/performance/bestpractices>
- `app/src/main/java/com/kinetix/shop/ui/screens/wallet/WalletScreen.kt:166-169, 271` — runs `.filter`, `.filterNot`, and `.count` inline in composition on every recomposition and omits `contentType` on a heterogeneous `LazyColumn` · References: <https://developer.android.com/develop/ui/compose/performance/bestpractices>, <https://developer.android.com/develop/ui/compose/lists>
- `app/src/main/java/com/kinetix/shop/ui/components/CourierTrackingMap.kt:179, 200-216` — maps `trailPoints` on every `update` and mutates Compose state (`lastCenteredEventId`, `recenterTrigger = 0`) right after reading it inside `AndroidView.update` · References: <https://developer.android.com/develop/ui/compose/performance/bestpractices>
- `app/build.gradle.kts:85-93` — narrows release R8 `packageScope` to `androidx.**`, `kotlin.**`, `kotlinx.**` with no Baseline Profile setup · References: <https://developer.android.com/develop/ui/compose/performance/baseline-profiles>

### State Management — 7/10

**What is working**

- Clean unidirectional data flow across all 16 ViewModels exposing private `MutableStateFlow` narrowed via `asStateFlow()` and collected exclusively via `collectAsStateWithLifecycle()` across all 16 screens (zero non-lifecycle `collectAsState()` calls).
- Screen-level `hiltViewModel()` scoping strictly at `NavHost` composable entry points in `AppRootScreen.kt` (zero `viewModel()` calls inside reusable components or `CompositionLocal`).
- Type-safe `@Serializable` routes (`HomeRoute`, `SearchRoute`, `ProductDetailRoute`, `OrderDetailRoute`, etc.) on Navigation Compose `2.10.2` — zero raw string navigation routes.
- Durable state-driven navigation outcomes (`FormAuthenticatedUiState` + `consumeNavigationEvent()`) instead of lossy `Channel`/`SharedFlow` events.
- Secrets (`password`, `totpCode`) deliberately kept in `remember` rather than `rememberSaveable`, preventing credential serialization into saved-state bundles (`SignInScreen.kt:56`, `RegisterScreen.kt:56`, `TwoFactorSettingsScreen.kt:49-50`, `TwoFactorVerifyScreen.kt:53`).

**What is hurting the score**

- Split form ownership & stale-field restoration bug: `ProfileScreen.kt:83-88, 111-120` stores text fields in screen-local `rememberSaveable` synced once per `currentProfile.id` (`initializedForProfileId != currentProfile.id`), while `ProfileViewModel` separately owns map coordinates and reverse-geocoded address results. Because `ProfileViewModel.startLoad()` emits cached profile (`id = X`) first and fresh server profile (`id = X`) second, `initializedForProfileId == currentProfile.id` blocks the form fields from updating to fresher server values. `CheckoutScreen.kt:88-94, 100-118` repeats the same split form-state pattern.
- Destructive refresh transitions: `HomeCatalogViewModel.kt:71` (`mutableState.value = HomeCatalogLoadingUiState`) and `CartViewModel.kt:268` (`mutableState.value = CartLoadingUiState`) wipe loaded content to full-screen skeletons on refresh / category switch / `ON_RESUME`, unlike `OrdersViewModel` and `WalletViewModel` which preserve loaded content with `isRefreshing = true`.
- Bottom navigation tabs do not preserve per-tab state: `AppRootScreen.kt:611-677` navigates to `SearchRoute`, `CartRoute`, and `ProfileRoute` without `popUpTo(startDestination) { saveState = true }` and `restoreState = true`, losing tab state and stacking repeated tab hops on the back stack.
- Unhoisted tracking map control state (`followCourier`, `recenterTrigger`, `lastCenteredEventId`) inside `CourierTrackingMap.kt:69-71` causes `AndroidView.update` to mutate Compose state directly instead of using an explicit `@Stable` state holder or non-Compose refs.

**Paging load-state signals**

- Status: `not present` (`LazyPagingItems` is not used).

**Evidence**

- `app/src/main/java/com/kinetix/shop/ui/screens/profile/ProfileScreen.kt:83-88, 111-120` — splits delivery form fields in `rememberSaveable` from ViewModel map state; `initializedForProfileId != currentProfile.id` prevents fields from refreshing when live server profile replaces cached profile with the same `id` · References: <https://developer.android.com/develop/ui/compose/state-hoisting>, <https://developer.android.com/develop/ui/compose/architecture>
- `app/src/main/java/com/kinetix/shop/ui/screens/checkout/CheckoutScreen.kt:88-94, 100-118` — splits checkout form fields (`rememberSaveable`) from `CheckoutViewModel` state · References: <https://developer.android.com/develop/ui/compose/state-hoisting>
- `app/src/main/java/com/kinetix/shop/viewmodels/catalog/HomeCatalogViewModel.kt:71` and `app/src/main/java/com/kinetix/shop/viewmodels/cart/CartViewModel.kt:268` — replace loaded screen state with loading skeleton state on refresh/category switch instead of preserving existing content · References: <https://developer.android.com/develop/ui/compose/architecture>
- `app/src/main/java/com/kinetix/shop/ui/screens/root/AppRootScreen.kt:611-677` — bottom navigation tabs omit `saveState = true` / `restoreState = true`, losing tab UI state and cluttering the back stack · References: <https://developer.android.com/develop/ui/compose/navigation>

### Side Effects — 5/10

**What is working**

- Image loading cleanly delegated to Coil 3 (`AsyncImage` with dedicated `OkHttpClient` factory in `KinetixApplication.kt:27-44`).
- `DisposableEffect` pairs `addObserver` with `removeObserver` across `AppRootScreen.kt`, `DeliveryMapPicker.kt`, and `CourierTrackingMap.kt`.
- `rememberUpdatedState` properly protects map tap callbacks in `DeliveryMapPicker.kt:62-63`.
- Structured cancellation (`catch (CancellationException) { throw ... }`) is respected in `SafeApiCaller.kt`, `CatalogRepositoryImpl.kt`, `EncryptedFileTokenStore.kt`, `RoomPendingTransactionStore.kt`, `RoomSubmittedReviewStore.kt`, `AndroidAddressGeocoder.kt`, and `FirebaseFeatureFlagProvider.kt`.

**What is hurting the score**

- **Strictly forbidden disk/SQLite IO in composable bodies (live `StrictMode`-verified)**: `DeliveryMapPicker.kt:66-75` and `CourierTrackingMap.kt:99-108` call `context.cacheDir`, `osmdroid` `Configuration.getInstance()`, and `MapView(context)` directly inside `remember(context) { ... }` on the composition thread. Live `StrictMode` on `Pixel_10a` caught 114–259 ms `DiskReadViolation` and `DiskWriteViolation` stalls (including SQLite tile cache creation and archive directory listing) inside `DeliveryMapPicker` during `ProfileScreen` composition.
- **Premature `MapView.onDetach()` lifecycle coupling**: `DeliveryMapPicker.kt:108-120` and `CourierTrackingMap.kt:145-157` key `DisposableEffect(lifecycleOwner, mapView)` and call `mapView.onDetach()` in `onDispose`, detaching the `remember(context)`-retained `MapView` if `lifecycleOwner` changes while `AndroidView` remains mounted.
- **`WebView` native resource leak & stale callbacks**: `TurnstileChallengeDialog.kt:78-131` creates a `WebView` with a JS bridge (`TurnstileBridge`) and `Handler(Looper.getMainLooper())` without `AndroidView(onRelease = ...)` cleanup or `rememberUpdatedState` on `onToken`/`onError`.
- **Swallowed `CancellationException` in suspend helpers**: `ProfileRepositoryImpl.kt:204-220`, `ReviewRepositoryImpl.kt:448-455`, and `SessionRepositoryImpl.kt:362-369` catch `Exception` inside `suspend` helpers without rethrowing `CancellationException` (likewise `OutboxProcessor.kt:209, 368`).
- **Fragile `ON_RESUME` side effect on `CartRoute`**: `AppRootScreen.kt:818-835` uses `rememberSaveable skippedInitialResume` inside a `DisposableEffect` to trigger `cartViewModel.refresh()` on every `ON_RESUME` (including rotation or returning from a system sheet), flashing `CartSkeleton` over valid cart data.

**Animation side-effect signals**

- Status: `clean` (no `Animatable.animateTo` launched from composition or imperative `rememberCoroutineScope().launch { animateTo(...) }` reacting to state).

**Paging side-effect signals**

- Status: `not present` (`LazyPagingItems` is not used).

**Evidence**

- `app/src/main/java/com/kinetix/shop/ui/components/DeliveryMapPicker.kt:66-75, 108-120` — executes `context.cacheDir` + `osmdroid` `MapView(context)` SQLite/file IO synchronously in composition (`StrictMode` measured 114–259 ms main-thread violations) and calls `onDetach()` inside `DisposableEffect(lifecycleOwner, mapView)` instead of `AndroidView.onRelease` · References: <https://developer.android.com/develop/ui/compose/side-effects>
- `app/src/main/java/com/kinetix/shop/ui/components/CourierTrackingMap.kt:99-108, 145-157` — identical composition-thread `osmdroid` `File`/`MapView` IO and `DisposableEffect` detach coupling · References: <https://developer.android.com/develop/ui/compose/side-effects>
- `app/src/main/java/com/kinetix/shop/ui/components/TurnstileChallengeDialog.kt:42, 78-131` — `WebView` created in `AndroidView` without `onRelease` teardown (`removeJavascriptInterface`/`destroy`), `Handler` callbacks uncancelled on dispose, and `onToken`/`onError` captured stale without `rememberUpdatedState` · References: <https://developer.android.com/develop/ui/compose/side-effects>
- `app/src/main/java/com/kinetix/shop/repositories/profile/ProfileRepositoryImpl.kt:204-220`, `app/src/main/java/com/kinetix/shop/repositories/review/ReviewRepositoryImpl.kt:448-455`, `app/src/main/java/com/kinetix/shop/repositories/auth/SessionRepositoryImpl.kt:362-369` — suspend `catch (_: Exception)` swallows `CancellationException` · References: <https://developer.android.com/kotlin/coroutines/coroutines-best-practices>
- `app/src/main/java/com/kinetix/shop/ui/screens/root/AppRootScreen.kt:818-835` — `DisposableEffect` with `rememberSaveable skippedInitialResume` triggers destructive `cartViewModel.refresh()` on every `ON_RESUME` · References: <https://developer.android.com/develop/ui/compose/side-effects>

### Composable API Quality — 6/10

**What is working**

- 31 of 34 reusable components in `ui/components/` expose `modifier: Modifier = Modifier` as a clean no-op default and apply it once as the first link on the root UI node.
- Consistent PascalCase `Unit`-returning UI composables; zero `MutableState<T>`/`State<T>` parameters in reusable APIs; zero `Modifier.composed { }` factories.
- `Scaffold` `innerPadding` is properly applied at the root container (`AppRootScreen.kt:685-689`).
- Strong localization hygiene across `values/strings.xml` and `values-in/strings.xml` backed by `ResourceParityTest`.

**What is hurting the score**

- **Zero `@Preview` functions in the entire repository** (`0` previews across 34 reusable components and 16 screens), providing no isolated stateless rendering proof or light/dark/font-scale visual checks.
- **205 direct `KinetixPalette.*` references across 31 UI files outside `ui/theme/`** (`WalletTrackedTopUpCard.kt` ×22, `CheckoutOrderPlacedContent.kt` ×22, `CheckoutScreen.kt` ×17, `OrderDetailScreen.kt` ×14, `LiveTrackingScreen.kt` ×13, `CartScreen.kt` ×12, `ReviewCardComposer.kt` ×11, etc.), bypassing `MaterialTheme.colorScheme` and making light/dynamic/high-contrast theming impossible without rewriting every screen.
- **Parameter ordering violation**: `ErrorBannerBlock.kt:22-25` places optional `modifier: Modifier = Modifier` before required `failure: Failure`.
- **Monolithic 1,370-line `AppRootScreen` composable** (`AppRootScreen.kt:136-1370`): mixes top bar, banners, bottom bar, custom transitions, auth guard logic, 11 nested local functions, and 9 copy-pasted `SessionUnreadable` UI blocks inside one giant function.
- **Raw domain/wire models passed directly into reusable UI components**: `PlacedOrder`, `Cart`, `TrackedTopUpItem`, `ProductSummary` leak raw wire values (`shippingServiceTier = "KINETIX_REGULAR"` on `OrderSummaryCard` / `OrderDetailScreen`, raw `merchantPrincipalId` UUID on `ProductDetailScreen`) directly into UI text.
- **Minor hardcoded UI text & formatting**: `SearchScreen.kt:278` hardcodes `"${facet.value} (${facet.count})"`, and `SkeletonBox.kt:20-31` hardcodes `tween(durationMillis = 850)` and `KinetixPalette` colors internally without exposing customizable defaults.

**Evidence**

- `app/src/main/java/com/kinetix/shop/ui/components/` (34 files) — `0` `@Preview` annotations anywhere in the codebase · References: <https://developer.android.com/develop/ui/compose/tooling/previews>
- `app/src/main/java/com/kinetix/shop/ui/components/WalletTrackedTopUpCard.kt` (×22), `CheckoutOrderPlacedContent.kt` (×22), `SkeletonBox.kt:35-36` — 205 direct `KinetixPalette.*` references across 31 UI files outside `ui/theme/` instead of semantic theme tokens (`MaterialTheme.colorScheme` / `LocalKinetixColors`) · References: <https://developer.android.com/develop/ui/compose/designsystems/material3>, <https://android.googlesource.com/platform/frameworks/support/+/androidx-main/compose/docs/compose-component-api-guidelines.md>
- `app/src/main/java/com/kinetix/shop/ui/components/ErrorBannerBlock.kt:22-25` — optional `modifier: Modifier = Modifier` precedes required `failure: Failure` · References: <https://android.googlesource.com/platform/frameworks/support/+/androidx-main/compose/docs/compose-component-api-guidelines.md>
- `app/src/main/java/com/kinetix/shop/ui/screens/root/AppRootScreen.kt:136-1370` — single 1,370-line root composable with 9 copy-pasted `SessionUnreadable` blocks and 11 nested functions · References: <https://android.googlesource.com/platform/frameworks/support/+/androidx-main/compose/docs/compose-component-api-guidelines.md>
- `app/src/main/java/com/kinetix/shop/ui/components/OrderSummaryCard.kt:36-38` and `app/src/main/java/com/kinetix/shop/ui/screens/catalog/ProductDetailScreen.kt:381-389` — raw domain models leak wire enum strings (`KINETIX_REGULAR`) and merchant UUIDs into UI · References: <https://developer.android.com/develop/ui/compose/architecture>

## Prioritized Fixes

1. **Move `osmdroid` configuration/disk IO out of composition and fix `MapView` + `WebView` teardown lifecycles**
   - Remove `File(context.cacheDir, "osmdroid")` and `MapView(context)` from `remember(context)` in `app/src/main/java/com/kinetix/shop/ui/components/DeliveryMapPicker.kt:66-75, 108-120` and `app/src/main/java/com/kinetix/shop/ui/components/CourierTrackingMap.kt:99-108, 145-157` (configure `osmdroid` once on `@IoDispatcher`, build `MapView` inside `AndroidView(factory = ...)` and call `onDetach()` in `onRelease`). In `app/src/main/java/com/kinetix/shop/ui/components/TurnstileChallengeDialog.kt:42, 78-131`, wrap `onToken`/`onError` in `rememberUpdatedState` and add `AndroidView(onRelease = ...)` to tear down `"TurnstileBridge"` and destroy the `WebView`. Also defer `context.noBackupFilesDir` in `app/src/main/java/com/kinetix/shop/di/CoreModule.kt:228` onto `@IoDispatcher` to eliminate the ~817 ms cold-start `StrictMode` disk stall.
   - Expected impact: Eliminates confirmed 114–259 ms main-thread disk/SQLite stalls during composition, removes WebView memory/callback leaks, and removes premature `MapView` detach risk.
   - References: <https://developer.android.com/develop/ui/compose/side-effects>

2. **Fix per-frame `SkeletonBox` draw-phase reads and eliminate per-recomposition list/theme churn + missing lazy-list keys**
   - Rewrite `app/src/main/java/com/kinetix/shop/ui/components/SkeletonBox.kt:24-43` to defer the animated progress read into `Modifier.drawBehind { drawRect(...) }`, share a single transition per skeleton container, and respect reduced motion. Add `key =` to `SearchScreen.kt:130, 163, 256, 304` and `HomeScreen.kt:131`; hoist `KinetixDarkColorScheme` out of `KinetixTheme.kt:12` and static option lists out of `SearchScreen.kt:118`, `OrdersScreen.kt:61`, `CheckoutScreen.kt:550`, `WalletTopUpComposerCard.kt:76`, and `HomeCatalogSkeleton.kt:41`; remove the state mutation inside `AndroidView.update` in `CourierTrackingMap.kt:200-216`.
   - Expected impact: Stops per-frame skeleton recompositions and clears the SSM-on instance-recreation churn cap (unblocking Performance from 6/10 to 8+/10).
   - References: <https://developer.android.com/develop/ui/compose/performance/phases>, <https://developer.android.com/develop/ui/compose/lists>, <https://developer.android.com/develop/ui/compose/performance/stability/strongskipping>

3. **Unify form state in ViewModels, rethrow `CancellationException`, and clean up reusable component APIs & launch splash resources**
   - Hoist form draft state into `ProfileViewModel` / `CheckoutViewModel` (`ProfileScreen.kt:83-120`, `CheckoutScreen.kt:88-118`) so cache-to-live updates never go stale; preserve loaded content on refresh in `HomeCatalogViewModel.kt:71` and `CartViewModel.kt:268`; rethrow `CancellationException` in `ProfileRepositoryImpl.kt:204-220`, `ReviewRepositoryImpl.kt:448-455`, and `SessionRepositoryImpl.kt:362-369`; fix `ErrorBannerBlock.kt:22-25` param order; introduce semantic `LocalKinetixColors` to replace the 205 raw `KinetixPalette.*` calls; add `@Preview`s to `ui/components/`; and configure `androidx.core:core-splashscreen` + Kinetix brand adaptive icon / API 31+ `<animated-vector>` splash wrapper (`res/values/themes.xml`, `res/drawable/ic_launcher_foreground.xml`).
   - Expected impact: Fixes stale profile form bug, preserves coroutine cancellation integrity, enables dark/light/contrast theming and preview-verified components, and removes the stock Android robot + blurry static splash icon on Android 12+.
   - References: <https://developer.android.com/develop/ui/compose/state-hoisting>, <https://developer.android.com/kotlin/coroutines/coroutines-best-practices>, <https://developer.android.com/develop/ui/views/launch/splash-screen>

## Notes And Limits

- Scope note: The single `:app` module was audited in full, including the uncommitted Phase 4c Review UI on disk; the live emulator (`Pixel_10a`, Android 17) ran the previously assembled debug APK (`app/build/outputs/apk/debug/app-debug.apk`, built 2026-12-27 before uncommitted Phase 4c review edits), so `OrderReviewsScreen` was audited from source and compiler reports rather than live pixels.
- Adjacent coverage notes:
  - **Testing surface**: 164+ strong JVM unit tests exist for ViewModels, repositories, mappers, DTOs, and architecture gates, but **0 Compose UI tests** (`createComposeRule` / `onNodeWith*`), **0 screenshot tests**, and **0 `@Preview` annotations** exist in the repo.
  - **Focus / keyboard surface**: `LocalFocusManager.moveFocus(FocusDirection.Down)` is used on `CheckoutScreen.kt:489, 510`, and `ImeAction` is wired across forms, but no `FocusRequester`, keyboard navigation tests, or TV/desktop focus traversal checks exist.
  - **KMP / CMP surface**: None observed (Android-only Jetpack Compose app).
- Android Launch UX resources: `not configured` (`res/values/themes.xml` omits `windowSplashScreenAnimatedIcon`; `res/drawable/ic_launcher_foreground.xml` is still the stock Android Studio template robot and lacks a `res/drawable-v31` `<animated-vector>` wrapper).
- Strong Skipping mode: `on` globally (Kotlin `2.4.21`, Compose BOM `2026.09.00`; verified in `app/build/compose_audit/release/app-module.json`).
- Weight choice: Default `35% / 25% / 20% / 20%` (standard Android Jetpack Compose app weighting).
- Renormalization: None (all four categories had substantial auditable surface area).
- Compiler diagnostics used: `yes` — generated via `./gradlew :app:compileReleaseKotlin --rerun --init-script compose-reports.init.gradle --no-daemon` into `app/build/compose_audit/` (`release/app-module.json`, `app-composables.csv`, `app-composables.txt`, `app-classes.txt`). Module-wide `skippable%` = `295/554 (53.2%)`, named-only `skippable%` = `50/50 (100.0%)`; **SSM-on** ceiling table applied.

## Suggested Follow-Up

- Run the `material-design-3` visual & adaptive audit (already included in the paired chat audit alongside live `Pixel_10a` screenshots) — critical M3/UX issues were observed live (inverted top-right `"Back"` button, broken landscape layout with stretched `NavigationBar` + `GridCells.Fixed(2)`, double bottom chrome on Checkout, raw `KINETIX_REGULAR` & merchant UUID copy, duplicate `"Wallet"` actions, missing pull-to-refresh).
- Run `compose-agent focus on testing` to establish a Compose UI test / screenshot test baseline and add `@Preview` coverage for `ui/components/`.
- Run `compose-agent focus on animation` when refactoring `SkeletonBox` to draw-phase rendering and shared reduced-motion-aware pulse state.

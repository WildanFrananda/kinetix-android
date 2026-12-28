# Jetpack Compose Audit Report (Post-Remediation)

Target: `/Users/super/Development/real_time_ecommerce_app/kinetix-android`
Date: `2026-12-28`
Baseline Report: [COMPOSE-AUDIT-REPORT.md](file:///Users/super/Development/real_time_ecommerce_app/kinetix-android/COMPOSE-AUDIT-REPORT.md) (`61/100`)
Scope: `:app` module (`app/src/main/java/com/kinetix/shop/ui/**`, `viewmodels/**`, `repositories/**`, `di/CoreModule.kt`, `MainActivity.kt`, `KinetixApplication.kt`, `app/src/main/res/**`)
Excluded from scoring: `app/src/test/**` (JVM unit tests & fakes), `app/src/androidTest/**` (empty)
Confidence: `High` (full non-incremental release Compose Compiler diagnostics generated via `--rerun` across 440 classes / 67 named composables, 184 JVM unit tests across 59 suites green, `lintDebug` 0 errors, `assembleRelease` green, plus live visual, orientation, Indonesian locale, and `StrictMode` verification on `Pixel_10a` Android 17 emulator against live `https://api.wildanfrananda.my.id`)
Overall Score: **`85/100`** (`+24` vs. baseline `61/100`)

## Scorecard

| Category | Score | Delta | Weight | Status | Notes |
|----------|-------|-------|--------|--------|-------|
| Performance | 8/10 | +2 | 35% | solid | Capped at 8 by SSM-on table (deep-list `equals()` on `List`-backed runtime params + release hygiene gaps); draw-phase `SkeletonBox` + shared `SkeletonPulseScope`, full lazy keys & `contentType`, zero hot allocation churn |
| State management | 9/10 | +2 | 25% | excellent | Strict UDF/`StateFlow`/`collectAsStateWithLifecycle`, hoisted Profile & Checkout form drafts fixing cache-to-live stale bug, content-preserving refresh (`isRefreshing`), state-preserving tabs (`saveState`/`restoreState`) |
| Side effects | 9/10 | +4 | 20% | excellent | Live `StrictMode`-confirmed `0` main-thread disk/SQLite violations on cold start and map open; lazy `noBackupFilesDir`, `@IoDispatcher` `osmdroid` config + `DefaultConfigurationProvider`, `WebView` `onRelease` teardown + `rememberUpdatedState`, full `CancellationException` propagation |
| Composable API quality | 8/10 | +2 | 20% | solid | `0` `KinetixPalette.*` bypasses outside `ui/theme/` (down from 205), `LocalKinetixColors` (`@Immutable`), split root chrome (`AppRootTopBar`/`AppRootNavigationChrome`/`SessionUnreadableBlock`), fixed `ErrorBannerBlock` param order, 7 component `@Preview`s |

## Remaining Findings (Non-Blocking)

1. **Performance (Low): Collection-backed domain models passed to reusable composables remain runtime-uncertain under SSM and release R8/Baseline Profile hygiene is deferred**
   - Why it matters: Under Strong Skipping Mode, `PlacedOrder` (`List<OrderItem>`), `Cart` (`List<CartItem>`), `TopUpPolicy` (`List<TopUpMethodPolicy>`), and `List<CourierLocationUpdate>` rely on structural `List.equals()` during skip checks rather than `ImmutableList` reference/structural-sharing guarantees. Separately, `app/build.gradle.kts:85-93` still narrows R8 `optimization.packageScope` to `androidx.**`, `kotlin.**`, `kotlinx.**` (`AND-D15`), and no Baseline Profile or `ReportDrawnWhen` is configured yet.
   - Evidence: `app/build/compose_audit/app-composables.txt:4, 30, 72, 168`, `app/build.gradle.kts:85-93`
   - Fix direction: Adopt `kotlinx.collections.immutable` (`ImmutableList`) on collection-backed UI models (or introduce dedicated `@Immutable` UI projection models), add a Baseline Profile module + `ProfileInstaller` + `ReportDrawnWhen`, and expand R8 `packageScope` in Phase 6 (`AND-D15`).
   - References: <https://developer.android.com/develop/ui/compose/performance/stability/fix>, <https://developer.android.com/develop/ui/compose/performance/baseline-profiles>

2. **Composable API Quality (Low): Partial `@Preview` coverage, 941-line `AppRootScreen` navigation host, and fixed `SkeletonBox` pulse timing**
   - Why it matters: While 7 core reusable components now have `@Preview` coverage, the remaining ~30 components and 18 screens lack isolated previews; `AppRootScreen.kt` still concentrates the entire `NavHost` route graph in one file; and `SkeletonBox` hardcodes its `850ms` pulse `animationSpec`.
   - Evidence: `app/src/main/java/com/kinetix/shop/ui/screens/root/AppRootScreen.kt:114-941`, `app/src/main/java/com/kinetix/shop/ui/components/SkeletonBox.kt:34-43`
   - Fix direction: Split `NavHost` feature route graphs into modular `NavGraphBuilder` extensions, expand `@Preview` coverage (light/dark/font-scale) across remaining `ui/components/` and stateless screen bodies, and optionally expose `animationSpec` on `SkeletonPulseScope` / `SkeletonBox`.
   - References: <https://developer.android.com/develop/ui/compose/tooling/previews>, <https://android.googlesource.com/platform/frameworks/support/+/androidx-main/compose/docs/compose-component-api-guidelines.md>

## Adjacent Findings

### Android Launch UX

- Android 12+ splash icon status: **`clean`** (upgraded from `not configured / risky default`).
- Evidence:
  - `app/src/main/res/values-v31/themes.xml:4-5` configures `android:windowSplashScreenBackground = @color/kinetix_canvas` and `android:windowSplashScreenAnimatedIcon = @drawable/ic_kinetix_splash`.
  - `app/src/main/res/drawable-v31/ic_kinetix_splash.xml:2-3` wraps the separately-named `@drawable/ic_kinetix_splash_vector` in an `<animated-vector>` (avoiding both a self-reference loop and Android 12+ `ImmobileIconDrawable` 108 dp pre-render blur on XHDPI+ devices).
  - `app/src/main/res/drawable/ic_launcher_foreground.xml` and `ic_launcher_background.xml` replace the stock Android Studio green robot template with the Kinetix brand mark (visually verified on `Pixel_10a` launcher dock).
- Minor note: Setting `ic_kinetix_splash_vector.xml` intrinsic dimensions to `288dp × 288dp` aligns with Android's icon-without-background splash spec while triggering 1 informational `VectorRaster` lint warning (>200 dp vector).
- References: <https://developer.android.com/develop/ui/views/launch/splash-screen>, <https://developer.android.com/reference/android/graphics/drawable/AnimatedVectorDrawable>, <https://issuetracker.google.com/issues/520672537>

## Category Details

### Performance — 8/10

**Ceiling check**

- Strong Skipping: `on` (Kotlin `2.4.21`, Compose BOM `2026.09.00`; `app/build/compose_audit/release/app-module.json`: `"StrongSkipping": true`, `"IntrinsicRemember": true`, `"PausableComposition": true`)
- Ceiling table applied: `SSM-on`
- Module-wide `skippable%`: `361/649 = 55.6%` (`app/build/compose_audit/release/app-module.json`, up from `53.2%`)
- Named-only `skippable%`: `64/64 = 100.0%` (`app/build/compose_audit/app-composables.csv`, filtering `isLambda == "0"`; zero-argument composable lambdas anchor the module-wide ratio)
- Unstable shared types from compiler: `73` unstable + `89` runtime/uncertain classes in `app/build/compose_audit/app-classes.txt` (`1` explicitly marked `@Immutable` `KinetixExtendedColors`, `277` inferred stable; all `73` unstable classes are ViewModels, repositories, services, DTOs, or Activities — `0` unstable UI domain models; only 2 non-UI composable parameters appear as `unstable`: `resolveSubScreenTitle(NavDestination?)` and `KinetixTheme(CoroutineDispatcher?)`)
- SSM-on binding evidence: All source-level instance-recreation churn in hot composables has been eliminated (`KinetixDarkColorScheme` hoisted, static option lists hoisted, `DeliveryProfile.formattedAddressSummary` pre-computed, `Cart.totalItemCount` & `WalletLoadedUiState` derived lists pre-computed, `CourierTrackingMap` `geoTrail` remembered and non-Compose refs used). Residual SSM-on cap driver: standard `List`-backed runtime-uncertain domain params (`List<CourierLocationUpdate>`, `PlacedOrder.items`, `Cart.items`, `TopUpPolicy.methods`) carry structural `List.equals()` checks.
- Qualitative score: `8/10`
- Ceiling: `cap at 8` (SSM-on table: runtime-uncertain collection-backed params with non-trivial `equals()`)
- Applied score: `8/10`

**What is working**

- `64/64 (100.0%)` named-only skippability with `0` unjustified `@NonSkippableComposable` / `@DontMemoize` opt-outs.
- **Animation phase correctness (`clean`)**: `SkeletonBox.kt:50-61` reads `pulseState.value` strictly inside `Modifier.drawBehind { drawRect(...) }`, shares a single `rememberInfiniteTransition` per skeleton screen via `SkeletonPulseScope` (`LocalSkeletonPulseState`), and short-circuits to a static tonal fill when `ValueAnimator.areAnimatorsEnabled()` is false.
- Stable domain `key =` arguments on all lazy lists (`HomeScreen`, `SearchScreen`, `OrdersScreen`, `WalletScreen`) and `contentType =` on heterogeneous `LazyColumn`s (`WalletScreen`, `OrdersScreen`).
- Zero inline `listOf`/`mapOf`/`filter`/`sumOf` allocations in hot composable bodies (`KinetixTheme`, `SearchScreen`, `OrdersScreen`, `CheckoutScreen`, `CartScreen`, `WalletScreen`, `ProfileScreen`, `HomeCatalogSkeleton`, `AppRootScreen`).
- Zero state mutations inside `AndroidView.update` (`CourierTrackingMap.kt:61-62, 179-189` uses non-Compose ref holders).
- Window-size adaptation uses `LocalWindowInfo.current.containerSize` (`AppRootScreen.kt:162-166`) with `0` `ConfigurationScreenWidthHeight` lint warnings.

**What is hurting the score**

- Collection-backed domain models (`PlacedOrder`, `Cart`, `TopUpPolicy`, `List<CourierLocationUpdate>`) remain standard Kotlin `List`s rather than `ImmutableList`.
- Release performance hygiene: no Baseline Profile / `ProfileInstaller`, no `ReportDrawnWhen`, and narrowed R8 `optimization.packageScope` in `app/build.gradle.kts:85-93` (deferred to `AND-D15`).

**Animation performance signals**

- Status: `clean` (`SkeletonBox` draw-phase read via `Modifier.drawBehind`, shared `SkeletonPulseScope`, reduced-motion guard).

**Paging list signals**

- Status: `not present` (manual page-based pagination).

**Evidence**

- `app/build/compose_audit/app-composables.txt:4, 30, 72, 168` — `PlacedOrder`, `Cart`, `TopUpPolicy`, and `List<CourierLocationUpdate>` remain runtime-uncertain collection-backed params · References: <https://developer.android.com/develop/ui/compose/performance/stability/strongskipping>, <https://developer.android.com/develop/ui/compose/performance/stability/fix>
- `app/build.gradle.kts:85-93` — R8 `optimization.packageScope` excludes `com.kinetix.shop.**` and no Baseline Profile is present · References: <https://developer.android.com/develop/ui/compose/performance/baseline-profiles>

### State Management — 9/10

**What is working**

- Unidirectional data flow across all 16 ViewModels (`asStateFlow()`) and 18 screens (`collectAsStateWithLifecycle()` everywhere; `0` non-lifecycle `collectAsState()` calls).
- **Hoisted single source of truth for Profile & Checkout forms**: `ProfileLoadedUiState` / `ProfileViewModel` owns all 5 delivery form fields + `hasEditedForm` (fixing the cache-to-live stale-field bug, verified by `ProfileViewModelTest.preservesEditedHoistedDraftWhenLiveProfileArrivesAfterCache`); `CheckoutReadyUiState` / `CheckoutViewModel` owns recipient/address/voucher/tier inputs + debounced live B1 quote (`CheckoutViewModelTest.quotesLiveShippingAndTotalFromHoistedFormAndEvaluatesWalletSufficiency`).
- **Content-preserving refresh**: `HomeCatalogViewModel`, `CartViewModel`, `ProfileViewModel`, `OrdersViewModel`, `OrderDetailViewModel`, and `WalletViewModel` preserve loaded content via `isRefreshing = true` + M3 `PullToRefreshBox` instead of flashing full-screen skeletons.
- **State-preserving top-level tabs**: `AppRootScreen.kt` uses `popUpTo(navController.graph.findStartDestination().id) { saveState = true }`, `launchSingleTop = true`, and `restoreState = true`.
- Secrets (`password`, `totpCode`) stay strictly in `remember` (never `rememberSaveable`), guarded by `ArchitectureAndLayoutGateTest`.

**What is hurting the score**

- `WalletScreen.kt:60-62` keeps top-up composer draft fields (`amountInput`, `selectedMethodWire`, `selectedBankWire`) in screen-local `rememberSaveable` rather than hoisting into `WalletViewModel` (acceptable localized UI state, minor seam asymmetry compared to Profile/Checkout).

**Paging load-state signals**

- Status: `not present`.

**Evidence**

- `app/src/main/java/com/kinetix/shop/ui/screens/wallet/WalletScreen.kt:60-62` — top-up composer inputs remain in screen-local `rememberSaveable` · References: <https://developer.android.com/develop/ui/compose/state-hoisting>

### Side Effects — 9/10

**What is working**

- **Empirically verified `0` `StrictMode` main-thread disk/SQLite violations** on `Pixel_10a` (cold start, orientation change, Wallet, Profile, and `DeliveryAddressScreen` live OSM map).
- `CoreModule` passes a lazy `storageDirectoryProvider` into `EncryptedFileTokenStore` so `context.noBackupFilesDir` executes strictly on `@IoDispatcher`.
- `KinetixApplication.kt:55-82` and `OsmdroidMapContainer.kt:40-77` create `osmdroid` cache directories and install a pre-configured `DefaultConfigurationProvider` + `MapTileProviderBasic` strictly inside `withContext(ioDispatcher)`; `MapView` creation lives inside `AndroidView(factory = ...)` and `view.onDetach()` lives exclusively in `AndroidView(onRelease = ...)` decoupled from `ON_RESUME`/`ON_PAUSE` `DisposableEffect`.
- `TurnstileChallengeDialog.kt:46-54, 144-150` uses `rememberUpdatedState` for `onToken`/`onError`, clears `mainHandler` callbacks in `DisposableEffect` and `onRelease`, removes `"TurnstileBridge"`, calls `stopLoading()`, and calls `destroy()`.
- `CancellationException` is explicitly rethrown before `catch (_: Exception)` across all suspend repository/outbox helpers (`ProfileRepositoryImpl`, `ReviewRepositoryImpl`, `SessionRepositoryImpl`, `OutboxProcessor`, `CatalogRepositoryImpl`, `SafeApiCaller`).
- Removed fragile `CartRoute` `ON_RESUME` refresh wipe.

**What is hurting the score**

- `LocalIoDispatcher` (`KinetixTheme.kt:11`, `OsmdroidMapContainer.kt:36`) threads an `IoDispatcher` through a `CompositionLocal` into `OsmdroidMapContainer`'s `produceState`; while clean and zero-violation, a dedicated injected map-initializer singleton would avoid passing a dispatcher through the Compose tree.

**Animation side-effect signals**

- Status: `clean`.

**Paging side-effect signals**

- Status: `not present`.

**Evidence**

- `app/src/main/java/com/kinetix/shop/ui/theme/KinetixTheme.kt:11` and `app/src/main/java/com/kinetix/shop/ui/components/OsmdroidMapContainer.kt:36-50` — `CoroutineDispatcher` threaded via `CompositionLocal` for async map tile-provider initialization · References: <https://developer.android.com/develop/ui/compose/compositionlocal>

### Composable API Quality — 8/10

**What is working**

- **`0` direct `KinetixPalette.*` references** anywhere in `ui/screens/` or `ui/components/` (down from **205** across 31 files) — all colors flow through `MaterialTheme.colorScheme` and `@Immutable KinetixExtendedColors` (`LocalKinetixColors`).
- `AppRootScreen.kt` extracted `AppRootTopBar.kt`, `AppRootNavigationChrome.kt`, and `SessionUnreadableBlock.kt` (eliminating 9 duplicate `SessionUnreadable` blocks and reducing `AppRootScreen.kt` from 1,370 to 941 lines).
- `ErrorBannerBlock.kt` places required `failure: Failure` before optional `modifier: Modifier = Modifier`.
- Wire enums and technical identifiers no longer leak to UI (`ShippingTierLabel.resolve(...)`, `merchantStoreName`, `"Rp "` `LocaleFormatter`, `"No ratings yet"`).
- 7 core reusable components (`ProductSummaryCard`, `OrderStatusBadge`, `ErrorBannerBlock`, `WalletBalanceCard`, `WalletTopUpHistoryCard`, `PaginationControlsRow`, `TrackingConnectionBadge`) include `@Preview` annotations.

**What is hurting the score**

- `@Preview` coverage is still partial (7 of ~37 components; 0 screen previews).
- `AppRootScreen.kt:114-941` still concentrates all route composable registrations in a single function.
- `SkeletonBox.kt:34-43` hardcodes `tween(durationMillis = 850)` instead of accepting an optional `animationSpec`.

**Evidence**

- `app/src/main/java/com/kinetix/shop/ui/screens/root/AppRootScreen.kt:114-941` — full navigation graph still centralized in one 941-line file · References: <https://android.googlesource.com/platform/frameworks/support/+/androidx-main/compose/docs/compose-component-api-guidelines.md>
- `app/src/main/java/com/kinetix/shop/ui/components/SkeletonBox.kt:34-43` — hardcoded pulse `tween(850)` timing without optional caller customization · References: <https://developer.android.com/develop/ui/compose/animation/customize>

## Prioritized Fixes

1. **Adopt `ImmutableList` / `@Immutable` UI projections on collection-backed params and add Baseline Profile + `ReportDrawnWhen`**
   - Replace raw `List` fields passed into `CourierTrackingMap.kt:53`, `OrderSummaryCard.kt`, `CheckoutOrderPlacedContent.kt`, and `WalletTopUpComposerCard.kt` with `kotlinx.collections.immutable.ImmutableList` (or `@Immutable` UI projection models), add a Baseline Profile + `ProfileInstaller` + `ReportDrawnWhen`, and expand R8 `packageScope` in `app/build.gradle.kts:85-93` (Phase 6 `AND-D15`).
   - Expected impact: Clears the SSM-on `cap at 8` on deep-list `equals()` and improves release cold-start TTID/TTFD, unblocking Performance to `9–10/10`.
   - References: <https://developer.android.com/develop/ui/compose/performance/stability/fix>, <https://developer.android.com/develop/ui/compose/performance/baseline-profiles>

2. **Expand `@Preview` coverage and establish a Compose UI test baseline (`AND-D13`)**
   - Add `@Preview` functions (including dark/font-scale variants) across remaining reusable components in `app/src/main/java/com/kinetix/shop/ui/components/` and stateless screen bodies, and add `createComposeRule()` UI tests covering critical checkout, wallet, search, and accessibility flows.
   - Expected impact: Provides regression protection for Compose UI semantics, adaptive layouts, and font scaling alongside the 184 JVM unit tests.
   - References: <https://developer.android.com/develop/ui/compose/tooling/previews>

3. **Modularize `AppRootScreen.kt` route graphs into feature `NavGraphBuilder` extensions**
   - Extract catalog/search, cart/checkout, orders/tracking/reviews, wallet, and profile/auth route registrations out of `app/src/main/java/com/kinetix/shop/ui/screens/root/AppRootScreen.kt:114-941` into per-feature graph files, and optionally inject an `OsmdroidTileProviderFactory` instead of `LocalIoDispatcher` (`KinetixTheme.kt:11`, `OsmdroidMapContainer.kt:36`).
   - Expected impact: Keeps navigation chrome cleanly separated from feature route wiring and eliminates the last `CompositionLocal`-passed dispatcher.
   - References: <https://developer.android.com/develop/ui/compose/navigation>, <https://developer.android.com/develop/ui/compose/compositionlocal>

## Notes And Limits

- Scope note: Single `:app` module audited in full after remediation and `B1–B8` backend integration.
- Adjacent coverage notes:
  - **Testing surface**: `184` JVM unit tests across `59` suites (`0` failures, `0` skipped), `7` component `@Preview`s, `0` Compose UI tests (`createComposeRule`) / screenshot tests yet (`AND-D13`).
  - **Focus / keyboard surface**: `ImeAction` + `LocalFocusManager.moveFocus(FocusDirection.Down)` wired on auth/profile/checkout forms; keyboard/D-pad traversal tests not yet present.
  - **KMP / CMP surface**: None observed (Android-only Jetpack Compose app).
- Android Launch UX resources: **`clean`** (`res/values-v31/themes.xml` -> `res/drawable-v31/ic_kinetix_splash.xml` `<animated-vector>` -> `res/drawable/ic_kinetix_splash_vector.xml`, plus Kinetix adaptive launcher icon verified on `Pixel_10a`).
- Strong Skipping mode: `on` globally (`Kotlin 2.4.21`, `Compose BOM 2026.09.00`).
- Weight choice: Default `35% / 25% / 20% / 20%`.
- Renormalization: None.
- Compiler diagnostics used: `yes` — generated via `./gradlew :app:compileReleaseKotlin --rerun --init-script compose-reports.init.gradle --no-daemon` into `app/build/compose_audit/`. Module-wide `skippable%` = `361/649 (55.6%)`, named-only `skippable%` = `64/64 (100.0%)`; **SSM-on** ceiling table applied.

## Suggested Follow-Up

- Run `compose-agent focus on testing` when implementing `AND-D13` (Compose UI tests + screenshot tests + Room/Keystore instrumented tests).
- Run `compose-agent focus on focus` if tablet/desktop/ChromeOS keyboard traversal becomes a target milestone.

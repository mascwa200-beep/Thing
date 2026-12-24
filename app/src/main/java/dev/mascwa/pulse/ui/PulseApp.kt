package dev.mascwa.pulse.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.navArgument
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import dev.mascwa.pulse.feature.compass.CompassScreen
import dev.mascwa.pulse.feature.compass.CompassViewModel
import dev.mascwa.pulse.feature.economy.EconomyScreen
import dev.mascwa.pulse.feature.economy.EconomyViewModel
import dev.mascwa.pulse.feature.fuel.FuelScreen
import dev.mascwa.pulse.feature.fuel.FuelViewModel
import dev.mascwa.pulse.feature.sky.OrbitalScreen
import dev.mascwa.pulse.feature.sky.OrbitalViewModel
import dev.mascwa.pulse.feature.sky.SpaceWeatherScreen
import dev.mascwa.pulse.feature.sky.SpaceWeatherViewModel
import dev.mascwa.pulse.feature.sos.SosScreen
import dev.mascwa.pulse.feature.sos.SosViewModel
import dev.mascwa.pulse.feature.survive.GuidesScreen
import dev.mascwa.pulse.feature.survive.GuidesViewModel
import dev.mascwa.pulse.feature.survive.PlacesScreen
import dev.mascwa.pulse.feature.survive.PlacesViewModel
import dev.mascwa.pulse.feature.survive.SurviveHubScreen
import dev.mascwa.pulse.feature.survive.ToolsScreen
import dev.mascwa.pulse.feature.survive.ToolsViewModel
import dev.mascwa.pulse.feature.home.HomeNav
import dev.mascwa.pulse.feature.home.HomeScreen
import dev.mascwa.pulse.feature.home.HomeViewModel
import dev.mascwa.pulse.feature.markets.MarketsScreen
import dev.mascwa.pulse.feature.markets.MarketsViewModel
import dev.mascwa.pulse.feature.news.NewsScreen
import dev.mascwa.pulse.feature.news.NewsViewModel
import dev.mascwa.pulse.feature.settings.SettingsScreen
import dev.mascwa.pulse.feature.settings.SettingsViewModel
import dev.mascwa.pulse.feature.weather.WeatherScreen
import dev.mascwa.pulse.feature.weather.WeatherViewModel
import dev.mascwa.pulse.navigation.LocalConsoleSection
import dev.mascwa.pulse.navigation.LocalSiblingRail
import dev.mascwa.pulse.navigation.SiblingRailContext
import dev.mascwa.pulse.navigation.groupOf
import dev.mascwa.pulse.navigation.SHORTCUT_ROUTES
import dev.mascwa.pulse.navigation.sectionOf
import dev.mascwa.pulse.navigation.Routes
import dev.mascwa.pulse.navigation.TOP_DESTINATIONS

@Composable
fun PulseApp(
    factory: ViewModelProvider.Factory,
    startRoute: String?,
    isOnline: Boolean = true,
    onRouteVisit: (String) -> Unit = {},
    onStartRouteConsumed: () -> Unit = {},
    /** The Computer's screen-open requests (the `open` tool) — see the collector below. */
    navigationRequests: kotlinx.coroutines.flow.Flow<String>? = null,
) {
    val navController = rememberNavController()
    var offlineDismissed by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(isOnline) { if (isOnline) offlineDismissed = false }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    // Single, privacy-safe point to record which feature the user opened (aggregated counts only).
    LaunchedEffect(currentRoute) { currentRoute?.let(onRouteVisit) }

    fun navigateTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    /**
     * THE one way to open anything: a bottom-nav tab gets the tab treatment (stack cleared, state
     * saved/restored), everything else pushes so back returns whence you came. The top-vs-push
     * branch used to be duplicated at two call sites and half-applied at six more — Settings was
     * top-leveled from Home but pushed from MENU (two back-stack semantics for one screen), and
     * JARVIS, a tab, was plain-pushed from Home, silently skipping its saved state.
     */
    fun openApp(route: String) {
        if (TOP_DESTINATIONS.any { it.route == route.substringBefore('?') }) navigateTopLevel(route)
        else navController.navigate(route) { launchSingleTop = true }
    }

    // "Computer, open the radar." The tool side only ever emits a route; navigation happens HERE,
    // through the same openApp idiom every tap uses. The whitelist is re-checked at this trust
    // boundary — the bus is writable by any future producer, and what a tool validated is not
    // what the collector may assume.
    if (navigationRequests != null) {
        LaunchedEffect(navigationRequests) {
            navigationRequests.collect { route ->
                val base = route.substringBefore('?')
                if (base in SHORTCUT_ROUTES || TOP_DESTINATIONS.any { it.route == base }) openApp(route)
            }
        }
    }

    // The ambient palette, which NightwireTheme provides and which now swings to the alert range when
    // the ship goes to red. This used to read `lcarsPalette` directly, to escape a stale pre-LCARS
    // default — but the redundant re-provider that made that necessary is gone, and a hardcoded read
    // would have left the bottom bar sitting in calm orange under a red alert.
    val nw = dev.mascwa.pulse.ui.theme.Pulse.colors
    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = nw.void,
        bottomBar = {
            dev.mascwa.pulse.feature.common.LcarsNavBar(
                TOP_DESTINATIONS.map { dest ->
                    dev.mascwa.pulse.feature.common.LcarsNavItem(
                        label = dest.label,
                        icon = if (currentRoute == dest.route) dest.selectedIcon else dest.unselectedIcon,
                        selected = currentRoute == dest.route,
                        onClick = { navigateTopLevel(dest.route) },
                    )
                },
                // The bar draws its own ground and sits flush against the system bar, which is
                // black too — so it is padded for the gesture inset rather than letting the
                // navigation blocks run underneath it.
                Modifier.windowInsetsPadding(WindowInsets.navigationBars),
            )
        },
    ) { innerPadding ->
        // Where you are, provided once for the whole NavHost. Every screen's header reads it and no
        // screen passes it, which is why the readout reached thirty-five screens with no edit to any
        // of them. Keyed on the live route so it follows navigation without the screens knowing.
        //
        // And when you are, by the same route: `ProvideStardate` runs ONE hourly coroutine here
        // rather than a timer per screen, and the header reads it beside the section name.
        // And which screens sit beside this one, by the same route and for the same reason. The
        // shared frame turns this into the left column of every screen the directory lists, so
        // twenty-nine of them changed shape without one being edited — see `SiblingRail`.
        //
        // ⚠️ `remember(currentRoute)`: without it every recomposition of this shell mints a fresh
        // context object, and a composition local whose value is never equal to its last value
        // invalidates all of its readers on every frame — here, the whole NavHost.
        val siblings = remember(currentRoute) {
            val route = currentRoute
            groupOf(route)?.let { SiblingRailContext(it, route!!, ::openApp) }
        }
        CompositionLocalProvider(
            LocalConsoleSection provides sectionOf(currentRoute),
            LocalSiblingRail provides siblings,
        ) {
        ProvideStardate {
        NavHost(
            navController = navController,
            startDestination = Routes.HOME,
            modifier = Modifier.padding(innerPadding),
            enterTransition = LcarsTransitions.enter,
            exitTransition = LcarsTransitions.exit,
            popEnterTransition = LcarsTransitions.popEnter,
            popExitTransition = LcarsTransitions.popExit,
        ) {
            composable(Routes.HOME) {
                val vm: HomeViewModel = viewModel(factory = factory)
                HomeScreen(
                    vm,
                    // ⚠️ **Remembered, and that is what makes `HomeScreen` skippable at all.** Built
                    // inline it was a fresh instance on every recomposition of this entry, so the
                    // parameter always compared unequal and the whole home screen recomposed with it,
                    // however stable its own state was. Every lambda below captures only
                    // `navController`, which is remembered for the life of the composition, so there is
                    // nothing here that can go stale — which is the condition a keyless `remember` has
                    // to meet.
                    remember {
                        HomeNav(
                            openNews = { navigateTopLevel(Routes.NEWS) },
                            openMarkets = { navigateTopLevel(Routes.MARKETS) },
                            openWeather = { navigateTopLevel(Routes.WEATHER) },
                            openEconomy = { openApp(Routes.ECONOMY) },
                            openFuel = { openApp(Routes.FUEL) },
                            // Settings is PUSHED (it is not a tab; back returns to where you were) —
                            // it used to be top-leveled here but pushed from MENU, two different
                            // back-stack semantics for one screen depending on the door you came in.
                            openSettings = { openApp(Routes.SETTINGS) },
                            // JARVIS IS a tab; the plain push here skipped its saved state on the way in.
                            openAssistant = { openApp(Routes.JARVIS) },
                            openRadar = { openApp(Routes.RADAR) },
                            openSpaceWeather = { openApp(Routes.SPACE_WX) },
                            openRoute = { route -> openApp(route) },
                        )
                    },
                )
            }
            composable(Routes.NEWS) {
                val vm: NewsViewModel = viewModel(factory = factory)
                val worldStateVm: dev.mascwa.pulse.feature.worldstate.WorldStateNewsViewModel = viewModel(factory = factory)
                NewsScreen(
                    vm,
                    worldState = worldStateVm,
                    onOpenWorldStateConsole = { navController.navigate(Routes.WORLD_STATE_CONSOLE) { launchSingleTop = true } },
                ) { title, url ->
                    navController.navigate(
                        "${Routes.READER}?url=${android.net.Uri.encode(url)}" +
                            "&title=${android.net.Uri.encode(title)}",
                    )
                }
            }
            composable(Routes.MARKETS) {
                val marketsVm: MarketsViewModel = viewModel(factory = factory)
                val economyVm: EconomyViewModel = viewModel(factory = factory)
                val fuelVm: FuelViewModel = viewModel(factory = factory)
                MarketsScreen(marketsVm, economyVm, fuelVm)
            }
            composable(Routes.HEALTH) {
                val vm: dev.mascwa.pulse.feature.health.HealthViewModel = viewModel(factory = factory)
                dev.mascwa.pulse.feature.health.HealthScreen(vm)
            }
            composable(Routes.WEATHER) {
                val vm: WeatherViewModel = viewModel(factory = factory)
                WeatherScreen(vm)
            }
            // The category is a query argument (the `survival?guide=` precedent: defaultValue keeps
            // a bare "settings" matching), so a deep surface can land on the right category —
            // "settings?cat=notifications" opens Settings AT Notifications. This is what finally
            // feeds SettingsScreen's initialCategory parameter, which had zero callers.
            composable(
                "${Routes.SETTINGS}?cat={cat}",
                arguments = listOf(navArgument("cat") { defaultValue = "" }),
            ) { entry ->
                val vm: SettingsViewModel = viewModel(factory = factory)
                val catArg = entry.arguments?.getString("cat").orEmpty()
                SettingsScreen(
                    vm,
                    onOpenCrashLog = { navController.navigate(Routes.CRASH_LOG) { launchSingleTop = true } },
                    onOpenSecurityAudit = { navController.navigate(Routes.SECURITY_AUDIT) { launchSingleTop = true } },
                    initialCategory = dev.mascwa.pulse.feature.settings.SettingsCategory.entries
                        .firstOrNull { it.name.equals(catArg, ignoreCase = true) },
                    onBack = { navController.popBackStack() },
                )
            }
            composable(Routes.ECONOMY) {
                val vm: EconomyViewModel = viewModel(factory = factory)
                EconomyScreen(vm, onBack = { navController.popBackStack() })
            }
            composable(Routes.FUEL) {
                val vm: FuelViewModel = viewModel(factory = factory)
                FuelScreen(vm, onBack = { navController.popBackStack() })
            }

            // ⚠️ Delegates to openApp — B3's ONE navigate idiom. This used to be a plain
            // navigate{launchSingleTop}, and the Oracle routes its insights through it with TAB
            // routes ("weather", "markets", "news", "jarvis"): a plain push stacked a second copy
            // of a tab on the back stack instead of switching tabs, skipping the tab's saved state.
            val openRoute: (String) -> Unit = { route -> openApp(route) }

            // ---- THE MENU — the flat directory: every feature, one tap, plain English ----
            composable(Routes.MENU) {
                val vm: dev.mascwa.pulse.feature.menu.MenuViewModel = viewModel(factory = factory)
                dev.mascwa.pulse.feature.menu.MenuScreen(vm, onOpen = { route -> openApp(route) })
            }

            // ---- Sky ----
            composable(Routes.COMPASS) {
                val vm: CompassViewModel = viewModel(factory = factory)
                CompassScreen(vm, onBack = { navController.popBackStack() })
            }
            composable(Routes.SPACE_WX) {
                val vm: SpaceWeatherViewModel = viewModel(factory = factory)
                SpaceWeatherScreen(vm, onBack = { navController.popBackStack() })
            }
            composable(Routes.ORBITAL) {
                val vm: OrbitalViewModel = viewModel(factory = factory)
                OrbitalScreen(
                    vm,
                    onBack = { navController.popBackStack() },
                    onOpenSkyMap = { navController.navigate(Routes.SKYMAP) },
                )
            }
            composable(Routes.SKYMAP) {
                val vm: dev.mascwa.pulse.feature.sky.SkyMapViewModel = viewModel(factory = factory)
                dev.mascwa.pulse.feature.sky.SkyMapScreen(vm, onBack = { navController.popBackStack() })
            }

            // ---- Survive (Phase 2) — all in the LCARS palette (matches TOOLS/QUESTS) ----
            composable(Routes.SURVIVE) {
                SurviveHubScreen(onOpenRoute = openRoute, onBack = { navController.popBackStack() })
            }
            composable(Routes.PLACES) {
                val vm: PlacesViewModel = viewModel(factory = factory)
                PlacesScreen(vm, onBack = { navController.popBackStack() })
            }
            // Optional ?guide= arg lets a notification (e.g. a survival tip about knots) open straight to a
            // specific guide; a plain "survival" navigation matches with guide=null and shows the list.
            composable(
                "${Routes.SURVIVAL}?guide={guide}",
                arguments = listOf(navArgument("guide") { nullable = true; defaultValue = null }),
            ) { backStackEntry ->
                val vm: GuidesViewModel = viewModel(factory = factory)
                val guideId = backStackEntry.arguments?.getString("guide")
                GuidesScreen(
                    vm,
                    onBack = { navController.popBackStack() },
                    initialGuideId = guideId,
                    onOpenStudy = { navController.navigate(Routes.STUDY) },
                )
            }
            composable(Routes.TOOLS) {
                val vm: ToolsViewModel = viewModel(factory = factory)
                ToolsScreen(vm, onBack = { navController.popBackStack() })
            }
            composable(Routes.SOS) {
                val vm: SosViewModel = viewModel(factory = factory)
                SosScreen(
                    vm,
                    onBack = { navController.popBackStack() },
                    onOpenGuide = { id -> navController.navigate("${Routes.SURVIVAL}?guide=$id") },
                )
            }
            composable(Routes.SAFETY) {
                val vm: dev.mascwa.pulse.feature.safety.SafetyViewModel = viewModel(factory = factory)
                dev.mascwa.pulse.feature.safety.SafetyScreen(vm, onBack = { navController.popBackStack() })
            }
            composable(Routes.HABITAT) {
                val vm: dev.mascwa.pulse.feature.survive.HabitatViewModel = viewModel(factory = factory)
                dev.mascwa.pulse.feature.survive.HabitatScreen(vm, onBack = { navController.popBackStack() })
            }

            // ---- Social & search (Phase 3) — LCARS palette ----
            composable(Routes.SOCIAL) {
                val vm: dev.mascwa.pulse.feature.social.SocialViewModel = viewModel(factory = factory)
                dev.mascwa.pulse.feature.social.SocialScreen(
                    vm,
                    onBack = { navController.popBackStack() },
                    // A social row whose link is a video plays HERE, in the Theater, instead of
                    // bouncing out to a browser — the whole point of the discovery rework.
                    onWatch = { url ->
                        navController.navigate(
                            "${Routes.VIEWSCREEN}?play=${android.net.Uri.encode(url)}",
                        ) { launchSingleTop = true }
                    },
                )
            }
            composable(Routes.SEARCH) {
                val vm: dev.mascwa.pulse.feature.search.SearchViewModel = viewModel(factory = factory)
                dev.mascwa.pulse.feature.search.SearchScreen(
                    vm,
                    onBack = { navController.popBackStack() },
                    // A guide opens at the guide, not at the list it happens to be in — the argumented
                    // deep-link already exists for the survival-tip notifications. Everything else has
                    // one screen that owns it, which is what RecordKind.route names.
                    onOpenGuide = { id -> navController.navigate("${Routes.SURVIVAL}?guide=$id") },
                    onOpen = { r ->
                        when {
                            // A guide opens at the guide, via the argumented deep-link.
                            r.kind == dev.mascwa.pulse.core.telemetry.DeviceSearch.RecordKind.GUIDE ->
                                navController.navigate("${Routes.SURVIVAL}?guide=${r.id}")
                            // A destination's id IS its route — typing "radar" and tapping the hit
                            // opens the radar, through the one navigate idiom. ⚠️ Reading the flag
                            // rather than naming FEATURE and SETTING is not tidying: a Settings
                            // row's id carries the category argument (`settings?cat=security`), so
                            // the `else` below would navigate to the bare `route` and land on
                            // Settings' entry category instead of the one searched for — and the
                            // next destination kind added would inherit that silently. `openApp`
                            // strips the argument for the tab test only and passes the route on.
                            r.kind.destination -> openApp(r.id)
                            else -> navController.navigate(r.kind.route)
                        }
                    },
                )
            }

            // ---- Live radar + device telemetry (standalone, one tap from MENU) ----
            composable(Routes.RADAR) {
                val vm: dev.mascwa.pulse.feature.tacnet.RadarViewModel = viewModel(factory = factory)
                dev.mascwa.pulse.feature.tacnet.RadarScreen(vm, onBack = { navController.popBackStack() })
            }
            composable(Routes.TELEMETRY) {
                val vm: dev.mascwa.pulse.feature.tacnet.TelemetryViewModel = viewModel(factory = factory)
                dev.mascwa.pulse.feature.tacnet.TelemetryScreen(vm, onBack = { navController.popBackStack() })
            }

            // ---- Sound (standalone, one tap from MENU) ----
            composable(Routes.RADIO) {
                val vm: dev.mascwa.pulse.feature.tacnet.RadioViewModel = viewModel(factory = factory)
                dev.mascwa.pulse.feature.tacnet.RadioScreen(vm, onBack = { navController.popBackStack() })
            }
            composable(Routes.MUSIC) {
                val vm: dev.mascwa.pulse.feature.spotify.SpotifyViewModel = viewModel(factory = factory)
                dev.mascwa.pulse.feature.spotify.MusicScreen(vm, onBack = { navController.popBackStack() })
            }

            // ---- Personal logs (standalone, one tap from MENU) ----
            composable(Routes.NOTES) {
                val vm: dev.mascwa.pulse.feature.notes.NotesViewModel = viewModel(factory = factory)
                dev.mascwa.pulse.feature.notes.NotesScreen(vm, onBack = { navController.popBackStack() })
            }
            composable(Routes.DIARY) {
                val vm: dev.mascwa.pulse.feature.diary.DiaryViewModel = viewModel(factory = factory)
                dev.mascwa.pulse.feature.diary.DiaryScreen(vm, onBack = { navController.popBackStack() })
            }

            composable(Routes.SENSORIUM) {
                val vm: dev.mascwa.pulse.feature.sensorium.SensoriumViewModel = viewModel(factory = factory)
                dev.mascwa.pulse.feature.sensorium.SensoriumScreen(vm, onBack = { navController.popBackStack() })
            }

            composable(Routes.TROVE) {
                val vm: dev.mascwa.pulse.feature.recon.ReconViewModel = viewModel(factory = factory)
                val ctx = androidx.compose.ui.platform.LocalContext.current
                val exportLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                    androidx.activity.result.contract.ActivityResultContracts.CreateDocument("text/plain"),
                ) { uri -> uri?.let { vm.export(ctx, it) } }
                dev.mascwa.pulse.feature.recon.ReconScreen(
                    vm,
                    onExport = { exportLauncher.launch("trove-dossier.txt") },
                    onBack = { navController.popBackStack() },
                )
            }

            composable(Routes.INTERROGATOR) {
                val vm: dev.mascwa.pulse.feature.interrogator.InterrogatorViewModel = viewModel(factory = factory)
                dev.mascwa.pulse.feature.interrogator.InterrogatorScreen(
                    vm,
                    onBack = { navController.popBackStack() },
                )
            }

            // ⚠️ `play` is a QUERY argument, encoded at call sites (the reader-route rule: a URL
            // carries the characters route patterns are parsed with). Plain `viewscreen`
            // navigations and every existing deep-link still match — the base-route handling
            // below strips `?` before comparing.
            composable(
                "${Routes.VIEWSCREEN}?play={play}",
                arguments = listOf(navArgument("play") { defaultValue = "" }),
            ) { backStackEntry ->
                val vm: dev.mascwa.pulse.feature.theater.ViewscreenViewModel = viewModel(factory = factory)
                dev.mascwa.pulse.feature.theater.ViewscreenScreen(
                    vm,
                    onBack = { navController.popBackStack() },
                    playAddress = backStackEntry.arguments?.getString("play")?.takeIf { it.isNotBlank() },
                    // Blank the argument once handled, so re-entering the composition (back from
                    // MENU, a restored stack) does not replay the deep-link and restart playback.
                    onPlayAddressConsumed = { backStackEntry.arguments?.putString("play", "") },
                )
            }

            // ⚠️ The URL is a QUERY argument and is encoded at every call site. A URL contains
            // slashes and question marks — the characters a route pattern is parsed with — so a
            // path argument would split the route apart. Navigation decodes it once on the way in.
            composable(
                "${Routes.READER}?url={url}&title={title}",
                arguments = listOf(
                    navArgument("url") { defaultValue = "" },
                    navArgument("title") { defaultValue = "" },
                ),
            ) { backStackEntry ->
                val vm: dev.mascwa.pulse.feature.reader.ReaderViewModel = viewModel(factory = factory)
                dev.mascwa.pulse.feature.reader.ReaderScreen(
                    vm,
                    url = backStackEntry.arguments?.getString("url").orEmpty(),
                    fallbackTitle = backStackEntry.arguments?.getString("title").orEmpty(),
                    onBack = { navController.popBackStack() },
                )
            }

            composable(Routes.STUDY) {
                val vm: dev.mascwa.pulse.feature.study.StudyViewModel = viewModel(factory = factory)
                dev.mascwa.pulse.feature.study.StudyScreen(
                    vm,
                    onOpenGuide = { id -> navController.navigate("${Routes.SURVIVAL}?guide=$id") },
                    onBack = { navController.popBackStack() },
                )
            }

            composable(Routes.PACKS) {
                val vm: dev.mascwa.pulse.feature.packs.PacksViewModel = viewModel(factory = factory)
                dev.mascwa.pulse.feature.packs.PacksScreen(vm, onBack = { navController.popBackStack() })
            }

            // ---- J.A.R.V.I.S. Matrix (on-device assistant) ----
            composable(Routes.ORACLE) {
                val vm: dev.mascwa.pulse.feature.oracle.OracleViewModel = viewModel(factory = factory)
                dev.mascwa.pulse.feature.oracle.OracleScreen(
                    vm, onOpenRoute = openRoute, onBack = { navController.popBackStack() },
                )
            }
            composable(Routes.JARVIS) {
                val vm: dev.mascwa.pulse.feature.jarvis.JarvisViewModel = viewModel(factory = factory)
                // The console chat bar must dock FLUSH on the soft keyboard (Claude-app style). The outer
                // Scaffold pads the NavHost above the bottom nav bar with a *raw* padding that imePadding()
                // can't see, so imePadding() alone over-lifts the bar by one nav-bar height (the reported gap).
                // Consuming that padding as an inset here makes JarvisScreen's imePadding() lift by
                // (keyboard − nav-bar), seating the bar exactly on top of the keyboard. Scoped to JARVIS only.
                androidx.compose.foundation.layout.Box(
                    Modifier.fillMaxSize().consumeWindowInsets(innerPadding),
                ) {
                    dev.mascwa.pulse.feature.jarvis.JarvisScreen(
                        vm,
                        onBack = { navController.popBackStack() },
                        onOpenSetup = { navController.navigate(Routes.JARVIS_SETUP) },
                    )
                }
            }
            composable(Routes.JARVIS_SETUP) {
                val vm: dev.mascwa.pulse.feature.jarvis.JarvisSetupViewModel = viewModel(factory = factory)
                dev.mascwa.pulse.feature.jarvis.JarvisSetupScreen(
                    vm,
                    onBack = { navController.popBackStack() },
                    onOpenApprovals = { navController.navigate(Routes.JARVIS_APPROVALS) },
                    onOpenMemory = { navController.navigate(Routes.JARVIS_MEMORY) },
                    onOpenDossier = { navController.navigate(Routes.JARVIS_DOSSIER) },
                )
            }
            composable(Routes.JARVIS_APPROVALS) {
                val vm: dev.mascwa.pulse.feature.jarvis.JarvisApprovalsViewModel = viewModel(factory = factory)
                dev.mascwa.pulse.feature.jarvis.JarvisApprovalsScreen(vm, onBack = { navController.popBackStack() })
            }
            composable(Routes.JARVIS_MEMORY) {
                val vm: dev.mascwa.pulse.feature.jarvis.JarvisMemoryViewModel = viewModel(factory = factory)
                dev.mascwa.pulse.feature.jarvis.JarvisMemoryScreen(vm, onBack = { navController.popBackStack() })
            }
            composable(Routes.JARVIS_DOSSIER) {
                val vm: dev.mascwa.pulse.feature.jarvis.JarvisDossierViewModel = viewModel(factory = factory)
                dev.mascwa.pulse.feature.jarvis.JarvisDossierScreen(vm, onBack = { navController.popBackStack() })
            }

            // ---- 3D cyberpunk navigation map ----
            composable(Routes.NAV) {
                val vm: dev.mascwa.pulse.feature.nav.NavViewModel = viewModel(factory = factory)
                dev.mascwa.pulse.feature.nav.NavScreen(vm, onBack = { navController.popBackStack() })
            }

            // ---- Saved places / waypoint tracker ----
            composable(Routes.OBJECTIVES) {
                val vm: dev.mascwa.pulse.feature.objectives.ObjectivesViewModel = viewModel(factory = factory)
                dev.mascwa.pulse.feature.objectives.ObjectivesScreen(vm, onBack = { navController.popBackStack() })
            }

            // ---- Diagnostics ----
            composable(Routes.CRASH_LOG) {
                val vm: dev.mascwa.pulse.feature.diagnostics.CrashLogViewModel = viewModel(factory = factory)
                dev.mascwa.pulse.feature.diagnostics.CrashLogScreen(vm, onBack = { navController.popBackStack() })
            }
            composable(Routes.SECURITY_AUDIT) {
                val vm: dev.mascwa.pulse.feature.security.SecurityAuditViewModel = viewModel(factory = factory)
                dev.mascwa.pulse.feature.security.SecurityAuditScreen(vm, onBack = { navController.popBackStack() })
            }
            composable(Routes.WORLD_STATE_CONSOLE) {
                val vm: dev.mascwa.pulse.feature.worldstate.WorldStateConsoleViewModel = viewModel(factory = factory)
                dev.mascwa.pulse.feature.worldstate.WorldStateConsoleScreen(
                    vm,
                    onBack = { navController.popBackStack() },
                    // PIP-34: a held story's source opens in the reader, as a story's source does in News.
                    onOpen = { title, url ->
                        navController.navigate(
                            "${Routes.READER}?url=${android.net.Uri.encode(url)}" +
                                "&title=${android.net.Uri.encode(title)}",
                        )
                    },
                )
            }
        }
        }
        }
    }

        // Auto Offline Survival Mode when there's no connection.
        if (!isOnline && !offlineDismissed) {
            dev.mascwa.pulse.feature.survive.OfflineSurvivalScreen(
                onOpenRoute = { r ->
                    offlineDismissed = true
                    navController.navigate(r) { launchSingleTop = true }
                },
                onDismiss = { offlineDismissed = true },
            )
        }
    }

    // Deep-link from a notification tap or a launcher shortcut.
    //
    // ⚠️ HOME used to be special-cased out of this entirely — the route was recognised, skipped, and
    // consumed. The reasoning was presumably "the app is already there", which is only true on a
    // cold start: on a warm one you are wherever you last were, so a deep link to HOME left you on
    // Settings or MENU and looked like a dead tap. That is not a widget bug, though it is where it
    // was found — **the one notification board sends `"home"` too**, so its tap had the same
    // defect. HOME now takes the ordinary top-destination path like every other tab; arriving when
    // already there is a no-op, because `navigateTopLevel` is `launchSingleTop`.
    LaunchedEffect(startRoute) {
        if (!startRoute.isNullOrBlank()) {
            when {
                // Legacy "tacnet" deep-links (old shortcuts/notifications) land on the MENU directory.
                startRoute.substringBefore('?') == "tacnet" -> navigateTopLevel(Routes.MENU)
                TOP_DESTINATIONS.any { it.route == startRoute } -> navigateTopLevel(startRoute)
                // Launcher shortcuts + notification deep-links can target non-top routes (NAV, SOS,
                // or an argumented one like "survival?guide=fire" — match on the base route).
                startRoute.substringBefore('?') in SHORTCUT_ROUTES ->
                    runCatching { navController.navigate(startRoute) { launchSingleTop = true } }
            }
            // Consume it so re-tapping the SAME shortcut after navigating away fires again.
            onStartRouteConsumed()
        }
    }
}

// SHORTCUT_ROUTES — the deep-linkable set — now lives in navigation/Directory.kt, DERIVED from the
// menu's GROUPS instead of hand-copied here. See its doc for the verified empty diff at switch-over.

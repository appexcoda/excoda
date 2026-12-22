package app.excoda.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.excoda.ui.gestures.FaceGestures
import app.excoda.ui.launcher.LauncherScreen
import app.excoda.ui.launcher.SearchRoutes
import app.excoda.ui.launcher.SearchScreen
import app.excoda.ui.reader.ReaderDocumentFailure
import app.excoda.ui.reader.ReaderFailureBus
import app.excoda.ui.reader.ReaderHost
import app.excoda.ui.reader.ReaderRoutes
import app.excoda.ui.reader.readerRoute
import app.excoda.ui.registra.RegistraRoutes
import app.excoda.ui.registra.RegistraScreen
import app.excoda.ui.settings.SettingsRegistry
import app.excoda.ui.settings.SettingsRoutes
import app.excoda.ui.settings.SettingsScreen
import app.excoda.ui.settings.SettingsSectionScreen
import app.excoda.ui.settings.settingsSectionRoute
import app.excoda.ui.voice.VoicePageTurns

@Composable
fun ExcodaNavHost(
    registry: SettingsRegistry,
    faceGestures: FaceGestures,
    voicePageTurns: VoicePageTurns,
    readerFailureBus: ReaderFailureBus,
    modifier: Modifier = Modifier,
) {
    val navController = rememberNavController()
    val openDocument: (String, String, String?) -> Unit = { uri, extension, source ->
        navController.navigate(readerRoute(uri, extension, source)) { launchSingleTop = true }
    }
    HardCutNavHost(
        navController = navController,
        modifier = modifier.fillMaxSize(),
        registry = registry,
        faceGestures = faceGestures,
        voicePageTurns = voicePageTurns,
        onOpenDocument = openDocument,
        onOpenSettings = {
            navController.navigate(SettingsRoutes.SETTINGS) { launchSingleTop = true }
        },
        onOpenRegistra = {
            navController.navigate(RegistraRoutes.REGISTRA) { launchSingleTop = true }
        },
        onOpenSearch = {
            navController.navigate(SearchRoutes.SEARCH) { launchSingleTop = true }
        },
        onSelectSection = { id ->
            navController.navigate(settingsSectionRoute(id)) { launchSingleTop = true }
        },
        onPopBackStack = {
            if (navController.previousBackStackEntry != null) {
                navController.popBackStack()
            }
        },
        onDocumentFailure = { failure ->
            readerFailureBus.report(failure)
            if (
                navController.currentDestination?.route == ReaderRoutes.READER &&
                navController.previousBackStackEntry != null
            ) {
                navController.popBackStack()
            }
        },
    )
}

@Composable
private fun HardCutNavHost(
    navController: NavHostController,
    modifier: Modifier = Modifier,
    registry: SettingsRegistry,
    faceGestures: FaceGestures,
    voicePageTurns: VoicePageTurns,
    onOpenDocument: (String, String, String?) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenRegistra: () -> Unit,
    onOpenSearch: () -> Unit,
    onSelectSection: (String) -> Unit,
    onPopBackStack: () -> Unit,
    onDocumentFailure: (ReaderDocumentFailure) -> Unit,
) {
    NavHost(
        navController = navController,
        startDestination = ReaderRoutes.LAUNCHER,
        modifier = modifier,
        enterTransition = { EnterTransition.None },
        exitTransition = { ExitTransition.None },
        popEnterTransition = { EnterTransition.None },
        popExitTransition = { ExitTransition.None },
        predictivePopEnterTransition = { EnterTransition.None },
        predictivePopExitTransition = { ExitTransition.None },
    ) {
        excodaGraph(
            registry = registry,
            faceGestures = faceGestures,
            voicePageTurns = voicePageTurns,
            onOpenDocument = onOpenDocument,
            onOpenSettings = onOpenSettings,
            onOpenRegistra = onOpenRegistra,
            onOpenSearch = onOpenSearch,
            onSelectSection = onSelectSection,
            onPopBackStack = onPopBackStack,
            onDocumentFailure = onDocumentFailure,
        )
    }
}

private fun NavGraphBuilder.excodaGraph(
    registry: SettingsRegistry,
    faceGestures: FaceGestures,
    voicePageTurns: VoicePageTurns,
    onOpenDocument: (String, String, String?) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenRegistra: () -> Unit,
    onOpenSearch: () -> Unit,
    onSelectSection: (String) -> Unit,
    onPopBackStack: () -> Unit,
    onDocumentFailure: (ReaderDocumentFailure) -> Unit,
) {
    composable(route = ReaderRoutes.LAUNCHER) {
        LauncherScreen(
            onOpenDocument = onOpenDocument,
            onOpenSettings = onOpenSettings,
            onOpenRegistra = onOpenRegistra,
            onOpenSearch = onOpenSearch,
        )
    }
    composable(route = SearchRoutes.SEARCH) {
        SearchScreen(onOpenDocument = onOpenDocument)
    }
    readerDestination(faceGestures, voicePageTurns, onDocumentFailure)
    composable(route = SettingsRoutes.SETTINGS) {
        SettingsScreen(
            registry = registry,
            onSelectSection = onSelectSection,
            onClose = onPopBackStack,
        )
    }
    composable(
        route = SettingsRoutes.SECTION,
        arguments = listOf(navArgument("sectionId") { type = NavType.StringType }),
    ) { entry ->
        SettingsSectionScreen(
            sectionId = entry.arguments?.getString("sectionId").orEmpty(),
            registry = registry,
            onClose = onPopBackStack,
        )
    }
    registraDestination(onOpenDocument, onPopBackStack)
}

private fun NavGraphBuilder.readerDestination(
    faceGestures: FaceGestures,
    voicePageTurns: VoicePageTurns,
    onDocumentFailure: (ReaderDocumentFailure) -> Unit,
) {
    composable(
        route = ReaderRoutes.READER,
        arguments = listOf(
            navArgument("uri") { type = NavType.StringType },
            navArgument("ext") { type = NavType.StringType },
            navArgument("src") {
                type = NavType.StringType
                nullable = true
                defaultValue = null
            },
        ),
    ) { entry ->
        ReaderHost(
            uri = entry.arguments?.getString("uri").orEmpty(),
            extension = entry.arguments?.getString("ext").orEmpty(),
            onDocumentFailure = onDocumentFailure,
            faceGestures = faceGestures,
            voicePageTurns = voicePageTurns,
            settingsUri = entry.arguments?.getString("src"),
        )
    }
}

private fun NavGraphBuilder.registraDestination(
    onOpenDocument: (String, String, String?) -> Unit,
    onPopBackStack: () -> Unit,
) {
    composable(route = RegistraRoutes.REGISTRA) {
        RegistraScreen(
            onClose = onPopBackStack,
            onOpenDocument = { uri, extension -> onOpenDocument(uri, extension, null) },
        )
    }
}

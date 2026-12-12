package com.example.navigation

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MovieFilter
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.ui.screens.AiLabContainerScreen
import com.example.ui.screens.MediaLibraryScreen
import com.example.ui.screens.StudioHomeScreen
import com.example.ui.screens.VideoEditorScreen
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioSurface
import com.example.viewmodel.AiToolsViewModel
import com.example.viewmodel.StudioHomeViewModel
import com.example.viewmodel.VideoEditorViewModel
import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute

@Serializable
data class EditorRoute(val projectId: String? = null)

@Serializable
data class AiLabRoute(val initialTool: String = "TEXT_TO_VIDEO")

@Serializable
data object LibraryRoute

private data class NavTab(
    val label: String,
    val icon: ImageVector,
    val tag: String,
    val isSelected: (androidx.navigation.NavDestination?) -> Boolean,
    val onSelect: () -> Unit
)

@Composable
fun AppNavigation() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = backStackEntry?.destination

    val homeViewModel: StudioHomeViewModel = viewModel()
    val aiToolsViewModel: AiToolsViewModel = viewModel()

    val tabs = listOf(
        NavTab(
            label = "Studio",
            icon = Icons.Default.Home,
            tag = "nav_studio",
            isSelected = { it?.hasRoute<HomeRoute>() == true },
            onSelect = {
                navController.navigate(HomeRoute) {
                    popUpTo(HomeRoute) { inclusive = false }
                    launchSingleTop = true
                }
            }
        ),
        NavTab(
            label = "Editor",
            icon = Icons.Default.MovieFilter,
            tag = "nav_editor",
            isSelected = { it?.hasRoute<EditorRoute>() == true },
            onSelect = {
                navController.navigate(EditorRoute(null)) {
                    launchSingleTop = true
                }
            }
        ),
        NavTab(
            label = "AI Lab",
            icon = Icons.Default.AutoAwesome,
            tag = "nav_ai_lab",
            isSelected = { it?.hasRoute<AiLabRoute>() == true },
            onSelect = {
                navController.navigate(AiLabRoute("TEXT_TO_VIDEO")) {
                    launchSingleTop = true
                }
            }
        ),
        NavTab(
            label = "Library",
            icon = Icons.Default.VideoLibrary,
            tag = "nav_library",
            isSelected = { it?.hasRoute<LibraryRoute>() == true },
            onSelect = {
                navController.navigate(LibraryRoute) {
                    launchSingleTop = true
                }
            }
        )
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 680.dp

        Scaffold(
            containerColor = StudioObsidian,
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!isWideScreen) {
                    NavigationBar(
                        containerColor = StudioSurface,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        tabs.forEach { tab ->
                            NavigationBarItem(
                                selected = tab.isSelected(currentDest),
                                onClick = tab.onSelect,
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isWideScreen) {
                    NavigationRail(containerColor = StudioSurface) {
                        tabs.forEach { tab ->
                            NavigationRailItem(
                                selected = tab.isSelected(currentDest),
                                onClick = tab.onSelect,
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = HomeRoute,
                    modifier = Modifier.weight(1f)
                ) {
                    composable<HomeRoute> {
                        StudioHomeScreen(
                            viewModel = homeViewModel,
                            onOpenEditor = { pid ->
                                navController.navigate(EditorRoute(pid))
                            },
                            onOpenAiLab = { tool ->
                                navController.navigate(AiLabRoute(tool))
                            }
                        )
                    }
                    composable<EditorRoute> { entry ->
                        val route = entry.toRoute<EditorRoute>()
                        val editorViewModel: VideoEditorViewModel = viewModel()
                        VideoEditorScreen(
                            projectId = route.projectId,
                            viewModel = editorViewModel,
                            onBack = { navController.popBackStack() }
                        )
                    }
                    composable<AiLabRoute> { entry ->
                        val route = entry.toRoute<AiLabRoute>()
                        AiLabContainerScreen(
                            initialTool = route.initialTool,
                            viewModel = aiToolsViewModel,
                            onOpenInEditor = { pid ->
                                navController.navigate(EditorRoute(pid))
                            }
                        )
                    }
                    composable<LibraryRoute> {
                        MediaLibraryScreen(viewModel = homeViewModel)
                    }
                }
            }
        }
    }
}

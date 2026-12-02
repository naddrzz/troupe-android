package dev.troupe.android.automations.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.troupe.android.automations.state.AutomationsController
import dev.troupe.android.automations.state.Route

/**
 * The Automations tab of a project: switches between the list, an automation's detail and one of its runs, and
 * handles back. Shows the loading view until the server's connection has produced a controller. [covered] is true
 * while something the shell draws over the tab (the drawer) hides it. [onOwnHeader] tells the shell whether the
 * current route draws its own back header (detail and run), so the shell can hide its header as Lyrebird does.
 */
@Composable
fun AutomationsScreen(
    projectId: String,
    viewOnly: Boolean,
    modifier: Modifier = Modifier,
    covered: Boolean = false,
    onOwnHeader: (Boolean) -> Unit = {},
) {
    val viewModel = hiltViewModel<AutomationsViewModel>()
    DisposableEffect(viewModel, projectId) {
        viewModel.retain(projectId)
        onDispose { viewModel.release(projectId) }
    }
    val controller by viewModel.controllerFor(projectId).collectAsStateWithLifecycle()
    val current = controller
    if (current == null) {
        SideEffect { onOwnHeader(false) }
        Box(modifier.fillMaxSize()) { AutomationLoadingView() }
    } else {
        AutomationsRoutes(current, viewOnly, covered, onOwnHeader, modifier)
    }
    DisposableEffect(Unit) { onDispose { onOwnHeader(false) } }
}

@Composable
private fun AutomationsRoutes(
    controller: AutomationsController,
    viewOnly: Boolean,
    covered: Boolean,
    onOwnHeader: (Boolean) -> Unit,
    modifier: Modifier,
) {
    val ui by controller.ui.collectAsStateWithLifecycle()
    SideEffect {
        controller.setViewOnly(viewOnly)
        onOwnHeader(ui.route != Route.Overview)
    }
    // Composed only while this tab shows, so resumed and not covered here means the user can see it.
    LifecycleResumeEffect(controller, covered) {
        controller.setVisible(!covered)
        onPauseOrDispose { controller.setVisible(false) }
    }
    BackHandler(enabled = ui.route != Route.Overview) { controller.back() }
    when (val route = ui.route) {
        Route.Overview -> AutomationListScreen(controller, ui, viewOnly, modifier)
        is Route.Detail -> AutomationDetailRoute(controller, ui, viewOnly, modifier)
        is Route.Run -> RunDetailRoute(controller, ui, route, viewOnly, modifier)
    }
}

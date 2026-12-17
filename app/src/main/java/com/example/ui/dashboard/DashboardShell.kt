package com.example.ui.dashboard

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.data.StudentProfile
import com.example.ui.StudentSessionViewModel
import com.example.ui.UiState

const val ROUTE_HOME = "home"
const val ROUTE_COURSES = "courses"
const val ROUTE_PLANNER = "planner"
const val ROUTE_PROFILE = "profile"

private data class DashboardDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val dashboardDestinations = listOf(
    DashboardDestination(
        route = ROUTE_HOME,
        labelRes = R.string.nav_home,
        selectedIcon = Icons.Filled.Home,
        unselectedIcon = Icons.Outlined.Home,
        testTag = "nav_home_tab"
    ),
    DashboardDestination(
        route = ROUTE_COURSES,
        labelRes = R.string.nav_courses,
        selectedIcon = Icons.Filled.MenuBook,
        unselectedIcon = Icons.Outlined.MenuBook,
        testTag = "nav_courses_tab"
    ),
    DashboardDestination(
        route = ROUTE_PLANNER,
        labelRes = R.string.nav_planner,
        selectedIcon = Icons.Filled.Checklist,
        unselectedIcon = Icons.Outlined.Checklist,
        testTag = "nav_planner_tab"
    ),
    DashboardDestination(
        route = ROUTE_PROFILE,
        labelRes = R.string.nav_profile,
        selectedIcon = Icons.Filled.Person,
        unselectedIcon = Icons.Outlined.Person,
        testTag = "nav_profile_tab"
    )
)

@Composable
fun DashboardShell(
    profile: StudentProfile,
    viewModel: StudentSessionViewModel,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_HOME

    val coursesState by viewModel.coursesState.collectAsStateWithLifecycle()
    val tasksState by viewModel.tasksState.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusBanner) {
        val message = statusBanner
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            viewModel.clearStatusBanner()
        }
    }

    var showAddCourseDialog by remember { mutableStateOf(false) }
    var showAddTaskDialog by remember { mutableStateOf(false) }
    var showEditProfileDialog by remember { mutableStateOf(false) }

    val navigateToTab: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 840.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        dashboardDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            val label = stringResource(dest.labelRes)
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label) },
                                modifier = Modifier.testTag(dest.testTag)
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
                if (useNavigationRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        dashboardDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            val label = stringResource(dest.labelRes)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_HOME
                    ) {
                        composable(ROUTE_HOME) {
                            DashboardHomeScreen(
                                profile = profile,
                                coursesState = coursesState,
                                tasksState = tasksState,
                                onLogStudySession = { mins -> viewModel.logStudyMinutes(mins, profile) },
                                onAdvanceCourse = { course -> viewModel.advanceCourseModule(course) },
                                onToggleTask = { task -> viewModel.toggleTaskCompletion(task) },
                                onOpenAddCourse = { showAddCourseDialog = true },
                                onOpenAddTask = { showAddTaskDialog = true },
                                onNavigateToCourses = { navigateToTab(ROUTE_COURSES) },
                                onNavigateToPlanner = { navigateToTab(ROUTE_PLANNER) }
                            )
                        }
                        composable(ROUTE_COURSES) {
                            CoursesScreen(
                                coursesState = coursesState,
                                onAdvanceModule = { course -> viewModel.advanceCourseModule(course) },
                                onDeleteCourse = { id -> viewModel.deleteCourse(id) },
                                onOpenAddCourse = { showAddCourseDialog = true }
                            )
                        }
                        composable(ROUTE_PLANNER) {
                            PlannerScreen(
                                tasksState = tasksState,
                                onToggleTask = { task -> viewModel.toggleTaskCompletion(task) },
                                onDeleteTask = { id -> viewModel.deleteStudyTask(id) },
                                onOpenAddTask = { showAddTaskDialog = true }
                            )
                        }
                        composable(ROUTE_PROFILE) {
                            ProfileScreen(
                                profile = profile,
                                onEditProfile = { showEditProfileDialog = true },
                                onSignOut = onSignOut
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddCourseDialog) {
        AddCourseDialog(
            onDismiss = { showAddCourseDialog = false },
            onConfirm = { title, code, instructor, category, totalModules, nextLesson ->
                viewModel.addCourse(title, code, instructor, category, totalModules, nextLesson)
                showAddCourseDialog = false
            }
        )
    }

    if (showAddTaskDialog) {
        val defaultCourseCode = (coursesState as? UiState.Success)
            ?.data
            ?.firstOrNull()
            ?.code
            .orEmpty()
        AddStudyTaskDialog(
            defaultCourseCode = defaultCourseCode,
            onDismiss = { showAddTaskDialog = false },
            onConfirm = { title, courseCode, taskType, dueLabel, estimatedMinutes ->
                viewModel.addStudyTask(title, courseCode, taskType, dueLabel, estimatedMinutes)
                showAddTaskDialog = false
            }
        )
    }

    if (showEditProfileDialog) {
        EditProfileDialog(
            profile = profile,
            onDismiss = { showEditProfileDialog = false },
            onConfirm = { fullName, academicProgram, gradeLevel, dailyGoalMinutes ->
                viewModel.updateProfile(fullName, academicProgram, gradeLevel, dailyGoalMinutes)
                showEditProfileDialog = false
            }
        )
    }
}

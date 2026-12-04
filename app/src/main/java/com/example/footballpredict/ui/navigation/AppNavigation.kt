package com.example.footballpredict.ui.navigation

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.footballpredict.R
import com.example.footballpredict.data.settings.AppStrings
import com.example.footballpredict.ui.picks.MyPicksScreen
import com.example.footballpredict.ui.picks.MyPicksViewModel
import com.example.footballpredict.ui.predictions.PredictionsScreen
import com.example.footballpredict.ui.predictions.PredictionsViewModel
import com.example.footballpredict.ui.settings.SettingsScreen
import com.example.footballpredict.ui.standings.StandingsScreen
import com.example.footballpredict.ui.standings.StandingsViewModel
import kotlinx.coroutines.launch

object Routes {
    const val MATCHES = "matches"
    const val MY_PICKS = "my_picks"
    const val STANDINGS = "standings"
    const val SETTINGS = "settings"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppNavigation() {
    val navController = rememberNavController()
    val startDestination = Routes.MATCHES
    val navBackStackEntry by navController.currentBackStackEntryAsState()

    val currentRoute = navBackStackEntry?.destination?.route
    val showNavElements = currentRoute in listOf(Routes.MATCHES, Routes.MY_PICKS, Routes.STANDINGS, Routes.SETTINGS)

    val currentScreenTitle = when (currentRoute) {
        Routes.MATCHES -> AppStrings.get("matches")
        Routes.MY_PICKS -> AppStrings.get("all_picks")
        Routes.STANDINGS -> "Live Table"
        Routes.SETTINGS -> "Settings"
        else -> AppStrings.get("app_title")
    }

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val coroutineScope = rememberCoroutineScope()

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = showNavElements,
        drawerContent = {
            if (showNavElements) {
                ModalDrawerSheet(
                    drawerContainerColor = MaterialTheme.colorScheme.surface
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(280.dp)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = AppStrings.get("app_title"),
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        HorizontalDivider()

                        NavigationDrawerItem(
                            icon = { Icon(Icons.Default.SportsSoccer, contentDescription = null) },
                            label = { Text(AppStrings.get("matches")) },
                            selected = currentRoute == Routes.MATCHES,
                            onClick = {
                                coroutineScope.launch { drawerState.close() }
                                if (currentRoute != Routes.MATCHES) {
                                    navController.navigate(Routes.MATCHES) {
                                        popUpTo(Routes.MATCHES) { inclusive = true }
                                    }
                                }
                            }
                        )

                        NavigationDrawerItem(
                            icon = { Icon(Icons.Default.List, contentDescription = null) },
                            label = { Text(AppStrings.get("all_picks")) },
                            selected = currentRoute == Routes.MY_PICKS,
                            onClick = {
                                coroutineScope.launch { drawerState.close() }
                                if (currentRoute != Routes.MY_PICKS) {
                                    navController.navigate(Routes.MY_PICKS)
                                }
                            }
                        )

                        NavigationDrawerItem(
                            icon = { Icon(Icons.Default.BarChart, contentDescription = null) },
                            label = { Text("Live Table") },
                            selected = currentRoute == Routes.STANDINGS,
                            onClick = {
                                coroutineScope.launch { drawerState.close() }
                                if (currentRoute != Routes.STANDINGS) {
                                    navController.navigate(Routes.STANDINGS)
                                }
                            }
                        )

                        NavigationDrawerItem(
                            icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                            label = { Text("Settings") },
                            selected = currentRoute == Routes.SETTINGS,
                            onClick = {
                                coroutineScope.launch { drawerState.close() }
                                if (currentRoute != Routes.SETTINGS) {
                                    navController.navigate(Routes.SETTINGS)
                                }
                            }
                        )

                        Spacer(modifier = Modifier.weight(1f))

                        HorizontalDivider()

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(vertical = 8.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.fn_dev_logo),
                                contentDescription = "FN_coding Logo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                            )
                            Text(
                                text = "FN_coding",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    ) {
        Scaffold(
            topBar = {
                if (showNavElements) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp),
                        tonalElevation = 4.dp,
                        shadowElevation = 4.dp
                    ) {
                        TopAppBar(
                            title = { Text(currentScreenTitle, fontWeight = FontWeight.Bold) },
                            navigationIcon = {
                                IconButton(onClick = { coroutineScope.launch { drawerState.open() } }) {
                                    Icon(Icons.Default.Menu, contentDescription = "Navigation Menu")
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = Color.Transparent
                            )
                        )
                    }
                }
            },
            bottomBar = {
                if (showNavElements) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 8.dp
                    ) {
                        val navColors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer
                        )

                        NavigationBarItem(
                            icon = { Icon(Icons.Default.SportsSoccer, contentDescription = null) },
                            label = { Text(AppStrings.get("matches")) },
                            selected = currentRoute == Routes.MATCHES,
                            colors = navColors,
                            onClick = {
                                if (currentRoute != Routes.MATCHES) {
                                    navController.navigate(Routes.MATCHES) {
                                        popUpTo(Routes.MATCHES) { inclusive = true }
                                    }
                                }
                            }
                        )
                        NavigationBarItem(
                            icon = { Icon(Icons.Default.List, contentDescription = null) },
                            label = { Text(AppStrings.get("all_picks")) },
                            selected = currentRoute == Routes.MY_PICKS,
                            colors = navColors,
                            onClick = {
                                if (currentRoute != Routes.MY_PICKS) {
                                    navController.navigate(Routes.MY_PICKS)
                                }
                            }
                        )
                        NavigationBarItem(
                            icon = { Icon(Icons.Default.BarChart, contentDescription = null) },
                            label = { Text("Live Table") },
                            selected = currentRoute == Routes.STANDINGS,
                            colors = navColors,
                            onClick = {
                                if (currentRoute != Routes.STANDINGS) {
                                    navController.navigate(Routes.STANDINGS)
                                }
                            }
                        )
                        NavigationBarItem(
                            icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                            label = { Text("Settings") },
                            selected = currentRoute == Routes.SETTINGS,
                            colors = navColors,
                            onClick = {
                                if (currentRoute != Routes.SETTINGS) {
                                    navController.navigate(Routes.SETTINGS)
                                }
                            }
                        )
                    }
                }
            }
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = startDestination,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                composable(Routes.MATCHES) {
                    val predictionsViewModel: PredictionsViewModel = viewModel()
                    PredictionsScreen(
                        viewModel = predictionsViewModel,
                        onNavigateToStandings = {
                            navController.navigate(Routes.STANDINGS)
                        }
                    )
                }
                composable(Routes.MY_PICKS) {
                    val myPicksViewModel: MyPicksViewModel = viewModel()
                    MyPicksScreen(viewModel = myPicksViewModel)
                }
                composable(Routes.STANDINGS) {
                    val standingsViewModel: StandingsViewModel = viewModel()
                    StandingsScreen(viewModel = standingsViewModel)
                }
                composable(Routes.SETTINGS) {
                    SettingsScreen()
                }
            }
        }
    }
}

package com.example.mobilki

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.mobilki.feature.diagnostics.*
import com.example.mobilki.feature.account.*
import com.example.mobilki.feature.teamqr.ScanTeamScreen
import com.example.mobilki.ui.theme.MobilkiTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as FootballApplication).container
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return when {
                    modelClass.isAssignableFrom(DiagnosticsViewModel::class.java) -> DiagnosticsViewModel(container.repository)
                    modelClass.isAssignableFrom(AccountViewModel::class.java) -> AccountViewModel(container.accounts, container::importLocalFavorites)
                    else -> error("Nieobsługiwany model ekranu")
                } as T
            }
        }
        setContent {
            MobilkiTheme {
                val model: DiagnosticsViewModel = viewModel(factory = factory)
                val account: AccountViewModel = viewModel(factory = factory)
                FootballApp(model, container.hasApiKey, account)
            }
        }
    }
}

@Composable
fun FootballApp(model: DiagnosticsViewModel, hasApiKey: Boolean, account: AccountViewModel? = null) {
    val accountState = account?.let { it.state.collectAsStateWithLifecycle().value } ?: AccountUiState()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { account?.refreshVerification(automatic = true) }
    val state by model.state.collectAsStateWithLifecycle()
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    fun selectTab(route: String) {
        nav.navigate(route) {
            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }
    Scaffold(modifier = Modifier.fillMaxSize(), bottomBar = {
        if (backStack?.destination?.route != "scan-team") NavigationBar {
            listOf("favorites" to "Ulubione", "current" to "Bieżące", "about" to "O aplikacji", "search" to "Wyszukaj").forEach { (route, label) ->
                NavigationBarItem(modifier = Modifier.testTag("nav-$route"), selected = backStack?.destination?.route == route,
                    onClick = { selectTab(route) },
                    icon = { NavigationGlyph(route, backStack?.destination?.route == route) },
                    label = { Text(label) })
            }
        }
    }) { padding ->
        NavHost(navController = nav, startDestination = "favorites", modifier = Modifier.padding(padding)) {
            composable("favorites") {
                FavoritesScreen(state, { selectTab("search") }, model::openTeam,
                    { model.setFavorite(it, false) }, model::refresh, { selectTab("current") },
                    { model.setFavoriteCompetition(it, false) }, { selectTab("account") },
                    if (accountState.account.user?.emailVerified == false)
                        "Potwierdź adres e-mail w zakładce Konto. Ulubione zapisują się na razie lokalnie."
                    else accountState.account.syncMessage)
            }
            composable("search") {
                SearchScreen(state, hasApiKey, model::setSearchQuery,
                    { model.openSearch() }, model::selectCompetition, { model.openSearch(true) }, model::setFavorite,
                    model::setFavoriteCompetition, { nav.navigate("scan-team") { launchSingleTop = true } })
            }
            composable("scan-team") {
                ScanTeamScreen(state.favorites, model::findSharedTeam, model::addSharedTeam,
                    onBack = { nav.popBackStack() }, onFavorites = { nav.popBackStack("favorites", inclusive = false) })
            }
            composable("current") {
                CurrentScreen(state, model::selectDate, { model.refreshCurrent() },
                    { model.refreshCurrent(true) }, { selectTab("search") }, model::setFavoriteCompetition)
            }
            composable("about") { AboutScreen() }
            composable("account") {
                AccountScreen(accountState, { email, password -> account?.signIn(email, password) },
                    { email, password -> account?.register(email, password) }, { account?.resetPassword(it) },
                    { account?.signOut() }, { account?.importLocal() }, { nav.popBackStack() },
                    { account?.sendVerification() }, { account?.refreshVerification() })
            }
        }
    }
}

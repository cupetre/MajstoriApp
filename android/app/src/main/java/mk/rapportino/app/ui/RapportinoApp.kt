package mk.rapportino.app.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import mk.rapportino.app.AppViewModel
import mk.rapportino.app.R
import mk.rapportino.app.ui.screens.CustomerFormScreen
import mk.rapportino.app.ui.screens.CustomerScreen
import mk.rapportino.app.ui.screens.CustomersScreen
import mk.rapportino.app.ui.screens.DocumentsScreen
import mk.rapportino.app.ui.screens.PickCustomerScreen
import mk.rapportino.app.ui.screens.RecordScreen
import mk.rapportino.app.ui.screens.ReviewScreen
import mk.rapportino.app.ui.screens.ScheduleScreen
import mk.rapportino.app.ui.screens.SignInScreens
import mk.rapportino.app.ui.screens.TodayScreen
import mk.rapportino.app.ui.theme.Palette

object Routes {
    const val TODAY = "today"
    const val PICK = "pick"
    const val RECORD = "record/{id}"
    const val REVIEW = "review/{id}"
    const val CUSTOMERS = "customers"
    const val CUSTOMER = "customer/{id}"
    const val CUSTOMER_EDIT = "customer/{id}/edit"
    const val CUSTOMER_NEW = "new-customer/{record}"
    const val SCHEDULE = "schedule"
    const val DOCUMENTS = "documents"

    fun review(reportId: String) = "review/$reportId"
    fun record(customerId: String) = "record/$customerId"
    fun customer(id: String) = "customer/$id"
    fun editCustomer(id: String) = "customer/$id/edit"

    /** [record]: start recording for the new client right after saving. */
    fun newCustomer(record: Boolean) = "new-customer/$record"
}

private enum class Tab(val route: String, val label: Int, val icon: ImageVector) {
    Today(Routes.TODAY, R.string.tab_today, AppIcons.Home),
    Customers(Routes.CUSTOMERS, R.string.tab_customers, AppIcons.People),
    Schedule(Routes.SCHEDULE, R.string.tab_schedule, AppIcons.Calendar),
    Documents(Routes.DOCUMENTS, R.string.tab_documents, AppIcons.Document),
}

/** Log in first, then four tabs, no more (design rule). Recording and the report check are full screens without tabs. */
@Composable
fun RapportinoApp(vm: AppViewModel = viewModel()) {
    val account by vm.account.collectAsStateWithLifecycle()
    if (account == null) SignInScreens(vm) else MainScreens(vm)
}

@Composable
private fun MainScreens(vm: AppViewModel) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val currentTab = when (route) {
        Routes.TODAY -> Tab.Today
        Routes.CUSTOMERS, Routes.CUSTOMER -> Tab.Customers
        Routes.SCHEDULE -> Tab.Schedule
        Routes.DOCUMENTS -> Tab.Documents
        else -> null
    }

    // Insets are handled here rather than by Scaffold, so the dark recording screen can run edge to edge.
    val insets = when {
        route == Routes.RECORD -> Modifier
        currentTab == null -> Modifier.statusBarsPadding().navigationBarsPadding()
        else -> Modifier.statusBarsPadding()
    }

    // Client first, then talk. With no clients yet, straight to typing the first one.
    val startRecording = { nav.navigate(if (vm.customers.value.isEmpty()) Routes.newCustomer(record = true) else Routes.PICK) }

    Scaffold(
        containerColor = Palette.Paper,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = { if (currentTab != null) TabBar(currentTab) { nav.switchTab(it.route) } },
    ) { padding ->
        NavHost(nav, startDestination = Routes.TODAY, modifier = Modifier.fillMaxSize().padding(padding).then(insets)) {
            composable(Routes.TODAY) {
                TodayScreen(
                    vm = vm,
                    onRecord = startRecording,
                    onOpenReport = { nav.navigate(Routes.review(it)) },
                )
            }
            composable(Routes.PICK) {
                PickCustomerScreen(
                    vm = vm,
                    onPick = { nav.navigate(Routes.record(it)) },
                    onNew = { nav.navigate(Routes.newCustomer(record = true)) },
                    onBack = { nav.popBackStack() },
                )
            }
            composable(Routes.CUSTOMER_NEW) { backStack ->
                val record = backStack.arguments?.getString("record") == "true"
                CustomerFormScreen(
                    title = stringResource(R.string.customer_new_title),
                    saveText = stringResource(if (record) R.string.customer_save_and_talk else R.string.save),
                    customer = null,
                    onBack = { nav.popBackStack() },
                    onSave = { name, address, phone ->
                        val id = vm.addCustomer(name, address, phone)
                        // The form is done: cancelling the recording must not lead back to it and add the client again.
                        nav.navigate(if (record) Routes.record(id) else Routes.customer(id)) {
                            popUpTo(Routes.CUSTOMER_NEW) { inclusive = true }
                        }
                    },
                )
            }
            composable(Routes.CUSTOMER_EDIT) { backStack ->
                val id = backStack.arguments?.getString("id").orEmpty()
                CustomerFormScreen(
                    title = stringResource(R.string.customer_edit_title),
                    saveText = stringResource(R.string.save),
                    customer = vm.customer(id),
                    onBack = { nav.popBackStack() },
                    onSave = { name, address, phone ->
                        vm.editCustomer(id, name, address, phone)
                        nav.popBackStack()
                    },
                )
            }
            composable(Routes.RECORD) { backStack ->
                RecordScreen(
                    vm = vm,
                    customerId = backStack.arguments?.getString("id").orEmpty(),
                    onDone = { nav.popBackStack(Routes.TODAY, inclusive = false) },
                    onCancel = { nav.popBackStack() },
                )
            }
            composable(Routes.REVIEW) { backStack ->
                ReviewScreen(
                    vm = vm,
                    reportId = backStack.arguments?.getString("id").orEmpty(),
                    onBack = { nav.popBackStack() },
                    onFix = { id -> if (id != null && vm.customer(id) != null) nav.navigate(Routes.record(id)) else startRecording() },
                    onConfirmed = { id ->
                        // One client: show what it added up to. Several, or none from before the client list: back home.
                        if (id != null && vm.customer(id) != null) nav.navigate(Routes.customer(id)) { popUpTo(Routes.TODAY) }
                        else nav.popBackStack(Routes.TODAY, inclusive = false)
                    },
                )
            }
            composable(Routes.CUSTOMERS) {
                CustomersScreen(
                    vm = vm,
                    onOpen = { nav.navigate(Routes.customer(it)) },
                    onNew = { nav.navigate(Routes.newCustomer(record = false)) },
                )
            }
            composable(Routes.CUSTOMER) { backStack ->
                val id = backStack.arguments?.getString("id").orEmpty()
                CustomerScreen(
                    vm = vm,
                    customerId = id,
                    onBack = { nav.popBackStack() },
                    onEdit = { nav.navigate(Routes.editCustomer(id)) },
                    onRecord = { nav.navigate(Routes.record(id)) },
                )
            }
            composable(Routes.SCHEDULE) {
                ScheduleScreen(
                    vm = vm,
                    onRecord = startRecording,
                    onQuote = { nav.switchTab(Routes.DOCUMENTS) },
                )
            }
            composable(Routes.DOCUMENTS) { DocumentsScreen(vm = vm) }
        }
    }
}

/** Other tabs keep their place; Today always goes back to the home screen with the record button. */
private fun NavHostController.switchTab(route: String) {
    if (route == Routes.TODAY) {
        popBackStack(Routes.TODAY, inclusive = false)
        return
    }
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
private fun TabBar(current: Tab, onSelect: (Tab) -> Unit) {
    NavigationBar(containerColor = Palette.Card) {
        Tab.entries.forEach { tab ->
            NavigationBarItem(
                selected = tab == current,
                onClick = { onSelect(tab) },
                icon = { Icon(tab.icon, contentDescription = null, modifier = Modifier.size(26.dp)) },
                label = { Text(stringResource(tab.label), style = MaterialTheme.typography.labelSmall) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = Palette.Accent,
                    selectedTextColor = Palette.Accent,
                    indicatorColor = Palette.AccentSoft,
                    unselectedIconColor = Palette.Muted,
                    unselectedTextColor = Palette.Muted,
                ),
            )
        }
    }
}

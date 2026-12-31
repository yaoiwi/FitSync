package com.fitsync.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.fitsync.feature.about.AcknowledgementsScreen
import com.fitsync.feature.about.ChangelogScreen
import com.fitsync.feature.detail.AccountDetailScreen
import com.fitsync.feature.detail.AccountsScreen
import com.fitsync.feature.detail.ActivityDetailScreen
import com.fitsync.feature.detail.CopyActivitiesScreen
import com.fitsync.feature.detail.CopyHealthReportScreen
import com.fitsync.feature.detail.CopyHealthScreen
import com.fitsync.feature.detail.ExportScreen
import com.fitsync.feature.detail.ImportScreen
import com.fitsync.feature.detail.WeeklyReportScreen
import com.fitsync.feature.home.HomeScreen
import com.fitsync.feature.login.LoginWizardScreen
import com.fitsync.feature.settings.SyncLogsScreen
import com.fitsync.ui.theme.FitSyncTheme

sealed class Screen(val route: String) {
    data object Home : Screen("home")
    data object LoginWizard : Screen("login-wizard")
    data object Changelog : Screen("changelog")
    data object Acknowledgements : Screen("acknowledgements")
    data object Accounts : Screen("accounts")
    data object Import : Screen("import")
    data object CopyActivities : Screen("copy-activities")
    data object CopyHealth : Screen("copy-health")
    data object CopyHealthReport : Screen("copy-health/report")
    data object WeeklyReport : Screen("weekly-report")
    data object SyncLogs : Screen("sync-logs")
    data object Export : Screen("export")

    companion object {
        const val ACCOUNT_DETAIL = "account/{accountId}"
        const val ACTIVITY_DETAIL = "activity/{activityId}"
    }
}

@Composable
fun FitSyncRoot() {
    FitSyncTheme {
        val navController = rememberNavController()
        NavHost(
            navController = navController,
            startDestination = Screen.Home.route,
        ) {
            composable(Screen.Home.route) {
                HomeScreen(
                    onAddAccount = { navController.navigate(Screen.LoginWizard.route) },
                    onOpenChangelog = { navController.navigate(Screen.Changelog.route) },
                    onOpenAcknowledgements = { navController.navigate(Screen.Acknowledgements.route) },
                    onOpenAccounts = { navController.navigate(Screen.Accounts.route) },
                    onOpenActivity = { navController.navigate("activity/$it") },
                    onOpenWeeklyReport = { navController.navigate(Screen.WeeklyReport.route) },
                    onOpenImport = { navController.navigate(Screen.Import.route) },
                    onOpenCopyActivities = { navController.navigate(Screen.CopyActivities.route) },
                    onOpenCopyHealth = { navController.navigate(Screen.CopyHealth.route) },
                    onOpenSyncLogs = { navController.navigate(Screen.SyncLogs.route) },
                    onOpenExport = { navController.navigate(Screen.Export.route) },
                )
            }
            composable(Screen.LoginWizard.route) {
                LoginWizardScreen(
                    // 只弹掉登录页，保留首页。之前 inclusive = true 会把首页一起弹出，
                    // 回退栈空了就出现"登录成功后白屏、杀进程重进才有内容"。
                    onFinished = {
                        // 兜底：万一首页不在栈里（例如被外部深链清过），重新导航一次
                        if (!navController.popBackStack(Screen.Home.route, inclusive = false)) {
                            navController.navigate(Screen.Home.route) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    },
                    onCancel = { navController.popBackStack() },
                )
            }
            composable(Screen.Changelog.route) {
                ChangelogScreen(onBack = { navController.popBackStack() })
            }
            composable(Screen.Acknowledgements.route) {
                AcknowledgementsScreen(onBack = { navController.popBackStack() })
            }
            composable(Screen.Accounts.route) {
                AccountsScreen(
                    onBack = { navController.popBackStack() },
                    onAccountClick = { navController.navigate("account/$it") },
                )
            }
            composable(
                route = Screen.ACCOUNT_DETAIL,
                arguments = listOf(navArgument("accountId") { type = NavType.LongType }),
            ) { backStackEntry ->
                val id = backStackEntry.arguments?.getLong("accountId") ?: 0L
                AccountDetailScreen(accountId = id, onBack = { navController.popBackStack() })
            }
            composable(
                route = Screen.ACTIVITY_DETAIL,
                arguments = listOf(navArgument("activityId") { type = NavType.LongType }),
            ) { backStackEntry ->
                val id = backStackEntry.arguments?.getLong("activityId") ?: 0L
                ActivityDetailScreen(activityId = id, onBack = { navController.popBackStack() })
            }
            composable(Screen.Import.route) {
                ImportScreen(onBack = { navController.popBackStack() })
            }
            composable(Screen.CopyActivities.route) {
                CopyActivitiesScreen(onBack = { navController.popBackStack() })
            }
            composable(Screen.CopyHealth.route) {
                CopyHealthScreen(
                    onBack = { navController.popBackStack() },
                    onOpenReport = { navController.navigate(Screen.CopyHealthReport.route) },
                )
            }
            composable(Screen.CopyHealthReport.route) {
                CopyHealthReportScreen(onBack = { navController.popBackStack() })
            }
            composable(Screen.WeeklyReport.route) {
                WeeklyReportScreen(onBack = { navController.popBackStack() })
            }
            composable(Screen.SyncLogs.route) {
                SyncLogsScreen(onBack = { navController.popBackStack() })
            }
            composable(Screen.Export.route) {
                ExportScreen(onBack = { navController.popBackStack() })
            }
        }
    }
}

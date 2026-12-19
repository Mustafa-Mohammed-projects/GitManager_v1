package com.gitmanager.app.ui

import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument

private fun strArg(name: String) = navArgument(name) { type = NavType.StringType; defaultValue = "" }

@Composable
fun AppNav(startRoute: String) {
    val nav = rememberNavController()
    NavHost(nav, startDestination = startRoute) {
        composable("setup") { SetupScreen(nav) }
        composable("accounts") { AccountsScreen(nav) }
        composable("repos") { ReposScreen(nav) }
        composable("create_repo") { CreateRepoScreen(nav) }
        composable("repo/{owner}/{repo}") { RepoScreen(nav) }
        composable(
            "editor/{owner}/{repo}?path={path}&branch={branch}&new={new}",
            arguments = listOf(strArg("path"), strArg("branch"), navArgument("new") { type = NavType.BoolType; defaultValue = false })
        ) { EditorScreen(nav) }
        composable(
            "upload/{owner}/{repo}?dir={dir}&branch={branch}",
            arguments = listOf(strArg("dir"), strArg("branch"))
        ) { UploadScreen(nav) }
        composable(
            "history/{owner}/{repo}?path={path}&branch={branch}",
            arguments = listOf(strArg("path"), strArg("branch"))
        ) { e ->
            val a = e.arguments
            HistoryScreen(nav, a?.getString("owner") ?: "", a?.getString("repo") ?: "", a?.getString("branch") ?: "", a?.getString("path") ?: "")
        }
        composable("commit/{owner}/{repo}/{sha}") { CommitScreen(nav) }
        composable(
            "compare/{owner}/{repo}?base={base}&head={head}",
            arguments = listOf(strArg("base"), strArg("head"))
        ) { CompareScreen(nav) }
        composable(
            "pull/{owner}/{repo}/{number}",
            arguments = listOf(navArgument("number") { type = NavType.IntType })
        ) { PullScreen(nav) }
        composable(
            "issue/{owner}/{repo}/{number}",
            arguments = listOf(navArgument("number") { type = NavType.IntType })
        ) { IssueScreen(nav) }
    }
}

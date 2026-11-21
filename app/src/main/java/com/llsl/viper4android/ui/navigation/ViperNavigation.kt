package com.llsl.viper4android.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.llsl.viper4android.rootless.RootlessPrefs
import com.llsl.viper4android.ui.components.Engine
import com.llsl.viper4android.ui.screens.james.JamesScreen
import com.llsl.viper4android.ui.screens.main.MainScreen

@Composable
fun ViperNavigation() {
    val navController = rememberNavController()
    val context = LocalContext.current

    NavHost(
        navController = navController,
        startDestination = "main",
    ) {
        composable("main") {
            // Each engine is a screen of its own (switch, presets, settings); they can run alone or together.
            var engine by remember {
                mutableStateOf(if (RootlessPrefs.lastEngine(context) == 1) Engine.JAMES else Engine.VIPER)
            }
            val select: (Engine) -> Unit = {
                engine = it
                RootlessPrefs.setLastEngine(context, if (it == Engine.JAMES) 1 else 0)
            }
            when (engine) {
                Engine.VIPER -> MainScreen(onSelectEngine = select)
                Engine.JAMES -> JamesScreen(onSelectEngine = select)
            }
        }
    }
}

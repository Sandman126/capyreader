package com.capyreader.desktop

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.capyreader.desktop.ui.LoginRequest
import com.capyreader.desktop.ui.SetupScreen
import com.capyreader.desktop.ui.WorkspaceScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun CapyDesktopApp(environment: DesktopEnvironment = remember { DesktopEnvironment() }) {
    val translator = remember(environment.rootDir) {
        DesktopTranslator(File(environment.rootDir, "translation.json"))
    }

    var accounts by remember { mutableStateOf(environment.accounts()) }
    var account by remember { mutableStateOf(accounts.firstOrNull()) }
    val scope = rememberCoroutineScope()

    MaterialTheme(colorScheme = lightColorScheme()) {
        Surface(modifier = Modifier.fillMaxSize()) {
            val current = account

            if (current == null) {
                SetupScreen(
                    onLogin = { request ->
                        withContext(Dispatchers.IO) {
                            runCatching {
                                when (request) {
                                    is LoginRequest.Feedbin ->
                                        environment.feedbinAccount(request.email, request.password)
                                    is LoginRequest.Miniflux ->
                                        environment.minifluxAccount(request.url, request.token)
                                    is LoginRequest.Local ->
                                        environment.localAccount(request.feedURL)
                                }
                            }
                        }
                    },
                    onAuthenticated = { authenticated ->
                        accounts = environment.accounts()
                        account = authenticated
                    },
                )
            } else {
                WorkspaceScreen(
                    account = current,
                    translator = translator,
                    onSignOut = {
                        scope.launch {
                            withContext(Dispatchers.IO) { environment.remove(current) }
                            accounts = environment.accounts()
                            account = accounts.firstOrNull()
                        }
                    },
                )
            }
        }
    }
}

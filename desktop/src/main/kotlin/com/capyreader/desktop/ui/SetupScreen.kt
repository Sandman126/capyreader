package com.capyreader.desktop.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.jocmp.capy.Account
import kotlinx.coroutines.launch

sealed interface LoginRequest {
    data class Feedbin(val email: String, val password: String) : LoginRequest

    data class Miniflux(val url: String, val token: String) : LoginRequest

    data class Local(val feedURL: String) : LoginRequest
}

@Composable
fun SetupScreen(
    onLogin: suspend (LoginRequest) -> Result<Account>,
    onAuthenticated: (Account) -> Unit,
) {
    var feedbinEmail by remember { mutableStateOf("") }
    var feedbinPassword by remember { mutableStateOf("") }
    var minifluxUrl by remember { mutableStateOf("") }
    var minifluxToken by remember { mutableStateOf("") }
    var localFeedURL by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val scope = rememberCoroutineScope()

    fun login(request: LoginRequest) {
        if (busy) {
            return
        }

        busy = true
        error = null

        scope.launch {
            onLogin(request)
                .onSuccess { account -> onAuthenticated(account) }
                .onFailure { throwable -> error = throwable.message ?: throwable.toString() }

            busy = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(24.dp))
        Text("Capy", style = MaterialTheme.typography.displaySmall)
        Spacer(Modifier.height(8.dp))
        Text(
            "Desktop preview — sign in to your sync service to pull your feeds.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(32.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalAlignment = Alignment.Top,
        ) {
            OutlinedCard(modifier = Modifier.widthIn(min = 320.dp).width(360.dp)) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text("Feedbin", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = feedbinEmail,
                        onValueChange = { feedbinEmail = it },
                        label = { Text("Email") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = feedbinPassword,
                        onValueChange = { feedbinPassword = it },
                        label = { Text("Password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = { login(LoginRequest.Feedbin(feedbinEmail.trim(), feedbinPassword)) },
                        enabled = !busy && feedbinEmail.isNotBlank() && feedbinPassword.isNotBlank(),
                    ) {
                        Text("Connect to Feedbin")
                    }
                }
            }

            OutlinedCard(modifier = Modifier.widthIn(min = 320.dp).width(360.dp)) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text("Miniflux", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = minifluxUrl,
                        onValueChange = { minifluxUrl = it },
                        label = { Text("Server URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = minifluxToken,
                        onValueChange = { minifluxToken = it },
                        label = { Text("API token") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = { login(LoginRequest.Miniflux(minifluxUrl.trim(), minifluxToken.trim())) },
                        enabled = !busy && minifluxUrl.isNotBlank() && minifluxToken.isNotBlank(),
                    ) {
                        Text("Connect to Miniflux")
                    }
                }
            }

            OutlinedCard(modifier = Modifier.widthIn(min = 320.dp).width(360.dp)) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text("Local feed", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = localFeedURL,
                        onValueChange = { localFeedURL = it },
                        label = { Text("Feed URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = { login(LoginRequest.Local(localFeedURL.trim())) },
                        enabled = !busy && localFeedURL.isNotBlank(),
                    ) {
                        Text("Add local feed")
                    }
                }
            }
        }

        Spacer(Modifier.height(24.dp))

        if (busy) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.width(18.dp).height(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(12.dp))
                Text("Signing in…", style = MaterialTheme.typography.bodyMedium)
            }
        }

        error?.let { message ->
            Spacer(Modifier.height(12.dp))
            Text(
                text = message,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

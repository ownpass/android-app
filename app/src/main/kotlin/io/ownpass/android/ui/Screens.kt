package io.ownpass.android.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.ownpass.android.data.Account
import io.ownpass.android.data.Credential
import io.ownpass.android.domain.PasswordGenerator
import io.ownpass.android.domain.SiteMatcher

@Composable
fun LoginScreen(
    account: Account?,
    message: String?,
    busy: Boolean,
    onLogin: (server: String, username: String, password: String) -> Unit,
    onBiometric: (() -> Unit)?,
    onSignOut: () -> Unit,
) {
    var server by rememberSaveable { mutableStateOf(account?.server.orEmpty()) }
    var username by rememberSaveable { mutableStateOf(account?.username.orEmpty()) }
    // Deliberately not saveable: the password must not end up in saved instance state.
    var password by remember { mutableStateOf("") }

    FormScreen(if (account == null) "Login to OwnPass" else "Unlock OwnPass") {
        if (account == null) {
            Field(server, { server = it }, "Server", KeyboardType.Uri)
            Field(username, { username = it }, "Username")
        } else {
            Text("${account.username} on ${account.server}")
        }
        Field(password, { password = it }, "Password", KeyboardType.Password)
        Message(message)
        Button(
            onClick = { onLogin(server, username, password) },
            enabled = !busy && server.isNotBlank() && username.isNotBlank() && password.isNotEmpty(),
            shape = ControlShape,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (busy) "Please wait" else if (account == null) "Login" else "Unlock") }
        if (onBiometric != null) {
            TextButton(onBiometric, Modifier.fillMaxWidth()) { Text("Unlock with biometrics") }
        }
        if (account != null) {
            TextButton(onSignOut, Modifier.fillMaxWidth()) { Text("Use another account") }
        }
    }
}

@Composable
fun RegisterDeviceScreen(
    defaultName: String,
    message: String?,
    busy: Boolean,
    onRegister: (String) -> Unit,
    onCancel: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(defaultName) }

    FormScreen("Register Device") {
        Text("OwnPass only shows your vault to devices that you have approved. We will send an activation code to your e-mail address.")
        Field(name, { name = it }, "Device name")
        Message(message)
        Button(
            onClick = { onRegister(name) },
            modifier = Modifier.fillMaxWidth(),
            enabled = !busy && name.isNotBlank(),
            shape = ControlShape,
        ) {
            Text("Register this device")
        }
        TextButton(onCancel, Modifier.fillMaxWidth()) { Text("Cancel") }
    }
}

@Composable
fun ActivateDeviceScreen(
    message: String?,
    busy: Boolean,
    onActivate: (String) -> Unit,
    onRegisterAgain: () -> Unit,
    onCancel: () -> Unit,
) {
    var code by rememberSaveable { mutableStateOf("") }

    FormScreen("Activate Device") {
        Text("Enter the activation code from the e-mail that OwnPass sent you.")
        Field(code, { code = it }, "Activation code")
        Message(message)
        Button(
            onClick = { onActivate(code) },
            modifier = Modifier.fillMaxWidth(),
            enabled = !busy && code.isNotBlank(),
            shape = ControlShape,
        ) {
            Text("Activate")
        }
        TextButton(onRegisterAgain, Modifier.fillMaxWidth()) { Text("Send a new code") }
        TextButton(onCancel, Modifier.fillMaxWidth()) { Text("Cancel") }
    }
}

@Composable
fun VaultScreen(
    credentials: List<Credential>,
    unreadable: Int,
    message: String?,
    busy: Boolean,
    biometricEnabled: Boolean,
    onAdd: () -> Unit,
    onOpen: (Credential) -> Unit,
    onRefresh: () -> Unit,
    onToggleBiometric: () -> Unit,
    onAutofill: () -> Unit,
    onLock: () -> Unit,
    onSignOut: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    val shown = credentials.filter { c ->
        listOf(c.title, c.url, c.identity).any { it.contains(query, ignoreCase = true) }
    }

    Scaffold(
        topBar = {
            Header("Vault") {
                TextButton({ menu = true }) { Text("Menu", color = Color.White) }
                DropdownMenu(menu, { menu = false }) {
                    val biometric = if (biometricEnabled) "Disable biometric unlock" else "Enable biometric unlock"
                    listOf(
                        "Refresh" to onRefresh,
                        "Enable autofill" to onAutofill,
                        biometric to onToggleBiometric,
                        "Lock" to onLock,
                        "Sign out" to onSignOut,
                    ).forEach { (label, action) ->
                        DropdownMenuItem({ Text(label) }, { menu = false; action() })
                    }
                }
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAdd,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) { Text("Add") }
        },
        modifier = Modifier.imePadding(),
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            OutlinedTextField(
                query,
                { query = it },
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                label = { Text("Search") },
                singleLine = true,
            )
            Column(Modifier.padding(horizontal = 16.dp)) {
                if (busy) Text("Please wait")
                Message(message)
                if (unreadable > 0) {
                    Text("$unreadable entries cannot be decrypted with your current password.")
                }
                if (!busy && shown.isEmpty()) {
                    Text(if (query.isEmpty()) "Your vault is empty. Tap Add to store a password." else "Nothing found.")
                }
            }
            CredentialList(shown, onOpen, PaddingValues(bottom = 96.dp))
        }
    }
}

@Composable
fun CredentialList(credentials: List<Credential>, onClick: (Credential) -> Unit, padding: PaddingValues = PaddingValues()) {
    LazyColumn(contentPadding = padding) {
        items(credentials, key = { it.id }) { credential ->
            ListItem(
                headlineContent = { Text(nameOf(credential), fontWeight = FontWeight.Bold) },
                colors = ListItemDefaults.colors(containerColor = Color.White),
                supportingContent = { Text(credential.identity) },
                modifier = Modifier.clickable { onClick(credential) },
            )
            HorizontalDivider()
        }
    }
}

private fun nameOf(credential: Credential) =
    SiteMatcher.hostOf(credential.url) ?: credential.title.ifEmpty { credential.url }

@Composable
fun CredentialDialog(
    credential: Credential,
    onCopy: (label: String, value: String, sensitive: Boolean) -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit,
) {
    var revealed by remember { mutableStateOf(false) }
    var confirming by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(nameOf(credential)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (credential.title.isNotEmpty()) Text(credential.title)
                Text(credential.identity)
                Text(
                    if (revealed) highlightPassword(credential.secret) else AnnotatedString("••••••••••"),
                    fontFamily = SourceCodePro,
                )
                Row {
                    TextButton({ onCopy("Username", credential.identity, false) }) { Text("Copy username") }
                    TextButton({ revealed = !revealed }) { Text(if (revealed) "Hide" else "Show") }
                }
                TextButton({ onCopy("Password", credential.secret, true) }) { Text("Copy password") }
                if (confirming) Text("Delete this entry? This cannot be undone.", color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = { TextButton(onClose) { Text("Close") } },
        dismissButton = {
            TextButton({ if (confirming) onDelete() else confirming = true }) {
                Text(if (confirming) "Yes, delete" else "Delete", color = MaterialTheme.colorScheme.error)
            }
        },
    )
}

@Composable
fun AddScreen(message: String?, busy: Boolean, onSave: (String, String, String, String) -> Unit, onCancel: () -> Unit) {
    var url by rememberSaveable { mutableStateOf("") }
    var title by rememberSaveable { mutableStateOf("") }
    var identity by rememberSaveable { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }

    FormScreen("Add password") {
        Field(url, { url = it }, "Website", KeyboardType.Uri)
        Field(title, { title = it }, "Title (optional)")
        Field(identity, { identity = it }, "Username")
        Field(secret, { secret = it }, "Password", KeyboardType.Password)
        TextButton({ secret = PasswordGenerator.generate() }) { Text("Generate a password") }
        Message(message)
        Button(
            onClick = { onSave(if ("://" in url) url.trim() else "https://${url.trim()}", title, identity, secret) },
            enabled = !busy && url.isNotBlank() && secret.isNotEmpty(),
            shape = ControlShape,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Save") }
        TextButton(onCancel, Modifier.fillMaxWidth()) { Text("Cancel") }
    }
}

@Composable
fun Message(message: String?) {
    if (message != null) Text(message, color = MaterialTheme.colorScheme.error)
}

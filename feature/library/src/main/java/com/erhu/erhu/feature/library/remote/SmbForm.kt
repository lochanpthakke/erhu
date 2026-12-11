package com.erhu.erhu.feature.library.remote

import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.input.KeyboardType
import com.erhu.erhu.core.designsystem.component.*
import com.erhu.erhu.core.designsystem.foundation.Spacing

@Composable
internal fun SmbForm(
    state: SmbConnectionState,
    connect: (String, String, String, String, String) -> Unit,
    permissionDenied: () -> Unit,
) {
    var address by remember { mutableStateOf("") }
    var port by remember { mutableStateOf("445") }
    var account by remember { mutableStateOf("") }
    var domain by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    var requestingPermission by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val permission = "android.permission.ACCESS_LOCAL_NETWORK"
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        requestingPermission = false
        if (granted) connect(address, port, account, domain, password) else permissionDenied()
    }
    LaunchedEffect(state.added) { if (state.added > 0) { password = ""; visible = false } }
    val editable = !state.connecting && !requestingPermission
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        SectionHeading("Network share (SMB)")
        Column(Modifier.fillMaxWidth().groupSurface().padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            OutlinedTextField(address, {
                address = it
                val explicitPort = runCatching { java.net.URI(it.trim().replace(" ", "%20")).port }.getOrNull()
                if (explicitPort != null && explicitPort in 1..65535) port = explicitPort.toString()
            }, label = { Text("smb://host/share/folder") }, singleLine = true,
                enabled = editable, modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
            OutlinedTextField(port, { port = it }, label = { Text("Port") }, singleLine = true,
                enabled = editable, modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            OutlinedTextField(account, { account = it }, label = { Text("Username") }, singleLine = true,
                enabled = editable, modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(autoCorrectEnabled = false))
            OutlinedTextField(domain, { domain = it }, label = { Text("Domain (optional)") }, singleLine = true,
                enabled = editable, modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(autoCorrectEnabled = false))
            OutlinedTextField(password, { password = it }, label = { Text("Password") }, singleLine = true,
                enabled = editable, modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { visible = !visible }) {
                        Icon(if (visible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = if (visible) "Hide password" else "Show password")
                    }
                })
            Text("Songs in this folder and its subfolders will appear in your library.")
            if (state.connecting) {
                ProgressBar()
                Text(state.progress, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            ActionButton(text = if (state.connecting) "Connecting…" else "Connect and index folder", primary = true,
                enabled = editable && address.isNotBlank() && account.isNotBlank() && password.isNotEmpty(),
                onClick = {
                    if (Build.VERSION.SDK_INT >= 37 && context.checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
                        requestingPermission = true
                        request.launch(permission)
                    } else connect(address, port, account, domain, password)
                })
        }
    }
}

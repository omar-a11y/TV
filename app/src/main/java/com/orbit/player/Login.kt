package com.orbit.player

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Accepts a plain server address, or a full M3U / player_api link
 * (username and password are then read from the link).
 */
fun buildAccount(server: String, user: String, pass: String): Account {
    val raw = server.trim()
    val uri = Uri.parse(if (raw.startsWith("http://") || raw.startsWith("https://")) raw else "http://$raw")
    val qUser = uri.getQueryParameter("username")
    val qPass = uri.getQueryParameter("password")
    val base = "${uri.scheme}://${uri.encodedAuthority}"
    return Account(base, (qUser ?: user).trim(), (qPass ?: pass).trim())
}

@Composable
fun LoginScreen(initial: Account?, busy: Boolean, error: String?, onConnect: (Account) -> Unit) {
    var server by remember { mutableStateOf(initial?.server ?: "") }
    var user by remember { mutableStateOf(initial?.user ?: "") }
    var pass by remember { mutableStateOf(initial?.pass ?: "") }
    val linkHasLogin = server.contains("username=") && server.contains("password=")
    val ready = server.isNotBlank() && (linkHasLogin || (user.isNotBlank() && pass.isNotBlank()))

    Column(
        Modifier
            .fillMaxSize()
            .background(C.Bg)
            .safeDrawingPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Orbit", color = C.Accent, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text("Add your server", color = C.Text, fontSize = 34.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold)
        Text(
            "Enter the login your IPTV provider gave you. You can also paste your full M3U link in Server URL.",
            color = C.Muted, fontSize = 16.sp, lineHeight = 22.sp,
        )
        Field("Server URL", server, { server = it }, hint = "http://server-address:port", type = KeyboardType.Uri)
        Field("Username", user, { user = it })
        Field("Password", pass, { pass = it }, password = true)
        if (error != null) Text(error, color = C.Bad, fontSize = 15.sp)
        Button(
            onClick = { onConnect(buildAccount(server, user, pass)) },
            enabled = ready && !busy,
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(14.dp),
        ) {
            if (busy) CircularProgressIndicator(Modifier.size(22.dp), color = C.Bg, strokeWidth = 2.dp)
            else Text("Connect", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        }
        Text("Your login is saved on this phone only.", color = C.Muted, fontSize = 14.sp)
    }
}

@Composable
private fun Field(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    hint: String = "",
    type: KeyboardType = KeyboardType.Text,
    password: Boolean = false,
) {
    var show by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        placeholder = { if (hint.isNotEmpty()) Text(hint) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else type),
        visualTransformation = if (password && !show) PasswordVisualTransformation() else VisualTransformation.None,
        trailingIcon = if (password) {
            { TextButton(onClick = { show = !show }) { Text(if (show) "Hide" else "Show") } }
        } else null,
    )
}

package com.hmaya.guard.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.hmaya.guard.R
import com.hmaya.guard.ui.PinMessage
import com.hmaya.guard.ui.components.PinField
import com.hmaya.guard.ui.components.PinMessageText
import com.hmaya.guard.ui.components.ShieldHeader
import com.hmaya.guard.ui.components.StatusBanner

@Composable
fun LoadingScreen() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

/** First launch: the parent chooses the PIN that protects every setting. */
@Composable
fun CreatePinScreen(message: PinMessage?, busy: Boolean, onCreate: (pin: String, confirmation: String) -> Unit) {
    var pin by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    val submit: () -> Unit = { onCreate(pin, confirmation) }

    Scaffold { padding ->
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
        ) {
            ShieldHeader(title = stringResource(R.string.create_pin_title))
            Text(stringResource(R.string.create_pin_intro), style = MaterialTheme.typography.bodyLarge)
            PinField(pin, { pin = it }, stringResource(R.string.pin_label), imeAction = ImeAction.Next)
            PinField(confirmation, { confirmation = it }, stringResource(R.string.pin_confirm_label), onDone = submit)
            PinMessageText(message)
            Button(onClick = submit, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.create_pin_button))
            }
        }
    }
}

/** What a child sees when opening the app: the protection state and a PIN prompt. */
@Composable
fun LockScreen(
    protectionOk: Boolean,
    message: PinMessage?,
    busy: Boolean,
    onUnlock: (String) -> Unit,
) {
    var pin by remember { mutableStateOf("") }
    val submit: () -> Unit = {
        onUnlock(pin)
        pin = ""
    }

    Scaffold { padding ->
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
        ) {
            ShieldHeader(title = stringResource(R.string.lock_title))
            StatusBanner(
                ok = protectionOk,
                text = stringResource(if (protectionOk) R.string.lock_status_on else R.string.lock_status_off),
            )
            PinField(pin, { pin = it }, stringResource(R.string.pin_label), onDone = submit)
            PinMessageText(message)
            Button(onClick = submit, enabled = !busy && pin.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.unlock_button))
            }
        }
    }
}

/** Full-screen page shown by the guard when something is blocked. */
@Composable
fun BlockedScreen(onLeave: () -> Unit) {
    Scaffold { padding ->
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(32.dp),
        ) {
            ShieldHeader(title = stringResource(R.string.blocked_title), subtitle = stringResource(R.string.blocked_text))
            Button(onClick = onLeave, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.blocked_button))
            }
        }
    }
}

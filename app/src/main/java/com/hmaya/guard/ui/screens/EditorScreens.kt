package com.hmaya.guard.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.hmaya.guard.R
import com.hmaya.guard.data.InstalledApp
import com.hmaya.guard.ui.PinMessage
import com.hmaya.guard.ui.components.PinField
import com.hmaya.guard.ui.components.PinMessageText

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SubPage(title: String, onBack: () -> Unit, content: @Composable (PaddingValues) -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.back))
                    }
                },
            )
        },
        content = content,
    )
}

/** Generic editor for sites and keywords. [onAdd] returns false when the input is invalid. */
@Composable
fun ListEditorScreen(
    title: String,
    hint: String,
    invalidInputMessage: String,
    entries: Set<String>,
    onAdd: (String) -> Boolean,
    onRemove: (String) -> Unit,
    onBack: () -> Unit,
) {
    var input by remember { mutableStateOf("") }
    var invalid by remember { mutableStateOf(false) }
    val submit: () -> Unit = {
        if (onAdd(input)) {
            input = ""
        } else {
            invalid = true
        }
    }

    SubPage(title, onBack) { padding ->
        Column(modifier = Modifier.padding(padding).imePadding().padding(horizontal = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = input,
                    onValueChange = {
                        input = it
                        invalid = false
                    },
                    label = { Text(hint) },
                    isError = invalid,
                    supportingText = { if (invalid) Text(invalidInputMessage) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier.weight(1f),
                )
                Button(onClick = submit, enabled = input.isNotBlank()) { Text(stringResource(R.string.add)) }
            }
            if (entries.isEmpty()) {
                Text(
                    stringResource(R.string.empty_list),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(vertical = 24.dp),
                )
            }
            LazyColumn(contentPadding = PaddingValues(bottom = 32.dp)) {
                items(entries.sorted(), key = { it }) { entry ->
                    ListItem(
                        headlineContent = { Text(entry) },
                        trailingContent = {
                            IconButton(onClick = { onRemove(entry) }) {
                                Icon(painterResource(R.drawable.ic_delete), contentDescription = stringResource(R.string.remove))
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun AppPickerScreen(
    apps: List<InstalledApp>?,
    blocked: Set<String>,
    onLoad: () -> Unit,
    onToggle: (packageName: String, blocked: Boolean) -> Unit,
    onBack: () -> Unit,
) {
    LaunchedEffect(Unit) { onLoad() }
    SubPage(stringResource(R.string.list_blocked_apps), onBack) { padding ->
        if (apps == null) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else {
            AppList(apps, blocked, onToggle, Modifier.padding(padding))
        }
    }
}

@Composable
private fun AppList(
    apps: List<InstalledApp>,
    blocked: Set<String>,
    onToggle: (packageName: String, blocked: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(modifier = modifier, contentPadding = PaddingValues(bottom = 32.dp)) {
        item {
            Text(
                stringResource(R.string.apps_hint),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(16.dp),
            )
        }
        items(apps, key = { it.packageName }) { app ->
            val isBlocked = app.packageName in blocked
            ListItem(
                headlineContent = { Text(app.label) },
                supportingContent = { Text(app.packageName, style = MaterialTheme.typography.bodySmall) },
                trailingContent = { Checkbox(checked = isBlocked, onCheckedChange = null) },
                modifier = Modifier.toggleable(
                    value = isBlocked,
                    role = Role.Checkbox,
                    onValueChange = { onToggle(app.packageName, it) },
                ),
            )
        }
    }
}

@Composable
fun ChangePinScreen(
    message: PinMessage?,
    busy: Boolean,
    onSave: (pin: String, confirmation: String) -> Unit,
    onBack: () -> Unit,
) {
    var pin by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    val submit: () -> Unit = { onSave(pin, confirmation) }

    SubPage(stringResource(R.string.change_pin), onBack) { padding ->
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.padding(padding).imePadding().padding(16.dp).fillMaxWidth(),
        ) {
            PinField(pin, { pin = it }, stringResource(R.string.new_pin_label), imeAction = ImeAction.Next)
            PinField(confirmation, { confirmation = it }, stringResource(R.string.pin_confirm_label), onDone = submit)
            PinMessageText(message)
            Button(onClick = submit, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.save))
            }
        }
    }
}

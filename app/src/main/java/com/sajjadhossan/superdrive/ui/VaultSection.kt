package com.sajjadhossan.superdrive.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sajjadhossan.superdrive.R
import com.sajjadhossan.superdrive.vault.PasswordGenerator
import com.sajjadhossan.superdrive.vault.Totp
import com.sajjadhossan.superdrive.vault.VaultEntry
import kotlinx.coroutines.delay
import androidx.compose.ui.res.stringResource

@Composable
fun VaultSection() {
    val context = LocalContext.current
    val viewModel: VaultViewModel = viewModel(factory = VaultViewModel.factory(context))
    val state by viewModel.uiState.collectAsState()

    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.vault_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { viewModel.showGenerator(true) }) {
                Text(stringResource(R.string.vault_generate))
            }
            IconButton(onClick = viewModel::startCreate) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.vault_add))
            }
        }
        Spacer(Modifier.height(8.dp))
        when {
            state.loading -> CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
            state.entries.isEmpty() -> Text(
                stringResource(R.string.vault_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            else -> state.entries.forEach { entry ->
                VaultRow(entry = entry, onClick = { viewModel.select(entry) })
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    state.selected?.let { entry ->
        EntryDetailDialog(
            entry = entry,
            onClose = { viewModel.select(null) },
            onEdit = { viewModel.startEdit(entry) },
            onDelete = { viewModel.delete(entry) },
        )
    }
    if (state.creating || state.editing != null) {
        EntryEditorDialog(
            initial = state.editing,
            onDismiss = viewModel::cancelEditor,
            onSave = viewModel::save,
        )
    }
    if (state.generatorVisible) {
        GeneratorDialog(onDismiss = { viewModel.showGenerator(false) })
    }
}

@Composable
private fun VaultRow(entry: VaultEntry, onClick: () -> Unit) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Default.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    entry.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (entry.username.isNotBlank()) {
                    Text(
                        entry.username,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (entry.totpSecret.isNotBlank()) {
                Text("TOTP", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
            }
        }
    }
}

@Composable
private fun EntryDetailDialog(
    entry: VaultEntry,
    onClose: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Dialog(onDismissRequest = onClose) {
        Surface(shape = RoundedCornerShape(24.dp), tonalElevation = 6.dp) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 560.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
            ) {
                Text(entry.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                if (entry.username.isNotBlank()) DetailField(stringResource(R.string.vault_username), entry.username)
                if (entry.password.isNotBlank()) DetailField(stringResource(R.string.vault_password), entry.password, secret = true)
                if (entry.totpSecret.isNotBlank()) TotpBlock(entry.totpSecret)
                if (entry.url.isNotBlank()) DetailField(stringResource(R.string.vault_url), entry.url)
                if (entry.notes.isNotBlank()) DetailField(stringResource(R.string.vault_notes), entry.notes)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = onDelete) {
                        Text(stringResource(R.string.vault_delete), color = MaterialTheme.colorScheme.error)
                    }
                    TextButton(onClick = onEdit) { Text(stringResource(R.string.vault_edit)) }
                    TextButton(onClick = onClose) { Text(stringResource(R.string.vault_close)) }
                }
            }
        }
    }
}

@Composable
private fun DetailField(label: String, value: String, secret: Boolean = false) {
    val clipboard = LocalClipboardManager.current
    var visible by remember { mutableStateOf(!secret) }
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                if (visible) value else "••••••••",
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = if (secret) FontFamily.Monospace else null,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (secret) {
            TextButton(onClick = { visible = !visible }) {
                Text(stringResource(if (visible) R.string.hide else R.string.show))
            }
        }
        TextButton(onClick = { clipboard.setText(AnnotatedString(value)) }) {
            Text(stringResource(R.string.vault_copy))
        }
    }
}

@Composable
private fun TotpBlock(secret: String) {
    val clipboard = LocalClipboardManager.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(secret) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }
    val code = Totp.generate(secret, now)
    val remaining = Totp.secondsRemaining(now)
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(
            stringResource(R.string.vault_totp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (code == null) {
            Text(stringResource(R.string.vault_totp_invalid), color = MaterialTheme.colorScheme.error)
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    code.chunked(3).joinToString(" "),
                    style = MaterialTheme.typography.headlineSmall,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { clipboard.setText(AnnotatedString(code)) }) {
                    Text(stringResource(R.string.vault_copy))
                }
            }
            LinearProgressIndicator(
                progress = { remaining / 30f },
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                stringResource(R.string.vault_seconds, remaining),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun EntryEditorDialog(
    initial: VaultEntry?,
    onDismiss: () -> Unit,
    onSave: (VaultEntry) -> Unit,
) {
    var title by remember(initial) { mutableStateOf(initial?.title.orEmpty()) }
    var username by remember(initial) { mutableStateOf(initial?.username.orEmpty()) }
    var password by remember(initial) { mutableStateOf(initial?.password.orEmpty()) }
    var totp by remember(initial) { mutableStateOf(initial?.totpSecret.orEmpty()) }
    var url by remember(initial) { mutableStateOf(initial?.url.orEmpty()) }
    var notes by remember(initial) { mutableStateOf(initial?.notes.orEmpty()) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(24.dp), tonalElevation = 6.dp) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 560.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
            ) {
                Text(
                    stringResource(if (initial == null) R.string.vault_new_entry else R.string.vault_edit_entry),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.vault_title_field)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text(stringResource(R.string.vault_username)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(stringResource(R.string.vault_password)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(onClick = { password = PasswordGenerator.generate(20) }) {
                    Text(stringResource(R.string.vault_generate))
                }
                OutlinedTextField(
                    value = totp,
                    onValueChange = { totp = it },
                    label = { Text(stringResource(R.string.vault_totp_secret)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text(stringResource(R.string.vault_url)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(stringResource(R.string.vault_notes)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.vault_cancel)) }
                    TextButton(
                        onClick = {
                            onSave(
                                VaultEntry(
                                    id = initial?.id ?: java.util.UUID.randomUUID().toString(),
                                    title = title.trim(),
                                    username = username.trim(),
                                    password = password,
                                    totpSecret = totp.trim().replace(" ", ""),
                                    url = url.trim(),
                                    notes = notes.trim(),
                                    updatedAt = System.currentTimeMillis(),
                                ),
                            )
                        },
                        enabled = title.isNotBlank(),
                    ) { Text(stringResource(R.string.vault_save)) }
                }
            }
        }
    }
}

@Composable
private fun GeneratorDialog(onDismiss: () -> Unit) {
    var length by remember { mutableIntStateOf(20) }
    var lowercase by remember { mutableStateOf(true) }
    var uppercase by remember { mutableStateOf(true) }
    var digits by remember { mutableStateOf(true) }
    var symbols by remember { mutableStateOf(true) }
    var generated by remember { mutableStateOf(PasswordGenerator.generate(20)) }
    val clipboard = LocalClipboardManager.current

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(24.dp), tonalElevation = 6.dp) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 560.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
            ) {
                Text(
                    stringResource(R.string.vault_generator_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    generated.ifEmpty { " " },
                    style = MaterialTheme.typography.bodyLarge,
                    fontFamily = FontFamily.Monospace,
                )
                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = { clipboard.setText(AnnotatedString(generated)) }) {
                        Text(stringResource(R.string.vault_copy))
                    }
                    TextButton(onClick = {
                        generated = PasswordGenerator.generate(length, lowercase, uppercase, digits, symbols)
                    }) { Text(stringResource(R.string.vault_regenerate)) }
                }
                Text(
                    stringResource(R.string.vault_length, length),
                    style = MaterialTheme.typography.labelMedium,
                )
                Slider(
                    value = length.toFloat(),
                    onValueChange = { length = it.toInt() },
                    valueRange = 8f..64f,
                    onValueChangeFinished = {
                        generated = PasswordGenerator.generate(length, lowercase, uppercase, digits, symbols)
                    },
                )
                OptionRow(stringResource(R.string.vault_lowercase), lowercase) { lowercase = it }
                OptionRow(stringResource(R.string.vault_uppercase), uppercase) { uppercase = it }
                OptionRow(stringResource(R.string.vault_digits), digits) { digits = it }
                OptionRow(stringResource(R.string.vault_symbols), symbols) { symbols = it }
                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.vault_close)) }
                }
            }
        }
    }
}

@Composable
private fun OptionRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable { onChange(!checked) },
    ) {
        Checkbox(checked = checked, onCheckedChange = onChange)
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}

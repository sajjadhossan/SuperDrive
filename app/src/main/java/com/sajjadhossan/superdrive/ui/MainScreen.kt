package com.sajjadhossan.superdrive.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sajjadhossan.superdrive.R
import com.sajjadhossan.superdrive.auth.ApiCredentialsStore
import com.sajjadhossan.superdrive.auth.AuthUiState

@Composable
fun MainScreen(viewModel: AuthViewModel = viewModel()) {
    val auth = viewModel.telegramAuth
    val state by auth.state.collectAsState()
    val error by auth.error.collectAsState()
    val accountName by auth.accountName.collectAsState()

    val background = Brush.verticalGradient(
        colors = listOf(
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
            MaterialTheme.colorScheme.background,
            MaterialTheme.colorScheme.background,
        ),
    )

    Box(Modifier.fillMaxSize().background(background)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BrandHeader()
            Spacer(Modifier.height(28.dp))
            ElevatedCard(
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(Modifier.fillMaxWidth().padding(24.dp)) {
                    when (state) {
                        is AuthUiState.Starting -> StartingContent()
                        is AuthUiState.NeedsCredentials -> CredentialsForm(onSave = auth::saveCredentials)
                        is AuthUiState.WaitPhone -> PhoneForm(onSubmit = auth::submitPhoneNumber)
                        is AuthUiState.WaitCode -> CodeForm(onSubmit = auth::submitCode)
                        is AuthUiState.WaitPassword -> PasswordForm(onSubmit = auth::submitPassword)
                        is AuthUiState.Ready -> Column {
                            ReadyContent(accountName = accountName, onLogout = auth::logOut)
                            Spacer(Modifier.height(20.dp))
                            BackupSection(auth = auth)
                            Spacer(Modifier.height(20.dp))
                            RestoreSection(auth = auth)
                        }
                    }
                }
            }
            if (error != null) {
                Spacer(Modifier.height(16.dp))
                ErrorBanner(message = error.orEmpty())
            }
        }
    }
}

@Composable
private fun BrandHeader() {
    Box(
        modifier = Modifier
            .size(72.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.linearGradient(
                    listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Default.Send, contentDescription = null, tint = Color.White, modifier = Modifier.size(34.dp))
    }
    Spacer(Modifier.height(16.dp))
    Text(
        stringResource(R.string.app_name),
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Bold,
    )
    Spacer(Modifier.height(4.dp))
    Text(
        stringResource(R.string.auth_tagline),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun StepTitle(title: Int, subtitle: Int) {
    Text(
        stringResource(title),
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.SemiBold,
    )
    Spacer(Modifier.height(6.dp))
    Text(
        stringResource(subtitle),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(20.dp))
}

@Composable
private fun StartingContent() {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator(modifier = Modifier.size(36.dp), strokeWidth = 3.dp)
        Spacer(Modifier.height(16.dp))
        Text(
            stringResource(R.string.auth_starting),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun CredentialsForm(onSave: (Int, String) -> Unit) {
    var apiId by rememberSaveable { mutableStateOf("") }
    var apiHash by rememberSaveable { mutableStateOf("") }
    val valid = ApiCredentialsStore.isValidApiId(apiId) && ApiCredentialsStore.isValidApiHash(apiHash)

    Text(
        stringResource(R.string.credentials_title),
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.SemiBold,
    )
    Spacer(Modifier.height(6.dp))
    Text(
        stringResource(R.string.credentials_hint),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(20.dp))
    OutlinedTextField(
        value = apiId,
        onValueChange = { apiId = it.filter(Char::isDigit) },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.api_id)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        shape = RoundedCornerShape(12.dp),
    )
    Spacer(Modifier.height(12.dp))
    OutlinedTextField(
        value = apiHash,
        onValueChange = { apiHash = it },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.api_hash)) },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
    )
    Spacer(Modifier.height(20.dp))
    PrimaryButton(
        text = stringResource(R.string.save),
        enabled = valid,
        busy = false,
        onClick = { onSave(apiId.toInt(), apiHash.trim()) },
    )
}

@Composable
private fun PhoneForm(onSubmit: (String) -> Unit) {
    var country by rememberSaveable { mutableStateOf(defaultCountry()) }
    var number by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val digits = number.filter(Char::isDigit)
    val fullNumber = "+${country.dialCode}$digits"
    val valid = Regex("^\\+[1-9]\\d{7,14}$").matches(fullNumber)

    StepTitle(R.string.phone_title, R.string.phone_subtitle)
    Row(verticalAlignment = Alignment.CenterVertically) {
        CountrySelector(
            country = country,
            modifier = Modifier.width(132.dp),
            onCountrySelected = { country = it },
        )
        Spacer(Modifier.width(8.dp))
        OutlinedTextField(
            value = digits,
            onValueChange = { number = it.filter(Char::isDigit).take(15 - country.dialCode.length) },
            modifier = Modifier.weight(1f),
            label = { Text(stringResource(R.string.phone_number_label)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            shape = RoundedCornerShape(12.dp),
        )
    }
    Spacer(Modifier.height(20.dp))
    PrimaryButton(
        text = stringResource(R.string.phone_submit),
        enabled = valid && !busy,
        busy = busy,
        onClick = {
            busy = true
            onSubmit(fullNumber)
        },
    )
}

@Composable
private fun CodeForm(onSubmit: (String) -> Unit) {
    var code by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    StepTitle(R.string.code_title, R.string.code_subtitle)
    OutlinedTextField(
        value = code,
        onValueChange = { code = it.filter(Char::isDigit).take(6) },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.code_hint)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        shape = RoundedCornerShape(12.dp),
    )
    Spacer(Modifier.height(20.dp))
    PrimaryButton(
        text = stringResource(R.string.code_submit),
        enabled = code.length >= 4 && !busy,
        busy = busy,
        onClick = {
            busy = true
            onSubmit(code)
        },
    )
}

@Composable
private fun PasswordForm(onSubmit: (String) -> Unit) {
    var password by rememberSaveable { mutableStateOf("") }
    var visible by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    StepTitle(R.string.password_title, R.string.password_subtitle)
    OutlinedTextField(
        value = password,
        onValueChange = { password = it },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.password_hint)) },
        singleLine = true,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        trailingIcon = {
            TextButton(onClick = { visible = !visible }) {
                Text(stringResource(if (visible) R.string.hide else R.string.show))
            }
        },
        shape = RoundedCornerShape(12.dp),
    )
    Spacer(Modifier.height(20.dp))
    PrimaryButton(
        text = stringResource(R.string.password_submit),
        enabled = password.isNotBlank() && !busy,
        busy = busy,
        onClick = {
            busy = true
            onSubmit(password)
        },
    )
}

@Composable
private fun ReadyContent(accountName: String?, onLogout: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val initial = accountName?.trim()?.firstOrNull()?.uppercase() ?: "?"
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                initial,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        Spacer(Modifier.height(12.dp))
        Icon(
            Icons.Default.CheckCircle,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.ready_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        if (!accountName.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                accountName,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(20.dp))
        OutlinedButton(onClick = onLogout, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
            Icon(Icons.Default.ExitToApp, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.logout))
        }
    }
}

@Composable
private fun ErrorBanner(message: String) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        shape = RoundedCornerShape(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Default.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
            )
            Spacer(Modifier.width(12.dp))
            Text(
                message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
        }
    }
}

@Composable
private fun PrimaryButton(text: String, enabled: Boolean, busy: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(52.dp),
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(),
    ) {
        if (busy) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onPrimary,
            )
        } else {
            Text(text, fontWeight = FontWeight.SemiBold)
        }
    }
}

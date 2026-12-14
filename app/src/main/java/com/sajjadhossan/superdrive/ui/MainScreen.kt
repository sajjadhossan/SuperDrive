package com.sajjadhossan.superdrive.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text = stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium)
        Spacer(modifier = Modifier.height(24.dp))
        when (state) {
            AuthUiState.Starting -> CircularProgressIndicator()
            AuthUiState.NeedsCredentials -> CredentialsForm(onSave = auth::saveCredentials)
            AuthUiState.WaitPhone -> PhoneForm(onSubmit = auth::submitPhoneNumber)
            AuthUiState.WaitCode -> CodeForm(onSubmit = auth::submitCode)
            AuthUiState.WaitPassword -> PasswordForm(onSubmit = auth::submitPassword)
            AuthUiState.Ready -> ReadyContent(accountName = accountName, onLogOut = auth::logOut)
        }
        error?.let { message ->
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = message,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun CredentialsForm(onSave: (Int, String) -> Unit) {
    var apiId by remember { mutableStateOf("") }
    var apiHash by remember { mutableStateOf("") }
    val apiIdIsValid = ApiCredentialsStore.isValidApiId(apiId)
    val apiHashIsValid = ApiCredentialsStore.isValidApiHash(apiHash)

    Text(
        text = stringResource(R.string.credentials_title),
        style = MaterialTheme.typography.titleMedium,
    )
    Spacer(modifier = Modifier.height(8.dp))
    Text(
        text = stringResource(R.string.credentials_hint),
        style = MaterialTheme.typography.bodySmall,
    )
    Spacer(modifier = Modifier.height(16.dp))
    OutlinedTextField(
        value = apiId,
        onValueChange = { apiId = it.filter(Char::isDigit) },
        label = { Text(stringResource(R.string.credentials_api_id)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(modifier = Modifier.height(8.dp))
    OutlinedTextField(
        value = apiHash,
        onValueChange = { apiHash = it.trim() },
        label = { Text(stringResource(R.string.credentials_api_hash)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(modifier = Modifier.height(16.dp))
    Button(
        onClick = { onSave(apiId.toInt(), apiHash) },
        enabled = apiIdIsValid && apiHashIsValid,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(R.string.credentials_save))
    }
}

@Composable
private fun PhoneForm(onSubmit: (String) -> Unit) {
    var phone by remember { mutableStateOf("+") }
    val phoneIsValid = phone.matches(Regex("^\\+[1-9]\\d{7,14}$"))

    Text(text = stringResource(R.string.phone_title), style = MaterialTheme.typography.titleMedium)
    Spacer(modifier = Modifier.height(16.dp))
    OutlinedTextField(
        value = phone,
        onValueChange = { phone = it.filter { character -> character.isDigit() || character == '+' } },
        label = { Text(stringResource(R.string.phone_hint)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(modifier = Modifier.height(16.dp))
    Button(
        onClick = { onSubmit(phone) },
        enabled = phoneIsValid,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(R.string.phone_submit))
    }
}

@Composable
private fun CodeForm(onSubmit: (String) -> Unit) {
    var code by remember { mutableStateOf("") }

    Text(text = stringResource(R.string.code_title), style = MaterialTheme.typography.titleMedium)
    Spacer(modifier = Modifier.height(16.dp))
    OutlinedTextField(
        value = code,
        onValueChange = { code = it.filter(Char::isDigit) },
        label = { Text(stringResource(R.string.code_hint)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(modifier = Modifier.height(16.dp))
    Button(
        onClick = { onSubmit(code) },
        enabled = code.isNotBlank(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(R.string.code_submit))
    }
}

@Composable
private fun PasswordForm(onSubmit: (String) -> Unit) {
    var password by remember { mutableStateOf("") }

    Text(
        text = stringResource(R.string.password_title),
        style = MaterialTheme.typography.titleMedium,
    )
    Spacer(modifier = Modifier.height(16.dp))
    OutlinedTextField(
        value = password,
        onValueChange = { password = it },
        label = { Text(stringResource(R.string.password_hint)) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(modifier = Modifier.height(16.dp))
    Button(
        onClick = { onSubmit(password) },
        enabled = password.isNotBlank(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(R.string.password_submit))
    }
}

@Composable
private fun ReadyContent(accountName: String?, onLogOut: () -> Unit) {
    Text(text = stringResource(R.string.ready_title), style = MaterialTheme.typography.titleMedium)
    accountName?.let { name ->
        Spacer(modifier = Modifier.height(8.dp))
        Text(text = name, style = MaterialTheme.typography.bodyLarge)
    }
    Spacer(modifier = Modifier.height(16.dp))
    Button(onClick = onLogOut, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.ready_logout))
    }
}

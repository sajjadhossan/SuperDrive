package com.sajjadhossan.superdrive.auth

sealed interface AuthUiState {
    data object Starting : AuthUiState
    data object NeedsCredentials : AuthUiState
    data object WaitPhone : AuthUiState
    data object WaitCode : AuthUiState
    data object WaitPassword : AuthUiState
    data object Ready : AuthUiState
}

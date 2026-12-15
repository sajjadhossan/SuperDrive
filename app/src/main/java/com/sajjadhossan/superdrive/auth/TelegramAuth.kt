package com.sajjadhossan.superdrive.auth

import android.content.Context
import android.os.Build
import com.sajjadhossan.superdrive.BuildConfig
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.TdlResult
import dev.g000sha256.tdl.dto.AuthorizationState
import dev.g000sha256.tdl.dto.AuthorizationStateReady
import dev.g000sha256.tdl.dto.AuthorizationStateWaitCode
import dev.g000sha256.tdl.dto.AuthorizationStateWaitPassword
import dev.g000sha256.tdl.dto.AuthorizationStateWaitPhoneNumber
import dev.g000sha256.tdl.dto.AuthorizationStateWaitTdlibParameters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

class TelegramAuth private constructor(private val appContext: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val client = TdlClient.create()
    private val credentialsStore = ApiCredentialsStore(appContext)

    private val _state = MutableStateFlow<AuthUiState>(AuthUiState.Starting)
    val state: StateFlow<AuthUiState> = _state.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _accountName = MutableStateFlow<String?>(null)
    val accountName: StateFlow<String?> = _accountName.asStateFlow()

    private val _accountPhone = MutableStateFlow<String?>(null)
    val accountPhone: StateFlow<String?> = _accountPhone.asStateFlow()

    private val _accountPhoto = MutableStateFlow<ByteArray?>(null)
    val accountPhoto: StateFlow<ByteArray?> = _accountPhoto.asStateFlow()

    private val _isPremium = MutableStateFlow(false)
    val isPremium: StateFlow<Boolean> = _isPremium.asStateFlow()

    private var started = false

    fun start() {
        if (started) {
            return
        }
        started = true
        scope.launch {
            // Subscribe before the first request: TDLib updates are not replayed.
            launch(start = CoroutineStart.UNDISPATCHED) {
                client.authorizationStateUpdates.collect { update ->
                    onAuthorizationState(update.authorizationState)
                }
            }
            client.getAuthorizationState()
        }
    }

    fun saveCredentials(apiId: Int, apiHash: String) {
        credentialsStore.save(apiId, apiHash)
        scope.launch { configureTdlib() }
    }

    fun submitPhoneNumber(phoneNumber: String) {
        scope.launch { runRequest { client.setAuthenticationPhoneNumber(phoneNumber, null) } }
    }

    fun submitCode(code: String) {
        scope.launch { runRequest { client.checkAuthenticationCode(code) } }
    }

    fun submitPassword(password: String) {
        scope.launch { runRequest { client.checkAuthenticationPassword(password) } }
    }

    fun logOut() {
        scope.launch {
            runRequest { client.logOut() }
            _accountName.value = null
            _accountPhone.value = null
            _accountPhoto.value = null
            _isPremium.value = false
        }
    }

    fun clearError() {
        _error.value = null
    }

    private suspend fun onAuthorizationState(state: AuthorizationState) {
        when (state) {
            is AuthorizationStateWaitTdlibParameters -> configureTdlib()
            is AuthorizationStateWaitPhoneNumber -> _state.value = AuthUiState.WaitPhone
            is AuthorizationStateWaitCode -> _state.value = AuthUiState.WaitCode
            is AuthorizationStateWaitPassword -> _state.value = AuthUiState.WaitPassword
            is AuthorizationStateReady -> {
                _state.value = AuthUiState.Ready
                loadAccount()
            }
            else -> Unit
        }
    }

    private suspend fun configureTdlib() {
        val credentials = credentialsStore.load()
        if (credentials == null) {
            _state.value = AuthUiState.NeedsCredentials
            return
        }
        val encryptionKey = try {
            SecureKeyStore.getTdlibDatabaseKey(appContext)
        } catch (exception: Exception) {
            _error.value = exception.message ?: exception.javaClass.simpleName
            return
        }
        val databaseDirectory = File(appContext.filesDir, "tdlib/database")
        val filesDirectory = File(appContext.filesDir, "tdlib/files")
        runRequest {
            client.setTdlibParameters(
                useTestDc = false,
                databaseDirectory = databaseDirectory.absolutePath,
                filesDirectory = filesDirectory.absolutePath,
                databaseEncryptionKey = encryptionKey,
                useFileDatabase = true,
                useChatInfoDatabase = true,
                useMessageDatabase = true,
                useSecretChats = false,
                apiId = credentials.apiId,
                apiHash = credentials.apiHash,
                systemLanguageCode = "en",
                deviceModel = Build.MODEL,
                systemVersion = Build.VERSION.RELEASE,
                applicationVersion = BuildConfig.VERSION_NAME,
            )
        }
    }

    private suspend fun loadAccount() {
        when (val result = client.getMe()) {
            is TdlResult.Success -> {
                val user = result.result
                _accountName.value =
                    listOf(user.firstName, user.lastName)
                        .filter { it.isNotBlank() }
                        .joinToString(" ")
                _accountPhone.value = user.phoneNumber.ifBlank { null }
                _isPremium.value = user.isPremium
                _accountPhoto.value = loadProfilePhoto(user.profilePhoto?.small)
            }
            is TdlResult.Failure -> _error.value = result.message
        }
    }

    private suspend fun loadProfilePhoto(file: dev.g000sha256.tdl.dto.File?): ByteArray? {
        if (file == null || file.id == 0) return null
        val local = if (file.local.isDownloadingCompleted) {
            file.local
        } else {
            when (val result = client.downloadFile(file.id, 1, 0, 0, true)) {
                is TdlResult.Success -> result.result.local
                is TdlResult.Failure -> return null
            }
        }
        val path = local.path
        if (path.isBlank()) return null
        return runCatching { File(path).readBytes() }.getOrNull()
    }

    private suspend fun runRequest(block: suspend () -> TdlResult<*>) {
        when (val result = block()) {
            is TdlResult.Success -> _error.value = null
            is TdlResult.Failure ->
                _error.value = result.message.ifBlank { "TDLib error ${result.code}" }
        }
    }

    companion object {
        @Volatile
        private var instance: TelegramAuth? = null

        /** One TDLib client per process; the UI and the backup worker share it. */
        fun getInstance(context: Context): TelegramAuth =
            instance ?: synchronized(this) {
                instance ?: TelegramAuth(context.applicationContext).also { instance = it }
            }
    }
}

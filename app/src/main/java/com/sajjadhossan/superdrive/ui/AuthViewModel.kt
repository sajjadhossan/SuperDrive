package com.sajjadhossan.superdrive.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.sajjadhossan.superdrive.auth.TelegramAuth

class AuthViewModel(application: Application) : AndroidViewModel(application) {

    val telegramAuth = TelegramAuth.getInstance(application)

    init {
        telegramAuth.start()
    }
}

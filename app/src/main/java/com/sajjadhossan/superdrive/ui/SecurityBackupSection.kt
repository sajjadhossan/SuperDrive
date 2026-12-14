package com.sajjadhossan.superdrive.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sajjadhossan.superdrive.R
import com.sajjadhossan.superdrive.auth.TelegramAuth

@Composable
fun SecurityBackupSection(auth: TelegramAuth) {
    val context = LocalContext.current
    val viewModel: SecurityBackupViewModel =
        viewModel(factory = SecurityBackupViewModel.factory(context, auth))
    val state by viewModel.uiState.collectAsState()

    Column(Modifier.fillMaxWidth()) {
        Text(
            stringResource(R.string.security_backup_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(R.string.security_backup_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = viewModel::backup,
                enabled = !state.busy,
                shape = RoundedCornerShape(12.dp),
            ) {
                Text(stringResource(R.string.security_backup_button))
            }
            OutlinedButton(
                onClick = viewModel::restore,
                enabled = !state.busy,
                shape = RoundedCornerShape(12.dp),
            ) {
                Text(stringResource(R.string.security_restore_button))
            }
            if (state.busy) {
                Spacer(Modifier.width(4.dp))
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp).align(Alignment.CenterVertically),
                    strokeWidth = 2.dp,
                )
            }
        }
        state.backedUp?.let { count ->
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.security_backup_done, count),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.secondary,
            )
        }
        state.restored?.let { count ->
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.security_restore_done, count),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.secondary,
            )
        }
        state.error?.let { message ->
            Spacer(Modifier.height(8.dp))
            Text(
                message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

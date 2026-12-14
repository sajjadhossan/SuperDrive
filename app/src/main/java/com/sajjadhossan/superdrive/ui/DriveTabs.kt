package com.sajjadhossan.superdrive.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sajjadhossan.superdrive.R
import com.sajjadhossan.superdrive.auth.TelegramAuth

@Composable
fun DriveTabs(auth: TelegramAuth) {
    var selected by rememberSaveable { mutableIntStateOf(0) }
    val tabs = listOf(R.string.tab_backup, R.string.tab_gallery, R.string.tab_files)
    TabRow(selectedTabIndex = selected, modifier = Modifier.fillMaxWidth()) {
        tabs.forEachIndexed { position, label ->
            Tab(
                selected = selected == position,
                onClick = { selected = position },
                text = { Text(stringResource(label)) },
            )
        }
    }
    Spacer(Modifier.height(16.dp))
    when (selected) {
        0 -> BackupSection(auth = auth)
        1 -> GallerySection(auth = auth)
        else -> RestoreSection(auth = auth)
    }
}

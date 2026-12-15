package com.sajjadhossan.superdrive.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sajjadhossan.superdrive.R
import com.sajjadhossan.superdrive.auth.TelegramAuth

private enum class DriveRoute { Home, Backup, Gallery, Files, Vault, Notes, Security }

@Composable
fun DriveApp(auth: TelegramAuth, accountName: String?, onLogout: () -> Unit) {
    var routeIndex by rememberSaveable { mutableIntStateOf(0) }
    val route = DriveRoute.entries[routeIndex]
    BackHandler(enabled = route != DriveRoute.Home) { routeIndex = 0 }

    val background = Brush.verticalGradient(
        colors = listOf(
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
            MaterialTheme.colorScheme.background,
            MaterialTheme.colorScheme.background,
        ),
    )

    Box(Modifier.fillMaxSize().background(background)) {
        when (route) {
            DriveRoute.Home -> HomeContent(
                accountName = accountName,
                onLogout = onLogout,
                onOpen = { routeIndex = it.ordinal },
            )
            DriveRoute.Backup -> FeatureScreen(
                title = stringResource(R.string.home_backup_title),
                onBack = { routeIndex = 0 },
            ) {
                BackupSection(auth = auth)
                Spacer(Modifier.height(20.dp))
                RestoreSection(auth = auth)
            }
            DriveRoute.Gallery -> FeatureScreen(
                title = stringResource(R.string.home_gallery_title),
                onBack = { routeIndex = 0 },
            ) { GallerySection(auth = auth) }
            DriveRoute.Files -> FeatureScreen(
                title = stringResource(R.string.home_files_title),
                onBack = { routeIndex = 0 },
            ) { FileBrowserSection() }
            DriveRoute.Notes -> FeatureScreen(
                title = stringResource(R.string.home_notes_title),
                onBack = { routeIndex = 0 },
            ) { NotesSection() }
            DriveRoute.Security -> FeatureScreen(
                title = stringResource(R.string.home_security_title),
                onBack = { routeIndex = 0 },
            ) { SecurityBackupSection(auth = auth) }
            DriveRoute.Vault -> FeatureScreen(
                title = stringResource(R.string.home_vault_title),
                onBack = { routeIndex = 0 },
            ) { VaultSection() }
        }
    }
}

@Composable
private fun HomeContent(accountName: String?, onLogout: () -> Unit, onOpen: (DriveRoute) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val initial = accountName?.trim()?.firstOrNull()?.uppercase() ?: "?"
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    initial,
                    color = MaterialTheme.colorScheme.onPrimary,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    accountName ?: stringResource(R.string.home_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onLogout) {
                Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = stringResource(R.string.logout))
            }
        }
        Spacer(Modifier.height(24.dp))
        Text(
            stringResource(R.string.home_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        FeatureTile(
            glyph = "☁️",
            title = stringResource(R.string.home_backup_title),
            description = stringResource(R.string.home_backup_desc),
        ) { onOpen(DriveRoute.Backup) }
        Spacer(Modifier.height(12.dp))
        FeatureTile(
            glyph = "🖼️",
            title = stringResource(R.string.home_gallery_title),
            description = stringResource(R.string.home_gallery_desc),
        ) { onOpen(DriveRoute.Gallery) }
        Spacer(Modifier.height(12.dp))
        FeatureTile(
            glyph = "📁",
            title = stringResource(R.string.home_files_title),
            description = stringResource(R.string.home_files_desc),
        ) { onOpen(DriveRoute.Files) }
        Spacer(Modifier.height(12.dp))
        FeatureTile(
            glyph = "🔐",
            title = stringResource(R.string.home_vault_title),
            description = stringResource(R.string.home_vault_desc),
        ) { onOpen(DriveRoute.Vault) }
        Spacer(Modifier.height(12.dp))
        FeatureTile(
            glyph = "🗒️",
            title = stringResource(R.string.home_notes_title),
            description = stringResource(R.string.home_notes_desc),
        ) { onOpen(DriveRoute.Notes) }
        Spacer(Modifier.height(12.dp))
        FeatureTile(
            glyph = "☁️",
            title = stringResource(R.string.home_security_title),
            description = stringResource(R.string.home_security_desc),
        ) { onOpen(DriveRoute.Security) }
    }
}

@Composable
private fun FeatureTile(glyph: String, title: String, description: String, onClick: () -> Unit) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Text(glyph, fontSize = 22.sp)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun FeatureScreen(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
            }
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
        ) {
            content()
        }
    }
}

package com.sajjadhossan.superdrive.ui

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sajjadhossan.superdrive.R
import com.sajjadhossan.superdrive.auth.TelegramAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private enum class DriveRoute { Home, Backup, Gallery, Files, Vault, Notes, Security, Settings }

private val bottomRoutes = listOf(
    DriveRoute.Home to R.string.nav_home,
    DriveRoute.Gallery to R.string.home_gallery_title,
    DriveRoute.Files to R.string.home_files_title,
    DriveRoute.Settings to R.string.home_settings_title,
)

private fun glyphFor(route: DriveRoute): String = when (route) {
    DriveRoute.Home -> "🏠"
    DriveRoute.Backup -> "☁️"
    DriveRoute.Gallery -> "🖼️"
    DriveRoute.Files -> "📁"
    DriveRoute.Vault -> "🔐"
    DriveRoute.Notes -> "🗒️"
    DriveRoute.Security -> "🔒"
    DriveRoute.Settings -> "⚙️"
}

@Composable
private fun titleFor(route: DriveRoute): String = stringResource(
    when (route) {
        DriveRoute.Home -> R.string.app_name
        DriveRoute.Backup -> R.string.home_backup_title
        DriveRoute.Gallery -> R.string.home_gallery_title
        DriveRoute.Files -> R.string.home_files_title
        DriveRoute.Vault -> R.string.home_vault_title
        DriveRoute.Notes -> R.string.home_notes_title
        DriveRoute.Security -> R.string.home_security_title
        DriveRoute.Settings -> R.string.home_settings_title
    },
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DriveApp(
    auth: TelegramAuth,
    accountName: String?,
    accountPhone: String?,
    accountPhoto: ByteArray?,
    isPremium: Boolean,
    onLogout: () -> Unit,
) {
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
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = { Text(titleFor(route), fontWeight = FontWeight.SemiBold) },
                    navigationIcon = {
                        if (route != DriveRoute.Home) {
                            IconButton(onClick = { routeIndex = 0 }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                )
            },
            bottomBar = {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    bottomRoutes.forEach { (target, labelRes) ->
                        NavigationBarItem(
                            selected = route == target,
                            onClick = { routeIndex = target.ordinal },
                            icon = { Text(glyphFor(target), fontSize = 18.sp) },
                            label = { Text(stringResource(labelRes)) },
                        )
                    }
                }
            },
        ) { innerPadding ->
            AnimatedContent(
                targetState = route,
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                transitionSpec = {
                    (fadeIn(tween(220)) + slideInHorizontally(tween(220)) { it / 10 })
                        .togetherWith(fadeOut(tween(140)))
                },
                label = "drive-route",
            ) { current ->
                when (current) {
                    DriveRoute.Home -> HomeContent(
                        accountName = accountName,
                        accountPhone = accountPhone,
                        accountPhoto = accountPhoto,
                        isPremium = isPremium,
                        onLogout = onLogout,
                        onOpen = { routeIndex = it.ordinal },
                    )
                    DriveRoute.Backup -> FeatureScreen {
                        BackupSection(auth = auth)
                        Spacer(Modifier.height(20.dp))
                        RestoreSection(auth = auth)
                    }
                    DriveRoute.Gallery -> FeatureScreen { GallerySection(auth = auth) }
                    DriveRoute.Files -> FeatureScreen { FileBrowserSection() }
                    DriveRoute.Notes -> FeatureScreen { NotesSection() }
                    DriveRoute.Security -> FeatureScreen { SecurityBackupSection(auth = auth) }
                    DriveRoute.Vault -> FeatureScreen { VaultSection() }
                    DriveRoute.Settings -> FeatureScreen {
                        SettingsSection(auth = auth, onLogout = onLogout)
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeContent(
    accountName: String?,
    accountPhone: String?,
    accountPhoto: ByteArray?,
    isPremium: Boolean,
    onLogout: () -> Unit,
    onOpen: (DriveRoute) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
    ) {
        ProfileCard(
            accountName = accountName,
            accountPhone = accountPhone,
            accountPhoto = accountPhoto,
            isPremium = isPremium,
            onLogout = onLogout,
        )
        Spacer(Modifier.height(24.dp))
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
        Spacer(Modifier.height(12.dp))
        FeatureTile(
            glyph = "⚙️",
            title = stringResource(R.string.home_settings_title),
            description = stringResource(R.string.home_settings_desc),
        ) { onOpen(DriveRoute.Settings) }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun ProfileCard(
    accountName: String?,
    accountPhone: String?,
    accountPhoto: ByteArray?,
    isPremium: Boolean,
    onLogout: () -> Unit,
) {
    val avatar by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, accountPhoto) {
        value = withContext(Dispatchers.IO) {
            accountPhoto?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }
        }
    }
    ElevatedCard(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                if (avatar != null) {
                    Image(
                        bitmap = avatar!!,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Text(
                        accountName?.trim()?.firstOrNull()?.uppercase() ?: "?",
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        accountName ?: stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    if (isPremium) {
                        Spacer(Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colorScheme.tertiary),
                        ) {
                            Text(
                                stringResource(R.string.profile_premium),
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                color = MaterialTheme.colorScheme.onTertiary,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
                Text(
                    accountPhone ?: stringResource(R.string.profile_no_phone),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onLogout) {
                Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = stringResource(R.string.logout))
            }
        }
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
private fun FeatureScreen(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .padding(bottom = 24.dp),
    ) {
        content()
    }
}

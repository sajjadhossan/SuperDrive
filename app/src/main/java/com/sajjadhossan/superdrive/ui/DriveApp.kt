package com.sajjadhossan.superdrive.ui

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sajjadhossan.superdrive.R
import com.sajjadhossan.superdrive.auth.TelegramAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class DriveRoute { Home, Backup, Gallery, Files, Vault, Notes, Security, Settings }

private val drawerRoutes = listOf(
    DriveRoute.Gallery to R.string.home_gallery_title,
    DriveRoute.Backup to R.string.home_backup_title,
    DriveRoute.Files to R.string.home_files_title,
    DriveRoute.Vault to R.string.home_vault_title,
    DriveRoute.Notes to R.string.home_notes_title,
    DriveRoute.Security to R.string.home_security_title,
    DriveRoute.Settings to R.string.home_settings_title,
)

private fun iconFor(route: DriveRoute): Int = when (route) {
    DriveRoute.Home -> R.drawable.ic_home
    DriveRoute.Backup -> R.drawable.ic_cloud_upload
    DriveRoute.Gallery -> R.drawable.ic_photo_library
    DriveRoute.Files -> R.drawable.ic_folder
    DriveRoute.Vault -> R.drawable.ic_lock
    DriveRoute.Notes -> R.drawable.ic_note
    DriveRoute.Security -> R.drawable.ic_security
    DriveRoute.Settings -> R.drawable.ic_settings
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
    var drawerOpen by rememberSaveable { mutableStateOf(false) }
    var galleryFilter by rememberSaveable { mutableStateOf<MediaKind?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val route = DriveRoute.entries[routeIndex]

    BackHandler(enabled = drawerOpen) { drawerOpen = false }
    BackHandler(enabled = !drawerOpen && route != DriveRoute.Home) { routeIndex = 0 }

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
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = { Text(titleFor(route), fontWeight = FontWeight.SemiBold) },
                    navigationIcon = {
                        if (route != DriveRoute.Home) {
                            IconButton(onClick = { routeIndex = 0 }) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = stringResource(R.string.cd_back),
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = { drawerOpen = true }) {
                            Icon(
                                Icons.Filled.MoreVert,
                                contentDescription = stringResource(R.string.cd_menu),
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                )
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
                        auth = auth,
                        accountName = accountName,
                        accountPhone = accountPhone,
                        accountPhoto = accountPhoto,
                        isPremium = isPremium,
                        onLogout = onLogout,
                        onOpen = { routeIndex = it.ordinal },
                        onOpenGallery = { filter ->
                            galleryFilter = filter
                            routeIndex = DriveRoute.Gallery.ordinal
                        },
                        snackbarHostState = snackbarHostState,
                    )
                    DriveRoute.Backup -> FeatureScreen {
                        BackupSection(auth = auth)
                        Spacer(Modifier.height(20.dp))
                        RestoreSection(auth = auth)
                    }
                    DriveRoute.Gallery -> FeatureScreen {
                        GallerySection(
                            auth = auth,
                            snackbarHostState = snackbarHostState,
                            initialFilter = galleryFilter,
                        )
                    }
                    DriveRoute.Files -> FeatureScreen {
                        FileBrowserSection(auth = auth, snackbarHostState = snackbarHostState)
                    }
                    DriveRoute.Notes -> FeatureScreen { NotesSection() }
                    DriveRoute.Security -> FeatureScreen { SecurityBackupSection(auth = auth) }
                    DriveRoute.Vault -> FeatureScreen { VaultSection() }
                    DriveRoute.Settings -> FeatureScreen {
                        SettingsSection(auth = auth, onLogout = onLogout)
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = drawerOpen,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(150)),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.35f))
                    .clickable { drawerOpen = false },
            )
        }
        AnimatedVisibility(
            visible = drawerOpen,
            modifier = Modifier.align(Alignment.CenterEnd),
            enter = slideInHorizontally(tween(220)) { it },
            exit = slideOutHorizontally(tween(180)) { it },
        ) {
            DrawerPanel(
                route = route,
                accountName = accountName,
                accountPhone = accountPhone,
                accountPhoto = accountPhoto,
                isPremium = isPremium,
                onNavigate = { target ->
                    routeIndex = target.ordinal
                    drawerOpen = false
                },
            )
        }
    }
}

@Composable
private fun DrawerPanel(
    route: DriveRoute,
    accountName: String?,
    accountPhone: String?,
    accountPhoto: ByteArray?,
    isPremium: Boolean,
    onNavigate: (DriveRoute) -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxHeight()
            .width(300.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {},
        shape = RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp,
    ) {
        Column(Modifier.fillMaxHeight().padding(vertical = 20.dp)) {
            DrawerProfile(
                accountName = accountName,
                accountPhone = accountPhone,
                accountPhoto = accountPhoto,
                isPremium = isPremium,
            )
            Spacer(Modifier.height(16.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Spacer(Modifier.height(10.dp))
            drawerRoutes.forEach { (target, labelRes) ->
                DrawerItem(
                    iconRes = iconFor(target),
                    label = stringResource(labelRes),
                    selected = route == target,
                    onClick = { onNavigate(target) },
                )
            }
        }
    }
}

@Composable
private fun DrawerProfile(
    accountName: String?,
    accountPhone: String?,
    accountPhoto: ByteArray?,
    isPremium: Boolean,
) {
    val avatar by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, accountPhoto) {
        value = withContext(Dispatchers.IO) {
            accountPhoto?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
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
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    accountName ?: stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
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
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun DrawerItem(iconRes: Int, label: String, selected: Boolean, onClick: () -> Unit) {
    val container = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
    val content = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 2.dp)
            .pressScale(interaction)
            .clip(RoundedCornerShape(14.dp))
            .background(container)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = content,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = content,
        )
    }
}

@Composable
private fun HomeContent(
    auth: TelegramAuth,
    accountName: String?,
    accountPhone: String?,
    accountPhoto: ByteArray?,
    isPremium: Boolean,
    onLogout: () -> Unit,
    onOpen: (DriveRoute) -> Unit,
    onOpenGallery: (MediaKind?) -> Unit,
    snackbarHostState: SnackbarHostState,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val viewModel: HomeViewModel = viewModel(factory = HomeViewModel.factory(context, auth))
    val homeState by viewModel.uiState.collectAsState()
    LaunchedEffect(Unit) { viewModel.refresh() }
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
        Spacer(Modifier.height(16.dp))
        BackupSummaryCard(state = homeState)
        Spacer(Modifier.height(16.dp))
        QuickActions(
            canBackup = homeState.lastFolder != null && homeState.storageGranted,
            onBackupNow = {
                if (viewModel.startBackup()) {
                    scope.launch {
                        snackbarHostState.showSnackbar(context.getString(R.string.home_backup_started))
                    }
                }
            },
            onOpenGallery = { onOpenGallery(null) },
            onOpenFiles = { onOpen(DriveRoute.Files) },
        )
        if (!homeState.loading) {
            Spacer(Modifier.height(12.dp))
            StatusChips(state = homeState)
        }
        if (homeState.recent.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            RecentUploads(entries = homeState.recent, onOpen = { onOpenGallery(null) })
        }
        if (!homeState.loading && homeState.backedUpFiles == 0) {
            Spacer(Modifier.height(16.dp))
            GetStartedCard()
        }
        Spacer(Modifier.height(20.dp))
        SectionHeader(stringResource(R.string.home_section_data))
        Spacer(Modifier.height(10.dp))
        FeatureTile(
            iconRes = R.drawable.ic_cloud_upload,
            title = stringResource(R.string.home_backup_title),
            description = stringResource(R.string.home_backup_desc),
            accent = MaterialTheme.colorScheme.primaryContainer,
        ) { onOpen(DriveRoute.Backup) }
        Spacer(Modifier.height(12.dp))
        FeatureTile(
            iconRes = R.drawable.ic_photo_library,
            title = stringResource(R.string.home_gallery_title),
            description = stringResource(R.string.home_gallery_desc),
            accent = MaterialTheme.colorScheme.primaryContainer,
        ) { onOpenGallery(null) }
        Spacer(Modifier.height(12.dp))
        FeatureTile(
            iconRes = R.drawable.ic_folder,
            title = stringResource(R.string.home_files_title),
            description = stringResource(R.string.home_files_desc),
            accent = MaterialTheme.colorScheme.secondaryContainer,
        ) { onOpen(DriveRoute.Files) }
        Spacer(Modifier.height(12.dp))
        FeatureTile(
            iconRes = R.drawable.ic_description,
            title = stringResource(R.string.home_documents_title),
            description = stringResource(R.string.home_documents_desc),
            accent = MaterialTheme.colorScheme.tertiaryContainer,
        ) { onOpenGallery(MediaKind.Document) }
        Spacer(Modifier.height(12.dp))
        FeatureTile(
            iconRes = R.drawable.ic_movie,
            title = stringResource(R.string.home_videos_title),
            description = stringResource(R.string.home_videos_desc),
            accent = MaterialTheme.colorScheme.secondaryContainer,
        ) { onOpenGallery(MediaKind.Video) }
        Spacer(Modifier.height(18.dp))
        SectionHeader(stringResource(R.string.home_section_security))
        Spacer(Modifier.height(10.dp))
        FeatureTile(
            iconRes = R.drawable.ic_lock,
            title = stringResource(R.string.home_vault_title),
            description = stringResource(R.string.home_vault_desc),
            accent = MaterialTheme.colorScheme.tertiaryContainer,
        ) { onOpen(DriveRoute.Vault) }
        Spacer(Modifier.height(12.dp))
        FeatureTile(
            iconRes = R.drawable.ic_note,
            title = stringResource(R.string.home_notes_title),
            description = stringResource(R.string.home_notes_desc),
            accent = MaterialTheme.colorScheme.primaryContainer,
        ) { onOpen(DriveRoute.Notes) }
        Spacer(Modifier.height(12.dp))
        FeatureTile(
            iconRes = R.drawable.ic_security,
            title = stringResource(R.string.home_security_title),
            description = stringResource(R.string.home_security_desc),
            accent = MaterialTheme.colorScheme.secondaryContainer,
        ) { onOpen(DriveRoute.Security) }
        Spacer(Modifier.height(18.dp))
        SectionHeader(stringResource(R.string.home_section_system))
        Spacer(Modifier.height(10.dp))
        FeatureTile(
            iconRes = R.drawable.ic_settings,
            title = stringResource(R.string.home_settings_title),
            description = stringResource(R.string.home_settings_desc),
            accent = MaterialTheme.colorScheme.primaryContainer,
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
private fun FeatureTile(
    iconRes: Int,
    title: String,
    description: String,
    accent: Color,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interaction)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            ),
        shape = RoundedCornerShape(20.dp),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(accent),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = contentColorFor(accent),
                    modifier = Modifier.size(24.dp),
                )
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

package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Spellcheck
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Spellcheck
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.util.ImageProcessor
import com.example.ui.components.ExportBottomSheet
import com.example.ui.screens.AliasDictionaryScreen
import com.example.ui.screens.EntriesTableScreen
import com.example.ui.screens.PageReviewScreen
import com.example.ui.screens.ScanEnhanceScreen
import com.example.ui.screens.WorkshopsScreen
import com.example.ui.theme.WorkshopLedgerTheme
import com.example.ui.viewmodel.EntryFilterMode
import com.example.ui.viewmodel.LedgerViewModel

private enum class AppTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    WORKSHOPS(R.string.nav_workshops, Icons.Rounded.Folder, Icons.Outlined.Folder, "tab_workshops"),
    ENTRIES(R.string.nav_entries, Icons.Rounded.TableChart, Icons.Outlined.TableChart, "tab_entries"),
    ALIASES(R.string.nav_aliases, Icons.Rounded.Spellcheck, Icons.Outlined.Spellcheck, "tab_aliases"),
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Configure App Check with launch intent before any UI, ViewModel, or Firebase call
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            WorkshopLedgerTheme {
                WorkshopLedgerApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkshopLedgerApp(viewModel: LedgerViewModel = viewModel()) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val metrics by viewModel.metrics.collectAsStateWithLifecycle()
    val summaries by viewModel.workshopSummaries.collectAsStateWithLifecycle()
    val workshops by viewModel.workshops.collectAsStateWithLifecycle()
    val aliases by viewModel.aliases.collectAsStateWithLifecycle()
    val pages by viewModel.pages.collectAsStateWithLifecycle()
    val allEntries by viewModel.entries.collectAsStateWithLifecycle()
    val filteredEntries by viewModel.filteredEntries.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val filterMode by viewModel.filterMode.collectAsStateWithLifecycle()
    val selectedWorkshopFilterId by viewModel.selectedWorkshopFilterId.collectAsStateWithLifecycle()
    val scanSession by viewModel.scanSession.collectAsStateWithLifecycle()
    val scanState by viewModel.scanState.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

    var activeTab by rememberSaveable { mutableStateOf(AppTab.WORKSHOPS) }
    var selectedWorkshopId by rememberSaveable { mutableStateOf<Long?>(null) }
    var reviewPageId by rememberSaveable { mutableStateOf<Long?>(null) }
    var isEnhancing by rememberSaveable { mutableStateOf(false) }

    var showExportSheet by remember { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var pendingTargetWorkshopId by remember { mutableStateOf<Long?>(null) }
    var pendingTargetWorkshopName by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(statusMessage) {
        statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearStatusMessage()
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.loadImageFromUri(
                uri = uri,
                targetWorkshopId = pendingTargetWorkshopId,
                targetWorkshopName = pendingTargetWorkshopName
            ) { isEnhancing = true }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            viewModel.loadImageFromUri(
                uri = uri,
                targetWorkshopId = pendingTargetWorkshopId,
                targetWorkshopName = pendingTargetWorkshopName
            ) { isEnhancing = true }
        }
    }

    fun launchCameraCapture() {
        val file = ImageProcessor.createCameraCaptureFile(context)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        pendingCameraUri = uri
        cameraLauncher.launch(uri)
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchCameraCapture()
        } else {
            photoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        }
    }

    fun triggerCameraForWorkshop(workshopId: Long, workshopName: String) {
        pendingTargetWorkshopId = workshopId
        pendingTargetWorkshopName = workshopName
        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (hasPerm) launchCameraCapture()
        else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
    }

    fun triggerGalleryForWorkshop(workshopId: Long, workshopName: String) {
        pendingTargetWorkshopId = workshopId
        pendingTargetWorkshopName = workshopName
        photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    fun triggerSampleForWorkshop(workshopId: Long, workshopName: String) {
        viewModel.loadSampleScanPage(
            targetWorkshopId = workshopId,
            targetWorkshopName = workshopName
        ) { isEnhancing = true }
    }

    if (isEnhancing) {
        androidx.compose.material3.Surface(
            color = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                ScanEnhanceScreen(
                    session = scanSession,
                    scanState = scanState,
                    isPlaceholderAi = viewModel.isPlaceholderAi,
                    onUpdateParams = viewModel::updateEnhancementParams,
                    onToggleShowOriginal = viewModel::toggleShowOriginal,
                    onProcessAndArchive = {
                        viewModel.processAndArchiveCurrentScan { newPageId ->
                            isEnhancing = false
                            reviewPageId = newPageId
                        }
                    },
                    onCancel = {
                        viewModel.clearScanSession()
                        isEnhancing = false
                    }
                )
            }
        }
        return
    }

    if (reviewPageId != null) {
        val pageId = reviewPageId!!
        val activePage by remember(pageId) { viewModel.observePage(pageId) }
            .collectAsStateWithLifecycle(initialValue = null)
        val pageEntries by remember(pageId) { viewModel.observeEntriesForPage(pageId) }
            .collectAsStateWithLifecycle(initialValue = emptyList())

        androidx.compose.material3.Surface(
            color = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                PageReviewScreen(
                    page = activePage,
                    entries = pageEntries,
                    workshops = workshops,
                    onBack = { reviewPageId = null },
                    onVerifyOneTap = viewModel::verifyEntryOneTap,
                    onSaveEntry = viewModel::updateEntry,
                    onDeleteEntry = viewModel::deleteEntry,
                    onAddManualEntry = viewModel::addManualEntryToPage,
                    onReassignWorkshop = viewModel::reassignPageToWorkshop,
                    onDeletePage = { page ->
                        viewModel.deletePage(page) { reviewPageId = null }
                    }
                )
            }
        }
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 680.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    },
                    actions = {
                        IconButton(
                            onClick = { showExportSheet = true },
                            modifier = Modifier.testTag("topbar_export_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.FileDownload,
                                contentDescription = stringResource(R.string.action_export),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                    )
                )
            },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        tonalElevation = 4.dp
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    activeTab = tab
                                    if (tab != AppTab.WORKSHOPS) selectedWorkshopId = null
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                ),
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(modifier = Modifier.weight(0.2f))
                        AppTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    activeTab = tab
                                    if (tab != AppTab.WORKSHOPS) selectedWorkshopId = null
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (activeTab) {
                        AppTab.WORKSHOPS -> WorkshopsScreen(
                            metrics = metrics,
                            summaries = summaries,
                            allPages = pages,
                            allEntries = allEntries,
                            isPlaceholderAi = viewModel.isPlaceholderAi,
                            selectedWorkshopId = selectedWorkshopId,
                            onSelectWorkshop = { selectedWorkshopId = it },
                            onCaptureForWorkshop = { id, name -> triggerCameraForWorkshop(id, name) },
                            onGalleryForWorkshop = { id, name -> triggerGalleryForWorkshop(id, name) },
                            onSampleForWorkshop = { id, name -> triggerSampleForWorkshop(id, name) },
                            onOpenPageReview = { reviewPageId = it },
                            onVerifyOneTap = viewModel::verifyEntryOneTap,
                            onSaveEntry = viewModel::updateEntry,
                            onDeleteEntry = viewModel::deleteEntry,
                            onCreateWorkshop = viewModel::addWorkshop,
                            onDeleteWorkshop = { ws ->
                                viewModel.deleteWorkshop(ws) {
                                    selectedWorkshopId = null
                                }
                            },
                            onMergeWorkshops = viewModel::mergeWorkshops,
                            onExportClick = { showExportSheet = true },
                            onOpenReviewFilter = {
                                viewModel.setFilterMode(EntryFilterMode.NEEDS_REVIEW)
                                activeTab = AppTab.ENTRIES
                            }
                        )

                        AppTab.ENTRIES -> EntriesTableScreen(
                            entries = filteredEntries,
                            workshops = workshops,
                            searchQuery = searchQuery,
                            filterMode = filterMode,
                            selectedWorkshopFilterId = selectedWorkshopFilterId,
                            onSearchChange = viewModel::setSearchQuery,
                            onFilterModeChange = viewModel::setFilterMode,
                            onWorkshopFilterChange = viewModel::setWorkshopFilter,
                            onVerifyOneTap = viewModel::verifyEntryOneTap,
                            onSaveEntry = viewModel::updateEntry,
                            onDeleteEntry = viewModel::deleteEntry,
                            onOpenPageReview = { reviewPageId = it }
                        )

                        AppTab.ALIASES -> AliasDictionaryScreen(
                            workshops = workshops,
                            aliases = aliases,
                            onAddAlias = viewModel::addAlias,
                            onDeleteAlias = viewModel::deleteAlias,
                            onTestFuzzyMatch = viewModel::testFuzzyMatch
                        )
                    }
                }
            }
        }
    }

    if (showExportSheet) {
        ExportBottomSheet(
            onDismiss = { showExportSheet = false },
            onExport = viewModel::exportAndShare
        )
    }
}

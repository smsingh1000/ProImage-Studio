package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.configureAppCheck
import com.example.ui.MainTab
import com.example.ui.MainViewModel
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.example.ui.components.DeveloperInfoDialog
import com.example.ui.components.NetworkStatusPill
import com.example.ui.components.WorkspaceTraySheet
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ToolWorkspaceScreen
import com.example.ui.theme.ProImageStudioTheme
import com.example.ui.theme.StudioVisuals

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent BEFORE setContent / ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        setContent {
            val vm: MainViewModel = viewModel()
            val darkPref = vm.darkThemePreference.collectAsStateWithLifecycle().value
            val systemDark = isSystemInDarkTheme()
            val isDark = darkPref ?: systemDark

            ProImageStudioTheme(darkTheme = isDark) {
                ProImageStudioApp(
                    vm = vm,
                    isDark = isDark,
                    onToggleDark = { vm.toggleDarkMode(isDark) }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProImageStudioApp(
    vm: MainViewModel,
    isDark: Boolean,
    onToggleDark: () -> Unit
) {
    val activeTool = vm.activeTool.collectAsStateWithLifecycle().value
    val currentTab = vm.currentTab.collectAsStateWithLifecycle().value
    val searchQuery = vm.searchQuery.collectAsStateWithLifecycle().value
    val selectedCategory = vm.selectedCategory.collectAsStateWithLifecycle().value
    val isOnline = vm.isOnline.collectAsStateWithLifecycle().value
    val toastMessage = vm.toastMessage.collectAsStateWithLifecycle().value
    val trayItems = vm.trayItems.collectAsStateWithLifecycle().value
    val showTraySheet = vm.showTraySheet.collectAsStateWithLifecycle().value
    val primaryImage = vm.primaryImage.collectAsStateWithLifecycle().value
    val showDeveloperDialog = vm.showDeveloperDialog.collectAsStateWithLifecycle().value

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(toastMessage) {
        if (toastMessage != null) {
            snackbarHostState.showSnackbar(toastMessage, duration = SnackbarDuration.Short)
            vm.clearMessage()
        }
    }

    // Zero-permission Photo Pickers & Document Pickers
    val pickSingleImage = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> uri?.let { vm.loadSingleImage(it) } }

    val pickMultipleImages = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 20)
    ) { uris -> if (uris.isNotEmpty()) vm.loadMultipleImages(uris) }

    val pickSinglePdf = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { vm.loadPdfs(listOf(it)) } }

    val pickMultiplePdfs = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> if (uris.isNotEmpty()) vm.loadPdfs(uris) }

    val launchSinglePhoto = {
        pickSingleImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
    val launchMultiPhoto = {
        pickMultipleImages.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
    val launchSinglePdf = { pickSinglePdf.launch(arrayOf("application/pdf")) }
    val launchMultiPdf = { pickMultiplePdfs.launch(arrayOf("application/pdf")) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 680.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                if (activeTool == null) {
                    TopAppBar(
                        title = {
                            Row(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(onClick = vm::openDeveloperDialog)
                                    .padding(end = 8.dp, top = 4.dp, bottom = 4.dp)
                                    .testTag("header_brand_button"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Image(
                                    painter = painterResource(R.drawable.proimage_vibrant_icon_1798705005053),
                                    contentDescription = "ProImage Studio — tap for developer info",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(34.dp)
                                        .shadow(
                                            elevation = 6.dp,
                                            shape = RoundedCornerShape(10.dp),
                                            spotColor = StudioVisuals.PrismMid.copy(alpha = 0.5f)
                                        )
                                        .clip(RoundedCornerShape(10.dp))
                                )
                                Text(
                                    text = "ProImage",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        },
                        actions = {
                            NetworkStatusPill(isOnline = isOnline)
                            Spacer(Modifier.width(2.dp))
                            IconButton(
                                onClick = vm::openTraySheet,
                                modifier = Modifier.testTag("header_tray_button")
                            ) {
                                BadgedBox(
                                    badge = {
                                        if (trayItems.isNotEmpty()) {
                                            Badge { Text("${trayItems.size}") }
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Inventory2,
                                        contentDescription = "Open Quick Tray (${trayItems.size} items)"
                                    )
                                }
                            }
                            IconButton(
                                onClick = onToggleDark,
                                modifier = Modifier.testTag("theme_toggle_button")
                            ) {
                                Icon(
                                    imageVector = if (isDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                    contentDescription = if (isDark) "Switch to Light mode" else "Switch to Dark mode"
                                )
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background
                        )
                    )
                }
            },
            bottomBar = {
                if (!isWideScreen && activeTool == null) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        MainTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    vm.setTab(tab)
                                    if (tab != MainTab.HOME) vm.selectCategory(null)
                                },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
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
                if (isWideScreen && activeTool == null) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(Modifier.height(12.dp))
                        MainTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    vm.setTab(tab)
                                    if (tab != MainTab.HOME) vm.selectCategory(null)
                                },
                                icon = { Icon(tabIcon(tab, selected), contentDescription = tab.label) },
                                label = { Text(tab.label) }
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    if (activeTool != null) {
                        ToolWorkspaceScreen(
                            vm = vm,
                            toolId = activeTool,
                            onPickSingleImage = launchSinglePhoto,
                            onPickMultipleImages = launchMultiPhoto,
                            onPickSinglePdf = launchSinglePdf,
                            onPickMultiplePdfs = launchMultiPdf,
                            onBack = { vm.closeTool() }
                        )
                    } else {
                        HomeScreen(
                            searchQuery = searchQuery,
                            selectedCategory = selectedCategory,
                            isOnline = isOnline,
                            onlyAiTab = currentTab == MainTab.AI_HUB,
                            showCategoryOverview = currentTab == MainTab.CATEGORIES,
                            onSearchChange = vm::updateSearch,
                            onSelectCategory = vm::selectCategory,
                            onOpenTool = vm::openTool,
                            onQuickPickImage = launchSinglePhoto
                        )
                    }
                }
            }
        }

        if (showTraySheet) {
            WorkspaceTraySheet(
                vm = vm,
                items = trayItems,
                hasPrimaryImage = primaryImage != null,
                onDismiss = vm::closeTraySheet
            )
        }

        if (showDeveloperDialog) {
            DeveloperInfoDialog(
                onDismiss = vm::closeDeveloperDialog
            )
        }
    }
}

private fun tabIcon(tab: MainTab, selected: Boolean) = when (tab) {
    MainTab.HOME -> if (selected) Icons.Rounded.Home else Icons.Outlined.Home
    MainTab.CATEGORIES -> if (selected) Icons.Rounded.Category else Icons.Outlined.Category
    MainTab.AI_HUB -> if (selected) Icons.Rounded.AutoAwesome else Icons.Outlined.AutoAwesome
}

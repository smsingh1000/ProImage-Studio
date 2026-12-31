package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.ToolCatalog
import com.example.data.ToolCategory
import com.example.data.ToolId
import com.example.ui.components.ToolModeBadge
import com.example.ui.theme.StudioVisuals
import com.example.ui.theme.springPressScale
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(
    searchQuery: String,
    selectedCategory: ToolCategory?,
    isOnline: Boolean,
    onlyAiTab: Boolean = false,
    showCategoryOverview: Boolean = false,
    onSearchChange: (String) -> Unit,
    onSelectCategory: (ToolCategory?) -> Unit,
    onOpenTool: (ToolId) -> Unit,
    onQuickPickImage: () -> Unit,
    modifier: Modifier = Modifier
) {
    val offlineCount = remember { ToolCatalog.allTools.count { !it.isOnlineAi } }
    val displayedTools = when {
        onlyAiTab -> ToolCatalog.allTools.filter { it.isOnlineAi }
        else -> ToolCatalog.search(searchQuery, selectedCategory)
    }

    var revealTriggered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        revealTriggered = true
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("home_tool_list"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Hero Banner on main Studio tab when no search active
        if (!onlyAiTab && !showCategoryOverview && searchQuery.isBlank() && selectedCategory == null) {
            item(key = "hero_banner") {
                AnimatedVisibility(
                    visible = revealTriggered,
                    enter = fadeIn(tween(350)) + slideInVertically(tween(350)) { -it / 4 }
                ) {
                    StudioHeroBanner(
                        totalTools = ToolCatalog.allTools.size,
                        offlineCount = offlineCount,
                        onQuickPick = onQuickPickImage
                    )
                }
            }
        }

        // Bilingual Instant Search Bar (Hindi + English) with vivid leading icon
        if (!onlyAiTab) {
            item(key = "search_bar") {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("search_tools_input"),
                    placeholder = {
                        Text(
                            "Search: 50KB, Passport, PAN, PDF, OCR, पासपोर्ट...",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(StudioVisuals.BrandPrismGradient),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.Search,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedBorderColor = StudioVisuals.PrismMid,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    )
                )
            }

            // Colorful Category Filter Pills — EVERY chip has a crisp leading icon!
            item(key = "category_chips") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VibrantCategoryChip(
                        label = "All (${ToolCatalog.allTools.size})",
                        icon = Icons.Rounded.GridView,
                        accent = StudioVisuals.PrismMid,
                        endColor = StudioVisuals.PrismStart,
                        selected = selectedCategory == null,
                        onClick = { onSelectCategory(null) }
                    )
                    ToolCatalog.allCategories.forEach { cat ->
                        val visual = StudioVisuals.forCategory(cat)
                        VibrantCategoryChip(
                            label = cat.shortTitle,
                            icon = visual.icon,
                            accent = visual.start,
                            endColor = visual.end,
                            selected = selectedCategory == cat,
                            onClick = {
                                onSelectCategory(if (selectedCategory == cat) null else cat)
                            }
                        )
                    }
                }
            }
        }

        // AI Offline Notice Banner
        if ((onlyAiTab || selectedCategory == ToolCategory.AI_SMART) && !isOnline) {
            item(key = "ai_offline_notice") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.WifiOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary
                        )
                        Text(
                            "Connect to internet for AI tools — all other $offlineCount tools work 100% offline.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }
            }
        }

        if (showCategoryOverview && searchQuery.isBlank() && selectedCategory == null) {
            itemsIndexed(ToolCatalog.allCategories, key = { _, cat -> cat.name }) { idx, category ->
                val catTools = ToolCatalog.allTools.filter { it.category == category }
                AnimatedStaggerItem(index = idx) {
                    CategorySummaryCard(
                        category = category,
                        toolCount = catTools.size,
                        previewNames = catTools.joinToString(" • ") { it.title },
                        onClick = { onSelectCategory(category) }
                    )
                }
            }
        } else {
            val grouped = displayedTools.groupBy { it.category }
            if (displayedTools.isEmpty()) {
                item(key = "empty_search") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(StudioVisuals.BrandPrismGradient.let { Brush.linearGradient(listOf(StudioVisuals.PrismStart.copy(alpha = 0.2f), StudioVisuals.PrismEnd.copy(alpha = 0.2f))) }),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.SearchOff,
                                contentDescription = null,
                                modifier = Modifier.size(34.dp),
                                tint = StudioVisuals.PrismMid
                            )
                        }
                        Text("No matching tools", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Try \"50KB\", \"Passport\", \"PDF\", \"Signature\" or \"OCR\"",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                var globalRowIndex = 0
                grouped.forEach { (category, tools) ->
                    val visual = StudioVisuals.forCategory(category)
                    item(key = "header_${category.name}") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp, bottom = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .shadow(4.dp, RoundedCornerShape(9.dp), spotColor = visual.start.copy(alpha = 0.45f))
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(visual.gradient),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = visual.icon,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                                Text(
                                    text = category.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = visual.start.copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        text = "${tools.size}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = visual.start,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                                ToolModeBadge(isOnlineAi = category.isOnlineAi)
                            }
                        }
                    }

                    val chunkedRows = tools.chunked(2)
                    itemsIndexed(
                        items = chunkedRows,
                        key = { _, row -> row.joinToString("_") { it.name } }
                    ) { rowIdx, row ->
                        val staggerSeed = (globalRowIndex + rowIdx).coerceAtMost(8)
                        AnimatedStaggerItem(index = staggerSeed) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                row.forEach { tool ->
                                    ToolCard(
                                        tool = tool,
                                        enabledOnline = !tool.isOnlineAi || isOnline,
                                        onClick = { onOpenTool(tool) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (row.size == 1) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                    globalRowIndex += chunkedRows.size
                }
            }
        }
    }
}

@Composable
private fun AnimatedStaggerItem(
    index: Int,
    content: @Composable () -> Unit
) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (index > 0) delay((index.coerceAtMost(6) * 28L))
        visible = true
    }
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(260, easing = FastOutSlowInEasing)) +
            slideInVertically(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            ) { it / 6 }
    ) {
        content()
    }
}

@Composable
private fun VibrantCategoryChip(
    label: String,
    icon: ImageVector,
    accent: Color,
    endColor: Color,
    selected: Boolean,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val bgBrush = if (selected) {
        Brush.linearGradient(listOf(accent, endColor))
    } else {
        Brush.linearGradient(listOf(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.surface))
    }

    Surface(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .springPressScale(interactionSource, 0.94f)
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = onClick
            ),
        shape = CircleShape,
        color = Color.Transparent,
        border = if (selected) null else BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier
                .background(bgBrush)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (selected) Color.White.copy(alpha = 0.25f) else accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) Color.White else accent,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun StudioHeroBanner(
    totalTools: Int,
    offlineCount: Int,
    onQuickPick: () -> Unit
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.studio_hero_banner_1798702496866)
    } else null

    val infinite = rememberInfiniteTransition(label = "hero_glow")
    val iconBounce by infinite.animateFloat(
        initialValue = 0f,
        targetValue = -4f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "hero_float"
    )
    val buttonInteraction = remember { MutableInteractionSource() }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(164.dp)
            .shadow(
                elevation = 10.dp,
                shape = RoundedCornerShape(24.dp),
                ambientColor = StudioVisuals.PrismMid.copy(alpha = 0.35f),
                spotColor = StudioVisuals.PrismEnd.copy(alpha = 0.35f)
            )
            .clip(RoundedCornerShape(24.dp))
    ) {
        AsyncImage(
            model = R.drawable.studio_hero_banner_1798702496866,
            contentDescription = "ProImage Studio abstract prism banner",
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            StudioVisuals.HeroBackdropStart,
                            StudioVisuals.HeroBackdropMid,
                            StudioVisuals.HeroBackdropEnd
                        )
                    )
                )
        )
        // Subtle vibrant prism rim border
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(1.dp)
                .clip(RoundedCornerShape(23.dp))
                .background(Color.Transparent)
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(18.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .graphicsLayer { translationY = iconBounce }
                            .clip(RoundedCornerShape(10.dp))
                            .background(StudioVisuals.BrandPrismGradient),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Text(
                        text = "Ad-Free Image & PDF Studio",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Vibrant icon stat pills
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    HeroStatPill(Icons.Rounded.Bolt, "$offlineCount Offline", StudioVisuals.HeroChipOffline)
                    HeroStatPill(Icons.Rounded.GridView, "$totalTools Tools", StudioVisuals.HeroChipTotal)
                    HeroStatPill(Icons.Rounded.Speed, "Zero Wait", StudioVisuals.HeroChipFast)
                }
            }

            Row(
                modifier = Modifier
                    .springPressScale(buttonInteraction, 0.94f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(StudioVisuals.BrandPrismGradient)
                    .clickable(
                        interactionSource = buttonInteraction,
                        indication = ripple(),
                        onClick = onQuickPick
                    )
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .testTag("hero_pick_image_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    Icons.Rounded.AddPhotoAlternate,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    "Load Photo Now",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                Icon(
                    Icons.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun HeroStatPill(
    icon: ImageVector,
    label: String,
    accent: Color
) {
    Surface(
        shape = CircleShape,
        color = accent.copy(alpha = 0.22f),
        border = BorderStroke(0.8.dp, accent.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(12.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ToolCard(
    tool: ToolId,
    enabledOnline: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val visual = StudioVisuals.forCategory(tool.category)
    val interactionSource = remember { MutableInteractionSource() }

    Surface(
        modifier = modifier
            .heightIn(min = 134.dp)
            .springPressScale(interactionSource, 0.95f)
            .testTag("tool_card_${tool.name.lowercase()}")
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = onClick
            ),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        border = BorderStroke(
            width = 1.dp,
            color = visual.start.copy(alpha = 0.28f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            visual.start.copy(alpha = 0.08f),
                            Color.Transparent
                        )
                    )
                )
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .shadow(
                            elevation = 6.dp,
                            shape = RoundedCornerShape(14.dp),
                            ambientColor = visual.start.copy(alpha = 0.38f),
                            spotColor = visual.end.copy(alpha = 0.45f)
                        )
                        .clip(RoundedCornerShape(14.dp))
                        .background(visual.gradient),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = tool.icon,
                        contentDescription = tool.title,
                        tint = Color.White,
                        modifier = Modifier.size(23.dp)
                    )
                }
                if (tool.isOnlineAi && !enabledOnline) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Icon(
                            Icons.Rounded.WifiOff,
                            contentDescription = "Offline",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier
                                .padding(5.dp)
                                .size(13.dp)
                        )
                    }
                } else {
                    ToolModeBadge(isOnlineAi = tool.isOnlineAi)
                }
            }
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = tool.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = tool.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun CategorySummaryCard(
    category: ToolCategory,
    toolCount: Int,
    previewNames: String,
    onClick: () -> Unit
) {
    val visual = StudioVisuals.forCategory(category)
    val interactionSource = remember { MutableInteractionSource() }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .springPressScale(interactionSource, 0.97f)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = onClick
            ),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        border = BorderStroke(1.dp, visual.start.copy(alpha = 0.28f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(visual.start.copy(alpha = 0.08f), Color.Transparent)
                    )
                )
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .shadow(6.dp, RoundedCornerShape(14.dp), spotColor = visual.start.copy(alpha = 0.45f))
                    .clip(RoundedCornerShape(14.dp))
                    .background(visual.gradient),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = visual.icon,
                    contentDescription = category.title,
                    tint = Color.White,
                    modifier = Modifier.size(25.dp)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        category.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    ToolModeBadge(isOnlineAi = category.isOnlineAi)
                }
                Text(
                    text = previewNames,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                shape = CircleShape,
                color = visual.start.copy(alpha = 0.14f)
            ) {
                Text(
                    text = "$toolCount",
                    style = MaterialTheme.typography.labelMedium,
                    color = visual.start,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = "Open category",
                tint = visual.start
            )
        }
    }
}

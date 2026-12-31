package com.example.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.data.ToolCategory

data class CategoryVisual(
    val icon: ImageVector,
    val start: Color,
    val end: Color
) {
    val gradient: Brush
        get() = Brush.linearGradient(colors = listOf(start, end))

    val accent: Color
        get() = start
}

object StudioVisuals {
    // Vibrant brand prism palette (matches the crystal aperture launcher icon)
    val PrismStart = Color(0xFF06B6D4)   // Electric Cyan
    val PrismMid = Color(0xFF8B5CF6)     // Vivid Violet
    val PrismEnd = Color(0xFFEC4899)     // Neon Magenta

    val BrandPrismGradient: Brush = Brush.linearGradient(
        colors = listOf(PrismStart, PrismMid, PrismEnd)
    )

    // Classic vibrant Instagram sunset gradient
    val InstagramGradient: Brush = Brush.linearGradient(
        colors = listOf(
            Color(0xFFF58529), // Sunset Orange
            Color(0xFFDD2A7B), // Berry Pink
            Color(0xFF8134AF), // Royal Purple
            Color(0xFF515BD4)  // Indigo Blue
        )
    )

    val InstagramAccent = Color(0xFFDD2A7B)

    // Distinct jewel-toned gradients for all 15 categories so every tool pops!
    fun forCategory(category: ToolCategory): CategoryVisual = when (category) {
        ToolCategory.COMPRESS -> CategoryVisual(
            icon = Icons.Rounded.Compress,
            start = Color(0xFF10B981), // Emerald
            end = Color(0xFF06B6D4)    // Cyan
        )
        ToolCategory.RESIZE_DPI -> CategoryVisual(
            icon = Icons.Rounded.PhotoSizeSelectLarge,
            start = Color(0xFF3B82F6), // Bright Blue
            end = Color(0xFF6366F1)    // Indigo
        )
        ToolCategory.GOVT_PASSPORT -> CategoryVisual(
            icon = Icons.Rounded.Badge,
            start = Color(0xFFF59E0B), // Saffron Gold
            end = Color(0xFFEF4444)    // Coral Red
        )
        ToolCategory.TRANSFORM_SOCIAL -> CategoryVisual(
            icon = Icons.Rounded.Crop,
            start = Color(0xFFEC4899), // Hot Pink
            end = Color(0xFF8B5CF6)    // Violet
        )
        ToolCategory.FORMAT_PDF -> CategoryVisual(
            icon = Icons.Rounded.PictureAsPdf,
            start = Color(0xFFEF4444), // Crimson
            end = Color(0xFFF97316)    // Orange
        )
        ToolCategory.CREATORS -> CategoryVisual(
            icon = Icons.Rounded.Draw,
            start = Color(0xFF8B5CF6), // Purple
            end = Color(0xFFD946EF)    // Fuchsia
        )
        ToolCategory.EFFECTS_BG -> CategoryVisual(
            icon = Icons.Rounded.AutoFixHigh,
            start = Color(0xFF14B8A6), // Teal
            end = Color(0xFF3B82F6)    // Azure
        )
        ToolCategory.AI_SMART -> CategoryVisual(
            icon = Icons.Rounded.AutoAwesome,
            start = Color(0xFF0EA5E9), // Electric Sky
            end = Color(0xFF8B5CF6)    // Vivid Violet
        )
        ToolCategory.DEV_FORMATS -> CategoryVisual(
            icon = Icons.Rounded.Code,
            start = Color(0xFF06B6D4), // Cyan
            end = Color(0xFF2563EB)    // Cobalt
        )
        ToolCategory.INDIAN_ID_EXAMS -> CategoryVisual(
            icon = Icons.Rounded.VerifiedUser,
            start = Color(0xFFF97316), // Vibrant Orange
            end = Color(0xFF10B981)    // Emerald
        )
        ToolCategory.METADATA_PRIVACY -> CategoryVisual(
            icon = Icons.Rounded.Shield,
            start = Color(0xFF059669), // Forest Emerald
            end = Color(0xFF0D9488)    // Deep Teal
        )
        ToolCategory.ADVANCED_PDF -> CategoryVisual(
            icon = Icons.Rounded.Layers,
            start = Color(0xFFE11D48), // Rose
            end = Color(0xFFBE123C)    // Ruby
        )
        ToolCategory.CREATIVE_UTILS -> CategoryVisual(
            icon = Icons.Rounded.Palette,
            start = Color(0xFFA855F7), // Electric Purple
            end = Color(0xFFEC4899)    // Pink
        )
        ToolCategory.VIDEO_GIF_STUDIO -> CategoryVisual(
            icon = Icons.Rounded.Movie,
            start = Color(0xFF6366F1), // Indigo
            end = Color(0xFF06B6D4)    // Neon Cyan
        )
        ToolCategory.ECOMMERCE_DOCS -> CategoryVisual(
            icon = Icons.Rounded.Workspaces,
            start = Color(0xFFD97706), // Amber
            end = Color(0xFFF59E0B)    // Gold
        )
    }

    val HeroChipOffline = Color(0xFF10B981)
    val HeroChipTotal = Color(0xFF06B6D4)
    val HeroChipFast = Color(0xFFF59E0B)
    val HeroBackdropStart = Color(0xEB0B0F1A)
    val HeroBackdropMid = Color(0xCC111827)
    val HeroBackdropEnd = Color(0x400F172A)
}

@Composable
fun Modifier.springPressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.95f
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "press_scale"
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

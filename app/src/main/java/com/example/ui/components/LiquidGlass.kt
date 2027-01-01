package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AuroraViolet
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.LocalGlassPalette
import com.example.ui.theme.NeonPink
import com.example.ui.theme.VipGradientColors

@Composable
fun LiquidGlassBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val glass = LocalGlassPalette.current
    val bgBottom = MaterialTheme.colorScheme.background
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(glass.backdropTop, bgBottom)
                )
            )
            .drawBehind {
                // Soft ambient aurora orbs for true liquid glass refraction feel
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(glass.glowCyan, Color.Transparent),
                        center = Offset(size.width * 0.15f, size.height * 0.08f),
                        radius = size.width * 0.85f
                    ),
                    radius = size.width * 0.85f,
                    center = Offset(size.width * 0.15f, size.height * 0.08f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(glass.glowViolet, Color.Transparent),
                        center = Offset(size.width * 0.92f, size.height * 0.28f),
                        radius = size.width * 0.78f
                    ),
                    radius = size.width * 0.78f,
                    center = Offset(size.width * 0.92f, size.height * 0.28f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(glass.glowPink, Color.Transparent),
                        center = Offset(size.width * 0.5f, size.height * 0.90f),
                        radius = size.width * 0.85f
                    ),
                    radius = size.width * 0.85f,
                    center = Offset(size.width * 0.5f, size.height * 0.90f)
                )
            },
        content = content
    )
}

@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    strong: Boolean = false,
    neonBorder: Boolean = false,
    borderWidth: Dp = if (neonBorder) 1.4.dp else 1.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val glass = LocalGlassPalette.current
    val fillBrush = if (strong) {
        Brush.verticalGradient(
            listOf(
                glass.glassFillStrong.copy(alpha = (glass.glassFillStrong.alpha + 0.08f).coerceAtMost(0.95f)),
                glass.glassFillStrong
            )
        )
    } else {
        Brush.verticalGradient(
            listOf(
                glass.glassFill.copy(alpha = (glass.glassFill.alpha + 0.10f).coerceAtMost(0.9f)),
                glass.glassFill
            )
        )
    }
    val rimBrush = if (neonBorder) {
        Brush.linearGradient(
            colors = VipGradientColors.map { it.copy(alpha = 0.78f) }
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                glass.glassHighlight,
                glass.glassBorder,
                ElectricCyan.copy(alpha = 0.22f),
                glass.glassHighlight.copy(alpha = 0.25f)
            )
        )
    }
    val clickMod = if (onClick != null) {
        Modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = ripple(color = ElectricCyan.copy(alpha = 0.25f)),
            onClick = onClick
        )
    } else Modifier

    Box(
        modifier = modifier
            .clip(shape)
            .background(fillBrush)
            .border(width = borderWidth, brush = rimBrush, shape = shape)
            .then(clickMod),
        content = content
    )
}

enum class AniTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    HOME("home", "Home", Icons.Rounded.Home, Icons.Outlined.Home, "tab_home"),
    SEARCH("search", "Search", Icons.Rounded.Search, Icons.Outlined.Search, "tab_search"),
    AI("ai", "AI", Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome, "tab_ai"),
    VAULT("vault", "Vault", Icons.Rounded.Bookmark, Icons.Outlined.BookmarkBorder, "tab_vault"),
    PROFILE("profile", "Profile", Icons.Rounded.Person, Icons.Outlined.Person, "tab_profile")
}

@Composable
fun LiquidGlassBottomBar(
    selectedTab: AniTab,
    onSelectTab: (AniTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalGlassPalette.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        LiquidGlassCard(
            shape = CircleShape,
            strong = true,
            borderWidth = 1.2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AniTab.entries.forEach { tab ->
                    val isSelected = tab == selectedTab
                    val scale by animateFloatAsState(
                        targetValue = if (isSelected) 1.06f else 1f,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "tabScale"
                    )
                    val iconTint by animateColorAsState(
                        targetValue = if (isSelected) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                        label = "tabTint"
                    )
                    val pillColor by animateColorAsState(
                        targetValue = if (isSelected) {
                            BrushColorHelper.activePill(glass.isDark)
                        } else Color.Transparent,
                        label = "pillColor"
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .scale(scale)
                            .clip(CircleShape)
                            .background(pillColor)
                            .then(
                                if (isSelected) Modifier.border(
                                    width = 0.9.dp,
                                    brush = Brush.linearGradient(
                                        listOf(ElectricCyan.copy(alpha = 0.75f), AuroraViolet.copy(alpha = 0.55f), NeonPink.copy(alpha = 0.40f))
                                    ),
                                    shape = CircleShape
                                ) else Modifier
                            )
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = ripple(color = ElectricCyan.copy(alpha = 0.25f)),
                                onClick = { onSelectTab(tab) }
                            )
                            .testTag(tab.testTag),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = if (isSelected) tab.selectedIcon else tab.unselectedIcon,
                                contentDescription = tab.label,
                                tint = iconTint,
                                modifier = Modifier.size(21.dp)
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = tab.label,
                                fontSize = 10.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = iconTint,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

private object BrushColorHelper {
    fun activePill(isDark: Boolean): Color =
        if (isDark) ElectricCyan.copy(alpha = 0.18f) else ElectricCyan.copy(alpha = 0.14f)
}

@Composable
fun GlassBadge(
    text: String,
    accent: Color = ElectricCyan,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(accent.copy(alpha = 0.16f))
            .border(0.8.dp, accent.copy(alpha = 0.45f), CircleShape)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(accent)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = accent,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

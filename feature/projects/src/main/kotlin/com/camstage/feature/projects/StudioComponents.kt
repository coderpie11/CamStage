package com.camstage.feature.projects

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.camstage.core.theme.R

@Composable
internal fun StudioHeader(openMenu: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        IconButton(openMenu, modifier = Modifier.size(48.dp).background(colors.surfaceVariant, CircleShape)) {
            Icon(Icons.Outlined.Menu, "Open studio menu", tint = colors.onSurface)
        }
        val density = androidx.compose.ui.platform.LocalDensity.current
        Text(buildAnnotatedString {
            append("Cam")
            withStyle(SpanStyle(color = colors.primary)) { append("Stage") }
        }, maxLines = 1, fontSize = with(density) { 30.dp.toSp() }, letterSpacing = (-.8).sp, fontWeight = FontWeight.ExtraBold)
        Image(painterResource(R.drawable.ic_camstage_inner_logo), contentDescription = null,
            modifier = Modifier.size(50.dp).background(colors.surfaceContainerHighest, CircleShape)
                .border(1.dp, colors.outlineVariant, CircleShape).padding(2.dp))
    }
}

internal enum class StudioTab(val label: String, val icon: ImageVector) {
    PROJECTS("Projects", Icons.Outlined.FolderOpen),
    RECORDINGS("Recordings", Icons.Outlined.Movie),
}

@Composable
internal fun StudioTabs(selected: StudioTab, projects: Int, recordings: Int?, choose: (StudioTab) -> Unit) {
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxWidth().padding(bottom = 12.dp)
        .background(colors.surfaceVariant, CircleShape).padding(4.dp)) {
        val tabWidth = maxWidth / 2
        val narrow = tabWidth.value / androidx.compose.ui.platform.LocalDensity.current.fontScale < 130f
        val offset by animateDpAsState(tabWidth * selected.ordinal, spring(stiffness = 550f), label = "Tab position")
        Surface(Modifier.matchParentSize().offset { androidx.compose.ui.unit.IntOffset(offset.roundToPx(), 0) }.wrapContentWidth(Alignment.Start).width(tabWidth),
            color = colors.surfaceContainerLow, shape = CircleShape, shadowElevation = 2.dp,
            border = BorderStroke(1.dp, colors.primary.copy(.15f))) {}
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            StudioTab.entries.forEach { tab ->
                val active = selected == tab
                val count = if (tab == StudioTab.PROJECTS) projects else recordings
                val tint = if (active) colors.primary else colors.onSurfaceVariant
                Row(Modifier.weight(1f).clip(CircleShape).selectable(active, role = Role.Tab) { choose(tab) }
                    .heightIn(min = 48.dp).padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically) {
                    if (!narrow) Icon(tab.icon, null, Modifier.size(18.dp), tint)
                    Text(tab.label, Modifier.weight(1f, fill = false), color = tint, maxLines = 1,
                        fontSize = with(androidx.compose.ui.platform.LocalDensity.current) {
                            minOf(MaterialTheme.typography.labelLarge.fontSize.value, ((tabWidth - 12.dp) / 5.6f).toSp().value).sp
                        },
                        style = MaterialTheme.typography.labelLarge)
                    if (!narrow && count != null && count > 0) {
                        Text(count.toString(), color = tint, style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.background(tint.copy(.10f), CircleShape).padding(6.dp, 1.dp))
                    }
                }
            }
        }
    }
}

@Composable
internal fun StudioCard(onClick: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .982f else 1f, spring(stiffness = 600f), label = "Press")
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth().scale(scale),
        shape = RoundedCornerShape(20.dp), interactionSource = interactions,
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerLow, contentColor = colors.onSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = BorderStroke(1.dp, colors.outlineVariant), content = content)
}

@Composable
internal fun EmptyVaultCard(icon: ImageVector, title: String, subtitle: String, badgeText: String) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(Modifier.size(158.dp).background(Brush.radialGradient(
            listOf(colors.primary.copy(.15f), Color.Transparent))), contentAlignment = Alignment.Center) {
            for (tilt in listOf(-14f, 12f, 0f)) {
                val face = tilt == 0f
                Box(Modifier.rotate(tilt).size(96.dp, 76.dp)
                    .background(if (face) colors.surfaceContainerLow else colors.primaryContainer, RoundedCornerShape(18.dp))
                    .border(1.dp, colors.primary.copy(.28f), RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center) {
                    if (face) Icon(icon, null, Modifier.size(40.dp), tint = colors.primary)
                }
            }
        }
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(subtitle, Modifier.padding(top = 8.dp, bottom = 18.dp).widthIn(max = 320.dp),
            style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
        Text(badgeText, Modifier.background(colors.primaryContainer, CircleShape).padding(14.dp, 7.dp),
            color = colors.onPrimaryContainer, style = MaterialTheme.typography.labelMedium)
        Spacer(Modifier.height(76.dp))
    }
}

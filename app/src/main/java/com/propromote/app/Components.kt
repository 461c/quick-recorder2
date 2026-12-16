package com.propromote.app

import androidx.compose.animation.*
import androidx.compose.ui.draw.scale
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

internal val LocalCardHeaderColor = staticCompositionLocalOf { Color.Unspecified }
@Composable
internal fun FloatingNavItem(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Surface(onClick = onClick, enabled = enabled, shape = CircleShape,
        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer) {
        Row(Modifier.height(54.dp).padding(horizontal = 17.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = label)
            AnimatedVisibility(visible = selected, enter = expandHorizontally() + fadeIn(), exit = shrinkHorizontally() + fadeOut()) {
                Text(label, Modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
        }
    }
}

internal val PageHeadingTop = 14.dp

@Composable
internal fun PageHeading(title: String) {
    Text(title, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
}

@Composable
internal fun SettingsHeading(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.primaryContainer) { Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { Icon(icon, null, tint = MaterialTheme.colorScheme.onPrimaryContainer) } }
        Spacer(Modifier.width(14.dp))
        Column { Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold); if (subtitle.isNotEmpty()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
internal fun SectionCard(title: String, modifier: Modifier = Modifier, flush: Boolean = false, edit: (() -> Unit)? = null, swap: (() -> Unit)? = null, mirrored:Boolean=false, bodyClick:(()->Unit)?=null, content: @Composable ColumnScope.() -> Unit) {
    Card(modifier = modifier, shape = RoundedCornerShape(28.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.fillMaxWidth().then(if(bodyClick!=null) Modifier.clickable(onClick=bodyClick) else Modifier)) {
            Row(Modifier.fillMaxWidth().background(LocalCardHeaderColor.current).padding(start = 22.dp, end = 10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f).padding(vertical=16.dp), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                if(swap != null) IconButton(onClick=swap) {
                    Icon(Icons.Default.SwapHoriz,LocalLanguage.current["切换今日与最近记录"],modifier=Modifier.scale(if(mirrored) -1f else 1f,1f),tint=MaterialTheme.colorScheme.onPrimaryContainer)
                }
                if(edit != null) IconButton(onClick=edit) { Icon(Icons.Default.Edit, LocalLanguage.current["编辑"],tint=MaterialTheme.colorScheme.onPrimaryContainer) }

            }
            Column(Modifier.fillMaxWidth().padding(if(flush) 0.dp else 22.dp), content = content)
        }
    }
}


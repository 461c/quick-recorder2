package com.propromote.app

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.runtime.saveable.rememberSaveable
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsScreen(openBackup: () -> Unit,openTiles: () -> Unit,scroll: ScrollState,themeColor: String,
                            themeMode: String,colorChange: (String) -> Unit,modeChange: (String) -> Unit,
                            languageChange: (UiLanguage) -> Unit) {
    val lang = LocalLanguage.current
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(start=22.dp,top=PageHeadingTop,end=22.dp,bottom=22.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)) {
        PageHeading(lang["设置"])
        Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                SettingsHeading(Icons.Default.Palette, lang["外观"], lang["选择喜欢的颜色和显示方式"])
                Text(lang["主题颜色"], style = MaterialTheme.typography.titleSmall)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    listOf("系统", "紫色", "蓝色", "绿色", "橙色", "红色", "粉色", "青色", "靛色", "棕色").forEach { color ->
                        val swatch = if (color == "系统") { if (Build.VERSION.SDK_INT >= 31) remember(context) { dynamicLightColorScheme(context).primary } else appColors("紫色", false).primary } else swatchColor(color)
                        Surface(onClick = { colorChange(color) }, shape = CircleShape, color = swatch, modifier = Modifier.size(46.dp).semantics { contentDescription = if (color == "系统") lang["跟随系统颜色"] else lang[color] }) {
                            Box(contentAlignment = Alignment.Center) { if (themeColor == color) Icon(Icons.Default.Check, lang["已选"], tint = Color.White) else if (color == "系统") Icon(Icons.Default.Palette, lang["系统颜色"], tint = Color.White) }
                        }
                    }
                }
                Text(lang["显示模式"], style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("跟随系统", "浅色", "深色").forEach { mode -> FilterChip(selected = themeMode == mode, onClick = { modeChange(mode) }, label = { Text(lang[mode]) }, leadingIcon = if (themeMode == mode) ({ Icon(Icons.Default.Check, null, Modifier.size(18.dp)) }) else null) }
                }
                Text(lang["语言"], style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    UiLanguage.entries.forEach { option ->
                        FilterChip(
                            selected = lang == option,
                            onClick = { languageChange(option) },
                            label = { Text(option.label) },
                            leadingIcon = if (lang == option) ({
                                Icon(Icons.Default.Check, null, Modifier.size(18.dp))
                            }) else null
                        )
                    }
                }
            }
        }
        Surface(onClick = openTiles,
            shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    SettingsHeading(Icons.Default.TouchApp, lang["控制中心"], lang["为三个快捷开关选择项目"])
                }
                Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Surface(onClick = openBackup,
            shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    SettingsHeading(Icons.Default.Folder, lang["历史备份"], lang["导入或导出历史记录"])
                }
                Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        TextButton(onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/461c/quick-recorder2"))) }, modifier = Modifier.align(Alignment.CenterHorizontally)) { Icon(Icons.AutoMirrored.Filled.OpenInNew, null); Spacer(Modifier.width(8.dp)); Text(lang["项目仓库"]) }
        Text("${lang["瞬记"]} · ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.align(Alignment.CenterHorizontally))
        Spacer(Modifier.height(90.dp))
    }
}

@Composable
private fun SettingsBlock(content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable
internal fun BackupScreen(back: () -> Unit, busy: Boolean, backup: (Uri,Boolean) -> Unit) {
    val lang = LocalLanguage.current
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {
        it?.let { uri -> backup(uri,false) }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        it?.let { uri -> backup(uri,true) }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = back, enabled = !busy) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, lang["返回设置"])
            }
            Text(lang["历史备份"], style = MaterialTheme.typography.headlineSmall)
        }
        SettingsBlock {
            SettingsHeading(Icons.Default.FileUpload, lang["导出历史"], lang["保存项目、记录、自定义字段"])
            Text(lang["导出的 JSON 文件为明文，请妥善保管。"], style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            FilledTonalButton(onClick = { export.launch("QuickRecorder.json") },
                enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text(lang["导出"]) }
        }
        SettingsBlock {
            SettingsHeading(Icons.Default.FileDownload, lang["导入历史"], lang["从 JSON 备份中追加记录"])
            Text(lang["不会覆盖已有记录。重复导入会生成副本。"], style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            FilledTonalButton(onClick = { importer.launch(arrayOf("application/json","text/plain")) },
                enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text(lang["导入"]) }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())

        Spacer(Modifier.height(90.dp))
    }
}

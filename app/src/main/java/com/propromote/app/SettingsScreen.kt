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
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.luminance
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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

@Composable
internal fun SettingsPage(title:String,back:()->Unit,content:@Composable ColumnScope.()->Unit) {
    val scroll=rememberScrollState()
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(top=8.dp)) {
        Header(title,back,scroll.canScrollBackward)
        Column(Modifier.fillMaxSize().padding(horizontal=20.dp).verticalScroll(scroll).padding(top=16.dp,bottom=116.dp),
            verticalArrangement=Arrangement.spacedBy(22.dp),content=content)
    }
}

@Composable
internal fun PreferenceGroup(title:String,caption:String?=null,content:@Composable ColumnScope.()->Unit) {
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(9.dp)) {
        Text(title,Modifier.padding(horizontal=12.dp),style=MaterialTheme.typography.titleSmall,
            color=MaterialTheme.colorScheme.primary)
        Surface(Modifier.fillMaxWidth(),shape=RoundedCornerShape(26.dp),color=MaterialTheme.colorScheme.surfaceContainerLow) {
            Column(Modifier.fillMaxWidth(),content=content)
        }
        if(caption!=null) Text(caption,Modifier.padding(horizontal=12.dp),
            style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun PreferenceRow(icon:ImageVector,title:String,subtitle:String?=null,
        action:(()->Unit)?=null,checked:Boolean?=null,change:((Boolean)->Unit)?=null,
        end:@Composable ()->Unit={}) {
    val colors=MaterialTheme.colorScheme
    val target=when {
        checked!=null && change!=null -> Modifier.toggleable(checked,role=Role.Switch,onValueChange=change)
        action!=null -> Modifier.clickable(onClick=action)
        else -> Modifier
    }
    Row(Modifier.fillMaxWidth().then(target).heightIn(min=72.dp).padding(horizontal=17.dp,vertical=12.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)) {
        Box(Modifier.size(40.dp).background(colors.primaryContainer,CircleShape),contentAlignment=Alignment.Center) {
            Icon(icon,null,Modifier.size(21.dp),tint=colors.onPrimaryContainer)
        }
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)) {
            Text(title,style=MaterialTheme.typography.titleMedium)
            if(subtitle!=null) Text(subtitle,style=MaterialTheme.typography.bodySmall,
                color=colors.onSurfaceVariant)
        }
        if(checked!=null) Switch(checked,null)
        else end()
    }
}

@Composable
internal fun PreferenceChoice(labels:List<String>,selected:Int,icons:List<ImageVector> = emptyList(),select:(Int)->Unit) {
    val colors=MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().background(colors.surfaceContainerLow,RoundedCornerShape(26.dp)).padding(6.dp),
        horizontalArrangement=Arrangement.spacedBy(4.dp)) {
        labels.forEachIndexed { i,label ->
            val active=selected==i
            val bg by animateColorAsState(if(active) colors.primaryContainer else Color.Transparent,tween(190),label="选项背景")
            val fg by animateColorAsState(if(active) colors.onPrimaryContainer else colors.onSurfaceVariant,tween(190),label="选项文字")
            Surface(Modifier.weight(1f),color=bg,contentColor=fg,shape=RoundedCornerShape(21.dp)) {
                Column(Modifier.fillMaxWidth().selectable(active,role=Role.RadioButton) { select(i) }
                    .heightIn(min=48.dp).padding(horizontal=4.dp,vertical=10.dp),
                    horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(6.dp,Alignment.CenterVertically)) {
                    if(icons.isNotEmpty()) Icon(icons[i],null,Modifier.size(23.dp))
                    Text(label,style=MaterialTheme.typography.labelLarge,textAlign=androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
        }
    }
}

@Composable
internal fun AppearanceScreen(back:()->Unit,themeColor:String,themeMode:String,
        colorChange:(String)->Unit,modeChange:(String)->Unit,languageChange:(UiLanguage)->Unit) {
    val lang=LocalLanguage.current
    val context=LocalContext.current
    SettingsPage(lang["外观"],back) {
        val modes=listOf("跟随系统","浅色","深色")
        PreferenceGroup(lang["显示模式"]) {
            PreferenceChoice(modes.map { lang[it] },modes.indexOf(themeMode),
                listOf(Icons.Default.BrightnessAuto,Icons.Default.LightMode,Icons.Default.DarkMode)) { modeChange(modes[it]) }
        }
        PreferenceGroup(lang["主题颜色"]+"  ·  "+lang[themeColor]) {
            Column(Modifier.padding(horizontal=12.dp,vertical=14.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                listOf("系统","紫色","蓝色","绿色","橙色","红色","粉色","青色","靛色","棕色").chunked(5).forEach { line ->
                    Row(Modifier.fillMaxWidth()) {
                        line.forEach { color ->
                            val system=color=="系统"
                            val swatch=if(system) dynamicLightColorScheme(context).primary else swatchColor(color)
                            val active=themeColor==color
                            val outline by animateColorAsState(if(active) swatch else Color.Transparent,tween(180),label="色环")
                            Box(Modifier.weight(1f).height(52.dp).clip(CircleShape)
                                .selectable(active,role=Role.RadioButton) { colorChange(color) }
                                .semantics { contentDescription=lang[if(system) "跟随系统颜色" else color] },contentAlignment=Alignment.Center) {
                                Surface(Modifier.size(48.dp).border(2.dp,outline,CircleShape).padding(5.dp),
                                    shape=CircleShape,color=swatch) {
                                    Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) {
                                        if(active || system) Icon(if(active) Icons.Default.Check else Icons.Default.Palette,null,
                                            Modifier.size(21.dp),tint=if(swatch.luminance()>.35f) Color.Black else Color.White)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        PreferenceGroup(lang["语言"]) {
            PreferenceChoice(UiLanguage.entries.map { it.label },lang.ordinal) { languageChange(UiLanguage.entries[it]) }
        }
    }
}

@Composable
internal fun SettingsScreen(openBackup: () -> Unit,openPrivacy: () -> Unit,openAppearance:()->Unit,openWidgets:()->Unit,openLicenses:()->Unit,scroll:ScrollState) {
    val lang = LocalLanguage.current
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().statusBarBlur().verticalScroll(scroll).statusBarsPadding().padding(start=22.dp,top=PageHeadingTop,end=22.dp,bottom=22.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)) {
        PageHeading(lang["设置"])
        Surface(onClick = openAppearance,
            shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    SettingsHeading(Icons.Default.Palette, lang["外观"], lang["主题与语言"])
                }
                Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Surface(onClick = openWidgets,
            shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    SettingsHeading(Icons.Default.Bolt, lang["快捷方式"], lang["小组件与控制中心"])
                }
                Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Surface(onClick = openPrivacy,
            shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    SettingsHeading(Icons.Default.Lock, lang["隐私安全"], lang["访问与显示保护"])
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
        Column(Modifier.align(Alignment.CenterHorizontally), horizontalAlignment = Alignment.CenterHorizontally) {
            SettingsLink(lang["开源许可"], openLicenses)
            SettingsLink(lang["项目仓库"]) {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/461c/quick-recorder2")))
            }
        }
        Text("${lang["瞬记"]} · ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.align(Alignment.CenterHorizontally))
        Spacer(Modifier.height(90.dp))
    }
}

@Composable
internal fun BackupScreen(back:()->Unit,busy:Boolean,choose:(Transfer)->Unit,file:PickedFile?,
                          cancel:()->Unit,backup:(PickedFile,CharArray,Boolean,ZipMode)->Unit) {
    val lang=LocalLanguage.current
    SettingsPage(lang["历史备份"],{ if(!busy) back() }) {
        if(busy) {
            PreferenceGroup(lang["历史备份"]) {
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(24.dp))
            }
        } else if(file==null) {
            PreferenceGroup(lang["导出历史"],lang["选择保存位置后设置加密方式。"]) {
                PreferenceRow(Icons.Default.FileUpload,lang["导出 ZIP"],lang["默认全部加密"],action={choose(Transfer.EXPORT)}) {
                    Icon(Icons.Default.ChevronRight,null)
                }
            }
            PreferenceGroup(lang["导入历史"],lang["不会覆盖已有记录。重复导入会生成副本。"]) {
                PreferenceRow(Icons.Default.FileDownload,lang["导入 ZIP"],lang["自动识别加密方式"],action={choose(Transfer.IMPORT)}) {
                    Icon(Icons.Default.ChevronRight,null)
                }
            }
        } else {
            val exporting=file.mode==Transfer.EXPORT
            var includeImages by remember(file) { mutableStateOf(true) }
            var password by remember(file) { mutableStateOf("") }
            var confirm by remember(file) { mutableStateOf("") }
            val context=LocalContext.current
            var mode by remember(file) { mutableStateOf(ZipMode.FULL) }
            var loading by remember(file) { mutableStateOf(!exporting) }
            var failed by remember(file) { mutableStateOf(false) }
            LaunchedEffect(file) {
                if(!exporting) {
                    try {
                        val encrypted=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            requireNotNull(context.contentResolver.openInputStream(file.uri)).use { Archive.needsPassword(it) }
                        }
                        mode=if(encrypted) ZipMode.FULL else ZipMode.PLAIN
                    } catch(e:kotlinx.coroutines.CancellationException) { throw e }
                    catch(e:Exception) { failed=true }
                    finally { loading=false }
                }
            }
            val locked=mode!=ZipMode.PLAIN
            val valid=!loading && !failed && (!locked || if(exporting) password.trim().length>=12 && confirm==password else password.isNotEmpty())
            if(exporting) {
                PreferenceGroup(lang["加密方式"]) {
                    ZipMode.entries.forEach { option ->
                        if(includeImages || option!=ZipMode.RECORDS) {
                            val icon=when(option) {
                                ZipMode.FULL->Icons.Default.Lock
                                ZipMode.RECORDS->Icons.Default.Image
                                ZipMode.PLAIN->Icons.Default.LockOpen
                            }
                            val note=when(option) {
                                ZipMode.FULL->"AES-256"
                                ZipMode.RECORDS->lang["图片无需密码即可查看。"]
                                ZipMode.PLAIN->lang["任何拿到文件的人都能查看全部内容。"]
                            }
                            PreferenceRow(icon,lang[option.title],note,action={
                                mode=option
                                if(option==ZipMode.PLAIN) { password=""; confirm="" }
                            }) { RadioButton(mode==option,null) }
                        }
                    }
                }
                PreferenceGroup(lang["导出内容"]) {
                    PreferenceRow(Icons.Default.Image,lang["包含图片"],checked=includeImages,change={
                        includeImages=it
                        if(!it && mode==ZipMode.RECORDS) mode=ZipMode.FULL
                    })
                }
            }
            if(loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            else if(failed) Text(lang["备份操作失败"],color=MaterialTheme.colorScheme.error)
            else if(locked) {
                PreferenceGroup(lang["备份密码"],if(exporting) lang["至少 12 个字符，建议使用随机长密码。忘记密码将无法恢复。"] else null) {
                    Column(Modifier.padding(18.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                        PasswordBox(password,lang["备份密码"]) { password=it }
                        if(exporting) PasswordBox(confirm,lang["再次输入密码"]) { confirm=it }
                    }
                }
            } else if(!exporting) {
                PreferenceGroup(lang["导入 ZIP"]) {
                    PreferenceRow(Icons.Default.LockOpen,lang["不加密"],lang["请只导入来源可信的备份。"])
                }
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                FilledTonalButton(onClick=cancel,modifier=Modifier.weight(1f).heightIn(min=52.dp)) { Text(lang["取消"]) }
                Button(enabled=valid,onClick={
                    val key=password.toCharArray()
                    password=""
                    confirm=""
                    backup(file,key,includeImages,mode)
                },modifier=Modifier.weight(1f).heightIn(min=52.dp)) { Text(lang[if(exporting) "导出" else "导入"]) }
            }
        }
    }
}

@Composable
private fun PasswordBox(value:String,label:String,change:(String)->Unit) {
    OutlinedTextField(value,change,Modifier.fillMaxWidth(),singleLine=true,shape=RoundedCornerShape(18.dp),label={Text(label)},
        keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Password,autoCorrectEnabled=false),
        visualTransformation=PasswordVisualTransformation())
}

@Composable
internal fun PrivacyScreen(host:MainActivity,back:()->Unit) {
    val lang=LocalLanguage.current
    val settings=remember { host.getSharedPreferences("settings",android.content.Context.MODE_PRIVATE) }
    SettingsPage(lang["隐私安全"],back) {
        @Composable fun Toggle(key:String,label:String,icon:ImageVector) {
            var checked by remember(key) { mutableStateOf(settings.getBoolean(key,false)) }
            PreferenceRow(icon,lang[label],checked=checked,change={
                checked=it
                settings.edit().putBoolean(key,it).apply()
                host.applyPrivacy()
            })
        }
        PreferenceGroup(lang["访问权限"]) {
            Toggle("app_lock","应用锁",Icons.Default.Fingerprint)
            Toggle("tile_lock","锁屏快捷记录需解锁",Icons.Default.PhonelinkLock)
        }
        PreferenceGroup(lang["屏幕保护"],lang["禁止截屏时，系统也可能隐藏后台预览。"]) {
            Toggle("block_capture","禁止截屏和录屏",Icons.Default.Screenshot)
            Toggle("hide_preview","隐藏后台预览",Icons.Default.VisibilityOff)
        }
        FilledTonalButton(onClick={host.lock()},modifier=Modifier.fillMaxWidth().heightIn(min=52.dp)) {
            Icon(Icons.Default.Lock,null,Modifier.size(19.dp))
            Spacer(Modifier.width(9.dp))
            Text(lang["立即锁定"])
        }
    }
}

@Composable
internal fun ShortcutPicker(title:String,projects:List<Project>,selected:Long,dismiss:()->Unit,select:(Long)->Unit) {
    val lang=LocalLanguage.current
    AlertDialog(onDismissRequest=dismiss,title={Text(title)},text={
        LazyColumn(Modifier.heightIn(max=360.dp)) {
            items(listOf(Project(0,lang["未绑定"],emptyList()))+projects,key={it.id}) { p ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .selectable(selected==p.id,role=Role.RadioButton) { select(p.id) }
                    .padding(horizontal=10.dp,vertical=15.dp),verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                    RadioButton(selected==p.id,null)
                    Text(if(p.id==0L) p.name else p.emoji+"  "+p.name)
                }
            }
        }
    },confirmButton={TextButton(onClick=dismiss) { Text(lang["取消"]) }})
}

@Composable
private fun SettingsLink(label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Icon(Icons.AutoMirrored.Filled.OpenInNew, null)
        Spacer(Modifier.width(8.dp))
        Text(label)
    }
}

@Composable
internal fun LicensesScreen(back: () -> Unit) {
    val lang = LocalLanguage.current
    val resources = LocalContext.current.resources
    val license = remember(resources) {
        resources.openRawResource(R.raw.apache_license).bufferedReader().use { it.readText() }
    }
    SettingsPage(lang["开源许可"], back) {
        PreferenceGroup(lang["主要开源组件"]) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                for ((name, author) in listOf(
                    "AndroidX Activity · Lifecycle" to "Android Open Source Project",
                    "Jetpack Compose · Material 3 · Material Icons" to "Android Open Source Project",
                    "Kotlin · kotlinx.coroutines" to "JetBrains",
                    "Zip4j" to "Srikanth Reddy Lingala"
                )) {
                    Column {
                        Text(name, style = MaterialTheme.typography.titleMedium)
                        Text(author, style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        PreferenceGroup("Apache License 2.0") {
            androidx.compose.foundation.text.selection.SelectionContainer {
                Text(license, Modifier.padding(20.dp), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

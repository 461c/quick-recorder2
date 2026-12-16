package com.propromote.app

import android.content.Context
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.style.TextOverflow
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { Recorder() }
    }
}

private val stamp = DateTimeFormatter.ofPattern("MM月dd日  HH:mm:ss")
private fun projectIcon(name: String) = when {
    name.contains("视频") || name.contains("电影") -> Icons.Default.PlayCircle
    name.contains("阅读") || name.contains("读书") -> Icons.Default.Book
    name.contains("运动") || name.contains("跑步") -> Icons.Default.DirectionsRun
    name.contains("咖啡") || name.contains("喝水") -> Icons.Default.LocalCafe
    else -> Icons.Default.BookmarkBorder
}

@Composable
private fun Recorder() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("settings", Context.MODE_PRIVATE) }
    var themeColor by remember { mutableStateOf(prefs.getString("theme_color","系统") ?: "系统") }
    var themeMode by remember { mutableStateOf(prefs.getString("theme_mode","跟随系统") ?: "跟随系统") }
    val db = remember { Records(context.applicationContext) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var filter by rememberSaveable { mutableLongStateOf(0L) }
    var projects by remember { mutableStateOf(emptyList<Project>()) }
    var entries by remember { mutableStateOf(emptyList<Entry>()) }
    var project by remember { mutableStateOf<Project?>(null) }
    var entry by remember { mutableStateOf<Entry?>(null) }
    var today by remember { mutableStateOf(LocalDate.now()) }
    var ready by remember { mutableStateOf(false) }
    val queue = remember { kotlinx.coroutines.channels.Channel<suspend () -> Unit>(kotlinx.coroutines.channels.Channel.UNLIMITED) }
    LaunchedEffect(db) {
        try {
            withContext(Dispatchers.IO) { db.projects() to db.entries() }.let {
                projects = it.first
                entries = it.second
            }
            ready = true
            for (task in queue) try { task() } catch (e: android.database.SQLException) {
                scope.launch { snackbar.showSnackbar("未能保存，请检查可用空间") }
            }
        } finally { db.close() }
    }
    LaunchedEffect(Unit) {
        while (true) {
            today = LocalDate.now()
            delay(10000)
        }
    }
    BackHandler(tab != 0) { tab = 0 }
    val selected = remember(entries,filter) { entries.filter { filter == 0L || it.project == filter } }
    val counts = remember(entries,today) { entries.filter { it.local().toLocalDate() == today }.groupingBy { it.project }.eachCount() }
    val trend = remember(selected,today) { week(selected.map { it.local().toLocalDate() },today) }
    val blank = Project(0,"",listOf("备忘录","视频链接"))
    val dark = when (themeMode) { "深色" -> true; "浅色" -> false; else -> isSystemInDarkTheme() }
    val config = androidx.compose.ui.platform.LocalConfiguration.current
    val colorScheme = remember(themeColor,dark,config,context) {
        val baseColors = if (themeColor == "系统" && Build.VERSION.SDK_INT >= 31) { if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context) } else appColors(themeColor, dark)
        if (dark) baseColors.copy(surface = Color.Black, background = Color.Black) else baseColors.copy(surfaceContainerLow = lerp(baseColors.surfaceContainerLow, baseColors.primary, .025f))
    }
    val activity = context as? ComponentActivity
    LaunchedEffect(activity,dark) {
        activity?.window?.let { window ->
            WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = !dark
            WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightNavigationBars = !dark
            if (Build.VERSION.SDK_INT >= 29) window.isStatusBarContrastEnforced = false
        }
    }
    MaterialTheme(colorScheme = colorScheme) {
        CompositionLocalProvider(
            LocalCardHeaderColor provides if (dark) colorScheme.primaryContainer else lerp(colorScheme.primaryContainer, colorScheme.primary, .08f)
        ) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        Scaffold(snackbarHost = { SnackbarHost(snackbar,Modifier.padding(bottom=88.dp)) }, containerColor = MaterialTheme.colorScheme.surface) { padding ->
            Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {

                val colors = MaterialTheme.colorScheme
                val lists = listOf(rememberLazyListState(),rememberLazyListState(),rememberLazyListState())
                LazyColumn(Modifier.fillMaxSize(),state=lists[tab],
                    contentPadding=PaddingValues(18.dp,28.dp,18.dp,116.dp),
                    verticalArrangement=Arrangement.spacedBy(16.dp)) {
                    item { PageHeading(listOf("瞬记","统计","设置")[tab]) }
                    if (!ready) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                    else when(tab) {
                        0 -> {
                            item {
                                SectionCard("今天  ·  "+today.format(DateTimeFormatter.ofPattern("M 月 d 日"))) {
                                    Row(verticalAlignment=Alignment.CenterVertically) {
                                        Text(counts.values.sum().toString(),style=MaterialTheme.typography.displayMedium,color=colors.primary)
                                        Text("  次记录",Modifier.weight(1f))
                                        FilledTonalButton(onClick={ project = blank }) { Icon(Icons.Default.Add,null); Text("新项目") }
                                    }
                                    if (projects.isEmpty()) {
                                        Spacer(Modifier.height(14.dp))
                                        Text("从阅读、运动或看视频开始。创建项目后，轻点一下就能记一次。",color=colors.onSurfaceVariant)
                                    }
                                }
                            }
                            items(projects.chunked(2)) { pair ->
                                Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                                    pair.forEach { p ->
                                        Surface(onClick={
                                            val tappedAt = System.currentTimeMillis()
                                            queue.trySend {
                                                val e = withContext(Dispatchers.IO) { db.record(p.id, tappedAt) }
                                                entries = listOf(e) + entries
                                                snackbar.currentSnackbarData?.dismiss()
                                                scope.launch {
                                                    if(snackbar.showSnackbar(p.name+"  已记录","补充",duration=SnackbarDuration.Short)==SnackbarResult.ActionPerformed && entries.contains(e)) entry=e
                                                }
                                            }
                                        },modifier=Modifier.weight(1f),shape=RoundedCornerShape(28.dp),color=colors.surfaceContainerLow) {
                                            Column(Modifier.padding(18.dp)) {
                                                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                                                    Icon(projectIcon(p.name),null,tint=colors.primary)
                                                    Surface(shape=CircleShape,color=colors.primaryContainer) {
                                                        Icon(Icons.Default.Add,"记录一次",Modifier.padding(8.dp))
                                                    }
                                                }
                                                Spacer(Modifier.height(16.dp))
                                                Text(p.name,style=MaterialTheme.typography.titleMedium,maxLines=1,overflow=TextOverflow.Ellipsis)
                                                Text("今日  "+(counts[p.id] ?: 0)+" 次",color=colors.primary,style=MaterialTheme.typography.bodyMedium)
                                            }
                                        }
                                    }
                                    if(pair.size==1) Spacer(Modifier.weight(1f))
                                }
                            }
                            if(entries.isNotEmpty()) item {
                                SectionCard("最近记录") {
                                    entries.take(4).forEach { e ->
                                        EntryRow(e,projects) { entry=e }
                                    }
                                }
                            }
                        }
                        1 -> {
                            item {
                                LazyRow(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                                    items(listOf(blank.copy(name="全部"))+projects) { p ->
                                        FilterChip(filter==p.id,{ filter=p.id },{ Text(p.name) })
                                    }
                                }
                            }
                            item {
                                SectionCard("近 7 天  ·  "+trend.sum()+" 次") {
                                    Row(verticalAlignment=Alignment.Bottom) {
                                        trend.forEachIndexed { i,n ->
                                            Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally) {
                                                Text(n.toString(),style=MaterialTheme.typography.labelSmall)
                                                Spacer(Modifier.padding(vertical=7.dp).width(18.dp)
                                                    .height((5+84f*n/maxOf(1,trend.maxOrNull() ?: 1)).dp)
                                                    .background(if(i==6) colors.primary else colors.primaryContainer,CircleShape))
                                                Text(if(i==6) "今天" else today.minusDays(6L-i).dayOfMonth.toString(),style=MaterialTheme.typography.labelMedium)
                                            }
                                        }
                                    }
                                }
                            }
                            item { Text("全部明细  ·  "+selected.size+" 次",Modifier.padding(start=8.dp),style=MaterialTheme.typography.titleMedium) }
                            if(selected.isEmpty()) item { Text("还没有记录，去首页点一下项目吧。",Modifier.padding(8.dp)) }
                            items(selected,key={ "entry"+it.id }) { e ->
                                Surface(shape=RoundedCornerShape(24.dp),color=colors.surfaceContainerLow) {
                                    Box(Modifier.padding(horizontal=18.dp,vertical=4.dp)) { EntryRow(e,projects) { entry=e } }
                                }
                            }
                        }
                        else -> {
                            item {
                                SectionCard("项目与字段") {
                                    projects.forEach { p ->
                                        Row(Modifier.fillMaxWidth().clickable { project=p }.padding(vertical=12.dp),verticalAlignment=Alignment.CenterVertically) {
                                            Column(Modifier.weight(1f)) {
                                                Text(p.name,style=MaterialTheme.typography.titleMedium)
                                                Text(p.fields.joinToString(" · ").ifEmpty { "仅计次" },color=colors.onSurfaceVariant)
                                            }
                                            Icon(Icons.Default.Edit,"编辑项目")
                                        }
                                    }
                                    TextButton(onClick={project=blank}) { Text("＋ 新建项目") }
                                }
                            }
                            item {
                                SectionCard("外观") {
                                    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                                        listOf("跟随系统","浅色","深色").forEach { mode ->
                                            FilterChip(themeMode==mode,{
                                                themeMode=mode
                                                prefs.edit().putString("theme_mode",mode).apply()
                                            },{ Text(mode) })
                                        }
                                    }
                                    Spacer(Modifier.height(12.dp))
                                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                                        listOf("系统","紫色","蓝色","绿色","橙色","粉色","青色","靛色","棕色","红色").forEach { name ->
                                            IconButton(onClick={
                                                themeColor=name
                                                prefs.edit().putString("theme_color",name).apply()
                                            }) {
                                                Box(Modifier.size(36.dp).background(if(name=="系统") colors.primary else swatchColor(name),CircleShape),contentAlignment=Alignment.Center) {
                                                    if(themeColor==name) Icon(Icons.Default.Check,name,tint=Color.White)
                                                    else if(name=="系统") Text("系",color=Color.White)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                project?.let { p ->
                    ProjectDialog(p,projects,{project=null}) { changed ->
                        project=null
                        queue.trySend { projects=withContext(Dispatchers.IO) { db.save(changed); db.projects() } }
                    }
                }
                entry?.let { e ->
                    EntryDialog(e,projects.first { it.id==e.project },{entry=null}) { changed ->
                        entry=null
                        queue.trySend {
                            withContext(Dispatchers.IO) { if(changed==null) db.delete(e) else db.update(changed) }
                            entries=entries.mapNotNull { if(it.id==e.id) changed else it }
                        }
                    }
                }
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp).shadow(30.dp, CircleShape, ambientColor = Color.Black.copy(alpha = if (dark) .48f else .22f), spotColor = Color.Black.copy(alpha = if (dark) .48f else .22f))) {
                    Row(Modifier.padding(5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        FloatingNavItem("记录",Icons.Default.Edit,tab==0,true){tab=0}
                        FloatingNavItem("统计",Icons.Default.BarChart,tab==1,true){tab=1}
                        FloatingNavItem("设置",Icons.Default.Settings,tab==2,true){tab=2}
                    }
                }
            }
        }
        Column(Modifier.align(Alignment.TopCenter)) {
            Spacer(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(MaterialTheme.colorScheme.surface))
            Box(Modifier.fillMaxWidth().height(20.dp).background(Brush.verticalGradient(listOf(MaterialTheme.colorScheme.surface, Color.Transparent))))
        }
        }
        }
        }
}



@Composable
private fun EntryRow(e: Entry, projects: List<Project>, open: () -> Unit) {
    val p=projects.first { it.id==e.project }
    Row(Modifier.fillMaxWidth().clickable(onClick=open).padding(vertical=12.dp),verticalAlignment=Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(p.name,style=MaterialTheme.typography.titleMedium)
            Text(e.local().format(stamp),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            if(e.values.isNotEmpty()) Text(e.values.values.joinToString(" · "),maxLines=1,overflow=TextOverflow.Ellipsis)
        }
        Text(if(e.values.isEmpty()) "补充" else "编辑",color=MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun ProjectDialog(p: Project, all: List<Project>, close: () -> Unit, save: (Project)->Unit) {
    var name by rememberSaveable { mutableStateOf(p.name) }
    var fields by rememberSaveable { mutableStateOf(p.fields.joinToString("\n")) }
    val duplicate=all.any { it.id!=p.id && it.name==name.trim() }
    AlertDialog(onDismissRequest=close,title={Text(if(p.id==0L) "新建项目" else "编辑项目")},
        text={
            Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(name,{name=it},singleLine=true,label={Text("项目名称")},isError=duplicate)
                if(duplicate) Text("已有同名项目",color=MaterialTheme.colorScheme.error)
                OutlinedTextField(fields,{fields=it},label={Text("自定义字段")},minLines=3)
                Text("每行一个字段，留空只计次。已填写的内容会保留在原记录中。",style=MaterialTheme.typography.bodySmall)
            }
        },confirmButton={Button(enabled=name.isNotBlank() && !duplicate,onClick={
            save(p.copy(name=name.trim(),fields=fields.lines().map { it.trim() }.filter { it.isNotEmpty() }.distinct()))
        }) {Text("保存")}},dismissButton={TextButton(onClick=close){Text("取消")}})
}

@Composable
private fun EntryDialog(e: Entry, p: Project, close: () -> Unit, save: (Entry?)->Unit) {
    val context=LocalContext.current
    val values=remember(e.id) { mutableStateMapOf<String,String>().apply { putAll(e.values) } }
    var deleting by remember { mutableStateOf(false) }
    if(deleting) {
        AlertDialog(onDismissRequest={deleting=false},title={Text("删除这条记录？")},
            text={Text(p.name+" · "+e.local().format(stamp))},
            confirmButton={TextButton(onClick={save(null)}){Text("删除",color=MaterialTheme.colorScheme.error)}},
            dismissButton={TextButton(onClick={deleting=false}){Text("取消")}})
        return
    }
    AlertDialog(onDismissRequest=close,title={Text(p.name)},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            Text(e.local().format(DateTimeFormatter.ofPattern("yyyy 年 M 月 d 日  HH:mm:ss")))
            (p.fields+e.values.keys).distinct().ifEmpty { listOf("备忘录") }.forEach { field ->
                val value=values[field].orEmpty()
                OutlinedTextField(value,{values[field]=it},label={Text(field)},modifier=Modifier.fillMaxWidth(),maxLines=6)
                val uri=android.net.Uri.parse(value.trim())
                if(uri.scheme in listOf("http","https") && !uri.host.isNullOrBlank()) {
                    TextButton(onClick={
                        try { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,uri)) }
                        catch (_: android.content.ActivityNotFoundException) {
                            android.widget.Toast.makeText(context,"没有可用的浏览器",android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }) {Text("打开链接 ↗")}
                }
            }
            TextButton(onClick={deleting=true}) {Text("删除记录",color=MaterialTheme.colorScheme.error)}
        }
    },confirmButton={Button(onClick={save(e.copy(values=values.filterValues { it.isNotBlank() }))}){Text("保存")}},
        dismissButton={TextButton(onClick=close){Text("稍后再填")}})
}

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

private enum class Page(val depth:Int) {
    ROOT(0), WIDGETS(1), APPEARANCE(1), DAY(1), PROJECT(1), PRIVACY(1), BACKUP(1), ENTRY(2)
}

internal enum class Transfer { EXPORT, IMPORT, LEGACY }
internal data class PickedFile(val uri:android.net.Uri,val mode:Transfer)

class MainActivity : ComponentActivity() {
    private val settings by lazy { getSharedPreferences("settings",MODE_PRIVATE) }
    private fun lockEnabled()=settings.getBoolean("app_lock",true)
    internal fun applyPrivacy() {
        val flag=android.view.WindowManager.LayoutParams.FLAG_SECURE
        if(settings.getBoolean("block_capture",true)) window.addFlags(flag) else window.clearFlags(flag)
        val hide=settings.getBoolean("hide_preview",true)
        if(Build.VERSION.SDK_INT>=33) setRecentsScreenshotEnabled(!hide)
        else getSystemService(android.app.ActivityManager::class.java)?.appTasks?.firstOrNull()?.setExcludeFromRecents(hide)
    }
    internal var imageResult by mutableStateOf<PickedImage?>(null)
    private var imageTarget:Pair<Long,String>?=null
    private val photoPicker=registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()) { uri ->
        val dest=imageTarget
        imageTarget=null
        if(dest!=null) imageResult=PickedImage(dest.first,dest.second,uri?.takeIf { it.scheme=="content" })
        choosing=false
    }
    internal fun pickImage(id:Long,key:String) {
        imageTarget=id to key
        choosing=true
        photoPicker.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
    private var unlocked by mutableStateOf(false)
    private var prompting by mutableStateOf(false)
    private var choosing by mutableStateOf(false)
    private var picked by mutableStateOf<PickedFile?>(null)
    private var cancellation: android.os.CancellationSignal?=null
    private var foreground by mutableStateOf(false)
    private val export=registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/zip")) {
        selected(it,Transfer.EXPORT)
    }
    private val importer=registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) {
        selected(it,Transfer.IMPORT)
    }
    private val legacy=registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) {
        selected(it,Transfer.LEGACY)
    }
    private fun selected(uri:android.net.Uri?,mode:Transfer) {
        unlocked=false
        choosing=false
        picked=uri?.takeIf { it.scheme=="content" }?.let { PickedFile(it,mode) }
    }
    internal fun choose(mode:Transfer) {
        unlocked=false
        choosing=true
        when(mode) {
            Transfer.EXPORT -> export.launch("QuickRecorder.zip")
            Transfer.IMPORT -> importer.launch(arrayOf("application/zip","application/x-zip-compressed","application/octet-stream"))
            Transfer.LEGACY -> legacy.launch(arrayOf("application/json","text/plain"))
        }
    }
    internal fun lock() { unlocked=false }
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        applyPrivacy()
        unlocked=!lockEnabled()
        window.setHideOverlayWindows(true)
        window.decorView.importantForAutofill=android.view.View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        window.decorView.importantForContentCapture=android.view.View.IMPORTANT_FOR_CONTENT_CAPTURE_NO_EXCLUDE_DESCENDANTS
        enableEdgeToEdge()
        setContent {
            if(unlocked) Recorder(this,picked) { picked=null }
            else {
                val lang=UiLanguage.entries.firstOrNull { it.tag==getSharedPreferences("settings",MODE_PRIVATE).getString("language",null) } ?: UiLanguage.SIMPLIFIED
                MaterialTheme(colorScheme=appColors("紫色",isSystemInDarkTheme())) {
                    Surface(Modifier.fillMaxSize()) {
                        Column(Modifier.padding(32.dp),verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally) {
                            Icon(Icons.Default.Lock,null,Modifier.size(48.dp),tint=MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.height(18.dp))
                            Text(lang["瞬记"],style=MaterialTheme.typography.headlineMedium)
                            Spacer(Modifier.height(24.dp))
                            Button(enabled=!prompting,onClick={authenticate(lang)}) { Text(lang["解锁"]) }
                            if(!secure()) Text(lang["请先设置系统锁屏密码"])
                        }
                    }
                }
                LaunchedEffect(choosing,foreground) { if(foreground && !choosing && secure()) authenticate(lang) }
            }
        }
    }
    private fun secure()=getSystemService(android.app.KeyguardManager::class.java)?.isDeviceSecure==true
    private fun authenticate(lang:UiLanguage) {
        if(prompting || !foreground) return
        if(!secure()) {
            startActivity(android.content.Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS))
            return
        }
        val signal=android.os.CancellationSignal()
        cancellation=signal
        prompting=true
        android.hardware.biometrics.BiometricPrompt.Builder(this)
            .setTitle(lang["解锁瞬记"])
            .setAllowedAuthenticators(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG or
                android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL)
            .build().authenticate(signal,mainExecutor,object:android.hardware.biometrics.BiometricPrompt.AuthenticationCallback(){
                override fun onAuthenticationSucceeded(result:android.hardware.biometrics.BiometricPrompt.AuthenticationResult) {
                    if(cancellation!==signal) return
                    prompting=false
                    unlocked=foreground && !isFinishing && !isDestroyed
                }
                override fun onAuthenticationError(code:Int,message:CharSequence) {
                    if(cancellation===signal) prompting=false
                }
            })
    }
    override fun onResume() { super.onResume(); foreground=true }
    override fun onUserLeaveHint() { super.onUserLeaveHint(); foreground=false; if(lockEnabled()) unlocked=false }
    override fun onStop() {
        foreground=false
        if(lockEnabled()) unlocked=false
        super.onStop()
    }
    override fun onDestroy() {
        cancellation?.cancel()
        cancellation=null
        super.onDestroy()
    }
}

@Composable
private fun Recorder(host:MainActivity,picked:PickedFile?,clearFile:()->Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("settings", Context.MODE_PRIVATE) }
    var themeColor by remember { mutableStateOf(prefs.getString("theme_color","系统") ?: "系统") }
    var themeMode by remember { mutableStateOf(prefs.getString("theme_mode","跟随系统") ?: "跟随系统") }
    var lang by remember { mutableStateOf(UiLanguage.entries.firstOrNull { it.tag==prefs.getString("language","") } ?: UiLanguage.SIMPLIFIED) }
    var widgets by rememberSaveable { mutableStateOf(false) }
    var appearance by rememberSaveable { mutableStateOf(false) }
    var privacy by rememberSaveable { mutableStateOf(false) }
    var backup by remember { mutableStateOf(picked!=null) }
    var busy by remember { mutableStateOf(false) }
    val db = remember { Records(context.applicationContext) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var tab by rememberSaveable { mutableIntStateOf(if(picked!=null) 2 else 0) }
    var filter by rememberSaveable { mutableLongStateOf(0L) }
    var projects by remember { mutableStateOf(emptyList<Project>()) }
    var entries by remember { mutableStateOf(emptyList<Entry>()) }
    var project by remember { mutableStateOf<Project?>(null) }
    var unitSize by rememberSaveable { mutableIntStateOf(0) }
    var day by rememberSaveable { mutableStateOf<Long?>(null) }
    var recent by remember { mutableStateOf(prefs.getBoolean("home_recent",false)) }
    var entryId by rememberSaveable { mutableLongStateOf(0L) }
    val entry = entries.firstOrNull { it.id==entryId }
    var today by remember { mutableStateOf(LocalDate.now()) }
    var unavailable by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }
    val queue = remember { kotlinx.coroutines.channels.Channel<suspend () -> Unit>(kotlinx.coroutines.channels.Channel.UNLIMITED) }
    LaunchedEffect(db) {
        try {
            withContext(Dispatchers.IO) { db.projects() to db.entries() }.let {
                projects = it.first
                entries = it.second
            }
            ready = true
            for (task in queue) try { task() } catch (e: Exception) {
                if(e is CancellationException) throw e
                scope.launch { snackbar.showSnackbar(lang["保存失败"]) }
            }
        } catch(e:Exception) {
            if(e is CancellationException) throw e
            unavailable=true
        } finally { db.close() }
    }
    LaunchedEffect(host.imageResult,ready) {
        val image=host.imageResult ?: return@LaunchedEffect
        if(!ready) return@LaunchedEffect
        host.imageResult=null
        if(entries.none { it.id==image.id }) return@LaunchedEffect
        entryId=image.id
        val uri=image.uri ?: return@LaunchedEffect
        busy=true
        queue.trySend {
            try {
                val old=entries.first { it.id==image.id }
                val changed=withContext(Dispatchers.IO) {
                    db.attachImage(old,image.key,readPhoto(context,uri))
                }
                entries=entries.map { if(it.id==image.id) changed else it }
            } finally { busy=false }
        }
    }
    LaunchedEffect(db,queue) {
        tileRevision.collect {
            if(it>0) queue.trySend { entries=withContext(Dispatchers.IO) { db.entries() } }
        }
    }
    LaunchedEffect(Unit) {
        while (true) {
            today = LocalDate.now()
            delay(10000)
        }
    }

    var navigationEpoch by remember { mutableIntStateOf(0) }
    val subPage = day!=null || entry!=null || project!=null || backup || privacy || appearance || widgets
    fun back() {
        when {
            entryId!=0L -> entryId=0L
            day!=null -> day=null
            project!=null -> project=null
            widgets -> widgets=false
            appearance -> appearance=false
            privacy -> privacy=false
            backup -> if(!busy) { clearFile(); backup=false }
            else -> { navigationEpoch++; filter=0L; tab=0 }
        }
    }
    fun navigate(index:Int) {
        if(busy) return
        snackbar.currentSnackbarData?.dismiss()
        entryId=0L
        day=null
        project=null
        clearFile()
        backup=false
        widgets=false
        appearance=false
        privacy=false
        navigationEpoch++
        filter=0L
        tab=index
    }
    val ime=WindowInsets.ime
    val density=LocalDensity.current
    val typing by remember(ime,density) { derivedStateOf { ime.getBottom(density)>0 } }
    BackHandler(subPage || tab!=0) { back() }
    fun open(e: Entry) { snackbar.currentSnackbarData?.dismiss(); entryId=e.id }
    val selected = remember(entries,filter) {
        entries.filter { (filter==0L || it.project==filter) }
    }
    val todayCount = remember(entries,today) { entries.count { it.local().toLocalDate()==today } }
    val days = remember(selected) { selected.map { it.local().toLocalDate() } }
    val annual = remember(days) { spansOverTwoYears(days) }
    val blank = Project(0,"",emptyList())
    val dark = when (themeMode) { "深色" -> true; "浅色" -> false; else -> isSystemInDarkTheme() }
    val config = androidx.compose.ui.platform.LocalConfiguration.current
    val colorScheme = remember(themeColor,dark,config,context) {
        val baseColors = if (themeColor == "系统" && Build.VERSION.SDK_INT >= 31) { if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context) } else appColors(themeColor, dark)
        if (dark) baseColors.copy(surface = Color.Black, background = Color.Black) else baseColors.copy(surfaceContainerLow = lerp(baseColors.surfaceContainerLow, baseColors.primary, .025f))
    }
    val activity = context as? ComponentActivity
    LaunchedEffect(ready,entries,projects,today,lang) { if(ready) refreshWidgets(context) }
    LaunchedEffect(activity,dark) {
        activity?.window?.let { window ->
            WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = !dark
            WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightNavigationBars = !dark
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
        }
    }
    MaterialTheme(colorScheme = colorScheme) {
        CompositionLocalProvider(
            LocalLanguage provides lang,
            LocalCardHeaderColor provides if (dark) colorScheme.primaryContainer else lerp(colorScheme.primaryContainer, colorScheme.primary, .08f)
        ) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        Scaffold(snackbarHost = { SnackbarHost(snackbar,Modifier.padding(bottom=88.dp)) }, containerColor = MaterialTheme.colorScheme.surface) { padding ->
            Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {

                val colors = MaterialTheme.colorScheme
                // A tab switch starts a fresh navigation stack, even from a child page.
                key(navigationEpoch) {
                val listState = rememberLazyListState()

                val settingsScroll = rememberScrollState()
                val pageState = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
                fun openRange(date:LocalDate,unit:Int) {
                    unitSize=unit
                    pageState.removeState("date-$unit-${date.toEpochDay()}")
                    day=date.toEpochDay()
                }
                val destination = when {
                    entry!=null -> Page.ENTRY
                    day!=null -> Page.DAY
                    project!=null -> Page.PROJECT
                    widgets -> Page.WIDGETS
                    appearance -> Page.APPEARANCE
                    privacy -> Page.PRIVACY
                    backup -> Page.BACKUP
                    else -> Page.ROOT
                }
                val travel = with(LocalDensity.current) { 32.dp.roundToPx() }
                if(unavailable) Text(lang["无法解锁本机数据，请勿卸载或清除数据"],Modifier.padding(32.dp))
                else if(!ready) LinearProgressIndicator(Modifier.fillMaxWidth())
                else AnimatedContent(targetState=destination,modifier=Modifier.fillMaxSize().navigationFade(!typing),
                    contentAlignment=Alignment.TopStart,transitionSpec={
                        val direction = targetState.depth.compareTo(initialState.depth)
                        if(direction==0) {
                            (EnterTransition.None togetherWith ExitTransition.None).using(null)
                        } else {
                            // Material shared axis X. Fade through the surface, with no scaling.
                            val distance = direction * travel
                            val motion = CubicBezierEasing(.2f, 0f, 0f, 1f)
                            val enter = slideInHorizontally(tween(300, easing = motion)) { distance } +
                                fadeIn(tween(195, delayMillis = 90, easing = motion))
                            val exit = slideOutHorizontally(tween(300, easing = motion)) { -distance } +
                                fadeOut(tween(95, easing = CubicBezierEasing(.3f, 0f, 1f, 1f)))
                            (enter togetherWith exit).using(null)
                        }
                    }, label = "页面切换"
                ) { page ->
                when {
                    page==Page.ENTRY -> {
                        val initial = remember { entry }
                        val current = entry ?: initial ?: return@AnimatedContent
                        Detail(current,projects.first { it.id==current.project },pickerTheme(themeColor,dark),db,host,::back) { changed ->
                            if(changed==null) entryId=0L
                            queue.trySend {
                                withContext(Dispatchers.IO) { if(changed==null) db.delete(current) else db.update(changed) }
                                entries=entries.mapNotNull { if(it.id==current.id) changed else it }
                                    .sortedWith(compareByDescending<Entry> { it.time }.thenByDescending { it.id })
                            }
                        }
                    }
                    page==Page.DAY -> {
                        val initialDay=remember { day } ?: return@AnimatedContent
                        val initialUnit=remember { unitSize }
                        pageState.SaveableStateProvider("date-$initialUnit-$initialDay") {
                            DayPage(LocalDate.ofEpochDay(initialDay),initialUnit,selected,projects,::back,::open)
                        }
                    }
                    page==Page.PROJECT -> {
                        val initial = remember { project } ?: return@AnimatedContent
                        pageState.SaveableStateProvider("project-"+initial.id) {
                        ProjectPage(initial,projects,entries,::back,::open,deleteRows={ ids ->
                            queue.trySend {
                                withContext(Dispatchers.IO) { db.deleteRows(initial.id,ids) }
                                entries=entries.filterNot { it.project==initial.id && it.id in ids }
                            }
                        },remove={
                            project=null
                            snackbar.currentSnackbarData?.dismiss()
                            queue.trySend {
                                withContext(Dispatchers.IO) {
                                    db.deleteProject(initial.id)
                                    context.unbindProject(initial.id)
                                }
                                entries=entries.filterNot { it.project==initial.id }
                                projects=projects.filterNot { it.id==initial.id }
                                if(filter==initial.id) filter=0L
                            }
                        }) { changed ->
                        project=null
                        queue.trySend {
                            projects=withContext(Dispatchers.IO) { db.save(changed); db.projects() }
                        }
                    }
                        }
                    }
                    page==Page.WIDGETS -> WidgetSettings(projects,::back)
                    page==Page.APPEARANCE -> AppearanceScreen(::back,themeColor,themeMode,
                        { themeColor=it; prefs.edit().putString("theme_color",it).apply() },
                        { themeMode=it; prefs.edit().putString("theme_mode",it).apply() },
                        { lang=it; prefs.edit().putString("language",it.tag).apply() })
                    page==Page.PRIVACY -> PrivacyScreen(host,::back)
                    page==Page.BACKUP -> BackupScreen(::back,busy,host::choose,picked,clearFile) { file, password, includeImages ->
                        val importing=file.mode!=Transfer.EXPORT
                        clearFile()
                        busy=true
                        queue.trySend {
                            try {
                                withContext(Dispatchers.IO) {
                                    val resolver=context.contentResolver
                                    if(importing) {
                                        requireNotNull(resolver.openInputStream(file.uri)).use {
                                            if(file.mode==Transfer.LEGACY) db.restore(Archive.readLimited(it)) else db.importArchive(it,password)
                                        }
                                    } else {
                                        requireNotNull(resolver.openOutputStream(file.uri,"wt")).use { db.exportArchive(it,password,includeImages) }
                                    }
                                }
                                if(importing) {
                                    val data=withContext(Dispatchers.IO) { db.projects() to db.entries() }
                                    projects=data.first
                                    entries=data.second
                                }
                                scope.launch { snackbar.showSnackbar(lang[if(importing) "导入成功" else "导出成功"]) }
                            } catch(e: Exception) {
                                if(e is CancellationException) throw e
                                scope.launch { snackbar.showSnackbar(lang["备份操作失败"]) }
                            } finally { password.fill(0.toChar()); busy=false }
                        }
                    }
                    tab==2 -> SettingsScreen({backup=true},{privacy=true},{appearance=true},{widgets=true},settingsScroll)
                    else -> pageState.SaveableStateProvider("root") {
                    LazyColumn(Modifier.fillMaxSize(),state=listState,
                        contentPadding=PaddingValues(18.dp,PageHeadingTop,18.dp,116.dp),
                        verticalArrangement=Arrangement.spacedBy(if(tab==0) 16.dp else 0.dp)) {
                    item { PageHeading(lang[if(tab==0) "瞬记" else "统计"]) }
                    if(tab==0) {
                            item {
                                AnimatedContent(
                                    targetState=recent,
                                    contentAlignment=Alignment.Center,
                                    transitionSpec={
                                        val curve=CubicBezierEasing(.2f,0f,0f,1f)
                                        val enter=fadeIn(tween(165,55))+scaleIn(tween(215,easing=curve),initialScale=.975f)
                                        val exit=fadeOut(tween(95))+scaleOut(tween(140,easing=curve),targetScale=.975f)
                                        (enter togetherWith exit).using(SizeTransform { _,_ -> tween(230,easing=curve) })
                                    },label="首页概览"
                                ) { showRecent ->
                                    val title=if(showRecent) lang["最近记录"] else lang["今天"]+"  ·  "+today.format(DateTimeFormatter.ofPattern("MM / dd"))
                                    SectionCard(title,flush=showRecent,mirrored=showRecent,swap={recent=!recent; prefs.edit().putBoolean("home_recent",recent).apply()}) {
                                        if(showRecent) {
                                            if(entries.isEmpty()) Text(lang["这里还没有记录"],Modifier.padding(22.dp),color=colors.onSurfaceVariant)
                                            entries.take(2).forEach { row ->
                                                val owner=projects.first { it.id==row.project }
                                                Surface(onClick={open(row)},color=Color.Transparent) {
                                                    ProjectRow(owner,row.local().format(DateTimeFormatter.ofPattern("yyyy-MM-dd  HH:mm")),true)
                                                }
                                            }
                                        } else {
                                            Row(verticalAlignment=Alignment.CenterVertically) {
                                                Text(todayCount.toString(),style=MaterialTheme.typography.displayMedium,color=colors.primary)
                                                Text("  "+lang["次记录"],Modifier.weight(1f))
                                                FilledTonalButton(onClick={ pageState.removeState("project-0"); project = blank }) { Icon(Icons.Default.Add,null); Text(lang["新项目"]) }
                                            }
                                            if (projects.isEmpty()) {
                                                Spacer(Modifier.height(14.dp))
                                                Text(lang["创建项目后，点加号记录一次。"],color=colors.onSurfaceVariant)
                                            }
                                        }
                                    }
                                }
                            }
                            items(projects.chunked(2)) { pair ->
                                Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                                    pair.forEach { p ->
                                        Surface(onClick={pageState.removeState("project-"+p.id); project=p},modifier=Modifier.weight(1f),shape=RoundedCornerShape(28.dp),color=colors.surfaceContainerLow) {
                                            Column(Modifier.padding(16.dp)) {
                                                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                                                    Text(p.emoji,Modifier.weight(1f),style=MaterialTheme.typography.headlineMedium,maxLines=1)
                                                    FilledTonalIconButton(onClick={
                                                        val tappedAt=System.currentTimeMillis()
                                                        queue.trySend {
                                                            val e=withContext(Dispatchers.IO) { db.record(p.id,tappedAt) }
                                                            entries=(listOf(e)+entries).sortedByDescending { it.time }
                                                            snackbar.currentSnackbarData?.dismiss()
                                                            scope.launch {
                                                                if(snackbar.showSnackbar(lang["已记录"],lang["查看"],duration=SnackbarDuration.Short)==SnackbarResult.ActionPerformed && entries.any { it.id==e.id }) open(e)
                                                            }
                                                        }
                                                    }) { Icon(Icons.Default.Add,lang["记录一次"]) }
                                                }
                                                Spacer(Modifier.height(14.dp))
                                                Text(p.name,style=MaterialTheme.typography.titleMedium,maxLines=1,overflow=TextOverflow.Ellipsis)
                                            }
                                        }
                                    }
                                    if(pair.size==1) Spacer(Modifier.weight(1f))
                                }
                            }
                    } else {
                            spacedItem {
                                LazyRow(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                                    items(listOf(blank.copy(name=lang["全部"]))+projects) { p ->
                                        FilterChip(filter==p.id,{ filter=p.id },{ Text(p.name) })
                                    }
                                }
                            }
                            if(filter==0L && selected.isNotEmpty()) spacedItem(key="share") { ShareCard(selected,projects) }
                            spacedItem(key="calendar-$filter") { ActivityCalendar(days,today) { openRange(it,0) } }
                            spacedItem(key="months-$filter") { PeriodChart(days,today,false) { openRange(it,1) } }
                            if(annual) spacedItem(key="years-$filter") { PeriodChart(days,today,true) { openRange(it,2) } }
                    }
                    }
                    }
                }
                }
                }
                if(!typing) Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp).shadow(14.dp, CircleShape, ambientColor = Color.Black.copy(alpha = if (dark) .48f else .22f), spotColor = Color.Black.copy(alpha = if (dark) .48f else .22f))) {
                    Row(Modifier.padding(5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        FloatingNavItem(lang["记录"],Icons.Default.Edit,tab==0,!busy){navigate(0)}
                        FloatingNavItem(lang["统计"],Icons.Default.BarChart,tab==1,!busy){navigate(1)}
                        FloatingNavItem(lang["设置"],Icons.Default.Settings,tab==2,!busy){navigate(2)}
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




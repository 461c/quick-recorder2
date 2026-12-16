package com.propromote.app

import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.alpha
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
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

import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.unit.sp
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import java.util.Locale

internal fun LazyListScope.spacedItem(key:String?=null,content:@Composable ()->Unit) {
    item(key=key) { Box(Modifier.fillMaxWidth().padding(top=16.dp)) { content() } }
}

// Use a single visual card while composing only the rows in view.
@OptIn(ExperimentalFoundationApi::class)
internal fun LazyListScope.recordSection(rows:List<Entry>,projects:List<Project>,open:(Entry)->Unit,selected:Set<Long>,toggle:(Long)->Unit,title:String="所有记录") {
    spacedItem(key="records-title") {
        Surface(shape=RoundedCornerShape(topStart=28.dp,topEnd=28.dp),color=LocalCardHeaderColor.current) {
            Text(LocalLanguage.current[title],Modifier.fillMaxWidth().padding(horizontal=22.dp,vertical=16.dp),
                style=MaterialTheme.typography.titleMedium,color=MaterialTheme.colorScheme.onPrimaryContainer)
        }
    }
    val bottom=RoundedCornerShape(bottomStart=28.dp,bottomEnd=28.dp)
    if(rows.isEmpty()) item {
        Surface(shape=bottom,color=MaterialTheme.colorScheme.surfaceContainerLow) {
            Text(LocalLanguage.current["这里还没有记录"],Modifier.fillMaxWidth().padding(22.dp),color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    itemsIndexed(rows,key={_,e -> "record-"+e.id }) { index,e ->
        val project=projects.first { it.id==e.project }
        val marked=e.id in selected
        val tint by animateColorAsState(if(marked) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,tween(180),label="记录高亮")
        Surface(shape=if(index==rows.lastIndex) bottom else androidx.compose.ui.graphics.RectangleShape,
            color=tint) {
            Box(Modifier.fillMaxWidth().combinedClickable(
                onLongClick={toggle(e.id)},
                onClick={if(selected.isEmpty()) open(e) else toggle(e.id)}
            )) {
                ProjectRow(project,e.local().format(DateTimeFormatter.ofPattern("yyyy-MM-dd  HH:mm")),
                    arrow=selected.isEmpty(),checked=if(selected.isEmpty()) null else marked)
            }
        }
    }
}

@Composable
internal fun ProjectRow(p:Project,subtitle:String,arrow:Boolean=false,checked:Boolean?=null,canEdit:Boolean=true,edit:(()->Unit)?=null) {
    val colors=MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(horizontal=20.dp,vertical=16.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)) {
        Box(Modifier.width(36.dp),contentAlignment=Alignment.Center) {
            Text(p.emoji,style=MaterialTheme.typography.headlineSmall,maxLines=1)
        }
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)) {
            Text(p.name,style=MaterialTheme.typography.titleMedium,maxLines=1,overflow=TextOverflow.Ellipsis)
            Text(subtitle,style=MaterialTheme.typography.bodySmall,color=colors.onSurfaceVariant)
        }
        if(edit!=null) IconButton(onClick=edit,enabled=canEdit,modifier=Modifier.alpha(animateFloatAsState(if(canEdit) 1f else 0f,tween(165),label="编辑按钮").value)) { Icon(Icons.Default.Edit,LocalLanguage.current["编辑"],tint=colors.primary) }
        if(checked!=null) Checkbox(checked,onCheckedChange=null)
        if(arrow) Icon(Icons.Default.ChevronRight,null,tint=colors.onSurfaceVariant)
    }
}

@Composable
internal fun Header(title:String,back:()->Unit,scrolled:Boolean=false,actions:@Composable RowScope.()->Unit={}) {
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        IconButton(onClick=back) { Icon(Icons.AutoMirrored.Filled.ArrowBack,LocalLanguage.current["返回"]) }
        Text(title,Modifier.weight(1f),style=MaterialTheme.typography.headlineSmall,maxLines=2,overflow=TextOverflow.Ellipsis)
        actions()
    }
    val line=MaterialTheme.colorScheme.onSurface
    val opacity by animateFloatAsState(if(scrolled) .10f else 0f,tween(135),label="标题分隔线")
    Spacer(Modifier.fillMaxWidth().height(1.dp).drawBehind {
        val edge=20.dp.toPx()
        drawLine(line.copy(alpha=opacity),androidx.compose.ui.geometry.Offset(-edge,0f),
            androidx.compose.ui.geometry.Offset(size.width+edge,0f),strokeWidth=1f)
    })
}

@Composable
internal fun ProjectPage(p:Project,projects:List<Project>,entries:List<Entry>,back:()->Unit,open:(Entry)->Unit,deleteRows:(Set<Long>)->Unit,remove:()->Unit,save:(Project)->Unit) {
    val lang=LocalLanguage.current
    var name by remember { mutableStateOf(p.name) }
    var emoji by remember { mutableStateOf(p.emoji) }
    var fields by remember { mutableStateOf(p.fields.map { it to (p.specs[it] ?: FieldSpec()) }) }
    var editing by rememberSaveable { mutableStateOf(p.id==0L) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    val duplicate=projects.any { it.id!=p.id && it.name==name.trim() }
    val rows=remember(entries,p.id) { entries.filter { it.project==p.id } }
    val scroll=rememberLazyListState()
    var viewportTop by remember { mutableFloatStateOf(0f) }
    var selected by remember { mutableStateOf(emptySet<Long>()) }
    fun toggle(id:Long) { selected=if(id in selected) selected-id else selected+id }
    fun leave() { if(selected.isEmpty()) back() else selected=emptySet() }
    BackHandler(selected.isNotEmpty()) { selected=emptySet() }
    Column(Modifier.fillMaxSize().padding(horizontal=20.dp).padding(top=20.dp)) {
        Header(if(selected.isEmpty()) lang["项目"] else lang["已选 %d 条"].format(selected.size),::leave,scroll.canScrollBackward) {
            if(p.id!=0L) IconButton(onClick={deleting=true}) {
                Icon(Icons.Default.DeleteOutline,lang[if(selected.isEmpty()) "删除项目" else "删除所选记录"])
            }
        }
        LazyColumn(Modifier.fillMaxSize().onGloballyPositioned { viewportTop=it.positionInRoot().y },state=scroll,contentPadding=PaddingValues(bottom=116.dp)) {
        spacedItem {
            Surface(Modifier.fillMaxWidth(),shape=RoundedCornerShape(28.dp),color=MaterialTheme.colorScheme.surfaceContainerLow) {
                if(!editing) {
                    ProjectRow(p,p.fields.joinToString(" · ").ifBlank { lang["仅计次"] },canEdit=selected.isEmpty(),edit={editing=true})
                } else Column(Modifier.fillMaxWidth().padding(vertical=20.dp)) {
                Column(Modifier.fillMaxWidth().padding(horizontal=20.dp)) {
                val focus=remember { FocusRequester() }
                LaunchedEffect(focus) { focus.requestFocus() }
                Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(emoji,{emoji=it},Modifier.width(88.dp),label={Text("Emoji")},singleLine=true)
                    OutlinedTextField(name,{name=it},Modifier.weight(1f).focusRequester(focus),label={Text(lang["项目名称"])},singleLine=true,isError=duplicate)
                }
                if(duplicate) Text(lang["已有同名项目"],color=MaterialTheme.colorScheme.error)
                Spacer(Modifier.height(16.dp))
                }
                FieldsEditor(fields,scroll,viewportTop) { fields=it }
                Button(onClick={
                    save(p.copy(name=name.trim(),emoji=emoji.trim(),fields=fields.map { it.first },specs=fields.toMap().filterValues { it.kind!=Kind.TEXT }))
                },enabled=name.isNotBlank() && emoji.isNotBlank() && !duplicate,modifier=Modifier.fillMaxWidth().padding(horizontal=20.dp)) { Text(lang["保存"]) }
                }
            }
        }
        if(p.id!=0L) recordSection(rows,projects,open,selected,::toggle)
        }
    }
    if(deleting && selected.isNotEmpty()) AlertDialog(
        onDismissRequest={deleting=false},
        title={Text(lang["删除所选记录"])},
        text={Text(lang["将删除 %d 条记录及其图片，无法撤销。"].format(selected.size))},
        confirmButton={TextButton(onClick={deleteRows(selected); selected=emptySet(); deleting=false}) {
            Text(lang["删除"],color=MaterialTheme.colorScheme.error)
        }},
        dismissButton={TextButton(onClick={deleting=false}) { Text(lang["取消"]) }}
    ) else if(deleting) AlertDialog(
        onDismissRequest={deleting=false},
        title={Text(lang["删除项目"]+" · "+p.name)},
        text={Text(lang["同时删除 %d 条记录并解除快捷开关绑定。此操作无法撤销。"].format(rows.size))},
        confirmButton={TextButton(onClick={deleting=false; remove()}) {
            Text(lang["删除"],color=MaterialTheme.colorScheme.error)
        }},
        dismissButton={TextButton(onClick={deleting=false}) { Text(lang["取消"]) }}
    )
}

private fun pickTime(context:Context,theme:Int,e:Entry,save:(Entry)->Unit) {
    val t=e.local()
    DatePickerDialog(context,theme,{ _,year,month,day ->
        TimePickerDialog(context,theme,{ _,hour,minute ->
            val time=LocalDate.of(year,month+1,day).atTime(hour,minute).atZone(t.zone)
            save(e.copy(time=time.toInstant().toEpochMilli()))
        },t.hour,t.minute,android.text.format.DateFormat.is24HourFormat(context)).apply { if(context.getSharedPreferences("settings",Context.MODE_PRIVATE).getBoolean("block_capture",true)) window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE) }.show()
    },t.year,t.monthValue-1,t.dayOfMonth).apply { if(context.getSharedPreferences("settings",Context.MODE_PRIVATE).getBoolean("block_capture",true)) window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE) }.show()
}

@Composable
internal fun Detail(e:Entry,p:Project,theme:Int,db:Records,host:MainActivity,back:()->Unit,save:(Entry?)->Unit) {
    val lang=LocalLanguage.current
    val context=LocalContext.current
    val colors=MaterialTheme.colorScheme
    var deleting by rememberSaveable { mutableStateOf(false) }
    var field by remember { mutableStateOf<String?>(null) }
    val t=e.local()
    val locale=Locale.forLanguageTag(lang.tag)
    val date=t.format(DateTimeFormatter.ofPattern(if(lang==UiLanguage.ENGLISH) "EEE, MMM d, yyyy" else "yyyy 年 M 月 d 日  EEEE",locale))
    Column(Modifier.fillMaxSize().padding(horizontal=20.dp).padding(top=20.dp)) {
        val scroll=rememberLazyListState()
        Header(p.name,back,scroll.canScrollBackward) {
            IconButton(onClick={deleting=true}) { Icon(Icons.Default.DeleteOutline,lang["删除"]) }
        }
        LazyColumn(state=scroll,verticalArrangement=Arrangement.spacedBy(18.dp),contentPadding=PaddingValues(top=14.dp,bottom=116.dp)) {
            item {
                SectionCard(lang["时间"],edit={pickTime(context,theme,e,save)}) {
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment=Alignment.Bottom) {
                                Text(t.format(DateTimeFormatter.ofPattern("HH:mm")),style=MaterialTheme.typography.displayMedium,color=colors.primary)
                            }
                            Text(date,style=MaterialTheme.typography.bodyMedium,color=colors.onSurfaceVariant)
                        }
                        ClockFace(t.hour,t.minute)
                    }
                }
            }
            items((p.fields+e.values.keys+e.photos.keys).distinct()) { key ->
                val photoField=p.specs[key]?.kind==Kind.PHOTO || key in e.photos
                val editField:()->Unit={ if(photoField) host.pickImage(e.id,key) else field=key }
                SectionCard(key,edit=editField,bodyClick=editField) {
                    val value=e.values[key].orEmpty()
                    val image=e.photos[key]
                    val kind=p.specs[key]?.kind
                    if(photoField) {
                        Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center) {
                            if(image!=null) PhotoPreview(db,image,key)
                            else Row(Modifier.padding(vertical=12.dp),verticalAlignment=Alignment.CenterVertically) {
                                Icon(Icons.Default.AddPhotoAlternate,null,tint=colors.primary)
                                Spacer(Modifier.width(8.dp))
                                Text(lang["选择图片"],color=colors.primary)
                            }
                        }
                        if(image!=null) TextButton(onClick={save(e.copy(photos=e.photos-key))}) { Text(lang["移除图片"]) }
                        if(value.isNotEmpty()) Text(value)
                    }
                    else if(value.isEmpty()) Text(lang["未填写"],color=colors.onSurfaceVariant)
                    else if(kind==Kind.STARS && (value.toIntOrNull() ?: 0) in 1..5) {
                        Row { repeat(5) { i ->
                            Icon(if(i<value.toInt()) Icons.Default.Star else Icons.Default.StarOutline,null,tint=colors.primary)
                        } }
                    } else if(kind==Kind.NUMBER) Text(value,style=MaterialTheme.typography.headlineMedium,color=colors.primary)
                    else SelectionContainer { Text(value,lineHeight=28.sp) }
                    val uri=android.net.Uri.parse(value.trim())
                    if(uri.scheme in listOf("http","https") && !uri.host.isNullOrBlank()) {
                        TextButton(onClick={
                            runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,uri)) }
                                .onFailure { android.widget.Toast.makeText(context,lang["无法打开链接"],android.widget.Toast.LENGTH_SHORT).show() }
                        }) { Text(lang["打开链接"]+" ↗") }
                    }
                }
            }
        }
    }
    field?.let { key ->
        val spec=p.specs[key] ?: FieldSpec(if(key in e.photos) Kind.PHOTO else Kind.TEXT)
        ValueEditor(key,spec,e.values[key].orEmpty(),key in e.photos,
            pick={field=null; host.pickImage(e.id,key)},close={field=null}) { draft ->
            save(e.copy(values=if(draft.isBlank()) e.values-key else e.values+(key to draft),photos=e.photos-key))
            field=null
        }
    }
    if(deleting) AlertDialog(onDismissRequest={deleting=false},title={Text(lang["删除这条记录？"])},
        text={Text(p.name+" · "+date)},confirmButton={TextButton(onClick={save(null)}) {Text(lang["删除"],color=colors.error)}},
        dismissButton={TextButton(onClick={deleting=false}){Text(lang["取消"])}})
}

@Composable
private fun ClockFace(hour:Int,minute:Int) {
    val ink=MaterialTheme.colorScheme.primary
    Canvas(Modifier.size(64.dp)) {
        val r=size.minDimension/2
        fun tip(turn:Double,length:Float):androidx.compose.ui.geometry.Offset {
            val a=turn*2*Math.PI
            return center+androidx.compose.ui.geometry.Offset(Math.sin(a).toFloat(),-Math.cos(a).toFloat())*(r*length)
        }
        drawCircle(ink.copy(alpha=.08f))
        repeat(12) { i -> drawCircle(ink.copy(alpha=.52f),if(i%3==0) 1.8.dp.toPx() else 1.dp.toPx(),tip(i/12.0,.8f)) }
        drawLine(ink,center,tip((hour+minute/60.0)/12,.42f),3.dp.toPx(),androidx.compose.ui.graphics.StrokeCap.Round)
        drawLine(ink,center,tip(minute/60.0,.65f),2.dp.toPx(),androidx.compose.ui.graphics.StrokeCap.Round)
        drawCircle(ink,2.5.dp.toPx())
    }
}

internal fun pickerTheme(color:String,dark:Boolean):Int = when(color) {
    "紫色" -> if(dark) R.style.PickerPurpleDark else R.style.PickerPurpleLight
    "蓝色" -> if(dark) R.style.PickerBlueDark else R.style.PickerBlueLight
    "绿色" -> if(dark) R.style.PickerGreenDark else R.style.PickerGreenLight
    "红色" -> if(dark) R.style.PickerRedDark else R.style.PickerRedLight
    "粉色" -> if(dark) R.style.PickerPinkDark else R.style.PickerPinkLight
    "青色" -> if(dark) R.style.PickerTealDark else R.style.PickerTealLight
    "靛色" -> if(dark) R.style.PickerIndigoDark else R.style.PickerIndigoLight
    "棕色" -> if(dark) R.style.PickerBrownDark else R.style.PickerBrownLight
    "橙色" -> if(dark) R.style.PickerOrangeDark else R.style.PickerOrangeLight
    "系统" -> if(dark) R.style.PickerSystemDark else R.style.PickerSystemLight
    else -> if(dark) R.style.PickerPurpleDark else R.style.PickerPurpleLight
}

@Composable
internal fun DayPage(date:LocalDate,unit:Int,entries:List<Entry>,projects:List<Project>,back:()->Unit,open:(Entry)->Unit) {
    val lang=LocalLanguage.current
    val pattern=if(lang==UiLanguage.ENGLISH) listOf("MMM d, yyyy","MMMM yyyy","yyyy") else listOf("yyyy年M月d日","yyyy年M月","yyyy年")
    val format=DateTimeFormatter.ofPattern(pattern[unit],Locale.forLanguageTag(lang.tag))
    val rows=remember(date,unit,entries) { entriesInRange(date,unit,entries) }
    Column(Modifier.fillMaxSize().padding(horizontal=20.dp).padding(top=20.dp)) {
        val scroll=rememberLazyListState()
        Header(date.format(format),back,scroll.canScrollBackward)
        LazyColumn(Modifier.fillMaxSize(),state=scroll,contentPadding=PaddingValues(top=14.dp,bottom=116.dp),
            verticalArrangement=Arrangement.spacedBy(12.dp)) {
            if(rows.isNotEmpty()) item { ShareCard(rows,projects) }
            if(rows.isEmpty()) item {
                Text(lang["这里还没有记录"],Modifier.padding(16.dp),color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(rows,key={it.id}) { row ->
                val owner=projects.first { it.id==row.project }
                Surface(onClick={open(row)},shape=RoundedCornerShape(24.dp),color=MaterialTheme.colorScheme.surfaceContainerLow) {
                    ProjectRow(owner,row.local().format(DateTimeFormatter.ofPattern(if(unit==0) "HH:mm" else "MM-dd  HH:mm")),true)
                }
            }
        }
    }
}

internal fun entriesOn(date:LocalDate,entries:List<Entry>) =
    entriesInRange(date,0,entries)

internal fun entriesInRange(date:LocalDate,unit:Int,entries:List<Entry>):List<Entry> {
    val end=when(unit) { 2->date.plusYears(1); 1->date.plusMonths(1); else->date.plusDays(1) }
    return entries.filter { val d=it.local().toLocalDate(); d>=date && d<end }
        .sortedWith(compareBy<Entry>{it.time}.thenBy{it.id})
}

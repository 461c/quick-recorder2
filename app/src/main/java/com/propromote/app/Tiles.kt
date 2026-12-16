package com.propromote.app

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

// All three services share the app process. Refresh open screens after a committed tap.
internal val tileRevision = MutableStateFlow(0L)
private val tileScope = CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
private val components = listOf(RecorderTile1::class.java,RecorderTile2::class.java,RecorderTile3::class.java)
private fun Context.bindings() = getSharedPreferences("quick_tiles",Context.MODE_PRIVATE)
private fun Context.binding(slot:Int) = bindings().getLong("slot_$slot",0L)
internal fun Context.unbindProject(id:Long) {
    val editor=bindings().edit()
    for(slot in 1..3) if(binding(slot)==id) editor.remove("slot_$slot")
    editor.apply()
}
private fun Context.notice(message:String) = Toast.makeText(applicationContext,message,Toast.LENGTH_SHORT).show()
private fun Context.language():UiLanguage {
    val tag=getSharedPreferences("settings",Context.MODE_PRIVATE).getString("language",null)
    return UiLanguage.entries.firstOrNull { it.tag==tag } ?: UiLanguage.SIMPLIFIED
}

class RecorderTile1: RecorderTile(1)
class RecorderTile2: RecorderTile(2)
class RecorderTile3: RecorderTile(3)

abstract class RecorderTile(private val slot:Int):TileService() {
    private var refresh:Job?=null
    override fun onStartListening() {
        super.onStartListening()
        refresh?.cancel()
        val id=binding(slot)
        val lang=language()
        refresh=tileScope.launch {
            val project=withContext(Dispatchers.IO) {
                runCatching { Records(applicationContext).use { db -> db.projects().firstOrNull { it.id==id } } }.getOrNull()
            }
            qsTile?.apply {
                label=project?.name ?: (lang["瞬记"]+" "+slot)
                contentDescription=label
                if(Build.VERSION.SDK_INT>=29) subtitle=lang[if(project==null) "未绑定" else "记录一次"]
                state=if(project==null) Tile.STATE_UNAVAILABLE else Tile.STATE_INACTIVE
                updateTile()
            }
        }
    }
    override fun onStopListening() {
        refresh?.cancel()
        super.onStopListening()
    }
    override fun onClick() {
        super.onClick()
        val context=applicationContext
        val id=context.binding(slot)
        val lang=context.language()
        if(id==0L) return
        val now=System.currentTimeMillis()
        tileScope.launch {
            val name=withContext(Dispatchers.IO) {
                runCatching {
                    Records(context).use { db ->
                        val project=db.projects().first { it.id==id }
                        db.record(id,now)
                        project.name
                    }
                }.getOrNull()
            }
            if(name!=null) {
                tileRevision.update { it+1 }
                context.notice(name+" · "+lang["已记录"])
            } else context.notice(lang["保存失败"])
        }
    }
}

@Composable
internal fun TileSettings(projects:List<Project>,back:()->Unit) {
    val context=LocalContext.current
    val lang=LocalLanguage.current
    var choosing by rememberSaveable { mutableIntStateOf(0) }
    val selected=remember { mutableStateMapOf<Int,Long>().apply {
        for(slot in 1..3) put(slot,context.binding(slot))
    } }
    fun choose(id:Long) {
        context.bindings().edit().putLong("slot_"+choosing,id).apply()
        selected[choosing]=id
        choosing=0
    }
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(22.dp,22.dp,22.dp,116.dp),
        verticalArrangement=Arrangement.spacedBy(16.dp)) {
        item { Header(lang["控制中心"],back) }
        item { Text(lang["绑定项目后，在系统快捷设置中添加对应开关。点一次就记录一次。"],
            color=MaterialTheme.colorScheme.onSurfaceVariant,style=MaterialTheme.typography.bodyMedium) }
        if(projects.isEmpty()) item { Text(lang["请先在首页创建项目"]) }
        items(3) { index ->
            val slot=index+1
            val project=projects.firstOrNull { it.id==selected[slot] }
            Surface(shape=RoundedCornerShape(28.dp),color=MaterialTheme.colorScheme.surfaceContainerLow) {
                Column(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().clickable { choosing=slot }.padding(20.dp),
                        verticalAlignment=Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            SettingsHeading(Icons.Default.AddCircleOutline,lang["瞬记"]+" "+slot,project?.name ?: lang["未绑定"])
                        }
                        Icon(Icons.Default.ChevronRight,lang["项目设置"])
                    }
                    if(Build.VERSION.SDK_INT>=33 && project!=null) {
                        TextButton(modifier=Modifier.align(Alignment.End).padding(end=12.dp,bottom=8.dp),onClick={
                            val manager=context.getSystemService(StatusBarManager::class.java)
                            val component=ComponentName(context,components[index])
                            val icon=Icon.createWithResource(context,R.drawable.ic_record_tile)
                            runCatching {
                                requireNotNull(manager).requestAddTileService(component,project.name,icon,context.mainExecutor) { result ->
                                    val status=when(result) {
                                        StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> "已添加"
                                        StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> "已在控制中心"
                                        else -> "可在系统快捷设置中手动添加"
                                    }
                                    context.notice(lang[status])
                                }
                            }.onFailure { context.notice(lang["可在系统快捷设置中手动添加"]) }
                        }) { Text(lang["添加到控制中心"]) }
                    }
                }
            }
        }
    }
    if(choosing!=0) AlertDialog(onDismissRequest={choosing=0},title={Text(lang["瞬记"]+" "+choosing)},text={
        LazyColumn(Modifier.heightIn(max=360.dp)) {
            items(listOf(Project(0,lang["未绑定"],emptyList()))+projects) { project ->
                Row(Modifier.fillMaxWidth().clickable { choose(project.id) }.padding(vertical=14.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    RadioButton(selected=selected[choosing]==project.id,onClick=null)
                    Text(project.name,Modifier.padding(start=14.dp))
                }
            }
        }
    },confirmButton={TextButton(onClick={choosing=0}) { Text(lang["取消"]) }})
}

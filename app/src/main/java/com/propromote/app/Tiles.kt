package com.propromote.app

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import android.content.Intent
import android.app.PendingIntent

// Only a committed record in this process can request navigation.
internal val pendingShortcut = MutableStateFlow(0L)
internal fun Context.detailIntent()=Intent(this,MainActivity::class.java)
    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
private val tileScope = CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
private val components = listOf(RecorderTile1::class.java,RecorderTile2::class.java,RecorderTile3::class.java)
private fun Context.bindings() = getSharedPreferences("quick_tiles",Context.MODE_PRIVATE)
internal fun Context.binding(slot:Int) = bindings().getLong("slot_$slot",0L)
internal fun Context.unbindProject(id:Long) {
    clearWidgetProject(id)
    val editor=bindings().edit()
    for(slot in 1..3) if(binding(slot)==id) editor.remove("slot_$slot")
    editor.apply()
}
private fun Context.notice(message:String) = Toast.makeText(applicationContext,message,Toast.LENGTH_SHORT).show()
internal fun Context.language():UiLanguage {
    val tag=getSharedPreferences("settings",Context.MODE_PRIVATE).getString("language",null)
    return UiLanguage.entries.firstOrNull { it.tag==tag } ?: UiLanguage.SIMPLIFIED
}

class RecorderTile1: RecorderTile(1)
class RecorderTile2: RecorderTile(2)
class RecorderTile3: RecorderTile(3)

abstract class RecorderTile(private val slot:Int):TileService() {
    private var render:Job?=null
    private val lockEvents=object:android.content.BroadcastReceiver() {
        override fun onReceive(context:Context,intent:Intent) {
            display(intent.action==Intent.ACTION_SCREEN_OFF)
        }
    }
    override fun onStartListening() {
        super.onStartListening()
        androidx.core.content.ContextCompat.registerReceiver(this,lockEvents,android.content.IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_SCREEN_ON)
        },androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
        display(false)
    }
    override fun onStopListening() {
        render?.cancel()
        unregisterReceiver(lockEvents)
        if(hideOnLock()) publish(null,true)
        super.onStopListening()
    }
    private fun publish(project:Project?,locked:Boolean,alias:String="") {
        val bound=binding(slot)!=0L
        val lang=language()
        val text=shortcutName(slot,lang,shortcutMode(),project,alias,locked && hideOnLock())
        qsTile?.apply {
            label=text
            contentDescription=text
            subtitle=lang[if(bound) "记录一次" else "未绑定"]
            state=if(bound) Tile.STATE_INACTIVE else Tile.STATE_UNAVAILABLE
            updateTile()
        }
    }
    private fun display(screenOff:Boolean) {
        render?.cancel()
        val id=binding(slot)
        if(id==0L || ((screenOff || isLocked) && hideOnLock())) {
            publish(null,true)
            return
        }
        render=tileScope.launch {
            val pair=withContext(Dispatchers.IO) {
                runCatching { Records(applicationContext).use { it.projects().find { p->p.id==id } } to shortcutAlias(slot) }.getOrNull()
            }
            if(binding(slot)==id) publish(pair?.first,isLocked,pair?.second.orEmpty())
        }
    }
    override fun onClick() {
        super.onClick()
        if(isLocked && requiresTileUnlock()) { unlockAndRun { recordUnlocked() }; return }
        recordUnlocked()
    }
    private fun requiresTileUnlock()=getSharedPreferences("settings",Context.MODE_PRIVATE).getBoolean("tile_lock",false)
    private fun recordUnlocked() {
        val context=applicationContext
        val guard=context.getSystemService(android.app.KeyguardManager::class.java) ?: return
        if(requiresTileUnlock() && (!guard.isDeviceSecure || guard.isDeviceLocked || guard.isKeyguardLocked)) return
        val id=context.binding(slot)
        val lang=context.language()
        if(id==0L) return
        val now=System.currentTimeMillis()
        tileScope.launch {
            val saved=withContext(Dispatchers.IO) {
                runCatching {
                    Records(context).use { db ->
                        db.record(id,now)
                    }
                }.getOrNull()
            }
            if(saved!=null) {
                pendingShortcut.value=saved.id
                refreshWidgets(context)
                runCatching {
                    val intent=context.detailIntent()
                    if(Build.VERSION.SDK_INT>=34) startActivityAndCollapse(
                        PendingIntent.getActivity(context,10+slot,intent,PendingIntent.FLAG_IMMUTABLE))
                    else {
                        @Suppress("DEPRECATION")
                        startActivityAndCollapse(intent)
                    }
                }.onFailure { context.notice(lang["已记录"]) }
            } else context.notice(lang["保存失败"])
        }
    }
}

@Composable
internal fun TileSettings(projects:List<Project>) {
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
    PreferenceGroup(lang["绑定项目"],lang[if(projects.isEmpty()) "请先在首页创建项目" else "绑定项目后，在系统快捷设置中添加对应开关。点一次就记录一次。"]) {
        repeat(3) { index ->
            val slot=index+1
            val project=projects.firstOrNull { it.id==selected[slot] }
            PreferenceRow(Icons.Default.Bolt,lang["瞬记"]+" "+slot,
                project?.let { it.emoji+"  "+it.name } ?: lang["选择项目"],action={choosing=slot}) {
                if(Build.VERSION.SDK_INT>=33 && project!=null) {
                    FilledTonalIconButton(onClick={
                        val manager=context.getSystemService(StatusBarManager::class.java)
                        val component=ComponentName(context,components[index])
                        val icon=Icon.createWithResource(context,R.drawable.ic_record_tile)
                        runCatching {
                            requireNotNull(manager).requestAddTileService(component,lang["瞬记"]+" "+slot,icon,context.mainExecutor) { result ->
                                val status=when(result) {
                                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> "已添加"
                                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> "已在控制中心"
                                    else -> "可在系统快捷设置中手动添加"
                                }
                                context.notice(lang[status])
                            }
                        }.onFailure { context.notice(lang["可在系统快捷设置中手动添加"]) }
                    }) { Icon(Icons.Default.Add,lang["添加到控制中心"]+" · "+slot) }
                } else Icon(Icons.Default.ChevronRight,null)
            }
        }
    }
    if(choosing!=0) ShortcutPicker(lang["瞬记"]+" "+choosing,projects,selected[choosing] ?: 0L,{choosing=0},::choose)
}

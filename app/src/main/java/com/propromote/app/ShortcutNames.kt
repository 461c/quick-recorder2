package com.propromote.app

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*

internal enum class ShortcutMode(val title:String) {
    PROJECT("项目名称"),EMOJI("仅 Emoji"),HIDDEN("隐藏名称"),ALIAS("自定义别名")
}
private fun Context.labels()=getSharedPreferences("settings",Context.MODE_PRIVATE)
internal fun Context.shortcutMode()=ShortcutMode.entries.firstOrNull {
    it.name==labels().getString("shortcut_mode",null)
} ?: ShortcutMode.PROJECT
internal fun Context.hideOnLock()=labels().getBoolean("shortcut_hide_locked",false)
internal fun Context.shortcutAlias(slot:Int):String {
    if(shortcutMode()!=ShortcutMode.ALIAS) return ""
    val data=labels().getString("alias_$slot",null) ?: return ""
    return runCatching { Vault.openAlias(slot,data) }.getOrDefault("")
}
internal fun shortcutName(slot:Int,lang:UiLanguage,mode:ShortcutMode,project:Project?,alias:String,masked:Boolean):String {
    val generic=lang["瞬记"]+if(slot==0) "" else " "+slot
    if(masked || project==null) return generic
    return when(mode) {
        ShortcutMode.PROJECT -> project.emoji+" "+project.name
        ShortcutMode.EMOJI -> project.emoji
        ShortcutMode.HIDDEN -> generic
        ShortcutMode.ALIAS -> alias.trim().ifBlank { generic }
    }
}

@Composable
internal fun ShortcutNames() {
    val context=LocalContext.current
    val lang=LocalLanguage.current
    var mode by remember { mutableStateOf(context.shortcutMode()) }
    var hide by remember { mutableStateOf(context.hideOnLock()) }
    var dialog by remember { mutableStateOf(false) }
    var editing by remember { mutableIntStateOf(-1) }
    var revision by remember { mutableIntStateOf(0) }
    val aliases by produceState(List(4){""},mode,revision) {
        value=withContext(Dispatchers.IO) { List(4) { context.shortcutAlias(it) } }
    }
    fun title(slot:Int)=if(slot==0) lang["快速记录"] else lang["瞬记"]+" "+slot
    PreferenceGroup(lang["名称显示方式"]) {
        PreferenceRow(Icons.Default.Label,lang[mode.title],action={dialog=true}) { Icon(Icons.Default.ChevronRight,null) }
        if(mode==ShortcutMode.ALIAS) repeat(4) { slot ->
            PreferenceRow(Icons.Default.Edit,title(slot),aliases[slot].ifBlank { lang["隐藏名称"] },action={editing=slot}) {
                Icon(Icons.Default.ChevronRight,null)
            }
        }
        PreferenceRow(Icons.Default.Lock,lang["锁屏时隐藏项目名称"],checked=hide,change={
            hide=it
            context.labels().edit().putBoolean("shortcut_hide_locked",it).apply()
        })
    }
    if(dialog) AlertDialog(onDismissRequest={dialog=false},title={Text(lang["名称显示方式"])},text={
        Column(Modifier.verticalScroll(rememberScrollState())) {
            ShortcutMode.entries.forEach { option ->
                Row(Modifier.fillMaxWidth().clickable {
                    mode=option
                    context.labels().edit().putString("shortcut_mode",option.name).apply()
                    refreshWidgets(context)
                    dialog=false
                }.padding(vertical=14.dp),verticalAlignment=Alignment.CenterVertically) {
                    RadioButton(mode==option,null)
                    Text(lang[option.title],Modifier.padding(start=14.dp))
                }
            }
        }
    },confirmButton={TextButton(onClick={dialog=false}) { Text(lang["取消"]) }})
    if(editing>=0) {
        val slot=editing
        val scope=rememberCoroutineScope()
        var value by remember(slot) { mutableStateOf(aliases[slot]) }
        var busy by remember { mutableStateOf(false) }
        var failed by remember { mutableStateOf(false) }
        AlertDialog(onDismissRequest={if(!busy) editing=-1},title={Text(title(slot))},text={
            OutlinedTextField(value,{value=it},label={Text(lang["自定义别名"])},singleLine=true,
                isError=failed,supportingText={if(failed) Text(lang["保存失败"])})
        },confirmButton={TextButton(enabled=!busy,onClick={
            busy=true
            val text=value.trim()
            scope.launch {
                try {
                    val cipher=withContext(Dispatchers.IO) { if(text.isEmpty()) null else Vault.sealAlias(slot,text) }
                    context.labels().edit().putString("alias_$slot",cipher).apply()
                    revision++
                    refreshWidgets(context)
                    editing=-1
                } catch(e:Exception) { failed=true }
                finally { busy=false }
            }
        }) { Text(lang["保存"]) }},dismissButton={TextButton(enabled=!busy,onClick={editing=-1}) { Text(lang["取消"]) }})
    }
}

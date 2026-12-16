package com.propromote.app

import android.app.KeyguardManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.widget.RemoteViews
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.animation.Crossfade
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.concurrent.Executors
import kotlinx.coroutines.*

private const val PROJECT="widget_project"
private fun Context.widgetPrefs()=getSharedPreferences("settings",Context.MODE_PRIVATE)
internal fun Context.widgetProject()=widgetPrefs().getLong(PROJECT,0L)
internal fun Context.clearWidgetProject(id:Long) {
    if(widgetProject()==id) widgetPrefs().edit().remove(PROJECT).apply()
}

// A direct activity PendingIntent keeps a widget tap user-initiated on Android 12+.
// This private entry point is never reachable via the exported launcher activity.
class WidgetCaptureActivity:android.app.Activity() {
    override fun onCreate(state:android.os.Bundle?) {
        super.onCreate(state)
        val app=applicationContext
        val id=intent.getLongExtra(PROJECT,0L)
        val guard=app.getSystemService(KeyguardManager::class.java)
        if(state!=null || id<=0 || id!=app.widgetProject() || guard==null ||
            guard.isDeviceLocked || guard.isKeyguardLocked) {
            finish()
            return
        }
        val time=System.currentTimeMillis()
        CoroutineScope(Dispatchers.Main.immediate).launch {
            try {
                val saved=withContext(Dispatchers.IO) {
                    runCatching { Records(app).use { it.record(id,time) } }.getOrNull()
                }
                if(saved!=null) {
                    pendingShortcut.value=saved.id
                    refreshWidgets(app)
                    startActivity(app.detailIntent())
                } else Toast.makeText(app,app.language()["保存失败"],Toast.LENGTH_SHORT).show()
            } finally { finish() }
        }
    }
}

class QuickWidget:RecorderWidget()
class SummaryWidget:RecorderWidget()
class MonthWidget:RecorderWidget()

private val providers=listOf(QuickWidget::class.java,SummaryWidget::class.java,MonthWidget::class.java)
private val worker=Executors.newSingleThreadExecutor()

abstract class RecorderWidget:AppWidgetProvider() {
    override fun onReceive(context:Context,intent:Intent) {
        val app=context.applicationContext
        val result=goAsync()
        worker.execute {
            try {
                renderWidgets(app)
            } finally { result.finish() }
        }
    }
}

internal fun refreshWidgets(context:Context) {
    val app=context.applicationContext
    worker.execute { renderWidgets(app) }
}

private fun renderWidgets(context:Context) {
    runCatching {
        val manager=AppWidgetManager.getInstance(context)
        val groups=providers.map { manager.getAppWidgetIds(ComponentName(context,it)) }
        if(groups.all { it.isEmpty() }) return
        val lang=context.language()
        val open=PendingIntent.getActivity(context,0,Intent(context,MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE)
        val today=LocalDate.now()
        val project=context.widgetProject()
        val days=if(groups[1].isNotEmpty() || groups[2].isNotEmpty())
            Records(context).use { db -> db.entries().map { it.local().toLocalDate() } } else emptyList()
        groups.forEachIndexed { group,ids ->
            if(ids.isEmpty()) return@forEachIndexed
            val layout=when(group) { 0->R.layout.widget_quick; 1->R.layout.widget_summary; else->R.layout.widget_month }
            val views=RemoteViews(context.packageName,layout)
            val ink=context.getColor(R.color.widget_ink)
            views.setOnClickPendingIntent(R.id.widget_root,open)
            when(group) {
                0 -> {
                    val owner=if(project==0L) null else Records(context).use { it.projects().find { p -> p.id==project } }
                    val name=if(owner==null) lang["未绑定"] else shortcutName(0,lang,context.shortcutMode(),
                        owner,context.shortcutAlias(0),false)
                    views.setTextViewText(R.id.widget_title,name)
                    if(project!=0L) {
                        val tap=Intent(context,WidgetCaptureActivity::class.java).putExtra(PROJECT,project)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
                        views.setOnClickPendingIntent(R.id.widget_root,PendingIntent.getActivity(context,1,tap,
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
                    }
                }
                1 -> {
                    views.setTextViewText(R.id.widget_title,lang["今天"]+"\n"+today.format(DateTimeFormatter.ofPattern("MM / dd")))
                    views.setTextViewText(R.id.widget_value,days.count { it==today }.toString())
                }
                else -> {
                    val month=YearMonth.from(today)
                    views.setTextViewText(R.id.widget_title,today.format(DateTimeFormatter.ofPattern("yyyy.MM")))
                    views.setImageViewBitmap(R.id.widget_calendar,monthBitmap(month,monthCounts(days,month),ink))
                    views.setContentDescription(R.id.widget_calendar,lang["月度日历"])
                }
            }
            manager.updateAppWidget(ids,views)
        }
    }
}

private fun monthBitmap(month:YearMonth,counts:List<Int>,ink:Int):Bitmap {
    val start=month.atDay(1).dayOfWeek.value-1
    val bitmap=Bitmap.createBitmap(350,((start+counts.size+6)/7)*36,Bitmap.Config.ARGB_8888)
    val canvas=Canvas(bitmap)
    val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply { color=ink }
    counts.forEachIndexed { i,n ->
        val x=(i+start)%7*50f
        val y=(i+start)/7*36f
        paint.alpha=when(n) {0->30;1->155;2->200;else->255}
        canvas.drawRoundRect(x+4,y+3,x+46,y+33,8f,8f,paint)
    }
    return bitmap
}

@Composable
internal fun WidgetSettings(projects:List<Project>,back:()->Unit) {
    val context=LocalContext.current
    val lang=LocalLanguage.current
    var choosing by remember { mutableStateOf(false) }
    var selected by remember { mutableLongStateOf(context.widgetProject()) }
    val titles=listOf("快速记录","今日概览","月度日历")
    val icons=listOf(Icons.Default.AddCircleOutline,Icons.Default.Today,Icons.Default.CalendarMonth)
    var page by rememberSaveable { mutableIntStateOf(0) }
    SettingsPage(lang["快捷方式"],back) {
        ShortcutNames()
        PreferenceChoice(listOf(lang["小组件"],lang["控制中心"]),page) { page=it }
        Crossfade(targetState=page,label="快捷方式") { indexPage ->
            if(indexPage==1) TileSettings(projects)
            else Column(verticalArrangement=Arrangement.spacedBy(22.dp)) {
                val linked=projects.firstOrNull { it.id==selected }
                PreferenceGroup(lang["绑定项目"],if(projects.isEmpty()) lang["请先在首页创建项目"] else null) {
                    PreferenceRow(Icons.Default.Bolt,lang["快速记录"],linked?.let { it.emoji+"  "+it.name } ?: lang["选择项目"],
                        action={choosing=true}) { Icon(Icons.Default.ChevronRight,null) }
                }
                PreferenceGroup(lang["添加到桌面"],lang["概览和日历只显示汇总。"]) {
                    titles.forEachIndexed { index,title ->
                        PreferenceRow(icons[index],lang[title],lang[listOf("点加号记录一次","查看今天的记录次数","查看本月记录分布")[index]]) {
                            FilledTonalIconButton(enabled=index!=0 || linked!=null,onClick={
                                val manager=AppWidgetManager.getInstance(context)
                                val sent=runCatching {
                                    manager.isRequestPinAppWidgetSupported &&
                                        manager.requestPinAppWidget(ComponentName(context,providers[index]),null,null)
                                }.getOrDefault(false)
                                if(!sent) Toast.makeText(context,lang["请长按桌面手动添加小组件"],Toast.LENGTH_LONG).show()
                            }) { Icon(Icons.Default.Add,lang["添加到桌面"]+" · "+lang[title]) }
                        }
                    }
                }
            }
        }
    }
    if(choosing) ShortcutPicker(lang["选择项目"],projects,selected,{choosing=false}) { id ->
        selected=id
        context.widgetPrefs().edit().putLong(PROJECT,id).apply()
        refreshWidgets(context)
        choosing=false
    }
}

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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.concurrent.Executors
import kotlinx.coroutines.flow.update

private const val RECORD="com.quickrecorder2.app.WIDGET_RECORD"
private const val PROJECT="widget_project"
private fun Context.widgetPrefs()=getSharedPreferences("settings",Context.MODE_PRIVATE)
private fun Context.widgetProject()=widgetPrefs().getLong(PROJECT,0L)
internal fun Context.clearWidgetProject(id:Long) {
    if(widgetProject()==id) widgetPrefs().edit().remove(PROJECT).apply()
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
                if(intent.action==RECORD && this is QuickWidget) {
                    val guard=app.getSystemService(KeyguardManager::class.java)
                    val id=app.widgetProject()
                    if(guard==null || guard.isDeviceLocked || guard.isKeyguardLocked || id<=0 || id!=intent.getLongExtra(PROJECT,0)) return@execute
                    val ok=runCatching {
                        Records(app).use { it.record(id,System.currentTimeMillis()) }
                    }.isSuccess
                    if(ok) tileRevision.update { it+1 }
                    val lang=app.language()
                    app.mainExecutor.execute {
                        Toast.makeText(app,lang[if(ok) "已记录" else "保存失败"],Toast.LENGTH_SHORT).show()
                    }
                }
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
                    views.setTextViewText(R.id.widget_title,lang[if(project==0L) "未绑定" else "瞬记"])
                    if(project!=0L) {
                        val tap=Intent(context,QuickWidget::class.java).setAction(RECORD).putExtra(PROJECT,project)
                        views.setOnClickPendingIntent(R.id.widget_root,PendingIntent.getBroadcast(context,1,tap,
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
    SettingsPage(lang["快捷方式"],back) {
        Text(lang["小组件"],style=MaterialTheme.typography.titleMedium)
        Text(lang["桌面只显示汇总，不显示项目名称和内容。"],style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
        titles.forEachIndexed { index,title ->
            Surface(Modifier.fillMaxWidth(),shape=RoundedCornerShape(28.dp),color=MaterialTheme.colorScheme.surfaceContainerLow) {
                Column(Modifier.padding(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    SettingsHeading(icons[index],lang[title],lang[listOf("点加号记录一次","查看今天的记录次数","查看本月记录分布")[index]])
                    if(index==0) {
                        Row(Modifier.fillMaxWidth().clickable { choosing=true }.padding(vertical=10.dp),verticalAlignment=Alignment.CenterVertically) {
                            Text(projects.firstOrNull { it.id==selected }?.name ?: lang["选择项目"],Modifier.weight(1f))
                            Icon(Icons.Default.ChevronRight,null)
                        }
                    }
                    FilledTonalButton(modifier=Modifier.fillMaxWidth(),enabled=index!=0 || selected!=0L,onClick={
                        val manager=AppWidgetManager.getInstance(context)
                        val sent=runCatching {
                            manager.isRequestPinAppWidgetSupported &&
                                manager.requestPinAppWidget(ComponentName(context,providers[index]),null,null)
                        }.getOrDefault(false)
                        if(!sent) Toast.makeText(context,lang["请长按桌面手动添加小组件"],Toast.LENGTH_LONG).show()
                    }) { Text(lang["添加到桌面"]) }
                }
            }
        }
        TileSettings(projects)
    }
    if(choosing) AlertDialog(onDismissRequest={choosing=false},title={Text(lang["选择项目"])},text={
        LazyColumn(Modifier.heightIn(max=360.dp)) {
            items(listOf(Project(0,lang["未绑定"],emptyList()))+projects) { p ->
                Row(Modifier.fillMaxWidth().clickable {
                    selected=p.id
                    context.widgetPrefs().edit().putLong(PROJECT,p.id).apply()
                    refreshWidgets(context)
                    choosing=false
                }.padding(vertical=14.dp),verticalAlignment=Alignment.CenterVertically) {
                    RadioButton(selected==p.id,null)
                    Text(p.name,Modifier.padding(start=12.dp))
                }
            }
        }
    },confirmButton={TextButton(onClick={choosing=false}) { Text(lang["取消"]) }})
}

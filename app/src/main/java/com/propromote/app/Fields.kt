package com.propromote.app

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import kotlin.math.roundToInt
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject

enum class Kind(val label:String) {
    TEXT("文本"), NUMBER("文本"), SINGLE("选择"), MULTI("选择"), PHOTO("图片"), STARS("评价")
}
data class FieldSpec(val kind:Kind=Kind.TEXT,val options:List<String> = emptyList())
// Keys stay constant across locales and single/multiple selection switches.
private const val AUTO_PREFIX="\u0000qr:"
private val autoLabels=mapOf("text" to "文本","choice" to "选择","photo" to "图片","rating" to "评价")
internal fun fieldKey(name:String,kind:Kind):String = name.trim().ifEmpty {
    AUTO_PREFIX+when(kind) {
        Kind.TEXT,Kind.NUMBER -> "text"
        Kind.SINGLE,Kind.MULTI -> "choice"
        Kind.PHOTO -> "photo"
        Kind.STARS -> "rating"
    }
}
internal fun fieldTitle(key:String,lang:UiLanguage):String =
    if(key.startsWith(AUTO_PREFIX)) autoLabels[key.removePrefix(AUTO_PREFIX)]?.let { lang[it] } ?: key else key

internal data class PickedImage(val id:Long,val key:String,val uri:Uri?)

internal fun encodeSpecs(specs:Map<String,FieldSpec>)=JSONObject().apply {
    for((name,spec) in specs) put(name,JSONObject().put("kind",spec.kind.name).put("options",JSONArray(spec.options)))
}
internal fun decodeSpecs(data:JSONObject):Map<String,FieldSpec> {
    val obj=data.optJSONObject("specs") ?: return emptyMap()
    return obj.keys().asSequence().associateWith { name ->
        val value=obj.getJSONObject(name)
        val options=value.getJSONArray("options")
        FieldSpec(Kind.valueOf(value.getString("kind")),List(options.length()){ options.getString(it) })
    }
}

internal fun readPhoto(context:Context,uri:Uri):ByteArray {
    val source=ImageDecoder.createSource(context.contentResolver,uri)
    val bitmap=ImageDecoder.decodeBitmap(source) { decoder,info,_ ->
        val size=info.size
        val ratio=minOf(1.0,1600.0/maxOf(size.width,size.height))
        decoder.setTargetSize(maxOf(1,(size.width*ratio).toInt()),maxOf(1,(size.height*ratio).toInt()))
        decoder.allocator=ImageDecoder.ALLOCATOR_SOFTWARE
    }
    try {
        val out=ByteArrayOutputStream()
        for(quality in listOf(88,76,60,46)) {
            out.reset()
            check(bitmap.compress(Bitmap.CompressFormat.JPEG,quality,out))
            if(out.size()<=1024*1024) return out.toByteArray()
        }
        error("Photo too large")
    } finally { bitmap.recycle() }
}
internal fun validatePhoto(bytes:ByteArray) {
    val info=BitmapFactory.Options().apply { inJustDecodeBounds=true }
    BitmapFactory.decodeByteArray(bytes,0,bytes.size,info)
    require(info.outMimeType=="image/jpeg" && info.outWidth in 1..1600 && info.outHeight in 1..1600)
}

@Composable
internal fun PhotoPreview(db:Records,id:String,name:String) {
    val image by produceState<Bitmap?>(null,id) {
        value=withContext(Dispatchers.IO) {
            runCatching {
                val data=db.photo(id)
                try { BitmapFactory.decodeByteArray(data,0,data.size) } finally { data.fill(0) }
            }.getOrNull()
        }
    }
    image?.let {
        Image(it.asImageBitmap(),name,Modifier.fillMaxWidth().heightIn(max=320.dp).clip(RoundedCornerShape(16.dp)),contentScale=ContentScale.Fit)
    } ?: Icon(Icons.Default.Image,name)
}

private fun Kind.symbol()=when(this) {
    Kind.TEXT -> Icons.Default.Notes
    Kind.NUMBER -> Icons.Default.Notes
    Kind.SINGLE -> Icons.Default.RadioButtonChecked
    Kind.MULTI -> Icons.Default.Checklist
    Kind.PHOTO -> Icons.Default.Image
    Kind.STARS -> Icons.Default.StarOutline
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FieldsEditor(fields:List<Pair<String,FieldSpec>>,scroll:LazyListState,viewportTop:Float,change:(List<Pair<String,FieldSpec>>)->Unit) {
    val lang=LocalLanguage.current
    var index by remember { mutableIntStateOf(-1) }
    Row(Modifier.fillMaxWidth().padding(horizontal=20.dp),verticalAlignment=Alignment.CenterVertically) {
        Text(lang["自定义字段"],Modifier.weight(1f),style=MaterialTheme.typography.titleSmall)
        TextButton(onClick={index=fields.size}) { Icon(Icons.Default.Add,null,Modifier.size(18.dp)); Text(lang["添加"]) }
    }
    if(fields.isEmpty()) Text(lang["仅计次"],Modifier.padding(horizontal=20.dp),color=MaterialTheme.colorScheme.onSurfaceVariant,style=MaterialTheme.typography.bodyMedium)
    val haptic=LocalHapticFeedback.current
    val height=with(LocalDensity.current){56.dp.toPx()}
    val latest by rememberUpdatedState(fields)
    val onChange by rememberUpdatedState(change)
    var dragged by remember { mutableStateOf<String?>(null) }
    var shift by remember { mutableFloatStateOf(0f) }
    var top by remember { mutableFloatStateOf(0f) }
    fun move(delta:Float) {
        val list=latest
        val current=list.indexOfFirst { it.first==dragged }
        if(current<0) return
        shift+=delta
        val target=(current+(shift/height).roundToInt()).coerceIn(list.indices)
        if(target!=current) {
            shift-=(target-current)*height
            onChange(list.toMutableList().apply { add(target,removeAt(current)) })
        }
    }
    LaunchedEffect(dragged) {
        if(dragged==null) return@LaunchedEffect
        while(isActive) {
            withFrameNanos { }
            val y=top+shift
            val distance=when {
                y<0 -> -height*.12f
                y+height>scroll.layoutInfo.viewportEndOffset -> height*.12f
                else -> 0f
            }
            if(distance!=0f) move(scroll.scrollBy(distance))
        }
    }
    fields.forEachIndexed { i,(name,spec) ->
        key(name) {
            val active=dragged==name
            val colors=MaterialTheme.colorScheme
            val tint by animateColorAsState(if(active) colors.primaryContainer else colors.surfaceContainerLow,tween(180),label="字段高亮")
            val position=remember { Animatable(i*height) }
            LaunchedEffect(i,active,height) {
                if(active) position.snapTo(i*height)
                else position.animateTo(i*height,tween(210,easing=FastOutSlowInEasing))
            }
            Row(Modifier.fillMaxWidth().height(56.dp).zIndex(if(active) 1f else 0f)
                .onGloballyPositioned { if(dragged==name) top=it.positionInRoot().y-viewportTop-shift }
                .graphicsLayer { translationY=if(active) shift else position.value-i*height }
                .background(tint)
                .pointerInput(name,height) {
                    detectDragGesturesAfterLongPress(
                        onDragStart={ dragged=name; shift=0f; haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
                        onDragEnd={ dragged=null; shift=0f },
                        onDragCancel={ dragged=null; shift=0f },
                        onDrag={pointer,amount -> pointer.consume(); move(amount.y)}
                    )
                }.clickable { index=i }.padding(horizontal=20.dp),
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                Text(fieldTitle(name,lang),Modifier.weight(1f),maxLines=1,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Icon(Icons.Default.DragHandle,lang["长按拖动排序"],Modifier.size(22.dp),tint=colors.onSurfaceVariant)
            }
        }
    }
    Spacer(Modifier.height(14.dp))
    if(index<0) return
    val old=fields.getOrNull(index)
    var name by remember(index) { mutableStateOf(old?.first?.takeUnless { it.startsWith(AUTO_PREFIX) }.orEmpty()) }
    var kind by remember(index) { mutableStateOf(old?.second?.kind?.takeUnless { it==Kind.NUMBER } ?: Kind.TEXT) }
    var opts by remember(index) { mutableStateOf(old?.second?.options.orEmpty().joinToString("\n")) }
    val withOptions=kind==Kind.SINGLE || kind==Kind.MULTI
    val options=if(withOptions) opts.lines().map { it.trim() }.filter { it.isNotBlank() }.distinct() else emptyList()
    val storedKey=fieldKey(name,kind)
    val duplicate=fields.indices.any { it!=index && fields[it].first==storedKey }
    AlertDialog(onDismissRequest={index=-1},title={Text(lang["自定义字段"])},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            val focus=remember { FocusRequester() }
            LaunchedEffect(Unit) { focus.requestFocus() }
            OutlinedTextField(name,{name=it.replace("\u0000","")},Modifier.fillMaxWidth().focusRequester(focus),label={Text(lang["字段名称（可选）"])},placeholder={Text(lang[kind.label])},
                supportingText={ if(duplicate) Text(lang[if(name.isBlank()) "该类型已有未命名字段，请填写名称" else "字段名称已存在"]) },isError=duplicate,singleLine=true)
            FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                listOf(Kind.TEXT,Kind.SINGLE,Kind.PHOTO,Kind.STARS).forEach { type ->
                    FilterChip(kind==type || (type==Kind.SINGLE && withOptions),{kind=type},{Text(lang[type.label])},leadingIcon={Icon(type.symbol(),null,Modifier.size(16.dp))})
                }
            }
            if(withOptions) Row(verticalAlignment=Alignment.CenterVertically) {
                Text(lang["允许多选"],Modifier.weight(1f))
                Switch(kind==Kind.MULTI,{kind=if(it) Kind.MULTI else Kind.SINGLE})
            }
            if(withOptions) OutlinedTextField(opts,{opts=it},Modifier.fillMaxWidth(),label={Text(lang["每行一个选项，至少两个"])},minLines=3)
            if(old!=null) TextButton(onClick={
                change(fields.filterIndexed { i,_ -> i!=index }); index=-1
            }) { Text(lang["移除字段"],color=MaterialTheme.colorScheme.error) }
        }
    },confirmButton={
        Button(enabled=!duplicate && (!withOptions || options.size>=2),onClick={
            val item=storedKey to FieldSpec(kind,options)
            change(fields.toMutableList().apply { if(old==null) add(item) else set(index,item) })
            index=-1
        }) { Text(lang["保存"]) }
    },dismissButton={TextButton(onClick={index=-1}) { Text(lang["取消"]) }})
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ValueEditor(name:String,spec:FieldSpec,value:String,hasPhoto:Boolean,pick:()->Unit,close:()->Unit,save:(String)->Unit) {
    val lang=LocalLanguage.current
    var draft by remember(name) { mutableStateOf(value) }
    val valid=when(spec.kind) {
        Kind.NUMBER -> draft.isBlank() || draft.trim().replace(',','.').toBigDecimalOrNull()!=null
        else -> true
    }
    AlertDialog(onDismissRequest=close,title={Text(name)},text={
        Column(Modifier.verticalScroll(rememberScrollState())) {
            when(spec.kind) {
                Kind.PHOTO -> {
                    FilledTonalButton(onClick=pick,modifier=Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Image,null); Spacer(Modifier.width(8.dp)); Text(lang[if(hasPhoto) "更换图片" else "选择图片"])
                    }
                    if(hasPhoto) TextButton(onClick={save("")}) { Text(lang["移除图片"],color=MaterialTheme.colorScheme.error) }
                }
                Kind.SINGLE,Kind.MULTI -> {
                    val chosen=draft.lines().filter { it.isNotEmpty() }
                    FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        (spec.options+chosen).distinct().forEach { option ->
                            val active=option in chosen
                            FilterChip(active,{
                                draft=when {
                                    active -> (chosen-option).joinToString("\n")
                                    spec.kind==Kind.SINGLE -> option
                                    else -> (chosen+option).joinToString("\n")
                                }
                            },{ Text(option) },leadingIcon=if(active) ({ Icon(Icons.Default.Check,null,Modifier.size(16.dp)) }) else null)
                        }
                    }
                }
                Kind.STARS -> Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly) {
                    for(i in 1..5) IconButton(onClick={draft=if(draft==i.toString()) "" else i.toString()},modifier=Modifier.weight(1f)) {
                        Icon(if(i<=(draft.toIntOrNull() ?: 0)) Icons.Default.Star else Icons.Default.StarOutline,i.toString(),tint=MaterialTheme.colorScheme.primary)
                    }
                }
                else -> {
                    val focus=remember { FocusRequester() }
                    val numeric=spec.kind==Kind.NUMBER
                    LaunchedEffect(focus) { focus.requestFocus() }
                    OutlinedTextField(draft,{draft=it},Modifier.fillMaxWidth().focusRequester(focus),
                        keyboardOptions=KeyboardOptions(keyboardType=if(numeric) KeyboardType.Decimal else KeyboardType.Text),
                        isError=!valid,singleLine=numeric,minLines=if(numeric) 1 else 3,maxLines=if(numeric) 1 else 8)
                }
            }
        }
    },confirmButton={
        if(spec.kind!=Kind.PHOTO) Button(enabled=valid,onClick={save(draft)}) { Text(lang["保存"]) }
    },dismissButton={TextButton(onClick=close) { Text(lang["取消"]) }})
}

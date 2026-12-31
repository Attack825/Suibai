package dev.suibai.probe

import android.widget.VideoView
import android.widget.MediaController
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONArray
import java.io.File
import kotlinx.coroutines.*

@Composable internal fun CaptionScreen(video:File,body:String,limit:Long,exit:()->Unit){
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    val cache=remember{File(video.parentFile,"captions.json")}
    val player=remember{VideoView(ctx)}
    var lines by remember{mutableStateOf<List<Caption>>(emptyList())}
    var progress by remember{mutableIntStateOf(0)}
    var working by remember{mutableStateOf(true)}
    var message by remember{mutableStateOf("")}
    var position by remember{mutableLongStateOf(0)}
    var stopAt by remember{mutableLongStateOf(0)}
    var edit by remember{mutableIntStateOf(-1)}
    fun update(value:List<Caption>){
        lines=value
        runCatching{
            val data=JSONArray()
            value.forEach{data.put(JSONArray().put(it.text).put(it.start).put(it.end).put(it.enabled).put(it.review))}
            val tmp=File(video.parentFile,"captions.tmp")
            tmp.writeText(data.toString())
            check(tmp.renameTo(cache))
        }.onFailure{message="本机草稿保存失败"}
    }
    LaunchedEffect(video){
        try{
            val old=runCatching{
                val arr=JSONArray(cache.readText())
                List(arr.length()){i->arr.getJSONArray(i).let{Caption(it.getString(0),it.getLong(1),it.getLong(2),it.getBoolean(3),it.getBoolean(4))}}
            }.getOrNull()
            if(old!=null)lines=old else update(withContext(Dispatchers.Default){
                analyze(ctx.applicationContext,video,body,limit){progress=it}
            })
        }catch(e:CancellationException){throw e}
        catch(e:Exception){message=if(e is IllegalArgumentException)e.message.orEmpty() else "音频分析失败，请检查素材"}
        finally{working=false}
    }
    LaunchedEffect(player){
        while(true){
            position=player.currentPosition.toLong().coerceAtLeast(0)
            if(stopAt>0&&position>=stopAt){player.pause();stopAt=0}
            delay(100)
        }
    }
    DisposableEffect(Unit){onDispose{player.stopPlayback()}}
    val export=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/x-subrip")){uri->
        if(uri!=null)scope.launch{
            message=try{
                val content=srt(lines,limit)
                withContext(Dispatchers.IO){ctx.contentResolver.openOutputStream(uri,"wt")!!.bufferedWriter(Charsets.UTF_8).use{it.write(content)}}
                "SRT 已保存"
            }catch(e:Exception){"保存失败，请重新选择位置"}
        }
    }
    BackHandler(onBack=exit)
    if(edit in lines.indices){
        val item=lines[edit]
        var a by remember(edit){mutableLongStateOf(item.start)}
        var b by remember(edit){mutableLongStateOf(item.end)}
        DialogBox("校准时间",{edit=-1}){
            Text(item.text)
            Text("起点  "+stamp(a))
            Row{
                TextButton({a=maxOf(0,a-100)}){Text("−0.1 秒")}
                TextButton({a=minOf(limit,a+100)}){Text("+0.1 秒")}
                TextButton({a=position}){Text("当前")}
            }
            Text("终点  "+stamp(b))
            Row{
                TextButton({b=maxOf(0,b-100)}){Text("−0.1 秒")}
                TextButton({b=minOf(limit,b+100)}){Text("+0.1 秒")}
                TextButton({b=position}){Text("当前")}
            }
            TextButton({stopAt=b;player.seekTo(a.toInt());player.start()},enabled=b>a){Text("回听选段")}
            Button({update(lines.toMutableList().apply{set(edit,item.copy(start=a,end=b,enabled=true,review=false))});edit=-1;message=""},enabled=b>a&&b<=limit){Text("采用原句并保存")}
        }
    }
    Column(Modifier.fillMaxSize().padding(horizontal=14.dp)){
        Row(verticalAlignment=Alignment.CenterVertically){
            TextButton(exit){Text(if(working)"取消" else "返回")}
            Text("原稿字幕",Modifier.weight(1f),fontSize=20.sp)
            Button({
                try{srt(lines,limit);export.launch("随白-"+video.parentFile!!.name.take(8)+".srt")}
                catch(e:IllegalArgumentException){message=e.message.orEmpty()}
            },enabled=lines.any{it.enabled}){Text("导出 SRT")}
        }
        Box(Modifier.fillMaxWidth().weight(.38f),contentAlignment=Alignment.Center){
            AndroidView({player.apply{
                setVideoPath(video.path)
                setMediaController(MediaController(ctx).also{it.setAnchorView(this)})
                setOnPreparedListener{seekTo(1)}
            }},Modifier.fillMaxSize())
            lines.firstOrNull{it.enabled&&position>=it.start&&position<it.end}?.let{
                Text(it.text,Modifier.align(Alignment.BottomCenter).background(ink.copy(.85f),curve).padding(8.dp),color=mint)
            }
        }
        if(working){
            Text("本机语音对齐  $progress% · 离开将取消",Modifier.padding(vertical=12.dp))
            LinearProgressIndicator(progress={progress/100f},modifier=Modifier.fillMaxWidth())
        }else if(lines.isNotEmpty()){
            Text("已选 "+lines.count{it.enabled}+" / "+lines.size+"  ·  点原句回听，漏读默认排除",color=muted,fontSize=13.sp)
        }
        if(message.isNotEmpty())Text(message,color=peach)
        LazyColumn(Modifier.weight(.62f),verticalArrangement=Arrangement.spacedBy(6.dp)){
            itemsIndexed(lines){i,c->
                Row(Modifier.fillMaxWidth().background(panelColor,curve).padding(6.dp),verticalAlignment=Alignment.CenterVertically){
                    Checkbox(c.enabled,{v->update(lines.toMutableList().apply{set(i,c.copy(enabled=v))});message=""})
                    Column(Modifier.weight(1f).clickable{stopAt=c.end;player.seekTo(c.start.toInt());player.start()}){
                        Text(c.text,color=if(c.enabled)pearl else muted)
                        Text(stamp(c.start).drop(3)+" – "+stamp(c.end).drop(3),fontSize=12.sp,color=muted)
                    }
                    TextButton({edit=i}){Text(if(c.review)"待核对" else "校准",color=if(c.review)peach else mint)}
                }
            }
        }
    }
}

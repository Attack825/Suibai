package dev.suibai.probe

import android.content.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import android.media.*
import android.os.Build
import android.provider.MediaStore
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import org.json.JSONObject
import kotlinx.coroutines.*

private fun File.info()=JSONObject(File(this,"info.json").readText())
internal fun readSnapshot(ctx:Context,id:String)=runCatching{
    val m=File(ctx.takes(),id).info()
    Script(id=m.getString("doc"),title=m.getString("title"),body=m.getString("body"))
}.getOrNull()
private fun publish(ctx:Context,file:File){
    val cr=ctx.contentResolver
    val values=ContentValues().apply{
        put("_display_name","随白_"+System.currentTimeMillis()+".mp4")
        put("mime_type","video/mp4")
        if(Build.VERSION.SDK_INT>=29){put("relative_path","Movies/Suibai");put("is_pending",1)}
    }
    val uri=checkNotNull(cr.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,values))
    try{
        cr.openOutputStream(uri)!!.use{out->file.inputStream().use{it.copyTo(out)}}
        if(Build.VERSION.SDK_INT>=29){
            values.clear()
            values.put("is_pending",0)
            check(cr.update(uri,values,null,null)>0)
        }
    }catch(e:Exception){cr.delete(uri,null,null);throw e}
}
private data class Clip(val dir:File,val meta:JSONObject){
    val video=File(dir,"take.mp4")
    val star=File(dir,"star")
}
@Composable internal fun Clips(exit:()->Unit,retake:(String)->Unit){
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    var version by remember{mutableIntStateOf(0)}
    var files by remember{mutableStateOf(emptyList<Clip>())}
    var selected by remember{mutableStateOf(setOf<File>())}
    var play by remember{mutableStateOf<File?>(null)}
    var confirm by remember{mutableStateOf(false)}
    var status by remember{mutableStateOf("")}
    var saving by remember{mutableStateOf(false)}
    var stars by remember{mutableStateOf(false)}
    var picking by remember{mutableStateOf(false)}
    fun finishSelection(){selected=emptySet();picking=false}
    LaunchedEffect(version){
        files=withContext(Dispatchers.IO){
            ctx.takes().listFiles().orEmpty().filter{it.isDirectory}.map{
                Clip(it,runCatching{it.info()}.getOrDefault(JSONObject()))
            }.sortedByDescending{it.meta.optLong("date")}
        }
    }
    fun save(){
        if(saving)return
        saving=true
        val list=files.filter{it.dir in selected&&it.video.exists()}
        scope.launch{
            val count=withContext(Dispatchers.IO){list.count{runCatching{publish(ctx,it.video)}.isSuccess}}
            status="已保存到相册 $count / "+selected.size
            saving=false
        }
    }
    val grant=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){if(it)save() else status="相册写入未授权"}
    var editing by remember{mutableStateOf<Clip?>(null)}
    editing?.let{clip->
        CaptionScreen(clip.video,clip.meta.getString("body"),clip.meta.getLong("ms")){editing=null}
        return
    }
    BackHandler{if(play!=null)play=null else if(!saving){if(picking)finishSelection() else exit()}}
    play?.let{file->
        Column{
            TextButton({play=null}){Text("返回素材库")}
            AndroidView({c->VideoView(c).apply{
                setVideoPath(file.path)
                setMediaController(MediaController(c).also{it.setAnchorView(this)})
                setOnErrorListener{_,_,_->status="视频无法播放";play=null;true}
                start()
            }},Modifier.fillMaxSize())
        }
        return
    }
    if(confirm)ConfirmRemoval("删除 "+selected.size+" 条素材？","本机视频和对应的稿件快照将永久删除。已保存到系统相册的视频不受影响。",{confirm=false}){
        val targets=files.filter{it.dir in selected}
        status=if(targets.map{it.dir.deleteRecursively()}.all{it})"已删除" else "部分删除失败"
        finishSelection();confirm=false;version++
    }
    val visible=files.filter{!stars||it.star.exists()}
    Column(Modifier.fillMaxSize().padding(horizontal=16.dp)){
        Row(Modifier.padding(vertical=6.dp),verticalAlignment=Alignment.CenterVertically){
            IconButton({if(picking)finishSelection() else exit()},enabled=!saving){
                Icon(if(picking)Icons.Default.Close else Icons.AutoMirrored.Filled.ArrowBack,"返回")
            }
            Text(if(picking)"已选 "+selected.size+" 条" else "本机素材库",Modifier.weight(1f),fontSize=23.sp,fontWeight=FontWeight.Bold)
            TextButton({
                status=""
                if(picking)selected=if(selected.size==visible.size)emptySet() else visible.map{it.dir}.toSet()
                else picking=true
            },enabled=!saving&&visible.isNotEmpty()){
                Text(if(!picking)"选择" else if(selected.size==visible.size)"全不选" else "全选",fontSize=16.sp)
            }
        }
        if(!picking)Choices(listOf("全部  "+files.size,"优选  "+files.count{it.star.exists()}),if(stars)1 else 0){stars=it==1;status=""}
        if(status!="")Text(status,Modifier.padding(10.dp),color=mint)
        if(visible.isEmpty())Column(Modifier.weight(1f).fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
            Glyph("folder",mint,44)
            Text(if(stars)"还没有优选素材" else "还没有拍摄素材",Modifier.padding(14.dp),fontSize=19.sp,fontWeight=FontWeight.Bold)
            Text(if(stars)"点视频右侧的星标，留下满意的一条" else "录制完成后，视频会自动保存在这里",color=muted)
        } else LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(vertical=14.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
            items(visible,{it.dir.name}){clip->
                val m=clip.meta
                val valid=clip.video.exists()
                val thumb by produceState<android.graphics.Bitmap?>(null,clip.dir){
                    if(valid)value=withContext(Dispatchers.IO){
                        runCatching{MediaMetadataRetriever().use{rr->
                            rr.setDataSource(clip.video.path)
                            rr.getScaledFrameAtTime(0,MediaMetadataRetriever.OPTION_CLOSEST_SYNC,320,320)
                        }}.getOrNull()
                    }
                }
                val on=clip.dir in selected
                fun toggle(){if(!saving)selected=if(on)selected-clip.dir else selected+clip.dir}
                val favorite=clip.star.exists()
                Row(Modifier.fillMaxWidth().clip(curve).background(if(on)Color(0xff303928) else panelColor)
                    .then(if(on)Modifier.border(1.dp,mint,curve) else Modifier)
                    .clickable(enabled=!saving&&(picking||valid)){if(picking)toggle() else play=clip.video}
                    .padding(12.dp),verticalAlignment=Alignment.CenterVertically){
                    Box(Modifier.width(86.dp).height(116.dp).clip(RoundedCornerShape(13.dp)).background(ink),contentAlignment=Alignment.Center){
                        thumb?.let{Image(it.asImageBitmap(),null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop)}
                        if(valid){
                            Icon(Icons.Default.PlayArrow,"回放",Modifier.size(34.dp).background(Color.Black.copy(.5f),curve).padding(5.dp),tint=Color.White)
                            val sec=m.optLong("ms")/1000
                            Text("%02d:%02d".format(sec/60,sec%60),Modifier.align(Alignment.BottomEnd).padding(5.dp).background(Color.Black.copy(.78f),curve).padding(horizontal=6.dp),fontSize=12.sp,color=Color.White)
                        }else Glyph("folder",muted,26)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)){
                        Row(verticalAlignment=Alignment.CenterVertically){
                            Text(m.optString("title","未完成的拍摄"),Modifier.weight(1f),fontSize=18.sp,fontWeight=FontWeight.Bold,maxLines=2,overflow=TextOverflow.Ellipsis)
                            if(picking)Checkbox(on,{toggle()},enabled=!saving)
                            else IconButton({if(favorite)clip.star.delete() else clip.star.createNewFile();version++}){
                                Icon(Icons.Default.Star,if(favorite)"取消优选" else "设为优选",tint=if(favorite)Color(0xffffd579) else Color(0xff95989f))
                            }
                        }
                        Text(SimpleDateFormat("MM/dd  HH:mm:ss").format(Date(m.optLong("date")))+"   ·   "+m.optString("lens"),color=muted,fontSize=13.sp)
                        if(!valid||m.optString("status")!="已保存")Text(if(valid)m.optString("status") else "录制中断，未封装",color=peach,fontSize=13.sp)
                        if(!picking)Row(horizontalArrangement=Arrangement.spacedBy(8.dp),modifier=Modifier.padding(top=8.dp)){
                            listOf("字幕","原稿重拍").forEachIndexed{i,label->
                                TextButton({if(i==0)editing=clip else retake(clip.dir.name)},Modifier.weight(if(i==0)1f else 1.4f).heightIn(min=46.dp),
                                    enabled=m.has("body")&&(i!=0||valid&&m.has("ms")),shape=RoundedCornerShape(13.dp),contentPadding=PaddingValues(2.dp),
                                    colors=ButtonDefaults.textButtonColors(containerColor=if(i==0)mint.copy(.11f) else Color(0xff34363c),contentColor=if(i==0)mint else pearl)){Text(label)}
                            }
                        }
                    }
                }
            }
        }
        if(picking)Row(Modifier.fillMaxWidth().padding(vertical=12.dp),horizontalArrangement=Arrangement.spacedBy(12.dp),verticalAlignment=Alignment.CenterVertically){
            Button({confirm=true},Modifier.weight(1f).height(52.dp),enabled=!saving&&selected.isNotEmpty(),shape=curve,
                colors=ButtonDefaults.buttonColors(containerColor=coral.copy(.14f),contentColor=coral),contentPadding=PaddingValues(2.dp)){
                Icon(Icons.Default.Delete,null,Modifier.size(20.dp));Text(" 删除")
            }
            Button({if(Build.VERSION.SDK_INT<29)grant.launch("android.permission.WRITE_EXTERNAL_STORAGE") else save()},Modifier.weight(1.65f).height(52.dp),
                enabled=!saving&&files.any{it.dir in selected&&it.video.exists()},shape=curve,contentPadding=PaddingValues(2.dp)){
                Text(if(saving)"保存中…" else "保存到相册",fontWeight=FontWeight.Bold)
            }
        }
    }
}


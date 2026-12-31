package dev.suibai.probe

import android.net.Uri
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.foundation.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import kotlin.math.roundToInt

@Composable internal fun Choices(labels:List<String>,index:Int,choose:(Int)->Unit){
    Row(Modifier.fillMaxWidth().background(ink,curve).padding(4.dp),horizontalArrangement=Arrangement.spacedBy(3.dp)){
        labels.forEachIndexed{i,label->
            val on=i==index
            Box(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(if(on)lime else panelColor)
                .clickable{choose(i)}.semantics{selected=on}.heightIn(min=44.dp),contentAlignment=Alignment.Center){
                Text(label,fontWeight=FontWeight.Bold,fontSize=14.sp,color=if(on)ink else pearl)
            }
        }
    }
}
internal val coral=Color(0xffff9087)
@Composable internal fun DialogBox(title:String,close:()->Unit,body:@Composable ColumnScope.()->Unit){
    Dialog(close,DialogProperties(usePlatformDefaultWidth=false)){
        Surface(Modifier.padding(18.dp).widthIn(max=440.dp).fillMaxWidth(),shape=RoundedCornerShape(28.dp),contentColor=pearl,color=Color(0xff202125)){
            Column(Modifier.padding(20.dp)){
                Row(verticalAlignment=Alignment.CenterVertically){
                    Text(title,Modifier.weight(1f),fontSize=23.sp,fontWeight=FontWeight.Bold,maxLines=2,overflow=TextOverflow.Ellipsis)
                    IconButton(close){Icon(Icons.Default.Close,"关闭",tint=muted)}
                }
                Column(Modifier.fillMaxWidth().weight(1f,false).verticalScroll(rememberScrollState()).padding(top=12.dp),
                    verticalArrangement=Arrangement.spacedBy(10.dp),content=body)
            }
        }
    }
}
@Composable internal fun ConfirmRemoval(title:String,detail:String,cancel:()->Unit,label:String="确认删除",remove:()->Unit){
    Dialog(cancel,DialogProperties(usePlatformDefaultWidth=false)){
        Surface(Modifier.padding(20.dp).widthIn(max=400.dp).fillMaxWidth(),shape=RoundedCornerShape(28.dp),contentColor=pearl,color=Color(0xff242529)){
            Column(Modifier.padding(22.dp)){
                Column(Modifier.weight(1f,false).verticalScroll(rememberScrollState())){
                    Box(Modifier.size(52.dp).background(coral.copy(.13f),CircleShape),contentAlignment=Alignment.Center){
                        Icon(Icons.Default.Delete,null,tint=coral,modifier=Modifier.size(28.dp))
                    }
                    Text(title,Modifier.padding(top=18.dp),fontWeight=FontWeight.Bold,fontSize=22.sp)
                    Text(detail,Modifier.padding(top=8.dp),fontSize=15.sp,lineHeight=23.sp,color=muted)
                }
                Row(Modifier.fillMaxWidth().padding(top=22.dp).height(IntrinsicSize.Min),horizontalArrangement=Arrangement.spacedBy(12.dp)){
                    listOf("取消",label).forEachIndexed{i,t->
                        Button(if(i==0)cancel else remove,Modifier.weight(1f).heightIn(min=52.dp).fillMaxHeight(),
                            shape=RoundedCornerShape(16.dp),contentPadding=PaddingValues(6.dp),
                            colors=ButtonDefaults.buttonColors(containerColor=if(i==0)Color(0xff393a40) else coral,contentColor=if(i==0)pearl else ink)){
                            Text(t,fontWeight=FontWeight.Bold,fontSize=16.sp)
                        }
                    }
                }
            }
        }
    }
}
@Composable internal fun SettingRow(icon:String,title:String,hint:String,tone:Color,action:()->Unit){
    Row(Modifier.fillMaxWidth().background(Color(0xff2c2d32),curve).clip(curve).clickable(onClick=action).padding(14.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
        Box(Modifier.size(42.dp).background(tone.copy(.13f),RoundedCornerShape(14.dp)),contentAlignment=Alignment.Center){Glyph(icon,tone,22)}
        Column(Modifier.weight(1f)){
            Text(title,fontWeight=FontWeight.Bold,fontSize=17.sp)
            Text(hint,color=muted,fontSize=13.sp,lineHeight=19.sp)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight,null,tint=muted)
    }
}
@Composable internal fun Library(m:Workspace,repo:SuibaiModel,close:()->Unit){
    var action by remember{mutableStateOf("")}
    var target by remember{mutableStateOf(m.current)}
    var name by remember{mutableStateOf("")}
    val back={action=""}
    when(action){
        ""->DialogBox("文稿库 · "+m.docs.size,close){
            Button(onClick={name="";action="新建文稿"}){Text("＋ 新建文稿")}
            m.docs.forEach{doc->
                Row(Modifier.background(if(m.id==doc.id)Color(0xff38412b) else paper,curve).padding(12.dp),verticalAlignment=Alignment.CenterVertically){
                    Column(Modifier.weight(1f).clickable{repo.select(doc.id);close()}){
                        Text((if(m.id==doc.id)"✓ " else "")+doc.title,fontWeight=FontWeight.Bold)
                        Text(doc.body.ifBlank{"空白文稿"},color=muted,maxLines=1,overflow=TextOverflow.Ellipsis)
                    }
                    TextButton(onClick={target=doc;action="更多"}){Text("更多")}
                }
            }
        }
        "更多"->DialogBox(target.title,back){
            TextButton(onClick={name=target.title;action="重命名"}){Text("重命名")}
            TextButton(onClick={repo.save(Script(title=target.title+" 副本",body=target.body),true);close()}){Text("复制一份")}
            TextButton(onClick={action="删除文稿"}){Text("删除文稿")}
        }
        "删除文稿"->ConfirmRemoval("删除文稿？","「"+target.title+"」删除后无法恢复。已拍素材仍会保留。",back){repo.remove(target);back()}
        else->DialogBox(action,back){
            OutlinedTextField(name,{name=it.take(40)},singleLine=true,label={Text("文稿标题")})
            Button(onClick={
                val title=name.trim().ifBlank{"未命名文稿"}
                if(action=="重命名")repo.save(target.copy(title=title)) else repo.save(Script(title=title),true)
                close()
            }){Text("保存")}
        }
    }
}
@Composable private fun Range(label:String,value:Int,min:Int,max:Int,unit:String,update:(Int)->Unit){
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
        Text(label,Modifier.weight(1f),fontWeight=FontWeight.Medium)
        Text(value.toString()+unit,color=lime,fontWeight=FontWeight.Bold)
    }
    Slider(value.toFloat(),{update(it.roundToInt())},Modifier.semantics{contentDescription=label},valueRange=min.toFloat()..max.toFloat(),colors=SliderDefaults.colors(inactiveTrackColor=Color(0xff46484e),inactiveTickColor=Color.Transparent))
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun Styles(initial:Style,excerpt:String,close:()->Unit,save:(Style)->Unit){
    var s by remember{mutableStateOf(initial)}
    ModalBottomSheet(onDismissRequest=close,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true),containerColor=panelColor,contentColor=pearl){
        Column(Modifier.fillMaxWidth().padding(horizontal=21.dp)){
            Row(verticalAlignment=Alignment.CenterVertically){
                Text("阅读样式",Modifier.weight(1f),fontWeight=FontWeight.Bold,fontSize=23.sp)
                TextButton(onClick={s=Style()}){Text("恢复默认")}
            }
            Box(Modifier.fillMaxWidth().heightIn(max=130.dp).background(Color(0xff858681),curve)){
                Text(excerpt.ifBlank{"看着镜头，自然地说。"},Modifier.fillMaxWidth().graphicsLayer{scaleX=if(s.mirror)-1f else 1f}.background(ink.copy(alpha=s.opacity/100f),curve).padding(16.dp),style=s.text(true),color=tones[s.tone],maxLines=2,overflow=TextOverflow.Ellipsis)
            }
            Column(Modifier.weight(1f,fill=false).verticalScroll(rememberScrollState()).padding(vertical=18.dp)){
                Choices(listOf("正常阅读","水平镜像"),if(s.mirror)1 else 0){s=s.copy(mirror=it==1)}
                Spacer(Modifier.height(8.dp))
                Choices(listOf("粗体","常规","衬线","等宽"),s.font){s=s.copy(font=it)}
                Row(Modifier.fillMaxWidth().padding(vertical=10.dp),horizontalArrangement=Arrangement.SpaceEvenly){
                    tones.forEachIndexed{i,t->
                        Row(Modifier.clip(curve).clickable{s=s.copy(tone=i)}.semantics{selected=i==s.tone}.height(48.dp).padding(horizontal=5.dp),verticalAlignment=Alignment.CenterVertically){
                            Box(Modifier.size(23.dp).background(t,CircleShape),contentAlignment=Alignment.Center){if(s.tone==i)Glyph("check",ink,18)}
                            Text(listOf("青柠","暖黄","天蓝","浅粉")[i],Modifier.padding(start=4.dp),fontSize=13.sp)
                        }
                    }
                }
                Range("全屏字号",s.size,18,46," sp"){s=s.copy(size=it)}
                Range("行间留白",s.gap,0,24," sp"){s=s.copy(gap=it)}
                Range("当前行距顶部",s.anchor,0,50,"%"){s=s.copy(anchor=it)}
                Range("悬浮背景不透明度",s.opacity,40,100,"%"){s=s.copy(opacity=it)}
            }
            Row(Modifier.padding(vertical=10.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)){
                OutlinedButton(onClick=close,Modifier.weight(1f).height(52.dp)){Text("取消")}
                Button(onClick={save(s)},Modifier.weight(2f).height(52.dp)){Text("应用样式")}
            }
        }
    }
}
@Composable internal fun Level(peak:Int){
    val values=remember{mutableStateListOf<Float>()}
    LaunchedEffect(peak){values.add(((SoundCheck.db(peak.toDouble()).replace(',','.').toFloatOrNull()?:-90f)/60f+1).coerceIn(.03f,1f));if(values.size>42)values.removeAt(0)}
    Canvas(Modifier.fillMaxWidth().height(24.dp).background(ink,curve)){
        val dx=size.width/42
        values.forEachIndexed{i,v->
            val x=(i+42-values.size+.5f)*dx
            drawLine(mint,androidx.compose.ui.geometry.Offset(x,size.height*(1-v)/2),androidx.compose.ui.geometry.Offset(x,size.height*(1+v)/2),dx*.6f)
        }
    }
}
@Composable internal fun AudioDialog(uri:Uri?,close:()->Unit){
    val ctx=LocalContext.current
    var text by remember{mutableStateOf(if(uri==null)"请说一句话，检测 5 秒，不保存录音" else "正在本机解码音轨…")}
    var level by remember{mutableIntStateOf(0)}
    val check=remember{SoundCheck(ctx)}
    DisposableEffect(Unit){onDispose{check.cancel=true}}
    LaunchedEffect(uri){
        try{
            text=withContext(Dispatchers.IO){
                if(uri!=null)check.decode(uri) else {
                    var active=0;var peak=0;var frames=0
                    capture(true){_,p->
                        if(p>300)active++
                        peak=maxOf(p,peak)
                        withContext(Dispatchers.Main){level=p}
                        ++frames<50
                    }
                    (if(active<3)"未检测到持续声音" else "检测到声音")+" · 峰值 "+SoundCheck.db(peak.toDouble())+" dBFS"
                }
            }
        }catch(e:CancellationException){throw e}
        catch(e:Exception){text=if(uri==null)"麦克风不可用，请检查权限和占用情况" else "无法完整解码，请检查视频格式"}
    }
    DialogBox(if(uri==null)"拍前试麦" else "视频收音检测",close){
        if(uri==null)Level(level)
        Text(text)
        Text("请回放试录视频，确认相机实际收音。",color=muted)
    }
}





package dev.suibai.probe

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlin.math.*

internal val lime=Color(0xffd1fa69)
internal val pearl=Color(0xfffaf9f1)
internal val panelColor=Color(0xff25272b)
internal val ash=Color(0xffb8bbc1)
internal val lilac=Color(0xffbeb1ff)
internal val peach=Color(0xffffab81)
internal val dim=Color(0xff606362)

@Composable internal fun Glyph(name:String,color:Color,side:Int=20){
    Canvas(Modifier.size(side.dp)){
        scale(size.width/24f,pivot=Offset.Zero){
            val stroke=Stroke(1.8f,cap=StrokeCap.Round,join=StrokeJoin.Round)
            fun line(x:Int,y:Int,u:Int,v:Int)=drawLine(color,Offset(x.toFloat(),y.toFloat()),Offset(u.toFloat(),v.toFloat()),1.8f,StrokeCap.Round)
            fun rect(x:Float,y:Float,w:Float,h:Float)=drawRoundRect(color,Offset(x,y),Size(w,h),CornerRadius(2.4f),style=stroke)
            when(name){
                "brand"->{
                    listOf(7f,15f,21f,14f,8f).forEachIndexed{i,h->
                        val x=3+i*4.5f
                        drawLine(color,Offset(x,12-h/2),Offset(x,12+h/2),3.1f,StrokeCap.Round)
                    }
                }
                "play"->drawPath(Path().apply{moveTo(6f,3f);lineTo(21f,12f);lineTo(6f,21f);close()},color)
                "pause"->{rect(6f,4f,3f,16f);rect(15f,4f,3f,16f)}
                "mic"->{rect(9f,2f,6f,13f);drawArc(color,0f,180f,false,Offset(5f,4f),Size(14f,14f),style=stroke);line(12,18,12,22);line(8,22,16,22)}
                "folder"->drawPath(Path().apply{moveTo(2f,6f);quadraticTo(2f,4f,4f,4f);lineTo(9f,4f);lineTo(12f,7f);lineTo(20f,7f);quadraticTo(22f,7f,22f,9f);lineTo(22f,18f);quadraticTo(22f,20f,20f,20f);lineTo(4f,20f);quadraticTo(2f,20f,2f,18f);close()},color,style=stroke)
                "paste"->{rect(4f,4f,16f,18f);drawRoundRect(color,Offset(8f,1f),Size(8f,6f),CornerRadius(2f));line(8,11,16,11);line(8,15,13,15)}
                "clock"->{drawCircle(color,9f,Offset(12f,12f),style=stroke);line(12,7,12,12);line(12,12,16,14)}
                "mix"->{line(3,7,21,7);line(3,17,21,17);drawCircle(color,3f,Offset(9f,7f));drawCircle(color,3f,Offset(16f,17f))}
                "check"->{line(5,12,10,17);line(10,17,20,6)}
                "minus"->line(5,12,19,12)
                "plus"->{line(5,12,19,12);line(12,5,12,19)}
            }
        }
    }
}
@Composable private fun Tool(label:String,icon:String,fg:Color=pearl,action:()->Unit){
    Row(Modifier.clip(CircleShape).clickable(onClick=action).heightIn(min=48.dp).padding(horizontal=7.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)){
        Glyph(icon,fg,18);Text(label,color=fg,fontSize=14.sp,fontWeight=FontWeight.Medium)
    }
}
@Composable private fun ModeArt(i:Int,c:Color){
    Canvas(Modifier.size(54.dp,34.dp)){
        scale(size.width/54f,pivot=Offset.Zero){
            val st=Stroke(2.2f,cap=StrokeCap.Round,join=StrokeJoin.Round)
            when(i){
                0->{
                    drawArc(c,152f,236f,false,Offset(4f,5f),Size(46f,46f),style=Stroke(3f,cap=StrokeCap.Round))
                    for(j in 0..6)rotate(-90+j*30f,Offset(27f,28f)){
                        drawLine(c,Offset(27f,10f),Offset(27f,13f),2f,StrokeCap.Round)
                    }
                    drawLine(c,Offset(27f,28f),Offset(39f,14f),3f,StrokeCap.Round)
                    drawCircle(c,4f,Offset(27f,28f))
                }
                1->listOf(4,10,19,12,26,33,18,10,24,15,9,4).forEachIndexed{j,h->
                    drawLine(c,Offset(3+j*4.3f,17-h*.45f),Offset(3+j*4.3f,17+h*.45f),2.8f,StrokeCap.Round)
                }
                else->{
                    drawRoundRect(c.copy(alpha=.4f),Offset(3f,2f),Size(38f,24f),CornerRadius(5f),style=st)
                    drawRoundRect(c,Offset(15f,10f),Size(36f,23f),CornerRadius(5f))
                    drawLine(if(c==ink)peach else ink,Offset(21f,17f),Offset(44f,17f),2f,StrokeCap.Round)
                    drawLine(if(c==ink)peach else ink,Offset(21f,23f),Offset(35f,23f),2f,StrokeCap.Round)
                }
            }
        }
    }
}
@Composable private fun Modes(mode:Int,set:(Int)->Unit){
    Row(horizontalArrangement=Arrangement.spacedBy(9.dp)){
        listOf("匀速滚动","语音跟随","悬浮窗").forEachIndexed{i,name->
            val on=mode==i
            val accent=listOf(lime,lilac,peach)[i]
            val bg by animateColorAsState(if(on)accent else panelColor,label="mode")
            val fg=if(on)ink else pearl
            Box(Modifier.weight(1f).clip(curve).background(bg).clickable{set(i)}.semantics{selected=on;role=Role.RadioButton}.padding(13.dp)){
                Column(verticalArrangement=Arrangement.spacedBy(13.dp)){
                    ModeArt(i,if(on)ink else accent)
                    Text(name,fontSize=16.sp,color=fg,fontWeight=FontWeight.Bold)
                }
                if(on)Box(Modifier.align(Alignment.TopEnd).size(17.dp).background(ink,CircleShape),contentAlignment=Alignment.Center){Glyph("check",accent,14)}
            }
        }
    }
}
@Composable private fun Ruler(rate:Int,set:(Int)->Unit){
    var preview by remember(rate){mutableIntStateOf(rate)}
    Column(Modifier.fillMaxWidth().padding(top=4.dp)){
        Row(verticalAlignment=Alignment.CenterVertically){
            Text("滚动速度",Modifier.weight(1f),fontSize=15.sp,color=ash)
            Text(preview.toString(),color=lime,fontSize=24.sp,fontWeight=FontWeight.Bold,fontFamily=FontFamily.Monospace)
            Text("  字 / 分",color=ash,fontSize=13.sp)
        }
        Row(verticalAlignment=Alignment.CenterVertically){
            fun step(n:Int){set((rate+n).coerceIn(60,600))}
            @Composable fun Adjust(icon:String,name:String,n:Int){
                Box(Modifier.size(48.dp).clip(CircleShape).clickable{step(n)}.semantics{contentDescription=name},contentAlignment=Alignment.Center){
                    Box(Modifier.size(36.dp).background(panelColor,CircleShape),contentAlignment=Alignment.Center){Glyph(icon,pearl)}
                }
            }
            Adjust("minus","减速",-20)
            Box(Modifier.weight(1f).height(54.dp),contentAlignment=Alignment.Center){
                Canvas(Modifier.fillMaxWidth().padding(horizontal=12.dp).height(32.dp)){
                    for(j in 0..54){
                        val x=size.width*j/54f
                        val active=60+j*10==preview
                        val h=size.height*when{active->1f;j%5==0->.72f;else->.35f}
                        drawLine(if(60+j*10<=preview)lime else Color(0xff64686c),Offset(x,center.y-h/2),Offset(x,center.y+h/2),
                            if(active)3.dp.toPx() else 1.4.dp.toPx(),StrokeCap.Round)
                    }
                }
                val hidden=Color.Transparent
                Slider(preview.toFloat(),{preview=(it/10).roundToInt()*10},Modifier.semantics{contentDescription="每分钟字数"},valueRange=60f..600f,
                    onValueChangeFinished={set(preview)},colors=SliderDefaults.colors(thumbColor=hidden,inactiveTrackColor=hidden,activeTrackColor=hidden))
            }
            Adjust("plus","加速",20)
        }
    }
}

@Composable internal fun Studio(m:Workspace,repo:SuibaiModel,open:(String)->Unit,start:()->Unit,edit:(String)->Unit,paste:()->Unit,sample:()->Unit,clear:()->Unit){
    val d=m.current;val o=m.options
    val n=remember(d.body){d.body.count{!it.isWhitespace()}}
    val seconds=ceil(n*60.0/o.speed).toInt()
    val voice=o.mode==1||o.mode==2&&o.follow
    var full by remember(d.id){mutableStateOf(false)}
    if(full){
        androidx.activity.compose.BackHandler{full=false}
        Column(Modifier.fillMaxSize().background(pearl).padding(horizontal=20.dp)){
            Row(Modifier.heightIn(min=64.dp),verticalAlignment=Alignment.CenterVertically){
                Text(d.title,Modifier.weight(1f),color=ink,fontWeight=FontWeight.Bold,fontSize=20.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                Button(onClick={full=false}){Text("完成")}
            }
            HorizontalDivider(color=Color(0xffdedfd5))
            BasicTextField(d.body,edit,Modifier.fillMaxWidth().weight(1f).padding(vertical=14.dp).semantics{contentDescription="全文编辑"},
                textStyle=TextStyle(color=ink,fontSize=20.sp,lineHeight=34.sp),cursorBrush=SolidColor(ink),
                decorationBox={if(d.body.isEmpty())Text("输入你的口播稿…",color=dim);it()})
            Row(verticalAlignment=Alignment.CenterVertically){
                Text(n.toString()+" 字 · 本机自动保存",Modifier.weight(1f),color=dim,fontSize=13.sp)
                Tool("粘贴文稿","paste",ink,paste)
            }
        }
        return
    }
    BoxWithConstraints(Modifier.fillMaxSize()){
        val compact=maxHeight<770.dp
        val extra=if(o.mode==2)62 else 0
        val lineCount=((maxHeight.value-530-extra+(if(voice)87 else 0))/29).toInt().coerceIn(4,12)
        val side=if(maxWidth<365.dp)14.dp else 20.dp
        Column(Modifier.fillMaxSize().padding(horizontal=side)){
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())){
                Row(Modifier.fillMaxWidth().height(if(compact)60.dp else 76.dp),verticalAlignment=Alignment.CenterVertically){
                    Glyph("brand",lime,28)
                    Text("随白",Modifier.weight(1f).padding(start=7.dp),color=pearl,fontSize=30.sp,letterSpacing=0.sp,fontWeight=FontWeight.Black)
                    Tool("导入","folder"){open("导入")}
                    Tool("设置","mix"){open("设置")}
                    Spacer(Modifier.width(6.dp))
                    Tool("文稿库","folder"){open("文稿库")}
                }
                Column(Modifier.fillMaxWidth().background(pearl,RoundedCornerShape(26.dp)).padding(horizontal=19.dp,vertical=10.dp)){
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Text(d.title,Modifier.weight(1f).clickable{open("文稿库")},fontWeight=FontWeight.Black,color=ink,fontSize=22.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                        Box(Modifier.background(Color(0xffe9eadf),CircleShape)){Tool("粘贴文稿","paste",ink,paste)}
                    }
                    key(d.id){BasicTextField(d.body,edit,Modifier.fillMaxWidth().padding(vertical=10.dp).semantics{contentDescription="编辑文稿"},
                        minLines=if(compact)3 else minOf(lineCount,6),maxLines=lineCount,
                        textStyle=TextStyle(color=Color(0xff333630),fontSize=18.sp,lineHeight=29.sp),cursorBrush=SolidColor(ink),
                        decorationBox={if(d.body.isEmpty())Text("从这里开始写，或粘贴你的口播稿…",color=dim,fontSize=17.sp);it()})}
                    HorizontalDivider(color=Color(0xffdedfd5))
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Glyph("clock",dim,16)
                        Text(if(n==0)"  自动保存" else if(voice)"  "+n+" 字" else "  %02d:%02d   ·   %d 字".format(seconds/60,seconds%60,n),
                            Modifier.weight(1f),fontSize=13.sp,color=dim,maxLines=1)
                        if(n==0)TextButton(onClick=sample,contentPadding=PaddingValues(4.dp)){Text("用示例",color=ink)}
                        else TextButton(onClick={full=true},contentPadding=PaddingValues(4.dp)){Text("全文编辑",color=ink)}
                        if(n>0)TextButton(onClick=clear,contentPadding=PaddingValues(4.dp)){Text("清空",color=dim)}
                        else TextButton(onClick={full=true},contentPadding=PaddingValues(4.dp)){Text("全文编辑",color=ink)}
                    }
                }
                Spacer(Modifier.height(if(compact)6.dp else 14.dp))
                Row(verticalAlignment=Alignment.CenterVertically){
                    Text("提词模式",Modifier.weight(1f),color=pearl,fontSize=20.sp,fontWeight=FontWeight.Bold)
                    Tool("阅读样式","mix",ash){open("阅读样式")}
                }
                Spacer(Modifier.height(6.dp))
                Modes(o.mode){i->repo.options{it.copy(mode=i)}}
                if(o.mode==2){
                    Spacer(Modifier.height(10.dp))
                    Choices(listOf("匀速滚动","语音跟随 · 实验"),if(o.follow)1 else 0){i->repo.options{it.copy(follow=i==1)}}
                }
                Spacer(Modifier.height(12.dp))
                Text(when(o.mode){
                    0->"全屏匀速滚动，轻点文稿暂停。"
                    1->"在本机识别语音。跟着你读，停下来时等你。"
                    else->if(o.follow)"需启用无障碍服务。先试录并回放，确认相机收音。" else "悬浮在相机上方，不占用麦克风。"
                },color=ash,fontSize=14.sp,lineHeight=20.sp)
                if(!voice)Spacer(Modifier.height(if(compact)0.dp else 8.dp))
                if(!voice)Ruler(o.speed){v->repo.options{it.copy(speed=v)}}
            }
            Row(Modifier.fillMaxWidth().padding(vertical=10.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)){
            OutlinedButton(onClick={open("拍摄")},Modifier.weight(1f).height(58.dp),contentPadding=PaddingValues(2.dp),shape=curve){Text("●  拍摄",fontSize=17.sp)}
            Button(onClick=start,Modifier.weight(1.85f).height(58.dp),contentPadding=PaddingValues(2.dp),colors=ButtonDefaults.buttonColors(containerColor=lime,contentColor=ink),shape=RoundedCornerShape(21.dp)){
                Glyph("play",ink,22)
                Spacer(Modifier.width(10.dp))
                Text(when(o.mode){0->"开始匀速提词";1->"开始语音跟随";else->if(o.follow)"打开悬浮跟读" else "打开悬浮窗"},fontWeight=FontWeight.Bold,fontSize=18.sp)
            }
            }
        }
    }
}


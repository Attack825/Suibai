package dev.suibai.probe

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay

@Composable private fun Key(label:String,mod:Modifier=Modifier,primary:Boolean=false,action:()->Unit){
    Box(mod.heightIn(min=44.dp).background(if(primary)mint else Color(0xff323438),RoundedCornerShape(12.dp))
        .clickable(onClick=action).padding(horizontal=6.dp),contentAlignment=Alignment.Center){
        Row(verticalAlignment=Alignment.CenterVertically){
            if(primary&&label!="恢复"){Glyph(if(label=="暂停")"pause" else "play",ink,16);Spacer(Modifier.width(4.dp))}
            Text(label,color=if(primary)ink else Color.White,fontSize=14.sp,fontWeight=FontWeight.Bold)
        }
    }
}
private fun Modifier.handle(f:Overlay?,resize:Boolean=false)=pointerInput(f){
    if(f!=null)detectDragGestures(onDragEnd=f::save,onDragCancel=f::save){change,amount->
        change.consume();f.drag(amount.x.toInt(),amount.y.toInt(),resize)
    }
}
@Composable internal fun ReaderScreen(s:Session,repo:Repository,f:Overlay?,exit:()->Unit){
    val r by s.state.collectAsStateWithLifecycle()
    val model by repo.data.collectAsStateWithLifecycle()
    val style=model?.options?.style?:Style()
    val small=f!=null
    val wide=!small && androidx.compose.ui.platform.LocalConfiguration.current.orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE
    var menu by remember{mutableStateOf(false)}
    var simple by remember{mutableStateOf(false)}
    val locked=f?.locked==true
    val hide=locked||simple
    LaunchedEffect(r.playing,menu,simple,locked){
        if(!r.playing){f?.unlock()}
        else if(small&&!menu&&!locked&&!simple){delay(6000);simple=true}
    }
    if(f!=null&&f.mini){
        Key("恢复",Modifier.fillMaxSize(),true){f.minimize(false)}
        return
    }
    LaunchedEffect(r.playing){if(!r.playing)simple=false}
    fun setSize(n:Int){repo.options{it.copy(style=it.style.copy(size=n.coerceIn(18,46)))}}
    val text=s.script
    val color=tones[style.tone]
    val range=remember(text,r.pos){phrase(text,r.pos) to nextPhrase(text,r.pos)}
    val highlighted=remember(text,color,range){
        buildAnnotatedString{append(text);if(range.first>0)addStyle(SpanStyle(Color(0xff94989d)),0,range.first);if(range.first<range.second)addStyle(SpanStyle(color),range.first,range.second)}
    }
    Column(Modifier.fillMaxSize().background(ink.copy(alpha=if(small)style.opacity/100f else 1f),RoundedCornerShape(if(small)18.dp else 0.dp))
        .padding(horizontal=if(small)10.dp else if(wide)38.dp else 18.dp,vertical=if(wide)2.dp else 10.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
        if(!hide){
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
                Text((if(r.voice)"跟读" else "匀速")+(if(small)" · 拖动" else "提词"),
                    Modifier.weight(1f).handle(f).padding(vertical=12.dp),fontSize=14.sp,color=mint)
                if(!small)Key(if(style.mirror)"取消镜像" else "镜像"){repo.options{it.copy(style=style.copy(mirror=!style.mirror))}}
                if(wide)Key("上一句"){s.skip(false)}
                if(small)Key("精简"){menu=false;simple=true}
                Text((100L*r.pos/text.length).toString()+"%",color=Color.White,fontSize=13.sp)
                Key(if(small)"关闭" else "退出",action=exit)
            }
            LinearProgressIndicator(progress={r.pos.toFloat()/text.length},modifier=Modifier.fillMaxWidth(),color=color,trackColor=Color(0xff35363b))
        }
        if((!hide&&!wide)||r.warning)Text((if(!r.voice&&!r.warning)"${r.speed} 字/分 · " else "")+r.status,color=if(r.warning)Color(0xffffd981) else Color(0xffc6c8cc),fontSize=13.sp)
        if(!hide&&r.voice&&!wide)Level(r.peak)
        if(menu&&f!=null){
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(5.dp)){
                val labels=listOf("上一句","下一句","重读","减速","加速","切换模式","小字","大字","透明度","精简","最小化","锁定","靠左","靠右","3 秒开始")
                labels.chunked(3).forEach{line->
                    Row(horizontalArrangement=Arrangement.spacedBy(5.dp)){
                        line.forEach{label->Key(label,Modifier.weight(1f)){
                            menu=false
                            when(label){
                                "上一句"->s.skip(false)
                                "下一句"->s.skip(true)
                                "重读"->{s.seek(0);s.start()}
                                "减速"->s.speed(-20)
                                "加速"->s.speed(20)
                                "切换模式"->s.switch()
                                "小字"->setSize(style.size-2)
                                "大字"->setSize(style.size+2)
                                "透明度"->repo.options{it.copy(style=style.copy(opacity=if(style.opacity<=50)100 else style.opacity-10))}
                                "精简"->simple=true
                                "最小化"->{s.pause();f.minimize(true)}
                                "锁定"->f.lock()
                                "靠左"->f.snap(false)
                                "靠右"->f.snap(true)
                                "3 秒开始"->s.start(3)
                            }
                        }}
                    }
                }
                Text("点正文暂停，再点句子定位。精简时轻点恢复。",color=mint,fontSize=13.sp)
            }
        }else{
            val scroll=rememberScrollState()
            var height by remember{mutableIntStateOf(0)}
            var layout by remember{mutableStateOf<TextLayoutResult?>(null)}
            val line=layout?.getLineForOffset(r.pos)?:0
            LaunchedEffect(line,layout,height,scroll.maxValue){
                layout?.let{scroll.animateScrollTo(it.getLineTop(line).toInt())}
            }
            val density=androidx.compose.ui.platform.LocalDensity.current
            val h=with(density){height.toDp()}
            Box(Modifier.weight(1f).fillMaxWidth().onSizeChanged{height=it.height}
                .pointerInput(s){
                    var scale=1f
                    detectTransformGestures{_,_,z,_->
                        scale*=z
                        if(scale>1.12f||scale<.89f){val size=repo.data.value!!.options.style.size;setSize(size+if(scale>1)2 else -2);scale=1f}
                    }
                }.verticalScroll(scroll)){
                Text(highlighted,Modifier.fillMaxWidth().graphicsLayer{scaleX=if(style.mirror)-1f else 1f}.padding(top=h*(style.anchor/100f),bottom=h)
                    .pointerInput(simple,r.playing){detectTapGestures{where->
                        if(simple)simple=false else if(r.playing)s.pause()
                        else layout?.let{s.seek(phrase(text,it.getOffsetForPosition(where)))}
                    }},style=style.text(small),color=Color.White,onTextLayout={layout=it})
            }
        }
        if(!hide)Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
            Key(if(small)"调节" else "重读",Modifier.width(62.dp)){if(small)menu=!menu else{s.seek(0);s.start()}}
            Key(when{r.playing->"暂停";r.pos==text.length->"再读一次";r.pos>0->"继续";else->"开始"},Modifier.weight(1f),true){
                menu=false;if(r.playing)s.pause() else s.start()
            }
            if(small)Text("拖动缩放",Modifier.handle(f,true).padding(vertical=12.dp),color=mint,fontSize=14.sp)
            else Key("下一句"){s.skip(true)}
        }
    }
}

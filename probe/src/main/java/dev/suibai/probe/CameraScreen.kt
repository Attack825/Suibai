package dev.suibai.probe

import android.util.Range
import android.content.pm.ActivityInfo
import android.view.WindowManager
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.camera.video.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.*
import androidx.lifecycle.compose.*
import androidx.activity.compose.BackHandler
import kotlin.math.roundToInt

@Composable internal fun CameraScreen(doc:Script,o:Options,exit:()->Unit,library:()->Unit){
    val ctx=LocalContext.current as Main
    val life=androidx.lifecycle.compose.LocalLifecycleOwner.current
    val app=ctx.applicationContext
    val preview=remember{PreviewView(ctx).apply{
        implementationMode=PreviewView.ImplementationMode.PERFORMANCE
        scaleType=PreviewView.ScaleType.FIT_CENTER
    }}
    val take=remember{Take(app,doc,o.speed,o.mode==1||o.mode==2&&o.follow)}
    val s=take.session
    val r by s.state.collectAsStateWithLifecycle()
    var front by rememberSaveable{mutableStateOf(true)}
    var quality by rememberSaveable{mutableStateOf("自动")}
    var fps by rememberSaveable{mutableIntStateOf(0)}
    var recorder by remember{mutableStateOf<Recorder?>(null)}
    var qualities by remember{mutableStateOf(listOf("自动"))}
    var rates by remember{mutableStateOf(listOf(0))}
    var settings by remember{mutableStateOf(false)}
    var mirror by rememberSaveable{mutableStateOf(o.style.mirror)}
    var error by remember{mutableStateOf("")}
    var ready by remember{mutableStateOf(false)}
    LaunchedEffect(take){
        try{
            s.prepare()
            ready=true
        }catch(e:kotlinx.coroutines.CancellationException){throw e}
        catch(e:Exception){
            if(s.state.value.voice)s.switch()
            take.message="识别初始化失败，匀速录像仍可用"
        }
    }
    var retry by remember{mutableIntStateOf(0)}
    val wide=LocalConfiguration.current.orientation==2
    val busy=take.busy
    val map=mapOf("480p" to Quality.SD,"720p" to Quality.HD,"1080p" to Quality.FHD,"4K" to Quality.UHD)
    DisposableEffect(Unit){
        val watch=LifecycleEventObserver{_,e->if(e==Lifecycle.Event.ON_STOP)take.stop("切入后台")}
        life.lifecycle.addObserver(watch)
        ctx.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose{
            life.lifecycle.removeObserver(watch)
            take.close()
            ctx.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            ctx.requestedOrientation=ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }
    LaunchedEffect(busy){ctx.requestedOrientation=if(busy)ActivityInfo.SCREEN_ORIENTATION_LOCKED else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED}
    DisposableEffect(front,quality,fps,retry,take.cameraRevision){
        var valid=true
        var provider:ProcessCameraProvider?=null
        recorder=null
        error=""
        val future=ProcessCameraProvider.getInstance(ctx)
        future.addListener({
            if(valid)try{
                val p=future.get()
                provider=p
                val lens=if(front)CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                val info=lens.filter(p.availableCameraInfos).first()
                val supported=Recorder.getVideoCapabilities(info).getSupportedQualities(DynamicRange.SDR)
                qualities=listOf("自动")+map.filterValues{it in supported}.keys
                rates=listOf(0)+info.supportedFrameRateRanges.filter{it.lower==it.upper}.map{it.upper}.distinct().sorted()
                val selector=map[quality]?.let{QualitySelector.from(it)}?:QualitySelector.fromOrderedList(
                    listOf(Quality.HD,Quality.FHD,Quality.SD),FallbackStrategy.higherQualityOrLowerThan(Quality.HD))
                val rec=Recorder.Builder().setQualitySelector(selector).build()
                val video=VideoCapture.Builder(rec).apply{if(fps>0)setTargetFrameRate(Range(fps,fps))}.build()
                val view=Preview.Builder().build()
                view.setSurfaceProvider(preview.surfaceProvider)
                p.bindToLifecycle(life,lens,view,video)
                recorder=rec
            }catch(e:Exception){
                android.util.Log.e("Suibai","bind failed",e)
                error="相机不可用，请切换镜头或恢复自动参数"
            }
        },ctx.mainExecutor)
        onDispose{valid=false;provider?.unbindAll()}
    }
    BackHandler{if(busy)take.stop() else exit()}
    var x by remember{mutableFloatStateOf(.05f)}
    var y by remember{mutableFloatStateOf(.03f)}
    var width by remember{mutableFloatStateOf(.9f)}
    var height by remember{mutableFloatStateOf(if(wide).85f else .42f)}
    if(settings)DialogBox("拍摄设置",{settings=false}){
        Text("分辨率 · "+quality)
        qualities.chunked(3).forEach{row->Choices(row,row.indexOf(quality)){quality=row[it]}}
        Text("目标帧率 · "+if(fps==0)"自动" else "$fps fps")
        rates.chunked(3).forEach{row->Choices(row.map{if(it==0)"自动" else "$it"},row.indexOf(fps)){fps=row[it]}}
        Text("实际帧率由镜头、分辨率和光线决定。",color=muted)
        TextButton(onClick={mirror=!mirror}){Text(if(mirror)"关闭文字镜像" else "开启文字镜像")}
        TextButton(onClick={x=.05f;y=.03f;width=.9f;height=if(wide).85f else .42f;quality="自动";fps=0;retry++;settings=false}){Text("重置构图与拍摄参数")}
    }
    Box(Modifier.fillMaxSize().background(Color.Black)){
        AndroidView({preview},Modifier.fillMaxSize())
        Column(Modifier.fillMaxSize()){
            Row(Modifier.fillMaxWidth().background(ink.copy(.86f)),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceEvenly){
                TextButton({exit()},enabled=!busy){Text("返回")}
                if(!busy){
                    TextButton({front=!front;quality="自动";fps=0}){Text(if(front)"前置 ⇄" else "后置 ⇄")}
                    TextButton({settings=true}){Text(quality+" · 设置")}
                    TextButton(library){Text("素材库")}
                }else{
                    Text(if(take.recording)"● REC  %02d:%02d".format(take.elapsed/60000,take.elapsed/1000%60) else "处理中",color=peach)
                    Text(if(take.peak>100)"收音中" else "低音量",color=mint)
                }
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()){
                val pad=maxHeight; val w=constraints.maxWidth
                val h=constraints.maxHeight
                Box(Modifier.offset{IntOffset((w*x).roundToInt(),(h*y).roundToInt())}
                    .size(maxWidth*width,maxHeight*height).background(ink.copy(alpha=o.style.opacity*.007f),curve)
                    .pointerInput(w,h){detectTransformGestures{_,pan,z,_->
                        width=(width*z).coerceIn(.42f,1f)
                        height=(height*z).coerceIn(.25f,1f)
                        x=(x+pan.x/w).coerceIn(0f,1-width)
                        y=(y+pan.y/h).coerceIn(0f,1-height)
                    }}.padding(12.dp)){
                    val scroll=rememberScrollState()
                    var layout by remember{mutableStateOf<TextLayoutResult?>(null)}
                    val pos=r.pos
                    val line=layout?.getLineForOffset(pos)?:0
                    LaunchedEffect(line,layout,scroll.maxValue){layout?.let{scroll.animateScrollTo(it.getLineTop(line).toInt())}}
                    val start=phrase(s.script,pos)
                    val end=nextPhrase(s.script,pos)
                    val text=remember(start,end,o.style.tone){
                        buildAnnotatedString{
                            append(s.script)
                            if(start>0)addStyle(SpanStyle(muted),0,start)
                            if(end>start)addStyle(SpanStyle(tones[o.style.tone]),start,end)
                        }
                    }
                    Text(text,Modifier.fillMaxWidth().graphicsLayer{scaleX=if(mirror)-1f else 1f}
                        .verticalScroll(scroll,enabled=false).padding(bottom=pad)
                        .pointerInput(s){detectTapGestures{pt->layout?.let{s.seek(phrase(s.script,it.getOffsetForPosition(pt)))}}},
                        color=Color.White,style=o.style.text(true),onTextLayout={layout=it})
                }
            }
            Column(Modifier.fillMaxWidth().background(ink.copy(.92f)).padding(horizontal=8.dp),horizontalAlignment=Alignment.CenterHorizontally){
                Text(error.ifEmpty{take.message.ifEmpty{if(busy)r.status else "拖动或双指缩放文稿 · 提词不会录入画面"}},fontSize=13.sp,color=if(error!=""||r.warning)peach else pearl)
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
                    TextButton({s.switch()},Modifier.weight(1f)){Text(if(r.voice)"语音 ⇄" else "匀速 ⇄")}
                    Button({
                        if(busy)take.stop() else recorder?.let{take.start(it,if(front)"前置" else "后置")}
                    },Modifier.weight(1.55f).height(54.dp),enabled=if(busy)take.recording else recorder!=null&&(!r.voice||ready),
                        colors=ButtonDefaults.buttonColors(containerColor=if(busy)peach else mint),contentPadding=PaddingValues(2.dp)){
                        Text(if(busy)"■  停止录像" else if(r.voice&&!ready)"准备跟读…" else "●  开始录像")
                    }
                    TextButton({if(busy){if(r.playing)s.pause() else s.start()}else s.seek(0)},Modifier.weight(1f),contentPadding=PaddingValues(1.dp)){
                        Text(if(!busy)"回开头" else if(r.playing)"暂停提词" else "继续提词")
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}


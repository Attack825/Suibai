package dev.suibai.probe

import android.content.Context
import android.os.SystemClock
import androidx.camera.video.*
import androidx.compose.runtime.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.channels.BufferOverflow
import org.json.*
import java.io.File
import java.util.UUID

internal fun Context.takes()=File(filesDir,"takes").apply{mkdirs()}
internal fun nowUs()=SystemClock.elapsedRealtimeNanos()/1000

internal class Take(private val app:Context,val doc:Script,val speed:Int,voice:Boolean){
    private val scope=CoroutineScope(Dispatchers.Main.immediate+SupervisorJob())
    private val samples=MutableSharedFlow<FloatArray>(extraBufferCapacity=160,onBufferOverflow=BufferOverflow.DROP_OLDEST)
    val session=Session(app,doc.body.trim(),true,false,speed,samples)
    init {if(!voice)session.switch()}
    var busy by mutableStateOf(false)
    var cameraRevision by mutableIntStateOf(0)
    var recording by mutableStateOf(false)
    var message by mutableStateOf("")
    var elapsed by mutableLongStateOf(0)
    var peak by mutableIntStateOf(0)
    private var stopped=false
    private var disposed=false
    private var active:Recording?=null
    private var mic:MicTrack?=null
    private var failure=""
    fun stop(reason:String=""){
        if(!busy||stopped)return
        stopped=true
        if(reason.isNotEmpty())failure=reason
        mic?.live=false
        recording=false
        session.pause()
        active?.stop()
    }
    fun close(){
        disposed=true
        stop("拍摄中断")
        session.close()
        if(!busy)scope.cancel()
    }
    fun start(recorder:Recorder,lens:String){
        if(busy)return
        val root=app.takes()
        if(root.usableSpace<128L*1024*1024){message="空间不足，请清理后再录";return}
        val dir=File(root,UUID.randomUUID().toString())
        if(!dir.mkdir()){message="无法创建素材";return}
        val video=File(dir,"silent.mp4")
        val source=app as? PcmInput ?: PcmInput{consume->capture(false){data,peak->consume(data,peak)}}
        val audio=MicTrack(File(dir,"audio.m4a"),source)
        val info=File(dir,"info.json")
        val log=JSONArray()
        val meta=JSONObject().put("date",System.currentTimeMillis()).put("doc",doc.id)
            .put("title",doc.title).put("body",doc.body.trim()).put("lens",lens)
            .put("status","录制中断").put("marks",log)
        val origin=longArrayOf(0)
        var worker:Job?=null
        var track:Job?=null
        var monitor:Job?=null
        mic=audio
        busy=true
        elapsed=0
        failure=""
        message="正在准备录制…"
        stopped=false
        if(session.state.value.pos==session.script.length)session.seek(0)
        try{
            info.writeText(meta.toString())
            val options=FileOutputOptions.Builder(video)
                .setFileSizeLimit((root.usableSpace-64L*1024*1024)/3).build()
            // CameraX records only video. MicTrack exclusively owns AudioRecord.
            active=recorder.prepareRecording(app,options).start(app.mainExecutor){event->
                val duration=event.recordingStats.recordedDurationNanos/1000
                when(event){
                    is VideoRecordEvent.Start->if(!stopped){
                        recording=true
                        origin[0]=nowUs()
                        message=""
                        audio.live=true
                        worker=scope.launch(Dispatchers.IO){
                            try{
                                var zero=0
                                audio.record{data,level->
                                    samples.tryEmit(data)
                                    peak=level
                                    zero=if(level<12)zero+1 else 0
                                    if(zero==30)message="麦克风持续静音，请检查系统麦克风开关"
                                    if(level>50&&message.startsWith("麦克风持续"))message=""
                                }
                            }catch(e:Exception){
                                android.util.Log.e("Suibai","mic",e)
                                withContext(Dispatchers.Main){stop("麦克风异常")}
                            }
                        }
                        track=scope.launch{
                            session.state.map{it.pos to it.voice}.distinctUntilChanged().collect{(p,v)->
                                log.put(JSONArray().put(audio.frames/16L).put(p).put(v))
                            }
                        }
                        session.start()
                        monitor=scope.launch{
                            var last=-1L
                            var stalled=0
                            while(!stopped){
                                delay(1000)
                                stalled=if(elapsed==last)stalled+1 else 0
                                last=elapsed
                                if(stalled>=5)stop("相机未输出画面，请重试")
                            }
                        }
                    }
                    is VideoRecordEvent.Status->{
                        if(duration>0 && elapsed==0L)origin[0]=nowUs()-duration
                        elapsed=duration/1000
                    }
                    is VideoRecordEvent.Finalize->{
                        if(!stopped)stop("拍摄中断")
                        active=null
                        track?.cancel()
                        monitor?.cancel()
                        message="正在保存…"
                        scope.launch{
                            worker?.join()
                            val result=withContext(Dispatchers.IO){
                                runCatching{
                                    val output=File(dir,"part.mp4")
                                    val savedMs=combine(video,audio,origin[0],output)
                                    for(i in 0 until log.length()){
                                        val mark=log.getJSONArray(i)
                                        val leadMs=((audio.origin-origin[0])/1000).coerceIn(0L,500L)
                                        mark.put(0,minOf(savedMs,mark.getLong(0)+leadMs))
                                    }
                                    val status=when{
                                        failure.isNotEmpty()->failure
                                        event.hasError()->"录制中断"
                                        audio.maxPeak<330->"音量极低，请回放"
                                        else->"已保存"
                                    }
                                    meta.put("ms",savedMs).put("peak",audio.maxPeak).put("status",status)
                                    val tmp=File(dir,"info.tmp")
                                    tmp.writeText(meta.toString())
                                    check(output.renameTo(File(dir,"take.mp4")))
                                    check(tmp.renameTo(info))
                                    video.delete()
                                    audio.file.delete()
                                    if(status=="已保存")"已保存到素材库" else status+" · 已保留片段"
                                }.getOrElse{
                                    android.util.Log.e("Suibai","save",it)
                                    if(failure.isEmpty())"未能保存完整视频，请检查相机、麦克风与空间" else failure+" · 请检查素材库"
                                }
                            }
                            peak=0
                            message=result
                            session.seek(0)
                            cameraRevision++
                            busy=false
                            if(disposed)scope.cancel()
                        }
                    }
                }
            }
        }catch(e:Exception){busy=false;message="无法开始录制，请检查相机和空间"}
    }
}



package dev.suibai.probe

import android.content.Context
import android.media.*
import android.os.Build
import android.os.SystemClock
import com.k2fsa.sherpa.onnx.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.abs

internal data class Reading(val voice:Boolean,val speed:Int,val pos:Int=0,val playing:Boolean=false,
    val status:String="准备就绪",val peak:Int=0,val warning:Boolean=false,val count:Int=0)

internal fun nextPhrase(s:String,start:Int):Int{
    var p=start
    while(p<s.length && s[p++] !in "，。！？；,.!?;\n") Unit
    while(p<s.length && s[p].isWhitespace())p++
    return p
}
internal fun phrase(s:String,start:Int):Int{
    var p=start.coerceIn(0,s.length)
    while(p>0 && s[p-1] !in "，。！？；,.!?;\n")p--
    return p
}

internal suspend fun capture(voice:Boolean, block:suspend (FloatArray,Int)->Boolean){
    val source=if(voice)MediaRecorder.AudioSource.VOICE_RECOGNITION else MediaRecorder.AudioSource.MIC
    val mic=AudioRecord(source,16000,16,2,maxOf(64000,AudioRecord.getMinBufferSize(16000,16,2)))
    try{
        mic.startRecording()
        val b=ShortArray(1600)
        while(currentCoroutineContext().isActive){
            val n=mic.read(b,0,b.size)
            check(n>0)
            if(Build.VERSION.SDK_INT>=29)check(mic.activeRecordingConfiguration?.isClientSilenced!=true)
            var peak=0
            val samples=FloatArray(n){i->peak=maxOf(peak,abs(b[i].toInt()));b[i]/32768f}
            if(!block(samples,peak))break
        }
    }finally{mic.release()}
}

internal class Session(ctx:Context,val script:String,val canFollow:Boolean,val floating:Boolean,rate:Int,private val shared:SharedFlow<FloatArray>?=null){
    private val app=ctx.applicationContext
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private var job:Job?=null
    private val mutable=MutableStateFlow(Reading(canFollow,rate,status=if(canFollow&&floating)"先录像，再点开始跟读" else "准备就绪"))
    val state=mutable.asStateFlow()
    private val gate=Mutex()
    @Volatile private var generation=0
    private val fallback=floating||shared!=null
    private var recognizer:OnlineRecognizer?=null
    private val align by lazy { Align(script) }
    private val sound by lazy { Phonetic(align) }
    private fun engine():OnlineRecognizer {
        recognizer?.let{return it}
        return createRecognizer(app).also{recognizer=it}
    }
    suspend fun prepare()=withContext(Dispatchers.Default){
        gate.withLock{
            currentCoroutineContext().ensureActive()
            engine()
            align
            Unit
        }
    }
    fun pause(){
        job?.cancel();job=null
        mutable.update{it.copy(playing=false,status="已暂停 · 点文稿定位",count=0,peak=0,warning=false)}
    }
    fun seek(n:Int){
        generation++
        val pos=n.coerceIn(0,script.length)
        if(pos==script.length)pause()
        mutable.update{it.copy(pos=pos,status=if(pos==script.length)"已读完" else it.status)}
    }
    fun skip(forward:Boolean){
        var p=state.value.pos
        if(forward)seek(nextPhrase(script,p)) else {
            p=phrase(script,p)
            while(p>0&&script[p-1].isWhitespace())p--
            seek(phrase(script,p-1))
        }
    }
    fun speed(delta:Int){ mutable.update{it.copy(speed=(it.speed+delta).coerceIn(60,600))} }
    fun switch(){
        if(!canFollow){mutable.update{it.copy(status="请从首页打开悬浮跟读")};return}
        val resume=state.value.playing
        pause();mutable.update{it.copy(voice=!it.voice,status="已切换 · 点继续")}
        if(resume)start()
    }
    fun start(seconds:Int=0){
        job?.cancel()
        mutable.update{it.copy(playing=true,warning=false,pos=if(it.pos==script.length)0 else it.pos)}
        job=scope.launch{
            for(n in seconds downTo 1){mutable.update{it.copy(count=n,status="还有 "+n+" 秒")};delay(1000)}
            mutable.update{it.copy(count=0,status=if(it.voice)"正在准备离线识别…" else "匀速滚动中")}
            if(state.value.voice){
                try{
                    withContext(Dispatchers.Default){gate.withLock{listen()}}
                    seek(script.length);return@launch
                }catch(e:CancellationException){throw e}
                catch(e:Exception){
                    ensureActive()
                    mutable.update{it.copy(playing=fallback,voice=!fallback,warning=true,peak=0,
                        status=if(fallback)"跟读不可用，已转匀速" else "识别不可用，请检查麦克风")}
                    if(!fallback)return@launch
                }
            }
            var last=SystemClock.elapsedRealtime()
            var fraction=0.0
            while(isActive){
                delay(66)
                val now=SystemClock.elapsedRealtime()
                val r=state.value
                fraction+=(now-last)*r.speed/60000.0;last=now
                if(fraction>=1){seek(r.pos+fraction.toInt());fraction%=1}
            }
        }
    }
    private suspend fun listen(){
        val model=engine()
        currentCoroutineContext().ensureActive()
        val stream=model.createStream("")
        try{
            var prev=""
            var quiet=0
            var silent=0
            var epoch=generation
            suspend fun process(x:FloatArray,peak:Int):Boolean {
                if(epoch!=generation){model.reset(stream);prev="";epoch=generation}
                silent=if(peak<12)silent+1 else 0
                if(floating && silent>=50)error("输入持续静音")
                quiet=if(peak<50)quiet+1 else 0
                if(quiet<=14)stream.acceptWaveform(x,16000)
                while(model.isReady(stream))model.decode(stream)
                val heard=model.getResult(stream).text.filter{it.isLetterOrDigit()}.lowercase()
                val p=state.value.pos
                var next=p
                if(heard!=prev){
                    next=align.locate(heard,p)
                    if(next==p&&Build.VERSION.SDK_INT>=29)
                        next=runCatching{sound.locate(Align.normalized(heard),p)}.getOrDefault(p)
                    prev=heard
                }
                if(heard.length>160||quiet==14){model.reset(stream);prev=""}
                // StateFlow is thread safe. Do not wait for the camera UI to render between audio chunks.
                currentCoroutineContext().ensureActive()
                mutable.update{it.copy(pos=if(it.pos==p && epoch==generation)next else it.pos,peak=peak,warning=quiet>25,
                    status=if(quiet>25)"等待声音 · 请检查收音" else "正在聆听")}
                return state.value.pos<script.length
            }
            if(shared==null)capture(floating,::process)
            else shared.takeWhile{samples->process(samples,(samples.maxOf{abs(it)}*32768).toInt())}.collect()
        }finally{stream.release()}
    }
    fun close(){
        scope.cancel()
        CoroutineScope(Dispatchers.IO).launch{gate.withLock{recognizer?.release();recognizer=null}}
    }
}

internal fun createRecognizer(app:Context):OnlineRecognizer{
        val config=OnlineRecognizerConfig()
        val model=OnlineModelConfig()
        model.transducer=OnlineTransducerModelConfig().apply{
            encoder="encoder.onnx";decoder="decoder.onnx";joiner="joiner.onnx"
        }
        model.tokens="tokens.txt";model.numThreads=2;model.modelType="zipformer"
        config.modelConfig=model
        return OnlineRecognizer(app.assets,config)
}

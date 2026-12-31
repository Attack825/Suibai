package dev.suibai.probe

import android.media.*
import android.os.SystemClock
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.*

/** One microphone. Feed the AAC encoder on the recording worker and never wait for ASR. */
internal fun interface PcmInput {
    suspend fun pump(consume:(FloatArray,Int)->Boolean)
}
internal class MicTrack(val file:File,private val input:PcmInput){
    var maxPeak=0
        private set
    @Volatile var origin=0L
    @Volatile var live=false
    @Volatile var frames=0L
    suspend fun record(onBlock:(FloatArray,Int)->Unit) {
        val format=MediaFormat.createAudioFormat("audio/mp4a-latm",16000,1).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE,MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE,64000)
        }
        val codec=MediaCodec.createEncoderByType("audio/mp4a-latm")
        var mux:MediaMuxer?=null
        var index=-1
        val info=MediaCodec.BufferInfo()
        fun drain(wait:Boolean){
            val deadline=SystemClock.elapsedRealtime()+3000
            do {
                val i=codec.dequeueOutputBuffer(info,if(wait)10000L else 0L)
                if(i==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){
                    val writer=MediaMuxer(file.path,0)
                    mux=writer
                    index=writer.addTrack(codec.outputFormat)
                    writer.start()
                }else if(i>=0){
                    if(info.size>0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG==0)
                        mux!!.writeSampleData(index,codec.getOutputBuffer(i)!!,info)
                    codec.releaseOutputBuffer(i,false)
                    if(info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM!=0)return
                }else if(!wait)return
                check(SystemClock.elapsedRealtime()<deadline)
            }while(true)
        }
        fun queue(data:FloatArray?){
            var p=0
            val deadline=SystemClock.elapsedRealtime()+2000
            do{
                drain(false)
                check(SystemClock.elapsedRealtime()<deadline)
                val i=codec.dequeueInputBuffer(10000)
                if(i<0)continue
                val b=codec.getInputBuffer(i)!!.order(ByteOrder.nativeOrder())
                b.clear()
                val time=frames*1000000/16000
                if(data==null){
                    codec.queueInputBuffer(i,0,0,time,MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    drain(true)
                    return
                }
                while(p<data.size && b.remaining()>=2)b.putShort((data[p++]*32768).toInt().toShort())
                frames+=b.position()/2
                codec.queueInputBuffer(i,0,b.position(),time,0)
            }while(data==null||p<data.size)
        }
        try{
            codec.configure(format,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            try{
                input.pump{data,peak->
                    if(!live)return@pump false
                    if(origin==0L)origin=SystemClock.elapsedRealtimeNanos()/1000-data.size*1000000L/16000
                    maxPeak=maxOf(maxPeak,peak)
                    queue(data)
                    onBlock(data,peak)
                    true
                }
            }finally{if(frames>0)queue(null)}
        }finally{
            runCatching{mux?.stop()}
            mux?.release()
            codec.release()
        }
    }
}

/** Preserve the camera track and rotation. Interleave samples using monotonic recording times. */
internal fun combine(video:File,mic:MicTrack,startUs:Long,out:File):Long{
    val v=MediaExtractor()
    val a=MediaExtractor()
    var writer:MediaMuxer?=null
    try{
        v.setDataSource(video.path)
        a.setDataSource(mic.file.path)
        val vf=v.getTrackFormat(0)
        val af=a.getTrackFormat(0)
        v.selectTrack(0)
        a.selectTrack(0)
        check(v.sampleTime>=0&&a.sampleTime>=0)
        val mux=MediaMuxer(out.path,0)
        writer=mux
        if(vf.containsKey(MediaFormat.KEY_ROTATION))mux.setOrientationHint(vf.getInteger(MediaFormat.KEY_ROTATION))
        val vi=mux.addTrack(vf)
        val ai=mux.addTrack(af)
        val delta=(mic.origin-startUs).coerceIn(-500000,500000)
        // Do not discard early speech while waiting for the first camera key frame.
        val offset=maxOf(0L,delta)
        val head=maxOf(0L,-delta)
        val audioUs=mic.frames*1000000L/16000+offset
        val cameraUs=vf.getLong(MediaFormat.KEY_DURATION)
        check(audioUs>0 && cameraUs>0)
        // Some virtual or overloaded cameras timestamp only delivered frames.
        // Keep AAC in real time. Reconcile a diverging video clock with the continuous PCM clock.
        val drift=kotlin.math.abs(cameraUs+head-audioUs)
        val scale=if(drift>80000 && audioUs>head)(audioUs-head).toDouble()/cameraUs else 1.0
        val vStart=v.sampleTime
        val aStart=a.sampleTime-offset
        val buf=ByteBuffer.allocateDirect(maxOf(4194304,if(vf.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE))vf.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) else 0))
        val info=MediaCodec.BufferInfo()
        mux.start()
        var audio=false
        while(v.sampleTime>=0||a.sampleTime>=0){
            val frameUs=if(v.sampleTime==vStart)0L else head+((v.sampleTime-vStart)*scale).toLong()
            val videoNext=v.sampleTime>=0&&(a.sampleTime<0||frameUs<=a.sampleTime-aStart)
            val src=if(videoNext)v else a
            val pts=if(videoNext)frameUs else a.sampleTime-aStart
            if(pts>=0){
                buf.clear()
                val bytes=src.readSampleData(buf,0)
                check(bytes>=0)
                info.set(0,bytes,pts,src.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC)
                mux.writeSampleData(if(videoNext)vi else ai,buf,info)
                if(!videoNext)audio=true
            }
            src.advance()
        }
        mux.stop()
        check(audio)
        return audioUs/1000
    }finally{v.release();a.release();writer?.release()}
}


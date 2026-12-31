package dev.suibai.probe

import android.content.Context
import android.net.Uri
import java.io.File
import java.util.Locale
import kotlinx.coroutines.*

internal data class Caption(val text:String,val start:Long,val end:Long,val enabled:Boolean=true,val review:Boolean=false)
internal fun stamp(ms:Long)=String.format(Locale.ROOT,"%02d:%02d:%02d,%03d",ms/3600000,ms/60000%60,ms/1000%60,ms%1000)
internal fun srt(lines:List<Caption>,limit:Long):String{
    var last=0L
    val out=lines.filter{it.enabled}.sortedBy{it.start}
    require(out.isNotEmpty()){"请先选中要导出的字幕"}
    return out.mapIndexed{i,c->
        require(c.start>=last&&c.end>c.start&&c.end<=limit){"第 "+(i+1)+" 条时间重叠或越界，请校正"}
        last=c.end
        (i+1).toString()+"\r\n"+stamp(c.start)+" --> "+stamp(c.end)+"\r\n"+c.text+"\r\n\r\n"
    }.joinToString("")
}

// Match original phrases in speech order. Text from the recognizer is never exported.
internal fun matchScript(body:String,heard:String,times:List<Long>,limit:Long):List<Caption>{
    val parts=mutableListOf<String>()
    var start=0
    while(start<body.length){
        var end=nextPhrase(body,start)
        if(end-start>28)end=start+24
        if(end<body.length&&body[end-1].isHighSurrogate())end++
        val t=body.substring(start,end).trim()
        if(t.any{it.isLetterOrDigit()})parts.add(t)
        else if(parts.isNotEmpty())parts[parts.lastIndex]+=t
        start=end
    }
    val keys=parts.map{Align.normalized(it)}
    val index=mutableMapOf<String,MutableList<Int>>()
    keys.forEachIndexed{i,k->
        k.windowed(2).distinct().forEach{index.getOrPut(it){mutableListOf()}.add(i)}
    }
    val found=mutableSetOf<Int>()
    val result=mutableListOf<Caption>()
    var i=0
    var expected=0
    while(i<heard.length){
        var best=-1
        var score=Int.MIN_VALUE
        var length=0
        var weak=false
        val candidates=mutableSetOf(expected,expected-1)
        for(j in i until minOf(i+4,heard.length-1)){
            index[heard.substring(j,j+2)]?.take(40)?.let{candidates.addAll(it)}
        }
        for(k in candidates){
            val key=keys.getOrNull(k)?:continue
            for(n in key.length-1..key.length+1){
                if(n<1||i+n>heard.length)continue
                val clip=heard.substring(i,i+n)
                val exact=clip==key
                if(!exact&&(key.length<5||!Align.near(key,clip)))continue
                if(key.length<3&&k!=expected)continue
                val value=key.length*5+(if(exact)10 else 0)-minOf(15,kotlin.math.abs(k-expected)*3)
                if(value>score){score=value;best=k;length=n;weak=!exact}
            }
        }
        if(best<0){i++;continue}
        val a=times[i].coerceAtLeast(0)
        val b=minOf(limit,times[i+length-1]+420,times.getOrNull(i+length)?:limit)
        if(b>a){
            if(best>expected)for(k in expected until best)if(found.add(k))
                result.add(Caption(parts[k],result.lastOrNull()?.end?:0,a,false,true))
            result.add(Caption(parts[best],a,b,true,weak||best!=expected))
            found.add(best)
            expected=best+1
        }
        i+=length
    }
    val tail=result.lastOrNull()?.end?:0
    parts.forEachIndexed{k,t->if(k !in found)result.add(Caption(t,tail,limit,false,true))}
    return result
}

internal suspend fun analyze(ctx:Context,video:File,body:String,limit:Long,progress:(Int)->Unit):List<Caption>{
    val job=currentCoroutineContext()
    val model=createRecognizer(ctx)
    val text=StringBuilder()
    val times=mutableListOf<Long>()
    try{
        var stream=model.createStream("")
        var origin=-1L
        var silence=0
        fun drain(){
            while(model.isReady(stream)){job.ensureActive();model.decode(stream)}
        }
        fun finish(){
            if(origin<0)return
            stream.acceptWaveform(FloatArray(9600),16000)
            stream.inputFinished()
            drain()
            val r=model.getResult(stream)
            for(i in 0 until minOf(r.tokens.size,r.timestamps.size)){
                val chars=Align.normalized(r.tokens[i])
                val time=origin+(r.timestamps[i]*1000).toLong()
                for(c in chars){
                    times.add(maxOf(time,times.lastOrNull()?:0L))
                    text.append(c)
                }
            }
        }
        try{
            SoundCheck(ctx).decode(Uri.fromFile(video)){samples,ms->
                job.ensureActive()
                progress((ms*100/limit.coerceAtLeast(1)).coerceIn(0,99).toInt())
                val quiet=samples.none{kotlin.math.abs(it)>.003f}
                if(origin<0&&!quiet)origin=ms
                if(origin>=0){
                    stream.acceptWaveform(samples,16000)
                    drain()
                    silence=if(quiet)silence+samples.size else 0
                    if(silence>16000||ms-origin>90000){
                        finish()
                        val next=model.createStream("")
                        stream.release()
                        stream=next
                        origin=-1L
                        silence=0
                    }
                }
            }
            finish()
        }finally{stream.release()}
    }finally{model.release()}
    job.ensureActive()
    require(times.isNotEmpty()){"未识别到语音，请检查素材收音"}
    return matchScript(body,text.toString(),times,limit)
}

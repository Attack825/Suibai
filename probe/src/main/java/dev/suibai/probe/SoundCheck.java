package dev.suibai.probe;
import android.app.*;
import android.content.*;
import android.media.*;
import android.net.Uri;
import android.os.*;

import java.nio.*;
import java.util.Locale;

final class SoundCheck {
 private final Context h;
 volatile boolean cancel;
 SoundCheck(Context c){h=c;}
  static String db(double value){return String.format(Locale.ROOT,"%.1f",20*Math.log10(Math.max(1,value)/32768));}
 interface Consumer { void chunk(float[] data,long ms); }
 String decode(Uri uri)throws Exception{return decode(uri,null);}
 String decode(Uri uri,Consumer sink)throws Exception{
  MediaExtractor ex=new MediaExtractor();MediaCodec codec=null;
  try{
   ex.setDataSource(h,uri,null);MediaFormat fmt=null;
   for(int i=0;i<ex.getTrackCount();i++){
    MediaFormat f=ex.getTrackFormat(i);
    if(f.getString(MediaFormat.KEY_MIME).startsWith("audio/")){ex.selectTrack(i);fmt=f;break;}
   }
   if(fmt==null)return "未找到音轨。请检查相机录音设置。";
   codec=MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME));
   codec.configure(fmt,null,null,0);codec.start();
   MediaCodec.BufferInfo b=new MediaCodec.BufferInfo();boolean eof=false;
   int hz=fmt.getInteger("sample-rate")*fmt.getInteger("channel-count"),enc=2,peak=0,block=0;
   double power=0,quiet=0,longest=0,duration=0;long last=SystemClock.elapsedRealtime();
   while(!cancel){
    if(SystemClock.elapsedRealtime()-last>15000)throw new Exception();
    int in=eof?-1:codec.dequeueInputBuffer(3000);
    if(in>=0){
     ByteBuffer input=codec.getInputBuffer(in);input.clear();int n=ex.readSampleData(input,0);
     eof=n<0;codec.queueInputBuffer(in,0,Math.max(0,n),eof?0:ex.getSampleTime(),eof?4:0);
     if(!eof)ex.advance();
    }
    int out=codec.dequeueOutputBuffer(b,5000);
    if(out==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){
     MediaFormat f=codec.getOutputFormat();hz=f.getInteger("sample-rate")*f.getInteger("channel-count");
     if(f.containsKey("pcm-encoding"))enc=f.getInteger("pcm-encoding");
     if(enc!=2&&enc!=4)throw new Exception();
    }
    if(out<0)continue;
    last=SystemClock.elapsedRealtime();
    if(b.size>0){
     ByteBuffer pcm=codec.getOutputBuffer(out).order(ByteOrder.LITTLE_ENDIAN);
     pcm.position(b.offset);pcm.limit(b.offset+b.size);
     if(sink!=null){
      if(hz!=16000||fmt.getInteger("channel-count")!=1)throw new IllegalArgumentException("仅支持内置相机的单声道音轨");
      float[] samples=new float[pcm.remaining()/(enc==4?4:2)];
      for(int j=0;j<samples.length;j++)samples[j]=enc==4?pcm.getFloat():pcm.getShort()/32768f;
      sink.chunk(samples,b.presentationTimeUs/1000);
      pcm.position(b.offset);last=SystemClock.elapsedRealtime();
     }
     while(pcm.remaining()>=(enc==4?4:2)){
      int value=Math.abs(enc==4?(int)(pcm.getFloat()*32768):pcm.getShort());
      peak=Math.max(peak,value);power+=(double)value*value;
      if(++block>=hz/10){
       duration+=.1;quiet=power/block<10800?quiet+.1:0;longest=Math.max(longest,quiet);block=0;power=0;
      }
     }
    }
    codec.releaseOutputBuffer(out,false);if((b.flags&4)!=0)break;
   }
   if(duration==0)return "音轨过短，无法判断。";
   return (peak<330?"音量极低，请回放确认":longest>=2.99?"有长时间低音量片段":"检测到声音，请回放确认清晰度")+
    String.format(Locale.CHINA,"\n\n首条音轨 %.1f 秒\n峰值 %s dBFS\n最长低音量 %.1f 秒\n\n按每 0.1 秒平均能量低于 −50 dBFS 统计，停顿也会计入。",duration,db(peak),longest);
  }finally{if(codec!=null)codec.release();ex.release();}
 }
}


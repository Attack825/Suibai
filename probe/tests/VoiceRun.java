package dev.suibai.probe;
import android.app.*;
import android.content.*;
import android.os.*;
import java.io.*;
import kotlin.Unit;
import kotlin.coroutines.Continuation;
import kotlin.jvm.functions.Function2;

// Runs in instrumentation only. The installed application never reads this asset.
public class VoiceRun extends Instrumentation {
 public static class FixtureApp extends Application implements PcmInput {
  public Object pump(Function2<? super float[],? super Integer,Boolean> consume,Continuation<? super Unit> done){
   try(InputStream in=test.getAssets().open("test.pcm")){
    long start=SystemClock.elapsedRealtime();
    byte[] bytes=new byte[3200];
    for(int count=0;count<1200;count++){
     int n=in.read(bytes);
     int peak=0;
     float[] samples=new float[1600];
     for(int i=0;i<n/2;i++){
      short v=(short)((bytes[2*i]&255)|(bytes[2*i+1]<<8));
      peak=Math.max(peak,Math.abs((int)v));
      samples[i]=v/32768f;
     }
     long delay=start+(count+1)*100-SystemClock.elapsedRealtime();
     if(delay>0)SystemClock.sleep(delay);
     if(!consume.invoke(samples,peak))break;
    }
    return Unit.INSTANCE;
   }catch(IOException e){throw new RuntimeException(e);}
  }
 }
 static Context test;
 @Override public Application newApplication(ClassLoader cl,String name,Context base)throws InstantiationException,IllegalAccessException,ClassNotFoundException{
  return super.newApplication(getClass().getClassLoader(),FixtureApp.class.getName(),base);
 }
 public void onCreate(Bundle b){super.onCreate(b);test=getContext();start();}
 public void onStart(){
  Context c=getTargetContext();
  startActivitySync(new Intent().setClassName(c,"dev.suibai.probe.Main").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
 }
}

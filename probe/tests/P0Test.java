package dev.suibai.probe;
import android.app.*;
import android.os.*;
import com.k2fsa.sherpa.onnx.*;
public class P0Test extends Instrumentation {
 public void onCreate(Bundle b){super.onCreate(b);start();}
 public void onStart(){
  Bundle out=new Bundle();
  try{
   android.content.Context host=getTargetContext();
   startActivitySync(new android.content.Intent().setClassName(host,"dev.suibai.probe.Main").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
   android.content.SharedPreferences prefs=host.getSharedPreferences("suibai",0);
   int migrated=0;
   java.io.File target=host.getDatabasePath("suibai-v11.db");
   for(int attempt=0;attempt<150&&(!target.exists()||!new java.io.File(host.getFilesDir(),"datastore/preferences_v11.preferences_pb").exists());attempt++)Thread.sleep(100);
   try(android.database.sqlite.SQLiteDatabase old=android.database.sqlite.SQLiteDatabase.openDatabase(host.getDatabasePath("scripts.db").getPath(),null,1);
       android.database.sqlite.SQLiteDatabase current=android.database.sqlite.SQLiteDatabase.openDatabase(target.getPath(),null,1)){
     for(String key:prefs.getString("ids","first").split(",")){
      try(android.database.Cursor src=old.rawQuery("SELECT body FROM scripts WHERE id=?",new String[]{key});
          android.database.Cursor dst=current.rawQuery("SELECT body,title FROM manuscripts WHERE id=?",new String[]{key})){
        if(!dst.moveToNext()||!dst.getString(0).equals(src.moveToNext()?src.getString(0):"")||!dst.getString(1).equals(prefs.getString("name."+key,"我的文稿")))throw new AssertionError("migration");
        migrated++;
      }
     }
   }   out.putInt("migrated",migrated);
   Phonetic phon=new Phonetic(new Align("今天我们一起拍视频"));
   int homophone=phon.locate("今天我们一起拍视贫",0);
   if(homophone!=9)throw new AssertionError("phonetic "+homophone);
   out.putInt("homophone",homophone);
   for(String name:new String[]{"voice","quiet","none"}){
    java.io.File f=new java.io.File(host.getCacheDir(),name+".mp4");
    try(java.io.InputStream src=getContext().getAssets().open(name+".mp4");java.io.FileOutputStream dest=new java.io.FileOutputStream(f)){
     byte[] buf=new byte[32768];int len;while((len=src.read(buf))>0)dest.write(buf,0,len);
    }
    String result=new SoundCheck(host).decode(android.net.Uri.fromFile(f));
    out.putString(name,result);
    if(!result.startsWith(name.equals("voice")?"检测到声音":name.equals("quiet")?"音量极低":"未找到音轨"))throw new AssertionError(name);
   }
   String script="今天，我们来聊聊怎么拍好一条口播视频。先把手机放到和眼睛一样高的位置，再让镜头靠近窗户。自然光落在脸上，画面就会柔和很多。";
   Align a=new Align(script);int pos=0;
   OnlineTransducerModelConfig t=new OnlineTransducerModelConfig();
   t.setEncoder("encoder.onnx");t.setDecoder("decoder.onnx");t.setJoiner("joiner.onnx");
   OnlineModelConfig m=new OnlineModelConfig();m.setTransducer(t);m.setTokens("tokens.txt");m.setNumThreads(2);m.setModelType("zipformer");
   OnlineRecognizerConfig c=new OnlineRecognizerConfig();c.setModelConfig(m);
   OnlineRecognizer r=new OnlineRecognizer(getTargetContext().getAssets(),c);OnlineStream stream=r.createStream("");
   java.io.InputStream in=getContext().getAssets().open("test.pcm");byte[] b=new byte[3200];String prev="";int n;
   while((n=in.read(b))>0){
    float[] x=new float[n/2];for(int i=0;i<x.length;i++)x[i]=(short)((b[2*i]&255)|(b[2*i+1]<<8))/32768f;
    stream.acceptWaveform(x,16000);while(r.isReady(stream))r.decode(stream);
    String heard=r.getResult(stream).getText().replaceAll("[^\\p{L}\\p{N}]","").toLowerCase(java.util.Locale.ROOT);
    if(!prev.equals(heard)){pos=a.locate(heard,pos);prev=heard;}
   }
   out.putString("recognized",prev);out.putInt("position",pos);
   stream.release();r.release();finish(pos>=35?-1:0,out);
  }catch(Throwable e){out.putString("error",e.toString());finish(0,out);}
 }
}




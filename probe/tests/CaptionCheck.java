package dev.suibai.probe;
import java.util.*;
public final class CaptionCheck {
 static List<Caption> run(String body,String spoken){
   List<Long> times=new ArrayList<>();
   for(int i=0;i<spoken.length();i++)times.add(i*300L);
   return CaptionsKt.matchScript(body,spoken,times,60000L);
 }
 static void check(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] args){
   String script="今天，介绍 Suibai 2026。我们已经出发！";
   List<Caption> rows=run(script,"今天介绍suibai二零二六");
   String text=CaptionsKt.srt(rows,60000L);
   check(text.contains("介绍 Suibai 2026。"));
   check(!text.contains("已经出发")&&rows.get(2).getReview());
   check(text.startsWith("1\r\n00:00:00,000 --> 00:00:00,600\r\n今天，"));
   check(run("我们已经出发。","我们已经出发我们已经出发").size()==2);
   check(run("我们已经出发。","我们已经触发").get(0).getReview());
   check(CaptionsKt.stamp(3600001L).equals("01:00:00,001"));
   try{CaptionsKt.srt(Arrays.asList(rows.get(0),rows.get(0)),60000L);throw new AssertionError();}catch(IllegalArgumentException ok){}
   try{CaptionsKt.srt(rows,10L);throw new AssertionError();}catch(IllegalArgumentException ok){}
   System.out.println("8 caption checks passed");
 }
}

package dev.suibai.probe;
import android.icu.text.Transliterator;
import java.util.*;
final class Phonetic {
 private Transliterator han;
 private final Map<Character,String> cache=new HashMap<>();
 final Align exact;
 String[] keys;
 Phonetic(Align a){exact=a;}
 String key(char c){
  if(c<0x3400||c>0x9fff)return String.valueOf(c);
  String k=cache.get(c);
  if(k==null){
   if(han==null)han=Transliterator.getInstance("Han-Latin; NFD; [:Nonspacing Mark:] Remove; NFC");
   k=han.transliterate(String.valueOf(c));cache.put(c,k);
  }
  return k;
 }
 int locate(String heard,int p){
  if(heard.length()<6||android.os.Build.VERSION.SDK_INT<29)return p;
  int at=Arrays.binarySearch(exact.offsets,0,exact.text.length()+1,p);
  if(at<0)at=-at-1;
  int best=p,min=999;String t=heard.substring(heard.length()-6);
  for(int j=Math.max(6,at-40);j<=Math.min(exact.text.length(),at+80);j++){
   int miss=0;
   for(int k=5;k>=0;k--){
    char a=exact.text.charAt(j-6+k),b=t.charAt(k);
    if(a!=b&&(++miss>2||!key(a).equals(key(b)))){miss=9;break;}
   }
   int score=miss*15+Math.abs(j-at);
   if(miss<=2&&score<min){min=score;best=exact.offsets[j];}
  }
  return best;
 }
}

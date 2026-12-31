package dev.suibai.probe;
import java.util.Arrays;
final class Align {
 final String text;
 private final java.util.HashMap<String,Integer> anchors=new java.util.HashMap<>();
 static char norm(char c){
  int d=Character.digit(c,10);
  return d>=0?"零一二三四五六七八九".charAt(d):c=='〇'?'零':Character.toLowerCase(c);
 }
 static String normalized(String s){
  StringBuilder b=new StringBuilder();
  for(int i=Math.max(0,s.length()-32);i<s.length();i++)if(Character.isLetterOrDigit(s.charAt(i)))b.append(norm(s.charAt(i)));
  return b.toString().replace("诶爱","ai");
 }
 final int[] offsets;
 Align(String s){
  StringBuilder b=new StringBuilder();offsets=new int[s.length()+1];
  for(int i=0;i<s.length();i++){
   char c=s.charAt(i);
   if(Character.isLetterOrDigit(c)){offsets[b.length()]=i;b.append(norm(c));}
  }
  text=b.toString();offsets[text.length()]=s.length();
  if(text.length()>400)for(int i=0;i+7<=text.length();i++){
   String key=text.substring(i,i+7);anchors.put(key,anchors.containsKey(key)?-1:i);
  }
 }
 // Input is the normalized cumulative recognizer hypothesis.
 int locate(String heard,int pos){
  heard=normalized(heard);
  int at=Arrays.binarySearch(offsets,0,text.length()+1,pos);
  if(at<0)at=-at-1;
  int n=heard.length(),best=pos,score=0;
  for(int len=Math.min(n,16);len>=2;len--){
   String part=heard.substring(n-len);
   int start=Math.max(0,at-160),limit=Math.min(text.length(),at+200);
   if(len==7&&text.length()>400){
    Integer index=anchors.get(part);
    if(index!=null&&index>=0&&score<70)return offsets[index+7];
   }
   for(int i=start;i+len<=limit;i++){
    int dist=Math.abs(i+len-at);
    if(len<5&&(i>at||i+len<=at||dist>len))continue;
    if(dist>90 && len<7 || i+len<at && len<6)continue;
    int value=len*10-Math.min(35,dist);
    if(value>score&&text.startsWith(part,i)){score=value;best=offsets[i+len];}
   }
  }
  if(score>=48||n<7)return best;
  // One ASR insertion, omission or substitution within the last seven characters.
  String tail=heard.substring(n-7);
  for(int j=Math.max(6,at-90);j<=Math.min(text.length(),at+120);j++){
   if(text.charAt(j-1)!=tail.charAt(6))continue;
   for(int k=6;k<=8&&k<=j;k++){
    int value=55-Math.min(32,Math.abs(j-at));
    if(Math.abs(j-at)<=55&&value>score&&near(text.substring(j-k,j),tail)){score=value;best=offsets[j];}
   }
  }
  return best;
 }
 static boolean near(String a,String b){
  int i=0,j=0,errors=0;
  while(i<a.length()&&j<b.length()){
   if(a.charAt(i)==b.charAt(j)){i++;j++;continue;}
   if(++errors>1)return false;
   if(a.length()>=b.length())i++;
   if(b.length()>=a.length())j++;
  }
  return errors+a.length()-i+b.length()-j<=1;
 }
}

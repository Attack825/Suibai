package dev.suibai.probe;
public class AlignTest {
 static void check(String s,int p,String heard,int want){
  int got=new Align(s).locate(heard,p);
  if(got!=want)throw new AssertionError(heard+" "+got+" expected "+want);
 }
 public static void main(String[] args){
  String s="今天我们一起出发。接下来看看风景。最后记得带上相机！";
  int m=s.indexOf("接"),e=s.indexOf("最后");
  check(s,0,"今天",2);
  check(s,2,"今天我们一起出发",m);
  check(s,m,"等一下我喝口水",m);
  check(s,0,"最后记得带上相机",s.length());
  check(s,e,"今天我们一起出发",m);
  check(s,m,"接下来瞧看风景",e);
  check(s,m,"接下来再看看风景",e);
  check(s,m,"随便说几句接下来看看风景",e);
  check("Hello, World!",0,"hello",7);
  check("今天出发吧。今天出发吧。",6,"今天出发吧",6);
  check("2026年，AI技术",0,"二零二六年诶爱",8);
  String longText=new String(new char[12000]).replace((char)0,'文')+"我们已经到达终点。";
  check(longText,0,"已经到达终点",0);
  check(longText,0,"们已经到达终点",longText.length());
  System.out.println("13 checks passed");
 }
}

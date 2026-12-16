package com.olgun.netses;
import java.util.Random;
public final class SpeechCleanerTest {
 public static void main(String[] args){
  SpeechCleaner c=new SpeechCleaner();double[] r=new double[1024],i=new double[1024];
  Random random=new Random(7);double before=0,after=0,gate=0;
  for(int frame=0;frame<300;frame++){
   for(int k=0;k<=512;k++){double v=.7+.6*random.nextDouble();r[k]=v;i[k]=0;if(k>0&&k<512){r[1024-k]=v;i[1024-k]=0;}}
   double original=r[60];gate=c.filter(r,i,.85,true,true);
   if(frame>250){before+=original*original;after+=r[60]*r[60]*gate*gate;}
  }
  if(after/before>.12)throw new AssertionError("Stationary noise reduction");
  double voice=0,high=0;
  for(int frame=0;frame<30;frame++){
   for(int k=0;k<1024;k++){r[k]=1;i[k]=0;}
   r[32]=r[992]=25;r[64]=r[960]=20;
   gate=c.filter(r,i,.85,true,true);
   if(frame>10){voice+=Math.abs(r[32])*gate;high+=Math.abs(r[220])*gate;}
  }
  if(voice/19<12)throw new AssertionError("Voice peak preservation");
  if(high/19>.3)throw new AssertionError("Hiss suppression");
  SpeechCleaner.MonitorLimiter limiter=new SpeechCleaner.MonitorLimiter();
  short[] in=new short[512],out=new short[512];java.util.Arrays.fill(in,(short)31000);
  for(int frame=0;frame<100;frame++){limiter.apply(in,out,512,5);for(short v:out)if(Math.abs((int)v)>25000)throw new AssertionError("Headphone clipping");}
  System.out.printf("Stationary noise energy ratio %.4f; voice peak %.2f; hiss %.4f; limiter passed%n",after/before,voice/19,high/19);
 }
}

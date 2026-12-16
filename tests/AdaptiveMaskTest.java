package com.olgun.netses;
public final class AdaptiveMaskTest{
 public static void main(String[] args){
  AdaptiveMask m=new AdaptiveMask();double[] r=new double[1024],im=new double[1024];double low=0,voice=0;
  for(int f=0;f<600;f++){
   java.util.Arrays.fill(r,0);java.util.Arrays.fill(im,0);
   r[1]=r[1023]=10; // sustained wind band
   r[30]=r[994]=3; // speech band
   m.apply(r,im,1,.8);
   if(f>550){low+=r[1]/10;voice+=r[30]/3;}
  }
  low/=49;voice/=49;
  if(low>.80||voice<.70)throw new AssertionError("Wind/voice separation "+low+" "+voice);
  java.util.Arrays.fill(r,1);m.apply(r,im,0,.5);for(double v:r)if(v!=1)throw new AssertionError("Zero suppression");
  System.out.printf("Six-band adaptive mask: wind amplitude %.3f, speech amplitude %.3f, bypass passed%n",low,voice);
 }
}

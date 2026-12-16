package com.olgun.netses;

import java.util.Arrays;

/** Local, real-time spectral noise suppression and voice emphasis. */
final class SpeechCleaner {
 static final int SIZE=1024, HALF=512, RATE=48000;
 private final double[] average=new double[HALF+1], noise=new double[HALF+1], gain=new double[HALF+1];
 private boolean initialized;
 SpeechCleaner(){reset();}
 void reset(){initialized=false;Arrays.fill(average,0);Arrays.fill(noise,0);Arrays.fill(gain,1);}
 static double clamp(double x,double lo,double hi){return Math.max(lo,Math.min(hi,x));}
 /** Gentle stationary-noise fallback used only if the local neural model is unavailable. */
 void softFilter(double[] re,double[] im,double amount){
  double strength=clamp(amount,0,1);
  for(int k=0;k<=HALF;k++){
   double p=re[k]*re[k]+im[k]*im[k];
   if(!initialized){noise[k]=Math.max(1e-10,p*.25);gain[k]=1;}
   average[k]=.85*average[k]+.15*p;
   double floor=noise[k];
   double rate=p<floor?.08:(p<floor*3?.025:.0005);
   floor=Math.max(1e-10,floor+rate*(p-floor));noise[k]=floor;
   double snr=Math.max(0,average[k]/floor-1);
   double target=1-strength*.68/(1+snr);
   gain[k]+=(target-gain[k])*(target>gain[k]?.15:.035);
   double g=strength==0?1:gain[k];
   re[k]*=g;im[k]*=g;if(k>0&&k<HALF){re[SIZE-k]*=g;im[SIZE-k]*=g;}
  }
  initialized=true;
 }
 static final class MonitorLimiter {
  private double gain=1,volume=0;
  void reset(){gain=1;volume=0;}
  void apply(short[] in,short[] out,int n,double volumeTarget){
   volumeTarget=clamp(volumeTarget,0,5);
   double next=volume+(volumeTarget-volume)*.22;
   double peak=0;for(int i=0;i<n;i++)peak=Math.max(peak,Math.abs((double)in[i])*Math.max(volume,next));
   double target=Math.min(1,25000/Math.max(1,peak));gain=target<gain?target:Math.min(target,gain+.018);
   for(int i=0;i<n;i++){double v=volume+(next-volume)*(i+1)/n;out[i]=(short)Math.round(clamp(in[i]*v*gain,-25000,25000));}
   volume=next;
  }
 }
}



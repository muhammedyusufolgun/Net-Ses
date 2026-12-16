package com.olgun.netses;

import java.util.Arrays;

/** Local, real-time spectral noise suppression and voice emphasis. */
final class SpeechCleaner {
 static final int SIZE=1024, HALF=512, RATE=48000;
 private final double[] power=new double[HALF+1], average=new double[HALF+1], noise=new double[HALF+1], gain=new double[HALF+1];
 private boolean initialized;
 private double gate=.06;
 private int hangover;
 SpeechCleaner(){reset();}
 void reset(){initialized=false;gate=.06;hangover=0;Arrays.fill(average,0);Arrays.fill(noise,0);Arrays.fill(gain,.08);}
 static double clamp(double x,double lo,double hi){return Math.max(lo,Math.min(hi,x));}
 double filter(double[] re,double[] im,double amount,boolean hum,boolean hiss){
  return filter(re,im,amount,hum,hiss,-1);
 }
 double filter(double[] re,double[] im,double amount,boolean hum,boolean hiss,double neuralVoice){
  boolean neural=neuralVoice>=0;
  double strength=clamp(amount,0,1);
  // Keep supplementary suppression gentle on neural-cleaned speech to avoid double gating.
  double speechConfidence=neural?clamp(neuralVoice,0,1):0;
  for(int k=0;k<=HALF;k++)power[k]=re[k]*re[k]+im[k]*im[k];
  if(!initialized){
   for(int k=0;k<=HALF;k++){
    double adjacent=0;int count=0;
    for(int d=-4;d<=4;d++){int j=k+d;if(d!=0&&j>=0&&j<=HALF){adjacent+=power[j];count++;}}
    noise[k]=Math.max(1e-10,Math.min(power[k]*1.25,adjacent/Math.max(1,count))*.85);
    average[k]=power[k];
   }
   initialized=true;
  }
  int broadband=0;
  for(int k=0;k<=HALF;k++){
   average[k]=.70*average[k]+.30*power[k];
   if(k>=3&&average[k]>noise[k]*4)broadband++;
  }
  boolean broadRise=broadband>HALF*.58;
  double evidence=0,speechPower=0;
  for(int k=0;k<=HALF;k++){
   double a=average[k], floor=noise[k],ratio=a/Math.max(1e-10,floor);
   double rate=a<floor?.18:ratio<2.8?.055:broadRise?.16:.0015;
   floor=Math.max(1e-10,floor+rate*(a-floor));noise[k]=floor;
   double hz=k*(double)RATE/SIZE;
   if(hz>=180&&hz<=5600){speechPower+=a;evidence+=Math.max(0,a-2.4*floor);}
   double snr=Math.max(0,a/Math.max(1e-10,floor)-1.10);
   double minimum=.035+.055*(1-strength);
   double target=Math.max(minimum,snr/(snr+1.4+2.3*strength));
   if(neural)target=Math.max(target,.25+.65*speechConfidence);
   gain[k]+=(target-gain[k])*(target>gain[k]?.60:.32);
   double shape=1;
   if(hz<80)shape=.035;
   else if(hz<160)shape=.035+.965*(hz-80)/80;
   if(hz>7200)shape*=Math.max(.018,Math.exp(-(hz-7200)/(hiss?1300:2100)));
   if(hiss&&hz>4200)shape*=Math.max(.2,1-(hz-4200)/7500);
   if(hum&&hz<180)shape*=.3;
   double v=gain[k]*shape;
   re[k]*=v;im[k]*=v;
   if(k>0&&k<HALF){re[SIZE-k]*=v;im[SIZE-k]*=v;}
  }
  double voice=evidence/Math.max(1e-9,speechPower);
  if(voice>.27)hangover=12;else if(hangover>0)hangover--;
  double targetGate=.035+.965*clamp((voice-.10)/.42,0,1);
  if(hangover>0)targetGate=Math.max(targetGate,.72);
  if(neural)targetGate=Math.max(targetGate,.15+.85*speechConfidence);
  gate+=(targetGate-gate)*(targetGate>gate?.72:.10);
  return gate;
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


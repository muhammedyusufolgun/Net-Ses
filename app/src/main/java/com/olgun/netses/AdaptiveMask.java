package com.olgun.netses;

import java.util.Arrays;

/** Speech-preserving residual noise reduction, six independent noise bands.
 * Local speech probability is a soft hint, never an on/off gate.
 * No allocation in the audio loop. */
final class AdaptiveMask {
 private static final int N=1024,H=N/2;
 private static final int[] B=new int[H+1];
 static {for(int k=0;k<=H;k++){double hz=k*48000.0/N;B[k]=hz<150?0:hz<400?1:hz<1200?2:hz<3000?3:hz<6500?4:5;}}
 private final double[] noise=new double[6], power=new double[6], smooth=new double[6], gain=new double[6], binNoise=new double[H+1];
 private boolean ready;
 private double wind;
 AdaptiveMask(){reset();}
 void reset(){ready=false;wind=0;Arrays.fill(noise,0);Arrays.fill(smooth,0);Arrays.fill(gain,1);Arrays.fill(binNoise,0);}
 void apply(double[] re,double[] im,double amount,double vad){
  amount=SpeechCleaner.clamp(amount,0,1);vad=SpeechCleaner.clamp(vad,0,1);
  Arrays.fill(power,0);
  for(int k=0;k<=H;k++)power[B[k]]+=re[k]*re[k]+im[k]*im[k];
  double total=0;for(double p:power)total+=p;
  // Low-frequency-heavy bursts (wind/rubbing) get a slow low-band cut, not a speech gate.
  double targetWind=total>1e-8?SpeechCleaner.clamp((power[0]/total-.48)/.43,0,1):0;
  wind+=(targetWind-wind)*(targetWind>wind?.10:.025);
  for(int b=0;b<6;b++){
   if(!ready){noise[b]=Math.max(1e-10,power[b]*.25);smooth[b]=power[b];}
   smooth[b]+=.15*(power[b]-smooth[b]);
   double r=power[b]/Math.max(1e-10,noise[b]);
   double a=power[b]<noise[b]?.10:r<2.5?.025*(1-.7*vad):.001*(1-.85*vad);
   noise[b]=Math.max(1e-10,noise[b]+a*(power[b]-noise[b]));
   double snr=Math.max(0,smooth[b]/noise[b]-1);
   // Floor is high during likely speech; no abrupt silence even when VAD is mistaken.
   double floor=.45+.38*vad;
   double target=1-amount*(1-floor)/(1+.6*snr);
   if(b==0)target*=1-.60*amount*wind;
   if(b==1)target*=1-.18*amount*wind;
   gain[b]+=(target-gain[b])*(target<gain[b]?.035:.18);
  }
  for(int k=0;k<=H;k++){
   double p=re[k]*re[k]+im[k]*im[k];
   if(!ready)binNoise[k]=Math.max(1e-12,p*.2);
   double n=binNoise[k];double a=p<n?.08:p<n*2.5?.015*(1-.8*vad):.0008;
   n=Math.max(1e-12,n+a*(p-n));binNoise[k]=n;
   // A small residual stationary/harmonic noise cut, in addition to the six broad bands.
   double residual=1-.20*amount*(1-.75*vad)/(1+p/n);
   double g=amount==0?1:gain[B[k]]*residual;
   re[k]*=g;im[k]*=g;if(k>0&&k<H){re[N-k]*=g;im[N-k]*=g;}
  }
  ready=true;
 }
}

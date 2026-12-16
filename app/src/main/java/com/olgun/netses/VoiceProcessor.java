package com.olgun.netses;

import java.util.Arrays;

/** Shared recording/monitor DSP. No hard voice gate: soft denoising preserves weak speech. */
final class VoiceProcessor implements AutoCloseable {
 static final int HOP=512, SIZE=1024, RATE=48000;
 private final NeuralCleaner neural=new NeuralCleaner();
 private final SpeechCleaner cleaner=new SpeechCleaner();
 private final AdaptiveMask adaptive=new AdaptiveMask();
 private final double[] history=new double[HOP], overlap=new double[HOP], re=new double[SIZE], im=new double[SIZE];
 private final short[] direct=new short[HOP];
 private final double[] neuralHistory=new double[HOP], nr=new double[SIZE], ni=new double[SIZE], neuralGain=new double[SIZE/2+1];
 private boolean maskReady;
 private final double[] dryRe=new double[SIZE],dryIm=new double[SIZE],dryHistory=new double[HOP],noisePower=new double[SIZE/2+1];
 private double speechConfidence=0,noiseMix=0,levelMix=0,otherMix=0;

 private final double[] smoothEq={1,1,1,1,1,1}, notchX=new double[8],notchY=new double[8];
 private static final double[] WINDOW=new double[SIZE], HZ=new double[SIZE], PRESENCE=new double[SIZE], EQ_FRACTION=new double[SIZE];
 private static final int[] EQ_INDEX=new int[SIZE];
 private static final double[] CENTER={60,180,550,1700,5000,11000};
 private static final double[] NOTCH={Math.cos(2*Math.PI*50/RATE),Math.cos(2*Math.PI*60/RATE),Math.cos(2*Math.PI*100/RATE),Math.cos(2*Math.PI*120/RATE)};
 static{for(int k=0;k<SIZE;k++){WINDOW[k]=Math.sin(Math.PI*(k+.5)/SIZE);double hz=HZ[k]=Math.min(k,SIZE-k)*(double)RATE/SIZE;
  PRESENCE[k]=Math.exp(-Math.pow((hz-2700)/2000,2));
  int b=0;while(b<4&&hz>CENTER[b+1])b++;
  EQ_INDEX[k]=b;EQ_FRACTION[k]=SpeechCleaner.clamp(Math.log(Math.max(hz,CENTER[0])/CENTER[b])/Math.log(CENTER[b+1]/CENTER[b]),0,1);
 }}
 private double hp,prev,humMix,hissMix,clarityMix,manualGain=1, gain=1, limiter=1, voicedRms=.035;
 boolean neuralAvailable(){return neural.available();}
 void reset(){
  neural.reset();cleaner.reset();adaptive.reset();maskReady=false;Arrays.fill(neuralHistory,0);Arrays.fill(neuralGain,1);Arrays.fill(dryHistory,0);Arrays.fill(noisePower,0);speechConfidence=noiseMix=levelMix=otherMix=0;Arrays.fill(history,0);Arrays.fill(overlap,0);Arrays.fill(notchX,0);Arrays.fill(notchY,0);
  hp=prev=humMix=hissMix=clarityMix=0;manualGain=limiter=1;gain=1;voicedRms=.035;Arrays.fill(smoothEq,1);
 }
 void process(short[] raw,short[] out,float[] eq,double sensitivity,double noise,double clarity,boolean leveling,boolean hum,boolean hiss,boolean studio){
  process(raw,out,eq,sensitivity,noise,clarity,leveling,hum,hiss,studio,false);
 }
 /** Complementary soft mask for environmental audio. Never claim complete source separation. */
 static double otherGain(double confidence,double ratio){
  double evidence=SpeechCleaner.clamp(confidence,0,1)*SpeechCleaner.clamp(ratio,0,1);
  return Math.max(.22,1-.78*evidence);
 }
 void process(short[] raw,short[] out,float[] eq,double sensitivity,double noise,double clarity,boolean leveling,boolean hum,boolean hiss,boolean studio,boolean other){
  otherMix+=((other?1:0)-otherMix)*.18;
  if(Math.abs(otherMix-(other?1:0))<.001)otherMix=other?1:0;
  if(other){noise=0;clarity=0;leveling=false;studio=false;}
  double strength=SpeechCleaner.clamp(noise,0,1);
  // Studio and selected profiles raise denoising gently; never remove the entire direct signal.
  if(studio&&strength>0)strength=Math.max(.55,strength);
  noiseMix+=(strength-noiseMix)*.20;
  if(Math.abs(noiseMix-strength)<.001)noiseMix=strength;
  levelMix+=((leveling||studio?1:0)-levelMix)*.025;
  // Use neural output only to estimate magnitude gains. Original delayed PCM supplies phase.
  neural.filter(raw,1,direct);
  Arrays.fill(ni,0);
  for(int i=0;i<HOP;i++){nr[i]=neuralHistory[i];neuralHistory[i]=raw[i]/32768.0;nr[i+HOP]=neuralHistory[i];}
  for(int i=0;i<SIZE;i++)nr[i]*=WINDOW[i];
  Arrays.fill(im,0);Arrays.fill(dryIm,0);humMix+=( (hum?1:0)-humMix)*.10;hissMix+=((hiss?1:0)-hissMix)*.10;
  clarityMix+=(SpeechCleaner.clamp(clarity,0,2)-clarityMix)*.10;
  for(int b=0;b<6;b++)smoothEq[b]+=(eq[b]-smoothEq[b])*.12;
  for(int i=0;i<HOP;i++){
   re[i]=history[i];double x=direct[i]/32768.0;dryRe[i]=dryHistory[i];dryHistory[i]=x;dryRe[i+HOP]=x;
   // ~60 Hz high-pass, then narrow mains hum rejection. All notch states stay warm.
   hp=.995*(hp+x-prev);prev=x;x+=(hp-x)*Math.max(noiseMix,humMix);
   for(int j=0;j<4;j++){
    double c=NOTCH[j],r=.9975;
    double y=x-2*c*notchX[j*2]+notchX[j*2+1]+2*r*c*notchY[j*2]-r*r*notchY[j*2+1];
    notchX[j*2+1]=notchX[j*2];notchX[j*2]=x;notchY[j*2+1]=notchY[j*2];notchY[j*2]=y;
    x+=(y-x)*humMix;
   }
   history[i]=x;re[i+HOP]=x;
  }
  for(int i=0;i<SIZE;i++){re[i]*=WINDOW[i];dryRe[i]*=WINDOW[i];}
  AudioEngine.fft(re,im,false);
  // Estimate a soft spectral mask from the original and model output at the same time.
  // The separate dry spectrum avoids a biased ratio at the hum/high-pass frequencies.
  if(!neuralAvailable())cleaner.softFilter(re,im,noiseMix);
  else if(noiseMix>0 || otherMix>0 || !maskReady){
   AudioEngine.fft(nr,ni,false);AudioEngine.fft(dryRe,dryIm,false);
   double vad=SpeechCleaner.clamp(neural.speechProbability(),0,1);
   speechConfidence+=(vad-speechConfidence)*(vad>speechConfidence?.45:.08);
   for(int k=0;k<=SIZE/2;k++){
    double original=0,cleaned=0;
    for(int j=Math.max(0,k-1);j<=Math.min(SIZE/2,k+1);j++){
     original+=dryRe[j]*dryRe[j]+dryIm[j]*dryIm[j];cleaned+=nr[j]*nr[j]+ni[j]*ni[j];
    }
    if(!maskReady)noisePower[k]=Math.max(1e-10,original*.3);
    double np=noisePower[k];
    double learn=original<np?.12:(1-speechConfidence)*.045+.0005;
    np=Math.max(1e-10,np+learn*(original-np));noisePower[k]=np;
    double ratio=SpeechCleaner.clamp(Math.sqrt((cleaned+1e-10)/(original+1e-10)),0,1);
    double snr=Math.max(0,original/np-1);
    double wiener=Math.sqrt(snr/(1+snr));
    double floor=.10+.22*speechConfidence;
    double estimate=Math.max(floor,Math.max(ratio, .65*wiener*speechConfidence));
    double target=(1-noiseMix*(1-estimate))*(1-otherMix*(1-otherGain(speechConfidence,ratio)));
    if(!maskReady)neuralGain[k]=1;
    // Restore speech onsets quickly; reduce noise more slowly, never hard gate.
    neuralGain[k]+=(target-neuralGain[k])*(target<neuralGain[k]?.20:.55);
   }
   for(int k=0;k<=SIZE/2;k++){
    double ng=noiseMix==0&&otherMix==0?1:neuralGain[k];re[k]*=ng;im[k]*=ng;
    if(k>0&&k<SIZE/2){re[SIZE-k]*=ng;im[SIZE-k]*=ng;}
   }
   maskReady=true;
   adaptive.apply(re,im,noiseMix*.35,speechConfidence);
  }
  for(int k=0;k<SIZE;k++){
   double hz=HZ[k];
   // Smooth EQ transitions in log frequency, not abrupt band-edge steps.
   int b=EQ_INDEX[k];double g=smoothEq[b]+EQ_FRACTION[k]*(smoothEq[b+1]-smoothEq[b]);
   double presence=1+.45*clarityMix*PRESENCE[k];
   double high=1-.10*noiseMix*SpeechCleaner.clamp((hz-9000)/7000,0,1);
   double deess=1-hissMix*.55*SpeechCleaner.clamp((hz-4500)/6000,0,1);
   double bass=1-humMix*.30*SpeechCleaner.clamp((150-hz)/100,0,1);
   double v=g*presence*high*deess*bass;re[k]*=v;im[k]*=v;
  }
  AudioEngine.fft(re,im,true);
  double power=0,peak=0;
  for(int i=0;i<HOP;i++){double v=re[i]*WINDOW[i]+overlap[i];overlap[i]=re[i+HOP]*WINDOW[i+HOP];re[i]=v;power+=v*v;peak=Math.max(peak,Math.abs(v));}
  double rms=Math.sqrt(power/HOP);
  // Slow, bounded normalization; freeze on very quiet input instead of amplifying silence.
  boolean speechEvidence=!neuralAvailable()||strength<.15||neural.speechProbability()>.20;
  if(rms>.0015&&speechEvidence){
   double a=rms>voicedRms?.025:.004;
   voicedRms+=a*(rms-voicedRms);
  }
  double nextManual=manualGain+.08*(SpeechCleaner.clamp(sensitivity,0,3)-manualGain);
  double maxBoost=2.8;
  double auto=1+levelMix*(SpeechCleaner.clamp(.055/Math.max(.009,voicedRms),.75,maxBoost)-1);
  double nextGain=gain+(speechEvidence||levelMix<.01?auto-gain:0)*(auto<gain?.012:.004);
  double limitTarget=Math.min(1,.80/Math.max(1e-9,peak*Math.max(manualGain,nextManual)*Math.max(gain,nextGain)));
  double nextLimiter=Math.min(limitTarget,limiter+.006);
  // Interpolate gain per sample; fast peak protection without gain steps at frame boundaries.
  for(int i=0;i<HOP;i++){
   double t=(i+1)/(double)HOP;
   double v=re[i]*(manualGain+(nextManual-manualGain)*t)*(gain+(nextGain-gain)*t);
   double l=nextLimiter<limiter?nextLimiter:limiter+(nextLimiter-limiter)*t;
   out[i]=(short)Math.round(32767*SpeechCleaner.clamp(v*l,-.82,.82));
  }
  manualGain=nextManual;gain=nextGain;limiter=nextLimiter;
 }
 @Override public void close(){neural.close();}
}

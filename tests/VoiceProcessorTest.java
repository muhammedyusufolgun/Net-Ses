package com.olgun.netses;
import java.util.Random;
public final class VoiceProcessorTest {
 public static void main(String[] args){
  float[] eq={1,1,1,1,1,1};
  // Verify delayed direct path is sample-identical when the denoising slider is zero.
  try(NeuralCleaner c=new NeuralCleaner()){
   if(!c.available())throw new AssertionError("Native model missing");
   short[] block=new short[512],history=new short[512*12];Random r=new Random(44);
   for(int f=0;f<12;f++){
    for(int i=0;i<512;i++)history[f*512+i]=block[i]=(short)r.nextInt(10000);
    c.filter(block,0);
    for(int i=0;i<512;i++){int delayed=f*512+i-NeuralCleaner.DELAY;short expected=delayed<0?0:history[delayed];if(block[i]!=expected)throw new AssertionError("Direct path alignment");}
   }
  }
  // Quiet, sustained voiced harmonics + weak sibilance: no repeated silence/gating.
  try(VoiceProcessor p=new VoiceProcessor()){
   short[] in=new short[512],out=new short[512];
   double min=Double.MAX_VALUE,max=0,sum=0,raw=0;int count=0;
   for(int f=0;f<600;f++){
    for(int i=0;i<512;i++){
     double t=(f*512+i)/48000.0;
     in[i]=(short)(400*Math.sin(2*Math.PI*230*t)+180*Math.sin(2*Math.PI*690*t)+100*Math.sin(2*Math.PI*2530*t)+50*Math.sin(2*Math.PI*5290*t));
    }
    double input=0;for(short v:in)input+=(double)v*v;
    p.process(in,out,eq,1,.65,.50,true,false,false,false);
    double power=0;for(short v:out){power+=(double)v*v;if(Math.abs((int)v)>26900)throw new AssertionError("Peak limit");}
    if(f>150){double ratio=Math.sqrt(power/input);min=Math.min(min,ratio);max=Math.max(max,ratio);sum+=ratio;raw+=input;count++;}
   }
   if(min<.25||max/min>4||sum/count<.60)throw new AssertionError("Quiet voice pumping min="+min+" max="+max+" mean="+sum/count);
   System.out.printf("Quiet voice RMS gain min %.3f max %.3f mean %.3f; no hard gate%n",min,max,sum/count);
  }
  // Neutral mode must preserve amplitude and spectral shape (apart from fixed buffering).
  try(VoiceProcessor p=new VoiceProcessor()){
   short[] input=new short[512],output=new short[512],all=new short[512*24];
   for(int frame=0;frame<24;frame++){
    for(int i=0;i<512;i++){int j=frame*512+i;all[j]=input[i]=(short)(3000*Math.sin(j*.11)+700*Math.sin(j*.53));}
    p.process(input,output,eq,1,0,0,false,false,false,false);
    if(frame>=8)for(int i=0;i<512;i++)if(Math.abs(output[i]-all[frame*512+i-NeuralCleaner.DELAY-512])>3)throw new AssertionError("Natural-mode waveform");
   }
  }
  if(VoiceProcessor.otherGain(0,1)!=1||VoiceProcessor.otherGain(1,0)!=1||
     VoiceProcessor.otherGain(1,1)>.25||VoiceProcessor.otherGain(.8,.7)>=VoiceProcessor.otherGain(.1,.7))
   throw new AssertionError("Complementary speech mask");
  MonitorBuffer b=new MonitorBuffer(8);short[] a={1,2,3,4},z={5,6,7,8};b.offer(a,4);
  java.util.ArrayList<Short> got=new java.util.ArrayList<>();
  b.drain((pcm,o,n)->{got.add(pcm[o]);return 1;});
  b.offer(z,4);b.drain((pcm,o,n)->{for(int i=0;i<n;i++)got.add(pcm[o+i]);return n;});
  for(int i=0;i<8;i++)if(got.get(i)!=i+1)throw new AssertionError("Partial playback lost");
  System.out.println("Direct path delay, partial playback order and quiet speech regression passed");
 }
}

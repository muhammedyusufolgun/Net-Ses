package com.olgun.netses;
import java.nio.*;
import java.nio.file.*;
import java.util.Random;
/** Public-domain generated Turkish TTS fixture, mixed locally in CI with deterministic noise. */
public final class SpeechFixtureTest{
 public static void main(String[] args)throws Exception{
  byte[] bytes=Files.readAllBytes(Path.of(args[0]));ShortBuffer buf=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
  int n=buf.remaining();short[] clean=new short[n];buf.get(clean);
  double p=0;for(short v:clean)p+=(double)v*v;
  double scale=1800/Math.sqrt(p/n),noiseRms=900;
  Random rng=new Random(100);short[] in=new short[512],out=new short[512];double[] result=new double[n+2048],ref=new double[n+2048],mixed=new double[n+2048];double inputNoise=0,inputPower=0;
  try(VoiceProcessor proc=new VoiceProcessor()){
   for(int k=0;k+512<=result.length;k+=512){
    for(int i=0;i<512;i++){int j=k+i;double speech=j<n?clean[j]*scale:0;double noise=rng.nextGaussian()*noiseRms+300*Math.sin(2*Math.PI*60*j/48000);
     ref[j]=Math.max(-28000,Math.min(28000,speech));in[i]=(short)Math.max(-32768,Math.min(32767,ref[j]+noise));mixed[j]=in[i];if(j<n){inputNoise+=noise*noise;inputPower+=ref[j]*ref[j];}}
    proc.process(in,out,new float[]{1,1,1,1,1,1},1,.65,.5,false,false,false,false);
    for(int i=0;i<512;i++)result[k+i]=out[i];
   }
  }
  int delay=NeuralCleaner.DELAY+512;double dot=0,rr=0,yy=0,xx=0,dx=0;
  for(int i=0;i<n-512;i++){double a=ref[i],b=result[i+delay];dot+=a*b;rr+=a*a;yy+=b*b;xx+=mixed[i]*mixed[i];dx+=a*mixed[i];}
  double corr=dot/Math.sqrt(rr*yy),projected=dot*dot/rr,residual=yy-projected;
  double inputProjection=dx*dx/rr;
  double inSnr=10*Math.log10(inputProjection/Math.max(1,xx-inputProjection)),outSnr=10*Math.log10(projected/Math.max(1,residual));
  if(corr<.80||outSnr<4.61)throw new AssertionError("TTS regression against v3.2 (4.61 dB): "+corr+" "+outSnr);
  double otherDot=0,otherNoiseDot=0,noisePower=0,inputNoiseDot=0;double[] otherOut=new double[result.length];
  try(VoiceProcessor proc=new VoiceProcessor()){
   for(int k=0;k+512<=mixed.length;k+=512){
    for(int i=0;i<512;i++)in[i]=(short)mixed[k+i];
    proc.process(in,out,new float[]{1,1,1,1,1,1},1,0,0,false,false,false,false,true);
    for(int i=0;i<512;i++)otherOut[k+i]=out[i];
   }
  }
  for(int i=0;i<n-512;i++){double noise=mixed[i]-ref[i];otherDot+=ref[i]*otherOut[i+delay];otherNoiseDot+=noise*otherOut[i+delay];noisePower+=noise*noise;inputNoiseDot+=noise*mixed[i];}
  double speechGain=Math.abs(otherDot/dx),noiseGain=Math.abs(otherNoiseDot/inputNoiseDot);
  if(speechGain>.98||noiseGain<.40||noiseGain<=speechGain)throw new AssertionError("Other sound profile: voice "+speechGain+" environmental "+noiseGain);
  System.out.printf("Other sound fixture: speech amplitude ratio %.3f, environmental amplitude ratio %.3f%n",speechGain,noiseGain);
  System.out.printf("Generated Turkish speech: input SNR %.2f dB, scale-invariant output SNR %.2f dB, correlation %.3f%n",inSnr,outSnr,corr);
 }
}

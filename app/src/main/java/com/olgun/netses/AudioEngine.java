package com.olgun.netses;
import android.media.*;
import android.os.Process;
import java.util.Arrays;

public final class AudioEngine {
 public interface Listener { void onAudio(short[] filtered, float[][] bands); void onError(Exception e); }
 public static final int RATE=48000;
 public static final float[] CUTS={100,300,1000,3000,7000};
 private volatile float[] gains={1,1,1,1,1,1};
 public volatile boolean noiseReduction=false, clarity=false, leveling=false, studio=false, hum=false, deesser=false;
 public volatile float sensitivity=1f, outputGain=1.5f, noiseAmount=.65f, speechAmount=.5f;
 private volatile boolean running=false, monitor=false;
 private Thread worker;
 private final Listener listener;
 public AudioEngine(Listener listener){this.listener=listener;}
 public synchronized void setGain(int band,float gain){if(band<0||band>=6)return;float[] next=gains.clone();next[band]=Math.max(0,Math.min(2,gain));gains=next;}
 public void setMonitor(boolean enabled){monitor=enabled;}
 public synchronized void start(){if(worker!=null)return;running=true;worker=new Thread(this::loop,"NetSesDSP");worker.start();}
 public void stop(){monitor=false;running=false;}
 private void loop(){
 AudioRecord input=null; AudioTrack output=null; android.media.audiofx.AcousticEchoCanceler aec=null; android.media.audiofx.NoiseSuppressor ns=null;
 try{
 Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO);
 int inSize=AudioRecord.getMinBufferSize(RATE,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
 int outSize=AudioTrack.getMinBufferSize(RATE,AudioFormat.CHANNEL_OUT_MONO,AudioFormat.ENCODING_PCM_16BIT);
 if(inSize<=0||outSize<=0)throw new IllegalStateException("Audio format unavailable");
 input=new AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION,RATE,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(inSize,4096));
 output=new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()).setAudioFormat(new AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()).setBufferSizeInBytes(Math.max(outSize,8192)).setTransferMode(AudioTrack.MODE_STREAM).build();
 output.setVolume(1f); if(android.media.audiofx.AcousticEchoCanceler.isAvailable()){aec=android.media.audiofx.AcousticEchoCanceler.create(input.getAudioSessionId());if(aec!=null)aec.setEnabled(true);} if(android.media.audiofx.NoiseSuppressor.isAvailable()){ns=android.media.audiofx.NoiseSuppressor.create(input.getAudioSessionId());if(ns!=null)ns.setEnabled(true);}
 if(input.getState()!=AudioRecord.STATE_INITIALIZED||output.getState()!=AudioTrack.STATE_INITIALIZED)throw new IllegalStateException("Audio initialization failed");
 short[] raw=new short[512]; double[] history=new double[512], overlap=new double[512]; double hp=0,prev=0; double envelope=0.02; double[] noise=new double[1024]; boolean first=true; boolean playing=false;
 input.startRecording();if(input.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IllegalStateException("Mikrofon başlatılamadı");
 while(running){
 int n=input.read(raw,0,raw.length,AudioRecord.READ_BLOCKING);
 if(n<=0){if(n<0)throw new IllegalStateException("Audio read: "+n);continue;}
 short[] filtered=new short[n];float[][] bands=new float[6][n];float[] g=gains;
 int size=1024; double[] re=new double[size],im=new double[size];
 if(n!=512)continue; for(int i=0;i<512;i++){re[i]=history[i];history[i]=raw[i]/32768.0*sensitivity;re[i+512]=history[i];} for(int i=0;i<size;i++)re[i]*=Math.sin(Math.PI*(i+.5)/size);
 fft(re,im,false); for(int k=0;k<size;k++){double mag=Math.hypot(re[k],im[k]);noise[k]=first?mag*.25:Math.min(mag,noise[k]*1.002+.00001);if(noiseReduction||studio){double factor=Math.max(.12,1-(.3+2*noiseAmount)*noise[k]/Math.max(.00001,mag));re[k]*=factor;im[k]*=factor;}if(clarity||studio){double hz=Math.min(k,size-k)*RATE/(double)size;double factor=hz>=1200&&hz<=4200?1+speechAmount:1;re[k]*=factor;im[k]*=factor;}}first=false; for(int k=0;k<size;k++){double hz=Math.min(k,size-k)*RATE/(double)size;double a=1;if(studio||hum){if(hz<75)a=.05;else if(hz<140)a=.65;}if(deesser&&hz>5500&&hz<9500)a*=.65;re[k]*=a;im[k]*=a;}
 double[] mixR=new double[size],mixI=new double[size];
 for(int band=0;band<6;band++){
 double[] br=new double[size],bi=new double[size];
 for(int k=0;k<size;k++){double hz=Math.min(k,size-k)*RATE/(double)size;int b=0;while(b<5&&hz>=CUTS[b])b++;if(b==band){br[k]=re[k];bi[k]=im[k];mixR[k]=re[k]*g[b];mixI[k]=im[k]*g[b];}}
 fft(br,bi,true);for(int i=0;i<n;i++)bands[band][i]=(float)br[i];
 }
 fft(mixR,mixI,true); for(int i=0;i<512;i++){double v=mixR[i]*Math.sin(Math.PI*(i+.5)/size)+overlap[i];overlap[i]=mixR[i+512]*Math.sin(Math.PI*(i+512.5)/size);mixR[i]=v;}
 double power=0;for(int i=0;i<n;i++)power+=mixR[i]*mixR[i];double rms=Math.sqrt(power/n);envelope=.85*envelope+.15*rms;
 double boost=(leveling||studio)?Math.min(2,Math.max(.5,.10/Math.max(.035,envelope))):1.0;
 for(int i=0;i<n;i++)filtered[i]=(short)Math.round((studio?Math.tanh(mixR[i]*boost*outputGain)*.85:Math.tanh(mixR[i]*boost*outputGain)*.85)*32768);
 if(monitor){if(!playing){output.play();playing=true;}int offset=0;while(offset<n&&running){int written=output.write(filtered,offset,n-offset);if(written<=0)throw new IllegalStateException("Ses çıkış hatası: "+written);offset+=written;}}else if(playing){output.pause();output.flush();playing=false;}
 if(listener!=null)listener.onAudio(filtered,bands);
 }
 }catch(Exception e){if(listener!=null)listener.onError(e);}
 finally{if(aec!=null)aec.release();if(ns!=null)ns.release();if(input!=null){try{input.stop();}catch(Exception ignored){}input.release();}if(output!=null){try{output.stop();}catch(Exception ignored){}output.release();}synchronized(this){running=false;worker=null;}}
 }
 private static void fft(double[] r,double[] im,boolean inverse){
 int n=r.length;for(int i=1,j=0;i<n;i++){int bit=n>>1;for(; (j&bit)!=0;bit>>=1)j^=bit;j^=bit;if(i<j){double t=r[i];r[i]=r[j];r[j]=t;t=im[i];im[i]=im[j];im[j]=t;}}
 for(int len=2;len<=n;len<<=1){double angle=(inverse?2:-2)*Math.PI/len;for(int i=0;i<n;i+=len){for(int j=0;j<len/2;j++){double c=Math.cos(angle*j),s=Math.sin(angle*j);int a=i+j,b=a+len/2;double x=r[b]*c-im[b]*s,y=r[b]*s+im[b]*c;r[b]=r[a]-x;im[b]=im[a]-y;r[a]+=x;im[a]+=y;}}}
 if(inverse)for(int i=0;i<n;i++){r[i]/=n;im[i]/=n;}
 }
}

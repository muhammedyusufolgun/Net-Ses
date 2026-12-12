package com.olgun.netses;
import android.media.*;
import android.os.Process;
import java.util.Arrays;

public final class AudioEngine {
 public interface Listener { void onAudio(short[] filtered, float[][] bands); void onError(Exception e); }
 public static final int RATE=48000;
 public static final float[] CUTS={100,300,1000,3000,7000};
 private volatile float[] gains={1,1,1,1,1,1};
 private volatile boolean running=false, monitor=false;
 private Thread worker;
 private final Listener listener;
 public AudioEngine(Listener listener){this.listener=listener;}
 public synchronized void setGain(int band,float gain){if(band<0||band>=6)return;float[] next=gains.clone();next[band]=Math.max(0,Math.min(2,gain));gains=next;}
 public void setMonitor(boolean enabled){monitor=enabled;}
 public synchronized void start(){if(worker!=null)return;running=true;worker=new Thread(this::loop,"NetSesDSP");worker.start();}
 public void stop(){running=false;}
 private void loop(){
 AudioRecord input=null; AudioTrack output=null;
 try{
 Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO);
 int inSize=AudioRecord.getMinBufferSize(RATE,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
 int outSize=AudioTrack.getMinBufferSize(RATE,AudioFormat.CHANNEL_OUT_MONO,AudioFormat.ENCODING_PCM_16BIT);
 if(inSize<=0||outSize<=0)throw new IllegalStateException("Audio format unavailable");
 input=new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,RATE,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(inSize,4096));
 output=new AudioTrack(AudioManager.STREAM_MUSIC,RATE,AudioFormat.CHANNEL_OUT_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(outSize,4096),AudioTrack.MODE_STREAM);
 if(input.getState()!=AudioRecord.STATE_INITIALIZED||output.getState()!=AudioTrack.STATE_INITIALIZED)throw new IllegalStateException("Audio initialization failed");
 double[] lp=new double[5],a=new double[5];
 for(int j=0;j<5;j++)a[j]=1-Math.exp(-2*Math.PI*CUTS[j]/RATE);
 short[] raw=new short[480]; boolean playing=false;
 input.startRecording();
 while(running){
 int n=input.read(raw,0,raw.length);
 if(n<=0){if(n<0)throw new IllegalStateException("Audio read: "+n);continue;}
 short[] filtered=new short[n];float[][] bands=new float[6][n];float[] g=gains;
 for(int i=0;i<n;i++){
 double x=raw[i]/32768.0, prev=0,sum=0;
 for(int j=0;j<5;j++){lp[j]+=a[j]*(x-lp[j]);double b=lp[j]-prev;prev=lp[j];bands[j][i]=(float)b;sum+=b*g[j];}
 double b=x-prev;bands[5][i]=(float)b;sum+=b*g[5];
 filtered[i]=(short)Math.round(Math.max(-1,Math.min(0.999969,sum))*32768);
 }
 if(monitor){if(!playing){output.play();playing=true;}output.write(filtered,0,n);}else if(playing){output.pause();output.flush();playing=false;}
 if(listener!=null)listener.onAudio(filtered,bands);
 }
 }catch(Exception e){if(listener!=null)listener.onError(e);}
 finally{if(input!=null){try{input.stop();}catch(Exception ignored){}input.release();}if(output!=null){try{output.stop();}catch(Exception ignored){}output.release();}synchronized(this){running=false;worker=null;}}
 }
}

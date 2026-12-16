package com.olgun.netses;
import android.media.*;
import android.content.Context;
import android.os.SystemClock;
import android.os.Process;
import java.util.Arrays;

public final class AudioEngine {
 public interface Listener { void onAudio(short[] filtered); void onError(Exception e); }
 public static final int RATE=48000;
 public static final float[] CUTS={100,300,1000,3000,7000};
 private volatile float[] gains={1,1,1,1,1,1};
 public volatile boolean noiseReduction=true, clarity=true, leveling=false, studio=false, hum=false, deesser=false;
 public volatile float sensitivity=1f, outputGain=1.5f, noiseAmount=.65f, speechAmount=.5f;
 private volatile boolean running=false, monitor=false;
 private Thread worker;
 private final Listener listener;
 private volatile AudioManager audioManager;
 public volatile String routingStatus="";
 public void attach(Context context){audioManager=context.getApplicationContext().getSystemService(AudioManager.class);}
 static AudioDeviceInfo phoneMic(AudioManager manager){
  for(AudioDeviceInfo d:manager.getDevices(AudioManager.GET_DEVICES_INPUTS))if(d.isSource()&&d.getType()==AudioDeviceInfo.TYPE_BUILTIN_MIC)return d;
  return null;
 }
 static boolean headphones(AudioDeviceInfo d){
  if(d==null||!d.isSink())return false;
  switch(d.getType()){
   case AudioDeviceInfo.TYPE_WIRED_HEADSET:case AudioDeviceInfo.TYPE_WIRED_HEADPHONES:
   case AudioDeviceInfo.TYPE_USB_HEADSET:case AudioDeviceInfo.TYPE_USB_DEVICE:case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP:
   case AudioDeviceInfo.TYPE_BLE_HEADSET:case AudioDeviceInfo.TYPE_HEARING_AID:return true;
   default:return false;
  }
 }
 static AudioDeviceInfo headphoneOutput(AudioManager manager){
  AudioDeviceInfo wireless=null;
  for(AudioDeviceInfo d:manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS))if(headphones(d)){
   int t=d.getType();if(t==AudioDeviceInfo.TYPE_WIRED_HEADSET||t==AudioDeviceInfo.TYPE_WIRED_HEADPHONES||t==AudioDeviceInfo.TYPE_USB_HEADSET||t==AudioDeviceInfo.TYPE_USB_DEVICE)return d;
   if(wireless==null)wireless=d;
  }
  return wireless;
 }
 static boolean hasHeadset(AudioManager manager){
  for(AudioDeviceInfo d:manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS))if(headphones(d)||d.getType()==AudioDeviceInfo.TYPE_BLUETOOTH_SCO)return true;
  return false;
 }
 static boolean sameDevice(AudioDeviceInfo a,AudioDeviceInfo b){return a==null?b==null:b!=null&&a.getId()==b.getId();}
 static boolean isPhoneMic(AudioDeviceInfo d){return d!=null&&d.isSource()&&d.getType()==AudioDeviceInfo.TYPE_BUILTIN_MIC;}

 public AudioEngine(Listener listener){this.listener=listener;}
 public synchronized void setGain(int band,float gain){if(band<0||band>=6)return;float[] next=gains.clone();next[band]=Math.max(0,Math.min(2,gain));gains=next;}
 public float getGain(int band){return gains[band];}
 public void setMonitor(boolean enabled){monitor=enabled;}
 public synchronized void start(){running=true;if(worker!=null)return;worker=new Thread(this::loop,"NetSesDSP");worker.start();}
 public void stop(){monitor=false;running=false;}
 private void loop(){
 AudioRecord input=null; AudioTrack output=null;
 try{
 Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO);
 int inSize=AudioRecord.getMinBufferSize(RATE,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
 int outSize=AudioTrack.getMinBufferSize(RATE,AudioFormat.CHANNEL_OUT_MONO,AudioFormat.ENCODING_PCM_16BIT);
 if(inSize<=0||outSize<=0)throw new IllegalStateException("Audio format unavailable");
 AudioManager manager=audioManager;if(manager==null)throw new IllegalStateException("Ses yöneticisi hazır değil");
 AudioDeviceInfo mic=phoneMic(manager);if(mic==null)throw new IllegalStateException("Telefon mikrofonu bulunamadı");
 input=new AudioRecord(MediaRecorder.AudioSource.MIC,RATE,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(inSize,4096));
 output=new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()).setAudioFormat(new AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()).setBufferSizeInBytes(Math.max(outSize,8192)).setTransferMode(AudioTrack.MODE_STREAM).build();
 output.setVolume(1f);
 if(!input.setPreferredDevice(mic))throw new IllegalStateException("Telefon mikrofonu seçilemedi");
 AudioDeviceInfo preferredOutput=headphoneOutput(manager);
 if(preferredOutput!=null)output.setPreferredDevice(preferredOutput);
 long lastRouteCheck=0, invalidMicSince=0;boolean hadHeadphones=hasHeadset(manager);
 routingStatus="Telefon mikrofonu doğrulanıyor";
 if(input.getState()!=AudioRecord.STATE_INITIALIZED||output.getState()!=AudioTrack.STATE_INITIALIZED)throw new IllegalStateException("Audio initialization failed");
 short[] raw=new short[512]; double[] history=new double[512], overlap=new double[512]; double hp=0,prev=0,gate=1,limiter=1; double[] notchX=new double[4],notchY=new double[4]; double[] smooth=new double[1024]; Arrays.fill(smooth,1); double envelope=0.02; double[] noise=new double[1024]; boolean first=true; boolean playing=false;
 input.startRecording();if(input.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IllegalStateException("Mikrofon başlatılamadı");
 while(running){
 long now=SystemClock.elapsedRealtime();
 if(now-lastRouteCheck>=250){
  lastRouteCheck=now;
  AudioDeviceInfo nextMic=phoneMic(manager);
  if(nextMic!=null&&(!sameDevice(input.getPreferredDevice(),nextMic)||!isPhoneMic(input.getRoutedDevice())))input.setPreferredDevice(nextMic);
  AudioDeviceInfo nextOutput=headphoneOutput(manager);
  if(!sameDevice(preferredOutput,nextOutput)){
   preferredOutput=nextOutput;
   if(playing){output.pause();output.flush();playing=false;}
   output.setPreferredDevice(preferredOutput);
  }
  if(hasHeadset(manager))hadHeadphones=true;
 }
 AudioDeviceInfo before=input.getRoutedDevice();
 int n=0;while(n<raw.length&&running){int got=input.read(raw,n,raw.length-n,AudioRecord.READ_BLOCKING);if(got<0)throw new IllegalStateException("Mikrofon: "+got);n+=got;}
 if(n<=0){if(n<0)throw new IllegalStateException("Audio read: "+n);continue;}
 AudioDeviceInfo after=input.getRoutedDevice();
 if(!isPhoneMic(before)||!isPhoneMic(after)){
  routingStatus="Telefon mikrofonu bekleniyor";
  if(playing){output.pause();output.flush();playing=false;}
  if(invalidMicSince==0)invalidMicSince=now;
  if(now-invalidMicSince>1800)throw new IllegalStateException("Telefon mikrofonu doğrulanamadı; kulaklık mikrofonu kullanılmadı");
  continue;
 }
 if(invalidMicSince!=0){Arrays.fill(history,0);Arrays.fill(overlap,0);invalidMicSince=0;}
 routingStatus="Giriş: Telefon mikrofonu";
 short[] filtered=new short[n];float[] g=gains;
 int size=1024; double[] re=new double[size],im=new double[size];
 if(n!=512)continue; for(int i=0;i<512;i++){re[i]=history[i];double x=raw[i]/32768.0;double pole=hum?.985:.997;hp=pole*(hp+x-prev);prev=x; x=hp;if(hum){for(int j=0;j<2;j++){double co=Math.cos(2*Math.PI*50*(j+1)/RATE), y=x-2*co*notchX[j*2]+notchX[j*2+1]+1.99*co*notchY[j*2]-.990025*notchY[j*2+1];notchX[j*2+1]=notchX[j*2];notchX[j*2]=x;notchY[j*2+1]=notchY[j*2];notchY[j*2]=y;x=y;}}history[i]=x;re[i+512]=history[i];} for(int i=0;i<size;i++)re[i]*=WINDOW[i];
 fft(re,im,false); for(int k=0;k<size;k++){double mag=Math.hypot(re[k],im[k]);noise[k]=first?mag*.5:Math.min(mag,noise[k]*1.008+.00002);if(noiseReduction||studio){double factor=Math.max(.12,1-(.3+2*noiseAmount)*noise[k]/Math.max(.00001,mag));smooth[k]=.75*smooth[k]+.25*factor;re[k]*=smooth[k];im[k]*=smooth[k];}if(clarity||studio){double hz=Math.min(k,size-k)*RATE/(double)size;double factor=hz>=1200&&hz<=4200?1+speechAmount:1;re[k]*=factor;im[k]*=factor;}}first=false; for(int k=0;k<size;k++){double hz=Math.min(k,size-k)*RATE/(double)size;double a=1;if(studio||hum){if(hz<75)a=.05;else if(hz<140)a=.65;}if(deesser&&hz>4500)a*=Math.max(.08,Math.min(.65,4500/Math.max(hz,1)*.55));re[k]*=a;im[k]*=a;}
 double[] mixR=new double[size],mixI=new double[size];
 for(int k=0;k<size;k++){int b=BAND[k];mixR[k]=re[k]*g[b];mixI[k]=im[k]*g[b];}
 fft(mixR,mixI,true); for(int i=0;i<512;i++){double v=mixR[i]*WINDOW[i]+overlap[i];overlap[i]=mixR[i+512]*WINDOW[i+512];mixR[i]=v;}
 double power=0;for(int i=0;i<n;i++)power+=mixR[i]*mixR[i];double rms=Math.sqrt(power/n);envelope=.85*envelope+.15*rms;
 double boost=(leveling||studio)?Math.min(2,Math.max(.5,.10/Math.max(.035,envelope))):1.0;
 double targetGate=(noiseReduction||studio||deesser)?Math.max(.04,Math.min(1,(rms-.0015)/.008)):1;gate+=(targetGate-gate)*(targetGate>gate?.65:.12);double gain=Math.min(8,sensitivity*boost)*gate;double peak=0;for(int i=0;i<n;i++)peak=Math.max(peak,Math.abs(mixR[i]*gain));double target=Math.min(1,.72/Math.max(.00001,peak));limiter=target<limiter?target:Math.min(target,limiter+.025);for(int i=0;i<n;i++)filtered[i]=(short)Math.round(Math.max(-.8,Math.min(.8,mixR[i]*gain*limiter))*32767);
 if(monitor){
  // Never select a Bluetooth call (SCO) microphone. Media playback handles A2DP/LE/wired.
  if(preferredOutput==null&&hadHeadphones){
   if(playing){output.pause();output.flush();playing=false;}
   routingStatus+=" • Kulaklık medya çıkışı bekleniyor";
  }else{
   if(!playing){output.play();playing=true;}
   AudioDeviceInfo actualOutput=output.getRoutedDevice();
   boolean allowed=preferredOutput==null||headphones(actualOutput);
   if(allowed)routingStatus+=headphones(actualOutput)?" • Çıkış: Kulaklık":actualOutput==null?" • Çıkış doğrulanıyor":" • Çıkış: Telefon";
   else routingStatus+=" • Kulaklık çıkışı bekleniyor";
   short[] monitored=new short[n];
   if(allowed)for(int k=0;k<n;k++)monitored[k]=(short)Math.max(-32767,Math.min(32767,Math.round(filtered[k]*outputGain)));
   int offset=0;while(offset<n&&running){int written=output.write(monitored,offset,n-offset);if(written<=0)throw new IllegalStateException("Ses çıkış hatası: "+written);offset+=written;}
  }
 }else if(playing){output.pause();output.flush();playing=false;}
 if(listener!=null)listener.onAudio(filtered);
 }
 }catch(Exception e){running=false;if(listener!=null)listener.onError(e);}
 finally{routingStatus="";if(input!=null){try{input.stop();}catch(Exception ignored){}input.release();}if(output!=null){try{output.stop();}catch(Exception ignored){}output.release();}synchronized(this){worker=null;if(running)start();}}
 }
 private static final int[] BAND=new int[1024];
 private static final double[] COS=new double[1024], SIN=new double[1024], WINDOW=new double[1024];
 static { for(int k=0;k<1024;k++){double hz=Math.min(k,1024-k)*RATE/1024.0;int b=0;while(b<5&&hz>=CUTS[b])b++;BAND[k]=b;COS[k]=Math.cos(2*Math.PI*k/1024);SIN[k]=Math.sin(2*Math.PI*k/1024);WINDOW[k]=Math.sin(Math.PI*(k+.5)/1024);} }
 static void fft(double[] r,double[] im,boolean inverse){
 int n=r.length;for(int i=1,j=0;i<n;i++){int bit=n>>1;for(; (j&bit)!=0;bit>>=1)j^=bit;j^=bit;if(i<j){double t=r[i];r[i]=r[j];r[j]=t;t=im[i];im[i]=im[j];im[j]=t;}}
 for(int len=2;len<=n;len<<=1){for(int i=0;i<n;i+=len){for(int j=0;j<len/2;j++){int index=j*1024/len;double c=COS[index],s=inverse?SIN[index]:-SIN[index];int a=i+j,b=a+len/2;double x=r[b]*c-im[b]*s,y=r[b]*s+im[b]*c;r[b]=r[a]-x;im[b]=im[a]-y;r[a]+=x;im[a]+=y;}}}
 if(inverse)for(int i=0;i<n;i++){r[i]/=n;im[i]/=n;}
 }
}


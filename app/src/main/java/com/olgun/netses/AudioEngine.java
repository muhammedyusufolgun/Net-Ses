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
 public volatile boolean noiseReduction=true, clarity=true, leveling=false, studio=false, hum=false, deesser=false, otherSounds=false;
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
 AudioRecord input=null; AudioTrack output=null; VoiceProcessor processor=null; android.media.audiofx.AcousticEchoCanceler aec=null;
 try{
 Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO);
 int inSize=AudioRecord.getMinBufferSize(RATE,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
 int outSize=AudioTrack.getMinBufferSize(RATE,AudioFormat.CHANNEL_OUT_MONO,AudioFormat.ENCODING_PCM_16BIT);
 if(inSize<=0||outSize<=0)throw new IllegalStateException("Audio format unavailable");
 AudioManager manager=audioManager;if(manager==null)throw new IllegalStateException("Ses yöneticisi hazır değil");
 AudioDeviceInfo mic=phoneMic(manager);if(mic==null)throw new IllegalStateException("Telefon mikrofonu bulunamadı");
 int source="true".equalsIgnoreCase(manager.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED))?MediaRecorder.AudioSource.UNPROCESSED:MediaRecorder.AudioSource.VOICE_RECOGNITION;
 input=createInput(source,inSize);
 if(input.getState()!=AudioRecord.STATE_INITIALIZED){input.release();input=createInput(MediaRecorder.AudioSource.MIC,inSize);}
 if(input.getState()!=AudioRecord.STATE_INITIALIZED)throw new IllegalStateException("Mikrofon başlatılamadı");
 // Hardware AEC is optional, enabled only for speaker monitoring, never for headphones.
 try{if(android.media.audiofx.AcousticEchoCanceler.isAvailable())aec=android.media.audiofx.AcousticEchoCanceler.create(input.getAudioSessionId());if(aec!=null)aec.setEnabled(false);}catch(RuntimeException ignored){}
 try{output=createOutput(outSize,true);if(output.getState()!=AudioTrack.STATE_INITIALIZED){output.release();output=null;}}
 catch(IllegalArgumentException|UnsupportedOperationException ignored){}
 if(output==null)output=createOutput(outSize,false);
 output.setVolume(1f);
 if(!input.setPreferredDevice(mic))throw new IllegalStateException("Telefon mikrofonu seçilemedi");
 AudioDeviceInfo preferredOutput=headphoneOutput(manager);
 if(preferredOutput!=null)output.setPreferredDevice(preferredOutput);
 long lastRouteCheck=0, invalidMicSince=0;boolean hadHeadphones=hasHeadset(manager);
 routingStatus="Telefon mikrofonu doğrulanıyor";
 if(input.getState()!=AudioRecord.STATE_INITIALIZED||output.getState()!=AudioTrack.STATE_INITIALIZED)throw new IllegalStateException("Audio initialization failed");
 short[] raw=new short[512],filtered=new short[512],monitored=new short[512];
 processor=new VoiceProcessor();
 SpeechCleaner.MonitorLimiter monitorLimiter=new SpeechCleaner.MonitorLimiter();
 MonitorBuffer monitorBuffer=new MonitorBuffer(2048);
 boolean playing=false;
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
   if(playing){output.pause();output.flush();playing=false;monitorBuffer.clear();}
   output.setPreferredDevice(preferredOutput);
  }
  if(hasHeadset(manager))hadHeadphones=true;
  if(aec!=null)try{boolean enable=monitor&&!hadHeadphones&&preferredOutput==null;if(aec.getEnabled()!=enable)aec.setEnabled(enable);}catch(RuntimeException ignored){}
 }
 AudioDeviceInfo before=input.getRoutedDevice();
 int n=0;while(n<raw.length&&running){int got=input.read(raw,n,raw.length-n,AudioRecord.READ_BLOCKING);if(got<0)throw new IllegalStateException("Mikrofon: "+got);n+=got;}
 if(n<=0){if(n<0)throw new IllegalStateException("Audio read: "+n);continue;}
 AudioDeviceInfo after=input.getRoutedDevice();
 if(!isPhoneMic(before)||!isPhoneMic(after)){
  routingStatus="Telefon mikrofonu bekleniyor";
  if(playing){output.pause();output.flush();playing=false;monitorBuffer.clear();}
  if(invalidMicSince==0)invalidMicSince=now;
  if(now-invalidMicSince>1800)throw new IllegalStateException("Telefon mikrofonu doğrulanamadı; kulaklık mikrofonu kullanılmadı");
  continue;
 }
 if(invalidMicSince!=0){processor.reset();monitorLimiter.reset();monitorBuffer.clear();invalidMicSince=0;}
 routingStatus="Giriş: Telefon mikrofonu" + (processor.neuralAvailable()?" • Yerel AI":" • DSP yedek modu")+(otherSounds?(processor.neuralAvailable()?" • Diğer sesler":" • Diğer ses: doğal geçiş"):"");
 if(n!=512)continue;
 processor.process(raw,filtered,gains,sensitivity,noiseReduction?noiseAmount:0,clarity?speechAmount:0,leveling,hum,deesser,studio,otherSounds);
 if(listener!=null)listener.onAudio(filtered);
 if(monitor){
  // Never select a Bluetooth call (SCO) microphone. Media playback handles A2DP/LE/wired.
  if(preferredOutput==null&&hadHeadphones){
   if(playing){output.pause();output.flush();playing=false;monitorBuffer.clear();}
   routingStatus+=" • Kulaklık medya çıkışı bekleniyor";
  }else{
   if(!playing){monitorLimiter.reset();monitorBuffer.clear();output.play();playing=true;}
   AudioDeviceInfo actualOutput=output.getRoutedDevice();
   boolean allowed=preferredOutput==null||headphones(actualOutput);
   if(allowed)routingStatus+=headphones(actualOutput)?" • Çıkış: Kulaklık":actualOutput==null?" • Çıkış doğrulanıyor":" • Çıkış: Telefon";
   else routingStatus+=" • Kulaklık çıkışı bekleniyor";
   if(allowed)monitorLimiter.apply(filtered,monitored,n,headphones(actualOutput)?outputGain:Math.min(.65f,outputGain));else{Arrays.fill(monitored,(short)0);monitorLimiter.reset();monitorBuffer.clear();}
   // Monitoring must never delay capture or MP3. If the sink stalls, skip only monitor PCM.
   monitorBuffer.offer(monitored,n);
   final AudioTrack track=output;
   int written=monitorBuffer.drain((pcm,offset,length)->track.write(pcm,offset,length,AudioTrack.WRITE_NON_BLOCKING));
   if(written<0){output.pause();output.flush();playing=false;monitorBuffer.clear();routingStatus+=" • Çıkış yeniden deneniyor";}
  }
 }else if(playing){output.pause();output.flush();playing=false;monitorBuffer.clear();}
 }
 }catch(Exception e){running=false;if(listener!=null)listener.onError(e);}
 finally{if(processor!=null)processor.close();if(aec!=null)try{aec.release();}catch(RuntimeException ignored){}routingStatus="";if(input!=null){try{input.stop();}catch(Exception ignored){}input.release();}if(output!=null){try{output.stop();}catch(Exception ignored){}output.release();}synchronized(this){worker=null;if(running)start();}}
 }
 private static AudioRecord createInput(int source,int minimum){return new AudioRecord(source,RATE,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(minimum,8192));}
 private static AudioTrack createOutput(int minimum,boolean lowLatency){
  return new AudioTrack.Builder()
   .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
   .setAudioFormat(new AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
   .setBufferSizeInBytes(Math.max(minimum,4096)).setTransferMode(AudioTrack.MODE_STREAM)
   .setPerformanceMode(lowLatency?AudioTrack.PERFORMANCE_MODE_LOW_LATENCY:AudioTrack.PERFORMANCE_MODE_NONE).build();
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




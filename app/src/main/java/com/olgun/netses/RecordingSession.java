package com.olgun.netses;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

/** Process-scoped audio state, never holds an Activity reference. */
final class RecordingSession {
    private static final RecordingSession INSTANCE = new RecordingSession();
    static RecordingSession get() { return INSTANCE; }
    volatile Mp3Recorder recorder;
    private volatile RecordingQueue queue;
    private String captureError;
    volatile String message = "Dinleme kapalı";
    volatile String lastRecording = "Kayıt yok";
    volatile boolean listening, starting, stopping, wav, encrypted, recovering, backupBusy;
    final boolean[] profiles = new boolean[SoundProfiles.COUNT];
    private final Handler main = new Handler(Looper.getMainLooper());
    final AudioEngine engine = new AudioEngine(new AudioEngine.Listener() {
        public void onAudio(short[] a) {
            RecordingQueue q=queue;
            if(q!=null)q.offer(a);
        }
        public void onError(Exception e) {
            main.post(() -> {
                listening = false;
                captureError=e.getMessage();
                if (service != null) service.end();
                message = "Ses hatası: " + e.getMessage();
            });
        }
    });
    RecordingService service;
    void begin(Context context) throws java.io.IOException {
        if (recorder != null) return;
        engine.attach(context);
        Mp3Recorder r=new Mp3Recorder(context.getApplicationContext(),wav,encrypted);
        recorder=r;captureError=null;
        RecordingQueue q=new RecordingQueue(512,512,new RecordingQueue.Sink(){
            public void write(short[] pcm)throws Exception{r.write(pcm);}
            public void close()throws Exception{r.close();}
        },error->main.post(()->completed(r,error)));
        queue=q;q.start();
        engine.setMonitor(listening);
        engine.start();
        message = r.format()+" kayıt açık"+(listening?" • Dinleme açık":"");
    }
    private void completed(Mp3Recorder r,Exception error){
        if(recorder!=r)return;
        queue=null;recorder=null;stopping=false;
        if(error==null){
            message=captureError==null?r.format()+" kaydedildi: "+(r.isPrivate()?"Uygulama içi özel kayıtlar":"Download/Net Ses Kayıt"):"Kısmi kayıt saklandı: "+captureError;
            lastRecording=r.name;
        }else message="Kayıt kesildi: "+error.getMessage();
        if(!listening)engine.stop();
        if(service!=null)service.completed();
    }
    void finish() {
        RecordingQueue q=queue;
        if(q!=null){stopping=true;q.finish();}
        if(!listening)engine.stop();
    }
    void monitor(boolean enabled) {
        listening = enabled;
        engine.setMonitor(enabled);
        if (enabled) engine.start();
        else if (recorder == null && !starting) engine.stop();
    }
    private boolean settingsLoaded, recoveryChecked;
    void recoverPrivate(Context context){
        if(recoveryChecked||recorder!=null||starting||backupBusy)return;
        recoveryChecked=true;recovering=true;
        Context app=context.getApplicationContext();
        new Thread(()->{String result=PrivateRecordings.recover(app);main.post(()->{recovering=false;if(!result.isEmpty())message=result;});},"NetSesRecovery").start();
    }
    void loadSettings(Context context){
        if(settingsLoaded)return;
        settingsLoaded=true;
        android.content.SharedPreferences p=context.getSharedPreferences("sound_settings_v2",Context.MODE_PRIVATE);
        wav=p.getBoolean("wav",false);encrypted=p.getBoolean("encrypted",false);
        int bits=p.getInt("profiles",0);
        for(int i=0;i<profiles.length;i++)profiles[i]=(bits&(1<<i))!=0;
        engine.sensitivity=read(p,"mic",100,300)/100f;
        engine.outputGain=read(p,"output",150,500)/100f;
        engine.noiseAmount=read(p,"noise",65,100)/100f;engine.noiseReduction=engine.noiseAmount>0;
        engine.speechAmount=read(p,"speech",50,200)/100f;engine.clarity=engine.speechAmount>0;
        for(int i=0;i<6;i++)engine.setGain(i,read(p,"eq"+i,100,200)/100f);
        applyProfileFlags();
    }
    private static int read(android.content.SharedPreferences p,String key,int def,int max){
        return Math.max(0,Math.min(max,p.getInt(key,def)));
    }
    void applyProfileFlags(){
        engine.otherSounds=profiles[SoundProfiles.OTHER];
        engine.studio=!engine.otherSounds&&profiles[5];engine.hum=profiles[6];engine.deesser=profiles[7];
        engine.leveling=!engine.otherSounds&&(profiles[1]||profiles[2]||profiles[5]);
    }
    void saveSettings(Context context){
        int bits=0;for(int i=0;i<profiles.length;i++)if(profiles[i])bits|=1<<i;
        android.content.SharedPreferences.Editor e=context.getSharedPreferences("sound_settings_v2",Context.MODE_PRIVATE).edit()
          .putBoolean("wav",wav).putBoolean("encrypted",encrypted).putInt("profiles",bits).putInt("mic",Math.round(engine.sensitivity*100))
          .putInt("output",Math.round(engine.outputGain*100))
          .putInt("noise",engine.noiseReduction?Math.round(engine.noiseAmount*100):0)
          .putInt("speech",engine.clarity?Math.round(engine.speechAmount*100):0);
        for(int i=0;i<6;i++)e.putInt("eq"+i,Math.round(engine.getGain(i)*100));
        e.apply();
    }
}


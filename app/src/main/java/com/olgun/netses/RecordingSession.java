package com.olgun.netses;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

/** Process-scoped audio state, never holds an Activity reference. */
final class RecordingSession {
    private static final RecordingSession INSTANCE = new RecordingSession();
    static RecordingSession get() { return INSTANCE; }
    volatile Mp3Recorder recorder;
    volatile String message = "Dinleme kapalı";
    volatile String lastRecording = "Kayıt yok";
    volatile boolean listening, starting;
    final boolean[] profiles = new boolean[8];
    private final Handler main = new Handler(Looper.getMainLooper());
    AudioEngine engine = new AudioEngine(new AudioEngine.Listener() {
        public void onAudio(short[] a) {
            synchronized (RecordingSession.this) {
                if (recorder != null) {
                    try { recorder.write(a); }
                    catch (Exception e) {
                        message = "MP3 yazma hatası: " + e.getMessage();
                        main.post(() -> { if (service != null) service.end(); message = "MP3 yazma hatası: " + e.getMessage(); });
                    }
                }
            }
        }
        public void onError(Exception e) {
            main.post(() -> {
                listening = false;
                if (service != null) service.end();
                message = "Ses hatası: " + e.getMessage();
            });
        }
    });
    RecordingService service;
    synchronized void begin(Context context) throws java.io.IOException {
        if (recorder != null) return;
        engine.attach(context);
        recorder = new Mp3Recorder(context.getApplicationContext());
        engine.setMonitor(listening);
        engine.start();
        message = listening ? "MP3 kayıt açık • Dinleme açık" : "MP3 kayıt açık";
    }
    synchronized void finish() {
        Mp3Recorder r = recorder;
        recorder = null;
        if (r != null) {
            try {
                r.close();
                message = "MP3 kaydedildi: Download/Net Ses Kayıt";
                lastRecording = r.name;
            } catch (Exception e) {
                message = "Kayıt hatası: " + e.getMessage();
            }
        }
        if (!listening) engine.stop();
    }
    void monitor(boolean enabled) {
        listening = enabled;
        engine.setMonitor(enabled);
        if (enabled) engine.start();
        else if (recorder == null && !starting) engine.stop();
    }
}

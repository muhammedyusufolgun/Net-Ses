package com.olgun.netses;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.os.*;

public final class RecordingService extends Service {
    private static final String CHANNEL = "netses_recording";
    static final String STOP = "com.olgun.netses.STOP";
    private final RecordingSession session = RecordingSession.get();
    private PowerManager.WakeLock wakeLock;
    @Override public IBinder onBind(Intent intent) { return null; }
    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null || STOP.equals(intent.getAction())) {
            end();
            return START_NOT_STICKY;
        }
        if (session.recorder != null) return START_NOT_STICKY;
        try {
            NotificationManager nm = getSystemService(NotificationManager.class);
            nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Ses kaydı", NotificationManager.IMPORTANCE_LOW));
            PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            PendingIntent stop = PendingIntent.getService(this, 1,
                new Intent(this, RecordingService.class).setAction(STOP), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            Notification notification = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_btn_speak_now).setContentTitle("Net Ses • Kayıt açık")
                .setContentText("Ses yalnızca cihazda kaydediliyor").setContentIntent(open)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .addAction(new Notification.Action.Builder(null, "Durdur", stop).build())
                .setOngoing(true).build();
            startForeground(41, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
            wakeLock = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "NetSes:Recording");
            wakeLock.acquire();
            session.service = this;
            session.begin(this);
        } catch (Exception | LinkageError e) {
            end();
            session.message = "Kayıt başlatılamadı: " + e.getMessage();
        } finally { session.starting = false; }
        return START_NOT_STICKY;
    }
    void end() {
        session.starting = false;
        session.finish();
        if(session.recorder!=null)return;
        completed();
    }
    void completed(){
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        session.service = null;
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }
    @Override public void onDestroy() {
        if (session.service == this) {
            session.finish();
            session.service = null;
        }
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        super.onDestroy();
    }
}


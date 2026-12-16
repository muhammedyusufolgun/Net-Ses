package com.olgun.netses;

import android.content.*;
import android.provider.MediaStore;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import java.io.*;

public final class Mp3Recorder {
    private static final class NativeLibrary { static { System.loadLibrary("netsesmp3"); } static void ensureLoaded() {} }
    private static native long open();
    private static native byte[] encode(long handle, short[] samples);
    private static native byte[] finish(long handle);
    private final Context context;
    private final Uri uri;
    private final FileOutputStream out;
    private long handle, lastSync;
    public final String name;
    public volatile long samples;
    public Uri getUri() { return uri; }
    private static android.content.SharedPreferences journal(Context c) {
        return c.getSharedPreferences("recording_journal", Context.MODE_PRIVATE);
    }
    private static void publish(Context c, Uri uri) throws IOException {
        ContentValues v = new ContentValues();
        v.put(MediaStore.Downloads.IS_PENDING, 0);
        if (c.getContentResolver().update(uri,v,null,null)!=1) throw new IOException("Dosya yayımlanamadı");
    }
    /** Recover previously flushed MP3 frames after process death; no automatic microphone restart. */
    public static void recover(Context c) {
        String saved = journal(c).getString("pending", null);
        if (saved == null) return;
        Uri uri = Uri.parse(saved);
        try (ParcelFileDescriptor fd = c.getContentResolver().openFileDescriptor(uri,"r")) {
            if (fd == null) return;
            if (fd.getStatSize() > 0) {
                publish(c,uri);
                RecordingSession.get().message = "Önceki kesintili kayıt kurtarıldı; son saniyeler eksik olabilir";
            } else c.getContentResolver().delete(uri,null,null);
            journal(c).edit().remove("pending").commit();
        } catch (Exception e) {
            RecordingSession.get().message = "Önceki kayıt kurtarılamadı: "+e.getMessage();
        }
    }
    public Mp3Recorder(Context c) throws IOException {
        context = c.getApplicationContext();
        recover(context);
        if (journal(context).contains("pending")) throw new IOException("Önceki kayıt henüz kurtarılamadı");
        NativeLibrary.ensureLoaded();
        handle = open();
        if (handle==0) throw new IOException("MP3 kodlayıcı açılamadı");
        name="Net-Ses-Kayıt-"+new java.text.SimpleDateFormat("dd.MM.yyyy-HH.mm.ss-SSS",java.util.Locale.ROOT).format(new java.util.Date())+".mp3";
        ContentValues v=new ContentValues();
        v.put(MediaStore.Downloads.DISPLAY_NAME,name);
        v.put(MediaStore.Downloads.MIME_TYPE,"audio/mpeg");
        v.put(MediaStore.Downloads.RELATIVE_PATH,android.os.Environment.DIRECTORY_DOWNLOADS+"/Net Ses Kayıt/");
        v.put(MediaStore.Downloads.IS_PENDING,1);
        Uri u=null;
        FileOutputStream o=null;
        try {
            u=context.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,v);
            if(u==null)throw new IOException("Kayıt oluşturulamadı");
            if(!journal(context).edit().putString("pending",u.toString()).commit()) throw new IOException("Kayıt günlüğü yazılamadı");
            ParcelFileDescriptor fd=context.getContentResolver().openFileDescriptor(u,"w");
            if(fd==null)throw new IOException("Dosya açılamadı");
            o=new ParcelFileDescriptor.AutoCloseOutputStream(fd);
        } catch(Exception e) {
            finish(handle);handle=0;
            if(o!=null)try{o.close();}catch(IOException ignored){}
            if(u!=null)context.getContentResolver().delete(u,null,null);
            journal(context).edit().remove("pending").commit();
            throw new IOException(e);
        }
        uri=u;out=o;
    }
    public synchronized void write(short[] a)throws IOException {
        if(handle==0)return;
        byte[] b=encode(handle,a);
        if(b==null)throw new IOException("MP3 kodlama hatası");
        out.write(b);samples+=a.length;
        long now=android.os.SystemClock.elapsedRealtime();
        if(now-lastSync>=2000){out.getFD().sync();lastSync=now;}
    }
    public synchronized void close()throws IOException {
        if(handle==0)return;
        try {
            long h=handle;handle=0;
            byte[] b=finish(h);
            if(b==null)throw new IOException("MP3 sonlandırma hatası");
            out.write(b);out.flush();out.getFD().sync();out.close();
            if(samples==0){context.getContentResolver().delete(uri,null,null);journal(context).edit().remove("pending").commit();throw new IOException("Mikrofondan ses alınmadı");}
            publish(context,uri);
            journal(context).edit().remove("pending").commit();
        }catch(Exception e) {
            try{out.close();}catch(Exception ignored){}
            // Keep the pending file/journal for recovery rather than deleting captured audio.
            throw new IOException(e);
        }
    }
}

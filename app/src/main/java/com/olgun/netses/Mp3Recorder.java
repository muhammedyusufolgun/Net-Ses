package com.olgun.netses;
import android.content.*;
import android.provider.MediaStore;
import android.net.Uri;
import java.io.*;
public final class Mp3Recorder {
 static {System.loadLibrary("netsesmp3");}
 private static native long open();
 private static native byte[] encode(long handle,short[] samples);
 private static native byte[] finish(long handle);
 private final Context context; private final Uri uri; private final OutputStream out; private long handle; public final String name; public long samples=0; public Uri getUri(){return uri;}
 public Mp3Recorder(Context c)throws IOException{
 context=c;handle=open();if(handle==0)throw new IOException("MP3 encoder initialization failed");
 ContentValues v=new ContentValues();name="Net-Ses-Kayıt-"+new java.text.SimpleDateFormat("dd.MM.yyyy-HH.mm.ss",java.util.Locale.ROOT).format(new java.util.Date())+".mp3";v.put(MediaStore.Downloads.DISPLAY_NAME,name);v.put(MediaStore.Downloads.MIME_TYPE,"audio/mpeg");v.put(MediaStore.Downloads.RELATIVE_PATH,android.os.Environment.DIRECTORY_DOWNLOADS+"/Net Ses Kayıt/");v.put(MediaStore.Downloads.IS_PENDING,1);
 Uri u=null;OutputStream o=null;try{u=c.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,v);if(u==null)throw new IOException("Kayıt oluşturulamadı");o=c.getContentResolver().openOutputStream(u);if(o==null)throw new IOException("Dosya açılamadı");}catch(Exception e){finish(handle);handle=0;if(u!=null)c.getContentResolver().delete(u,null,null);throw new IOException(e);}uri=u;out=o;
 }
 public synchronized void write(short[] a)throws IOException{if(handle!=0){byte[] b=encode(handle,a);if(b==null)throw new IOException("MP3 encoding failed");out.write(b);samples+=a.length;}}
 public synchronized void close()throws IOException{if(handle==0)return;try{byte[] b=finish(handle);handle=0;if(b==null)throw new IOException("MP3 flush failed");out.write(b);out.flush();out.close();if(samples==0)throw new IOException("Mikrofondan ses verisi alınmadı");ContentValues v=new ContentValues();v.put(MediaStore.Downloads.IS_PENDING,0);if(context.getContentResolver().update(uri,v,null,null)!=1)throw new IOException("Dosya yayımlanamadı");}catch(Exception e){handle=0;try{out.close();}catch(Exception ignored){}context.getContentResolver().delete(uri,null,null);throw new IOException(e);}}
}

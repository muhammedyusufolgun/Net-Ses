package com.olgun.netses;

import android.content.Context;
import android.media.MediaDataSource;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import java.io.*;
import java.security.KeyStore;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;

/** App-local encrypted WAV; no plaintext files, no exported keys or backups. */
final class PrivateRecordings {
 private static final String ALIAS="NetSesRecordingAES_v1";
 static File folder(Context c)throws IOException{
  File dir=new File(c.getNoBackupFilesDir(),"encrypted_recordings");
  if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Özel kayıt klasörü oluşturulamadı");return dir;
 }
 private static synchronized SecretKey key(boolean create)throws IOException{
  try{
   KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
   java.security.Key old=ks.getKey(ALIAS,null);if(old instanceof SecretKey)return (SecretKey)old;
   if(!create)throw new IOException("Kayıt anahtarı bulunamadı; eski kayıtlar çözülemez");
   KeyGenerator g=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
   g.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
     .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
     .setRandomizedEncryptionRequired(true).build());
   return g.generateKey();
  }catch(Exception e){throw new IOException("Cihaz şifreleme anahtarı kullanılamadı",e);}
 }
 static final class Recording implements Closeable{
  final File target,part;final EncryptedPcm.Writer writer;long bytes;
  Recording(Context c,String filename)throws IOException{
   File dir=folder(c);target=new File(dir,filename);part=new File(dir,filename+".part");
   if(!part.createNewFile())throw new IOException("Kayıt adı kullanımda");
   EncryptedPcm.Writer w;
   try{w=new EncryptedPcm.Writer(part,key(true));}catch(IOException e){part.delete();throw e;}writer=w;
  }
  void append(byte[] data,int n)throws IOException{writer.append(data,n);bytes+=n;}
  void sync()throws IOException{writer.sync();}
  @Override public void close()throws IOException{
   writer.close();if(bytes==0){part.delete();throw new IOException("Mikrofondan ses alınmadı");}
   if(!part.renameTo(target))throw new IOException("Şifreli kayıt tamamlanamadı; kurtarılabilir");
  }
 }
 static String recover(Context c){
  try{
   File dir=folder(c);File[] imports=dir.listFiles((d,n)->n.endsWith(".nse.import"));if(imports!=null)for(File f:imports)f.delete();
   File[] parts=dir.listFiles((d,n)->n.endsWith(".nse.part"));if(parts==null||parts.length==0)return "";
   SecretKey key=key(false);int count=0,errors=0;
   for(File part:parts){
    try{
     long bytes=EncryptedPcm.recover(part,key);
     if(bytes==0){part.delete();continue;}
     File target=new File(part.getParentFile(),part.getName().substring(0,part.getName().length()-5));
     if(target.exists()||!part.renameTo(target))throw new IOException("Kurtarma dosyası taşınamadı");
     count++;
    }catch(IOException e){errors++;}
   }
   return "Şifreli kurtarma: "+count+" kayıt"+(errors==0?"":" • "+errors+" doğrulanamadı, dosya korundu");
  }catch(IOException e){return "Şifreli kayıt kurtarılamadı: "+e.getMessage();}
 }
 static File[] list(Context c)throws IOException{
  File[] files=folder(c).listFiles((d,n)->n.endsWith(".nse"));return files==null?new File[0]:files;
 }
 static void exportBackup(File path,OutputStream out,char[] pass)throws IOException{
  try(EncryptedPcm.Reader reader=new EncryptedPcm.Reader(path,key(false))){
   final long[] pos={0};
   PortableBackup.write(out,pass,buffer->{int n=reader.read(pos[0],buffer,0,buffer.length);if(n>0)pos[0]+=n;return n;});
  }
 }
 static File importBackup(Context context,InputStream in,char[] pass)throws IOException{
  File dir=folder(context);
  String name="Net-Ses-Yedek-"+java.util.UUID.randomUUID()+".nse";
  File target=new File(dir,name),staging=new File(dir,name+".import");
  if(!staging.createNewFile())throw new IOException("Geçici kayıt oluşturulamadı");
  boolean ok=false;
  try{
   try(EncryptedPcm.Writer writer=new EncryptedPcm.Writer(staging,key(true))){
    PortableBackup.read(in,pass,writer::append);
   }
   if(target.exists()||!staging.renameTo(target))throw new IOException("Yedek kaydedilemedi");
   ok=true;return target;
  }finally{if(!ok)staging.delete();}
 }
 static MediaDataSource source(File path)throws IOException{
  EncryptedPcm.Reader reader=new EncryptedPcm.Reader(path,key(false));
  byte[] header=WavPcm.header(reader.size());
  return new MediaDataSource(){
   @Override public long getSize(){return header.length+reader.size();}
   @Override public synchronized int readAt(long position,byte[] buffer,int offset,int size)throws IOException{
    if(size==0)return 0;if(position<0||position>=getSize())return -1;
    int copied=0;
    if(position<header.length){int n=(int)Math.min(size,header.length-position);System.arraycopy(header,(int)position,buffer,offset,n);position+=n;copied=n;}
    if(copied<size){int n=reader.read(position-header.length,buffer,offset+copied,size-copied);if(n>0)copied+=n;}
    return copied;
   }
   @Override public void close()throws IOException{reader.close();}
  };
 }
}

package com.olgun.netses;

import java.io.*;
import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Versioned, seekable authenticated PCM container. Every record is bound to file ID,
 * position and plaintext length. A final authenticated zero-length record seals the stream.
 * Only encrypted bytes are written to disk. */
final class EncryptedPcm {
 static final int BLOCK=32768, HEADER=20, RECORD=4+12+BLOCK+16;
 private static final int MAGIC=0x4e534531; // NSE1
 private static final long MAX=(WavPcm.MAX_BYTES&~1L);
 private static byte[] aad(byte[] id,long index,int length){
  return ByteBuffer.allocate(32).putInt(MAGIC).put(id).putLong(index).putInt(length).array();
 }
 private static byte[] readId(RandomAccessFile f)throws IOException{
  f.seek(0);if(f.readInt()!=MAGIC)throw new IOException("Şifreli kayıt biçimi geçersiz");
  byte[] id=new byte[16];f.readFully(id);return id;
 }
 private static void writeRecord(RandomAccessFile f,SecretKey key,byte[] id,long index,int len,byte[] plain)throws IOException{
  try{
   Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key);c.updateAAD(aad(id,index,len));
   byte[] iv=c.getIV();if(iv.length!=12)throw new IOException("GCM IV boyutu");
   byte[] cipher=c.doFinal(plain);
   if(cipher.length!=BLOCK+16)throw new IOException("GCM kayıt boyutu");
   f.seek(HEADER+index*RECORD);f.writeInt(len);f.write(iv);f.write(cipher);
  }catch(GeneralSecurityException e){throw new IOException("Şifreleme başarısız",e);}
 }
 private static int decrypt(RandomAccessFile f,SecretKey key,byte[] id,long index,byte[] out)throws IOException{
  f.seek(HEADER+index*RECORD);int len=f.readInt();
  if(len<0||len>BLOCK||(len&1)!=0)throw new IOException("Şifreli kayıt uzunluğu geçersiz");
  byte[] iv=new byte[12],cipher=new byte[BLOCK+16];f.readFully(iv);f.readFully(cipher);
  try{
   Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,key,new GCMParameterSpec(128,iv));c.updateAAD(aad(id,index,len));
   int n=c.doFinal(cipher,0,cipher.length,out,0);if(n!=BLOCK)throw new IOException("GCM kayıt boyutu");return len;
  }catch(GeneralSecurityException e){throw new IOException("Kayıt bütünlüğü doğrulanamadı",e);}
 }
 static final class Writer implements Closeable {
  private final RandomAccessFile file;private final SecretKey key;private final byte[] id=new byte[16],pending=new byte[BLOCK];
  private int used;private long index,bytes;private boolean closed,failed;
  Writer(File path,SecretKey key)throws IOException{
   this.key=key;file=new RandomAccessFile(path,"rw");
   try{file.setLength(0);new SecureRandom().nextBytes(id);file.writeInt(MAGIC);file.write(id);file.getFD().sync();}
   catch(IOException e){file.close();throw e;}
  }
  void append(byte[] data,int n)throws IOException{
   if(closed||failed||n<0||n>data.length||(n&1)!=0||bytes+n>MAX)throw new IOException("Şifreli WAV boyut sınırı veya geçersiz durum");
   try{int pos=0;while(pos<n){int copy=Math.min(n-pos,BLOCK-used);System.arraycopy(data,pos,pending,used,copy);used+=copy;pos+=copy;bytes+=copy;if(used==BLOCK)flushBlock();}}
   catch(IOException e){failed=true;throw e;}
  }
  private void flushBlock()throws IOException{
   if(used==0)return;writeRecord(file,key,id,index++,used,pending);Arrays.fill(pending,(byte)0);used=0;
  }
  void sync()throws IOException{file.getFD().sync();}
  @Override public void close()throws IOException{
   if(closed)return;closed=true;
   try{if(failed)throw new IOException("Şifreli kayıt kesildi");flushBlock();writeRecord(file,key,id,index,0,pending);file.getFD().sync();}
   finally{Arrays.fill(pending,(byte)0);file.close();}
  }
 }
 /** Scan and authenticate all fully written records. Only an incomplete tail is discarded.
  * A corrupt full record is never silently accepted. */
 static long recover(File path,SecretKey key)throws IOException{
  try(RandomAccessFile f=new RandomAccessFile(path,"rw")){
   byte[] id=readId(f);long records=(f.length()-HEADER)/RECORD,bytes=0;byte[] plain=new byte[BLOCK];
   try{
    for(long i=0;i<records;i++){
     int len=decrypt(f,key,id,i,plain);
     if(len==0){if(i!=records-1||f.length()!=HEADER+records*RECORD)throw new IOException("Geçersiz son kayıt");return bytes;}
     if(i>0&&bytes!=i*(long)BLOCK)throw new IOException("Geçersiz PCM sırası");
     bytes+=len;if(bytes>MAX)throw new IOException("WAV boyut sınırı");
    }
    f.setLength(HEADER+records*RECORD);
    Arrays.fill(plain,(byte)0);writeRecord(f,key,id,records,0,plain);f.getFD().sync();return bytes;
   }finally{Arrays.fill(plain,(byte)0);}
  }
 }
 static final class Reader implements Closeable{
  private final RandomAccessFile file;private final SecretKey key;private final byte[] id,cache=new byte[BLOCK];private final long count,bytes;
  private long cached=-1;
  Reader(File path,SecretKey key)throws IOException{
   this.key=key;file=new RandomAccessFile(path,"r");
   try{
    id=readId(file);long length=file.length()-HEADER;if(length<RECORD||length%RECORD!=0)throw new IOException("Kayıt tamamlanmamış");
    count=length/RECORD-1;if(count>MAX/BLOCK+1)throw new IOException("WAV boyut sınırı");
    if(decrypt(file,key,id,count,cache)!=0)throw new IOException("Son kayıt doğrulanamadı");
    if(count==0)bytes=0;else{int last=decrypt(file,key,id,count-1,cache);if(last<=0)throw new IOException("Geçersiz ses uzunluğu");bytes=(count-1)*BLOCK+last;}
    if(bytes>MAX)throw new IOException("WAV boyut sınırı");
    Arrays.fill(cache,(byte)0);
   }catch(IOException e){Arrays.fill(cache,(byte)0);file.close();throw e;}
  }
  long size(){return bytes;}
  synchronized int read(long pos,byte[] dest,int offset,int size)throws IOException{
   if(size==0)return 0;if(pos<0||pos>=bytes)return -1;
   int n=(int)Math.min(size,bytes-pos),done=0;
   while(done<n){long index=pos/BLOCK;int inner=(int)(pos%BLOCK);if(index!=cached){int len=decrypt(file,key,id,index,cache);int expected=(int)Math.min(BLOCK,bytes-index*BLOCK);if(len!=expected)throw new IOException("Geçersiz veri bloğu");cached=index;}
    int take=Math.min(n-done,BLOCK-inner);System.arraycopy(cache,inner,dest,offset+done,take);done+=take;pos+=take;}
   return done;
  }
  @Override public synchronized void close()throws IOException{Arrays.fill(cache,(byte)0);file.close();}
 }
}

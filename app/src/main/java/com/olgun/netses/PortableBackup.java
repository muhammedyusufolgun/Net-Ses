package com.olgun.netses;

import java.io.*;
import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import javax.crypto.*;
import javax.crypto.spec.*;

/** Password-protected portable PCM backup. Independent authenticated records and mandatory EOF seal.
 * No plaintext staging file. Fixed KDF work factor, bounded plaintext length. */
final class PortableBackup {
 private static final int MAGIC=0x4e534234, ITERATIONS=600000, BLOCK=32768;
 private static final long MAX=WavPcm.MAX_BYTES&~1L;
 interface Source {int read(byte[] buffer)throws IOException;}
 interface Sink {void write(byte[] buffer,int length)throws IOException;}
 private static SecretKey key(char[] pass,byte[] salt)throws GeneralSecurityException{
  if(pass.length<12)throw new GeneralSecurityException("Parola en az 12 karakter olmalı");
  PBEKeySpec spec=new PBEKeySpec(pass,salt,ITERATIONS,256);
  byte[] raw=null;
  try{raw=SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();return new SecretKeySpec(raw,"AES");}
  finally{spec.clearPassword();if(raw!=null)Arrays.fill(raw,(byte)0);}
 }
 private static byte[] crypt(int mode,SecretKey key,byte[] salt,long index,int len,byte[] input,int count)throws GeneralSecurityException{
  byte[] iv=ByteBuffer.allocate(12).putInt(0x4e534234).putLong(index).array();
  Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
  cipher.init(mode,key,new GCMParameterSpec(128,iv));
  cipher.updateAAD(ByteBuffer.allocate(36).putInt(MAGIC).put(salt).putLong(index).putInt(len).putInt(ITERATIONS).array());
  return cipher.doFinal(input,0,count);
 }
 static void write(OutputStream out,char[] pass,Source source)throws IOException{
  byte[] salt=new byte[16],buffer=new byte[BLOCK];new SecureRandom().nextBytes(salt);
  try{
   SecretKey k=key(pass,salt);DataOutputStream d=new DataOutputStream(out);d.writeInt(MAGIC);d.write(salt);
   long index=0,total=0;
   while(true){
    int n=source.read(buffer);if(n==-1)break;
    if(n<=0||n>BLOCK||(n&1)!=0||total+n>MAX)throw new IOException("Geçersiz PCM uzunluğu");
    d.writeInt(n);d.write(crypt(Cipher.ENCRYPT_MODE,k,salt,index++,n,buffer,n));total+=n;
   }
   if(total==0)throw new IOException("Boş kayıt");
   d.writeInt(0);d.write(crypt(Cipher.ENCRYPT_MODE,k,salt,index,0,buffer,0));d.flush();
  }catch(GeneralSecurityException e){throw new IOException("Yedek şifrelenemedi",e);}
  finally{Arrays.fill(buffer,(byte)0);}
 }
 /** Sink must be transactional: only publish after successful authenticated terminal and EOF. */
 static long read(InputStream in,char[] pass,Sink sink)throws IOException{
  byte[] salt=new byte[16],encrypted=new byte[BLOCK+16];long index=0,total=0;
  try{
   DataInputStream d=new DataInputStream(in);if(d.readInt()!=MAGIC)throw new IOException("Geçersiz yedek biçimi");
   d.readFully(salt);SecretKey k=key(pass,salt);
   while(true){
    int n=d.readInt();if(n<0||n>BLOCK||(n&1)!=0||total+n>MAX)throw new IOException("Geçersiz yedek uzunluğu");
    d.readFully(encrypted,0,n+16);byte[] plain=crypt(Cipher.DECRYPT_MODE,k,salt,index++,n,encrypted,n+16);
    try{
     if(n==0){if(total==0||d.read()!=-1)throw new IOException("Geçersiz yedek sonu");return total;}
     sink.write(plain,n);total+=n;
    }finally{Arrays.fill(plain,(byte)0);}
   }
  }catch(GeneralSecurityException e){throw new IOException("Parola yanlış veya yedek bozuk",e);}
  finally{Arrays.fill(encrypted,(byte)0);}
 }
}

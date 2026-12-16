package com.olgun.netses;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
public final class EncryptedPcmTest{
 static void require(boolean b,String s){if(!b)throw new AssertionError(s);}
 public static void main(String[] args)throws Exception{
  KeyGenerator g=KeyGenerator.getInstance("AES");g.init(256);SecretKey key=g.generateKey();
  File f=Files.createTempFile("netses-crypto",".nse").toFile(),partial=Files.createTempFile("netses-part",".nse").toFile();
  byte[] input=new byte[EncryptedPcm.BLOCK*2+1024];new Random(9).nextBytes(input);
  try{
   try(EncryptedPcm.Writer w=new EncryptedPcm.Writer(f,key)){w.append(input,input.length);}
   byte[] disk=Files.readAllBytes(f.toPath());require(!Arrays.equals(Arrays.copyOfRange(disk,36,36+1024),Arrays.copyOf(input,1024)),"plaintext exposed");
   try(EncryptedPcm.Reader r=new EncryptedPcm.Reader(f,key)){
    require(r.size()==input.length,"size");byte[] out=new byte[input.length];require(r.read(0,out,0,out.length)==out.length&&Arrays.equals(input,out),"roundtrip");
    byte[] seek=new byte[2000];int pos=EncryptedPcm.BLOCK-700;require(r.read(pos,seek,0,seek.length)==seek.length&&Arrays.equals(seek,Arrays.copyOfRange(input,pos,pos+seek.length)),"seek");
   }
   try(EncryptedPcm.Reader ignored=new EncryptedPcm.Reader(f,g.generateKey())){throw new AssertionError("Wrong key accepted");}catch(IOException expected){}
   // Simulate abrupt loss midway through the final record, recover two authenticated blocks.
   Files.copy(f.toPath(),partial.toPath(),StandardCopyOption.REPLACE_EXISTING);
   try(RandomAccessFile a=new RandomAccessFile(partial,"rw")){a.setLength(EncryptedPcm.HEADER+2L*EncryptedPcm.RECORD+99);}
   require(EncryptedPcm.recover(partial,key)==2L*EncryptedPcm.BLOCK,"recovery length");
   try(EncryptedPcm.Reader r=new EncryptedPcm.Reader(partial,key)){byte[] out=new byte[2*EncryptedPcm.BLOCK];r.read(0,out,0,out.length);require(Arrays.equals(out,Arrays.copyOf(input,out.length)),"recovery PCM");}
   // Tamper with authenticated ciphertext in the first complete record.
   try(RandomAccessFile a=new RandomAccessFile(f,"rw")){long pos=EncryptedPcm.HEADER+25;a.seek(pos);int v=a.read();a.seek(pos);a.write(v^1);}
   try(EncryptedPcm.Reader r=new EncryptedPcm.Reader(f,key)){r.read(0,new byte[10],0,10);throw new AssertionError("Tampered ciphertext accepted");}catch(IOException expected){}
   try{EncryptedPcm.recover(f,key);throw new AssertionError("Tampered recovery accepted");}catch(IOException expected){}
   System.out.println("AES-256-GCM encrypted PCM: round trip, seek, wrong-key rejection, tamper rejection, interrupted recovery passed");
  }finally{f.delete();partial.delete();}
 }
}

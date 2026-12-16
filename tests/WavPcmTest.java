package com.olgun.netses;
import java.io.*;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.nio.file.*;
public final class WavPcmTest {
 public static void main(String[] args)throws Exception{
  Path path=Files.createTempFile("netses-wav",".wav");
  try(RandomAccessFile f=new RandomAccessFile(path.toFile(),"rw")){
   FileChannel c=f.getChannel();WavPcm.patch(c,0);
   short[] samples={0,1,-1,32767,-32768,12345};byte[] bytes=new byte[samples.length*2];
   WavPcm.encode(samples,bytes);f.write(bytes);f.write(42); // simulate torn final sample
   WavPcm.recover(c);
   if(f.length()!=44+bytes.length)throw new AssertionError("Recovery truncation");
   f.seek(0);byte[] result=new byte[(int)f.length()];f.readFully(result);
   ByteBuffer b=ByteBuffer.wrap(result).order(ByteOrder.LITTLE_ENDIAN);
   if(b.getInt(4)!=36+bytes.length||b.getInt(24)!=48000||b.getInt(40)!=bytes.length||b.getShort(34)!=16)throw new AssertionError("WAV header");
   for(int i=0;i<samples.length;i++)if(b.getShort(44+2*i)!=samples[i])throw new AssertionError("Lossless PCM");
   System.out.println("WAV PCM16 header, exact samples and interrupted recording recovery passed");
  }finally{Files.deleteIfExists(path);}
 }
}

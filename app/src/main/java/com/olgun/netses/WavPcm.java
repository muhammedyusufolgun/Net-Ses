package com.olgun.netses;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;

/** Standard 48 kHz mono PCM16 RIFF/WAVE, no compression. */
final class WavPcm {
 static final int HEADER=44, RATE=48000;
 static final long MAX_BYTES=0xffffffffL-36;
 private static void ascii(ByteBuffer b,String s){for(int i=0;i<s.length();i++)b.put((byte)s.charAt(i));}
 static byte[] header(long bytes){
  if(bytes<0||bytes>MAX_BYTES||(bytes&1)!=0)throw new IllegalArgumentException("WAV boyut sınırı");
  ByteBuffer b=ByteBuffer.allocate(HEADER).order(ByteOrder.LITTLE_ENDIAN);
  ascii(b,"RIFF");b.putInt((int)(36+bytes));ascii(b,"WAVE");ascii(b,"fmt ");b.putInt(16);
  b.putShort((short)1).putShort((short)1).putInt(RATE).putInt(RATE*2).putShort((short)2).putShort((short)16);
  ascii(b,"data");b.putInt((int)bytes);return b.array();
 }
 static void patch(FileChannel channel,long bytes)throws IOException{
  channel.position(0);ByteBuffer b=ByteBuffer.wrap(header(bytes));
  while(b.hasRemaining())channel.write(b);
  channel.position(HEADER+bytes);
 }
 static void recover(FileChannel channel)throws IOException{
  long bytes=Math.max(0,channel.size()-HEADER)&~1L;
  if(bytes>MAX_BYTES)throw new IOException("WAV boyut sınırı");
  channel.truncate(HEADER+bytes);patch(channel,bytes);channel.force(true);
 }
 static void encode(short[] pcm,byte[] out){
  if(out.length<pcm.length*2)throw new IllegalArgumentException();
  for(int i=0;i<pcm.length;i++){out[2*i]=(byte)pcm[i];out[2*i+1]=(byte)(pcm[i]>>>8);}
 }
}

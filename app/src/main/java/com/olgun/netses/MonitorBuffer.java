package com.olgun.netses;

/** Small, bounded monitor-only PCM buffer. Retains unwritten partial AudioTrack frames. */
final class MonitorBuffer {
 interface Writer {int write(short[] data,int offset,int length);}
 private final short[] data;
 private int head,tail,count;
 MonitorBuffer(int capacity){data=new short[capacity];}
 void clear(){head=tail=count=0;}
 void offer(short[] pcm,int n){
  // Drop oldest monitor-only samples if playback is completely stalled, keeping latency bounded.
  if(n>data.length)throw new IllegalArgumentException();
  int overflow=Math.max(0,count+n-data.length);
  head=(head+overflow)%data.length;count-=overflow;
  int first=Math.min(n,data.length-tail);
  System.arraycopy(pcm,0,data,tail,first);System.arraycopy(pcm,first,data,0,n-first);
  tail=(tail+n)%data.length;count+=n;
 }
 int drain(Writer writer){
  int total=0;
  while(count>0){
   int len=Math.min(count,data.length-head),n=writer.write(data,head,len);
   if(n<0)return n;
   if(n==0)break;
   if(n>len)throw new IllegalStateException("Invalid monitor write");
   head=(head+n)%data.length;count-=n;total+=n;
   if(n<len)break;
  }
  return total;
 }
}

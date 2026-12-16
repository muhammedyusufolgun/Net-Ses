package com.olgun.netses;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
public final class RecordingQueueTest {
 public static void main(String[] args)throws Exception{
  CountDownLatch done=new CountDownLatch(1);AtomicInteger count=new AtomicInteger();AtomicReference<Exception> error=new AtomicReference<>();
  RecordingQueue q=new RecordingQueue(256,512,new RecordingQueue.Sink(){
   public void write(short[] a){int expected=count.getAndIncrement();for(short v:a)if(v!=expected)throw new IllegalStateException("PCM order or aliasing");}
   public void close(){}
  },e->{error.set(e);done.countDown();});
  q.start();short[] a=new short[512];for(int i=0;i<200;i++){java.util.Arrays.fill(a,(short)i);if(!q.offer(a))throw new AssertionError("Unexpected overflow");}
  q.finish();if(!done.await(5,TimeUnit.SECONDS)||error.get()!=null||count.get()!=200)throw new AssertionError("Drain failed");
  CountDownLatch end=new CountDownLatch(1),release=new CountDownLatch(1);AtomicReference<Exception> failure=new AtomicReference<>();
  RecordingQueue full=new RecordingQueue(2,512,new RecordingQueue.Sink(){public void write(short[] pcm)throws Exception{release.await();}public void close(){}},e->{failure.set(e);end.countDown();});
  full.start();if(!full.offer(a)||!full.offer(a)||full.offer(a))throw new AssertionError("Overflow guard");
  release.countDown();if(!end.await(5,TimeUnit.SECONDS)||failure.get()==null)throw new AssertionError("Overflow not reported");
  System.out.println("Recording queue ordering, drain and overflow reporting passed");
 }
}

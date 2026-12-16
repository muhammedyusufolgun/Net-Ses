package com.olgun.netses;

/** Bounded PCM queue. Capture never waits for the encoder or filesystem; no silent overflow.
 * A single writer owns encoding, syncing, and finalization. */
final class RecordingQueue {
    interface Sink { void write(short[] pcm) throws Exception; void close() throws Exception; }
    interface Done { void complete(Exception error); }
    private final short[][] frames;
    private final Sink sink;
    private final Done done;
    private int head,tail,count;
    private boolean closing;
    private Exception error;
    RecordingQueue(int capacity,int frameSize,Sink sink,Done done){
        if(capacity<2||frameSize<1)throw new IllegalArgumentException();
        frames=new short[capacity][frameSize];this.sink=sink;this.done=done;
    }
    void start(){new Thread(this::run,"NetSesMP3").start();}
    synchronized boolean offer(short[] pcm){
        if(closing)return false;
        if(pcm.length!=frames[0].length||count==frames.length){
            error=new IllegalStateException("Kayıt tamponu doldu veya ses karesi geçersiz; kısmi kayıt korunuyor");
            closing=true;notifyAll();return false;
        }
        System.arraycopy(pcm,0,frames[tail],0,pcm.length);
        tail=(tail+1)%frames.length;count++;notifyAll();return true;
    }
    synchronized void finish(){closing=true;notifyAll();}
    private void run(){
        try{
            for(;;){
                final short[] frame;
                synchronized(this){
                    while(count==0&&!closing)wait();
                    if(count==0)break;
                    frame=frames[head];
                }
                // Count includes the in-flight frame; producer cannot overwrite it.
                sink.write(frame);
                synchronized(this){head=(head+1)%frames.length;count--;}
            }
        }catch(Exception e){synchronized(this){if(error==null)error=e;closing=true;}}
        finally{
            try{sink.close();}catch(Exception e){synchronized(this){if(error==null)error=e;}}
            done.complete(error);
        }
    }
}

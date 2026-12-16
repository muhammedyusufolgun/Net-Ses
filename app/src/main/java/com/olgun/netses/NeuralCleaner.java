package com.olgun.netses;

import java.util.Arrays;

/** RNNoise model runs locally in native code. Bridges 480-sample model frames to arbitrary PCM chunks.
 * Exactly one output sample per input sample, with an initial 480-sample buffering delay
 * plus the model's own lookahead. No allocation or JNI call per individual sample. */
final class NeuralCleaner implements AutoCloseable {
    static final int FRAME=480;
    private static final boolean LOADED;
    static {
        boolean loaded;
        try { System.loadLibrary("netsesrnnoise"); loaded=true; }
        catch (LinkageError e) { loaded=false; }
        LOADED=loaded;
    }
    private static native long create();
    private static native void destroy(long ptr);
    private static native float process(long ptr,short[] in,short[] out);
    private final short[] input=new short[FRAME], output=new short[FRAME];
    private long handle;
    private int pos;
    private float probability;
    NeuralCleaner(){reset();}
    boolean available(){return handle!=0;}
    float speechProbability(){return probability;}
    void reset(){
        close();pos=0;probability=0;
        Arrays.fill(input,(short)0);Arrays.fill(output,(short)0);
        if(LOADED)handle=create();
    }
    void filter(short[] pcm){
        if(!available())return;
        for(int i=0;i<pcm.length;i++){
            input[pos]=pcm[i];pcm[i]=output[pos];
            if(++pos==FRAME){
                probability=process(handle,input,output);
                if(!Float.isFinite(probability)||probability<0){close();Arrays.fill(output,(short)0);return;}
                pos=0;
            }
        }
    }
    @Override public void close(){if(handle!=0){destroy(handle);handle=0;}}
}

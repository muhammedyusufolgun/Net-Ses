package com.olgun.netses;

import java.util.Arrays;

/** RNNoise model runs locally in native code. Bridges 480-sample model frames to arbitrary PCM chunks.
 * Exactly one output sample per input sample, with an initial 480-sample buffering delay
 * plus the model's own lookahead. No allocation or JNI call per individual sample. */
final class NeuralCleaner implements AutoCloseable {
    static final int FRAME=480;
    // RNNoise 0.2 delays two frames internally; the Java streaming bridge adds one.
    static final int DELAY=3*FRAME;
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
    private final short[] dry=new short[DELAY];
    private int dryPos;
    private double mix;
    private long handle;
    private int pos;
    private float probability;
    NeuralCleaner(){reset();}
    boolean available(){return handle!=0;}
    float speechProbability(){return probability;}
    void reset(){
        close();pos=dryPos=0;probability=0;mix=0;Arrays.fill(dry,(short)0);
        Arrays.fill(input,(short)0);Arrays.fill(output,(short)0);
        if(LOADED)handle=create();
    }
    void filter(short[] pcm){filter(pcm,1);}
    void filter(short[] pcm,double wet){filter(pcm,wet,null);}
    void filter(short[] pcm,double wet,short[] direct){
        wet=Math.max(0,Math.min(1,wet));
        for(int i=0;i<pcm.length;i++){
            short original=pcm[i], delayed=dry[dryPos];
            dry[dryPos]=original;if(++dryPos==DELAY)dryPos=0;
            if(direct!=null)direct[i]=delayed;
            mix+=((available()?wet:0)-mix)*.0008;
            input[pos]=original;
            double v=delayed+(output[pos]-delayed)*mix;
            pcm[i]=(short)Math.round(Math.max(-32768,Math.min(32767,v)));
            if(++pos==FRAME){
                pos=0;
                if(available()){
                    probability=process(handle,input,output);
                    if(!Float.isFinite(probability)||probability<0){close();Arrays.fill(output,(short)0);}
                }
            }
        }
    }
    @Override public void close(){if(handle!=0){destroy(handle);handle=0;}}
}


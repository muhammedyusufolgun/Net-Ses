package com.olgun.netses;
public final class DspTest {
    public static void main(String[] args) {
        double[] r=new double[1024],i=new double[1024],original=new double[1024];
        for(int k=0;k<1024;k++) r[k]=original[k]=0.5*Math.sin(2*Math.PI*32*k/1024)+0.2*Math.cos(2*Math.PI*100*k/1024);
        AudioEngine.fft(r,i,false);
        if(Math.abs(Math.hypot(r[32],i[32])-256)>1e-7) throw new AssertionError("FFT sine amplitude");
        if(Math.abs(Math.hypot(r[100],i[100])-102.4)>1e-7) throw new AssertionError("FFT cosine amplitude");
        AudioEngine.fft(r,i,true);
        for(int k=0;k<1024;k++) if(Math.abs(r[k]-original[k])>1e-8 || Math.abs(i[k])>1e-8) throw new AssertionError("FFT round-trip");
        System.out.println("FFT amplitude and round-trip passed");
    }
}

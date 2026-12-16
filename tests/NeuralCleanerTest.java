package com.olgun.netses;
import java.util.Random;
public final class NeuralCleanerTest {
 public static void main(String[] args) {
  try(NeuralCleaner c=new NeuralCleaner()){
   if(!c.available())throw new AssertionError("Native model not loaded");
   Random r=new Random(23);short[] a=new short[512];double input=0,output=0;
   for(int block=0;block<400;block++){
    for(int i=0;i<a.length;i++){a[i]=(short)(r.nextInt(5001)-2500);if(block>100)input+=(double)a[i]*a[i];}
    c.filter(a);if(!c.available()||c.speechProbability()>1.01||c.speechProbability()<0)throw new AssertionError("Inference failure");
    if(block==0)for(int i=0;i<480;i++)if(a[i]!=0)throw new AssertionError("Bridge delay");
    if(block>100)for(short v:a)output+=(double)v*v;
   }
   if(output/input>=.6)throw new AssertionError("Synthetic noise reduction: "+output/input);
   c.reset();if(!c.available())throw new AssertionError("Reset");
   System.out.println("RNNoise native inference passed; synthetic noise energy ratio "+output/input);
  }
 }
}

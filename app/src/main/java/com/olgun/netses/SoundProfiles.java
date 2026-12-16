package com.olgun.netses;

/** Order-independent, bounded combination of all selected presets.
 * Values: mic sensitivity, monitor gain, noise, clarity, six EQ bands. */
final class SoundProfiles {
 static final int[] NEUTRAL={100,100,0,0,100,100,100,100,100,100};
 static final int[] DEFAULT={100,150,65,50,100,100,100,100,100,100};
 private static final int[] MAX={300,500,100,200,200,200,200,200,200,200};
 private static final int[] MIN={0,0,0,0,20,45,70,70,55,30};
 private static final int[][] DELTAS={
  {15,20,45,55,-30,-10,12,25,15,-10}, // Human
  {65,60,30,45,-15,-5,15,25,15,-5}, // Distant
  {30,35,35,35,-20,5,10,15,5,-10}, // Meeting
  {0,15,75,50,-40,-15,10,20,0,-20}, // Noisy
  {0,0,0,0,0,0,0,0,0,0}, // Natural, neutral contribution
  {15,25,40,50,-45,-15,10,25,10,-10}, // Studio
  {0,0,10,10,-55,-15,0,5,0,0}, // Hum
  {0,0,10,5,0,0,0,5,-15,-45} // Hiss
 };
 static int[] combine(boolean[] selected){
  int[] result=NEUTRAL.clone();boolean any=false;
  for(int p=0;p<DELTAS.length;p++)if(selected[p]){
   any=true;for(int i=0;i<result.length;i++)result[i]+=DELTAS[p][i];
  }
  if(!any)return DEFAULT.clone();
  for(int i=0;i<result.length;i++)result[i]=Math.max(MIN[i],Math.min(MAX[i],result[i]));
  return result;
 }
}


package com.olgun.netses;

/** Order-independent, bounded combination of all selected presets.
 * Values: mic sensitivity, monitor gain, noise, clarity, six EQ bands. */
final class SoundProfiles {
 static final int OTHER=8, COUNT=9;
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
  {0,0,10,5,0,0,0,5,-15,-45}, // Hiss
  {15,20,0,0,0,0,0,0,0,0} // Other sounds, neutral EQ
 };
 static void select(boolean[] selected,int index,boolean enabled){
  selected[index]=enabled;
  // Opposite speech priorities cannot be active simultaneously. Hum/hiss filters remain independent.
  if(enabled&&index==OTHER){for(int i=0;i<6;i++)selected[i]=false;}
  else if(enabled&&index<6)selected[OTHER]=false;
 }
 static int[] combine(boolean[] selected){
  int[] result=NEUTRAL.clone();boolean any=false;boolean other=selected.length>OTHER&&selected[OTHER];
  for(int p=0;p<Math.min(DELTAS.length,selected.length);p++)if(selected[p]&&(!other||p>=6)){
   any=true;for(int i=0;i<result.length;i++)result[i]+=DELTAS[p][i];
  }
  if(!any)return DEFAULT.clone();
  if(other){result[2]=0;result[3]=0;}
  for(int i=0;i<result.length;i++)result[i]=Math.max(MIN[i],Math.min(MAX[i],result[i]));
  return result;
 }
}


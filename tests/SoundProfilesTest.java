package com.olgun.netses;
public final class SoundProfilesTest {
 public static void main(String[] args){
  boolean[] p=new boolean[SoundProfiles.COUNT];int[] defaults=SoundProfiles.combine(p);
  if(defaults[0]!=100||defaults[2]!=65)throw new AssertionError("defaults");
  p[4]=true;int[] natural=SoundProfiles.combine(p);
  if(natural[2]!=0||natural[3]!=0||natural[4]!=100)throw new AssertionError("natural");
  p[4]=false;p[0]=true;int[] human=SoundProfiles.combine(p);
  p[1]=true;int[] mixed=SoundProfiles.combine(p);
  if(mixed[0]<=human[0]||mixed[7]<=human[7])throw new AssertionError("combined");
  p[1]=false;if(!java.util.Arrays.equals(human,SoundProfiles.combine(p)))throw new AssertionError("restore");
  p[6]=true;p[7]=true;int[] filtered=SoundProfiles.combine(p);
  if(filtered[4]>=human[4]||filtered[9]>=human[9])throw new AssertionError("hum and hiss");
  for(int mask=0;mask<512;mask++){for(int i=0;i<SoundProfiles.COUNT;i++)p[i]=(mask&(1<<i))!=0;int[] v=SoundProfiles.combine(p);int[] max={300,500,100,200,200,200,200,200,200,200};for(int i=0;i<10;i++)if(v[i]<0||v[i]>max[i])throw new AssertionError("bounds");}
  java.util.Arrays.fill(p,false);
  SoundProfiles.select(p,0,true);SoundProfiles.select(p,SoundProfiles.OTHER,true);
  if(p[0]||!p[SoundProfiles.OTHER])throw new AssertionError("conflicting profile");
  SoundProfiles.select(p,6,true);int[] other=SoundProfiles.combine(p);
  if(other[2]!=0||other[3]!=0||!p[6])throw new AssertionError("other sound settings");
  SoundProfiles.select(p,2,true);if(p[SoundProfiles.OTHER]||!p[2])throw new AssertionError("meeting switch");
  System.out.println("All 512 sound profile combinations checked");
 }
}


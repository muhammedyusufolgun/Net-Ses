package com.olgun.netses;
import android.content.Context;
import android.media.MediaDataSource;
import android.media.MediaPlayer;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.File;
import static org.junit.Assert.*;
/** Device-only test: real Android Keystore and real MediaPlayer decoder, generated tone only. */
@RunWith(AndroidJUnit4.class)
public class PrivateRecordingDeviceTest{
 @Test public void privacyAndNativeAudio()throws Exception{
  Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
  android.content.pm.PackageInfo info=c.getPackageManager().getPackageInfo(c.getPackageName(),android.content.pm.PackageManager.GET_PERMISSIONS);
  assertNotNull(info.requestedPermissions);
  assertFalse(java.util.Arrays.asList(info.requestedPermissions).contains("android.permission.INTERNET"));
  try(NeuralCleaner neural=new NeuralCleaner()){
   assertTrue("RNNoise Android native library",neural.available());
   short[] input=new short[512];neural.filter(input,1);assertTrue(neural.available());
  }
 }
 @Test public void keystoreAndPlayback()throws Exception{
  Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
  String filename="Instrumentation-"+java.util.UUID.randomUUID()+".nse";
  PrivateRecordings.Recording r=new PrivateRecordings.Recording(c,filename);
  File file=r.target;
  byte[] pcm=new byte[96000];
  short[] tone=new short[48000];for(int i=0;i<tone.length;i++)tone[i]=(short)(1000*Math.sin(2*Math.PI*440*i/48000.0));
  WavPcm.encode(tone,pcm);
  try{
   r.append(pcm,pcm.length);r.close();
   assertTrue(file.exists());
   try(MediaDataSource source=PrivateRecordings.source(file)){
    byte[] read=new byte[pcm.length];assertEquals(pcm.length,source.readAt(44,read,0,read.length));assertArrayEquals(pcm,read);
    MediaPlayer player=new MediaPlayer();
    try{player.setDataSource(source);player.prepare();assertTrue(Math.abs(player.getDuration()-1000)<100);}
    finally{player.release();}
   }
  }finally{file.delete();r.part.delete();}
 }
 @Test public void portableBackupRoundTrip()throws Exception{
  Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
  PrivateRecordings.Recording r=new PrivateRecordings.Recording(c,"Backup-test-"+java.util.UUID.randomUUID()+".nse");
  File restored=null;byte[] pcm=new byte[65536];new java.util.Random(44).nextBytes(pcm);
  char[] pass="Test-only high entropy passphrase".toCharArray();
  try{
   r.append(pcm,pcm.length);r.close();
   java.io.ByteArrayOutputStream bytes=new java.io.ByteArrayOutputStream();
   PrivateRecordings.exportBackup(r.target,bytes,pass);
   restored=PrivateRecordings.importBackup(c,new java.io.ByteArrayInputStream(bytes.toByteArray()),pass);
   try(MediaDataSource source=PrivateRecordings.source(restored)){byte[] actual=new byte[pcm.length];assertEquals(pcm.length,source.readAt(44,actual,0,actual.length));assertArrayEquals(pcm,actual);}
  }finally{r.target.delete();r.part.delete();if(restored!=null)restored.delete();java.util.Arrays.fill(pass,'\0');}
 }

}

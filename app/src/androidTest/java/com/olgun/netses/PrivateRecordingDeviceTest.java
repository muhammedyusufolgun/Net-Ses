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

 @Test public void profileLayoutAndCloseRecording()throws Exception{
  android.app.Instrumentation ins=InstrumentationRegistry.getInstrumentation();
  Context context=ins.getTargetContext();
  if(android.os.Build.VERSION.SDK_INT>=33)ins.getUiAutomation().grantRuntimePermission(context.getPackageName(),android.Manifest.permission.POST_NOTIFICATIONS);
  android.content.Intent intent=new android.content.Intent(context,MainActivity.class).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
  MainActivity a=(MainActivity)ins.startActivitySync(intent);
  PrivateRecordings.Recording r=new PrivateRecordings.Recording(context,"Close-test-"+java.util.UUID.randomUUID()+".nse");
  try{
   byte[] pcm=new byte[96000];r.append(pcm,pcm.length);r.close();ins.waitForIdleSync();
   ins.runOnMainSync(()->{
    android.widget.TextView distant=a.profileButtons[1],meeting=a.profileButtons[2],other=a.profileButtons[SoundProfiles.OTHER];
    android.widget.LinearLayout row=(android.widget.LinearLayout)other.getParent();
    assertEquals(3,row.getChildCount());assertSame(distant,row.getChildAt(0));assertSame(meeting,row.getChildAt(1));assertSame(other,row.getChildAt(2));
    assertTrue(distant.getWidth()>0);assertTrue(Math.abs(other.getWidth()-meeting.getWidth())<=1);
    for(android.widget.TextView v:new android.widget.TextView[]{distant,meeting,other}){assertEquals(1,v.getLayout().getLineCount());assertEquals(0,v.getLayout().getEllipsisCount(0));assertEquals(v.length(),v.getLayout().getLineEnd(0));}
    assertFalse(hasText(a.root,"Şifreli yedek al"));assertFalse(hasText(a.root,"Yedeği aç"));
    if(!other.isSelected())other.performClick();assertTrue(a.session.engine.otherSounds);assertFalse(a.profileButtons[0].isSelected());
    meeting.performClick();assertFalse(a.session.engine.otherSounds);
    try{
     a.privateSource=PrivateRecordings.source(r.target);a.player=new MediaPlayer();a.player.setDataSource(a.privateSource);a.player.prepare();
     a.selectedPrivate=r.target;a.selectedName=r.target.getName();a.selectedFile.setText(a.selectedName);
     a.recordsTitle.performClick();a.recordsTitle.performClick();
     assertNull(a.player);assertNull(a.privateSource);assertNull(a.selectedPrivate);assertEquals("Kayıt seçilmedi",a.selectedFile.getText().toString());assertTrue(r.target.exists());
    }catch(Exception e){throw new AssertionError(e);}
   });
  }finally{ins.runOnMainSync(a::finish);r.target.delete();r.part.delete();}
 }
 private static boolean hasText(android.view.View v,String text){
  if(v instanceof android.widget.TextView&&text.contentEquals(((android.widget.TextView)v).getText()))return true;
  if(v instanceof android.view.ViewGroup){android.view.ViewGroup g=(android.view.ViewGroup)v;for(int i=0;i<g.getChildCount();i++)if(hasText(g.getChildAt(i),text))return true;}
  return false;
 }

}

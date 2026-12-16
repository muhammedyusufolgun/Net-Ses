package com.olgun.netses;

import android.app.*;
import android.os.*;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.media.*;
import java.util.ArrayList;
import java.util.Locale;

public class MainActivity extends Activity {
 private static final int BG=0xfff1f5f9, WHITE=0xffffffff, INK=0xff0f172a, MUTED=0xff64748b,
   BLUE=0xff0369a1, BLUE_LIGHT=0xffe0f2fe, BORDER=0xffdbe3ed, RED=0xffb91c1c;
 final String[] names={"Uğultu / Bas","Alt sesler","Konuşma alt","Konuşma netlik","Ses ayrıntısı","Yüksek tiz"};
 final SeekBar[] controls=new SeekBar[6];
 final RecordingSession session=RecordingSession.get();
 final ArrayList<SeekBar> filters=new ArrayList<>();
 final Handler handler=new Handler(Looper.getMainLooper());
 AudioEngine engine; LinearLayout root; MediaPlayer player; SeekBar progress;
 TextView status, recordButton, recordInfo, listenButton, time, playButton, stopButton;
 boolean pendingRecord, seeking;
 int dp(float n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
 GradientDrawable bg(int color, int stroke, int radius){
  GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));
  if(stroke!=0)d.setStroke(dp(1),stroke);return d;
 }
 TextView label(String text,int size,int color){
  TextView t=new TextView(this);t.setText(text);t.setTextSize(size);t.setTextColor(color);
  t.setGravity(Gravity.CENTER_VERTICAL);return t;
 }
 TextView heading(String title){TextView t=label(title,15,INK);t.setTypeface(null,Typeface.BOLD);return t;}
 LinearLayout column(){LinearLayout c=new LinearLayout(this);c.setOrientation(LinearLayout.VERTICAL);return c;}
 LinearLayout row(){LinearLayout r=new LinearLayout(this);r.setGravity(Gravity.CENTER_VERTICAL);return r;}
 LinearLayout card(){
  LinearLayout c=column();c.setPadding(dp(12),dp(10),dp(12),dp(10));c.setBackground(bg(WHITE,BORDER,12));
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(10);root.addView(c,lp);return c;
 }
 void space(LinearLayout c,int h){c.addView(new View(this),new LinearLayout.LayoutParams(1,dp(h)));}
 TextView button(LinearLayout row,String text,int color,int textColor,Runnable action){
  TextView t=label(text,14,textColor);t.setGravity(Gravity.CENTER);t.setTypeface(null,Typeface.BOLD);
  t.setMinHeight(dp(48));t.setPadding(dp(6),dp(5),dp(6),dp(5));t.setBackground(bg(color,color==WHITE?BORDER:0,9));
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMargins(dp(3),dp(3),dp(3),dp(3));row.addView(t,lp);
  t.setOnClickListener(v->{v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);action.run();});
  return t;
 }
 void toggle(LinearLayout row,String text,boolean active,Runnable on,Runnable off){
  TextView t=button(row,text,WHITE,INK,()->{});t.setTextSize(13);t.setSelected(active);toggleStyle(t);
  t.setOnClickListener(v->{t.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);t.setSelected(!t.isSelected());toggleStyle(t);if(t.isSelected())on.run();else off.run();});
 }
 void toggleStyle(TextView t){t.setBackground(bg(t.isSelected()?BLUE:WHITE,t.isSelected()?0:BORDER,9));t.setTextColor(t.isSelected()?WHITE:INK);}
 LinearLayout section(String title,boolean visible){
  LinearLayout card=card();TextView header=heading(title+(visible?"  −":"  +"));header.setMinHeight(dp(44));
  card.addView(header);LinearLayout content=column();card.addView(content);content.setVisibility(visible?View.VISIBLE:View.GONE);
  header.setOnClickListener(v->{boolean open=content.getVisibility()!=View.VISIBLE;content.setVisibility(open?View.VISIBLE:View.GONE);header.setText(title+(open?"  −":"  +"));});
  return content;
 }
 SeekBar slider(LinearLayout group,String name,int initial,int max,java.util.function.IntConsumer apply){
  LinearLayout line=row();TextView title=label(name,13,INK);line.addView(title,new LinearLayout.LayoutParams(0,-2,1));
  TextView value=label(initial+"%",13,BLUE);value.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);line.addView(value,new LinearLayout.LayoutParams(dp(60),-2));
  group.addView(line);SeekBar bar=new SeekBar(this);bar.setMax(max);bar.setProgress(initial);
  bar.setProgressTintList(ColorStateList.valueOf(BLUE));bar.setThumbTintList(ColorStateList.valueOf(BLUE));bar.setContentDescription(name);
  group.addView(bar,new LinearLayout.LayoutParams(-1,dp(39)));
  bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
   public void onProgressChanged(SeekBar b,int p,boolean user){value.setText(p+"%");apply.accept(p);}
   public void onStartTrackingTouch(SeekBar b){} public void onStopTrackingTouch(SeekBar b){}
  });return bar;
 }
 @Override public void onCreate(Bundle b){
  super.onCreate(b);getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
  getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
  engine=session.engine;setVolumeControlStream(AudioManager.STREAM_MUSIC);
  ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);root=column();root.setBackgroundColor(BG);scroll.addView(root);setContentView(scroll);
  root.setPadding(dp(12),dp(12),dp(12),dp(12));
  root.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(dp(12),i.getSystemWindowInsetTop()+dp(12),dp(12),i.getSystemWindowInsetBottom()+dp(12));return i;});root.requestApplyInsets();
  if(!session.starting&&session.recorder==null)Mp3Recorder.recover(this);
  LinearLayout header=row();TextView title=label("Net Ses",26,INK);title.setTypeface(null,Typeface.BOLD);
  header.addView(title,new LinearLayout.LayoutParams(0,dp(48),1));TextView studio=label("STUDIO HD",11,BLUE);studio.setTypeface(null,Typeface.BOLD);header.addView(studio);root.addView(header);space(root,6);
  LinearLayout main=card();status=label(session.message,13,MUTED);main.addView(status);space(main,8);
  LinearLayout actions=row();main.addView(actions);
  recordButton=button(actions,"● Kaydet",RED,WHITE,()->{if(session.recorder!=null)finishRecording();else if(!session.starting)beginRecording();refreshUi();});
  listenButton=button(actions,"Dinle",BLUE,WHITE,()->{if(session.listening){session.monitor(false);session.message="Dinleme kapalı";}else if(permission())startListening();refreshUi();});
  recordInfo=label("Kayıt yok",12,MUTED);recordInfo.setPadding(dp(3),dp(6),dp(3),dp(2));main.addView(recordInfo);
  LinearLayout playback=card();LinearLayout playbackHeader=row();playback.addView(playbackHeader);
  TextView recordingsTitle=heading("Kayıtlar");playbackHeader.addView(recordingsTitle,new LinearLayout.LayoutParams(0,-2,1));
  TextView open=label("Kayıtları aç",13,BLUE);open.setTypeface(null,Typeface.BOLD);open.setPadding(dp(8),dp(12),dp(2),dp(12));open.setOnClickListener(v->showRecordings());playbackHeader.addView(open);
  progress=new SeekBar(this);progress.setMax(1);progress.setProgressTintList(ColorStateList.valueOf(BLUE));progress.setThumbTintList(ColorStateList.valueOf(BLUE));progress.setEnabled(false);progress.setContentDescription("Oynatma konumu");playback.addView(progress,new LinearLayout.LayoutParams(-1,dp(32)));
  progress.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
   public void onProgressChanged(SeekBar bar,int p,boolean user){if(user&&player!=null)try{player.seekTo(p);}catch(Exception ignored){}}
   public void onStartTrackingTouch(SeekBar bar){seeking=true;}public void onStopTrackingTouch(SeekBar bar){seeking=false;}
  });
  LinearLayout playRow=row();playback.addView(playRow);time=label("00:00 / 00:00",12,MUTED);playRow.addView(time,new LinearLayout.LayoutParams(0,-2,1.5f));
  playButton=button(playRow,"Oynat",BLUE_LIGHT,BLUE,()->{if(session.recorder!=null||session.starting){session.message="Önce kaydı durdurun";return;}if(player!=null)try{session.monitor(false);if(player.isPlaying())player.pause();else player.start();}catch(Exception e){session.message="Oynatma hatası";}refreshUi();});
  stopButton=button(playRow,"Durdur",WHITE,INK,()->{if(player!=null)try{player.pause();player.seekTo(0);}catch(Exception ignored){}refreshUi();});
  LinearLayout presetCard=card();presetCard.addView(heading("Ses profilleri"));space(presetCard,4);
  LinearLayout r1=row(),r2=row(),r3=row();presetCard.addView(r1);presetCard.addView(r2);presetCard.addView(r3);
  toggle(r1,"Studio HD",engine.studio,()->{engine.studio=true;int[] v={20,85,110,120,100,70};for(int j=0;j<6;j++)controls[j].setProgress(v[j]);if(permission())startListening();},()->{engine.studio=false;session.monitor(false);session.message="Dinleme kapalı";});
  toggle(r1,"İnsan Sesi",profiles[0],()->profile(0,true),()->profile(0,false));
  toggle(r2,"Uzak Ses",profiles[1],()->profile(1,true),()->profile(1,false));toggle(r2,"Toplantı",profiles[2],()->profile(2,true),()->profile(2,false));
  toggle(r3,"Gürültülü Ortam",profiles[3],()->profile(3,true),()->profile(3,false));toggle(r3,"Doğal Ses",profiles[4],()->profile(4,true),()->profile(4,false));
  LinearLayout settings=section("Ses ayarları",true);
  filters.add(slider(settings,"Mikrofon hassasiyeti",Math.round(engine.sensitivity*100),300,v->engine.sensitivity=v/100f));
  filters.add(slider(settings,"Kulaklık ses gücü",Math.round(engine.outputGain*100),500,v->engine.outputGain=v/100f));
  filters.add(slider(settings,"Gürültü azaltma",engine.noiseReduction?Math.round(engine.noiseAmount*100):0,100,v->{engine.noiseAmount=v/100f;engine.noiseReduction=v>0;}));
  filters.add(slider(settings,"Konuşma netliği",engine.clarity?Math.round(engine.speechAmount*100):0,200,v->{engine.speechAmount=v/100f;engine.clarity=v>0;}));
  LinearLayout extra=row();settings.addView(extra);toggle(extra,"Uğultu Sil",engine.hum,()->engine.hum=true,()->engine.hum=false);toggle(extra,"Hışırtı Sil",engine.deesser,()->engine.deesser=true,()->engine.deesser=false);
  LinearLayout eq=section("6 bant ekolayzır",false);
  for(int j=0;j<6;j++){final int k=j;controls[j]=slider(eq,names[j],Math.round(engine.getGain(j)*100),200,v->engine.setGain(k,v/100f));}
  TextView sign=label("Muhammed Yusuf OLGUN",12,MUTED);sign.setGravity(Gravity.CENTER);root.addView(sign,new LinearLayout.LayoutParams(-1,dp(36)));
  refresh=new Runnable(){public void run(){refreshUi();handler.postDelayed(this,250);}};refreshUi();
  if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED&&!getPreferences(0).getBoolean("notificationAsked",false)){
   getPreferences(0).edit().putBoolean("notificationAsked",true).apply();requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},2);
  }
 }
 void refreshUi(){
  Mp3Recorder rec=session.recorder;
  String record=rec!=null?"■ Kaydı durdur":session.starting?"Başlatılıyor…":"● Kaydet";
  if(!record.contentEquals(recordButton.getText())){recordButton.setText(record);recordButton.setBackground(bg(rec!=null?0xff991b1b:RED,0,9));}
  String listen=session.listening?"Dinlemeyi kapat":"Dinle";
  if(!listen.contentEquals(listenButton.getText())){listenButton.setText(listen);listenButton.setBackground(bg(session.listening?0xff0f766e:BLUE,0,9));}
  status.setText(session.message);
  recordInfo.setText(rec!=null?"Kayıt süresi: "+fmt((int)Math.min(Integer.MAX_VALUE,rec.samples*1000/48000))+"  •  MP3":session.lastRecording);
  boolean ready=player!=null;progress.setEnabled(ready);playButton.setEnabled(ready);stopButton.setEnabled(ready);playButton.setAlpha(ready?1f:.5f);stopButton.setAlpha(ready?1f:.5f);
  if(ready)try{if(!seeking)progress.setProgress(player.getCurrentPosition());time.setText(fmt(player.getCurrentPosition())+" / "+fmt(player.getDuration()));playButton.setText(player.isPlaying()?"Duraklat":"Oynat");}catch(Exception ignored){}
 }
 String fmt(int ms){return String.format(Locale.ROOT,"%02d:%02d",ms/60000,ms/1000%60);}
 @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(r==1){boolean rec=pendingRecord;pendingRecord=false;if(g.length>0&&g[0]==PackageManager.PERMISSION_GRANTED){if(rec)beginRecording();else startListening();}else session.message="Mikrofon izni verilmedi";}}
 void startListening(){if(player!=null&&player.isPlaying())player.pause();session.monitor(true);session.message="Dinleme açık • Kulaklık kullanın";}
 boolean permission(){if(checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)return true;requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO},1);return false;}
 @Override protected void onActivityResult(int r,int c,Intent d){super.onActivityResult(r,c,d);if(r==7&&c==RESULT_OK&&d!=null)try{if(player!=null)player.release();player=null;player=MediaPlayer.create(this,d.getData());progress.setMax(player.getDuration());}catch(Exception e){Toast.makeText(this,"Dosya açılamadı",0).show();}}
 void showRecordings(){if(session.recorder!=null||session.starting){session.message="Kayıtları açmak için önce kaydı durdurun";return;}java.util.ArrayList<String> names=new java.util.ArrayList<>();java.util.ArrayList<android.net.Uri> uris=new java.util.ArrayList<>();android.net.Uri base=android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI;try(android.database.Cursor c=getContentResolver().query(base,new String[]{"_id","_display_name"},"relative_path LIKE ? AND is_pending=0",new String[]{"%Net Ses Kayıt%"},"date_added DESC")){if(c!=null)while(c.moveToNext()){names.add(c.getString(1));uris.add(ContentUris.withAppendedId(base,c.getLong(0)));}}catch(Exception e){session.message=e.toString();}if(names.isEmpty()){new AlertDialog.Builder(this).setMessage("Görünür MP3 kaydı bulunamadı").setPositiveButton("Tamam",null).show();return;}new AlertDialog.Builder(this).setTitle("MP3 Kayıtları").setItems(names.toArray(new String[0]),(d,i)->{try{session.monitor(false);if(player!=null)player.release();player=null;player=MediaPlayer.create(this,uris.get(i));if(player==null)throw new Exception("Dosya açılamadı");progress.setMax(player.getDuration());player.start();session.message="MP3 oynatılıyor";refreshUi();}catch(Exception e){session.message=e.toString();}}).show();} final boolean[] profiles=session.profiles; void profile(int i,boolean enabled){profiles[i]=enabled;int[][] a={{100,150,70,100},{200,180,45,120},{130,150,55,80},{100,130,90,100},{100,100,0,0}};int[] v={100,100,0,0};boolean active=false;for(int k=0;k<5;k++)if(profiles[k]){active=true;for(int j=0;j<4;j++)v[j]=Math.max(v[j],a[k][j]);}for(int j=0;j<4;j++)filters.get(j).setProgress(v[j]);if(active&&permission())startListening();else if(!active&&!engine.studio){session.monitor(false);session.message="Dinleme kapalı";}} void preset(int i){int[][] a={{100,150,70,100},{200,180,45,120},{130,150,55,80},{100,130,90,100},{100,100,0,0}};for(int j=0;j<4;j++)filters.get(j).setProgress(a[i][j]);engine.studio=i!=4;for(int j=0;j<6;j++)controls[j].setProgress(i==4?100:new int[]{20,85,110,120,100,70}[j]);if(permission())startListening();} void beginRecording(){
 if(checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){pendingRecord=true;permission();return;}
 if(session.starting || session.recorder!=null)return;
 try{if(player!=null&&player.isPlaying())player.pause();session.starting=true;session.message="Kayıt hazırlanıyor";startForegroundService(new Intent(this,RecordingService.class));}
 catch(Exception e){session.starting=false;session.message="Kayıt hatası: "+e.getMessage();}
 }
 void finishRecording(){if(session.service!=null)session.service.end();}
 Runnable refresh;
 @Override protected void onStart(){super.onStart();if(refresh!=null)handler.post(refresh);}
 @Override protected void onStop(){handler.removeCallbacksAndMessages(null);super.onStop();session.monitor(false);if(player!=null)player.pause();if(session.recorder==null&&!session.starting&&session.message.startsWith("Dinleme açık"))session.message="Dinleme kapalı";}
 @Override protected void onDestroy(){handler.removeCallbacksAndMessages(null);if(player!=null)player.release();super.onDestroy();}
}

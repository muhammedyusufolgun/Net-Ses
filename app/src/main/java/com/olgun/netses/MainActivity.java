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
 final TextView[] profileButtons=new TextView[SoundProfiles.COUNT];
 final RecordingSession session=RecordingSession.get();
 final ArrayList<SeekBar> filters=new ArrayList<>();
 final Handler handler=new Handler(Looper.getMainLooper());
 AudioEngine engine; LinearLayout root; MediaPlayer player; SeekBar progress;
 TextView status, recordButton, recordInfo, listenButton, time, playButton, stopButton, deleteButton, selectedFile,formatButton,recordsTitle;
 android.net.Uri selectedUri; java.io.File selectedPrivate; MediaDataSource privateSource; String selectedName;
 boolean pendingRecord, seeking;
 java.io.File pendingBackup;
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
  t.setMinHeight(dp(48));t.setPadding(dp(4),dp(5),dp(4),dp(5));t.setBackground(bg(color,color==WHITE?BORDER:0,9));
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMargins(dp(3),dp(3),dp(3),dp(3));row.addView(t,lp);
  t.setOnClickListener(v->{v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);action.run();});
  return t;
 }
 void toggle(LinearLayout row,String text,int index){
  TextView t=button(row,text,WHITE,INK,()->{});
  t.setSingleLine(false);t.setMaxLines(1);t.setHorizontallyScrolling(false);t.setEllipsize(null);
  t.setPadding(dp(2),dp(5),dp(2),dp(5));
  t.setAutoSizeTextTypeUniformWithConfiguration(10,13,1,android.util.TypedValue.COMPLEX_UNIT_SP);
  // Explicit, equal-width buttons; text automatically scales instead of wrapping.
  LinearLayout.LayoutParams lp=(LinearLayout.LayoutParams)t.getLayoutParams();
  lp.height=dp(48);t.setLayoutParams(lp);
  t.setSelected(profiles[index]);toggleStyle(t);profileButtons[index]=t;
  t.setOnClickListener(v->{v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);profile(index,!profiles[index]);});
 }
 void toggleStyle(TextView t){t.setBackground(bg(t.isSelected()?BLUE:WHITE,t.isSelected()?0:BORDER,9));t.setTextColor(t.isSelected()?WHITE:INK);}
 SeekBar slider(LinearLayout group,String name,int initial,int max,java.util.function.IntConsumer apply){
  LinearLayout line=row();TextView title=label(name,13,INK);line.addView(title,new LinearLayout.LayoutParams(0,-2,1));
  TextView value=label(initial+"%",13,BLUE);value.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);line.addView(value,new LinearLayout.LayoutParams(dp(46),-2));
  SeekBar bar=new SeekBar(this);bar.setMax(max);bar.setProgress(initial);
  bar.setProgressTintList(ColorStateList.valueOf(BLUE));bar.setThumbTintList(ColorStateList.valueOf(BLUE));bar.setContentDescription(name);
  line.addView(bar,1,new LinearLayout.LayoutParams(0,dp(44),1.2f));group.addView(line);
  bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
   public void onProgressChanged(SeekBar b,int p,boolean user){value.setText(p+"%");apply.accept(p);if(user)session.saveSettings(MainActivity.this);}
   public void onStartTrackingTouch(SeekBar b){} public void onStopTrackingTouch(SeekBar b){}
  });return bar;
 }
 @Override public void onCreate(Bundle b){
  super.onCreate(b);getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
  getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
  session.loadSettings(this);engine=session.engine;engine.attach(this);setVolumeControlStream(AudioManager.STREAM_MUSIC);
  ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);root=column();root.setBackgroundColor(BG);scroll.addView(root);setContentView(scroll);
  root.setPadding(dp(12),dp(24),dp(12),dp(12));
  root.setOnApplyWindowInsetsListener((v,i)->{
   android.view.DisplayCutout cutout=i.getDisplayCutout();
   int top=Math.max(i.getSystemWindowInsetTop(),cutout!=null?cutout.getSafeInsetTop():0);
   int left=Math.max(i.getSystemWindowInsetLeft(),cutout!=null?cutout.getSafeInsetLeft():0);
   int right=Math.max(i.getSystemWindowInsetRight(),cutout!=null?cutout.getSafeInsetRight():0);
   v.setPadding(left+dp(12),top+dp(24),right+dp(12),i.getSystemWindowInsetBottom()+dp(12));return i;
  });root.requestApplyInsets();
  if(!session.starting&&session.recorder==null){Mp3Recorder.recover(this);session.recoverPrivate(this);}
  TextView title=label("Net Ses",24,WHITE);title.setTypeface(null,Typeface.BOLD);
  title.setGravity(Gravity.CENTER);title.setBackground(bg(0xff000000,0,12));
  root.addView(title,new LinearLayout.LayoutParams(-1,dp(48)));space(root,10);
  LinearLayout main=card();status=label(session.message,13,MUTED);main.addView(status);space(main,8);
  LinearLayout actions=row();main.addView(actions);
  listenButton=button(actions,"Ses Dinle",BLUE,WHITE,()->{if(session.listening){session.monitor(false);session.message="Dinleme kapalı";}else if(permission())startListening();refreshUi();});
  recordButton=button(actions,"● Kaydet",RED,WHITE,()->{if(session.recorder!=null)finishRecording();else if(!session.starting)beginRecording();refreshUi();});
  recordInfo=label("Kayıt yok",12,MUTED);recordInfo.setPadding(dp(3),dp(6),dp(3),dp(2));main.addView(recordInfo);
  LinearLayout formatRow=row();main.addView(formatRow);
  formatButton=button(formatRow,"",WHITE,BLUE,()->{if(session.recorder==null&&!session.starting){if(session.encrypted){session.encrypted=false;session.wav=false;}
    else if(session.wav){session.encrypted=true;new AlertDialog.Builder(this).setTitle("Şifreli WAV").setMessage("Bu kayıt yalnızca bu uygulamada, bu cihazın anahtarıyla açılır. Uygulama kaldırılırsa veya verileri silinirse kayıt ve anahtar kaybolabilir.").setPositiveButton("Tamam",null).show();}
    else session.wav=true;session.saveSettings(this);refreshUi();}});
  formatButton.setMinHeight(dp(38));
  LinearLayout presetCard=card();presetCard.addView(heading("Ses profilleri"));space(presetCard,4);
  LinearLayout r1=row(),r2=row(),r3=row(),r4=row();presetCard.addView(r1);presetCard.addView(r2);presetCard.addView(r3);presetCard.addView(r4);
  toggle(r1,"Studio HD",5);
  toggle(r1,"İnsan Sesi",0);
  toggle(r2,"Uzak Ses",1);toggle(r2,"Toplantı",2);toggle(r2,"Diğer Ses",SoundProfiles.OTHER);
  toggle(r3,"Gürültülü Ortam",3);toggle(r3,"Doğal Ses",4);
  toggle(r4,"Uğultu Sil",6);toggle(r4,"Hışırtı Sil",7);
  LinearLayout settings=card();settings.addView(heading("Ses ayarları"));space(settings,6);
  filters.add(slider(settings,"Mikrofon hassasiyeti",Math.round(engine.sensitivity*100),300,v->engine.sensitivity=v/100f));
  filters.add(slider(settings,"Kulaklık ses gücü",Math.round(engine.outputGain*100),500,v->engine.outputGain=v/100f));
  filters.add(slider(settings,"Ek gürültü azaltma",engine.noiseReduction?Math.round(engine.noiseAmount*100):0,100,v->{engine.noiseAmount=v/100f;engine.noiseReduction=v>0;}));
  filters.add(slider(settings,"Konuşma netliği",engine.clarity?Math.round(engine.speechAmount*100):0,200,v->{engine.speechAmount=v/100f;engine.clarity=v>0;}));
  space(settings,6);settings.addView(heading("6 bant ekolayzır"));
  for(int j=0;j<6;j++){final int k=j;controls[j]=slider(settings,names[j],Math.round(engine.getGain(j)*100),200,v->engine.setGain(k,v/100f));}
  LinearLayout playback=card();
  recordsTitle=heading("Kayıtlar");recordsTitle.setContentDescription("Kayıtlar, açık kaydı kapat");
  recordsTitle.setMinHeight(dp(36));recordsTitle.setOnClickListener(v->closeSelectedRecording());playback.addView(recordsTitle);
  selectedFile=label("Kayıt seçilmedi",12,MUTED);selectedFile.setMaxLines(2);playback.addView(selectedFile);space(playback,4);
  progress=new SeekBar(this);progress.setMax(1);progress.setProgressTintList(ColorStateList.valueOf(BLUE));progress.setThumbTintList(ColorStateList.valueOf(BLUE));progress.setEnabled(false);progress.setContentDescription("Oynatma konumu");playback.addView(progress,new LinearLayout.LayoutParams(-1,dp(32)));
  progress.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
   public void onProgressChanged(SeekBar bar,int p,boolean user){if(user&&player!=null)try{player.seekTo(p);}catch(Exception ignored){}}
   public void onStartTrackingTouch(SeekBar bar){seeking=true;}public void onStopTrackingTouch(SeekBar bar){seeking=false;}
  });
  time=label("00:00 / 00:00",12,MUTED);time.setGravity(Gravity.CENTER);playback.addView(time);
  LinearLayout playRow=row();playback.addView(playRow);
  TextView openButton=button(playRow,"Kayıtları aç",BLUE,WHITE,()->showRecordings());openButton.setTextSize(12);
  stopButton=button(playRow,"Durdur",WHITE,INK,()->{if(player!=null)try{player.pause();player.seekTo(0);session.message="Oynatma durduruldu";}catch(Exception ignored){}refreshUi();});stopButton.setTextSize(12);
  playButton=button(playRow,"Oynat",BLUE_LIGHT,BLUE,()->{if(session.recorder!=null||session.starting){session.message="Önce kaydı durdurun";return;}if(player!=null)try{session.monitor(false);if(player.isPlaying()){player.pause();session.message="Oynatma duraklatıldı";}else{player.start();session.message="Kayıt oynatılıyor";}}catch(Exception e){session.message="Oynatma hatası";}refreshUi();});playButton.setTextSize(12);
  deleteButton=button(playRow,"Sil",WHITE,RED,()->deleteSelected());deleteButton.setTextSize(12);
  TextView sign=label("Muhammed Yusuf OLGUN",12,MUTED);sign.setGravity(Gravity.CENTER);root.addView(sign,new LinearLayout.LayoutParams(-1,dp(36)));
  refresh=new Runnable(){public void run(){refreshUi();handler.postDelayed(this,250);}};refreshUi();
  if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED&&!getPreferences(0).getBoolean("notificationAsked",false)){
   getPreferences(0).edit().putBoolean("notificationAsked",true).apply();requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},2);
  }
 }
 void refreshUi(){
  Mp3Recorder rec=session.recorder;
  String record=session.stopping?"Kaydediliyor…":rec!=null?"■ Kaydı durdur":session.starting?"Başlatılıyor…":"● Kaydet";
  if(!record.contentEquals(recordButton.getText())){recordButton.setText(record);recordButton.setBackground(bg(rec!=null?0xff991b1b:RED,0,9));}
  String listen=session.listening?"Dinlemeyi kapat":"Ses Dinle";
  if(!listen.contentEquals(listenButton.getText())){listenButton.setText(listen);listenButton.setBackground(bg(session.listening?0xff0f766e:BLUE,0,9));}
  String current=session.stopping?"Dosya tamamlanıyor…":rec!=null&&session.listening?rec.format()+" kayıt açık • Dinleme açık":session.message;
  formatButton.setText(session.encrypted?"Kayıt biçimi: Şifreli WAV • AES-256":session.wav?"Kayıt biçimi: WAV • Kayıpsız":"Kayıt biçimi: MP3 HD • 256 kbps");formatButton.setEnabled(rec==null&&!session.starting);formatButton.setAlpha(formatButton.isEnabled()?1f:.5f);
  if((session.listening||rec!=null)&&!engine.routingStatus.isEmpty())current+="\n"+engine.routingStatus;
  if(session.recovering)current="Şifreli kayıtlar doğrulanıyor…";status.setText(current);recordButton.setEnabled(!session.stopping&&!session.recovering&&!session.backupBusy);
  recordInfo.setText(rec!=null?"Kayıt süresi: "+fmt((int)Math.min(Integer.MAX_VALUE,rec.samples*1000/48000))+"  •  "+rec.format():session.lastRecording);
  boolean ready=player!=null;boolean canDelete=(selectedUri!=null||selectedPrivate!=null)&&session.recorder==null&&!session.starting&&!session.backupBusy;deleteButton.setEnabled(canDelete);deleteButton.setAlpha(canDelete?1f:.5f);progress.setEnabled(ready);playButton.setEnabled(ready);stopButton.setEnabled(ready);playButton.setAlpha(ready?1f:.5f);stopButton.setAlpha(ready?1f:.5f);
  if(!ready){progress.setProgress(0);time.setText("00:00 / 00:00");playButton.setText("Oynat");}else try{if(!seeking)progress.setProgress(player.getCurrentPosition());time.setText(fmt(player.getCurrentPosition())+" / "+fmt(player.getDuration()));playButton.setText(player.isPlaying()?"Duraklat":"Oynat");}catch(Exception ignored){}
 }
 String fmt(int ms){return String.format(Locale.ROOT,"%02d:%02d",ms/60000,ms/1000%60);}
 @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(r==1){boolean rec=pendingRecord;pendingRecord=false;if(g.length>0&&g[0]==PackageManager.PERMISSION_GRANTED){if(rec)beginRecording();else startListening();}else session.message="Mikrofon izni verilmedi";}}
 void startListening(){if(player!=null&&player.isPlaying())player.pause();session.monitor(true);session.message="Dinleme açık • Kulaklık kullanın";}
 boolean permission(){if(checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)return true;requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO},1);return false;}
 @Override protected void onActivityResult(int r,int c,Intent d){super.onActivityResult(r,c,d);
  if(r==80||r==81){
   if(c!=RESULT_OK||d==null||d.getData()==null){pendingBackup=null;return;}
   java.io.File file=pendingBackup;pendingBackup=null;
   if(r==80&&file==null){session.message="Kayıt yeniden seçilmeli";return;}
   backupPassword(d.getData(),r==80,file);return;
  }
  if(r==7&&c==RESULT_OK&&d!=null)try{releasePlayer();selectedPrivate=null;selectedUri=null;selectedName=null;player=MediaPlayer.create(this,d.getData());progress.setMax(player.getDuration());}catch(Exception e){Toast.makeText(this,"Dosya açılamadı",0).show();}}
 void chooseBackup(boolean export){
  if(session.backupBusy||session.recorder!=null||session.starting||session.recovering){session.message="Önce işlemi veya kaydı tamamlayın";return;}
  if(export&&selectedPrivate==null){session.message="Önce şifreli WAV kaydı seçin";return;}
  if(export)pendingBackup=selectedPrivate;
  Intent intent=new Intent(export?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT);
  intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType(export?"application/octet-stream":"*/*");
  intent.putExtra(Intent.EXTRA_LOCAL_ONLY,true);
  if(export)intent.putExtra(Intent.EXTRA_TITLE,selectedPrivate.getName()+".nsb");
  try{startActivityForResult(intent,export?80:81);}catch(Exception e){pendingBackup=null;session.message="Dosya seçici açılamadı";}
 }
 void backupPassword(android.net.Uri uri,boolean export,java.io.File file){
  if(session.backupBusy||session.recorder!=null||session.starting||session.recovering){session.message="Önce kaydı tamamlayın";return;}
  LinearLayout fields=column();fields.setPadding(dp(20),dp(8),dp(20),0);
  EditText pass=new EditText(this);pass.setSingleLine(true);pass.setHint("En az 12 karakter");pass.setInputType(129);fields.addView(pass);
  EditText confirm=new EditText(this);if(export){confirm.setSingleLine(true);confirm.setHint("Parolayı tekrar girin");confirm.setInputType(129);fields.addView(confirm);}
  AlertDialog dialog=new AlertDialog.Builder(this).setTitle(export?"Şifreli yedek oluştur":"Şifreli yedeği geri yükle")
   .setMessage(export?"Yalnızca yerel depolama seçin. Bu parola olmadan yedek açılamaz. Parolayı güvenli saklayın.":"Yedek doğrulanmadan kayıt listesine eklenmez.")
   .setView(fields).setNegativeButton("Vazgeç",null).setPositiveButton("Devam",null).create();
  dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
  dialog.show();
  dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
   if(pass.length()<12||(export&&!pass.getText().toString().contentEquals(confirm.getText()))){pass.setError("En az 12 karakter ve eşleşen parola gerekli");return;}
   char[] secret=new char[pass.length()];pass.getText().getChars(0,secret.length,secret,0);pass.setText("");confirm.setText("");dialog.dismiss();
   session.backupBusy=true;session.message="Şifreli yedek işleniyor…";
   new Thread(()->{
    String result;
    try{
     if(export){try(java.io.OutputStream out=getContentResolver().openOutputStream(uri,"wt")){if(out==null)throw new java.io.IOException("Dosya açılamadı");PrivateRecordings.exportBackup(file,out,secret);}result="Şifreli yedek kaydedildi";}
     else{try(java.io.InputStream in=getContentResolver().openInputStream(uri)){if(in==null)throw new java.io.IOException("Dosya açılamadı");PrivateRecordings.importBackup(getApplicationContext(),in,secret);}result="Yedek doğrulandı ve özel kayıtlara eklendi";}
    }catch(Exception e){result="Yedekleme başarısız: "+e.getMessage();}
    finally{java.util.Arrays.fill(secret,'\0');}
    String message=result;runOnUiThread(()->{session.backupBusy=false;session.message=message;});
   },"NetSesBackup").start();
  });
 }
 void closeSelectedRecording(){
  if(player==null&&selectedUri==null&&selectedPrivate==null&&selectedName==null)return;
  releasePlayer();selectedUri=null;selectedPrivate=null;selectedName=null;seeking=false;
  selectedFile.setText("Kayıt seçilmedi");progress.setMax(1);progress.setProgress(0);
  session.message="Açık kayıt kapatıldı";refreshUi();
 }
 void releasePlayer(){
  if(player!=null){player.release();player=null;}
  if(privateSource!=null){try{privateSource.close();}catch(Exception ignored){}privateSource=null;}
 }
 void deleteSelected(){
  final android.net.Uri uri=selectedUri;final java.io.File file=selectedPrivate;final String name=selectedName;
  if((uri==null&&file==null)||session.recorder!=null||session.starting||session.backupBusy)return;
  new AlertDialog.Builder(this).setTitle("Kaydı sil").setMessage(name+" kalıcı olarak silinsin mi?")
   .setNegativeButton("Vazgeç",null).setPositiveButton("Sil",(dialog,which)->{
     if(session.recorder!=null||session.starting||session.backupBusy||!java.util.Objects.equals(uri,selectedUri)||!java.util.Objects.equals(file,selectedPrivate))return;
     try{
      releasePlayer();
      if(file!=null){if(!file.delete())throw new IllegalStateException("Şifreli dosya silinemedi");}
      else if(getContentResolver().delete(uri,null,null)!=1)throw new IllegalStateException("Dosya silinemedi");
      selectedUri=null;selectedPrivate=null;selectedName=null;selectedFile.setText("Kayıt seçilmedi");session.message="Kayıt silindi";
      if(name!=null&&name.equals(session.lastRecording))session.lastRecording="Kayıt yok";
     }catch(Exception e){session.message="Silme hatası: "+e.getMessage();}
     refreshUi();
   }).show();
 }
 void showRecordings(){
  if(session.recovering){session.message="Şifreli kayıtlar doğrulanıyor";return;}
  if(session.recorder!=null||session.starting){session.message="Kayıtları açmak için önce kaydı durdurun";return;}
  java.util.ArrayList<String> names=new java.util.ArrayList<>();
  java.util.ArrayList<android.net.Uri> uris=new java.util.ArrayList<>();
  java.util.ArrayList<java.io.File> privateFiles=new java.util.ArrayList<>();
  try{
   java.io.File[] files=PrivateRecordings.list(this);
   java.util.Arrays.sort(files,(a,b)->Long.compare(b.lastModified(),a.lastModified()));
   for(java.io.File f:files){names.add("🔒 "+f.getName());uris.add(null);privateFiles.add(f);}
  }catch(Exception e){session.message="Şifreli kayıt listesi açılamadı";}
  android.net.Uri base=android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI;
  try(android.database.Cursor c=getContentResolver().query(base,new String[]{"_id","_display_name"},"relative_path LIKE ? AND is_pending=0",new String[]{"%Net Ses Kayıt%"},"date_added DESC")){
   if(c!=null)while(c.moveToNext()){
    String file=c.getString(1);
    if(file!=null&&(file.endsWith(".mp3")||file.endsWith(".wav"))){names.add(file);uris.add(ContentUris.withAppendedId(base,c.getLong(0)));privateFiles.add(null);}
   }
  }catch(Exception e){session.message=e.toString();}
  if(names.isEmpty()){new AlertDialog.Builder(this).setMessage("Görünür ses kaydı bulunamadı").setPositiveButton("Tamam",null).show();return;}
  new AlertDialog.Builder(this).setTitle("Ses Kayıtları").setItems(names.toArray(new String[0]),(d,i)->{
   try{
    if(session.recorder!=null||session.starting)return;
    releasePlayer();selectedUri=null;selectedPrivate=null;selectedName=null;selectedFile.setText("Kayıt seçilmedi");
    java.io.File f=privateFiles.get(i);
    if(f!=null){privateSource=PrivateRecordings.source(f);player=new MediaPlayer();player.setDataSource(privateSource);player.prepare();selectedPrivate=f;selectedName=f.getName();}
    else{player=MediaPlayer.create(this,uris.get(i));if(player==null)throw new Exception("Dosya açılamadı");selectedUri=uris.get(i);selectedName=names.get(i);}
    selectedFile.setText(names.get(i));progress.setMax(player.getDuration());session.message="Kayıt seçildi";refreshUi();
   }catch(Exception e){releasePlayer();selectedUri=null;selectedPrivate=null;selectedName=null;session.message="Kayıt açılamadı: "+e.getMessage();refreshUi();}
  }).show();
 } final boolean[] profiles=session.profiles;
 void profile(int i,boolean enabled){
  SoundProfiles.select(profiles,i,enabled);
  for(int k=0;k<profileButtons.length;k++)if(profileButtons[k]!=null){profileButtons[k].setSelected(profiles[k]);toggleStyle(profileButtons[k]);}
  int[] v=SoundProfiles.combine(profiles);
  for(int j=0;j<4;j++)filters.get(j).setProgress(v[j]);
  for(int j=0;j<6;j++)controls[j].setProgress(v[j+4]);
  session.applyProfileFlags();session.saveSettings(this);
  // Explicit controls keep ongoing monitoring and recording intact when profiles change.
  // Changing settings must not silently activate microphone.
  refreshUi();
 }
 void beginRecording(){
 if(checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){pendingRecord=true;permission();return;}
 if(session.starting || session.recorder!=null||session.recovering||session.backupBusy)return;
 try{if(player!=null&&player.isPlaying())player.pause();session.starting=true;session.message="Kayıt hazırlanıyor";startForegroundService(new Intent(this,RecordingService.class));}
 catch(Exception e){session.starting=false;session.message="Kayıt hatası: "+e.getMessage();}
 }
 void finishRecording(){if(session.service!=null)session.service.end();}
 Runnable refresh;
 @Override protected void onStart(){super.onStart();if(refresh!=null)handler.post(refresh);}
 @Override protected void onStop(){handler.removeCallbacksAndMessages(null);super.onStop();session.saveSettings(this);session.monitor(false);if(player!=null)player.pause();if(session.recorder==null&&!session.starting&&session.message.startsWith("Dinleme açık"))session.message="Dinleme kapalı";}
 @Override protected void onDestroy(){handler.removeCallbacksAndMessages(null);releasePlayer();super.onDestroy();}
}



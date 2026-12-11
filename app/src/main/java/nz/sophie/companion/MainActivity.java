package nz.sophie.companion;
import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.widget.*;
import android.view.View;
import java.io.*;
public class MainActivity extends Activity {
 private SophieArtwork artwork; private com.pheelicks.visualizer.VisualizerView waveform; private android.graphics.Paint wavePaint; private Button albaImport, albaTest; private Button button, download, importVoice, textButton, testButton; private TextView status, micStatus, transcript; private OfflineVoice voice; private LocalBrain local; private ConversationEngine engine; private final java.util.concurrent.ExecutorService worker=java.util.concurrent.Executors.newSingleThreadExecutor(); private boolean busy; private boolean handsFree, awaitingSpeech, wakePending; private Button handsButton;
 private File brain(){return new File(getFilesDir(),"brain.gguf");}
 private void waveState(int color){if(waveform==null)return;wavePaint.setColor(color);byte[] b=new byte[128];java.util.Arrays.fill(b,(byte)128);waveform.updateVisualizer(b);}
 public void onCreate(Bundle b){super.onCreate(b); LinearLayout l=new LinearLayout(this); l.setOrientation(1); l.setGravity(17); l.setPadding(32,32,32,32); status=new TextView(this); status.setTextSize(24); button=new Button(this); l.addView(status); waveform=new com.pheelicks.visualizer.VisualizerView(this);waveform.setBackgroundColor(0xff101820);wavePaint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);wavePaint.setColor(0xff38bdf8);wavePaint.setStrokeWidth(3f);waveform.addRenderer(new com.pheelicks.visualizer.renderer.CircleRenderer(wavePaint));int waveSize=(int)(180*getResources().getDisplayMetrics().density);l.addView(waveform,new LinearLayout.LayoutParams(waveSize,waveSize));byte[] idleWave=new byte[128];java.util.Arrays.fill(idleWave,(byte)128);waveform.updateVisualizer(idleWave); micStatus=new TextView(this); micStatus.setText("Mic off"); micStatus.setTextSize(18); l.addView(micStatus); transcript=new TextView(this); transcript.setTextSize(18); l.addView(transcript); l.addView(button); download=new Button(this); download.setText("Download brain (about 500 MB)"); l.addView(download); download.setOnClickListener(v->new android.app.AlertDialog.Builder(this).setTitle("Download Sophie’s brain?").setMessage("One-time download. Wi-Fi recommended.").setPositiveButton("Download",(d,w)->downloadBrain()).setNegativeButton("Cancel",null).show()); importVoice=new Button(this); importVoice.setText("Import speech recognition (Vosk)"); l.addView(importVoice); importVoice.setOnClickListener(v->{if(busy)return; Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT); i.setType("*/*"); i.addCategory(Intent.CATEGORY_OPENABLE); startActivityForResult(i,3);}); albaImport=new Button(this); albaImport.setText("Import speaking voice (Piper)"); l.addView(albaImport); albaImport.setOnClickListener(v->{if(busy||awaitingSpeech)return; Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT); i.setType("*/*"); i.addCategory(Intent.CATEGORY_OPENABLE); i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true); startActivityForResult(i,4);}); albaTest=new Button(this);albaTest.setText("Test Alba voice");l.addView(albaTest);albaTest.setOnClickListener(v->{if(busy||awaitingSpeech)return;busy=true;refresh();status.setText("Testing Alba offline…");voice.testAlba(message->{if(!isDestroyed())finishTurn(message);});});textButton=new Button(this);textButton.setText("Text to Sophie");l.addView(textButton);textButton.setOnClickListener(v->textPrompt());testButton=new Button(this);testButton.setText("Test AI Brain");l.addView(testButton);testButton.setOnClickListener(v->textTurn("Say hello.",true));android.widget.ScrollView scroll=new android.widget.ScrollView(this);scroll.addView(l);setContentView(scroll); android.widget.ImageView portrait=new android.widget.ImageView(this);portrait.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);int portraitSize=(int)(112*getResources().getDisplayMetrics().density);l.addView(portrait,1,new LinearLayout.LayoutParams(portraitSize,portraitSize));artwork=new SophieArtwork(this,scroll,portrait);artwork.start(); Button themes=new Button(this);themes.setText("Themes");l.addView(themes);themes.setOnClickListener(v->showThemes()); handsButton=new Button(this);handsButton.setText("Enable hands-free");l.addView(handsButton);handsButton.setOnClickListener(v->{handsFree=!handsFree;wakePending=handsFree;handsButton.setText(handsFree?"Disable hands-free":"Enable hands-free");if(handsFree&&!busy&&!awaitingSpeech)talk();});Button exportBackup=new Button(this);exportBackup.setText("Export conversation backup");l.addView(exportBackup);exportBackup.setOnClickListener(v->{if(busy||awaitingSpeech)return;Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.setType("application/json");i.addCategory(Intent.CATEGORY_OPENABLE);i.putExtra(Intent.EXTRA_TITLE,"sophie-backup.json");startActivityForResult(i,5);});
 Button restoreBackup=new Button(this);restoreBackup.setText("Restore conversation backup");l.addView(restoreBackup);restoreBackup.setOnClickListener(v->{if(busy||awaitingSpeech)return;new android.app.AlertDialog.Builder(this).setTitle("Replace conversation history?").setMessage("Export your current history first. Restore replaces it.").setPositiveButton("Choose backup",(d,w)->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("application/json");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,6);}).setNegativeButton("Cancel",null).show();});
 voice=new OfflineVoice(this);voice.setWaveform(bytes->runOnUiThread(()->{if(!isDestroyed()){wavePaint.setColor(0xff22c55e);waveform.updateVisualizer(bytes);}}));voice.setSpeechListener(new android.speech.tts.UtteranceProgressListener(){public void onStart(String id){runOnUiThread(()->{if(!isDestroyed())waveState(0xff22c55e);});} public void onDone(String id){if(!"sophie-end".equals(id)&&!"sophie".equals(id))return;runOnUiThread(()->{awaitingSpeech=false;refresh();waveState(0xff64748b);if(handsFree&&!busy&&!isDestroyed()){wakePending=false;talk();}});}public void onError(String id){if(!"sophie-end".equals(id)&&!"sophie".equals(id))return;runOnUiThread(()->{awaitingSpeech=false;refresh();if(handsFree&&!busy&&!isDestroyed()){wakePending=true;talk();}});}}); refresh(); if(brain().isFile())worker.execute(()->{try{if(local==null)local=new LocalBrain(brain());}catch(Exception | LinkageError ignored){}});}
 private void showThemes(){
  LinearLayout gallery=new LinearLayout(this);gallery.setOrientation(1);gallery.setPadding(24,16,24,16);
  ImageView preview=new ImageView(this);preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
  android.graphics.Bitmap bitmap=artwork.preview();if(bitmap!=null)preview.setImageBitmap(bitmap);else preview.setImageResource(android.R.drawable.ic_menu_gallery);
  gallery.addView(preview,new LinearLayout.LayoutParams(-1,(int)(160*getResources().getDisplayMetrics().density)));
  Button classic=new Button(this);classic.setText(artwork.installed()?"Classic Sophie — installed":"Classic Sophie — download");gallery.addView(classic);
  TextView result=new TextView(this);gallery.addView(result);
  View.OnClickListener choose=v->{classic.setEnabled(false);preview.setEnabled(false);result.setText("Applying theme…");artwork.select(message->{result.setText(message);classic.setText(artwork.installed()?"Classic Sophie — installed":"Classic Sophie — download");classic.setEnabled(true);preview.setEnabled(true);});};
  classic.setOnClickListener(choose);preview.setOnClickListener(choose);
  new android.app.AlertDialog.Builder(this).setTitle("Themes").setView(gallery).setPositiveButton("Close",null).show();
 }
 private boolean voiceReady(){return new File(getFilesDir(),"voice-model/"+VoiceModel.NAME+"/.ready").isFile();}
 private void refresh(){albaTest.setEnabled(!busy&&!awaitingSpeech);albaImport.setEnabled(!busy&&!awaitingSpeech);importVoice.setEnabled(!busy&&!voiceReady());importVoice.setText(voiceReady()?"Speech recognition installed":"Import speech recognition (Vosk)");boolean ready=brain().isFile();textButton.setEnabled(ready&&!busy);testButton.setEnabled(ready&&!busy); status.setText(ready?"Sophie • Brain stored":"Sophie Companion"); button.setText(ready?"Talk to Sophie":"Select AI brain"); button.setEnabled(!busy); download.setVisibility(ready?android.view.View.GONE:android.view.View.VISIBLE); download.setEnabled(!busy); button.setOnClickListener(v->{if(ready){talk();return;} Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,1);});}
 protected void onActivityResult(int r,int c,Intent d){super.onActivityResult(r,c,d);if(r==5||r==6){if(c==RESULT_OK&&d!=null&&d.getData()!=null&&!busy&&!awaitingSpeech)backupFile(d.getData(),r==6);return;}if(r==4){if(c==RESULT_OK&&d!=null&&!busy)importPiper(d);return;}if(r==3&&c==RESULT_OK&&d!=null&&d.getData()!=null&&!busy){busy=true;button.setEnabled(false);download.setEnabled(false);importVoice.setEnabled(false);status.setText("Installing offline voice…");worker.execute(()->{try(InputStream in=getContentResolver().openInputStream(d.getData())){if(in==null)throw new IOException("Cannot open ZIP");VoiceModel.install(this,in);runOnUiThread(()->finishTurn("Offline voice installed"));}catch(Exception e){runOnUiThread(()->finishTurn("Voice import failed: "+e.getMessage()));}});return;}if(r!=1||c!=RESULT_OK||d==null)return;busy=true;button.setEnabled(false);download.setEnabled(false);status.setText("Importing brain…");new Thread(()->{File tmp=new File(getFilesDir(),"brain.tmp");try(InputStream in=getContentResolver().openInputStream(d.getData());OutputStream out=new FileOutputStream(tmp)){byte[] h=new byte[4];new DataInputStream(in).readFully(h);if(h[0]!=71||h[1]!=71||h[2]!=85||h[3]!=70)throw new IOException("Not a GGUF model");out.write(h);byte[] buf=new byte[65536];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);out.close();if(!tmp.renameTo(brain()))throw new IOException("Cannot save model");runOnUiThread(()->finishTurn("Sophie • Brain stored"));}catch(Exception e){tmp.delete();runOnUiThread(()->{finishTurn("Import failed: "+e.getMessage());});}}).start();}
 private void backupFile(android.net.Uri uri,boolean restore){
  busy=true;refresh();status.setText(restore?"Restoring backup…":"Exporting backup…");
  worker.execute(()->{try{
   android.util.AtomicFile file=new android.util.AtomicFile(new File(getFilesDir(),"memory.json"));
   if(restore){
    java.io.ByteArrayOutputStream bytes=new java.io.ByteArrayOutputStream();
    try(InputStream in=getContentResolver().openInputStream(uri)){if(in==null)throw new IOException("Cannot open backup");byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){if(bytes.size()+n>20000000)throw new IOException("Backup too large");bytes.write(buf,0,n);}}
    org.json.JSONObject backup=new org.json.JSONObject(bytes.toString("UTF-8"));if(backup.getInt("version")!=1)throw new IOException("Unsupported backup version");
    org.json.JSONArray history=backup.getJSONArray("history");
    for(int i=0;i<history.length();i++){org.json.JSONObject entry=history.getJSONObject(i);entry.getString("user");entry.getString("assistant");entry.getLong("time");}
    FileOutputStream out=file.startWrite();try{out.write(history.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));file.finishWrite(out);}catch(Exception e){file.failWrite(out);throw e;}
    engine=null;
   }else{
    org.json.JSONObject backup=new org.json.JSONObject().put("version",1).put("history",new ConversationMemory(this).read()).put("settings",new org.json.JSONObject().put("handsFree",false));
    try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){if(out==null)throw new IOException("Cannot write backup");out.write(backup.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));}
   }
   runOnUiThread(()->finishTurn(restore?"Conversation history restored":"Backup exported — keep it private"));
  }catch(Exception e){runOnUiThread(()->finishTurn("Backup error: "+e.getMessage()));}});
 }
 private void importPiper(Intent d){
 java.util.ArrayList<android.net.Uri> uris=new java.util.ArrayList<>();
 if(d.getClipData()!=null){for(int i=0;i<d.getClipData().getItemCount();i++)uris.add(d.getClipData().getItemAt(i).getUri());}else if(d.getData()!=null)uris.add(d.getData());
 busy=true;refresh();status.setText("Importing Piper voice files…");
 worker.execute(()->{try{
 File dir=new File(getFilesDir(),"piper-import");if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Cannot create voice folder");
 for(android.net.Uri uri:uris){String name=null;try(android.database.Cursor cur=getContentResolver().query(uri,new String[]{android.provider.OpenableColumns.DISPLAY_NAME},null,null,null)){if(cur!=null&&cur.moveToFirst())name=cur.getString(0);}
 if(name==null||!name.equals(new File(name).getName())||!(name.endsWith(".onnx")||name.endsWith(".onnx.json")))throw new IOException("Select Piper .onnx and .onnx.json files");
 File tmp=File.createTempFile("voice-", ".tmp",dir);try{try(InputStream in=getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(tmp)){if(in==null)throw new IOException("Cannot open voice");byte[] buf=new byte[65536];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);}if(!tmp.renameTo(new File(dir,name)))throw new IOException("Cannot save voice");}finally{tmp.delete();}
 }
 File[] configs=dir.listFiles((folder,name)->name.endsWith(".onnx.json"));
 int mapped=0;
 if(configs!=null)for(File config:configs){
  String base=config.getName().substring(0,config.getName().length()-5);
  if(!new File(dir,base).isFile())continue;
  org.json.JSONObject json=new org.json.JSONObject(new String(java.nio.file.Files.readAllBytes(config.toPath()),java.nio.charset.StandardCharsets.UTF_8));
  org.json.JSONObject map=json.getJSONObject("phoneme_id_map");
  java.util.TreeMap<Integer,String> tokens=new java.util.TreeMap<>();
  java.util.Iterator<String> keys=map.keys();
  while(keys.hasNext()){
   String token=keys.next();org.json.JSONArray ids=map.getJSONArray(token);
   if(ids.length()!=1)throw new IOException("Unsupported Piper token mapping: "+token);
   int id=ids.getInt(0);
   if(id<0||token.isEmpty()||token.contains("\n")||token.contains("\r")||tokens.put(id,token)!=null)throw new IOException("Invalid Piper token mapping");
  }
  if(tokens.isEmpty()||!map.has("_")||!map.has("^")||!map.has("$"))throw new IOException("Incomplete Piper token mapping");
  File output=new File(dir,base+".tokens.txt");
  File temp=File.createTempFile("tokens-", ".tmp",dir);
  try{
   try(java.io.BufferedWriter writer=java.nio.file.Files.newBufferedWriter(temp.toPath(),java.nio.charset.StandardCharsets.UTF_8)){
    for(java.util.Map.Entry<Integer,String> entry:tokens.entrySet()){writer.write(entry.getValue()+" "+entry.getKey());writer.newLine();}
   }
   java.nio.file.Files.move(temp.toPath(),output.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
  }finally{temp.delete();}
  mapped++;
 }
 final int count=mapped;
 runOnUiThread(()->finishTurn(count>0?"Piper voice imported. Use Test Alba voice to verify playback.":"Piper files saved. Import matching ONNX and JSON files."));
 }catch(Exception e){runOnUiThread(()->finishTurn("Voice import failed: "+e.getMessage()));}});
 }
 private void downloadBrain(){
  if(busy||brain().isFile())return;
  busy=true;button.setEnabled(false);download.setEnabled(false);status.setText("Downloading brain…");
  worker.execute(()->{
   File tmp=new File(getFilesDir(),"brain.download"); java.net.HttpURLConnection conn=null;
   try{
    conn=(java.net.HttpURLConnection)new java.net.URL("https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF/resolve/main/qwen2.5-0.5b-instruct-q4_k_m.gguf?download=true").openConnection();
    conn.setConnectTimeout(30000);conn.setReadTimeout(60000);
    if(conn.getResponseCode()!=200)throw new IOException("HTTP "+conn.getResponseCode());
    long total=conn.getContentLengthLong(), done=0; int last=-1;
    if(total>0 && getFilesDir().getUsableSpace()<total+10485760L)throw new IOException("Not enough storage");
    try(DataInputStream in=new DataInputStream(conn.getInputStream());FileOutputStream out=new FileOutputStream(tmp)){
     byte[] h=new byte[4];in.readFully(h);if(h[0]!=71||h[1]!=71||h[2]!=85||h[3]!=70)throw new IOException("Invalid model");
     out.write(h);done=4;byte[] buf=new byte[65536];int n;
     while((n=in.read(buf))!=-1){if(isDestroyed())throw new IOException("Download interrupted");out.write(buf,0,n);done+=n;int percent=total>0?(int)(done*100/total):(int)(done/1048576);if(percent!=last){last=percent;final String progress=total>0?percent+"%":percent+" MB";runOnUiThread(()->{if(!isDestroyed())status.setText("Downloading brain: "+progress);});}}
     if((total>0&&done!=total)||done<100000000L)throw new IOException("Incomplete model");out.getFD().sync();
    }
    if(!tmp.renameTo(brain()))throw new IOException("Cannot save model");
    runOnUiThread(()->finishTurn("Sophie • Brain stored"));
   }catch(Exception e){tmp.delete();runOnUiThread(()->finishTurn("Download failed: "+e.getMessage()));}
   finally{if(conn!=null)conn.disconnect();}
  });
 }
 private void textPrompt(){
  if(busy||!brain().isFile())return;
  EditText input=new EditText(this);input.setHint("Message");
  new android.app.AlertDialog.Builder(this).setTitle("Text to Sophie").setView(input).setPositiveButton("Send",(d,w)->{String q=input.getText().toString().trim();if(!q.isEmpty())textTurn(q,false);}).setNegativeButton("Cancel",null).show();
 }
 private void textTurn(String question,boolean test){
  if(busy||!brain().isFile())return;
  busy=true;refresh();status.setText("Loading AI brain…");if(artwork!=null)artwork.expression("thoughtful");waveState(0xffa855f7);
  final long started=android.os.SystemClock.elapsedRealtime();
  final android.os.Handler timer=new android.os.Handler(android.os.Looper.getMainLooper());
  final Runnable slow=()->{if(!isDestroyed()&&busy)status.setText("AI still running after 60 seconds. If stuck, restart Sophie.");};
  timer.postDelayed(slow,60000);
  worker.execute(()->{
   String stage="model loading";
   try{
    if(local==null)local=new LocalBrain(brain());
    stage="text generation";
    runOnUiThread(()->{if(!isDestroyed())status.setText("Brain loaded. Generating text…");waveState(0xffa855f7);});
    String answer;
    if(test){answer=local.generate("<|im_start|>user\nSay hello.<|im_end|>\n<|im_start|>assistant\n");}
    else{if(engine==null)engine=new ConversationEngine(local,new ConversationMemory(MainActivity.this));answer=engine.reply(question);}
    if(answer==null||answer.trim().isEmpty())throw new IllegalStateException("Empty response");
    final String result=answer.trim();
    final long elapsed=android.os.SystemClock.elapsedRealtime()-started;
    runOnUiThread(()->{timer.removeCallbacks(slow);if(artwork!=null)artwork.dialogue(result);finishTurn((test?"Brain test passed: ":"Sophie: ")+result+"\nAI: "+elapsed+" ms");});
   }catch(Exception | LinkageError e){
    final String error="AI error during "+stage+": "+e.toString();
    runOnUiThread(()->{timer.removeCallbacks(slow);finishTurn(error);});
   }
  });
 }
 private void talk(){
  if(busy||awaitingSpeech)return;
  if(!voiceReady()){status.setText("Import Offline Voice Model first");return;}
  if(checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=android.content.pm.PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO},2);return;}
  final long listenStarted=android.os.SystemClock.elapsedRealtime();
  busy=true;refresh();status.setText("Starting microphone…"); transcript.setText("");
  try{voice.listen(new OfflineVoice.Listener(){
   public void listening(){if(isDestroyed())return;micStatus.setText("● MIC ON — Listening");micStatus.setTextColor(0xff16803c);status.setText("Listening…");if(artwork!=null)artwork.expression("listening");waveState(0xff38bdf8);}
   public void partial(String text){if(!isDestroyed()&&!(handsFree&&wakePending))transcript.setText("You: "+text);}
   public void error(String message){finishTurn(message);if(handsFree&&message.equals("No speech recognized")&&!isDestroyed()){wakePending=true;talk();}}
   public void heard(String text){
    if(handsFree&&(text.trim().equalsIgnoreCase("stop listening")||text.trim().equalsIgnoreCase("sophie stop"))){handsFree=false;wakePending=false;handsButton.setText("Enable hands-free");finishTurn("Hands-free off");return;}
    if(handsFree&&wakePending){String normalized=text.toLowerCase(java.util.Locale.ROOT).trim();if(!normalized.matches("^(hey|hi|okay|ok) (sophie|sophy|sofi|sophia|sofie)( .*)?$")){finishTurn("Waiting for Hey Sophie");talk();return;}wakePending=false;text=text.replaceFirst("(?i)^(hey|hi|okay|ok) (sophie|sophy|sofi|sophia|sofie)\\s*","").trim();if(text.isEmpty()){finishTurn("Sophie is listening");talk();return;}}
    final String question=text;
    if(handsFree){String lower=text.toLowerCase(java.util.Locale.ROOT);if(lower.equals("stop listening")||lower.equals("sophie stop")){handsFree=false;handsButton.setText("Enable hands-free");finishTurn("Hands-free off");return;}} final long heardAt=android.os.SystemClock.elapsedRealtime();
    micStatus.setText("Mic off");micStatus.setTextColor(status.getCurrentTextColor());transcript.setText("You: "+text);status.setText("Thinking…");if(artwork!=null)artwork.expression("thoughtful");
    worker.execute(()->{
     try{
      if(engine==null){if(local==null)local=new LocalBrain(brain());engine=new ConversationEngine(local,new ConversationMemory(MainActivity.this));}
      java.util.concurrent.atomic.AtomicInteger chunks=new java.util.concurrent.atomic.AtomicInteger();
      String answer=engine.reply(question,part->runOnUiThread(()->{if(!isDestroyed()&&!part.trim().isEmpty()){awaitingSpeech=true;voice.queueSpeech(part,"chunk-"+chunks.incrementAndGet());}}));
      final long generatedAt=android.os.SystemClock.elapsedRealtime();
      runOnUiThread(()->{if(!isDestroyed()){if(artwork!=null)artwork.dialogue(answer);awaitingSpeech=true;boolean spoken=chunks.get()>0?voice.speechEnd():voice.speak(answer);if(!spoken)awaitingSpeech=false;finishTurn((spoken?"Sophie":"Offline voice unavailable")+"\nListening: "+(heardAt-listenStarted)+" ms; AI: "+(generatedAt-heardAt)+" ms; speech dispatch: "+(android.os.SystemClock.elapsedRealtime()-generatedAt)+" ms");if(!spoken&&handsFree){wakePending=true;talk();}}});
     }catch(Exception | LinkageError e){runOnUiThread(()->finishTurn("Brain error: "+e.getMessage()));}
    });
   }
  });}catch(RuntimeException e){finishTurn("Microphone unavailable: "+e.getMessage());}
 }
 private void finishTurn(String message){if(isDestroyed())return;busy=false;refresh();micStatus.setText("Mic off");micStatus.setTextColor(status.getCurrentTextColor());status.setText(message);}
 @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(r==2&&g.length>0&&g[0]==android.content.pm.PackageManager.PERMISSION_GRANTED)talk();}
 @Override protected void onDestroy(){if(artwork!=null)artwork.close();if(voice!=null)voice.close();worker.execute(()->{if(local!=null)local.close();});worker.shutdown();super.onDestroy();}
}

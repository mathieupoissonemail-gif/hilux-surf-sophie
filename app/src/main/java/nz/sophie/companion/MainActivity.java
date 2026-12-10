package nz.sophie.companion;
import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.widget.*;
import java.io.*;
public class MainActivity extends Activity {
 private Button button, download, importVoice; private TextView status; private OfflineVoice voice; private LocalBrain local; private ConversationEngine engine; private final java.util.concurrent.ExecutorService worker=java.util.concurrent.Executors.newSingleThreadExecutor(); private boolean busy;
 private File brain(){return new File(getFilesDir(),"brain.gguf");}
 public void onCreate(Bundle b){super.onCreate(b); LinearLayout l=new LinearLayout(this); l.setOrientation(1); l.setGravity(17); l.setPadding(32,32,32,32); status=new TextView(this); status.setTextSize(24); button=new Button(this); l.addView(status); l.addView(button); download=new Button(this); download.setText("Download brain (about 500 MB)"); l.addView(download); download.setOnClickListener(v->new android.app.AlertDialog.Builder(this).setTitle("Download Sophie’s brain?").setMessage("One-time download. Wi-Fi recommended.").setPositiveButton("Download",(d,w)->downloadBrain()).setNegativeButton("Cancel",null).show()); importVoice=new Button(this); importVoice.setText("Import Offline Voice Model"); l.addView(importVoice); importVoice.setOnClickListener(v->{if(busy)return; Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT); i.setType("*/*"); i.addCategory(Intent.CATEGORY_OPENABLE); startActivityForResult(i,3);}); setContentView(l); voice=new OfflineVoice(this); refresh();}
 private boolean voiceReady(){return new File(getFilesDir(),"voice-model/"+VoiceModel.NAME+"/.ready").isFile();}
 private void refresh(){importVoice.setEnabled(!busy&&!voiceReady());importVoice.setText(voiceReady()?"Offline Voice Installed":"Import Offline Voice Model");boolean ready=brain().isFile(); status.setText(ready?"Sophie • Brain stored":"Sophie Companion"); button.setText(ready?"Talk to Sophie":"Select AI brain"); button.setEnabled(!busy); download.setVisibility(ready?android.view.View.GONE:android.view.View.VISIBLE); download.setEnabled(!busy); button.setOnClickListener(v->{if(ready){talk();return;} Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,1);});}
 protected void onActivityResult(int r,int c,Intent d){super.onActivityResult(r,c,d);if(r==3&&c==RESULT_OK&&d!=null&&d.getData()!=null&&!busy){busy=true;button.setEnabled(false);download.setEnabled(false);importVoice.setEnabled(false);status.setText("Installing offline voice…");worker.execute(()->{try(InputStream in=getContentResolver().openInputStream(d.getData())){if(in==null)throw new IOException("Cannot open ZIP");VoiceModel.install(this,in);runOnUiThread(()->finishTurn("Offline voice installed"));}catch(Exception e){runOnUiThread(()->finishTurn("Voice import failed: "+e.getMessage()));}});return;}if(r!=1||c!=RESULT_OK||d==null)return;busy=true;button.setEnabled(false);download.setEnabled(false);status.setText("Importing brain…");new Thread(()->{File tmp=new File(getFilesDir(),"brain.tmp");try(InputStream in=getContentResolver().openInputStream(d.getData());OutputStream out=new FileOutputStream(tmp)){byte[] h=new byte[4];new DataInputStream(in).readFully(h);if(h[0]!=71||h[1]!=71||h[2]!=85||h[3]!=70)throw new IOException("Not a GGUF model");out.write(h);byte[] buf=new byte[65536];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);out.close();if(!tmp.renameTo(brain()))throw new IOException("Cannot save model");runOnUiThread(()->finishTurn("Sophie • Brain stored"));}catch(Exception e){tmp.delete();runOnUiThread(()->{finishTurn("Import failed: "+e.getMessage());});}}).start();}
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
 private void talk(){
  if(busy)return;
  if(!voiceReady()){status.setText("Import Offline Voice Model first");return;}
  if(checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=android.content.pm.PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO},2);return;}
  busy=true;button.setEnabled(false);status.setText(new File(getFilesDir(),"voice-model/vosk-model-small-en-us-0.15/.ready").isFile()?"Listening…":"Import Offline Voice Model first");
  try{voice.listen(new OfflineVoice.Listener(){
   public void error(String message){finishTurn(message);}
   public void heard(String text){
    status.setText("Thinking…");
    worker.execute(()->{
     try{
      if(engine==null){local=new LocalBrain(brain());engine=new ConversationEngine(local,new ConversationMemory(MainActivity.this));}
      String answer=engine.reply(text);
      runOnUiThread(()->{if(!isDestroyed()){boolean spoken=voice.speak(answer);finishTurn(spoken?"Sophie":"Offline voice unavailable");}});
     }catch(Exception | LinkageError e){runOnUiThread(()->finishTurn("Brain error: "+e.getMessage()));}
    });
   }
  });}catch(RuntimeException e){finishTurn("Microphone unavailable: "+e.getMessage());}
 }
 private void finishTurn(String message){if(isDestroyed())return;busy=false;refresh();status.setText(message);}
 @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(r==2&&g.length>0&&g[0]==android.content.pm.PackageManager.PERMISSION_GRANTED)talk();}
 @Override protected void onDestroy(){if(voice!=null)voice.close();worker.execute(()->{if(local!=null)local.close();});worker.shutdown();super.onDestroy();}
}

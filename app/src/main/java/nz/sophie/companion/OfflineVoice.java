package nz.sophie.companion;

import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.speech.*;
import android.speech.tts.*;
import java.util.ArrayList;
import java.util.Locale;

public final class OfflineVoice implements AutoCloseable {
 public interface Listener { void heard(String text); void error(String message); default void listening() {} default void partial(String text) {} }
 private final Context context;
 private volatile java.util.function.Consumer<byte[]> waveform;
 public void setWaveform(java.util.function.Consumer<byte[]> listener){waveform=listener;}
 private void emitWave(byte[] data){java.util.function.Consumer<byte[]> sink=waveform;if(sink!=null&&!closed)sink.accept(data);}
 private void emitPcm(float[] samples,int offset,int count){byte[] b=new byte[128];for(int i=0;i<b.length;i++){int j=Math.min(samples.length-1,offset+i*Math.max(1,count)/b.length);b[i]=(byte)(128+Math.round(127*Math.max(-1f,Math.min(1f,samples[j]))));}emitWave(b);}
 private void emitSilence(){byte[] b=new byte[128];java.util.Arrays.fill(b,(byte)128);emitWave(b);}
 private org.vosk.Model model;
 private org.vosk.android.SpeechService service;
 private final java.util.concurrent.ExecutorService loader=java.util.concurrent.Executors.newSingleThreadExecutor();
 private final android.os.Handler ui=new android.os.Handler(android.os.Looper.getMainLooper());
 private TextToSpeech tts;
 private final java.util.concurrent.ExecutorService speechWorker=java.util.concurrent.Executors.newSingleThreadExecutor();
 private AlbaEngine alba;
 private volatile UtteranceProgressListener speechListener;
 private boolean albaTurn;
 private boolean albaFailed;
 private boolean backupFailed;
 private final java.util.concurrent.ConcurrentHashMap<String,java.util.concurrent.CompletableFuture<Boolean>> backupWait=new java.util.concurrent.ConcurrentHashMap<>();
 private boolean backup(String text) {
  if(!ready||closed)return false;
  String id="backup-"+java.util.UUID.randomUUID();
  java.util.concurrent.CompletableFuture<Boolean> done=new java.util.concurrent.CompletableFuture<>();
  backupWait.put(id,done);
  try {
   if(tts.speak(text,TextToSpeech.QUEUE_ADD,null,id)!=TextToSpeech.SUCCESS)return false;
   return done.get(120,java.util.concurrent.TimeUnit.SECONDS);
  }catch(Exception e){return false;}finally{backupWait.remove(id);}
 }
 public void testAlba(java.util.function.Consumer<String> result){
  if(closed)return;
  speechWorker.execute(()->{
   String message;
   try(AlbaEngine test=AlbaEngine.open(context)){
    test.play("Hello, I am Sophie. This is the offline Alba voice test.",this::emitPcm);
    message="Alba playback completed. Confirm you heard the voice.";
   }catch(Exception | LinkageError e){message="Alba test failed: "+e.toString();android.util.Log.e("Sophie",message,e);}
   finally{emitSilence();}
   final String outcome=message;
   ui.post(()->{if(!closed)result.accept(outcome);});
  });
 }
 private boolean hasAlba(){java.io.File dir=new java.io.File(context.getFilesDir(),"piper-import");java.io.File[] files=dir.listFiles((d,n)->n.toLowerCase(Locale.ROOT).contains("alba")&&n.endsWith(".onnx")&&new java.io.File(d,n+".tokens.txt").isFile());return files!=null&&files.length>0;}
 private boolean enqueueAlba(String text,String id,boolean end){
  if(closed)return false;
  speechWorker.execute(()->{
   if(closed)return;
   try{
    if(!end){
     if(albaFailed)throw new java.io.IOException("Alba unavailable");
     if(alba==null)alba=AlbaEngine.open(context);
     alba.play(text,this::emitPcm);
    }
   }catch(Exception | LinkageError e){albaFailed=true;android.util.Log.e("Sophie","Alba playback failed",e);}
   if(!end&&albaFailed&&!closed){if(!backup(text))backupFailed=true;}

   if(end||"sophie".equals(id)){emitSilence();
    boolean failed=backupFailed;albaFailed=false;backupFailed=false;
    ui.post(()->{if(!closed&&speechListener!=null){if(failed)speechListener.onError(id);else speechListener.onDone(id);}});
   }
  });
  return true;
 }
 private volatile boolean ready; private volatile boolean closed;
 public OfflineVoice(Context context) {
  this.context=context;
  tts=new TextToSpeech(context, status -> {
   if(closed || status!=TextToSpeech.SUCCESS) return;
   Voice best=null;
   if(tts.getVoices()!=null) for(Voice v:tts.getVoices()){
    if(!v.isNetworkConnectionRequired() && v.getLocale().getLanguage().equals("en") &&
       (best==null || v.getQuality()>best.getQuality())) best=v;
   }
   ready=best!=null && tts.setVoice(best)==TextToSpeech.SUCCESS;
  });
 }
 public void setSpeechListener(UtteranceProgressListener listener) { speechListener=listener;if(tts!=null)tts.setOnUtteranceProgressListener(new UtteranceProgressListener(){
  public void onAudioAvailable(String id,byte[] audio){ /* PCM callback is synthesis-time, not playback-time; use session capture separately. */ }
  public void onStart(String id){if(!id.startsWith("backup-")&&speechListener!=null)speechListener.onStart(id);}
  public void onDone(String id){if(id.startsWith("backup-")){java.util.concurrent.CompletableFuture<Boolean> f=backupWait.get(id);if(f!=null)f.complete(true);}else if(speechListener!=null)speechListener.onDone(id);}
  public void onError(String id){if(id.startsWith("backup-")){java.util.concurrent.CompletableFuture<Boolean> f=backupWait.get(id);if(f!=null)f.complete(false);}else if(speechListener!=null)speechListener.onError(id);}
  public void onStop(String id,boolean interrupted){onError(id);}
 }); }
 public boolean queueSpeech(String text,String id){
  if(closed)return false;
  if("chunk-1".equals(id))albaTurn=hasAlba();
  if(albaTurn)return enqueueAlba(text,id,false);
  return ready&&tts.speak(text,TextToSpeech.QUEUE_ADD,null,id)==TextToSpeech.SUCCESS;
 }
 public boolean speechEnd(){
  if(albaTurn){albaTurn=false;return enqueueAlba("","sophie-end",true);}
  return ready&&!closed&&tts.playSilentUtterance(1,TextToSpeech.QUEUE_ADD,"sophie-end")==TextToSpeech.SUCCESS;
 }
 public boolean speak(String text) {
  if(closed)return false;
  if(hasAlba())return enqueueAlba(text,"sophie",false);
  return ready&&tts.speak(text,TextToSpeech.QUEUE_FLUSH,null,"sophie")==TextToSpeech.SUCCESS;
 }
 public void listen(Listener listener) { listen(listener,20000); }
 public void listen(Listener listener,int timeoutMs) {
  if(closed)return;
  if(tts!=null)tts.stop();
  loader.execute(()->{
   try {
    if(model==null)model=new org.vosk.Model(VoiceModel.ensure(context).getAbsolutePath());
    ui.post(()->{if(closed)return; try {
     org.vosk.Recognizer rec=new org.vosk.Recognizer(model,16000.0f);
     service=new org.vosk.android.SpeechService(rec,16000.0f);
     boolean started=service.startListening(new org.vosk.android.RecognitionListener(){
      boolean done;
      private void finish(String text,String error){if(done||closed)return;done=true;ui.post(()->{if(closed)return;stop();if(error!=null)listener.error(error);else listener.heard(text);});}
      public void onPartialResult(String s){try{String t=new org.json.JSONObject(s).optString("partial");ui.post(()->{if(!done&&!closed)listener.partial(t);});}catch(org.json.JSONException ignored){}}
      public void onResult(String s){try{String t=new org.json.JSONObject(s).optString("text").trim();if(!t.isEmpty())finish(t,null);}catch(Exception e){finish(null,e.getMessage());}}
      public void onFinalResult(String s){if(!done){onResult(s);if(!done)finish(null,"No speech recognized");}}
      public void onError(Exception e){finish(null,"Voice error: "+e.getMessage());}
      public void onTimeout(){finish(null,"No speech recognized");}
     },timeoutMs);
     if(started)listener.listening();else{stop();listener.error("Microphone could not start");}
    }catch(Exception e){stop();listener.error("Voice error: "+e.getMessage());}});
   }catch(Exception | LinkageError e){ui.post(()->{if(!closed)listener.error("Voice setup failed: "+e.getMessage());});}
  });
 }
 private void stop(){if(service!=null){service.stop();service.shutdown();service=null;}}
 public void close(){closed=true;for(java.util.concurrent.CompletableFuture<Boolean> f:backupWait.values())f.complete(false);speechWorker.execute(()->{if(alba!=null)alba.close();});speechWorker.shutdown();stop();if(tts!=null){tts.stop();tts.shutdown();}loader.execute(()->{if(model!=null)model.close();});loader.shutdown();}
}

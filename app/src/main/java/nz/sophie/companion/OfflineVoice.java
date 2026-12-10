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
 private org.vosk.Model model;
 private org.vosk.android.SpeechService service;
 private final java.util.concurrent.ExecutorService loader=java.util.concurrent.Executors.newSingleThreadExecutor();
 private final android.os.Handler ui=new android.os.Handler(android.os.Looper.getMainLooper());
 private TextToSpeech tts;
 private boolean ready; private volatile boolean closed;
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
 public void setSpeechListener(UtteranceProgressListener listener) { if(tts!=null)tts.setOnUtteranceProgressListener(listener); }
 public boolean queueSpeech(String text,String id){return ready&&!closed&&tts.speak(text,TextToSpeech.QUEUE_ADD,null,id)==TextToSpeech.SUCCESS;}
 public boolean speechEnd(){return ready&&!closed&&tts.playSilentUtterance(1,TextToSpeech.QUEUE_ADD,"sophie-end")==TextToSpeech.SUCCESS;}
 public boolean speak(String text) {
  return ready && !closed && tts.speak(text,TextToSpeech.QUEUE_FLUSH,null,"sophie")==TextToSpeech.SUCCESS;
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
 public void close(){closed=true;stop();if(tts!=null){tts.stop();tts.shutdown();}loader.execute(()->{if(model!=null)model.close();});loader.shutdown();}
}

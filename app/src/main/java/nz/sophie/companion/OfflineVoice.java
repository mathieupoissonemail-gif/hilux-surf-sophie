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
 public interface Listener { void heard(String text); void error(String message); }
 private final Context context;
 private SpeechRecognizer recognizer;
 private TextToSpeech tts;
 private boolean ready, closed;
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
 public boolean speak(String text) {
  return ready && !closed && tts.speak(text,TextToSpeech.QUEUE_FLUSH,null,"sophie")==TextToSpeech.SUCCESS;
 }
 public void listen(Listener listener) {
  if(closed)return;
  attempt(listener,0);
 }
 private void attempt(Listener listener,int retry) {
  if(closed)return;
  if(Build.VERSION.SDK_INT<31 || !SpeechRecognizer.isOnDeviceRecognitionAvailable(context)){
   listener.error("On-device speech recognition is unavailable. An offline speech engine is required.");return;
  }
  if(tts!=null)tts.stop();
  if(recognizer!=null)recognizer.destroy();
  recognizer=SpeechRecognizer.createOnDeviceSpeechRecognizer(context);
  recognizer.setRecognitionListener(new RecognitionListener(){
   public void onReadyForSpeech(Bundle b){}
   public void onBeginningOfSpeech(){}
   public void onRmsChanged(float f){}
   public void onBufferReceived(byte[] b){}
   public void onEndOfSpeech(){}
   public void onError(int e){
    if(closed)return;
    if((e==11 || e==12 || e==13) && retry<2){
     new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(()->attempt(listener,retry+1),400);
     return;
    }
    listener.error(e==13 || e==12 ? "Offline English speech model unavailable. Install an English speech pack." : "Offline speech recognition error: "+e);
   }
   public void onResults(Bundle b){
    ArrayList<String> a=b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
    if(a==null||a.isEmpty())listener.error("No speech recognized");else listener.heard(a.get(0));
   }
   public void onPartialResults(Bundle b){}
   public void onEvent(int e,Bundle b){}
  });
  Intent i=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
  i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
  i.putExtra(RecognizerIntent.EXTRA_LANGUAGE,new String[]{"en-NZ","en-GB","en-US"}[retry]);
  i.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,true);
  recognizer.startListening(i);
 }
 public void close(){closed=true;if(recognizer!=null)recognizer.destroy();if(tts!=null){tts.stop();tts.shutdown();}}
}

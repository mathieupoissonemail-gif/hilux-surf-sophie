package nz.sophie.companion;

import android.content.Context;
import android.content.res.AssetManager;
import com.k2fsa.sherpa.onnx.OfflineTts;
import com.k2fsa.sherpa.onnx.OfflineTtsConfig;
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig;
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig;
import java.io.*;
import java.util.Locale;

public final class AlbaEngine implements AutoCloseable {
 private final OfflineTts tts;
 private AlbaEngine(OfflineTts tts) { this.tts=tts; }
 public static AlbaEngine open(Context context) throws IOException {
  File dir=new File(context.getFilesDir(),"piper-import");
  File[] models=dir.listFiles((folder,name)->name.toLowerCase(Locale.ROOT).contains("alba")&&name.endsWith(".onnx"));
  if(models==null||models.length==0)throw new IOException("Import Alba ONNX and JSON first");
  java.util.Arrays.sort(models);
  File model=null;
  for(File candidate:models)if(new File(dir,candidate.getName()+".tokens.txt").isFile()){model=candidate;break;}
  if(model==null)throw new IOException("Alba token mapping missing; reimport voice files");
  File data=new File(context.getFilesDir(),"espeak-ng-data");
  if(!new File(data,"phondata").isFile()||!new File(data,"en_dict").isFile()){
   copyAssets(context.getAssets(),"espeak-ng-data",data);
  }
  OfflineTtsVitsModelConfig vits=new OfflineTtsVitsModelConfig();
  vits.setModel(model.getAbsolutePath());
  vits.setTokens(new File(dir,model.getName()+".tokens.txt").getAbsolutePath());
  vits.setDataDir(data.getAbsolutePath());
  OfflineTtsModelConfig modelsConfig=new OfflineTtsModelConfig();
  modelsConfig.setVits(vits);
  modelsConfig.setNumThreads(2);
  modelsConfig.setProvider("cpu");
  OfflineTtsConfig config=new OfflineTtsConfig();
  config.setModel(modelsConfig);
  OfflineTts engine=new OfflineTts(null,config);
  if(engine.sampleRate()<=0){engine.release();throw new IOException("Invalid Alba sample rate");}
  return new AlbaEngine(engine);
 }
 private static void copyAssets(AssetManager assets,String path,File dest)throws IOException{
  String[] children=assets.list(path);
  if(children!=null&&children.length>0){
   if(!dest.isDirectory()&&!dest.mkdirs())throw new IOException("Cannot create "+dest);
   for(String child:children)copyAssets(assets,path+"/"+child,new File(dest,child));
  }else{
   try(InputStream in=assets.open(path);OutputStream out=new FileOutputStream(dest)){
    byte[] buffer=new byte[16384];int n;while((n=in.read(buffer))!=-1)out.write(buffer,0,n);
   }
  }
 }
 public interface WaveSink {void samples(float[] pcm,int offset,int count);}
 public synchronized void play(String text,WaveSink sink) throws IOException {
  if(text==null||text.trim().isEmpty())return;
  float[] samples=tts.generate(text,0,1.0f).getSamples();
  if(samples==null||samples.length==0)throw new IOException("Alba produced no audio");
  int rate=tts.sampleRate();
  android.media.AudioTrack track=new android.media.AudioTrack.Builder()
   .setAudioAttributes(new android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA).setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH).build())
   .setAudioFormat(new android.media.AudioFormat.Builder().setSampleRate(rate).setChannelMask(android.media.AudioFormat.CHANNEL_OUT_MONO).setEncoding(android.media.AudioFormat.ENCODING_PCM_FLOAT).build())
   .setTransferMode(android.media.AudioTrack.MODE_STATIC).setBufferSizeInBytes(Math.multiplyExact(samples.length,4)).build();
  try {
   if(track.getState()!=android.media.AudioTrack.STATE_INITIALIZED)throw new IOException("Audio initialization failed");
   int written=track.write(samples,0,samples.length,android.media.AudioTrack.WRITE_BLOCKING);
   if(written!=samples.length)throw new IOException("Incomplete Alba audio");
   track.play();
   long deadline=android.os.SystemClock.elapsedRealtime()+10000L+1000L*samples.length/rate;
   while(track.getPlaybackHeadPosition()<samples.length){
    if(Thread.currentThread().isInterrupted())throw new IOException("Playback interrupted");
    if(android.os.SystemClock.elapsedRealtime()>deadline)throw new IOException("Playback timed out");
    int pos=track.getPlaybackHeadPosition();if(sink!=null&&pos>=0&&pos<samples.length)sink.samples(samples,pos,Math.min(rate/25,samples.length-pos));
    android.os.SystemClock.sleep(40);
   }
  }finally{track.release();}
 }
 public int sampleRate(){return tts.sampleRate();}
 @Override public synchronized void close(){tts.release();}
}

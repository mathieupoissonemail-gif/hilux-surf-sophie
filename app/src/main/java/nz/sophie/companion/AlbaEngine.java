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
 public int sampleRate(){return tts.sampleRate();}
 @Override public void close(){tts.release();}
}

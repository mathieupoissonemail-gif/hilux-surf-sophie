package nz.sophie.companion;
import android.content.Context;
import java.io.*;
import java.net.*;
import java.util.zip.*;
final class VoiceModel {
 static final String NAME="vosk-model-small-en-us-0.15";
 static File ensure(Context c)throws IOException {
  File root=new File(c.getFilesDir(),"voice-model"), target=new File(root,NAME);
  if(new File(target,".ready").isFile())return target;
  File staging=new File(c.getFilesDir(),"voice-model-staging"); delete(staging); if(!staging.mkdirs())throw new IOException("Cannot create voice folder");
  HttpURLConnection conn=(HttpURLConnection)new URL("https://alphacephei.com/vosk/models/"+NAME+".zip").openConnection();
  conn.setConnectTimeout(30000);conn.setReadTimeout(60000);
  try {
   if(conn.getResponseCode()!=200)throw new IOException("HTTP "+conn.getResponseCode());
   long total=0;
   try(ZipInputStream zip=new ZipInputStream(new BufferedInputStream(conn.getInputStream()))){
    ZipEntry e;byte[] buf=new byte[65536];
    while((e=zip.getNextEntry())!=null){
     File f=new File(staging,e.getName());
     if(!f.getCanonicalPath().startsWith(staging.getCanonicalPath()+File.separator))throw new IOException("Invalid archive");
     if(e.isDirectory()){f.mkdirs();continue;}f.getParentFile().mkdirs();
     try(OutputStream out=new FileOutputStream(f)){int n;while((n=zip.read(buf))!=-1){total+=n;if(total>300000000L)throw new IOException("Voice archive too large");out.write(buf,0,n);}}
    }
   }
   File unpacked=new File(staging,NAME);
   if(!new File(unpacked,"am/final.mdl").isFile()||!new File(unpacked,"conf/model.conf").isFile())throw new IOException("Incomplete voice model");
   if(!new File(unpacked,".ready").createNewFile())throw new IOException("Cannot mark voice model");
   root.mkdirs();delete(target);if(!unpacked.renameTo(target))throw new IOException("Cannot save voice model");
   return target;
  }finally{conn.disconnect();delete(staging);}
 }
 static void delete(File f){File[] children=f.listFiles();if(children!=null)for(File child:children)delete(child);f.delete();}
}

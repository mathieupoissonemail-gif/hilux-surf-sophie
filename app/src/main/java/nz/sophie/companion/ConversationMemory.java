package nz.sophie.companion;
import android.content.Context;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
public final class ConversationMemory {
 private final android.util.AtomicFile file;
 public ConversationMemory(Context context){file=new android.util.AtomicFile(new File(context.getFilesDir(),"memory.json"));}
 public synchronized JSONArray read() throws IOException, JSONException {try{return new JSONArray(new String(file.readFully(),StandardCharsets.UTF_8));}catch(FileNotFoundException e){return new JSONArray();}}
 public synchronized void remember(String user,String reply) throws IOException,JSONException {JSONArray a=read();a.put(new JSONObject().put("user",user).put("assistant",reply).put("time",System.currentTimeMillis()));if(a.length()>100){JSONArray recent=new JSONArray();for(int i=a.length()-100;i<a.length();i++)recent.put(a.getJSONObject(i));a=recent;}FileOutputStream out=file.startWrite();try{out.write(a.toString().getBytes(StandardCharsets.UTF_8));file.finishWrite(out);}catch(IOException e){file.failWrite(out);throw e;}}
 public synchronized void clear() throws IOException {FileOutputStream out=file.startWrite();try{out.write("[]".getBytes(StandardCharsets.UTF_8));file.finishWrite(out);}catch(IOException e){file.failWrite(out);throw e;}}
 public synchronized String recent(int limit) throws IOException,JSONException {JSONArray a=read();StringBuilder s=new StringBuilder();for(int i=Math.max(0,a.length()-limit);i<a.length();i++){JSONObject o=a.getJSONObject(i);s.append("User: ").append(o.getString("user")).append("\nSophie: ").append(o.getString("assistant")).append("\n");}return s.toString();}
}

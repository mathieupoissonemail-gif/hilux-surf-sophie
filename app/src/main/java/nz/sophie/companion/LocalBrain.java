package nz.sophie.companion;
import java.io.File;

public final class LocalBrain implements ConversationEngine.Brain, AutoCloseable {
 private long handle;
 public LocalBrain(File model) {
  if(!model.isFile())throw new IllegalArgumentException("Brain file missing");
  System.loadLibrary("sophiebrain");
  handle=open(model.getAbsolutePath(),2048,Math.max(1,Math.min(4,Runtime.getRuntime().availableProcessors())));
  if(handle==0)throw new IllegalStateException("Could not load the local brain");
 }
 public synchronized String generate(String prompt) {
  if(handle==0)throw new IllegalStateException("Brain closed");
  return complete(handle,prompt,48,null);
 }
 public synchronized void close(){if(handle!=0){release(handle);handle=0;}}
 public synchronized String generate(String prompt,java.util.function.Consumer<String> sink){if(handle==0)throw new IllegalStateException("Brain closed");return complete(handle,prompt,48,bytes->sink.accept(new String(bytes,java.nio.charset.StandardCharsets.UTF_8)));}
 private static native long open(String path,int context,int threads);
 private static native String complete(long handle,String prompt,int maxTokens,java.util.function.Consumer<byte[]> callback);
 private static native void release(long handle);
}

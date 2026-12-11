package nz.sophie.companion;
import android.app.Activity;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.os.Handler;
import android.os.Looper;
import android.widget.ImageView;
import android.view.View;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.zip.*;
import java.security.MessageDigest;

final class SophieArtwork {
 private static final String URL="https://drive.google.com/uc?export=download&id=1L99ck23b2uER2U-AZQi3k_cecyU03xb4";
 private static final String HASH="4afc2088cdd78a60523547c943016ea5da7c1b25c7f09785a6c4e05d5ee504bc";
 private static final String[] FACES={"happy","playful","thoughtful","listening","mechanic","concerned","surprised","calm","confident","serious","tired","caring"};
 private final Activity activity; private final View background; private final ImageView face; private File dir; private final File classicDir; private final File neonDir; private boolean switching;
 private final Handler handler=new Handler(Looper.getMainLooper()); private int scene=0; private String mood="calm"; private boolean closed;
 private static final int MAX_BACKGROUNDS=20, MAX_EXPRESSIONS=20;
 private final long[] intervals={30000,45000,60000,35000,50000};
 SophieArtwork(Activity a,View b,ImageView f){activity=a;background=b;face=f;classicDir=new File(a.getFilesDir(),"artwork-v1");neonDir=new File(a.getFilesDir(),"artwork-neon-v1");dir="neon".equals(a.getSharedPreferences("themes",0).getString("active","classic"))&&ready(neonDir)?neonDir:classicDir;}
 boolean installed(){return ready();}
 boolean installed(String id){return ready(themeDir(id));}
 String activeTheme(){return dir.equals(neonDir)?"neon":"classic";}
 private File themeDir(String id){return "neon".equals(id)?neonDir:classicDir;}
 private boolean ready(File target){return new File(target,".ready").isFile();}
 android.graphics.Bitmap preview(){return BitmapFactory.decodeFile(new File(dir,"sophie-scene-1.jpg").getPath());}
 void select(java.util.function.Consumer<String> callback){select("classic",callback);}
 void select(String id,java.util.function.Consumer<String> callback){
  if(switching){callback.accept("Theme installation in progress");return;}
  if(!"classic".equals(id)&&!"neon".equals(id)){callback.accept("Unknown theme");return;}
  final File target=themeDir(id);
  if("neon".equals(id)&&!ready(target)){callback.accept("Neon Test artwork package not configured");return;}
  switching=true;
  new Thread(()->{try{if(!ready(target))install(target);handler.post(()->{switching=false;if(!closed){dir=target;activity.getSharedPreferences("themes",0).edit().putString("active",id).apply();handler.removeCallbacks(rotate);scene=0;rotate.run();expression(mood);callback.accept(("neon".equals(id)?"Neon Test":"Classic Sophie")+" active");}});}
  catch(Exception e){handler.post(()->{switching=false;if(!closed)callback.accept("Theme installation failed: "+e.getMessage());});}},"sophie-theme").start();
 }
 private boolean ready(){return ready(dir); }
 void start(){if(ready()){rotate.run();expression(mood);return;}new Thread(()->{try{install(classicDir);handler.post(()->{if(!closed){rotate.run();expression(mood);}});}catch(Exception e){android.util.Log.w("SophieArtwork","Artwork unavailable; retry on next launch",e);}},"sophie-artwork").start();}
 private final Runnable rotate=new Runnable(){public void run(){if(closed||!ready())return; android.graphics.BitmapFactory.Options o=new android.graphics.BitmapFactory.Options();o.inSampleSize=2;android.graphics.Bitmap bitmap=BitmapFactory.decodeFile(new File(dir,"sophie-scene-"+(scene+1)+".jpg").getPath(),o);if(bitmap!=null)background.setBackground(new BitmapDrawable(activity.getResources(),bitmap));long delay=intervals[scene%intervals.length];scene=(scene+1)%sceneCount();handler.postDelayed(this,delay);}};
 private int sceneCount(){int count=0;while(count<MAX_BACKGROUNDS&&new File(dir,"sophie-scene-"+(count+1)+".jpg").isFile())count++;return Math.max(1,count);}
 void expression(String name){mood=name;if(closed||!ready())return;if(!name.matches("[a-z0-9_-]{1,40}"))name="calm";android.graphics.Bitmap image=BitmapFactory.decodeFile(new File(dir,"sophie-face-"+name+".jpg").getPath());if(image==null)image=BitmapFactory.decodeFile(new File(dir,"sophie-face-calm.jpg").getPath());if(image!=null)face.setImageBitmap(image);}
 void dialogue(String text){String s=text.toLowerCase(Locale.ROOT);String[][] rules={{"mechanic","engine|oil|brake|tyre|tire|coolant|battery"},{"concerned","danger|warning|overheat|unsafe"},{"caring","sorry|hurt|sad|support"},{"tired","tired|sleep|rest"},{"surprised","wow|unexpected|surprise"},{"playful","joke|haha|funny"},{"happy","great|happy|excellent|wonderful"},{"confident","definitely|certainly|absolutely"},{"serious","important|must|urgent"},{"thoughtful","perhaps|consider|think"}};for(String[] rule:rules){if(s.matches("(?s).*\\b(?:"+rule[1]+")\\b.*")){expression(rule[0]);return;}}expression("calm");}
 private synchronized void install(File target) throws Exception {
  if(ready(target))return;
  if(!target.equals(classicDir))throw new IOException("Theme package not configured");
  File zip=File.createTempFile("artwork-", ".zip",activity.getCacheDir());File stage=new File(activity.getFilesDir(),"artwork-stage-"+UUID.randomUUID());if(!stage.mkdir())throw new IOException("Cannot create artwork cache");
  HttpURLConnection c=null;try{
   c=(HttpURLConnection)new java.net.URL(URL).openConnection();c.setConnectTimeout(15000);c.setReadTimeout(30000);if(c.getResponseCode()!=200)throw new IOException("Artwork HTTP "+c.getResponseCode());
   MessageDigest md=MessageDigest.getInstance("SHA-256");long size=0;byte[] buf=new byte[8192];int n;
   try(InputStream in=c.getInputStream();OutputStream out=new FileOutputStream(zip)){while((n=in.read(buf))!=-1){size+=n;if(size>4000000)throw new IOException("Artwork too large");md.update(buf,0,n);out.write(buf,0,n);}}
   StringBuilder hash=new StringBuilder();for(byte v:md.digest())hash.append(String.format(Locale.ROOT,"%02x",v&255));if(!HASH.equals(hash.toString()))throw new IOException("Artwork checksum mismatch");
   Set<String> names=new HashSet<>();for(int i=1;i<=5;i++)names.add("sophie-scene-"+i+".jpg");for(String f:FACES)names.add("sophie-face-"+f+".jpg");
   try(ZipFile z=new ZipFile(zip)){for(int i=6;i<=MAX_BACKGROUNDS;i++){String extra="sophie-scene-"+i+".jpg";if(z.getEntry(extra)==null)break;names.add(extra);}int faces=FACES.length;Enumeration<? extends ZipEntry> entries=z.entries();while(entries.hasMoreElements()){String extra=entries.nextElement().getName();if(extra.matches("sophie-face-[a-z0-9_-]{1,40}\\.jpg")&&!names.contains(extra)){if(++faces>MAX_EXPRESSIONS)throw new IOException("Too many avatar expressions");names.add(extra);}}for(String name:names){ZipEntry e=z.getEntry(name);if(e==null||e.getSize()>1000000||e.getSize()<1)throw new IOException("Missing artwork "+name);try(InputStream in=z.getInputStream(e);OutputStream out=new FileOutputStream(new File(stage,name))){while((n=in.read(buf))!=-1)out.write(buf,0,n);}}}
   if(!new File(stage,".ready").createNewFile())throw new IOException("Cache marker failed");if(!stage.renameTo(target)&&!ready(target))throw new IOException("Cache installation failed");
  }finally{if(c!=null)c.disconnect();zip.delete();File[] files=stage.listFiles();if(files!=null)for(File f:files)f.delete();stage.delete();}
 }
 void close(){closed=true;handler.removeCallbacksAndMessages(null);}
}

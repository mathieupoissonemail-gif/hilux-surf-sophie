package nz.sophie.companion;
import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.widget.*;
import java.io.*;
public class MainActivity extends Activity {
 private Button button; private TextView status;
 private File brain(){return new File(getFilesDir(),"brain.gguf");}
 public void onCreate(Bundle b){super.onCreate(b); LinearLayout l=new LinearLayout(this); l.setOrientation(1); l.setGravity(17); l.setPadding(32,32,32,32); status=new TextView(this); status.setTextSize(24); button=new Button(this); l.addView(status); l.addView(button); setContentView(l); refresh();}
 private void refresh(){boolean ready=brain().isFile(); status.setText(ready?"Sophie • Brain stored":"Sophie Companion"); button.setText(ready?"Voice engine not yet installed":"Select AI brain"); button.setEnabled(!ready); button.setOnClickListener(v->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,1);});}
 protected void onActivityResult(int r,int c,Intent d){super.onActivityResult(r,c,d);if(r!=1||c!=RESULT_OK||d==null)return;button.setEnabled(false);status.setText("Importing brain…");new Thread(()->{File tmp=new File(getFilesDir(),"brain.tmp");try(InputStream in=getContentResolver().openInputStream(d.getData());OutputStream out=new FileOutputStream(tmp)){byte[] h=new byte[4];new DataInputStream(in).readFully(h);if(h[0]!=71||h[1]!=71||h[2]!=85||h[3]!=70)throw new IOException("Not a GGUF model");out.write(h);byte[] buf=new byte[65536];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);out.close();if(!tmp.renameTo(brain()))throw new IOException("Cannot save model");runOnUiThread(this::refresh);}catch(Exception e){tmp.delete();runOnUiThread(()->{refresh();status.setText("Import failed: "+e.getMessage());});}}).start();}
}

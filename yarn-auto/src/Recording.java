package auto.yarn;

import android.graphics.Bitmap;
import android.os.SystemClock;
import org.json.*;
import java.io.*;
import java.util.UUID;
import java.util.zip.*;

final class Recording {
    private static final long LIMIT=96L*1024*1024;
    final File root;
    final String session=UUID.randomUUID().toString();
    final boolean automatic;
    final long start=SystemClock.elapsedRealtime();
    int frames;
    Recording(File root,boolean automatic){this.root=root;this.automatic=automatic;}
    static synchronized long size(File root){
        long total=0;
        File[] files=root.listFiles();
        if(files!=null)for(File f:files)total+=f.length();
        return total;
    }
    static synchronized String save(Recording recording,int[] pixels,int height) throws IOException {
        File root=recording.root;
        if(!root.isDirectory() && !root.mkdirs())throw new IOException("directory");
        if(size(root)>LIMIT-1024*1024 || recording.frames>=900)throw new IOException("quota");
        String name=recording.session+"-"+(++recording.frames)+".jpg";
        File file=new File(root,name);
        Bitmap bitmap=Bitmap.createBitmap(pixels,Engine.W,height,Bitmap.Config.ARGB_8888);
        try(FileOutputStream out=new FileOutputStream(file)){
            if(!bitmap.compress(Bitmap.CompressFormat.JPEG,90,out))throw new IOException("jpeg");
        }catch(IOException ex){file.delete();throw ex;}
        finally{bitmap.recycle();}
        return name;
    }
    synchronized void note(String event,String image,Engine engine,Planner.Move move,String result) throws IOException {
        try{
            JSONObject line=new JSONObject();
            line.put("event",event).put("mode",automatic?"auto":"manual")
                .put("ms",SystemClock.elapsedRealtime()-start).put("session",session)
                .put("frame",image==null?JSONObject.NULL:image).put("result",result).put("schema",2);
            if(engine!=null)line.put("board",engine.safe).put("free",engine.free())
                .put("tiles",new JSONArray(engine.tiles)).put("slots",new JSONArray(engine.slots))
                .put("spools",new JSONArray(engine.spools));
            if(move!=null)line.put("cell",move.cell).put("color",move.color)
                .put("component",new JSONArray(move.cells))
                .put("x",Engine.x(move.cell)).put("y",engine==null?JSONObject.NULL:engine.y(move.cell));
            synchronized(Recording.class){
                if(!root.isDirectory() && !root.mkdirs())throw new IOException("directory");
                if(size(root)>=LIMIT)throw new IOException("quota");
                try(FileOutputStream out=new FileOutputStream(new File(root,session+".jsonl"),true)){
                    out.write((line.toString()+"\n").getBytes("UTF-8"));
                }
            }
        }catch(JSONException ex){throw new IOException(ex);}
    }
    static synchronized void export(File root,OutputStream target) throws IOException {
        try(ZipOutputStream zip=new ZipOutputStream(target)){
            File[] files=root.listFiles();
            if(files==null)return;
            byte[] buffer=new byte[16384];
            for(File f:files){
                zip.putNextEntry(new ZipEntry(f.getName()));
                try(FileInputStream in=new FileInputStream(f)){
                    int n;while((n=in.read(buffer))!=-1)zip.write(buffer,0,n);
                }
                zip.closeEntry();
            }
        }
    }
    static synchronized void clear(File root) throws IOException {
        File[] files=root.listFiles();
        if(files!=null)for(File f:files)if(!f.delete())throw new IOException("delete");
    }
}

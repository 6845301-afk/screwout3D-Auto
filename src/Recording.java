package auto.screw;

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
    synchronized void note(String event,String image,Engine engine,Navigator.Move move,String result) throws IOException {
        try{
            JSONObject line=new JSONObject();
            line.put("event",event).put("mode",automatic?"auto":"manual")
                .put("ms",SystemClock.elapsedRealtime()-start).put("session",session)
                .put("frame",image==null?JSONObject.NULL:image).put("result",result).put("schema",2);
            if(engine!=null){
                line.put("board",engine.board()).put("free",engine.free)
                    .put("room",new JSONArray(engine.room)).put("stored",new JSONArray(engine.stored))
                    .put("slot_colors",new JSONArray(engine.slotColors))
                    .put("tray_holes",new JSONArray(engine.trayHoles)).put("tray_colors",new JSONArray(engine.trayColors));
                JSONArray candidates=new JSONArray();
                for(Engine.Screw s:engine.screws)
                    candidates.put(new JSONArray().put(s.x).put(s.y).put(s.color).put(s.quality).put(s.surroundings));
                line.put("candidates",candidates);
            }
            if(move!=null)line.put("kind",move.screw==null?"rotate":"remove").put("points",
                new JSONArray().put(move.x).put(move.y).put(move.u).put(move.v)).put("duration_ms",move.ms);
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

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
    volatile boolean stopped;
    private int[] previous;
    private String lastImage;
    final java.util.ArrayDeque<String> recent=new java.util.ArrayDeque<>();
    static long limit(){return LIMIT;}
    synchronized String previousFrame(){return recent.peekLast();}
    Recording(File root,boolean automatic){this.root=root;this.automatic=automatic;}
    static synchronized long size(File root){
        long total=0;
        File[] files=root.listFiles();
        if(files!=null)for(File f:files)total+=f.length();
        return total;
    }
    static synchronized String save(Recording recording,int[] pixels,int height) throws IOException {
        if(recording.stopped)return null;
        int[] sample=new int[(height/8)*(Engine.W/8)];
        int at=0,delta=0;
        for(int y=0;y<height/8;y++)for(int x=0;x<Engine.W/8;x++){
            int pixel=pixels[(y*8+4)*Engine.W+x*8+4];
            sample[at]=pixel;
            if(recording.previous==null || at>=recording.previous.length ||
                Engine.distance(pixel,recording.previous[at])>37)delta++;
            at++;
        }
        if(recording.lastImage!=null && delta<3)return recording.lastImage;
        File root=recording.root;
        if(!root.isDirectory() && !root.mkdirs())throw new IOException("directory");
        if(size(root)>LIMIT-1024*1024 || recording.frames>=3200)throw new IOException("quota");
        String name=recording.session+"-"+(++recording.frames)+".jpg";
        File file=new File(root,name);
        Bitmap bitmap=Bitmap.createBitmap(pixels,Engine.W,height,Bitmap.Config.ARGB_8888);
        try(FileOutputStream out=new FileOutputStream(file)){
            if(!bitmap.compress(Bitmap.CompressFormat.JPEG,78,out))throw new IOException("jpeg");
        }catch(IOException ex){file.delete();throw ex;}
        finally{bitmap.recycle();}
        recording.previous=sample;
        recording.lastImage=name;
        return name;
    }
    synchronized void note(String event,String image,Engine engine,Planner.Move move,String result) throws IOException {
        try{
            JSONObject line=new JSONObject();
            line.put("event",event).put("mode",automatic?"auto":"manual")
                .put("ms",SystemClock.elapsedRealtime()-start).put("session",session)
                .put("frame",image==null?JSONObject.NULL:image).put("result",result).put("schema",3);
            if(engine!=null)line.put("board",engine.safe).put("free",engine.free())
                .put("tiles",new JSONArray(engine.tiles)).put("slots",new JSONArray(engine.slots))
                .put("spools",new JSONArray(engine.spoolColors)).put("amounts",new JSONArray(engine.amounts))
                .put("columns",engine.columns).put("links",new JSONArray(engine.links))
                .put("hidden_spools",new JSONArray(engine.hiddenSpools))
                .put("mystery_cells",engine.mystery).put("counts",new JSONArray(engine.counts))
                .put("rail_display",engine.railDisplay).put("rail_capacity",engine.railCapacity)
                .put("rail_marks",engine.railMarks).put("diagnosis",engine.diagnosis);
            if(move!=null)line.put("cell",move.cell).put("color",move.color)
                .put("component",new JSONArray(move.cells))
                .put("spool",move.spool).put("predicted_units",move.quantity)
                .put("x",engine==null?JSONObject.NULL:move.spool>=0?engine.spoolX(move.spool):Engine.x(move.cell))
                .put("y",engine==null?JSONObject.NULL:move.spool>=0?engine.spoolY(move.spool):engine.y(move.cell));
            if(image!=null && !image.equals(recent.peekLast())){
                line.put("preceding_frames",new JSONArray(recent));
                recent.addLast(image);
                if(recent.size()>8)recent.removeFirst();
            }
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

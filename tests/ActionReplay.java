package auto.screw;

import java.awt.image.BufferedImage;
import java.nio.file.*;
import javax.imageio.ImageIO;

// Private TSV: before JPEG, after JPEG, x, y, hue, before free, after free, expected verification.
final class ActionReplay {
    static Engine read(Path path){
        try{
            BufferedImage image=ImageIO.read(path.toFile());
            int height=image.getHeight();
            if(image.getWidth()!=360 || height<480 || height>1100)throw new IllegalArgumentException("frame size");
            return Engine.scan(image.getRGB(0,0,360,height,null,0,360),
                height,height*14/100,height*22/100,height*82/100);
        }catch(java.io.IOException ex){throw new IllegalArgumentException("Cannot load frame",ex);}
    }
    public static void main(String[] args) throws Exception{
        Path manifest=Paths.get(args[0]).toAbsolutePath();
        int checked=0,errors=0;
        for(String row:Files.readAllLines(manifest)){
            if(row.isEmpty() || row.startsWith("#"))continue;
            String[] f=row.split("\\t");
            Engine before=read(manifest.getParent().resolve(f[0]));
            Engine after=read(manifest.getParent().resolve(f[1]));
            int x=Integer.parseInt(f[2]),y=Integer.parseInt(f[3]),color=Integer.parseInt(f[4]);
            Engine.Screw screw=new Engine.Screw(x,y,color,36);
            Navigator navigator=new Navigator();
            navigator.sent(before,new Navigator.Move(screw,x,y,x,y,65));
            for(int i=0;i<3 && !navigator.verify(after);i++){}
            boolean verified=navigator.verifiedTaps==1;
            boolean safe=true;
            if(before.free==1 && before.board()){
                Navigator.Move planned=new Navigator().plan(before);
                safe=planned==null || planned.screw==null;
            }
            boolean pass=safe && before.free==Integer.parseInt(f[5]) && after.free==Integer.parseInt(f[6]) &&
                (f[7].equals("?") || verified==f[7].equals("1"));
            System.out.printf("%s %d slots=%d->%d patch=%d candidate=%s %s%n",
                pass?"PASS":"FAIL",++checked,before.free,after.free,before.patchChange(after,screw),
                before.screws.stream().anyMatch(s->s.quality>=29 && Math.abs(s.x-x)<=5 && Math.abs(s.y-y)<=5),
                navigator.report);
            if(!pass)System.out.println(java.util.Arrays.toString(before.trayHoles)+" -> "+java.util.Arrays.toString(after.trayHoles)+" colors "+java.util.Arrays.toString(before.trayColors)+" -> "+java.util.Arrays.toString(after.trayColors));
            if(!pass)errors++;
        }
        if(checked==0 || errors!=0)throw new AssertionError("Cases="+checked+" errors="+errors);
    }
}

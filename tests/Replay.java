package auto.screw;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import javax.imageio.ImageIO;

// TSV: image path, board (0/1), minimum confident candidates, maximum confident candidates.
final class Replay {
    public static void main(String[] args) throws Exception {
        if(args.length!=1)throw new IllegalArgumentException("Replay path/to/labels.tsv");
        Path labels=Paths.get(args[0]).toAbsolutePath();
        int total=0,failed=0;
        Engine previous=null;
        for(String line:Files.readAllLines(labels)){
            if(line.trim().isEmpty() || line.startsWith("#"))continue;
            String[] fields=line.split("\t",-1);
            if(fields.length!=4)throw new IllegalArgumentException("Expected four TSV fields: "+line);
            BufferedImage source=ImageIO.read(labels.getParent().resolve(fields[0]).toFile());
            if(source==null)throw new IllegalArgumentException("Invalid image: "+fields[0]);
            int height=source.getHeight()*Engine.W/source.getWidth();
            if(height<480 || height>1100)throw new IllegalArgumentException("Unsupported frame aspect ratio");
            BufferedImage scaled=new BufferedImage(Engine.W,height,BufferedImage.TYPE_INT_RGB);
            Graphics2D graphics=scaled.createGraphics();
            try{
                graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                graphics.drawImage(source,0,0,Engine.W,height,null);
            }finally{graphics.dispose();}
            Engine view=Engine.scan(scaled.getRGB(0,0,Engine.W,height,null,0,Engine.W),
                height,height*14/100,height*22/100,height*82/100);
            long candidates=view.screws.stream().filter(s->s.quality>=29).count();
            boolean pass=view.board()==fields[1].equals("1") &&
                candidates>=Integer.parseInt(fields[2]) && candidates<=Integer.parseInt(fields[3]);
            System.out.printf("%s\t%s\t%d\t%d%n",pass?"PASS":"FAIL",fields[0],candidates,
                previous==null?-1:Navigator.delta(previous.grid,view.grid));
            previous=view;
            total++;
            if(!pass)failed++;
        }
        if(total==0 || failed!=0)throw new AssertionError("Frames="+total+" failed="+failed);
    }
}

package auto.arrows;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import javax.imageio.ImageIO;

/** Replay a local portrait screenshot and optionally save an annotated local copy. */
final class Replay {
    public static void main(String[] arguments) throws Exception{
        if(arguments.length<1 || arguments.length>4)throw new IllegalArgumentException("Replay image [annotated.png] [expected arrows] [expected hearts]");
        BufferedImage original=ImageIO.read(Paths.get(arguments[0]).toFile());
        if(original==null)throw new IllegalArgumentException("Image could not be decoded");
        int width=Vision.WIDTH,height=original.getHeight()*width/original.getWidth();
        BufferedImage image=new BufferedImage(width,height,BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics=image.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        graphics.drawImage(original,0,0,width,height,null);
        Vision frame=Vision.scan(image.getRGB(0,0,width,height,null,0,width),width,height,height);
        Solver.Plan tip=Solver.analyze(frame,false),both=Solver.analyze(frame,true);
        System.out.printf("hearts=%d arrows=%d uncertain=%d tip_only=%b both=%b%n",
            frame.hearts,frame.arrows.size(),frame.unknown,tip.complete,both.complete);
        for(Vision.Arrow arrow:frame.arrows){
            System.out.printf("arrow=%d direction=%d length=%d blockers=%s%n",
                arrow.id,arrow.dir,arrow.path.length,both.blockers.get(arrow.id));
            graphics.setColor(Color.GREEN.darker());
            for(int i=1;i<arrow.path.length;i++){
                int a=arrow.path[i-1],b=arrow.path[i];graphics.drawLine(a%width,a/width,b%width,b/width);
            }
            graphics.setColor(Color.MAGENTA);
            graphics.drawString(arrow.id+String.valueOf("→↓←↑".charAt(arrow.dir)),arrow.tip%width,arrow.tip/width);
        }
        System.out.print("Conservative order:");
        for(Vision.Arrow a:both.order)System.out.print(" "+a.id);
        System.out.println();
        graphics.dispose();
        if(arguments.length>=2)ImageIO.write(image,"png",Paths.get(arguments[1]).toFile());
        if(arguments.length>=3 && (frame.unknown!=0 || frame.arrows.size()!=Integer.parseInt(arguments[2])))
            throw new AssertionError("Unexpected arrow or uncertainty count");
        if(arguments.length==4 && frame.hearts!=Integer.parseInt(arguments[3]))throw new AssertionError("Unexpected hearts");
    }
}

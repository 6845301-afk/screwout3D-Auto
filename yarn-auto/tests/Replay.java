package auto.yarn;

import java.awt.image.BufferedImage;
import java.nio.file.*;
import javax.imageio.ImageIO;

final class Replay {
    public static void main(String[] args) throws Exception {
        Path labels=Paths.get(args[0]).toAbsolutePath();
        int tested=0,failed=0;
        for(String line:Files.readAllLines(labels)){
            if(line.trim().isEmpty() || line.startsWith("#"))continue;
            String[] fields=line.split("\t",-1);
            if(fields.length!=3)throw new IllegalArgumentException("Expected image, board, free-slot count");
            BufferedImage image=ImageIO.read(labels.getParent().resolve(fields[0]).toFile());
            if(image==null)throw new IllegalArgumentException("Cannot decode fixture");
            int height=image.getHeight()*Engine.W/image.getWidth();
            if(height<690 || height>1000)throw new IllegalArgumentException("Unsupported aspect ratio");
            BufferedImage scaled=new BufferedImage(Engine.W,height,BufferedImage.TYPE_INT_RGB);
            java.awt.Graphics2D graphics=scaled.createGraphics();
            graphics.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,
                java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            graphics.drawImage(image,0,0,Engine.W,height,null);graphics.dispose();
            Engine frame=Engine.scan(scaled.getRGB(0,0,Engine.W,height,null,0,Engine.W),height);
            boolean pass=frame.safe==fields[1].equals("1") &&
                (fields[2].equals("?") || frame.free()==Integer.parseInt(fields[2]));
            System.out.printf("%s frame %d occupied=%d free=%d%n",pass?"PASS":"FAIL",++tested,frame.occupied,frame.free());
            if(!pass)failed++;
        }
        if(tested==0 || failed!=0)throw new AssertionError("Frames="+tested+" failures="+failed);
    }
}

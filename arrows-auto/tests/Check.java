package auto.arrows;

import java.awt.*;
import java.awt.image.*;
import java.util.*;

public final class Check {
    static void check(boolean condition,String name){
        if(!condition)throw new AssertionError(name);
        System.out.println("PASS "+name);
    }
    static Vision.Arrow arrow(int id,int tip,int dir,int... points){
        return new Vision.Arrow(id,tip,dir,points[0],2,points,points);
    }
    static void add(Vision frame,Vision.Arrow arrow){
        frame.arrows.add(arrow);
        for(int p:arrow.pixels)frame.owner[p]=arrow.id;
    }
    static Vision scene(){
        Vision result=new Vision(100,100,12,90,3);result.background=true;return result;
    }
    static BufferedImage pixels(int hearts,boolean arrows){
        int w=540,h=1260;
        BufferedImage image=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
        Graphics2D g=image.createGraphics();g.setColor(Color.WHITE);g.fillRect(0,0,w,h);
        g.setColor(new Color(242,64,83));
        for(int i=0;i<hearts;i++)g.fillOval(220+i*32,92,24,24);
        if(arrows){
            g.setColor(new Color(21,25,47));
            g.setStroke(new BasicStroke(4,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
            g.drawPolyline(new int[]{130,130,165,165,260},new int[]{520,490,490,520,520},5);
            g.fillPolygon(new int[]{269,254,254},new int[]{520,514,526},3);
            g.drawPolyline(new int[]{305,338,338,375},new int[]{585,585,620,620},4);
            g.fillPolygon(new int[]{384,369,369},new int[]{620,614,626},3);
        }
        g.dispose();return image;
    }
    public static void main(String[] args){
        Vision v=scene();
        Vision.Arrow left=arrow(1,5035,0,5025,5035),right=arrow(2,5070,0,5060,5070);
        add(v,left);add(v,right);
        Solver.Plan p=Solver.analyze(v,true);
        check(p.complete && p.order.get(0)==right && p.order.get(1)==left,"topological blockers and safe sequence");
        check(Solver.simulate(v,p,true),"simulation verifies all steps");
        Collections.reverse(p.order);
        check(!Solver.simulate(v,p,true),"simulation rejects premature move");
        Vision sweep=scene();
        Vision.Arrow corner=arrow(1,3040,0,5030,3030,3040),cross=arrow(2,5052,0,5048,5052);
        add(sweep,corner);add(sweep,cross);
        check(!Solver.blocking(sweep,corner,false).get(2) && Solver.blocking(sweep,corner,true).get(2),"rigid sweep protects pixels away from tip");
        Vision cycle=scene();
        add(cycle,arrow(1,5035,0,5025,5035));add(cycle,arrow(2,5060,2,5060,5070));
        check(!Solver.analyze(cycle,true).complete,"cycle rejected");
        Vision after=scene();add(after,left);
        check(Solver.removed(v,after,right) && !Solver.removed(v,v,right),"target removal and unchanged guard");
        Vision damaged=new Vision(100,100,12,90,2);damaged.background=true;add(damaged,left);
        check(!Solver.removed(v,damaged,right),"heart loss cannot verify removal");
        check(Vision.hearts(pixels(2,false).getRGB(0,0,540,1260,null,0,540),540,1260)==2,"detect two red hearts");
        check(Math.abs(Solver.screenX(5035,200,100)-71f)<.1f &&
            Math.abs(Solver.screenY(5035,300,100,100)-151.5f)<.1f,"touch coordinate transform");
        BufferedImage fixture=pixels(3,true);
        int[] data=fixture.getRGB(0,0,540,1260,null,0,540);
        Vision actual=Vision.scan(data,540,1260,1150);
        check(actual.hearts==3 && actual.unknown==0 && actual.arrows.size()==2,"separate two bent arrows");
        check(actual.arrows.stream().allMatch(a->a.dir==0 && a.path.length>50),"tip direction and full skeleton");
        for(int direction=1;direction<4;direction++){
            BufferedImage rotated=pixels(3,false);
            Graphics2D spin=rotated.createGraphics();
            spin.translate(270,640);spin.rotate(direction*Math.PI/2);
            spin.drawImage(fixture.getSubimage(115,470,280,180),-140,-90,null);
            spin.dispose();
            Vision transformed=Vision.scan(rotated.getRGB(0,0,540,1260,null,0,540),540,1260,1150);
            final int expected=direction;
            check(transformed.arrows.size()==2 && transformed.unknown==0 &&
                transformed.arrows.stream().allMatch(a->a.dir==expected),"rotated direction "+direction);
        }
        Graphics2D g=fixture.createGraphics();
        g.setColor(new Color(21,25,47));g.fillRect(240,425,63,4);g.dispose();
        actual=Vision.scan(fixture.getRGB(0,0,540,1260,null,0,540),540,1260,1150);
        check(actual.unknown>0 && !actual.safe(),"headless line blocks automation");
    }
}

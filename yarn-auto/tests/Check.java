package auto.yarn;

import java.util.*;

public class Check {
    static void check(boolean value,String name){
        if(!value)throw new AssertionError(name);
        System.out.println("PASS "+name);
    }
    static Engine board(){
        Engine e=new Engine(839);e.safe=true;Arrays.fill(e.slots,Engine.EMPTY);return e;
    }
    static void paint(int[] pixels,int x,int y,int radius,int color){
        for(int dy=-radius;dy<=radius;dy++)for(int dx=-radius;dx<=radius;dx++)
            pixels[(y+dy)*360+x+dx]=color;
    }
    public static void main(String[] args){
        Engine e=board();e.spools[0]=1;e.spools[1]=6;
        e.tiles[Engine.index(0,4)]=1;
        e.tiles[Engine.index(1,4)]=6;
        // Enclose the blue target except for the orange tile on the left.
        e.tiles[Engine.index(1,3)]=4;e.tiles[Engine.index(1,5)]=4;e.tiles[Engine.index(2,4)]=4;
        e.tiles[Engine.index(0,3)]=4;e.tiles[Engine.index(0,5)]=4;
        Planner.Move tap=Planner.plan(e,new BitSet());
        check(tap!=null && tap.cell==Engine.index(0,4),"choose move opening the next color");
        check(Planner.moves(e.tiles,1<<6,new BitSet()).isEmpty(),"interior is inaccessible");
        Engine after=board();System.arraycopy(e.tiles,0,after.tiles,0,Engine.CELLS);
        after.tiles[tap.cell]=Engine.EMPTY;
        System.arraycopy(e.spools,0,after.spools,0,e.spools.length);
        check(Engine.confirms(e,after,tap),"observed removal");
        check(!Engine.confirms(e,e,tap),"no change is not removal");
        after.slots[0]=1;
        check(!Engine.confirms(e,after,tap),"unexpected temporary slot consumption rejected");
        check(!Engine.stable(e,after),"occupied slots differ");
        check(Planner.plan(after,new BitSet()).color==6,"replan after exposing blue");
        BitSet blocked=new BitSet();blocked.set(tap.cell);
        check(Planner.plan(e,blocked)==null,"failed component excluded");
        e.slots[0]=e.slots[1]=e.slots[2]=e.slots[3]=2;
        check(Planner.plan(e,new BitSet())==null,"reserve two slots");
        check(!Engine.risk("1500원",false).isEmpty(),"purchase guard");
        check(!Engine.risk("설치",false).isEmpty()&&!Engine.risk("",true).isEmpty(),"ad/web guard");
        check(Engine.nextLabel("다음 스테이지")&&!Engine.nextLabel("광고 다음 스테이지"),"exact next-stage label");
        int h=839;
        int[] pixels=new int[360*h];
        Arrays.fill(pixels,0x4c4347);
        check(!Engine.scan(pixels,h).safe,"foreign screen blocked");
        for(float rail:new float[]{.060f,.142f,.858f,.939f}){
            int x=Math.round(360*rail);
            for(int y=250;y<400;y++)pixels[y*360+x]=0xffe8b2;
        }
        for(int i=0;i<Engine.CELLS;i++){
            int shade=i%2==0?0xf78316:0x126ef0;
            paint(pixels,Engine.x(i),e.y(i),3,shade);
        }
        for(int i=0;i<4;i++){
            int x=Math.round(360*(.256f+i*.162f));
            int c=i%2==0?0x126ef0:0xf78316;
            paint(pixels,x,h*758/1000,7,c);
            paint(pixels,x+13,h*728/1000,4,c);
        }
        Engine scanned=Engine.scan(pixels,h);
        check(scanned.safe && scanned.free()==5 && scanned.occupied==676,"screenshot geometry synthetic replay");
        paint(pixels,Math.round(360*.165f),h*669/1000,8,0xf78316);
        check(Engine.scan(pixels,h).free()==4,"occupied temporary slot observed");
    }
}

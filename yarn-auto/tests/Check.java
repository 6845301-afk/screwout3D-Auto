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
        check(scanned.safe && scanned.free()==5 && scanned.columns==4 && scanned.occupied>=650,"screenshot geometry synthetic replay");
        paint(pixels,Math.round(360*.165f),h*669/1000,8,0xf78316);
        check(Engine.scan(pixels,h).free()==4,"occupied temporary slot observed");
        level123(h);
    }
    static void digit(int[] pixels,int x,int y,int d){
        String glyph=Digits.GLYPHS[d];
        int first=5,last=0;
        for(int i=0;i<35;i++)if(glyph.charAt(i)=='1'){first=Math.min(first,i%5);last=Math.max(last,i%5);}
        for(int r=0;r<7;r++)for(int c=first;c<=last;c++)if(glyph.charAt(r*5+c)=='1')
            for(int dy=0;dy<2;dy++)for(int dx=0;dx<2;dx++)
                pixels[(y+r*2+dy)*360+x+(c-first)*2+dx]=0xffffff;
    }
    static void level123(int h){
        int[] pixels=new int[360*h];
        Arrays.fill(pixels,0x4c4347);
        Engine fixture=board();fixture.columns=3;fixture.modernGrid=true;
        for(float rail:new float[]{.060f,.142f,.858f,.939f}){
            int x=Math.round(360*rail);
            for(int y=250;y<400;y++)pixels[y*360+x]=0xffe8b2;
        }
        for(int row=0;row<31;row++)
            for(int col=5;col<21;col++){
                int cell=Engine.index(col,row);
                paint(pixels,Engine.x(cell),fixture.y(cell),3,0x047cad);
            }
        int[] colors={0xffa0da,0x008ae8,0x141414};
        for(int id=0;id<3;id++){
            int x=fixture.spoolX(id),y=fixture.spoolY(id);
            for(int dy=-11;dy<=11;dy++)for(int dx=-19;dx<=19;dx++)
                pixels[(y+dy)*360+x+dx]=colors[id];
            paint(pixels,x,y+h*29/1000,8,colors[id]);
            digit(pixels,x-12,y-8,id==2?3:1);
            digit(pixels,x+2,y-8,0);
        }
        for(int x=202;x<=216;x++)for(int y=617;y<623;y++)pixels[y*360+x]=0x004078;
        Engine observed=Engine.scan(pixels,h);
        check(observed.columns==3 && observed.visibleSpools()==3,"three-spool level 123 geometry");
        check(observed.amounts[0]==10 && observed.amounts[2]==30,"10 and 30 glyph recognition");
        check(observed.spoolColors[0]==Engine.LIGHT_PINK && Engine.color(0xdd1464)==9,"distinct pink classes");
        check(observed.linked(1) && observed.linked(2),"horizontal spool connector observed");
        int badgeY=h*562/1000;
        digit(pixels,21,badgeY-7,5);
        for(int d=0;d<12;d++)pixels[(badgeY-6+d)*360+37-d/3]=0xffffff;
        digit(pixels,42,badgeY-7,5);
        int[] gauge=Digits.read(pixels,36,badgeY,16,9,3);
        check(gauge!=null && gauge[0]==5 && gauge[2]==5,"5/5 gauge glyph");
        check(!observed.railClear() && Planner.spoolPlan(observed,new BitSet())==null,"unknown rail cannot authorize launch");
        fixture.railCapacity=fixture.railDisplay=5;
        fixture.spoolColors[0]=6;fixture.spoolColors[1]=6;fixture.spoolColors[2]=6;
        fixture.amounts[0]=10;fixture.amounts[1]=30;fixture.amounts[2]=10;
        fixture.links[0]=1<<1;fixture.links[1]=1;
        for(int i=0;i<12;i++)fixture.tiles[i]=6;
        Planner.Move planned=Planner.spoolPlan(fixture,new BitSet());
        check(planned!=null && planned.spool==2 && planned.quantity==10,"linked and oversized spools excluded");
        fixture.railMarks=1;
        check(Planner.spoolPlan(fixture,new BitSet())==null,"occupied rail blocks launch");
    }
}

package auto.yarn;

import java.util.*;

final class Engine {
    static final int W=360, SIDE=26, CELLS=SIDE*SIDE, COLORS=13, EMPTY=-1, UNKNOWN=-2;
    static final int BLACK=10, GREY=11, WHITE=12;
    final int[] tiles=new int[CELLS], slots=new int[5], spools=new int[4];
    final int height;
    int occupied;
    boolean safe;
    Engine(int height){
        this.height=height;
        Arrays.fill(tiles,EMPTY);
        Arrays.fill(slots,UNKNOWN);
        Arrays.fill(spools,UNKNOWN);
    }
    static int x(int cell){return Math.round((.192f+.0247f*(cell%SIDE))*W);}
    int y(int cell){return Math.round((.224f+.01042f*(cell/SIDE))*height);}
    static int index(int column,int row){return row*SIDE+column;}
    static int light(int p){return ((p>>16&255)+(p>>8&255)+(p&255))/3;}
    static int distance(int a,int b){
        return Math.abs((a>>16&255)-(b>>16&255))+Math.abs((a>>8&255)-(b>>8&255))+Math.abs((a&255)-(b&255));
    }
    static int color(int p){
        int r=p>>16&255,g=p>>8&255,b=p&255;
        int max=Math.max(r,Math.max(g,b)),d=max-Math.min(r,Math.min(g,b));
        if(d<30 || d*4<max){
            if(max<62)return BLACK;
            return max>193?WHITE:GREY;
        }
        float h=(max==r?(g-b)/(float)d:max==g?2+(b-r)/(float)d:4+(r-g)/(float)d)*60;
        if(h<0)h+=360;
        if(h<14 || h>=350)return 0;
        if(h<39)return 1;
        if(h<53)return max<198?3:2;
        if(h<75)return 2;
        if(h<158)return 4;
        if(h<192)return 5;
        if(h<222)return 6;
        if(h<253)return 7;
        if(h<296)return 8;
        return 9;
    }
    static int vote(int[] pixels,int cx,int cy,int radius){
        int[] votes=new int[COLORS];
        for(int dy=-radius;dy<=radius;dy+=Math.max(1,radius))
            for(int dx=-radius;dx<=radius;dx+=Math.max(1,radius)){
                int p=pixels[(cy+dy)*W+cx+dx];
                votes[color(p)]++;
            }
        int best=0;
        for(int c=1;c<COLORS;c++)if(votes[c]>votes[best])best=c;
        return votes[best]>=5?best:UNKNOWN;
    }
    static boolean cream(int p){
        int r=p>>16&255,g=p>>8&255,b=p&255;
        return r>190 && g>165 && b>108 && r>b+18 && r>=g-4;
    }
    static boolean rails(int[] p,int h){
        int edges=0;
        for(float f:new float[]{.060f,.142f,.858f,.939f}){
            boolean present=false;
            int x=Math.round(W*f);
            for(int y=h*30/100;y<h*46/100;y+=h/17)
                for(int dx=-5;dx<=5;dx++)if(cream(p[y*W+x+dx]))present=true;
            if(present)edges++;
        }
        return edges>=3;
    }
    static Engine scan(int[] pixels,int h){
        Engine e=new Engine(h);
        if(h<690 || h>1000 || pixels.length!=W*h || !rails(pixels,h))return e;
        int background=pixels[(h*202/1000)*W+W/2];
        for(int i=0;i<CELLS;i++){
            int x=x(i),y=e.y(i),center=pixels[y*W+x];
            int contrast=0,away=0;
            for(int dy=-3;dy<=3;dy+=3)for(int dx=-2;dx<=2;dx+=2){
                int p=pixels[(y+dy)*W+x+dx];
                contrast=Math.max(contrast,distance(center,p));
                if(distance(p,background)>45)away++;
            }
            if(away>=5 && (contrast>25 || distance(center,background)>100)){
                e.tiles[i]=vote(pixels,x,y,2);
                e.occupied++;
            }
        }
        int unknown=0;
        for(int i=0;i<5;i++){
            int x=Math.round(W*(.165f+i*.134f)), y=h*669/1000;
            int center=pixels[y*W+x], frame=pixels[y*W+x+16];
            int c=vote(pixels,x,y,5);
            if(c>=0 && c<BLACK && distance(center,frame)>48)e.slots[i]=c;
            else if(c==GREY && light(center)>=38 && light(center)<=97 &&
                distance(center,pixels[(y-7)*W+x])<34 &&
                distance(center,pixels[(y+7)*W+x])<34)e.slots[i]=EMPTY;
            else unknown++;
        }
        int readSpools=0;
        for(int i=0;i<4;i++){
            int x=Math.round(W*(.256f+i*.162f));
            int c=vote(pixels,x,h*758/1000,6);
            // Only use spools whose top and body agree. A neutral unknown is not a match.
            int cap=vote(pixels,x+13,h*728/1000,3);
            if(c>=0 && c==cap){e.spools[i]=c;readSpools++;}
        }
        e.safe=e.occupied>=8 && unknown==0 && readSpools>=2;
        return e;
    }
    int free(){
        int count=0;
        for(int slot:slots)if(slot==EMPTY)count++;
        return count;
    }
    static boolean stable(Engine a,Engine b){
        return a!=null && a.safe && b.safe && Arrays.equals(a.spools,b.spools) &&
            Arrays.equals(a.slots,b.slots) && difference(a,b)<=2;
    }
    static int difference(Engine a,Engine b){
        int count=0;
        for(int i=0;i<CELLS;i++)if(a.tiles[i]!=b.tiles[i])count++;
        return count;
    }
    static boolean confirms(Engine before,Engine after,Planner.Move move){
        if(!after.safe || after.free()<before.free() || after.tiles[move.cell]!=EMPTY)return false;
        int removed=0,added=0;
        for(int i=0;i<CELLS;i++){
            if(before.tiles[i]>=0 && after.tiles[i]==EMPTY)removed++;
            if(before.tiles[i]==EMPTY && after.tiles[i]>=0)added++;
        }
        return removed>added && removed<=move.cells.length+5;
    }
    static String risk(String label,boolean web){
        if(web)return "웹·광고 화면";
        if(label==null)return "";
        if(label.matches("(?is).*(결제|구매|구독|[₩$€£]|[0-9]+\\s*원|\\bpurchase\\b|\\bbilling\\b|\\bsubscribe\\b).*"))return "결제 위험";
        if(label.matches("(?is).*(광고|설치|보상 받기|watch ad|install|https?://|play store).*"))return "광고·외부 링크";
        return "";
    }
    static boolean nextLabel(String s){
        return s!=null && s.trim().matches("(?i)next level|next stage|다음 레벨|다음 단계|다음 스테이지");
    }
}

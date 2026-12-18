package auto.yarn;

import java.util.*;

final class Engine {
    static final int W=360, SIDE=26, ROWS=33, CELLS=SIDE*ROWS, COLORS=14, EMPTY=-1, UNKNOWN=-2;
    static final int BLACK=10, GREY=11, WHITE=12, LIGHT_PINK=13;
    final int[] tiles=new int[CELLS], slots=new int[5], spools=new int[4];
    final int height;
    final int[] amounts=new int[12], spoolColors=new int[12], links=new int[12], hiddenSpools=new int[12];
    final int[] counts=new int[COLORS], supply=new int[COLORS];
    int occupied,columns,mystery,railDisplay=-1,railCapacity=-1,railMarks;
    boolean layout,modernGrid;
    String diagnosis="레일 틀을 찾지 못함";
    int spoolX(int id){return Math.round(W*((columns==3?.338f:.256f)+.162f*(id%columns)));}
    int spoolY(int id){return Math.round(height*(.727f+.076f*(id/columns)));}
    boolean front(int id){return columns>0 && id>=0 && id<columns;}
    boolean railClear(){return railDisplay==5 && railCapacity==5 && railMarks==0;}
    boolean ready(){return safe && railClear() && free()>=2;}
    int visibleSpools(){int n=0;for(int i=0;i<columns;i++)if(spoolColors[i]>=0)n++;return n;}
    int readableAmounts(){int n=0;for(int i=0;i<columns;i++)if(amounts[i]>0)n++;return n;}
    boolean linked(int id){return id>=0 && links[id]!=0;}
    boolean safe;
    Engine(int height){
        this.height=height;
        Arrays.fill(tiles,EMPTY);
        Arrays.fill(slots,UNKNOWN);
        Arrays.fill(spools,UNKNOWN);
        Arrays.fill(amounts,-1);
        Arrays.fill(spoolColors,UNKNOWN);
    }
    static int x(int cell){return Math.round((.192f+.0247f*(cell%SIDE))*W);}
    int y(int cell){return Math.round((modernGrid?.195f:.224f)*height + .0245f*W*(cell/SIDE));}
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
        return max>=204 && Math.min(r,Math.min(g,b))>=95?LIGHT_PINK:9;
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
        if(h<650 || h>1050 || pixels.length!=W*h || !rails(pixels,h))return e;
        e.layout=true;
        e.readSpools(pixels);
        e.modernGrid=e.columns==3;
        int background=pixels[(h*185/1000)*W+W/2];
        for(int i=0;i<CELLS;i++){
            int x=x(i),y=e.y(i);
            if(y>h*519/1000)continue;
            int center=pixels[y*W+x],away=0,contrast=0;
            for(int dy=-3;dy<=3;dy+=3)for(int dx=-2;dx<=2;dx+=2){
                int p=pixels[(y+dy)*W+x+dx];
                contrast=Math.max(contrast,distance(center,p));
                if(distance(p,background)>45)away++;
            }
            if(away>=5 && (contrast>25 || distance(center,background)>100)){
                int color=Digits.question(pixels,x,y)?UNKNOWN:vote(pixels,x,y,2);
                e.tiles[i]=color;
                if(color>=0)e.counts[color]++;else e.mystery++;
                e.occupied++;
            }
        }
        int unknown=0;
        for(int i=0;i<5;i++){
            int x=Math.round(W*(.165f+i*.134f)), y=h*669/1000;
            int center=pixels[y*W+x], frame=pixels[y*W+x+16];
            int c=vote(pixels,x,y,5);
            if(c>=0 && c!=GREY && distance(center,frame)>48)e.slots[i]=c;
            else if(c==GREY && light(center)>=38 && light(center)<=97 &&
                distance(center,pixels[(y-7)*W+x])<34 &&
                distance(center,pixels[(y+7)*W+x])<34)e.slots[i]=EMPTY;
            else unknown++;
        }
        int[] badge=Digits.read(pixels,36,h*562/1000,16,9,3);
        if(badge!=null){e.railDisplay=badge[0];e.railCapacity=badge[2];}
        for(int y=h*248/1000;y<h*480/1000;y+=5)
            for(int x:new int[]{36,324}){
                int c=color(pixels[y*W+x]);
                if(c<BLACK && !cream(pixels[y*W+x]))e.railMarks++;
            }
        e.safe=e.occupied>=8 && unknown==0 && e.visibleSpools()>=2;
        e.diagnosis=e.occupied<8?"중앙 실 판독 부족":
            unknown>0?"임시 슬롯 판독 "+(5-unknown)+"/5":
            e.visibleSpools()<2?"실패 색상 판독 "+e.visibleSpools()+"/"+e.columns:
            !e.railClear()?"레일 상태 미확인":
            e.readableAmounts()==0?"실패 수량 미확인":"판독 완료";
        return e;
    }
    private void readSpools(int[] pixels){
        int best=-1,realized=0;
        for(int candidate:new int[]{3,4}){
            columns=candidate;
            int score=0;
            for(int id=0;id<candidate;id++){
                int x=spoolX(id),y=spoolY(id);
                int c=vote(pixels,x,y+height*29/1000,4);
                int left=vote(pixels,x-13,y,3),right=vote(pixels,x+13,y,3);
                int outside=pixels[y*W+x-23];
                int body=pixels[(y+height*29/1000)*W+x];
                if(c>=0 && (left==c || right==c) && distance(body,outside)>36){
                    int[] value=Digits.read(pixels,x,y-2,14,8,2);
                    score+=value==null?2:5;
                }
            }
            if(score>best){best=score;realized=candidate;}
        }
        columns=realized;
        for(int id=0;id<columns*3;id++){
            int x=spoolX(id),y=spoolY(id);
            int c=vote(pixels,x,y+height*29/1000,4);
            int left=vote(pixels,x-13,y,3),right=vote(pixels,x+13,y,3);
            if(c>=0 && (left==c || right==c) && distance(pixels[(y+height*29/1000)*W+x],pixels[y*W+x-23])>36){
                spoolColors[id]=c;
                int[] value=Digits.read(pixels,x,y-2,14,8,2);
                if(value!=null)amounts[id]=10*value[0]+value[1];
            }else{
                int icon=pixels[(y-3)*W+x];
                int hue=color(icon);
                if(hue==9 || hue==LIGHT_PINK)hiddenSpools[id]=1;
            }
            if(front(id))spools[id]=spoolColors[id];
            if(id%columns>0 && connector(pixels,x-29,y+height/85,false))connect(id-1,id);
            if(id>=columns && connector(pixels,x,y-height*38/1000,true))connect(id-columns,id);
        }
    }
    private boolean connector(int[] pixels,int x,int y,boolean vertical){
        int line=0;
        for(int d=-4;d<=4;d++){
            int xx=x+(vertical?0:d),yy=y+(vertical?d:0);
            int center=pixels[yy*W+xx];
            int shoulder=pixels[(yy+(vertical?0:6))*W+xx+(vertical?7:0)];
            if(distance(center,shoulder)>45 && (light(center)<50 || color(center)<BLACK))line++;
        }
        return line>=7;
    }
    private void connect(int a,int b){links[a]|=1<<b;links[b]|=1<<a;}
    int free(){
        int count=0;
        for(int slot:slots)if(slot==EMPTY)count++;
        return count;
    }
    static boolean stable(Engine a,Engine b){
        return a!=null && a.safe && b.safe && Arrays.equals(a.spools,b.spools) &&
            Arrays.equals(a.slots,b.slots) && Arrays.equals(a.amounts,b.amounts) &&
            Arrays.equals(a.links,b.links) && a.columns==b.columns && a.railMarks==b.railMarks &&
            a.railDisplay==b.railDisplay && a.railCapacity==b.railCapacity && difference(a,b)<=2;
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

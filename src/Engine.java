package auto.screw;

import java.util.*;

final class Engine {
    static final int W=360, COLORS=24;
    static final class Screw {
        final int x,y,color,quality;
        Screw(int x,int y,int color,int quality){
            this.x=x; this.y=y; this.color=color; this.quality=quality;
        }
    }
    final List<Screw> screws=new ArrayList<>();
    final int[] room=new int[COLORS], stored=new int[COLORS];
    int free;
    static int hue(int p){
        int r=p>>16&255,g=p>>8&255,b=p&255;
        int m=Math.max(r,Math.max(g,b)), d=m-Math.min(r,Math.min(g,b));
        if(m<75 || d<50 || d*3<m) return -1;
        float h=m==r?(g-b)/(float)d:m==g?2+(b-r)/(float)d:4+(r-g)/(float)d;
        return Math.round(4*h+24)%24;
    }
    static boolean close(int a,int b){
        return a>=0 && b>=0 && (Math.abs(a-b)<=1 || Math.abs(a-b)==23);
    }
    static int light(int p){return ((p>>16&255)+(p>>8&255)+(p&255))/3;}
    static final int[] DX={10,9,5,0,-5,-9,-10,-9,-5,0,5,9};
    static final int[] DY={0,5,9,10,9,5,0,-5,-9,-10,-9,-5};
    // Detect a coloured circular rim with a contrasting recess and outer boundary.
    static Screw ring(int[] p,int x,int y,int r,boolean slot){
        int i=y*W+x, c=hue(p[i+r]), center=light(p[i]), same=0, edge=0, contrast=0;
        if(!slot && c<0) return null;
        for(int k=0;k<12;k++){
            int a=p[i+DX[k]*r/10+W*(DY[k]*r/10)];
            int b=p[i+DX[k]*(r+5)/10+W*(DY[k]*(r+5)/10)];
            if(close(c,hue(a)) || (slot && c<0 && hue(a)<0)) same++;
            if(Math.abs(light(a)-light(b))>24 || hue(a)!=hue(b)) edge++;
            if(Math.abs(light(a)-center)>26) contrast++;
        }
        return same>=10 && edge>=8 && contrast>=8 ? new Screw(x,y,c,same+edge+contrast):null;
    }
    static Engine scan(int[] p,int h,int boxY,int slotY,int bottom){
        Engine e=new Engine();
        // Each dark empty socket inherits the colour of the surrounding tray.
        for(int row:new int[]{boxY,slotY}){
            for(int x=18;x<W-17;x++){
                int i=row*W+x;
                if(light(p[i])>145 && hue(p[i])<0) continue;
                Screw s=ring(p,x,row,12,row==slotY);
                if(s==null) continue;
                int inside=hue(p[i]);
                if(row==slotY){
                    if(inside>=0) e.stored[inside]++;
                    else if(light(p[i])<120) e.free++;
                }else if(inside<0 && light(p[i])<120) e.room[s.color]++;
                x+=23;
            }
        }
        for(int y=slotY+32;y<Math.min(h-19,bottom);y+=2)
            for(int x=20;x<W-19;x+=2){
                for(int r=6;r<=12;r+=2){
                    Screw s=ring(p,x,y,r,false);
                    if(s==null) continue;
                    int j=0;
                    for(;j<e.screws.size();j++){
                        Screw t=e.screws.get(j);
                        if(Math.abs(t.x-x)<17 && Math.abs(t.y-y)<17){
                            if(s.quality>t.quality) e.screws.set(j,s);
                            break;
                        }
                    }
                    if(j==e.screws.size()) e.screws.add(s);
                    break;
                }
            }
        return e;
    }
    int bin(int c){
        for(int d:new int[]{0,1,-1}){
            int b=(c+d+24)%24;
            if(room[b]>0) return b;
        }
        return -1;
    }
    boolean board(){
        int n=0;
        for(int a:room) n+=a;
        return n>0 && n<=18 && free<=10;
    }
    // Prefer completing trays, then direct matches. Reserve the last spare slot.
    Screw choose(){
        if(!board()) return null;
        Screw best=null;
        int max=Integer.MIN_VALUE;
        for(Screw s:screws){
            int b=bin(s.color);
            if(b<0 && free<2) continue;
            int available=0;
            for(Screw t:screws) if(close(t.color,s.color)) available++;
            int score=s.quality+(b<0 ? -200-10*stored[s.color] :
                200+(available>=room[b]?100:0)-8*room[b]);
            if(score>max){max=score;best=s;}
        }
        return best;
    }
    static boolean danger(String label){
        return label.toLowerCase(Locale.ROOT).matches("(?s).*(광고|결제|구매|상점|보상|구독|원[ ]*$|[₩$€£¥₹]|purchase|buy|shop|reward|watch|sponsor|payment|subscribe|install|\\bad(s)?\\b).*");
    }
    static boolean advance(String label){
        return label.trim().toLowerCase(Locale.ROOT).matches("next level|next stage|다음 단계|다음 스테이지|무료 재도전|무료 다시하기|free retry|retry for free");
    }
}

package auto.screw;

import java.util.*;

final class Engine {
    static final int W=360, COLORS=26;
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
        if(a>=24 || b>=24)return a==b;
        return a>=0 && b>=0 && (Math.abs(a-b)<=1 || Math.abs(a-b)==23);
    }
    static int light(int p){return ((p>>16&255)+(p>>8&255)+(p&255))/3;}
    static final int[] DX={10,9,5,0,-5,-9,-10,-9,-5,0,5,9};
    static final int[] DY={0,5,9,10,9,5,0,-5,-9,-10,-9,-5};
    static final int BROWN=24, WHITE=25;
    int top,bottom,slots,trays;
    static boolean socket(int[] p,int i){
        int n=0;
        for(int d:new int[]{0,-3,3,-3*W,3*W}){
            int v=p[i+d];
            if(light(v)>=42 && light(v)<=143 && hue(v)<0)n++;
        }
        return n>=4;
    }
    static boolean sky(int v){
        int r=v>>16&255,g=v>>8&255,b=v&255;
        return b>195 && b>=g && g-r>18 && g>160;
    }
    static int paint(int v){
        int r=v>>16&255,g=v>>8&255,b=v&255;
        if(r>g+8 && g>b+6 && r<186 && r-b>=25)return BROWN;
        if(light(v)>211 && Math.max(r,Math.max(g,b))-Math.min(r,Math.min(g,b))<25)return WHITE;
        return hue(v);
    }
    // Five sockets on the sky background, approximately 44 px apart at width 360.
    void readSlots(int[] p,int row){
        for(int y=row-10;y<=row+10;y++){
            int empty=0,occupied=0;
            int[] colors=new int[COLORS];
            for(int x=92;x<=268;x+=44){
                int i=y*W+x;
                if(!sky(p[i-17]) || !sky(p[i+17]))continue;
                if(socket(p,i))empty++;
                else {
                    int c=paint(p[i]);
                    if(c>=0 && !sky(p[i]) && paint(p[i+3])==c){
                        colors[c]++;occupied++;
                    }
                }
            }
            if(empty+occupied>slots || (empty+occupied==slots && empty>free)){
                slots=empty+occupied;free=empty;
                System.arraycopy(colors,0,stored,0,COLORS);
            }
        }
    }
    // Triangular socket positions. Read colour from the frame, never the pale interior.
    void readTrays(int[] p,int row){
        for(int x:new int[]{42,134,226,318}){
            int best=0,color=-1;
            for(int y=row-7;y<=row+7;y++){
                int i=y*W+x;
                int c=paint(p[i-32]);
                if(c<0 || paint(p[i+32])!=c || sky(p[i-32]) || light(p[i])<165)continue;
                int holes=0;
                for(int d:new int[]{-11*W,12*W-14,12*W+14}){
                    if(socket(p,i+d) && light(p[i+d-10])>170 && light(p[i+d+10])>170)holes++;
                }
                if(holes>best){best=holes;color=c;}
            }
            if(best>0){room[color]+=best;trays++;}
        }
    }
    // Oblique heads have an elliptical outline and a shallow, darker cross.
    static Screw head(int[] p,int x,int y,int rx,int ry){
        int i=y*W+x,c=paint(p[i+rx]);
        if(c<0 || sky(p[i+rx]))return null;
        int rim=0,edge=0,shadow=0;
        for(int k=0;k<12;k++){
            int a=p[i+DX[k]*rx/10+W*(DY[k]*ry/10)];
            int b=p[i+DX[k]*(rx+6)/10+W*(DY[k]*(ry+6)/10)];
            if(close(c,paint(a)))rim++;
            if(!close(c,paint(b)) || Math.abs(light(a)-light(b))>38)edge++;
            if(light(a)-light(p[i])>=12)shadow++;
        }
        return rim>=10 && edge>=8 && shadow>=6 ? new Screw(x,y,c,rim+edge+shadow):null;
    }
    static final int[][] RADII={{7,9},{9,7},{7,7},{9,9},{10,6},{10,10}};
    static Engine scan(int[] p,int h,int boxY,int slotY,int limit){
        Engine e=new Engine();
        e.top=Math.max(slotY+25,h*32/100);
        e.bottom=Math.min(limit,h*83/100);
        if(boxY<32 || slotY<boxY+20 || slotY>=h-20 || e.bottom<=e.top)return e;
        e.readSlots(p,slotY);
        e.readTrays(p,boxY);
        if(!e.board())return e;
        for(int y=e.top+16;y<e.bottom-16;y+=2)
            for(int x=20;x<W-19;x+=2){
                if(x<39 && y>h*72/100)continue; // vertical slider
                for(int[] r:RADII){
                    Screw s=head(p,x,y,r[0],r[1]);
                    if(s==null)continue;
                    int j=0;
                    for(;j<e.screws.size();j++){
                        Screw t=e.screws.get(j);
                        if(Math.abs(t.x-x)<17 && Math.abs(t.y-y)<17){
                            if(s.quality>t.quality)e.screws.set(j,s);
                            break;
                        }
                    }
                    if(j==e.screws.size())e.screws.add(s);
                    break;
                }
            }
        return e;
    }
    String reason(){
        if(slots!=5)return "슬롯 "+slots+"/5";
        if(!board())return "보관함 불명";
        if(screws.isEmpty())return "나사 미확인";
        return "";
    }
    static String risk(String label,boolean web,int top,int bottom,int height){
        String s=label.toLowerCase(Locale.ROOT);
        if(s.matches("(?s).*(결제|구매|상점|구독|[0-9] *원|[₩$€£¥₹]|purchase|buy|shop|payment|subscribe|billing).*"))return "결제·상점";
        boolean banner=height>0 && top>=height*90/100 && bottom>top && bottom<=height;
        if(banner)return "";
        if(web)return "웹 화면";
        if(s.matches("(?s).*(설치|열기|install|https?://|play store|\\bopen\\b).*"))return "외부 링크";
        if(s.matches("(?s).*(광고|보상|reward|watch|sponsor|\\bads?\\b).*"))return "광고·보상";
        return "";
    }
    int bin(int c){
        if(c>=24)return room[c]>0?c:-1;
        for(int d:new int[]{0,1,-1}){
            int b=(c+d+24)%24;
            if(room[b]>0) return b;
        }
        return -1;
    }
    boolean board(){
        int n=0;
        for(int a:room) n+=a;
        return slots==5 && trays>0 && n>0 && n<=12;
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
    static boolean advance(String label){
        return label.trim().toLowerCase(Locale.ROOT).matches("next level|next stage|다음 단계|다음 스테이지|무료 재도전|무료 다시하기|free retry|retry for free");
    }
}

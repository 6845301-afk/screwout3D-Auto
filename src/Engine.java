package auto.screw;

import java.util.*;

final class Engine {
    static final int W=360, COLORS=26;
    static final class Screw {
        final int x,y,color,quality;
        final int surroundings;
        Screw(int x,int y,int color,int quality){this(x,y,color,quality,0);}
        Screw(int x,int y,int color,int quality,int surroundings){
            this.x=x; this.y=y; this.color=color; this.quality=quality;this.surroundings=surroundings;
        }
    }
    final List<Screw> screws=new ArrayList<>();
    final int[] room=new int[COLORS], stored=new int[COLORS];
    int free;
    final int[] slotColors=new int[5], trayHoles=new int[4], trayColors={-1,-1,-1,-1};
    int[] pixels;
    static final int EMPTY=-1, UNKNOWN=-2;
    static final int MIN_FREE_FOR_TAP=2;
    boolean canTap(){return board() && free>=MIN_FREE_FOR_TAP;}
    int patchChange(Engine after,Screw target){
        if(pixels==null || after.pixels==null || pixels.length!=after.pixels.length)return 0;
        int changed=0;
        for(int dy=-8;dy<=8;dy+=4)for(int dx=-8;dx<=8;dx+=4){
            int pos=(target.y+dy)*W+target.x+dx;
            int a=pixels[pos], b=after.pixels[pos];
            int difference=Math.abs((a>>16&255)-(b>>16&255))+
                Math.abs((a>>8&255)-(b>>8&255))+Math.abs((a&255)-(b&255));
            if(difference>70)changed++;
        }
        return changed;
    }
    boolean oneTrayHoleFilled(Engine after){
        if(free!=after.free)return false;
        int filled=0;
        for(int index=0;index<trayHoles.length;index++){
            int from=trayHoles[index], to=after.trayHoles[index];
            if(from==to)continue;
            if(from-to!=1 || from==1 || !close(trayColors[index],after.trayColors[index]))return false;
            filled++;
        }
        return filled==1;
    }
    boolean oneNewOccupiedSlot(Engine after){
        if(slots!=5 || after.slots!=5 || free-after.free!=1)return false;
        int changes=0;
        for(int i=0;i<5;i++){
            int from=slotColors[i],to=after.slotColors[i];
            if(from==UNKNOWN || to==UNKNOWN)return false;
            if(from==EMPTY && to>=0)changes++;
            else if((from==EMPTY)!=(to==EMPTY))return false;
        }
        return changes==1;
    }
    final int[] grid=new int[Navigator.COLS*Navigator.ROWS];
    static int gx(int i){return 24+(i%Navigator.COLS)*10;}
    int gy(int i){return top+(2*(i/Navigator.COLS)+1)*(bottom-top)/(2*Navigator.ROWS);}
    static int frame(int[] p,int i){
        int a=paint(p[i]),b=paint(p[i-W*3]),c=paint(p[i+W*3]);
        if(a>=0 && (close(a,b)||close(a,c)))return a;
        return close(b,c)?b:-1;
    }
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
        int bestOffset=Integer.MAX_VALUE;
        for(int y=row-10;y<=row+10;y++){
            int empty=0,occupied=0;
            int[] colors=new int[COLORS];
            int[] positions=new int[5];
            Arrays.fill(positions,UNKNOWN);
            for(int x=92;x<=268;x+=44){
                int i=y*W+x;
                if(!sky(p[i-17]) || !sky(p[i+17]))continue;
                int index=(x-92)/44;
                if(socket(p,i)){empty++;positions[index]=EMPTY;}
                else {
                    int c=paint(p[i]);
                    if(c>=0 && !sky(p[i]) && paint(p[i+3])==c){
                        colors[c]++;occupied++;positions[index]=c;
                    }
                }
            }
            if(empty+occupied>slots || (empty+occupied==slots && (empty<free || (empty==free && Math.abs(y-row)<bestOffset)))){
                slots=empty+occupied;free=empty;bestOffset=Math.abs(y-row);
                System.arraycopy(positions,0,slotColors,0,5);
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
                int c=frame(p,i-32);
                if(c<0 || !close(frame(p,i+32),c) || (sky(p[i-32]) && (p[i-32]>>16&255)>120) || light(p[i])<165)continue;
                int holes=0;
                for(int d:new int[]{-11*W,12*W-14,12*W+14}){
                    if(socket(p,i+d) && light(p[i+d-10])>170 && light(p[i+d+10])>170)holes++;
                }
                if(holes>best){
                    best=holes;color=c;
                    int mid=paint(p[i-32+3*W]);
                    if(close(c,mid) && mid==paint(p[i+32+3*W]))color=mid;
                }
            }
            if(best>0){
                room[color]+=best;trays++;
                trayHoles[x/92]=best;trayColors[x/92]=color;
            }
        }
    }
    // Oblique heads have an elliptical outline and a shallow, darker cross.
    static Screw head(int[] p,int x,int y,int rx,int ry){
        int i=y*W+x,c=paint(p[i+rx]);
        if(c<0 || sky(p[i+rx]))return null;
        int rim=0,edge=0,shadow=0,outside=0;
        for(int k=0;k<12;k++){
            int a=p[i+DX[k]*rx/10+W*(DY[k]*ry/10)];
            int b=p[i+DX[k]*(rx+6)/10+W*(DY[k]*(ry+6)/10)];
            if(close(c,paint(a)))rim++;
            if(!close(c,paint(b)))outside++;
            if(!close(c,paint(b)) || Math.abs(light(a)-light(b))>38)edge++;
            if(light(a)-light(p[i])>=12)shadow++;
            if(rim<k-1 || edge<k-3 || shadow<k-5)return null;
        }
        if(rim<10 || edge<8 || shadow<6)return null;
        // Reject a broad structure seam: the central recess must brighten again on both axes.
        int center=light(p[i]), corners=0;
        for(int dx=-1;dx<=1;dx+=2)for(int dy=-1;dy<=1;dy+=2)
            if(light(p[i+dx*rx/2+W*(dy*ry/2)])>center+8)corners++;
        int quality=rim+edge+shadow-(outside<5?9:0)-(corners<2?9:0);
        int surroundings=0;
        for(int k=0;k<12;k++){
            int pixel=p[i+DX[k]*(rx+8)/10+W*(DY[k]*(ry+8)/10)];
            int color=paint(pixel);
            if(!sky(pixel) && color>=0 && !close(color,c))surroundings|=1<<color;
        }
        // Orange seams next to matte brown panels can form a false rim.
        if((c==2 || c==3) && (surroundings&(1<<BROWN))!=0){
            int baseline=0;
            for(int u=-1;u<=1;u++)for(int v=-1;v<=1;v++)baseline+=light(p[i+u+W*v]);
            int opposite=Integer.MIN_VALUE;
            for(int k:new int[]{0,2,3,5}){
                int shift=DX[k]*4/10+W*(DY[k]*4/10);
                opposite=Math.max(opposite,Math.min(light(p[i-shift]),light(p[i+shift])));
            }
            if(opposite-baseline/9<16)quality=Math.min(quality,28);
        }
        return new Screw(x,y,c,quality,surroundings);
    }
    static final int[][] RADII={{7,9},{9,7},{7,7},{9,9},{10,6},{10,10},{6,10},{11,5},{5,11}};
    static Engine scan(int[] p,int h,int boxY,int slotY,int limit){
        Engine e=new Engine();
        e.pixels=p;
        e.top=Math.max(slotY+25,h*32/100);
        e.bottom=Math.min(limit,h*83/100);
        if(boxY<32 || boxY>=h-26 || slotY<boxY+20 || slotY>=h-20 || e.bottom<=e.top)return e;
        e.readSlots(p,slotY);
        e.readTrays(p,boxY);
        if(!e.board())return e;
        for(int i=0;i<e.grid.length;i++)e.grid[i]=p[e.gy(i)*W+gx(i)];
        for(int y=e.top+16;y<e.bottom-16;y+=2)
            for(int x=20;x<W-19;x+=2){
                if(x<39 && y>h*72/100)continue; // vertical slider
                if(sky(p[y*W+x]) && sky(p[y*W+x+7]) && sky(p[y*W+x-7]))continue;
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
    // Simulate visible moves within a bounded search budget.
    Screw choose(){return choose(Collections.emptyList(),true);}
    Screw choose(List<Screw> blocked,boolean allowSpare){
        if(!canTap())return null;
        List<Screw> options=new ArrayList<>();
        for(Screw s:screws)
            if(s.quality>=29 && !Navigator.near(blocked,s) && (bin(s.color)>=0 || (allowSpare && free>=2)))
                options.add(s);
        options.sort((a,b)->Integer.compare((bin(b.color)>=0?100:0)+b.quality,(bin(a.color)>=0?100:0)+a.quality));
        if(options.size()>12)options=options.subList(0,12);
        int depth=searchDepth(options.size(),free);
        int highest=Integer.MIN_VALUE;
        Screw best=null;
        for(int i=0;i<options.size();i++){
            int score=value(options,i,0,free,depth);
            if(score>highest){highest=score;best=options.get(i);}
        }
        return best;
    }
    static int searchDepth(int candidates,int empty){
        if(candidates<=5)return Math.min(candidates,empty<=2?5:4);
        return candidates<=9?3:2;
    }
    private int value(List<Screw> options,int i,int used,int empty,int depth){
        Screw s=options.get(i);
        int b=bin(s.color);
        if(b<0 && empty<2)return -10000;
        int score=s.quality;
        if(b>=0){
            score+=100;
            if(--room[b]==0)score+=120;
        }else{
            score-=65+stored[s.color]*10;
            empty--;
        }
        int future=0;
        used|=1<<i;
        if(depth>1)for(int j=0;j<options.size();j++){
            if((used&(1<<j))==0)future=Math.max(future,value(options,j,used,empty,depth-1));
        }
        if(b>=0)room[b]++;
        return score+future*3/4;
    }
    static boolean advance(String label){
        return label.trim().toLowerCase(Locale.ROOT).matches("next level|next stage|다음 단계|다음 스테이지|무료 재도전|무료 다시하기|free retry|retry for free");
    }
}

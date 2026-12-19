package auto.arrows;

import java.util.*;

final class Vision {
    static final int WIDTH=540;
    static final int[] DX={1,0,-1,0},DY={0,1,0,-1};
    static final class Arrow {
        final int id,tip,dir,tap,stroke;
        final int[] pixels,path;
        Arrow(int id,int tip,int dir,int tap,int stroke,int[] pixels,int[] path){
            this.id=id;this.tip=tip;this.dir=dir;this.tap=tap;this.stroke=stroke;
            this.pixels=pixels;this.path=path;
        }
    }
    final int w,h,top,bottom,hearts;
    final int[] owner;
    final List<Arrow> arrows=new ArrayList<>();
    int ink,unknown;
    boolean background;
    Vision(int w,int h,int top,int bottom,int hearts){
        this.w=w;this.h=h;this.top=top;this.bottom=bottom;this.hearts=hearts;owner=new int[w*h];
    }
    boolean safe(){return background && hearts>0 && unknown==0 && !arrows.isEmpty();}
    String reason(){
        if(!background)return "밝은 퍼즐 화면 확인 필요";
        if(hearts<=0)return "하트 판독 실패";
        if(unknown>0)return "경로 또는 화살촉 불명 "+unknown+"개";
        if(arrows.isEmpty())return "화살표 없음";
        return "판독 완료";
    }
    static boolean dark(int p){
        int r=p>>16&255,g=p>>8&255,b=p&255;
        return r<100 && g<105 && b<148 && Math.max(r,g)<=b+20;
    }
    static boolean red(int p){
        return (p>>16&255)>174 && (p>>16&255)-(p>>8&255)>48 && (p>>16&255)-(p&255)>34;
    }
    static int hearts(int[] pixels,int w,int h){
        int[] projection=new int[w];
        for(int y=h*4/100;y<h*17/100;y++)
            for(int x=w/4;x<3*w/4;x++)if(red(pixels[y*w+x]))projection[x]++;
        int seen=0,start=-1;
        for(int x=w/4;x<=3*w/4;x++){
            if(projection[x]>=w/100){
                if(start<0)start=x;
            }else if(start>=0){
                int width=x-start;
                if(width<w/42 || width>w/12)return -1;
                seen++;start=-1;
            }
        }
        return seen>0 && seen<=5?seen:-1;
    }
    static Vision scan(int[] rgb,int w,int h,int overlayTop){
        int top=h*18/100,bottom=Math.min(h*87/100,overlayTop);
        Vision frame=new Vision(w,h,top,bottom,hearts(rgb,w,h));
        if(bottom-top<h/3)return frame;
        int bright=0,samples=0;
        for(int y=top;y<bottom;y+=17)for(int x=w/24;x<w-w/24;x+=17){
            int p=rgb[y*w+x];samples++;
            if((p>>16&255)>175 && (p>>8&255)>175 && (p&255)>175)bright++;
        }
        frame.background=bright*100>=samples*77;
        if(!frame.background)return frame;
        int[] ids=frame.owner,queue=new int[w*h];
        int margin=w/28;
        for(int y=top;y<bottom;y++)for(int x=margin;x<w-margin;x++){
            int i=y*w+x;
            if(dark(rgb[i])){ids[i]=-1;frame.ink++;}
        }
        if(frame.ink>w*(bottom-top)/3){frame.background=false;return frame;}
        int id=0;
        for(int y=top;y<bottom;y++)for(int x=margin;x<w-margin;x++){
            int p=y*w+x;
            if(ids[p]!=-1)continue;
            id++;
            if(id>280){frame.unknown++;return frame;}
            int count=1;queue[0]=p;ids[p]=id;
            for(int at=0;at<count;at++){
                int cell=queue[at];
                for(int d=0;d<4;d++){
                    int next=cell+DX[d]+w*DY[d];
                    if(ids[next]==-1){ids[next]=id;queue[count++]=next;}
                }
            }
            if(count<4){for(int i=0;i<count;i++)ids[queue[i]]=0;continue;}
            int[] pixels=Arrays.copyOf(queue,count);
            Arrow a=frame.trace(id,pixels);
            if(a==null)frame.unknown++;else frame.arrows.add(a);
        }
        return frame;
    }
    boolean same(int id,int x,int y){
        return x>=0 && x<w && y>=top && y<bottom && owner[y*w+x]==id;
    }
    int run(int id,int x,int y,int dx,int dy,int max){
        if(!same(id,x,y))return 0;
        int count=1;
        for(int sign:new int[]{-1,1})
            for(int n=1;n<=max && same(id,x+dx*n*sign,y+dy*n*sign);n++)count++;
        return count;
    }
    private Arrow trace(int id,int[] pixels){
        if(pixels.length<18)return null;
        int[] widths=new int[32];
        for(int p:pixels){
            int x=p%w,y=p/w;
            if(x==w/28 || x==w-w/28-1 || y==top || y==bottom-1)return null;
            int width=Math.min(run(id,x,y,1,0,15),run(id,x,y,0,1,15));
            widths[width]++;
        }
        int stroke=1,half=pixels.length/2;
        while(stroke<31 && (half-=widths[stroke])>0)stroke++;
        if(stroke>15)return null;
        int best=-1,tip=-1,dir=-1;
        List<int[]> candidates=new ArrayList<>();
        int limit=Math.max(4,stroke*4);
        for(int p:pixels){
            int x=p%w,y=p/w;
            for(int d=0;d<4;d++){
                int dx=DX[d],dy=DY[d],sx=-dy,sy=dx;
                if(same(id,x+dx,y+dy))continue;
                int apex=run(id,x,y,sx,sy,limit);
                if(apex>stroke+1)continue;
                int peak=0,at=0;
                for(int z=1;z<=limit;z++){
                    int span=run(id,x-z*dx,y-z*dy,sx,sy,limit);
                    if(span>peak){peak=span;at=z;}
                }
                if(peak<Math.max(stroke+3,stroke*2) || at<2)continue;
                int neck=at+Math.max(3,stroke*2);
                int stem=run(id,x-neck*dx,y-neck*dy,sx,sy,limit);
                if(stem==0 || stem>stroke+2 || peak<stem+3)continue;
                int left=0,right=0;
                while(left<limit && same(id,x-at*dx-(left+1)*sx,y-at*dy-(left+1)*sy))left++;
                while(right<limit && same(id,x-at*dx+(right+1)*sx,y-at*dy+(right+1)*sy))right++;
                if(Math.min(left,right)<stroke || Math.abs(left-right)>Math.max(2,stroke))continue;
                int score=peak*7-Math.abs(left-right)*4-apex;
                candidates.add(new int[]{p,d,score});
                if(score>best){best=score;tip=p;dir=d;}
            }
        }
        if(tip<0)return null;
        for(int[] other:candidates){
            if(other[2]<best-5)continue;
            if(other[1]!=dir || Math.abs(other[0]%w-tip%w)+Math.abs(other[0]/w-tip/w)>stroke*2+2)return null;
        }
        int[] path=skeleton(id,pixels,tip,stroke);
        if(path.length<stroke*3)return null;
        int tap=path[Math.min(path.length-1,Math.max(stroke*5,path.length/3))];
        return new Arrow(id,tip,dir,tap,stroke,pixels,path);
    }
    // Thin only the component's bounding box. Verify that one path covers the skeleton.
    private int[] skeleton(int id,int[] pixels,int tip,int stroke){
        int minX=w,maxX=0,minY=h,maxY=0;
        for(int p:pixels){
            minX=Math.min(minX,p%w);maxX=Math.max(maxX,p%w);
            minY=Math.min(minY,p/w);maxY=Math.max(maxY,p/w);
        }
        int ww=maxX-minX+3,hh=maxY-minY+3;
        boolean[] map=new boolean[ww*hh];
        int[] discard=new int[map.length];
        for(int p:pixels)map[(p/w-minY+1)*ww+p%w-minX+1]=true;
        boolean changed;
        int rounds=0;
        do{
            changed=false;
            for(int pass=0;pass<2;pass++){
                int take=0;
                for(int y=1;y<hh-1;y++)for(int x=1;x<ww-1;x++){
                    int p=y*ww+x;
                    if(!map[p])continue;
                    int code=(map[p-ww]?1:0)|(map[p-ww+1]?2:0)|(map[p+1]?4:0)|(map[p+ww+1]?8:0)|
                        (map[p+ww]?16:0)|(map[p+ww-1]?32:0)|(map[p-1]?64:0)|(map[p-ww-1]?128:0);
                    int neighbors=Integer.bitCount(code);
                    if(neighbors<2 || neighbors>6 || Integer.bitCount(code & ~((code<<1)|(code>>7)))!=1)continue;
                    if(pass==0?((code&21)==21 || (code&84)==84):((code&69)==69 || (code&81)==81))continue;
                    discard[take++]=p;
                }
                for(int i=0;i<take;i++)map[discard[i]]=false;
                changed|=take>0;
            }
        }while(changed && ++rounds<24);
        int head=-1,distance=Integer.MAX_VALUE,total=0;
        for(int i=0;i<map.length;i++)if(map[i]){
            total++;
            int d=Math.abs(i%ww+minX-1-tip%w)+Math.abs(i/ww+minY-1-tip/w);
            if(d<distance){head=i;distance=d;}
        }
        if(head<0 || distance>stroke*3+3)return new int[0];
        int[] parents=new int[map.length];Arrays.fill(parents,-2);
        int tail=1;discard[0]=head;parents[head]=-1;
        for(int i=0;i<tail;i++){
            int p=discard[i];
            for(int dy=-1;dy<=1;dy++)for(int dx=-1;dx<=1;dx++){
                int n=p+dy*ww+dx;
                if(map[n] && parents[n]==-2){parents[n]=p;discard[tail++]=n;}
            }
        }
        if(tail!=total)return new int[0];
        int end=discard[tail-1],length=0;
        for(int p=end;p>=0;p=parents[p])length++;
        if(total-length>Math.max(5,stroke*5))return new int[0];
        int[] path=new int[length+1];path[0]=tip;
        for(int p=end,i=length;p>=0;p=parents[p],i--)
            path[i]=(p/ww+minY-1)*w+p%ww+minX-1;
        return path;
    }
    long fingerprint(){
        long hash=0xcbf29ce484222325L;
        for(int i=top*w;i<bottom*w;i++)if(owner[i]>0)hash=(hash^i)*0x100000001b3L;
        return hash;
    }
}

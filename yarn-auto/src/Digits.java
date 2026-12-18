package auto.yarn;

import java.util.*;

final class Digits {
    static final String[] GLYPHS={
        "01110110111101111011110111101101110", "00100011000010000100001000010001110",
        "01110110110001100110011001100011111", "11110000110001101110000110001111110",
        "00110011101011010110111110011000110", "11111110001100011110000111001101110",
        "00110011001100011110110111101101110", "11111000110011000110011000110001100",
        "01110110111101101110110111101101110", "01110110111101101111000110011001100"
    };
    private Digits(){}
    static boolean ink(int p){
        int r=p>>16&255,g=p>>8&255,b=p&255;
        return Math.min(r,Math.min(g,b))>=168 && Math.max(r,Math.max(g,b))-Math.min(r,Math.min(g,b))<58;
    }
    static int[] read(int[] image,int cx,int cy,int halfWidth,int halfHeight,int symbols){
        int x0=cx-halfWidth,y0=cy-halfHeight,w=halfWidth*2+1,h=halfHeight*2+1;
        boolean[][] mask=new boolean[h][w];
        for(int y=0;y<h;y++)for(int x=0;x<w;x++)mask[y][x]=ink(image[(y+y0)*Engine.W+x+x0]);
        List<int[]> segments=new ArrayList<>();
        int start=-1;
        for(int x=0;x<=w;x++){
            boolean any=false;
            if(x<w)for(int y=0;y<h;y++)any|=mask[y][x];
            if(any && start<0)start=x;
            if(!any && start>=0){if(x-start>=2)segments.add(new int[]{start,x});start=-1;}
        }
        if(segments.size()!=symbols)return null;
        int[] result=new int[symbols];
        for(int i=0;i<symbols;i++){
            int[] segment=segments.get(i);
            if(symbols==3 && i==1){
                int upper=0,lower=0;
                for(int y=0;y<h;y++)for(int x=segment[0];x<segment[1];x++)if(mask[y][x]){
                    if(y<h/2)upper+=x-segment[0]+1;else lower+=x-segment[0]+1;
                }
                if(upper<=lower)return null;
                result[i]=-1;
            }else{
                result[i]=classify(mask,segment[0],segment[1]);
                if(result[i]<0)return null;
            }
        }
        return result;
    }
    static int classify(boolean[][] mask,int left,int right){
        int top=mask.length,bottom=0;
        for(int y=0;y<mask.length;y++)for(int x=left;x<right;x++)if(mask[y][x]){
            top=Math.min(top,y);bottom=Math.max(bottom,y+1);
        }
        if(bottom-top<5)return -1;
        int best=-1,error=36,second=36;
        for(int digit=0;digit<10;digit++){
            String glyph=GLYPHS[digit];
            int lo=5,hi=0;
            for(int i=0;i<35;i++)if(glyph.charAt(i)=='1'){lo=Math.min(lo,i%5);hi=Math.max(hi,i%5);}
            int width=hi-lo+1,miss=0;
            for(int y=0;y<7;y++)for(int x=0;x<5;x++){
                int px=left+(2*x+1)*(right-left)/10,py=top+(2*y+1)*(bottom-top)/14;
                boolean expected=glyph.charAt(5*y+lo+(2*x+1)*width/10)=='1';
                if(mask[py][px]!=expected)miss++;
            }
            if(miss<error){second=error;error=miss;best=digit;}
            else if(miss<second)second=miss;
        }
        return error<=11 && second-error>=2?best:-1;
    }
    static boolean question(int[] image,int x,int y){
        // A small bright hook and detached dot on the muted teal mystery tiles.
        int center=image[y*Engine.W+x],r=center>>16&255,g=center>>8&255,b=center&255;
        if(g-r<18 || b-r<12 || g>200 || g<85 || Math.abs(g-b)>40)return false;
        int top=0,bottom=0,gap=0;
        for(int dx=-2;dx<=2;dx++){
            if(ink(image[(y-2)*Engine.W+x+dx]))top++;
            if(ink(image[(y+2)*Engine.W+x+dx]))bottom++;
            if(ink(image[(y+1)*Engine.W+x+dx]))gap++;
        }
        return top>=2 && bottom>=1 && gap<bottom;
    }
}

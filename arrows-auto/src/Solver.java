package auto.arrows;

import java.util.*;

final class Solver {
    static final class Plan {
        final List<Vision.Arrow> order=new ArrayList<>();
        final Map<Integer,BitSet> blockers=new TreeMap<>();
        boolean complete;
    }
    static Plan analyze(Vision frame,boolean rigid){
        Plan result=new Plan();
        if(!frame.safe())return result;
        Map<Integer,BitSet> waiting=new TreeMap<>();
        BitSet remaining=new BitSet();
        for(Vision.Arrow arrow:frame.arrows){
            BitSet blocked=blocking(frame,arrow,rigid);
            result.blockers.put(arrow.id,blocked);
            waiting.put(arrow.id,(BitSet)blocked.clone());
            remaining.set(arrow.id);
        }
        while(!remaining.isEmpty()){
            Vision.Arrow best=null;
            int score=-1;
            for(Vision.Arrow arrow:frame.arrows){
                if(!remaining.get(arrow.id) || !waiting.get(arrow.id).isEmpty())continue;
                int unlock=0;
                for(BitSet bits:waiting.values())if(bits.get(arrow.id))unlock+=bits.cardinality()==1?4:1;
                if(unlock>score){best=arrow;score=unlock;}
            }
            if(best==null)break;
            result.order.add(best);
            remaining.clear(best.id);
            waiting.remove(best.id);
            for(BitSet bits:waiting.values())bits.clear(best.id);
        }
        result.complete=remaining.isEmpty() && simulate(frame,result,rigid);
        return result;
    }
    static BitSet blocking(Vision frame,Vision.Arrow arrow,boolean rigid){
        int dx=Vision.DX[arrow.dir],dy=Vision.DY[arrow.dir];
        int axis=dx!=0?frame.w:frame.h,lanes=dx!=0?frame.h:frame.w;
        int[] start=new int[lanes];Arrays.fill(start,axis);
        if(rigid){
            for(int pixel:arrow.pixels){
                int x=pixel%frame.w,y=pixel/frame.w;
                int lane=dx!=0?y:x;
                int along=dx>0?x:dx<0?frame.w-1-x:dy>0?y:frame.h-1-y;
                for(int l=Math.max(0,lane-1);l<=Math.min(lanes-1,lane+1);l++)
                    start[l]=Math.min(start[l],along);
            }
        }
        int x=arrow.tip%frame.w,y=arrow.tip/frame.w;
        int tipLane=dx!=0?y:x;
        int tipAlong=dx>0?x:dx<0?frame.w-1-x:dy>0?y:frame.h-1-y;
        int pad=Math.max(2,arrow.stroke);
        for(int lane=Math.max(0,tipLane-pad);lane<=Math.min(lanes-1,tipLane+pad);lane++)
            start[lane]=Math.min(start[lane],tipAlong);
        BitSet blocked=new BitSet();
        for(Vision.Arrow other:frame.arrows){
            if(other.id==arrow.id)continue;
            for(int pixel:other.pixels){
                int ox=pixel%frame.w,oy=pixel/frame.w;
                int lane=dx!=0?oy:ox;
                int along=dx>0?ox:dx<0?frame.w-1-ox:dy>0?oy:frame.h-1-oy;
                if(along>=start[lane]){blocked.set(other.id);break;}
            }
        }
        return blocked;
    }
    static boolean simulate(Vision frame,Plan plan,boolean rigid){
        BitSet live=new BitSet();
        for(Vision.Arrow a:frame.arrows)live.set(a.id);
        for(Vision.Arrow a:plan.order){
            if(!live.get(a.id))return false;
            BitSet hit=blocking(frame,a,rigid);
            hit.and(live);
            if(!hit.isEmpty())return false;
            live.clear(a.id);
        }
        return live.isEmpty();
    }
    static boolean removed(Vision before,Vision after,Vision.Arrow target){
        if(!after.background || before.w!=after.w || before.h!=after.h || after.hearts!=before.hearts ||
            after.unknown!=0 || before.arrows.size()-after.arrows.size()!=1)return false;
        int still=0,others=0,matched=0,incoming=0;
        for(int pixel:target.pixels)if(after.owner[pixel]>0)still++;
        for(Vision.Arrow arrow:before.arrows)if(arrow.id!=target.id){
            int local=0;
            for(int pixel:arrow.pixels)if(after.owner[pixel]>0)local++;
            if(local*100<arrow.pixels.length*93)return false;
            matched+=local;others+=arrow.pixels.length;
        }
        for(Vision.Arrow arrow:after.arrows)for(int pixel:arrow.pixels)
            if(before.owner[pixel]<=0 || before.owner[pixel]==target.id)incoming++;
        return still*15<=target.pixels.length && matched*100>=others*97 && incoming<=Math.max(3,others/30);
    }
    static float screenX(int point,int width,int captureWidth){return (point%captureWidth+.5f)*width/captureWidth;}
    static float screenY(int point,int height,int captureHeight,int captureWidth){
        return (point/captureWidth+.5f)*height/captureHeight;
    }
}

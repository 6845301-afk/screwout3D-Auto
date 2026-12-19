package auto.arrows;

import android.content.Context;
import android.graphics.*;
import android.view.View;

final class Marks extends View {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private Vision frame;
    private Solver.Plan plan;
    Marks(Context context){super(context);}
    void update(Vision vision,Solver.Plan moves){frame=vision;plan=moves;invalidate();}
    @Override protected void onDraw(Canvas canvas){
        if(frame==null || plan==null)return;
        int[] position=new int[2];getLocationOnScreen(position);
        canvas.save();
        canvas.translate(-position[0],-position[1]);
        canvas.scale(getWidth()/(float)frame.w,getHeight()/(float)frame.h);
        for(Vision.Arrow arrow:frame.arrows){
            java.util.BitSet bits=plan.blockers.get(arrow.id);
            paint.setColor(bits!=null && bits.isEmpty()?0xd020d36c:0xc0e49a1e);
            paint.setStrokeWidth(2);
            for(int k=1;k<arrow.path.length;k++){
                int a=arrow.path[k-1],b=arrow.path[k];
                canvas.drawLine(a%frame.w,a/frame.w,b%frame.w,b/frame.w,paint);
            }
            paint.setTextSize(12);
            String label=arrow.id+" "+"→↓←↑".charAt(arrow.dir);
            if(bits!=null && !bits.isEmpty())label+=" · "+bits.nextSetBit(0)+(bits.cardinality()>1?"+":"");
            canvas.drawText(label,arrow.tip%frame.w+3,arrow.tip/frame.w-3,paint);
        }
        if(plan.complete && !plan.order.isEmpty()){
            int p=plan.order.get(0).tap;
            paint.setColor(0xff00bff2);canvas.drawCircle(p%frame.w,p/frame.w,8,paint);
        }
        canvas.restore();
    }
}

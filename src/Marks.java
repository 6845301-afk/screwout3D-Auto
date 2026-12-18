package auto.screw;

import android.content.Context;
import android.graphics.*;
import android.view.View;

// Non-interactive overlay. Hidden before each capture so annotations cannot become candidates.
final class Marks extends View {
    final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
    Engine frame;
    final int[] offset=new int[2];
    Marks(Context context){super(context);}
    protected void onDraw(Canvas canvas){
        if(frame==null)return;
        getLocationOnScreen(offset);
        float scale=getWidth()/360f;
        canvas.translate(-offset[0],-offset[1]);
        canvas.scale(scale,scale);
        ink.setTextSize(11);
        for(Engine.Screw s:frame.screws){
            int color=s.color==Engine.WHITE?Color.WHITE:s.color==Engine.BROWN?0xff996039:
                Color.HSVToColor(new float[]{15*s.color,0.92f,1});
            ink.setStyle(Paint.Style.STROKE);
            ink.setColor(Color.BLACK);ink.setStrokeWidth(5);
            canvas.drawCircle(s.x,s.y,15,ink);
            ink.setColor(color);ink.setStrokeWidth(3);
            canvas.drawCircle(s.x,s.y,15,ink);
            ink.setStyle(Paint.Style.FILL);
            ink.setColor(Color.BLACK);
            canvas.drawRect(s.x-12,s.y-29,s.x+13,s.y-16,ink);
            ink.setColor(Color.WHITE);
            canvas.drawText((s.quality<29?"?":"")+s.quality,s.x-10,s.y-18,ink);
        }
    }

}

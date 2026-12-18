package auto.yarn;

import android.accessibilityservice.*;
import android.app.ActivityManager;
import android.graphics.*;
import android.hardware.HardwareBuffer;
import android.os.*;
import android.view.*;
import android.view.accessibility.*;
import android.widget.*;
import java.io.File;
import java.io.IOException;
import java.util.BitSet;
import java.util.concurrent.*;

public class Pilot extends AccessibilityService {
    static Pilot live;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private LinearLayout bar;
    private TextView status;
    private String game;
    private boolean active,auto,collect,played,stagePending;
    private int epoch,attempts,unstable,waits,stageFrames;
    private Rect stageButton;
    private final BitSet blocked=new BitSet(Engine.CELLS);
    private Engine prior,before;
    private Planner.Move pending;
    private Recording recording;
    public void onServiceConnected(){live=this;}
    public void onAccessibilityEvent(AccessibilityEvent event){
        if(active && !target(getRootInActiveWindow()))pause("게임 이탈");
    }
    public void onInterrupt(){pause("중단");}
    public void onDestroy(){stop();live=null;worker.shutdown();super.onDestroy();}
    private boolean target(AccessibilityNodeInfo node){
        return node!=null && game!=null && game.contentEquals(String.valueOf(node.getPackageName()));
    }
    private void button(String text,Runnable action){
        Button b=new Button(this);b.setText(text);b.setMinWidth(0);b.setMinimumWidth(0);
        b.setOnClickListener(v->action.run());bar.addView(b);
    }
    void arm(String id,boolean allow,boolean record){
        stop();game=id;auto=allow;collect=record;
        bar=new LinearLayout(this);bar.setBackgroundColor(0xee282132);
        status=new TextView(this);status.setTextColor(Color.WHITE);status.setMaxEms(10);bar.addView(status);
        status.setText("대기");
        button("시작",this::start);
        button("일시정지",()->pause("일시정지"));
        button("종료",this::stop);
        WindowManager.LayoutParams params=new WindowManager.LayoutParams(-2,-2,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,PixelFormat.TRANSLUCENT);
        params.gravity=Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL;
        getSystemService(WindowManager.class).addView(bar,params);
    }
    private void start(){
        if(active || game==null)return;
        active=true;played=false;stagePending=false;stageButton=null;
        pending=null;prior=null;before=null;blocked.clear();attempts=unstable=waits=stageFrames=0;
        recording=collect?new Recording(new File(getFilesDir(),"training"),auto):null;
        if(log("session_start",null,null,null,""))schedule(550);
    }
    void pause(String message){
        active=false;epoch++;ui.removeCallbacksAndMessages(null);
        Recording finished=recording;recording=null;
        if(finished!=null)try{finished.note("session_stop",null,null,pending,message);}
        catch(IOException ignored){}
        if(status!=null)status.setText(message);
    }
    private void stop(){
        pause("");
        if(bar!=null)getSystemService(WindowManager.class).removeView(bar);
        bar=null;status=null;game=null;
    }
    private void schedule(long ms){ui.postDelayed(this::tick,ms);}
    private boolean log(String event,String image,Engine frame,Planner.Move move,String result){
        if(recording!=null)try{recording.note(event,image,frame,move,result);}
        catch(IOException ex){recording=null;pause("기록 저장 실패");return false;}
        return true;
    }
    private final class Guard{
        AccessibilityNodeInfo next;
        String risk="";
        int nodes;
        void scan(AccessibilityNodeInfo node,int depth){
            if(node==null || !risk.isEmpty() || getPackageName().contentEquals(String.valueOf(node.getPackageName())))return;
            if(++nodes>500 || depth>30){risk="화면 구조 불명";return;}
            if(node.isVisibleToUser()){
                String text=String.valueOf(node.getText()),description=String.valueOf(node.getContentDescription());
                risk=Engine.risk(text+" "+description,String.valueOf(node.getClassName()).contains("WebView"));
                if(!risk.isEmpty())return;
                if(target(node) && node.isEnabled() && node.isClickable() &&
                    (Engine.nextLabel(text)||Engine.nextLabel(description)))next=node;
            }
            for(int i=0;i<node.getChildCount() && risk.isEmpty();i++)scan(node.getChild(i),depth+1);
        }
    }
    private Guard inspect(){
        AccessibilityNodeInfo root=getRootInActiveWindow();
        if(!target(root)){pause("게임 화면 확인 필요");return null;}
        Guard guard=new Guard();guard.scan(root,0);
        if(!guard.risk.isEmpty()){pause(guard.risk);return null;}
        return guard;
    }
    private void tick(){
        if(!active || inspect()==null)return;
        PowerManager power=getSystemService(PowerManager.class);
        ActivityManager.MemoryInfo memory=new ActivityManager.MemoryInfo();
        getSystemService(ActivityManager.class).getMemoryInfo(memory);
        int battery=getSystemService(BatteryManager.class).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        if(!power.isInteractive() || memory.lowMemory || (battery>=0 && battery<=12) ||
            power.getCurrentThermalStatus()>=PowerManager.THERMAL_STATUS_SEVERE){pause("배터리·발열 보호");return;}
        int token=epoch;
        takeScreenshot(Display.DEFAULT_DISPLAY,worker,new TakeScreenshotCallback(){
            public void onFailure(int code){ui.post(()->{if(token==epoch)pause("화면 캡처 실패 "+code);});}
            public void onSuccess(ScreenshotResult shot){
                try(HardwareBuffer buffer=shot.getHardwareBuffer()){
                    int width=buffer.getWidth(),height=buffer.getHeight(),h=360*height/width;
                    if(h<690 || h>1000)throw new IllegalArgumentException();
                    Bitmap full=Bitmap.wrapHardwareBuffer(buffer,shot.getColorSpace());
                    if(full==null)throw new IllegalStateException();
                    Bitmap scaled=Bitmap.createScaledBitmap(full,360,h,true);
                    Bitmap bitmap=scaled.copy(Bitmap.Config.ARGB_8888,false);
                    if(scaled!=full)scaled.recycle();
                    full.recycle();
                    int[] pixels=new int[360*h];
                    bitmap.getPixels(pixels,0,360,0,0,360,h);bitmap.recycle();
                    Engine frame=Engine.scan(pixels,h);
                    ui.post(()->{if(token==epoch)captured(frame,pixels,width,height);});
                }catch(RuntimeException ex){onFailure(-1);}
            }
        });
    }
    private void captured(Engine frame,int[] pixels,int width,int height){
        Rect display=getSystemService(WindowManager.class).getMaximumWindowMetrics().getBounds();
        if(display.width()!=width || display.height()!=height){pause("화면 크기 변경");return;}
        Guard guard=inspect();
        if(guard==null)return;
        if(recording==null || !frame.safe){decide(frame,width,height,guard,null);return;}
        // Limit capture to the board, slots and visible spools.
        java.util.Arrays.fill(pixels,0,360*(frame.height*16/100),0xff000000);
        java.util.Arrays.fill(pixels,360*(frame.height*79/100),pixels.length,0xff000000);
        Recording session=recording;
        int token=epoch;
        worker.execute(()->{
            try{
                String name=Recording.save(session,pixels,frame.height);
                ui.post(()->{
                    if(token!=epoch)return;
                    Guard fresh=inspect();
                    if(fresh!=null)decide(frame,width,height,fresh,name);
                });
            }catch(IOException ex){ui.post(()->{if(token==epoch)pause("학습 기록 용량 확인");});}
        });
    }
    private void decide(Engine frame,int width,int height,Guard guard,String image){
        if(!auto){
            status.setText(frame.safe?"관찰 "+frame.occupied+" · 빈칸 "+frame.free():"보드 확인 필요");
            if(frame.safe && !log("observation",image,frame,null,"observed"))return;
            schedule(1400);return;
        }
        if(guard.next!=null && played && (!frame.safe || frame.occupied<=8)){
            Rect bounds=new Rect();guard.next.getBoundsInScreen(bounds);
            boolean inside=!bounds.isEmpty() && bounds.left>width/12 && bounds.right<width*11/12 &&
                bounds.top>=height/4 && bounds.bottom<=height*3/4;
            if(!inside || stagePending){pause("다음 단계 확인 필요");return;}
            if(!bounds.equals(stageButton)){stageButton=bounds;schedule(750);return;}
            if(!guard.next.performAction(AccessibilityNodeInfo.ACTION_CLICK)){pause("다음 단계 실패");return;}
            stagePending=true;stageFrames=0;pending=null;prior=null;
            log("stage_button",image,frame,null,"clicked");
            if(active)schedule(2000);
            return;
        }
        stageButton=null;
        if(!frame.safe){
            prior=null;
            if(++unstable>5){pause("실·실패·슬롯 판독 확인 필요");return;}
            schedule(1100);return;
        }
        if(stagePending){
            if(++stageFrames<=1){schedule(800);return;}
            stagePending=false;blocked.clear();
        }
        Engine last=prior;prior=frame;
        if(!Engine.stable(last,frame)){
            if(++unstable>8){pause("화면 불안정");return;}
            schedule(650);return;
        }
        unstable=0;played=true;
        if(pending!=null){
            boolean removed=Engine.confirms(before,frame,pending);
            if(!removed && ++waits<3){schedule(780);return;}
            if(!log("result",image,frame,pending,removed?"verified":"unconfirmed"))return;
            if(removed)blocked.clear();else for(int cell:pending.cells)blocked.set(cell);
            pending=null;before=null;
        }
        Planner.Move move=Planner.plan(frame,blocked);
        if(move==null || attempts>=500){pause("안전한 제거 없음");return;}
        if(last.tiles[move.cell]!=move.color){schedule(650);return;}
        int[] overlay=new int[2];bar.getLocationOnScreen(overlay);
        float x=Engine.x(move.cell)*width/360f,y=frame.y(move.cell)*width/360f;
        if(y>=overlay[1] || inspect()==null){if(active)pause("조작 범위 확인");return;}
        Path path=new Path();path.moveTo(x,y);
        GestureDescription gesture=new GestureDescription.Builder()
            .addStroke(new GestureDescription.StrokeDescription(path,0,65)).build();
        if(!dispatchGesture(gesture,null,null)){pause("터치 실패");return;}
        before=frame;pending=move;prior=null;waits=0;attempts++;
        status.setText("제거 확인 · 빈칸 "+frame.free());
        if(!log("action",image,frame,move,"dispatched"))return;
        schedule(getSystemService(PowerManager.class).isPowerSaveMode()?2200:1050);
    }
}

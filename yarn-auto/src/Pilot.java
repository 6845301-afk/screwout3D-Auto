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
    private int epoch,attempts,unstable;
    private Rect stageButton;
    private final BitSet blocked=new BitSet(Engine.CELLS);
    private Engine prior,before,observed;
    private long capturedAt,actionAt,stageStartedAt;
    private int captureFloor=200;
    private boolean debug;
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
    void arm(String id,boolean allow,boolean record,boolean debugMode){
        stop();game=id;auto=allow;collect=record;debug=debugMode;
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
        pending=null;prior=null;before=null;observed=null;captureFloor=200;blocked.clear();attempts=unstable=0;
        recording=collect?new Recording(new File(getFilesDir(),"training"),auto):null;
        if(log("session_start",null,null,null,""))schedule(550);
    }
    void pause(String message){
        active=false;epoch++;ui.removeCallbacksAndMessages(null);
        Recording finished=recording;recording=null;
        if(finished!=null)finished.stopped=true;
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
    private long sampleDelay(boolean motion){
        if(recording==null)return motion?380:950;
        PowerManager power=getSystemService(PowerManager.class);
        return Math.max(captureFloor,power.isPowerSaveMode()?800:motion?200:400);
    }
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
        int[] overlayPosition=new int[2];bar.getLocationOnScreen(overlayPosition);
        int overlayTop=overlayPosition[1],token=epoch;
        takeScreenshot(Display.DEFAULT_DISPLAY,worker,new TakeScreenshotCallback(){
            public void onFailure(int code){
                ui.post(()->{
                    if(token!=epoch)return;
                    if(code==ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT){
                        captureFloor=Math.min(1200,captureFloor+150);
                        schedule(captureFloor);
                    }else pause("화면 캡처 실패 "+code);
                });
            }
            public void onSuccess(ScreenshotResult shot){
                try(HardwareBuffer buffer=shot.getHardwareBuffer()){
                    int width=buffer.getWidth(),height=buffer.getHeight(),h=360*height/width;
                    if(h<650 || h>1050)throw new IllegalArgumentException();
                    Bitmap full=Bitmap.wrapHardwareBuffer(buffer,shot.getColorSpace());
                    if(full==null)throw new IllegalStateException();
                    Bitmap scaled=Bitmap.createScaledBitmap(full,360,h,true);
                    Bitmap bitmap=scaled.copy(Bitmap.Config.ARGB_8888,false);
                    if(scaled!=full)scaled.recycle();
                    full.recycle();
                    int[] pixels=new int[360*h];
                    bitmap.getPixels(pixels,0,360,0,0,360,h);bitmap.recycle();
                    int lower=Math.min(h,Math.max(0,overlayTop*360/width));
                    java.util.Arrays.fill(pixels,lower*360,pixels.length,0xff000000);
                    Engine frame=Engine.scan(pixels,h);
                    long when=shot.getTimestamp();
                    ui.post(()->{if(token==epoch){capturedAt=when;captured(frame,pixels,width,height);}});
                }catch(RuntimeException ex){onFailure(-1);}
            }
        });
    }
    private void captured(Engine frame,int[] pixels,int width,int height){
        Rect display=getSystemService(WindowManager.class).getMaximumWindowMetrics().getBounds();
        if(display.width()!=width || display.height()!=height){pause("화면 크기 변경");return;}
        Guard guard=inspect();
        if(guard==null)return;
        if(recording==null || (!frame.layout && guard.next==null)){
            if(recording!=null && !log("unrecognized",null,frame,null,frame.diagnosis))return;
            decide(frame,width,height,guard,null);return;
        }
        int[] overlay=new int[2];bar.getLocationOnScreen(overlay);
        int cut=Math.min(frame.height*915/1000,Math.max(0,overlay[1]*360/width));
        if(cut<frame.height*17/100){pause("오버레이 범위 오류");return;}
        java.util.Arrays.fill(pixels,0,360*(frame.height*17/100),0xff000000);
        java.util.Arrays.fill(pixels,360*cut,pixels.length,0xff000000);
        // Mask the paid +1 slot, preserving the five standard slots.
        for(int row=frame.height*635/1000;row<frame.height*703/1000 && row<cut;row++)
            java.util.Arrays.fill(pixels,row*360+275,(row+1)*360,0xff000000);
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
        Engine old=observed;observed=frame;
        boolean changed=old==null || Engine.difference(old,frame)>2 || old.railMarks!=frame.railMarks ||
            !java.util.Arrays.equals(old.spoolColors,frame.spoolColors) ||
            !java.util.Arrays.equals(old.amounts,frame.amounts) || !java.util.Arrays.equals(old.slots,frame.slots);
        String record=changed?"frame_changed":"observation";
        String evidence="capture_uptime_ms="+capturedAt;
        if(!auto && changed && old!=null && old.columns==frame.columns){
            int found=-1, changes=0;
            for(int id=0;id<frame.columns;id++)
                if(old.spoolColors[id]>=0 && (old.spoolColors[id]!=frame.spoolColors[id] ||
                    frame.amounts[id]<old.amounts[id] && frame.amounts[id]>=0)){found=id;changes++;}
            if(changes==1)evidence+=" inferred_spool="+found;
        }
        if(recording!=null && (changed || image!=null && !image.equals(recording.previousFrame())) &&
            !log(record,image,frame,null,evidence))return;
        if(!auto){
            status.setText(debug?details(frame):frame.diagnosis);
            schedule(sampleDelay(changed));return;
        }
        if(guard.next!=null && played && (!frame.safe || frame.occupied<=8)){
            Rect bounds=new Rect();guard.next.getBoundsInScreen(bounds);
            boolean inside=!bounds.isEmpty() && bounds.left>width/12 && bounds.right<width*11/12 &&
                bounds.top>=height/4 && bounds.bottom<=height*3/4;
            if(!inside || stagePending){pause("다음 단계 확인 필요");return;}
            if(!bounds.equals(stageButton)){stageButton=bounds;schedule(750);return;}
            if(!guard.next.performAction(AccessibilityNodeInfo.ACTION_CLICK)){pause("다음 단계 실패");return;}
            stagePending=true;pending=null;prior=null;
            log("stage_button",image,frame,null,"clicked elapsed_ms="+(SystemClock.uptimeMillis()-stageStartedAt));
            if(active)schedule(2000);
            return;
        }
        stageButton=null;
        if(!frame.safe){
            prior=null;
            if(recording==null && ++unstable>8){pause(frame.diagnosis);return;}
            status.setText(frame.diagnosis);
            schedule(sampleDelay(changed));return;
        }

        Engine last=prior;prior=frame;
        if(!Engine.stable(last,frame)){
            if(recording==null && ++unstable>12){pause("화면 불안정");return;}
            status.setText("화면 안정화 대기");
            schedule(sampleDelay(true));return;
        }
        unstable=0;
        if(!played || stagePending){
            stageStartedAt=SystemClock.uptimeMillis();
            played=true;stagePending=false;blocked.clear();
            if(!log("stage_board",image,frame,null,"stable board"))return;
        }
        if(pending!=null){
            int removed=before.counts[pending.color]-frame.counts[pending.color];
            boolean spoolChanged=frame.spoolColors[pending.spool]!=before.spoolColors[pending.spool] ||
                frame.amounts[pending.spool]!=before.amounts[pending.spool];
            boolean success=removed>0 && spoolChanged && frame.free()>=before.free();
            boolean expired=SystemClock.uptimeMillis()-actionAt>4600;
            if(!success && !expired){schedule(sampleDelay(true));return;}
            if(!log("result",image,frame,pending,(success?"verified":"unconfirmed")+" units="+removed))return;
            if(success)blocked.clear();else blocked.set(pending.spool);
            pending=null;before=null;
            if(!success && frame.free()<2){pause("임시 슬롯 부족");return;}
        }
        if(!frame.ready()){
            status.setText(debug?details(frame):frame.free()<2?"임시 슬롯 부족":frame.diagnosis);
            schedule(850);return;
        }
        Planner.Move move=Planner.spoolPlan(frame,blocked);
        if(move==null || attempts>=500){
            status.setText("안전한 실패 없음");
            if(recording!=null){schedule(1200);return;}
            pause("안전한 실패 없음");return;
        }
        int[] overlay=new int[2];bar.getLocationOnScreen(overlay);
        float x=frame.spoolX(move.spool)*width/360f,y=frame.spoolY(move.spool)*width/360f;
        Guard current=inspect();
        if(y>=overlay[1] || current==null || current.next!=null || y<height*.70f || y>height*.76f ||
            x<width*.20f || x>width*.79f){if(active)pause("실패 터치 범위 확인");return;}
        Path path=new Path();path.moveTo(x,y);
        GestureDescription gesture=new GestureDescription.Builder()
            .addStroke(new GestureDescription.StrokeDescription(path,0,65)).build();
        if(!dispatchGesture(gesture,null,null)){pause("터치 실패");return;}
        before=frame;pending=move;prior=null;attempts++;actionAt=SystemClock.uptimeMillis();
        status.setText(debug?details(frame)+" · 선택 "+(move.spool+1):"실패 "+(move.spool+1)+" 결과 확인");
        if(!log("action",image,frame,move,"visible supply covers quantity; dispatched uptime_ms="+actionAt))return;
        schedule(sampleDelay(true));
    }
    private String details(Engine frame){
        return frame.diagnosis+" · 실 "+frame.occupied+" ?"+frame.mystery+
            " · 실패 "+frame.visibleSpools()+"/"+frame.columns+" 수량 "+frame.readableAmounts()+
            " · 레일 "+frame.railDisplay+"/"+frame.railCapacity+" · 빈칸 "+frame.free();
    }
}

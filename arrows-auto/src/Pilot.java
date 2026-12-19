package auto.arrows;

import android.accessibilityservice.*;
import android.app.ActivityManager;
import android.graphics.*;
import android.hardware.HardwareBuffer;
import android.os.*;
import android.view.*;
import android.view.accessibility.*;
import android.widget.*;
import java.io.*;
import java.util.concurrent.*;

public final class Pilot extends AccessibilityService {
    static Pilot live;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private LinearLayout bar;
    private TextView status;
    private Marks marks;
    private String game;
    private boolean active,automatic,collect,cleared,stageSent,stageOpen;
    private int epoch,hearts=-1,captureDelay,attempts,stageChecks;
    private long lastHash,stableSince,dispatchedAt;
    private Vision before,observed;
    private Solver.Plan cached;
    private Vision.Arrow pending;
    private Recording recording;
    private Rect nextBounds;

    @Override public void onServiceConnected(){live=this;}
    @Override public void onInterrupt(){pause("접근성 중단");}
    @Override public void onDestroy(){stop();live=null;worker.shutdown();super.onDestroy();}
    @Override public void onAccessibilityEvent(AccessibilityEvent event){
        if(active && !target(getRootInActiveWindow()))pause("게임 이탈");
    }
    private boolean target(AccessibilityNodeInfo root){
        return root!=null && game!=null && game.contentEquals(String.valueOf(root.getPackageName()));
    }
    private void add(String title,Runnable run){
        Button button=new Button(this);button.setText(title);button.setMinWidth(0);button.setMinimumWidth(0);
        button.setTextSize(12);button.setPadding(10,0,10,0);
        button.setOnClickListener(view->run.run());bar.addView(button);
    }
    void arm(String id,boolean auto,boolean capture,boolean debug){
        stop();game=id;automatic=auto;collect=capture;
        WindowManager manager=getSystemService(WindowManager.class);
        if(debug){
            marks=new Marks(this);
            marks.setVisibility(View.INVISIBLE);
            manager.addView(marks,new WindowManager.LayoutParams(-1,-1,WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE|
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT));
        }
        bar=new LinearLayout(this);bar.setBackgroundColor(0xe9222031);
        status=new TextView(this);status.setTextColor(Color.WHITE);status.setMaxEms(6);status.setTextSize(12);status.setText("대기");bar.addView(status);
        add("시작",this::start);
        add("일시정지",()->pause("일시정지"));
        add("긴급 정지",()->pause("긴급 정지"));
        add("종료",this::stop);
        WindowManager.LayoutParams params=new WindowManager.LayoutParams(-2,-2,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT);
        params.gravity=Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL;
        manager.addView(bar,params);
    }
    private void start(){
        if(active || game==null)return;
        active=true;cleared=false;stageSent=false;stageOpen=false;nextBounds=null;
        pending=null;observed=null;cached=null;before=null;lastHash=0;stableSince=0;hearts=-1;
        attempts=stageChecks=0;captureDelay=200;
        recording=collect?new Recording(new File(getFilesDir(),"training"),automatic):null;
        if(note("session_start",null,null,null,""))schedule(500);
    }
    void pause(String why){
        active=false;epoch++;ui.removeCallbacksAndMessages(null);
        if(marks!=null)marks.setVisibility(View.INVISIBLE);
        Recording old=recording;recording=null;
        if(old!=null){
            old.stopped=true;
            try{old.note("session_stop",null,observed,pending,why);}catch(IOException ignored){}
        }
        if(status!=null)status.setText(why);
    }
    private void stop(){
        pause("");
        WindowManager manager=getSystemService(WindowManager.class);
        if(bar!=null)manager.removeView(bar);
        if(marks!=null)manager.removeView(marks);
        bar=null;marks=null;status=null;game=null;
    }
    private boolean note(String event,String image,Vision frame,Vision.Arrow arrow,String reason){
        if(recording==null)return true;
        try{recording.note(event,image,frame,arrow,reason);return true;}
        catch(IOException error){pause("기록 공간·저장 확인");return false;}
    }
    static String risk(String label,boolean web){
        if(web)return "웹·광고 화면";
        if(label.matches("(?is).*(광고|구매|결제|하트 충전|[₩$€£]|\\bbuy\\b|\\bpurchase\\b|watch ad|install|https?://).*"))
            return "광고·결제 위험";
        return "";
    }
    private final class Guard {
        AccessibilityNodeInfo next;
        String blocked="";
        int count;
        void read(AccessibilityNodeInfo node,int depth){
            if(node==null || !blocked.isEmpty() || getPackageName().contentEquals(String.valueOf(node.getPackageName())))return;
            if(++count>500 || depth>30){blocked="화면 구조 불명";return;}
            if(node.isVisibleToUser()){
                String text=String.valueOf(node.getText()),desc=String.valueOf(node.getContentDescription());
                blocked=risk(text+" "+desc,String.valueOf(node.getClassName()).contains("WebView"));
                String nextPattern="(?i)next level|next stage|다음 레벨|다음 스테이지";
                if(target(node) && node.isClickable() && node.isEnabled() &&
                    (text.trim().matches(nextPattern)||desc.trim().matches(nextPattern)))next=node;
            }
            for(int i=0;i<node.getChildCount() && blocked.isEmpty();i++)read(node.getChild(i),depth+1);
        }
    }
    private Guard inspect(){
        AccessibilityNodeInfo root=getRootInActiveWindow();
        if(!target(root)){pause("게임 화면 확인 필요");return null;}
        Guard g=new Guard();g.read(root,0);
        if(!g.blocked.isEmpty()){
            note("safety_stop",null,null,null,g.blocked);
            pause(g.blocked);return null;
        }
        return g;
    }
    private void schedule(long ms){
        if(marks!=null)ui.postDelayed(()->marks.setVisibility(View.INVISIBLE),Math.max(0,ms-110));
        ui.postDelayed(this::tick,ms);
    }
    private long delay(boolean motion){
        PowerManager power=getSystemService(PowerManager.class);
        if(power.isPowerSaveMode() || power.getCurrentThermalStatus()>=PowerManager.THERMAL_STATUS_MODERATE)return 1050;
        return motion?Math.max(captureDelay,recording!=null?200:380):Math.max(captureDelay,700);
    }
    private void tick(){
        if(!active || inspect()==null)return;
        PowerManager power=getSystemService(PowerManager.class);
        ActivityManager.MemoryInfo memory=new ActivityManager.MemoryInfo();
        getSystemService(ActivityManager.class).getMemoryInfo(memory);
        int battery=getSystemService(BatteryManager.class).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        if(!power.isInteractive() || power.getCurrentThermalStatus()>=PowerManager.THERMAL_STATUS_SEVERE ||
            memory.lowMemory || (battery>=0 && battery<=12)){pause("배터리·발열·메모리 보호");return;}
        int[] location=new int[2];bar.getLocationOnScreen(location);
        int token=epoch,overlay=location[1];
        try{
            takeScreenshot(Display.DEFAULT_DISPLAY,worker,new TakeScreenshotCallback(){
                public void onFailure(int code){ui.post(()->{
                    if(token!=epoch)return;
                    if(code==ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT){
                        captureDelay=Math.min(1400,captureDelay+140);schedule(captureDelay);
                    }else pause("화면 캡처 실패 "+code);
                });}
                public void onSuccess(ScreenshotResult result){
                    try(HardwareBuffer buffer=result.getHardwareBuffer()){
                        int width=buffer.getWidth(),height=buffer.getHeight(),h=height*Vision.WIDTH/width;
                        if(h<720 || h>1700)throw new IllegalArgumentException("aspect");
                        Bitmap gpu=Bitmap.wrapHardwareBuffer(buffer,result.getColorSpace());
                        if(gpu==null)throw new IllegalStateException("buffer");
                        Bitmap scaled=Bitmap.createScaledBitmap(gpu,Vision.WIDTH,h,true);
                        Bitmap bitmap=scaled.copy(Bitmap.Config.ARGB_8888,false);
                        if(scaled!=gpu)scaled.recycle();
                        gpu.recycle();
                        int[] rgb=new int[Vision.WIDTH*h];
                        bitmap.getPixels(rgb,0,Vision.WIDTH,0,0,Vision.WIDTH,h);bitmap.recycle();
                        Vision frame=Vision.scan(rgb,Vision.WIDTH,h,overlay*h/height);
                        ui.post(()->{if(token==epoch)receive(frame,rgb,width,height,result.getTimestamp());});
                    }catch(RuntimeException error){onFailure(-1);}
                }
            });
        }catch(RuntimeException error){pause("화면 캡처 권한 오류");}
    }
    private void receive(Vision frame,int[] rgb,int width,int height,long stamp){
        Guard guard=inspect();
        if(guard==null)return;
        if(hearts>0 && frame.hearts>0 && frame.hearts<hearts){
            note("heart_loss",null,frame,pending,hearts+"→"+frame.hearts);
            pause("하트 감소 · 정지");return;
        }
        if(pending!=null && frame.hearts<=0){
            note("heart_unread",null,frame,pending,"missing HUD after action");
            pause("조작 후 하트 확인 불가");return;
        }
        if(frame.hearts>0)hearts=frame.hearts;
        if(recording==null || !frame.background || frame.hearts<=0){
            decide(frame,width,height,stamp,null,guard);return;
        }
        // Save only the analysis band. Red notification chrome, system bars and buttons are omitted.
        for(int i=0;i<frame.top*frame.w;i++){
            int x=i%frame.w,y=i/frame.w;
            if(x<frame.w/4 || x>=frame.w*3/4 || y<frame.h*4/100 || y>=frame.h*17/100 || !Vision.red(rgb[i]))
                rgb[i]=0xffffffff;
        }
        java.util.Arrays.fill(rgb,frame.bottom*frame.w,rgb.length,0xffffffff);
        Recording current=recording;int token=epoch;
        worker.execute(()->{
            try{
                String image=Recording.save(current,rgb,frame.h);
                ui.post(()->{
                    if(token!=epoch)return;
                    Guard g=inspect();if(g!=null)decide(frame,width,height,stamp,image,g);
                });
            }catch(IOException error){ui.post(()->{if(token==epoch)pause("기록 저장 공간 확인");});}
        });
    }
    private void decide(Vision frame,int width,int height,long stamp,String image,Guard guard){
        long hash=frame.fingerprint();
        boolean changed=observed==null || hash!=lastHash || frame.hearts!=observed.hearts;
        Vision prior=observed;
        if(changed){stableSince=stamp;cached=null;}
        observed=frame;lastHash=hash;
        if(recording!=null && (changed || image!=null && !image.equals(recording.previousFrame()))){
            String reason=frame.reason()+" uptime_ms="+stamp;
            if(!automatic && prior!=null && prior.hearts==frame.hearts &&
                prior.arrows.size()==frame.arrows.size()+1){
                for(Vision.Arrow candidate:prior.arrows)if(Solver.removed(prior,frame,candidate)){
                    reason+=" inferred_removed="+candidate.id;break;
                }
            }
            if(!note("observation",image,frame,null,reason))return;
        }
        if(pending!=null){
            if(Solver.removed(before,frame,pending) && !changed && stamp-stableSince>=420){
                if(!note("result",image,frame,pending,"verified"))return;
                cleared=frame.arrows.isEmpty();pending=null;before=null;
                if(cleared){
                    stageOpen=false;stageChecks=0;
                    if(!note("board_cleared",image,frame,null,"last target removed; hearts unchanged"))return;
                }
            }else{
                if(SystemClock.uptimeMillis()-dispatchedAt>5200){
                    note("result",image,frame,pending,"unconfirmed");pause("제거 결과 미확인 · 반복 터치 차단");return;
                }
                schedule(delay(true));return;
            }
        }
        if(automatic && cleared && !stageSent && guard.next!=null){
            Rect r=new Rect();guard.next.getBoundsInScreen(r);
            if(r.isEmpty() || r.top<height/3 || r.bottom>height*82/100){pause("다음 단계 버튼 범위 오류");return;}
            if(!r.equals(nextBounds)){nextBounds=r;schedule(650);return;}
            if(!guard.next.performAction(AccessibilityNodeInfo.ACTION_CLICK)){pause("다음 단계 클릭 실패");return;}
            stageSent=true;stageChecks=0;cached=null;stableSince=stamp;
            note("stage_button",image,frame,null,"clicked");if(active)schedule(1200);return;
        }
        if(automatic && cleared && !stageSent){
            status.setText("다음 단계 확인 대기");
            if(++stageChecks>8){pause("다음 단계 버튼 미확인");return;}
            schedule(850);return;
        }
        if(stageSent && frame.safe() && guard.next==null){stageSent=false;cleared=false;nextBounds=null;}
        if(!frame.safe() || stageSent || guard.next!=null){
            status.setText(frame.reason());
            schedule(delay(changed));return;
        }
        if(changed || stamp-stableSince<430){schedule(delay(true));return;}
        if(!stageOpen){
            stageOpen=true;
            if(!note("board_start",image,frame,null,"stable board"))return;
        }
        if(cached==null){
            int token=epoch;
            worker.execute(()->{
                try{
                    Solver.Plan plan=Solver.analyze(frame,true);
                    ui.post(()->{if(token==epoch){cached=plan;schedule(250);}});
                }catch(RuntimeException error){ui.post(()->{if(token==epoch)pause("충돌 계산 오류");});}
            });
            return;
        }
        if(marks!=null){marks.update(frame,cached);marks.setVisibility(View.VISIBLE);}
        status.setText(frame.arrows.size()+"개 · ♥"+frame.hearts+(cached.complete?" · 다음 "+cached.order.get(0).id:" · 충돌/교착 검토"));
        if(!automatic || !cached.complete){schedule(delay(false));return;}
        if(++attempts>1000){pause("조작 한도");return;}
        Vision.Arrow arrow=cached.order.get(0);
        Rect screen=getSystemService(WindowManager.class).getMaximumWindowMetrics().getBounds();
        if(screen.width()!=width || screen.height()!=height){pause("화면 크기 변경");return;}
        float x=Solver.screenX(arrow.tap,width,frame.w),y=Solver.screenY(arrow.tap,height,frame.h,frame.w);
        if(y<height*.18f || y>height*.87f || x<width*.035f || x>width*.965f || inspect()==null){
            if(active)pause("터치 범위 확인");return;
        }
        if(marks!=null)marks.setVisibility(View.INVISIBLE);
        Path path=new Path();path.moveTo(x,y);
        GestureDescription tap=new GestureDescription.Builder()
            .addStroke(new GestureDescription.StrokeDescription(path,0,60)).build();
        if(!dispatchGesture(tap,null,null)){pause("자동 터치 실패");return;}
        pending=arrow;before=frame;dispatchedAt=SystemClock.uptimeMillis();
        if(note("action",image,frame,arrow,"no blockers in both models; order="+ids(cached)))schedule(delay(true));
    }
    private String ids(Solver.Plan plan){
        StringBuilder list=new StringBuilder();
        for(Vision.Arrow a:plan.order){if(list.length()>0)list.append(',');list.append(a.id);}
        return list.toString();
    }
}

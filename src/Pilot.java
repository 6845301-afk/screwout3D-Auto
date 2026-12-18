package auto.screw;

import android.accessibilityservice.*;
import android.app.ActivityManager;
import android.graphics.*;
import android.hardware.HardwareBuffer;
import android.os.*;
import android.view.*;
import android.view.accessibility.*;
import android.widget.*;
import java.util.concurrent.*;

public class Pilot extends AccessibilityService {
    static Pilot live;
    final Handler ui=new Handler(Looper.getMainLooper());
    final ExecutorService worker=Executors.newSingleThreadExecutor();
    LinearLayout bar;
    Marks marks;
    Navigator nav;
    TextView status;
    String game,last="";
    int box,slot,end,epoch,errors,turns,repeats;
    boolean active,touch;
    public void onServiceConnected(){ live=this; }
    public void onAccessibilityEvent(AccessibilityEvent event){
        if(active && !target(getRootInActiveWindow())) pause("게임 이탈");
    }
    public void onInterrupt(){pause("중단");}
    public void onDestroy(){stop();live=null;worker.shutdown();super.onDestroy();}
    boolean target(AccessibilityNodeInfo n){
        return n!=null && game!=null && game.contentEquals(String.valueOf(n.getPackageName()));
    }
    void add(String text,Runnable action){
        Button b=new Button(this);
        b.setText(text);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setOnClickListener(v->action.run());
        bar.addView(b);
    }
    void arm(String id,int a,int b,int c,boolean allow,boolean debug){
        stop();
        game=id;box=a;slot=b;end=c;touch=allow;
        if(debug){
            marks=new Marks(this);
            marks.setVisibility(View.INVISIBLE);
            WindowManager.LayoutParams overlay=new WindowManager.LayoutParams(-1,-1,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE|WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT);
            getSystemService(WindowManager.class).addView(marks,overlay);
        }
        bar=new LinearLayout(this);
        bar.setBackgroundColor(0xee162c39);
        status=new TextView(this);
        status.setMaxEms(8);
        status.setTextSize(12);
        status.setTextColor(Color.WHITE);
        status.setText("대기");
        bar.addView(status);
        add("시작",()->{
            if(active)return;
            nav=new Navigator();loadExperience();previous=null;unstable=flicker=0;
            playedBoard=false;stageClicked=false;
            active=true;errors=turns=repeats=0;last="";
            schedule(400);
        });
        add("일시정지",()->pause("정지"));
        add("종료",this::stop);
        WindowManager.LayoutParams lp=new WindowManager.LayoutParams(-2,-2,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,PixelFormat.TRANSLUCENT);
        lp.gravity=Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL;
        getSystemService(WindowManager.class).addView(bar,lp);
    }
    void pause(String msg){
        active=false;epoch++;
        if(marks!=null)marks.setVisibility(View.INVISIBLE);
        ui.removeCallbacksAndMessages(null);
        if(status!=null)status.setText(msg);
    }
    void stop(){
        pause("");
        if(bar!=null)getSystemService(WindowManager.class).removeView(bar);
        if(marks!=null)getSystemService(WindowManager.class).removeView(marks);
        marks=null;bar=null;status=null;game=null;
    }
    void schedule(long delay){
        if(marks!=null)ui.postDelayed(()->marks.setVisibility(View.INVISIBLE),delay-150);
        ui.postDelayed(this::tick,delay);
    }
    void fail(){fail("캡처 실패");}
    void fail(String msg){
        last="";previous=null;
        status.setText(msg);
        if(++errors>=4)pause(msg);
        else schedule(1200L*errors);
    }
    int controlTop(){
        int[] pos=new int[2];
        bar.getLocationOnScreen(pos);
        return pos[1];
    }
    class Guard {
        int count;
        String reason="";
        AccessibilityNodeInfo next;
        final Rect display=getSystemService(WindowManager.class).getMaximumWindowMetrics().getBounds();
        void read(AccessibilityNodeInfo n,int depth){
            if(n==null || !reason.isEmpty() || getPackageName().contentEquals(String.valueOf(n.getPackageName())))return;
            if(++count>500 || depth>32){reason="화면 구조 초과";return;}
            Rect r=new Rect();
            n.getBoundsInScreen(r);
            if(n.isVisibleToUser()){
                String t=String.valueOf(n.getText()), d=String.valueOf(n.getContentDescription());
                boolean web=String.valueOf(n.getClassName()).contains("WebView");
                reason=Engine.risk(t+" "+d,web,r.top,r.bottom,display.height());
                if(!reason.isEmpty())return;
                if(target(n) && n.isEnabled() && n.isClickable() && (Engine.advance(t)||Engine.advance(d))) next=n;
            }
            for(int i=0;i<n.getChildCount()&&reason.isEmpty();i++)read(n.getChild(i),depth+1);
        }
    }
    Guard inspect(){
        AccessibilityNodeInfo root=getRootInActiveWindow();
        if(!target(root)){pause(root==null?"화면 접근 불가":"외부 앱");return null;}
        Guard g=new Guard();g.read(root,0);
        if(!g.reason.isEmpty()){pause(g.reason);return null;}
        return g;
    }
    void tick(){
        if(!active || inspect()==null)return;
        PowerManager power=getSystemService(PowerManager.class);
        int battery=getSystemService(BatteryManager.class).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        ActivityManager.MemoryInfo mem=new ActivityManager.MemoryInfo();
        getSystemService(ActivityManager.class).getMemoryInfo(mem);
        if(!power.isInteractive() || power.getCurrentThermalStatus()>=PowerManager.THERMAL_STATUS_SEVERE ||
            (battery>=0 && battery<=12) || mem.lowMemory){pause("자원 보호");return;}
        int token=epoch,a=box,b=slot,c=end,cut=controlTop();
        takeScreenshot(Display.DEFAULT_DISPLAY,worker,new TakeScreenshotCallback(){
            public void onFailure(int code){ui.post(()->{if(token==epoch)fail();});}
            public void onSuccess(ScreenshotResult result){
                try(HardwareBuffer buf=result.getHardwareBuffer()){
                    int w=buf.getWidth(),h=buf.getHeight(),height=(int)(360L*h/w);
                    if(height<480 || height>1100)throw new IllegalArgumentException();
                    Bitmap full=Bitmap.wrapHardwareBuffer(buf,result.getColorSpace());
                    if(full==null)throw new IllegalStateException();
                    Bitmap small;
                    try{small=Bitmap.createScaledBitmap(full,360,height,true);}
                    finally{if(w!=360)full.recycle();}
                    Bitmap cpu=small.copy(Bitmap.Config.ARGB_8888,false);
                    small.recycle();
                    int[] pixels=new int[360*height];
                    cpu.getPixels(pixels,0,360,0,0,360,height);
                    cpu.recycle();
                    Engine e=Engine.scan(pixels,height,height*a/100,height*b/100,Math.min(height*c/100,cut*360/w));
                    ui.post(()->{if(token==epoch)act(e,w,h);});
                }catch(RuntimeException ex){onFailure(-1);}
            }
        });
    }
    boolean stable(String key){
        if(!last.equals(key)){last=key;repeats=1;schedule(650);return false;}
        if(++repeats>6 || ++turns>400){pause("반복 보호");return false;}
        if(repeats%2!=0){schedule(650);return false;}
        return true;
    }
    boolean playedBoard, stageClicked;
    android.content.SharedPreferences experience(){
        return getSharedPreferences("gesture-results-v1",MODE_PRIVATE);
    }
    void loadExperience(){
        android.content.SharedPreferences saved=experience();
        for(int d=0;d<8;d++){
            nav.success[d]=saved.getInt(game+":rotated:"+d,0);
            nav.failure[d]=saved.getInt(game+":stalled:"+d,0);
        }
    }
    void saveExperience(){
        android.content.SharedPreferences saved=experience();
        android.content.SharedPreferences.Editor update=saved.edit();
        for(int d=0;d<8;d++){
            update.putInt(game+":rotated:"+d,nav.success[d]);
            update.putInt(game+":stalled:"+d,nav.failure[d]);
        }
        update.putInt(game+":removed",saved.getInt(game+":removed",0)+nav.verifiedTaps);
        update.putInt(game+":unconfirmed",saved.getInt(game+":unconfirmed",0)+nav.missedTaps);
        nav.verifiedTaps=nav.missedTaps=0;
        update.apply();
    }
    boolean transition(Guard guard,Engine frame,int width){
        Rect bounds=new Rect();
        guard.next.getBoundsInScreen(bounds);
        if(stageClicked || !playedBoard || nav.attempts>=400 || bounds.isEmpty() ||
            bounds.left<18 || bounds.right>width-18 || bounds.top<frame.top*width/360 ||
            bounds.bottom>frame.bottom*width/360 || bounds.bottom>controlTop()){
            pause("스테이지 전환 확인 필요");return true;
        }
        if(!stable("next"+guard.next.getText()+guard.next.getContentDescription()+bounds.toShortString()))return true;
        if(!guard.next.performAction(AccessibilityNodeInfo.ACTION_CLICK)){
            pause("스테이지 버튼 실패");return true;
        }
        stageClicked=true;
        previous=null;
        nav.pending=null;
        nav.before=null;
        schedule(2600);
        return true;
    }
    Engine previous;
    int unstable;
    void act(Engine e,int w,int h){
        Guard g=inspect();
        if(g==null)return;
        if(g.display.width()!=w || g.display.height()!=h){pause("화면 크기 변경");return;}
        if(touch && g.next!=null && transition(g,e,w))return;
        last="";
        if(!e.board()){previous=null;fail(e.reason());return;}
        if(stageClicked){
            int totalAttempts=nav.attempts+1;
            nav=new Navigator();loadExperience();nav.attempts=totalAttempts;
            stageClicked=false;
        }
        if(e.bottom*w/360>controlTop()){pause("제어창 겹침");return;}
        errors=0;
        if(marks!=null){
            marks.frame=e;
            marks.setVisibility(View.VISIBLE);
            marks.invalidate();
        }
        if(!touch){
            status.setText("관찰 "+e.screws.size()+" / "+e.free);
            schedule(1700);return;
        }
        Engine prior=previous;
        previous=e;
        if(prior==null || Navigator.delta(prior.grid,e.grid)>=24 ||
            !java.util.Arrays.equals(prior.room,e.room) || !java.util.Arrays.equals(prior.stored,e.stored) || prior.free!=e.free){
            if(++unstable>=10){pause("화면 불안정");return;}
            status.setText("화면 확인");
            schedule(620);return;
        }
        unstable=0;
        if(nav.pending!=null && nav.pending.screw!=null &&
            Navigator.near(prior.screws,nav.pending.screw)!=Navigator.near(e.screws,nav.pending.screw)){
            if(++flicker>=5){pause("제거 판정 불안정");return;}
            schedule(650);return;
        }
        playedBoard=true;
        boolean hadPending=nav.pending!=null;
        if(!nav.verify(e)){
            status.setText(nav.report);schedule(820);return;
        }
        if(hadPending)saveExperience();
        Navigator.Move move=nav.plan(e);
        if(move==null){pause(nav.report);return;}
        Engine.Screw s=move.screw;
        if(s!=null && !highConfidence(prior,s)){
            if(++flicker<3){schedule(650);return;}
            nav.recover=true;
            move=nav.plan(e);
            if(move==null){pause(nav.report);return;}
            s=null;
        }
        flicker=0;
        String action=s==null?"회전":"제거";
        status.setText(nav.report+"\n"+action+" · 빈칸 "+e.free);
        Path path=new Path();
        path.moveTo(move.x*w/360f,move.y*w/360f);
        if(s==null)path.lineTo(move.u*w/360f,move.v*w/360f);
        GestureDescription gesture=new GestureDescription.Builder()
            .addStroke(new GestureDescription.StrokeDescription(path,0,move.ms)).build();
        if(!dispatchGesture(gesture,null,null)){pause("제스처 거부");return;}
        nav.sent(e,move);
        previous=null;
        schedule(getSystemService(PowerManager.class).isPowerSaveMode()?2400:1250);
    }
    int flicker;
    boolean highConfidence(Engine e,Engine.Screw s){
        for(Engine.Screw t:e.screws)
            if(t.quality>=29 && Engine.close(t.color,s.color) && Math.abs(t.x-s.x)<=5 && Math.abs(t.y-s.y)<=5)return true;
        return false;
    }
}

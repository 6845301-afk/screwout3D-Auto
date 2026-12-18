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
    void arm(String id,int a,int b,int c,boolean allow){
        stop();
        game=id;box=a;slot=b;end=c;touch=allow;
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
        ui.removeCallbacksAndMessages(null);
        if(status!=null)status.setText(msg);
    }
    void stop(){
        pause("");
        if(bar!=null)getSystemService(WindowManager.class).removeView(bar);
        bar=null;status=null;game=null;
    }
    void schedule(long delay){ui.postDelayed(this::tick,delay);}
    void fail(){fail("캡처 실패");}
    void fail(String msg){
        last="";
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
    void act(Engine e,int w,int h){
        Guard g=inspect();
        if(g==null)return;
        if(g.display.width()!=w || g.display.height()!=h){pause("화면 크기 변경");return;}
        if(!e.reason().isEmpty()){fail(e.reason());return;}
        if(e.bottom*w/360>controlTop()){pause("제어창 겹침");return;}
        errors=0;
        status.setText((touch?"자동":"관찰")+" "+e.screws.size()+" / "+e.free);
        if(!touch){schedule(1700);return;}
        if(g.next!=null){
            Rect r=new Rect();
            g.next.getBoundsInScreen(r);
            if(r.isEmpty() || r.left<0 || r.right>w || r.top<e.top*w/360 || r.bottom>e.bottom*w/360){
                pause("버튼 범위 밖");return;
            }
            if(!stable("next"+r.toShortString()))return;
            if(g.next.performAction(AccessibilityNodeInfo.ACTION_CLICK)) schedule(2600);
            else fail();
            return;
        }

        Engine.Screw s=e.choose();
        Path path=new Path();
        if(s!=null){
            if(!stable(s.x/5+","+s.y/5+","+s.color))return;
            path.moveTo(s.x*w/360f,s.y*w/360f);
        }else{
            if(!stable("rotate"))return;
            float y=(e.top+e.bottom)*w/720f;
            path.moveTo(w*.32f,y);path.lineTo(w*.68f,y);
        }
        GestureDescription gesture=new GestureDescription.Builder()
            .addStroke(new GestureDescription.StrokeDescription(path,0,s==null?420:65)).build();
        if(!dispatchGesture(gesture,null,null)){pause("터치 실패");return;}
        schedule(getSystemService(PowerManager.class).isPowerSaveMode()?2400:1250);
    }
}

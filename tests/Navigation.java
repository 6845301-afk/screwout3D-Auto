package auto.screw;

import java.util.*;
import static auto.screw.Check.check;

final class Navigation {
    static Engine scene(int color){
        Engine e=new Engine();
        e.free=e.slots=5;e.trays=2;e.room[0]=2;e.room[9]=1;
        e.top=268;e.bottom=688;
        Arrays.fill(e.grid,color);
        return e;
    }
    static Engine.Screw red(int x){return new Engine.Screw(x,410,0,33);}
    static void run(){
        Engine a=scene(0xcc5500),b=scene(0x1144ee);
        Navigator n=new Navigator();
        Set<String> directions=new HashSet<>();
        Set<Integer> durations=new HashSet<>(),lengths=new HashSet<>();
        for(int i=0;i<8;i++){
            Navigator.Move m=n.plan(a);
            if(m==null || m.screw!=null || m.x<50 || m.x>310 || m.u<50 || m.u>310 ||
                m.y<=a.top || m.y>=a.bottom || m.v<=a.top || m.v>=a.bottom)throw new AssertionError("unsafe path");
            directions.add(Integer.signum(m.u-m.x)+":"+Integer.signum(m.v-m.y));
            durations.add(m.ms);lengths.add(Math.abs(m.u-m.x)+Math.abs(m.v-m.y));
            n.sent(a,m);
            if(n.verify(a) || !n.verify(a))throw new AssertionError("settling");
        }
        check(directions.size()==8,"all eight swipe directions within bounds");
        check(lengths.size()>2 && durations.size()>2,"adaptive swipe");
        check(n.plan(a)==null && n.report.equals("회전 반응 없음"),"bounded stalled recovery");
        n=new Navigator();
        n.sent(a,n.plan(a));
        check(n.verify(b) && n.report.equals("새 각도"),"motion detected");
        n.sent(b,n.plan(b));
        check(n.verify(a) && n.report.equals("이전 각도") && n.stuck==1,"revisited scene");
        a.screws.add(red(110));
        Navigator.Move tap=n.plan(a);
        check(tap.screw!=null && tap.ms==65 && tap.x==110 && tap.y==410,"original tap");
        n.sent(a,tap);
        check(n.plan(a)==null,"pending action blocks next tap");
        check(!n.verify(a) && !n.verify(a) && n.verify(a) && n.plan(a).screw==null,"miss forces rotation");
        n.sent(a,n.plan(a));
        n.verify(b);
        check(n.plan(a).screw==null,"missed target suppressed on revisit");
        n=new Navigator();
        n.sent(a,n.plan(a));
        Engine changed=scene(0xcc5500);
        check(!n.verify(changed),"disappearance alone inconclusive");
        changed.room[0]--;
        check(n.verify(changed) && n.report.equals("제거 확인") && n.seen.isEmpty(),"matching tray change verifies removal");
        n=new Navigator();
        n.sent(a,n.plan(a));
        Engine wrong=scene(0xcc5500);wrong.room[9]=0;
        check(!n.verify(wrong) && !n.verify(wrong) && n.verify(wrong) && n.recover,"unrelated tray change rejected");
        n=new Navigator();
        a.screws.clear();a.screws.add(new Engine.Screw(100,400,0,24));
        check(n.plan(a).screw==null,"low confidence rotates");
        a.screws.clear();a.screws.add(new Engine.Screw(120,405,15,34));
        check(n.plan(a).screw==null,"search before temporary storage");
        for(Engine e:new Engine[]{a,b,scene(0x008800)}){
            n.sent(e,n.plan(e));n.verify(scene(0x733175));
        }
        a.free=2;
        check(n.plan(a).screw==null,"keep two empty slots");
        a.free=3;
        check(n.plan(a).screw!=null,"allow spare after exploration");
        n.sent(a,n.plan(a));
        Engine st=scene(0xcc5500);st.free=2;st.stored[15]=1;
        check(n.verify(st) && n.report.equals("제거 확인"),"stored screw verified");
        a.screws.clear();
        a.room[0]=2;a.room[9]=3;
        a.screws.add(new Engine.Screw(140,480,9,36));
        a.screws.add(red(112));a.screws.add(red(156));
        int[] orig=a.room.clone();
        check(a.choose().color==0 && Arrays.equals(orig,a.room),"lookahead completes tray without mutating frame");
        Navigator navigation=new Navigator();
        Engine home=scene(0x2244bb), target=scene(0x227744), intermediate=scene(0x552233);
        target.screws.add(new Engine.Screw(155,411,9,33));
        Navigator.Viewpoint start=navigation.remember(home), goal=navigation.remember(target);
        Navigator.Viewpoint middle=navigation.remember(intermediate);
        start.exits[3]=middle;
        middle.exits[1]=goal;
        check(navigation.route(start,home)==3,"route to needed colour across two observed turns");
        check(navigation.plan(home).u<navigation.plan(home).x,"memory chooses known left route");
        goal.missed.add(target.screws.get(0));
        check(navigation.route(start,home)<0,"failed remembered screw not a route goal");
        Engine.Screw from=new Engine.Screw(90,410,0,33,512);
        Engine.Screw to=new Engine.Screw(170,480,0,32,512);
        check(Navigator.uniqueMatch(from,Collections.singletonList(to))==to,"unique appearance match across a turn");
        check(Navigator.uniqueMatch(from,Arrays.asList(from,to))==null,"ambiguous identical screws stay separate");
        check(home.screws.isEmpty() && navigation.swipe(home,0)!=null,"empty visible angle can be explored");
        a.slots=4;
        check(n.plan(a)==null,"invalid HUD prohibits swipe");
        check(Engine.searchDepth(4,2)==4 && Engine.searchDepth(12,5)==2,"search depth adapts within budget");
    }
}

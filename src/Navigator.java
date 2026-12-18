package auto.screw;

import java.util.*;

final class Navigator {
    // The scene grid excludes HUD, slots, booster buttons and the banner.
    static final int COLS=32, ROWS=36;
    static final int[][] DIR={{1,0},{0,-1},{-1,1},{-1,0},{1,1},{0,1},{-1,-1},{1,-1}};
    static final class Move {
        final Engine.Screw screw;
        final int x,y,u,v,ms;
        Move(Engine.Screw s,int x,int y,int u,int v,int ms){
            screw=s;this.x=x;this.y=y;this.u=u;this.v=v;this.ms=ms;
        }
    }
    static final class Viewpoint {
        final int[] grid;
        int tried;
        List<Engine.Screw> observed;
        final Viewpoint[] exits=new Viewpoint[8];
        final List<Engine.Screw> missed=new ArrayList<>();
        Viewpoint(Engine e){grid=e.grid;observed=new ArrayList<>(e.screws);}
    }
    final List<Viewpoint> seen=new ArrayList<>();
    int rotations,stuck,cursor,attempts,settling;
    String report="탐색 준비";
    Move pending;
    Engine before;
    Viewpoint origin;
    boolean recover;
    int direction;
    final int[] success=new int[8], failure=new int[8];
    int verifiedTaps, missedTaps;
    static boolean sameAppearance(Engine.Screw a,Engine.Screw b){
        return a.quality>=29 && b.quality>=29 && a.surroundings!=0 &&
            a.surroundings==b.surroundings && Engine.close(a.color,b.color);
    }
    static Engine.Screw uniqueMatch(Engine.Screw query,List<Engine.Screw> candidates){
        Engine.Screw found=null;
        for(Engine.Screw candidate:candidates)if(sameAppearance(query,candidate)){
            if(found!=null)return null;
            found=candidate;
        }
        return found;
    }
    static void carryMisses(Viewpoint source,Viewpoint destination){
        if(source==destination)return;
        for(Engine.Screw miss:source.missed){
            Engine.Screw match=uniqueMatch(miss,destination.observed);
            Engine.Screw reverse=match==null?null:uniqueMatch(match,source.observed);
            if(reverse!=null && near(Collections.singletonList(reverse),miss) && !near(destination.missed,match))
                destination.missed.add(match);
        }
    }
    Viewpoint remember(Engine e){
        Viewpoint view=find(e);
        if(view==null){view=new Viewpoint(e);seen.add(view);}
        else view.observed=new ArrayList<>(e.screws);
        return view;
    }
    // Follow only observed directed edges. Coordinates at the destination never drive a tap.
    int route(Viewpoint start,Engine e){
        Map<Viewpoint,Integer> first=new HashMap<>();
        ArrayDeque<Viewpoint> queue=new ArrayDeque<>();
        first.put(start,-1);queue.add(start);
        while(!queue.isEmpty()){
            Viewpoint view=queue.remove();
            if(view!=start)for(Engine.Screw candidate:view.observed)
                if(candidate.quality>=29 && e.bin(candidate.color)>=0 && !near(view.missed,candidate))
                    return first.get(view);
            for(int d=0;d<8;d++){
                Viewpoint next=view.exits[d];
                if(next!=null && !first.containsKey(next)){
                    first.put(next,view==start?d:first.get(view));queue.add(next);
                }
            }
        }
        return -1;
    }
    static int delta(int[] a,int[] b){
        int changed=0;
        for(int i=0;i<a.length;i++){
            int x=a[i],y=b[i];
            int diff=Math.abs((x>>16&255)-(y>>16&255))+Math.abs((x>>8&255)-(y>>8&255))+Math.abs((x&255)-(y&255));
            if(diff>68)changed++;
        }
        return changed;
    }
    Viewpoint find(Engine e){
        for(Viewpoint v:seen)if(delta(v.grid,e.grid)<32)return v;
        return null;
    }
    static boolean near(List<Engine.Screw> list,Engine.Screw s){
        for(Engine.Screw t:list)
            if(Math.abs(t.x-s.x)<15 && Math.abs(t.y-s.y)<15 && Engine.close(s.color,t.color))return true;
        return false;
    }
    void sent(Engine e,Move m){
        before=e;pending=m;settling=0;attempts++;
        origin=remember(e);
        if(m.screw==null){
            direction=cursor;
            origin.tried|=1<<direction;
            cursor=(cursor+1)%8;
            rotations++;
            recover=false;
        }
    }
    // Wait once for the game animation if the first result is ambiguous.
    boolean verify(Engine e){
        if(pending==null)return true;
        Engine.Screw s=pending.screw;
        if(s==null){
            int change=delta(before.grid,e.grid);
            if(change<24 && settling++==0){report="회전 확인 중";return false;}
            if(change<24){
                failure[direction]=Math.min(100,failure[direction]+1);
                origin.exits[direction]=null;stuck++;report="회전 정체";
            }else{
                success[direction]=Math.min(100,success[direction]+1);
                boolean revisit=find(e)!=null;
                origin.exits[direction]=remember(e);
                carryMisses(origin,origin.exits[direction]);
                if(revisit){stuck++;report="이전 각도";}
                else {stuck=0;report="새 각도";}
            }
        }else{
            int bin=before.bin(s.color);
            boolean filled=bin>=0 && e.room[bin]<before.room[bin];
            boolean stored=false;
            for(int i=0;i<Engine.COLORS;i++)
                if(Engine.close(i,s.color) && e.stored[i]>before.stored[i] && e.free<before.free)stored=true;
            int patch=before.patchChange(e,s);
            boolean vacated=!near(e.screws,s) || patch>=13;
            boolean slotConfirmed=before.oneNewOccupiedSlot(e) && patch>=10;
            if(vacated && (filled || stored || slotConfirmed || (patch>=13 && before.oneTrayHoleFilled(e)))){
                verifiedTaps++;seen.clear();rotations=stuck=0;report="제거 확인";recover=false;
            }else{
                if(settling++<2){report="제거 확인 중";return false;}
                missedTaps++;origin.missed.add(s);
                recover=true;report="제거 미확인";
            }
        }
        pending=null;before=null;
        return true;
    }
    Move plan(Engine e){
        if(!e.board() || pending!=null || e.bottom-e.top<125){report="게임판 불명";return null;}
        if(attempts>=400){report="조작 한도";return null;}
        Viewpoint view=remember(e);
        if(e.free<Engine.MIN_FREE_FOR_TAP){report="임시 슬롯 부족";return null;}
        Engine.Screw screw=recover?null:e.choose(view.missed,false);
        if(screw!=null)return new Move(screw,screw.x,screw.y,screw.x,screw.y,65);
        if(rotations>=18 || stuck>=8){report=stuck>=8?"회전 반응 없음":"탐색 한도";return null;}
        int route=route(view,e);
        if(route>=0 && !recover){
            Move move=swipe(e,route);
            if(move!=null){cursor=route;report="필요한 색으로 이동";return move;}
        }
        if(!recover && seen.size()>=3 && e.free>=3){
            screw=e.choose(view.missed,true);
            if(screw!=null)return new Move(screw,screw.x,screw.y,screw.x,screw.y,65);
        }
        Move best=null;
        int bestDirection=0,bestScore=Integer.MIN_VALUE;
        for(int i=0;i<8;i++){
            int d=(cursor+i)%8;
            if((view.tried&(1<<d))!=0)continue;
            Move move=swipe(e,d);
            int score=32*(success[d]+1)/(success[d]+failure[d]+2)-i;
            if(move!=null && !view.observed.isEmpty())score+=information(e,move);
            if(move!=null && score>bestScore){best=move;bestScore=score;bestDirection=d;}
        }
        if(best!=null){cursor=bestDirection;return best;}
        report="안전 경로 없음";return null;
    }
    // Prefer turning across the foreground silhouette into a less observed edge.
    int information(Engine e,Move move){
        int start=0,end=0;
        for(int index=0;index<e.grid.length;index++){
            if(Engine.sky(e.grid[index]))continue;
            int x=Engine.gx(index),y=e.gy(index);
            if(Math.abs(x-move.x)<42 && Math.abs(y-move.y)<42)start++;
            if(Math.abs(x-move.u)<42 && Math.abs(y-move.v)<42)end++;
        }
        return Math.max(-8,Math.min(8,(start-end)/6));
    }
    Move swipe(Engine e,int d){
        int dx=DIR[d][0],dy=DIR[d][1];
        int len=82+Math.min(stuck,3)*21+rotations%3*9;
        if(dx*dy!=0)len=len*7/10;
        len=Math.min(len,e.bottom-e.top-58);
        int best=Integer.MAX_VALUE;
        Move result=null;
        for(int i=0;i<e.grid.length;i++){
            int x=Engine.gx(i),y=e.gy(i),u=x+dx*len,v=y+dy*len;
            if(x<50 || x>310 || y<e.top+24 || y>e.bottom-24 ||
               u<50 || u>310 || v<e.top+24 || v>e.bottom-24)continue;
            boolean clear=true;
            for(Engine.Screw s:e.screws)if(Math.abs(x-s.x)<19 && Math.abs(y-s.y)<19){clear=false;break;}
            if(!clear)continue;
            int cost=Math.abs(x+u-360)+Math.abs(y+v-e.top-e.bottom);
            if(Engine.sky(e.grid[i]))continue;
            if(cost<best){
                best=cost;
                result=new Move(null,x,y,u,v,330+Math.min(stuck,3)*40+rotations%3*35);
            }
        }
        return result;
    }
}

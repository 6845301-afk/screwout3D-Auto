package auto.yarn;

import java.util.*;

final class Planner {
    static final class Move {
        final int cell,color,spool,quantity;
        final int[] cells;
        Move(int cell,int color,int[] cells){this(cell,color,cells,-1,cells.length);}
        Move(int cell,int color,int[] cells,int spool,int quantity){
            this.cell=cell;this.color=color;this.cells=cells;this.spool=spool;this.quantity=quantity;
        }
    }
    static void neighbors(int cell,int[] out){
        int x=cell%Engine.SIDE,y=cell/Engine.SIDE;
        out[0]=x==0?-1:cell-1;out[1]=x==Engine.SIDE-1?-1:cell+1;
        out[2]=y==0?-1:cell-Engine.SIDE;out[3]=y==Engine.ROWS-1?-1:cell+Engine.SIDE;
    }
    static boolean edge(int cell){
        return cell%Engine.SIDE==0 || cell%Engine.SIDE==Engine.SIDE-1 ||
            cell<Engine.SIDE || cell>=Engine.CELLS-Engine.SIDE;
    }
    static List<Move> moves(int[] board,int channels,BitSet blocked){
        BitSet outside=new BitSet(Engine.CELLS),visited=new BitSet(Engine.CELLS);
        int[] queue=new int[Engine.CELLS],adjacent=new int[4];
        int count=0;
        for(int i=0;i<board.length;i++)if(board[i]==Engine.EMPTY && edge(i)){
            outside.set(i);queue[count++]=i;
        }
        for(int i=0;i<count;i++){
            neighbors(queue[i],adjacent);
            for(int n:adjacent)if(n>=0 && board[n]==Engine.EMPTY && !outside.get(n)){
                outside.set(n);queue[count++]=n;
            }
        }
        List<Move> options=new ArrayList<>();
        for(int i=0;i<board.length;i++){
            int color=board[i];
            if(color<0 || (channels&(1<<color))==0 || visited.get(i))continue;
            int end=1,tap=-1;
            queue[0]=i;visited.set(i);
            for(int j=0;j<end;j++){
                int cell=queue[j];
                neighbors(cell,adjacent);
                boolean accessible=edge(cell);
                for(int n:adjacent)if(n>=0){
                    accessible|=outside.get(n);
                    if(board[n]==color && !visited.get(n)){visited.set(n);queue[end++]=n;}
                }
                if(accessible && !blocked.get(cell) && tap<0)tap=cell;
            }
            if(tap>=0)options.add(new Move(tap,color,Arrays.copyOf(queue,end)));
        }
        return options;
    }
    static Move spoolPlan(Engine frame,BitSet failed){
        if(!frame.ready())return null;
        // Front-column identities are tracked separately, even for identical colours.
        int usable=0;
        for(int id=0;id<frame.columns;id++){
            if(frame.spoolColors[id]>=0 && frame.amounts[id]>0 && !frame.linked(id) && !failed.get(id))usable|=1<<id;
        }
        return search(frame,frame.tiles,usable,Integer.bitCount(usable),new HashMap<>()).first;
    }
    private static final class Forecast {
        final Move first;
        final int score;
        Forecast(Move first,int score){this.first=first;this.score=score;}
    }
    private static Forecast search(Engine frame,int[] board,int usable,int depth,Map<String,Forecast> cache){
        if(depth==0 || usable==0)return new Forecast(null,0);
        String key=usable+":"+Arrays.toString(board);
        Forecast saved=cache.get(key);
        if(saved!=null)return saved;
        Forecast best=new Forecast(null,0);
        for(int id=0;id<frame.columns;id++)if((usable&(1<<id))!=0){
            int color=frame.spoolColors[id],quantity=frame.amounts[id],count=0;
            List<Move> groups=moves(board,1<<color,new BitSet());
            for(Move group:groups)count+=group.cells.length;
            if(count<quantity)continue;
            int[] selected=new int[quantity],next=board.clone();
            int at=0;
            for(Move group:groups)for(int index:group.cells)if(at<quantity){
                selected[at++]=index;next[index]=Engine.EMPTY;
            }
            int following=search(frame,next,usable&~(1<<id),depth-1,cache).score;
            int score=200+quantity+following*3/4;
            if(score>best.score)best=new Forecast(new Move(selected[0],color,selected,id,quantity),score);
        }
        cache.put(key,best);
        return best;
    }
    static final class Branch {
        final int[] grid;
        final int channels,score;
        final Move first;
        Branch(int[] grid,int channels,int score,Move first){
            this.grid=grid;this.channels=channels;this.score=score;this.first=first;
        }
    }
    // A visible spool may be exhausted after one move. Hidden spool colours are unknown.
    static Move plan(Engine engine,BitSet blocked){
        if(!engine.safe || engine.free()<2)return null;
        int channels=0;
        for(int color:engine.spools)if(color>=0)channels|=1<<color;
        List<Move> root=moves(engine.tiles,channels,blocked);
        int depth=Math.min(Integer.bitCount(channels),root.size()>12?2:4);
        List<Branch> beam=Collections.singletonList(new Branch(engine.tiles,channels,0,null));
        Branch best=null;
        for(int step=0;step<depth;step++){
            List<Branch> next=new ArrayList<>();
            for(Branch state:beam){
                List<Move> options=step==0?root:moves(state.grid,state.channels,blocked);
                for(Move move:options){
                    int[] grid=state.grid.clone();
                    for(int cell:move.cells)grid[cell]=Engine.EMPTY;
                    int remaining=state.channels&~(1<<move.color);
                    int open=moves(grid,remaining,blocked).size();
                    int score=state.score+Math.min(move.cells.length,12)*2+38+
                        Math.min(open,8)*3-(remaining!=0 && open==0?18:0);
                    Branch child=new Branch(grid,remaining,score,state.first==null?move:state.first);
                    next.add(child);
                    if(best==null || child.score>best.score)best=child;
                }
            }
            next.sort((a,b)->Integer.compare(b.score,a.score));
            if(next.isEmpty())break;
            beam=next.subList(0,Math.min(8,next.size()));
        }
        return best==null?null:best.first;
    }
}

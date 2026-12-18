package auto.screw;

final class Check {
    static int[] screen=new int[360*720];
    static void circle(int x,int y,int r,int color){
        for(int i=-r;i<=r;i++) for(int j=-r;j<=r;j++)
            if(i*i+j*j<=r*r) screen[(y+j)*360+x+i]=color;
    }
    static void hole(int x,int y,int color){
        circle(x,y,14,color);
        circle(x,y,7,0x202020);
    }
    static void check(boolean ok,String name){
        if(!ok) throw new AssertionError(name);
        System.out.println("PASS "+name);
    }
    public static void main(String[] args){
        check(!Engine.scan(screen,720,110,180,650).board(),"blank");
        hole(80,110,0xff2020);
        hole(80,180,0xffffff);
        hole(120,180,0xffffff);
        hole(160,180,0xffffff);
        circle(160,180,7,0x00ff00);
        hole(100,400,0xff0000);
        hole(220,440,0x0000ff);
        Engine e=Engine.scan(screen,720,110,180,650);
        check(e.room[0]==1 && e.free==2 && e.stored[8]==1,"tray and slots");
        check(e.screws.size()==2,"deduplicate");
        check(Math.abs(e.choose().x-100)<5 && e.choose().color==0,"direct match");
        e.room[0]=0;
        check(e.choose()==null,"missing tray");
        e.room[8]=1;
        check(e.choose()!=null,"spare capacity");
        e.free=1;
        check(e.choose()==null,"reserve last slot");
        e.room[0]=2;e.room[16]=1;
        check(e.choose().color==16,"finish tray first");
        check(Engine.close(23,0) && !Engine.close(-1,0),"hue boundary");
        check(Engine.danger("watch ad") && Engine.danger("₩1,000") && Engine.danger("구매"),"payment guard");
        check(!Engine.advance("Retry") && !Engine.advance("무료 재도전 광고") && Engine.advance("Free retry") && Engine.advance("다음 단계"),"exact labels");
    }
}

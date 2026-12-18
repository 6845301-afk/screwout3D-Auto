package auto.screw;

final class Check {
    static int[] screen=new int[360*839];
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
        Navigation.run();
        check(!Engine.scan(screen,720,110,180,650).board(),"blank");
        java.util.Arrays.fill(screen,0x9edafa);
        for(int x:new int[]{92,136,180,224,268})circle(x,184,8,0x67657a);
        for(int x:new int[]{42,134}){
            for(int y=90;y<150;y++)for(int i=x-35;i<=x+35;i++)
                screen[y*360+i]=Math.abs(i-x)>=30?(x==42?0x927758:0xfafafa):0xdffaff;
        }
        circle(42,110,8,0x68637a);
        circle(28,133,8,0x68637a);
        circle(56,133,8,0x68637a);
        circle(148,133,8,0x68637a);
        circle(134,110,9,0xd3d4df);
        circle(120,133,9,0xd3d4df);
        circle(92,411,12,0xf33ae0);
        circle(94,410,3,0xb730b7);
        circle(280,465,11,0x137bfa);
        circle(280,465,3,0x1259a9);
        hole(220,754,0xff0000);
        hole(130,812,0xff0000);
        Engine e=Engine.scan(screen,839,117,184,755);
        check(e.room[Engine.BROWN]==3 && e.room[Engine.WHITE]==1 && e.trays==2,"two-row trays and plus exclusions");
        check(e.free==5 && e.slots==5,"five empty slots");
        check(e.bottom<=696 && e.screws.stream().allMatch(t->t.y<696),"tools, banner and control exclusion");
        check(e.screws.stream().anyMatch(t->Math.abs(t.x-92)<5 && Engine.close(t.color,20)),"pink head");
        check(e.screws.stream().anyMatch(t->t.quality>=29),"confident synthetic screw");
        int[] model=screen.clone();
        for(int y=370;y<450;y++) for(int x=50;x<130;x++)model[y*360+x]=0xf33ae0;
        for(int y=408;y<=414;y++)for(int x=88;x<98;x++)model[y*360+x]=0xb730b7;
        Engine seam=Engine.scan(model,839,117,184,755);
        check(seam.screws.stream().noneMatch(t->t.x<130 && t.quality>=29),"same-colour panel shadow rejected");
        check(Navigator.delta(seam.grid,e.grid)>=24,"pixel grid detects changed model");
        int[] banner=screen.clone();
        java.util.Arrays.fill(banner,360*790,banner.length,0x00ff00);
        check(Navigator.delta(Engine.scan(banner,839,117,184,755).grid,e.grid)==0,"banner animation ignored");
        check(e.screws.stream().anyMatch(t->Math.abs(t.x-280)<5 && Engine.close(t.color,14)),"blue head");
        check(Engine.scan(screen,839,117,184,390).reason().equals("나사 미확인"),"raised overlay cutoff");
        circle(180,184,8,0x00ff00);
        Engine occupied=Engine.scan(screen,839,117,184,688);
        check(occupied.stored[8]==1 && occupied.free==4,"occupied slot");
        circle(180,184,12,0x9edafa);
        check(!Engine.scan(screen,839,117,184,688).board(),"missing slot stops play");
        check(Engine.risk("Ad 열기",true,1209,1280,1280).isEmpty(),"bottom ad");
        check(!Engine.risk("Ad",false,0,1280,1280).isEmpty(),"fullscreen ad");
        check(!Engine.risk("광고",false,1100,1250,1280).isEmpty(),"overlapping banner");
        check(!Engine.risk("광고",false,0,0,1280).isEmpty(),"unknown bounds");
        check(!Engine.risk("",true,0,1280,1280).isEmpty(),"webview");
        check(!Engine.risk("열기",false,600,680,1280).isEmpty(),"external link");
        check(!Engine.risk("결제",false,1210,1250,1280).isEmpty(),"payment overrides banner");
        check(e.screws.size()==2,"deduplicate");
        e.screws.clear();
        e.screws.add(new Engine.Screw(100,400,0,32));
        e.screws.add(new Engine.Screw(220,440,16,32));
        java.util.Arrays.fill(e.room,0);
        e.room[0]=1;
        check(Math.abs(e.choose().x-100)<5 && e.choose().color==0,"direct match");
        e.room[0]=0;
        check(e.choose()==null,"missing tray");
        e.room[8]=1;
        check(e.choose()!=null,"spare capacity");
        e.free=1;
        check(e.choose()==null,"reserve last slot");
        e.room[0]=1;
        check(e.choose()==null,"low slots blocks apparent direct match");
        e.free=2;
        e.room[0]=2;e.room[16]=1;
        check(e.choose().color==16,"finish tray first");
        check(Engine.close(23,0) && !Engine.close(-1,0),"hue boundary");
        check(!Engine.risk("watch ad",false,0,0,720).isEmpty() && !Engine.risk("₩1,000",false,0,0,720).isEmpty() && !Engine.risk("구매",false,0,0,720).isEmpty(),"payment guard");
        check(!Engine.advance("Retry") && !Engine.advance("무료 재도전 광고") && Engine.advance("Free retry") && Engine.advance("다음 단계"),"exact labels");
    }
}

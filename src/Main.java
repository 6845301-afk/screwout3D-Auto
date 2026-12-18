package auto.screw;

import android.app.*;
import android.os.Bundle;
import android.content.*;
import android.content.pm.*;
import android.widget.*;
import android.provider.Settings;
import java.util.*;

public class Main extends Activity {
    LinearLayout page;
    SharedPreferences prefs;
    EditText field(String title,String key,int value){
        label(title);
        EditText t=new EditText(this);
        t.setInputType(2);
        t.setText(""+prefs.getInt(key,value));
        page.addView(t);
        return t;
    }
    void label(String text){
        TextView t=new TextView(this);
        t.setText(text);
        t.setTextSize(17);
        page.addView(t);
    }
    Button button(String title){
        Button b=new Button(this);
        b.setText(title);
        page.addView(b);
        return b;
    }
    public void onCreate(Bundle state){
        super.onCreate(state);
        prefs=getSharedPreferences("options",0);
        ScrollView scroll=new ScrollView(this);
        page=new LinearLayout(this);
        page.setOrientation(1);
        page.setPadding(42,100,42,120);
        scroll.addView(page);
        setContentView(scroll);
        label("SCREW AUTO   /   실험판 0.1.3\n\n선택한 게임에서 접근성 서비스로 화면과 버튼 문구를 읽고 터치·회전을 실행합니다. 학습 기록을 선택하면 게임 화면과 조작 진단이 기기에 저장됩니다. 오인식으로 광고 또는 결제 화면이 열릴 수 있습니다. 구매 인증을 켜고 처음에는 관찰 모드를 사용하세요.\n");
        List<String> names=new ArrayList<>(), ids=new ArrayList<>();
        for(ResolveInfo r:getPackageManager().queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0)){
            String name=r.loadLabel(getPackageManager()).toString(), id=r.activityInfo.packageName;
            if(!id.equals(getPackageName()) && (name+" "+id).toLowerCase(Locale.ROOT).matches(".*(screw|스크류|나사).*")){
                ids.add(id); names.add(name+" · "+id);
            }
        }
        if(ids.isEmpty()) label("게임을 찾지 못했습니다. Screw Out 3D 설치 후 다시 열어 주세요.");
        Spinner game=new Spinner(this);
        game.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,names));
        page.addView(game);
        game.setSelection(Math.max(0,ids.indexOf(prefs.getString("game",""))));
        label("세로 화면 상단에서 잰 높이 비율(%)을 입력하세요.");
        EditText box=field("보관함 두 줄의 중간","box",14);
        EditText slot=field("임시 슬롯 중심","slot",22);
        EditText end=field("구조물 하단","end",82);
        CheckBox touch=new CheckBox(this);
        touch.setText("자동 터치 허용 (해제 시 관찰만)");
        page.addView(touch);
        CheckBox debug=new CheckBox(this);
        debug.setText("디버그 · 인식 색상과 점수 표시 (?는 터치 제외)");
        page.addView(debug);
        CheckBox collect=new CheckBox(this);
        collect.setText("학습 기록 · 게임 화면과 조작 진단 저장");
        page.addView(collect);
        button("학습 데이터 ZIP 내보내기").setOnClickListener(v->{
            if(Pilot.live!=null && Pilot.live.active)Pilot.live.pause("내보내기");
            Intent export=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/zip").putExtra(Intent.EXTRA_TITLE,"ScrewAuto-training.zip");
            startActivityForResult(export,301);
        });
        button("기기 학습 기록 삭제").setOnClickListener(v->new AlertDialog.Builder(this)
            .setMessage("이 기기에 저장된 학습 화면과 진단 기록을 삭제할까요?")
            .setNegativeButton("취소",null)
            .setPositiveButton("삭제",(dialog,which)->{
                if(Pilot.live!=null && Pilot.live.active)Pilot.live.pause("기록 삭제");
                new Thread(()->{
                    try{Recording.clear(new java.io.File(getFilesDir(),"training"));}
                    catch(java.io.IOException ex){runOnUiThread(()->label("일부 기록을 삭제하지 못했습니다."));}
                }).start();
            }).show());
        button("1   접근성 설정 열기").setOnClickListener(v->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        button("2   동의하고 게임 열기").setOnClickListener(v->{
            try{
                int a=Integer.parseInt(box.getText().toString()), b=Integer.parseInt(slot.getText().toString()), c=Integer.parseInt(end.getText().toString());
                if(a<6 || b<a+4 || c<b+12 || c>83 || ids.isEmpty()) throw new IllegalArgumentException();
                String id=ids.get(game.getSelectedItemPosition());
                Intent launch=getPackageManager().getLaunchIntentForPackage(id);
                if(launch==null) throw new IllegalArgumentException();
                if(Pilot.live==null){label("접근성에서 Screw Auto를 활성화하세요.");return;}
                prefs.edit().putString("game",id).putInt("box",a).putInt("slot",b).putInt("end",c).apply();
                Pilot.live.arm(id,a,b,c,touch.isChecked(),debug.isChecked(),collect.isChecked());
                startActivity(launch);
            }catch(IllegalArgumentException ex){label("게임 선택과 높이 범위(6~83%)를 확인하세요.");}
        });
        label("3   플레이 화면에서 하단 시작을 누르세요. 위험 문구나 반복 실패 감지 시 일시정지합니다.");
    }
    protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request!=301 || result!=RESULT_OK || data==null || data.getData()==null)return;
        new Thread(()->{
            try(java.io.OutputStream out=getContentResolver().openOutputStream(data.getData())){
                if(out==null)throw new java.io.IOException("destination");
                Recording.export(new java.io.File(getFilesDir(),"training"),out);
                runOnUiThread(()->label("학습 ZIP을 저장했습니다."));
            }catch(java.io.IOException ex){runOnUiThread(()->label("ZIP을 저장하지 못했습니다."));}
        }).start();
    }
}

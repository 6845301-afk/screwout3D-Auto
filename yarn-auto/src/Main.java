package auto.yarn;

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
        label("Yarn Auto 0.1.1 · 실험판");
        label("Yarn Loop 화면을 읽어 안전한 실 제거를 시도합니다. 자동 조작은 실기기 미검증입니다. 학습 기록은 선택한 경우에만 이 기기에 저장됩니다.");
        List<String> names=new ArrayList<>(), ids=new ArrayList<>();
        for(ResolveInfo r:getPackageManager().queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0)){
            String name=r.loadLabel(getPackageManager()).toString(), id=r.activityInfo.packageName;
            if(!id.equals(getPackageName()) && (name+" "+id).toLowerCase(Locale.ROOT).matches(".*(yarn[ ._-]*loop|얀[ ]*루프).*")){
                ids.add(id); names.add(name+" · "+id);
            }
        }
        if(ids.isEmpty()) label("게임을 찾지 못했습니다. Yarn Loop: Knit Puzzle 설치 후 다시 열어 주세요.");
        Spinner game=new Spinner(this);
        game.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,names));
        page.addView(game);
        game.setSelection(Math.max(0,ids.indexOf(prefs.getString("game",""))));
        CheckBox touch=new CheckBox(this);
        touch.setText("실패 자동 선택 허용 (실험 기능)");
        page.addView(touch);
        CheckBox collect=new CheckBox(this);
        collect.setText("학습 기록 · 게임 화면과 조작 진단 저장");
        page.addView(collect);
        CheckBox debug=new CheckBox(this);
        debug.setText("디버그 · 판독 항목과 다음 조작 표시");
        page.addView(debug);
        TextView usage=new TextView(this);
        page.addView(usage);
        updateUsage(usage);
        button("학습 데이터 ZIP 내보내기").setOnClickListener(v->{
            if(Pilot.live!=null)Pilot.live.pause("내보내기");
            Intent export=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/zip").putExtra(Intent.EXTRA_TITLE,"YarnAuto-training.zip");
            startActivityForResult(export,301);
        });
        button("기기 학습 기록 삭제").setOnClickListener(v->new AlertDialog.Builder(this)
            .setMessage("이 기기에 저장된 학습 화면과 진단 기록을 삭제할까요?")
            .setNegativeButton("취소",null)
            .setPositiveButton("삭제",(dialog,which)->{
                if(Pilot.live!=null)Pilot.live.pause("기록 삭제");
                new Thread(()->{
                    try{Recording.clear(new java.io.File(getFilesDir(),"training"));runOnUiThread(()->updateUsage(usage));}
                    catch(java.io.IOException ex){runOnUiThread(()->label("일부 기록을 삭제하지 못했습니다."));}
                }).start();
            }).show());
        button("1   접근성 설정 열기").setOnClickListener(v->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        button("2   동의하고 게임 열기").setOnClickListener(v->{
            try{
                if(ids.isEmpty()) throw new IllegalArgumentException();
                String id=ids.get(game.getSelectedItemPosition());
                Intent launch=getPackageManager().getLaunchIntentForPackage(id);
                if(launch==null) throw new IllegalArgumentException();
                if(Pilot.live==null){label("접근성에서 Yarn Auto를 활성화하세요.");return;}
                prefs.edit().putString("game",id).apply();
                Pilot.live.arm(id,touch.isChecked(),collect.isChecked(),debug.isChecked());
                startActivity(launch);
            }catch(IllegalArgumentException ex){label("설치된 Yarn Loop를 선택하세요.");}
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
    private void updateUsage(TextView usage){
        new Thread(()->{
            long size=Recording.size(new java.io.File(getFilesDir(),"training"));
            runOnUiThread(()->usage.setText(String.format(Locale.ROOT,"학습 기록 %.1f / %d MiB",
                size/1048576.0,Recording.limit()/1048576)));
        }).start();
    }
}

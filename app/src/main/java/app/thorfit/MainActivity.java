package app.thorfit;

import android.app.*;
import android.os.*;
import android.content.*;
import android.content.pm.*;
import android.content.res.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.text.*;
import android.util.TypedValue;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import java.util.*;
import java.text.Collator;
import java.util.concurrent.*;
import rikka.shizuku.Shizuku;

/** All privileged work is opt-in, performed off the UI thread, and verified by readback. */
public final class MainActivity extends Activity implements ServiceConnection {
    static final String MANAGER="moe.shizuku.privileged.api";
    static final int BG=0xff0d141d, SURFACE=0xff162332, OUTLINE=0xff304152,
            FG=0xfff2f6fb, FAINT=0xffa6b9cb, GREEN=0xff67e1c8, DARK=0xff092b29,
            GOLD=0xffffc778, MUTED=0xff1c303d;
    final Handler ui=new Handler(Looper.getMainLooper());
    final ExecutorService worker=Executors.newSingleThreadExecutor();
    Shizuku.UserServiceArgs binding;
    IBinder remote;
    volatile boolean closed, cancel;
    boolean linking,loading,busy,started;
    String problem="";
    Compat.Snapshot snapshot;
    final ArrayList<Item> all=new ArrayList<>(), shown=new ArrayList<>();
    final Set<String> chosen=new LinkedHashSet<>();
    int tab;
    final TextView[] tabs=new TextView[3];
    LinearLayout root,foot;
    TextView connection,helper,refresh,apply,restore,clear,empty,selected,stop,clearQuery;
    EditText query;
    GridView list;
    final Cards adapter=new Cards();
    final Shizuku.OnBinderReceivedListener received=()->ui.post(()->connect(false));
    final Shizuku.OnBinderDeadListener died=()->ui.post(()->lost("Shizuku 已断开，点此重新连接"));
    final Shizuku.OnRequestPermissionResultListener auth=(code,res)->ui.post(()->{
        if(closed)return;
        if(res==PackageManager.PERMISSION_GRANTED)connect(false);
        else lost("请在 Shizuku 的「授权应用」中允许索尔全屏助手");
    });
    static final class Item{
        final String pkg,name;
        final ApplicationInfo info;
        Drawable icon;
        Item(ApplicationInfo info,String name){this.info=info;this.pkg=info.packageName;this.name=name;}
    }
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    int width(){return getResources().getConfiguration().screenWidthDp;}
    LinearLayout box(boolean row){
        LinearLayout l=new LinearLayout(this);
        l.setOrientation(row?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        l.setGravity(row?Gravity.CENTER_VERTICAL:Gravity.START); return l;
    }
    void add(LinearLayout b,View v,int w,int h,int gap){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(w<=0?w:dp(w),h<=0?h:dp(h));
        if(w==0||h==0)lp.weight=1;
        if(b.getOrientation()==LinearLayout.HORIZONTAL)lp.leftMargin=dp(gap);else lp.topMargin=dp(gap);
        b.addView(v,lp);
    }
    GradientDrawable shape(int fill,int stroke,int round){
        GradientDrawable g=new GradientDrawable();g.setColor(fill);g.setCornerRadius(dp(round));
        if(stroke!=0)g.setStroke(dp(1),stroke);return g;
    }
    StateListDrawable style(int fill,int stroke,int radius){
        StateListDrawable s=new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_pressed},shape(fill==GREEN?0xff9af5df:0xff325065,GREEN,radius));
        s.addState(new int[]{android.R.attr.state_focused},shape(fill,0xfff3d18f,radius));
        s.addState(new int[]{},shape(fill,stroke,radius));return s;
    }
    TextView label(String text,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(text);t.setTextColor(color);
        t.setTextSize(TypedValue.COMPLEX_UNIT_DIP,size);
        t.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));
        t.setSingleLine(true);t.setEllipsize(TextUtils.TruncateAt.END);
        t.setGravity(Gravity.CENTER_VERTICAL); t.setIncludeFontPadding(false);return t;
    }
    TextView button(String title,int size,View.OnClickListener click){
        TextView t=label(title,size,FG,true);t.setGravity(Gravity.CENTER);
        t.setFocusable(true);t.setOnClickListener(click);t.setBackground(style(SURFACE,OUTLINE,10));
        t.setPadding(dp(5),0,dp(5),0);return t;
    }
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        binding=new Shizuku.UserServiceArgs(new ComponentName(this,Bridge.class))
                .processNameSuffix("orientation").daemon(false).version(1).debuggable(false);
        layout();
        if(b!=null){
            ArrayList<String> saved=b.getStringArrayList("chosen");
            if(saved!=null)chosen.addAll(saved);
            tab=b.getInt("tab",0); query.setText(b.getString("q",""));
        }
        Shizuku.addBinderReceivedListenerSticky(received);
        Shizuku.addBinderDeadListener(died);
        Shizuku.addRequestPermissionResultListener(auth);
        started=true;reload();
    }
    @Override protected void onSaveInstanceState(Bundle s){
        super.onSaveInstanceState(s);s.putInt("tab",tab);s.putString("q",query.getText().toString());
        s.putStringArrayList("chosen",new ArrayList<>(chosen));
    }
    @Override protected void onResume(){
        super.onResume();
        if(started&&!busy&&!closed){
            if(!hasService())connect(false);
            else if(!loading)reload();
        }
    }
    @Override public void onConfigurationChanged(Configuration c){
        super.onConfigurationChanged(c);
        columns(); adapter.notifyDataSetChanged(); repaint();
    }
    @Override protected void onDestroy(){
        closed=true;cancel=true;
        Shizuku.removeBinderReceivedListener(received);
        Shizuku.removeBinderDeadListener(died);
        Shizuku.removeRequestPermissionResultListener(auth);
        worker.execute(()->{try{Shizuku.unbindUserService(binding,this,true);}catch(Exception ignored){}});
        worker.shutdown();super.onDestroy();
    }
    void layout(){
        root=box(false);root.setBackgroundColor(BG);
        root.setFocusableInTouchMode(true);root.setFocusable(true);
        setContentView(root);
        LinearLayout bar=box(true);bar.setPadding(dp(14),0,dp(12),0); add(root,bar,-1,52,0);
        ImageView mark=new ImageView(this);mark.setImageResource(R.drawable.mark); add(bar,mark,31,31,0);
        add(bar,label("索尔全屏助手",18,FG,true),0,-1,9);
        connection=button("连接 Shizuku",13,v->connect(true));add(bar,connection,-2,34,4);
        refresh=button("刷新",13,v->{if(hasService())reload();else connect(true);});add(bar,refresh,48,34,6);
        add(bar,button("帮助",13,v->help()),48,34,6);
        helper=button("",12,v->{if(problem.length()>0)dialog("连接提示",problem);else help();});
        helper.setGravity(Gravity.CENTER_VERTICAL); helper.setPadding(dp(13),0,dp(13),0);
        helper.setBackground(style(0xff12202b,0,0));add(root,helper,-1,29,0);
        LinearLayout tools=box(true);tools.setPadding(dp(12),0,dp(12),0);add(root,tools,-1,52,0);
        LinearLayout field=box(true);field.setBackground(shape(SURFACE,OUTLINE,10));
        add(tools,field,0,36,0);
        query=new EditText(this);query.setHint("搜索应用或包名");query.setHintTextColor(FAINT);
        query.setTextColor(FG);query.setTextSize(TypedValue.COMPLEX_UNIT_DIP,14);query.setSingleLine();
        query.setBackground(null);query.setPadding(dp(11),0,0,0);query.setImeOptions(EditorInfo.IME_ACTION_SEARCH|EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        query.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        add(field,query,0,-1,0);
        clearQuery=button("×",19,v->query.setText(""));clearQuery.setBackground(style(0,0,8));
        clearQuery.setContentDescription("清除搜索");clearQuery.setVisibility(View.GONE);add(field,clearQuery,32,-1,0);
        for(int i=0;i<3;i++){
            final int n=i;
            tabs[i]=button("",13,v->{tab=n;hideKeyboard();filter(true);});add(tools,tabs[i],-2,36,5);
            tabs[i].setPadding(dp(8),0,dp(8),0);
        }
        FrameLayout body=new FrameLayout(this);add(root,body,-1,0,0);
        list=new GridView(this); list.setPadding(dp(12),0,dp(12),dp(8));list.setClipToPadding(false);
        list.setHorizontalSpacing(dp(8));list.setVerticalSpacing(dp(7));columns();
        list.setDrawSelectorOnTop(true);list.setSelector(new ColorDrawable(Color.TRANSPARENT));
        list.setAdapter(adapter);
        list.setOnItemClickListener((p,v,pos,id)->toggle(pos));
        list.setOnItemLongClickListener((p,v,pos,id)->{details(shown.get(pos));return true;});
        list.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?> a,View v,int p,long id){paintFocus();}
            public void onNothingSelected(AdapterView<?> a){paintFocus();}
        });
        list.setOnFocusChangeListener((v,f)->paintFocus());
        body.addView(list);
        empty=label("",14,FAINT,false);empty.setSingleLine(false);empty.setGravity(Gravity.CENTER);body.addView(empty);
        list.setEmptyView(empty);
        foot=box(true);foot.setPadding(dp(14),dp(7),dp(12),dp(7));foot.setBackgroundColor(0xff121d29);
        add(root,foot,-1,57,0);
        selected=label("",14,FG,true);add(foot,selected,0,-1,0);
        clear=button("清空",13,v->{chosen.clear();filter(false);});clear.setTextColor(FAINT);add(foot,clear,48,39,3);
        restore=button("恢复默认",14,v->confirm(false));add(foot,restore,91,41,8);
        apply=button("应用全屏",15,v->confirm(true));apply.setTextColor(DARK);apply.setBackground(style(GREEN,0,10));add(foot,apply,104,41,7);
        stop=button("处理完当前项后停止",14,v->{cancel=true;stop.setText("正在停止…");});stop.setVisibility(View.GONE);add(foot,stop,165,40,5);
        query.setOnEditorActionListener((v,i,k)->{hideKeyboard();list.requestFocus();return true;});
        query.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence c,int a,int b,int d){}
            public void onTextChanged(CharSequence c,int a,int b,int d){}
            public void afterTextChanged(Editable e){
                clearQuery.setVisibility(e.length()>0?View.VISIBLE:View.GONE);
                filter(true);
            }
        });
        root.requestFocus();
    }
    void columns(){list.setNumColumns(width()>=670?2:1);}
    void hideKeyboard(){
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(query.getWindowToken(),0);
        query.clearFocus();
    }
    void toggle(int pos){
        if(busy||pos<0||pos>=shown.size())return;
        String pkg=shown.get(pos).pkg;
        if(!chosen.add(pkg))chosen.remove(pkg);
        hideKeyboard();filter(false);
    }
    void paintFocus(){
        for(int i=0;i<list.getChildCount();i++){
            View child=list.getChildAt(i);
            if(child instanceof Card)((Card)child).decorate(list.hasFocus()&&list.getSelectedItemPosition()==i+list.getFirstVisiblePosition());
        }
    }
    class Card extends LinearLayout{
        ImageView icon;TextView name,pkg,state,check;boolean checked;
        Card(){
            super(MainActivity.this);setGravity(Gravity.CENTER_VERTICAL);setPadding(dp(10),0,dp(11),0);
            setLayoutParams(new AbsListView.LayoutParams(-1,dp(60)));
            icon=new ImageView(MainActivity.this);add(this,icon,36,36,0);
            LinearLayout titles=box(false);titles.setGravity(Gravity.CENTER_VERTICAL);add(this,titles,0,-1,10);
            name=label("",15,FG,true);pkg=label("",11,FAINT,false);pkg.setEllipsize(TextUtils.TruncateAt.MIDDLE);
            add(titles,name,-1,22,0);add(titles,pkg,-1,17,1);
            state=label("",12,FAINT,false);state.setGravity(Gravity.CENTER);add(this,state,-2,24,5);
            check=label("✓",15,DARK,true);check.setGravity(Gravity.CENTER);add(this,check,22,22,10);
        }
        void decorate(boolean focus){
            setBackground(shape(checked?0xff153931:SURFACE,focus?GOLD:checked?GREEN:0,11));
        }
        void bind(Item item,int pos){
            checked=chosen.contains(item.pkg);
            name.setText(item.name);pkg.setText(item.pkg);
            if(item.icon==null)try{item.icon=item.info.loadIcon(getPackageManager());}catch(Exception ignored){}
            icon.setImageDrawable(item.icon);
            int f=flags(item);state.setText(desc(f));state.setTextColor(f==Compat.BOTH?GREEN:f>0?GOLD:FAINT);
            check.setText(checked?"✓":""); check.setBackground(shape(checked?GREEN:0,checked?0:0xff637d91,6));
            decorate(list.hasFocus()&&list.getSelectedItemPosition()==pos);
            setContentDescription(item.name+"，"+desc(f)+(checked?"，已选中":"，未选中"));
        }
    }
    int flags(Item x){return snapshot==null?-1:snapshot.state(x.pkg);}
    String desc(int f){return f<0?"未读取":f==Compat.BOTH?"已适配":f==0?"默认":"自定义";}
    class Cards extends BaseAdapter {
        public int getCount(){return shown.size();}
        public Item getItem(int i){return shown.get(i);}
        public long getItemId(int i){return i;}
        public View getView(int i,View v,ViewGroup p){
            Card c=v instanceof Card?(Card)v:new Card();c.bind(getItem(i),i);return c;
        }
    }
    boolean hasService(){return remote!=null&&remote.isBinderAlive();}
    void toggleButton(TextView v,boolean on){v.setEnabled(on);v.setAlpha(on?1f:0.46f);}
    void repaint(){
        boolean ready=hasService()&&snapshot!=null;
        connection.setText(linking?"连接中…":hasService()?(snapshot!=null?"●  Shizuku 已连接":"重新读取"):"连接 Shizuku");
        connection.setTextColor(ready?GREEN:GOLD);
        toggleButton(connection,!busy&&!linking);toggleButton(refresh,!busy&&!linking&&!loading);
        String notice=problem.length()>0?problem:!ready?
            (linking||loading?"正在读取应用与系统配置…":"先连接 Shizuku，可查看并修改适配状态"):
            "请开启索尔「强制横屏」   ·   上下屏同时生效";
        helper.setText(notice);helper.setTextColor(problem.length()>0?GOLD:FAINT);
        if(!busy){
            int hidden=chosen.size();
            for(Item x:shown)if(chosen.contains(x.pkg))hidden--;
            selected.setText("已选 "+chosen.size()+(hidden>0?"  ·  隐藏 "+hidden:""));
        }
        for(View v:new View[]{apply,restore,clear})v.setVisibility(busy?View.GONE:View.VISIBLE);
        stop.setVisibility(busy?View.VISIBLE:View.GONE);
        toggleButton(clear,!chosen.isEmpty());
        toggleButton(restore,ready&&!loading&&!chosen.isEmpty());
        toggleButton(apply,ready&&!loading&&!chosen.isEmpty());
        list.setEnabled(!busy);
    }
    void filter(boolean reset){
        String q=query.getText().toString().toLowerCase(Locale.ROOT).trim();
        int count=0;shown.clear();
        for(Item x:all){
            boolean enabled=flags(x)==Compat.BOTH;
            if(enabled)count++;
            if(tab==1&&!enabled || tab==2&&!chosen.contains(x.pkg))continue;
            if(q.isEmpty()||x.name.toLowerCase(Locale.ROOT).contains(q)||x.pkg.toLowerCase(Locale.ROOT).contains(q))
                shown.add(x);
        }
        String[] names={"全部 "+all.size(),"已适配 "+(snapshot==null?"–":count),"已选 "+chosen.size()};
        for(int i=0;i<3;i++){
            tabs[i].setText(names[i]);tabs[i].setTextColor(tab==i?GREEN:FAINT);
            tabs[i].setBackground(style(tab==i?0xff173b37:BG,tab==i?0xff37796c:0,9));
        }
        empty.setText(loading?"正在读取…":tab==1&&snapshot==null?"请先连接 Shizuku":!q.isEmpty()?"没有匹配的应用":
            tab==1?"还没有已适配的应用":tab==2?"在「全部」中勾选要处理的应用":"没有找到可启动的第三方应用");
        adapter.notifyDataSetChanged(); if(reset) list.setSelection(0); repaint();
    }
    void lost(String message){
        if(closed)return;
        remote=null;linking=false;snapshot=null;problem=message;filter(false);
    }
    @Override public void onServiceDisconnected(ComponentName name){lost("服务已退出，点右上角重新连接");}
    @Override public void onServiceConnected(ComponentName name,IBinder service){
        if(closed)return;
        remote=service;linking=false;problem="";reload();
    }
    void connect(boolean manual){
        if(closed||linking||busy)return;
        try{
            if(!Shizuku.pingBinder()){
                if(manual)showSetup();
                return;
            }
            if(Shizuku.checkSelfPermission()!=PackageManager.PERMISSION_GRANTED){
                if(manual){
                    if(Shizuku.shouldShowRequestPermissionRationale())showSetup();
                    else Shizuku.requestPermission(10);
                }
                return;
            }
            if(hasService()){if(manual)reload();return;}
            linking=true;problem="";repaint();
            Shizuku.bindUserService(binding,this);
            ui.postDelayed(()->{if(linking&&!closed)lost("连接超时，请确认 Shizuku 正在运行后重试");},32000);
        }catch(Exception ex){lost("连接失败 · "+message(ex));}
    }
    void showSetup(){
        Intent intent=getPackageManager().getLaunchIntentForPackage(MANAGER);
        AlertDialog.Builder b=new AlertDialog.Builder(this).setTitle("连接 Shizuku")
            .setMessage("需要已启动的 Shizuku 才能读取和修改横屏设置。请在「授权应用」中允许索尔全屏助手，然后返回并点连接。"
              +(intent==null?"\n\n没有找到 Shizuku，请从官方渠道安装。":""))
            .setNegativeButton("返回",null);
        if(intent!=null)b.setPositiveButton("打开 Shizuku",(d,i)->{try{startActivity(intent);}catch(Exception e){dialog("无法打开",message(e));}});
        b.show();
    }
    static String message(Exception ex){return ex.getMessage()!=null?ex.getMessage():ex.getClass().getSimpleName();}
    void reload(){
        if(closed||busy)return;
        if(loading){pending=true;return;}
        loading=true;problem="";repaint();
        IBinder b=remote;
        worker.execute(()->{
            ArrayList<Item> fresh=new ArrayList<>();
            String why="";Compat.Snapshot read=null;
            try{
                PackageManager pm=getPackageManager();
                Set<String> seen=new HashSet<>();
                Intent launcher=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
                for(ResolveInfo r:pm.queryIntentActivities(launcher,0)){
                    if(r.activityInfo==null)continue;
                    ApplicationInfo info=r.activityInfo.applicationInfo;String p=info.packageName;
                    if((info.flags&ApplicationInfo.FLAG_SYSTEM)!=0 || !info.enabled||!Compat.valid(p)||!seen.add(p))continue;
                    fresh.add(new Item(info,pm.getApplicationLabel(info).toString()));
                }
                Collator collator=Collator.getInstance(Locale.SIMPLIFIED_CHINESE);
                fresh.sort((a,z)->collator.compare(a.name,z.name));
                if(b!=null)read=Bridge.status(b);
            }catch(Exception e){why=message(e);}
            String error=why;Compat.Snapshot data=read;
            ui.post(()->{
                if(closed)return;
                loading=false;
                all.clear();all.addAll(fresh);
                HashSet<String> present=new HashSet<>();
                for(Item x:all)present.add(x.pkg);
                chosen.retainAll(present);
                if(b==remote){snapshot=data;problem=error;}
                filter(false);
                if(pending){pending=false;reload();}
            });
        });
    }
    boolean pending;
    void dialog(String title,String msg){
        if(!closed&&!isFinishing())new AlertDialog.Builder(this).setTitle(title).setMessage(msg).setPositiveButton("知道了",null).show();
    }
    void details(Item x){
        int f=flags(x);
        String[] bit={"跟随系统","已开启","已关闭"};
        dialog(x.name,x.pkg+"\n\n"+(f<0?"尚未读取。请先连接 Shizuku。":
            "允许覆盖方向   "+bit[f&3]+"\n反向横屏          "+bit[f>>2])+
            "\n\n状态来自系统的兼容性设置。实际显示效果取决于应用。");
    }
    void help(){
        dialog("索尔全屏助手  1.0","1   开启索尔自带的「强制横屏」，否则上屏可能倒置。\n\n2   启动 Shizuku，点右上角连接并授权。只列出可启动的第三方应用。\n\n3   勾选有左右黑边的应用，点「应用全屏」。先试一个。长按应用可查看两项状态。\n\n"
         +"「已适配」表示两个开关都已开启，不保证所有软件铺满。此设置按应用生效，影响上下屏。应用自带的黑边、视频比例不在调整范围内。\n\n"
         +"系统会关闭变更的应用。手柄方向键移动，A 键选择。卸载本工具前如需撤销，请选中对应应用，点「恢复默认」。\n\n"
         +"工具仅使用 265464455 和 266124927。不会改动全局分辨率、DPI 或黑边比例。无需常驻，无联网权限。");
    }
    void confirm(boolean on){
        if(busy||loading||!hasService()||snapshot==null)return;
        hideKeyboard();
        ArrayList<Item> jobs=new ArrayList<>();
        StringBuilder names=new StringBuilder();
        for(Item x:all)if(chosen.contains(x.pkg)){
            jobs.add(x);names.append("\n").append(x.name).append("   ·   ").append(desc(flags(x))).append("\n").append(x.pkg).append("\n");
        }
        if(jobs.isEmpty())return;
        String body=on?"将开启方向覆盖和反向横屏。请保持索尔的「强制横屏」开启，避免上屏倒置。":
                "清除这两个开关的覆盖，恢复系统默认。之前通过 ADB 设置的同名覆盖也会清除。";
        new AlertDialog.Builder(this).setTitle((on?"应用全屏":"恢复默认")+"  ·  "+jobs.size()+" 个应用")
          .setMessage(body+"\n\n上下屏同时生效。变更会关闭对应应用，请先保存进度。以下包含筛选后隐藏的选中项。\n"+names)
          .setNegativeButton("取消",null).setPositiveButton(on?"确认应用":"确认恢复",(d,i)->runJobs(jobs,on)).show();
    }
    void runJobs(ArrayList<Item> jobs,boolean on){
        if(closed||busy||!hasService()||snapshot==null)return;
        busy=true;cancel=false;stop.setText("处理完当前项后停止");repaint();IBinder b=remote;
        worker.execute(()->{
            int n=0,changed=0,skipped=0,fail=0;StringBuilder errors=new StringBuilder();
            ArrayList<String> done=new ArrayList<>();
            for(Item x:jobs){
                if(cancel||closed||!b.isBinderAlive())break;
                String progress=(++n)+" / "+jobs.size()+"    "+x.name;
                ui.post(()->{if(!closed)selected.setText(progress);});
                try{
                    if(Bridge.update(b,x.pkg,on))changed++;else skipped++;
                    done.add(x.pkg);
                }catch(Exception ex){fail++;errors.append("\n\n").append(x.name).append("\n").append(message(ex));}
            }
            String summary="已变更 "+changed+"   已符合 "+skipped+"   失败 "+fail+(n<jobs.size()?"   未处理 "+(jobs.size()-n):"")+
                (changed>0?"\n\n请重新打开变更的应用查看效果。":"")+errors;
            ui.post(()->{
                if(closed)return;
                busy=false;chosen.removeAll(done);snapshot=null;
                if(tab==2&&chosen.isEmpty())tab=0;
                filter(false);reload();dialog(on?"全屏设置结果":"恢复结果",summary);
            });
        });
    }
    @Override public boolean onKeyDown(int code,KeyEvent e){
        if(code==KeyEvent.KEYCODE_BUTTON_A&&e.getRepeatCount()==0){
            if(list.hasFocus()){toggle(list.getSelectedItemPosition());return true;}
            View v=getCurrentFocus();if(v!=null&&v.isClickable()){v.performClick();return true;}
        }
        return super.onKeyDown(code,e);
    }
}

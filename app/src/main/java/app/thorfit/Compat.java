package app.thorfit;

import java.io.*;
import java.util.*;
import java.util.regex.*;

/** Only the two orientation overrides. An absent entry and explicit false differ. */
final class Compat {
    static final String ANY="265464455", REVERSE="266124927";
    static final int NONE=0, YES=1, NO=2;
    static final int BOTH=YES|(YES<<2);
    private static final Pattern PKG=Pattern.compile("[A-Za-z][A-Za-z0-9_]*(?:[.][A-Za-z][A-Za-z0-9_]*)+");
    static boolean valid(String p){
        return p!=null && p.length()<240 && PKG.matcher(p).matches() &&
            !p.equals("app.thorfit") && !p.equals("moe.shizuku.privileged.api");
    }

    static final class Snapshot {
        final Map<String,Integer> flags=new HashMap<>();
        int state(String p){ return flags.getOrDefault(p,NONE); }
    }
    static Snapshot read(String dump) throws IOException {
        Snapshot s=new Snapshot();
        parse(dump,ANY,0,s);
        parse(dump,REVERSE,2,s);
        return s;
    }
    private static void parse(String dump,String id,int shift,Snapshot s) throws IOException {
        Matcher m=Pattern.compile("(?m)^\\s*ChangeId\\(\\s*"+id+"\\s*[;)]([^\\r\\n]*)").matcher(dump);
        if(!m.find()) throw new IOException("系统没有返回兼容项 "+id+"，已停止写入");
        String line=m.group(1);
        Matcher data=Pattern.compile("(?:^|[; ]+)(?:packageOverrides|overrides)\\s*=\\s*\\{([^}]*)\\}").matcher(line);
        if(!data.find()){
            if(line.toLowerCase(Locale.ROOT).contains("overrides="))
                throw new IOException("无法识别 "+id+" 的覆盖格式");
            return;
        }
        for(String pair:data.group(1).split(",")){
            String val=pair.trim();
            if(val.isEmpty()) continue;
            String[] kv=val.split("=",2);
            if(kv.length!=2 || !kv[1].trim().matches("true|false"))
                throw new IOException("无法识别 "+id+" 的应用状态");
            String p=kv[0].trim();
            int bit=Boolean.parseBoolean(kv[1].trim())?YES:NO;
            s.flags.put(p,s.state(p)|(bit<<shift));
        }
    }
    interface Device {
        Snapshot snapshot() throws Exception;
        void change(String op,String id,String pkg) throws Exception;
    }
    private static String op(int x){return x==NONE?"reset":x==YES?"enable":"disable";}
    // Re-read before and after every package. Never undo an unrelated override.
    static String set(Device d,String p,boolean apply) throws Exception {
        if(!valid(p)) throw new IOException("不支持的包名");
        int before=d.snapshot().state(p), target=apply?BOTH:NONE;
        if(before==target) return "skip";
        int[] shifts=apply?new int[]{0,2}:new int[]{2,0};
        try{
            for(int k:shifts){
                if(((before>>k)&3)!=((target>>k)&3))
                    d.change(op((target>>k)&3),k==0?ANY:REVERSE,p);
            }
            if(d.snapshot().state(p)!=target) throw new IOException("系统回读与预期不符");
            return "ok";
        }catch(Exception failure){
            String status="已恢复操作前的状态";
            try{
                int now=d.snapshot().state(p);
                for(int i=shifts.length-1;i>=0;i--){
                    int k=shifts[i];
                    if(((before>>k)&3)!=((now>>k)&3))
                        d.change(op((before>>k)&3),k==0?ANY:REVERSE,p);
                }
                if(d.snapshot().state(p)!=before) throw new IOException();
            }catch(Exception ignored){status="未能确认回退，请刷新检查";}
            throw new IOException(failure.getMessage()+" · "+status);
        }
    }
}

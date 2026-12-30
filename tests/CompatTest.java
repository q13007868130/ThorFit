package app.thorfit;

import java.io.IOException;
import java.util.*;
public final class CompatTest {
    static final String QQ="com.tencent.mobileqq", OTHER="app.example.a";
    static final String A=Compat.ANY, B=Compat.REVERSE;
    static int checks;
    static void check(boolean ok) {
        if(!ok)throw new AssertionError("Test #"+(checks+1));
        checks++;
    }
    interface Action {void go() throws Exception;}
    static void reject(Action action)throws Exception{
        try{action.go();}catch(IOException expected){checks++;return;}
        throw new AssertionError("Expected rejection #"+(checks+1));
    }
    static String dump(String a,String b){
        return "some unrelated lines\nChangeId("+A+"; name=OVERRIDE_ANY_ORIENTATION; disabled"+a+"; overridable)\r\n"+
           "  ChangeId("+B+"; name=OVERRIDE_LANDSCAPE_ORIENTATION_TO_REVERSE_LANDSCAPE; disabled"+b+"; overridable)\n";
    }
    static final class Device implements Compat.Device{
        final Compat.Snapshot s=new Compat.Snapshot();
        final List<String> log=new ArrayList<>();
        int fail=0;
        boolean ignore=false;
        Device(int init){s.flags.put(QQ,init);s.flags.put(OTHER,5);}
        public Compat.Snapshot snapshot(){return s;}
        public void change(String op,String id,String pkg)throws IOException{
            if(!pkg.equals(QQ)||!id.equals(A)&&!id.equals(B))throw new AssertionError();
            log.add(op+id);
            if(log.size()==fail)throw new IOException("mock error");
            int k=id.equals(A)?0:2;
            int val=op.equals("reset")?0:op.equals("disable")?2:op.equals("enable")?1:-1;
            if(val<0)throw new AssertionError();
            if(!ignore)s.flags.put(pkg,(s.state(pkg)&~(3<<k))|(val<<k));
        }
    }
    public static void main(String[] args)throws Exception{
        String on="; packageOverrides={"+QQ+"=true, "+OTHER+"=false}; rawOverrides={"+QQ+"=true, "+OTHER+"=false}";
        check(Compat.read(dump("","")).state(QQ)==0);
        check(Compat.read(dump(on,on)).state(QQ)==5);
        check(Compat.read(dump(on,on)).state(OTHER)==10);
        check(Compat.read(dump(on,"")).state(QQ)==1);
        check(Compat.read(dump("",on)).state(QQ)==4);
        check(Compat.read(dump("",on)).state(QQ+".example")==0);
        reject(()->Compat.read(dump(on,on).replace(B,"1000")));
        reject(()->Compat.read(dump("; packageOverrides={x.y=unknown}",on)));
        reject(()->Compat.read(dump("; rawOverrides={x.y=true}",on)));
        reject(()->Compat.read("Permission denied"));
        for(String p:new String[]{"android","app.thorfit","moe.shizuku.privileged.api","bad.app; reboot","bad.app\n","--am","",null}){
            Device d=new Device(0);
            reject(()->Compat.set(d,p,true));check(d.log.isEmpty());
        }
        for(boolean apply:new boolean[]{true,false}){
            for(int before:new int[]{0,1,2,4,5,6,8,9,10}){
                int target=apply?5:0;
                Device d=new Device(before);
                String result=Compat.set(d,QQ,apply);
                check(result.equals(before==target?"skip":"ok"));
                check(d.s.state(QQ)==target && d.s.state(OTHER)==5);
                int n=d.log.size();
                if(n==2)check(d.log.get(0).endsWith(apply?A:B));
                check(Compat.set(d,QQ,apply).equals("skip")&&d.log.size()==n);
                for(int i=1;i<=n;i++){
                    Device broken=new Device(before);broken.fail=i;
                    reject(()->Compat.set(broken,QQ,apply));
                    check(broken.s.state(QQ)==before && broken.s.state(OTHER)==5);
                }
                if(before!=target){
                    Device blocked=new Device(before);blocked.ignore=true;
                    reject(()->Compat.set(blocked,QQ,apply));
                    check(blocked.s.state(QQ)==before);
                }
            }
        }
        System.out.println("PASS  "+checks+" assertions");
    }
}

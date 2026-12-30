package app.thorfit;

import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import java.util.Map;

/** Non-daemon Shizuku user service. No generic command or arbitrary change ID IPC. */
public final class Bridge extends Binder implements Compat.Device {
    private static final String TAG="app.thorfit.Orientation";
    private static final int READ=1, ENABLE=2, RESTORE=3, DESTROY=16777115;
    private final ScheduledExecutorService timer=Executors.newSingleThreadScheduledExecutor();
    public Bridge() { attachInterface(null,TAG); }

    private String run(String...args) throws Exception {
        Process p=new ProcessBuilder(args).redirectErrorStream(true).start();
        ScheduledFuture<?> timeout=timer.schedule(()->p.destroyForcibly(),28,TimeUnit.SECONDS);
        try(InputStream in=p.getInputStream();ByteArrayOutputStream buffer=new ByteArrayOutputStream()){
            byte[] chunk=new byte[8192];
            int n;
            while((n=in.read(chunk))!=-1){
                if(buffer.size()+n>6*1024*1024) throw new IOException("系统输出过大");
                buffer.write(chunk,0,n);
            }
            int code=p.waitFor();
            String s=buffer.toString("UTF-8").trim();
            if(timeout.isDone()) throw new IOException("读取系统超时");
            if(code!=0||s.startsWith("Error:")||s.contains("SecurityException")||s.startsWith("Permission Denial"))
                throw new IOException("系统拒绝操作 ("+code+") "+s.substring(0,Math.min(160,s.length())));
            return s;
        }finally{timeout.cancel(false); if(p.isAlive())p.destroyForcibly();}
    }

    public Compat.Snapshot snapshot() throws Exception {
        return Compat.read(run("/system/bin/dumpsys","-t","20","platform_compat"));
    }
    public void change(String op,String id,String pkg) throws Exception {
        if(!Compat.valid(pkg)||!(id.equals(Compat.ANY)||id.equals(Compat.REVERSE))||
                !(op.equals("enable")||op.equals("disable")||op.equals("reset"))) throw new IOException("请求无效");
        run("/system/bin/cmd","activity","compat",op,id,pkg);
    }
    @Override protected synchronized boolean onTransact(int code,Parcel data,Parcel reply,int flags) throws RemoteException {
        if(code==DESTROY){System.exit(0);return true;}
        if(code<READ || code>RESTORE) return super.onTransact(code,data,reply,flags);
        data.enforceInterface(TAG);
        if(reply==null) return false;
        try{
            if(code==READ){
                Compat.Snapshot s=snapshot();
                if(s.flags.size()>4096)throw new IOException("应用数超限");
                reply.writeString(null); reply.writeInt(s.flags.size());
                for(Map.Entry<String,Integer> e:s.flags.entrySet()){
                    reply.writeString(e.getKey()); reply.writeInt(e.getValue());
                }
            }else{
                String result=Compat.set(this,data.readString(),code==ENABLE);
                reply.writeString(null); reply.writeString(result);
            }
        }catch(Exception ex){reply.writeString(ex.getMessage()==null?ex.getClass().getSimpleName():ex.getMessage());}
        return true;
    }

    private static void call(IBinder b,int what,String pkg,Parcel result) throws Exception {
        Parcel request=Parcel.obtain();
        try{
            request.writeInterfaceToken(TAG); request.writeString(pkg);
            if(!b.transact(what,request,result,0))throw new IOException("Shizuku 服务未响应");
            String err=result.readString();
            if(err!=null)throw new IOException(err);
        }finally{request.recycle();}
    }
    static Compat.Snapshot status(IBinder b) throws Exception{
        Parcel result=Parcel.obtain();
        try{
            call(b,READ,null,result);
            Compat.Snapshot s=new Compat.Snapshot();
            int n=result.readInt();
            for(int i=0;i<n;i++)s.flags.put(result.readString(),result.readInt());
            return s;
        }finally{result.recycle();}
    }
    static boolean update(IBinder b,String pkg,boolean apply) throws Exception{
        Parcel result=Parcel.obtain();
        try{
            call(b,apply?ENABLE:RESTORE,pkg,result);
            return "ok".equals(result.readString());
        }finally{result.recycle();}
    }
}

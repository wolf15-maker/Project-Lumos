package org.projectlumos.publicedition;
import android.view.Surface;
final class Bridge {
    static { System.loadLibrary("lumosbridge"); }
    static native int start(Surface surface, String pack, String[] environment, String log, String cwd, boolean test);
    static native void surface(Surface surface);
    static native void lifecycle(int event);
    static native int status();
    static native float fps();
    static native void addDevice(int id,String name,boolean labelled);
    static native void removeDevice(int id);
    static native boolean key(int id,int key,boolean down);
    static native boolean axes(int id,int[] axes,float[] values);
    static native void touch(int action,int id,float x,float y);
    static native void stop();
}

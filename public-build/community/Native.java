// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nxnative.android;
import android.view.Surface;
/** Bindings to the pinned source-built JNI launcher, not a copied binary. */
public final class Native {
    private Native() {}
    public static void load(){System.loadLibrary("nxlaunch");}
    public static native int start(String[] args,String[] env,String log,String cwd);
    public static native void setSurface(Surface surface);
    public static native void lifecycle(int event);
    public static native boolean fps(float[] out);
    public static native int deviceAdded(int device,String name,boolean labelled);
    public static native boolean key(int device,int keyCode,boolean down);
    public static native boolean axes(int device,int[] axes,float[] values);
    public static native boolean hasSelftest();
    public static native void selftestEnv(String[] values);
    public static native int openLog(String log);
    public static native int selftest(Surface surface,int frames);
    public static native long[] hostSnapshot();
}

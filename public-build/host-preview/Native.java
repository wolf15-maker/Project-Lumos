package dev.nxnative.android;

import android.view.Surface;

/** Minimal Java binding to the pinned public upstream JNI launcher. */
public final class Native {
    private Native() {}
    public static void load() { System.loadLibrary("nxlaunch"); }
    public static native boolean hasSelftest();
    public static native void selftestEnv(String[] values);
    public static native int openLog(String path);
    public static native void setSurface(Surface surface);
    public static native int selftest(Surface surface, int frames);
    public static native long[] hostSnapshot();
}

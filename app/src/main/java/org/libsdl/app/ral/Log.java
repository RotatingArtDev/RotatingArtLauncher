package org.libsdl.app.ral;

import timber.log.Timber;

/** Keep SDL's android.util.Log call sites intact while using the launcher's log sinks. */
public final class Log {
    private Log() {}

    public static void v(String tag, String message) { Timber.tag(tag).v(message); }
    public static void d(String tag, String message) { Timber.tag(tag).d(message); }
    public static void i(String tag, String message) { Timber.tag(tag).i(message); }
    public static void w(String tag, String message) { Timber.tag(tag).w(message); }
    public static void e(String tag, String message) { Timber.tag(tag).e(message); }
    public static void e(String tag, String message, Throwable error) { Timber.tag(tag).e(error, message); }
    public static String getStackTraceString(Throwable error) {
        return android.util.Log.getStackTraceString(error);
    }
}

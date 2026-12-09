package com.silverwolf.glove;

import android.content.Context;
import android.util.Log;
import java.io.File;
import java.net.URL;
import de.robv.android.xposed.XposedHelpers;

/**
 * Keeps the controller (gamepad) input mode selected while the client starts.
 *
 * <p>The game stores the mode in a static field that is only ever written by
 * its own settings screen, so a fresh launch always falls back to the touch
 * interface. The native helper writes the verified 4.7.0 field during startup.
 */
final class ModeForce {
    static final int DIALOGUE = -300;
    static final int CURRENCY_WARS_SETTLEMENT = -310;
    static final int MUSIC_ALBUM = -320;
    static final int MAZE_MINI_GAME = -330;

    private static final String TAG = "silverwolf-glove";
    private static final String LIBRARY_NAME = "silverwolf_glove";
    private static final String LIBRARY = "lib" + LIBRARY_NAME + ".so";
    private static boolean started;
    private static boolean loaded;

    static void start(Context context) {
        if (started) return;
        try {
            if (!load(context)) return;
            int bridge = nativeSelfTest();
            Log.i(TAG, "Native hook bridge " + describeBridge(bridge));
            int result = nativeStart();
            started = result == 0;
            Log.i(TAG, "Controller mode startup hook " + (started ? "armed" : "failed: " + result));
        } catch (RuntimeException | LinkageError error) {
            Log.e(TAG, "Could not load the controller mode helper", error);
        }
    }

    /**
     * Loads through System.loadLibrary first: LSPosed then notices the library
     * listed in assets/native_init, maps it from the module APK and calls our
     * native_init() with its inline hook helpers. The two System.load fallbacks
     * keep the controller mode working if that bridge is unavailable.
     */
    private static boolean load(Context context) {
        try {
            System.loadLibrary(LIBRARY_NAME);
            loaded = true;
            Log.i(TAG, "Loaded " + LIBRARY + " through System.loadLibrary");
            return true;
        } catch (RuntimeException | LinkageError error) {
            Log.w(TAG, "System.loadLibrary(" + LIBRARY_NAME + ") failed, falling back", error);
        }
        File extracted = extracted(context);
        if (extracted != null) {
            try {
                System.load(extracted.getAbsolutePath());
                loaded = true;
                return true;
            } catch (RuntimeException | LinkageError error) {
                Log.w(TAG, "Falling back to the APK copy of " + LIBRARY, error);
            }
        }
        try {
            ClassLoader loader = ModeForce.class.getClassLoader();
            URL asset = loader.getResource("assets/xposed_init");
            String apk = asset != null && asset.toString().startsWith("jar:file:")
                    ? asset.toString().substring(9, asset.toString().indexOf("!/"))
                    : (String) XposedHelpers.getObjectField(loader, "apk");
            System.load(apk + "!/lib/arm64-v8a/" + LIBRARY);
            loaded = true;
            return true;
        } catch (RuntimeException | LinkageError error) {
            Log.e(TAG, "Could not load " + LIBRARY, error);
            return false;
        }
    }

    private static String describeBridge(int state) {
        return "state=" + state
                + ", lsposed=" + ((state & 1) != 0)
                + ", hook=" + ((state & 2) != 0)
                + ", unhook=" + ((state & 4) != 0)
                + ", hookWorks=" + ((state & 8) != 0)
                + ", unhookWorks=" + ((state & 16) != 0)
                + ", il2cppLoaded=" + ((state & 32) != 0);
    }

    /** The module APK is not visible to the game's package manager; derive the lib dir instead. */
    private static File extracted(Context context) {
        try {
            ClassLoader loader = ModeForce.class.getClassLoader();
            URL asset = loader.getResource("assets/xposed_init");
            String apk = asset != null && asset.toString().startsWith("jar:file:")
                    ? asset.toString().substring(9, asset.toString().indexOf("!/"))
                    : (String) XposedHelpers.getObjectField(loader, "apk");
            File root = new File(apk).getParentFile();
            if (root == null) return null;
            File file = new File(new File(root, "lib/arm64"), LIBRARY);
            return file.isFile() ? file : null;
        } catch (RuntimeException | LinkageError error) {
            return null;
        }
    }

    /**
     * The client UI page state: 0 in the open world, non-zero while a full
     * screen page (map, bag, character, phone menu...) is open. Negative values
     * mean the verified 4.7.0 layout is unavailable.
     */
    static int worldState() {
        if (!loaded) return -101;
        try {
            return nativeWorldState();
        } catch (LinkageError error) {
            return -102;
        }
    }

    /** Class name of the active page controller (for example SwitchAreaPage). */
    static String controllerName() {
        if (!loaded) return "";
        try {
            return nativeControllerName();
        } catch (LinkageError error) {
            return "";
        }
    }

    private static native int nativeStart();
    private static native int nativeSelfTest();
    private static native int nativeHookState();
    private static native int nativeWorldState();
    private static native String nativeControllerName();
}












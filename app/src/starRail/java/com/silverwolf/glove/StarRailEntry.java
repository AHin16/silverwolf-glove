package com.silverwolf.glove;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.InputDevice;
import android.view.InputEvent;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XSharedPreferences;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;
import java.lang.reflect.Method;

public final class StarRailEntry implements IXposedHookLoadPackage {
    private static final String GAME = StarRailClient.PACKAGE_NAME;
    private static final String VERSION = StarRailClient.SUPPORTED_VERSION;
    private static final String TAG = "silverwolf-glove";
    private static final String GAME_ACTIVITY = "com.mihoyo.combosdk.ComboSDKActivity";
    private static final String UNITY_ACTIVITY = "com.unity3d.player.UnityPlayerActivity";
    private static final String UNITY_PLAYER = "com.unity3d.player.UnityPlayer";

    private PointerInput input;

    @Override public void handleLoadPackage(XC_LoadPackage.LoadPackageParam load) {
        if (!GAME.equals(load.packageName) || !GAME.equals(load.processName)) return;
        XposedHelpers.findAndHookMethod(Application.class, "attach", Context.class, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Context context = (Context) param.args[0];
                try {
                    String version = context.getPackageManager().getPackageInfo(GAME, 0).versionName;
                    if (!VERSION.equals(version)) {
                        Log.i(TAG, "Unsupported game version " + version);
                        return;
                    }
                    XSharedPreferences settings = new XSharedPreferences(ModuleSettings.PACKAGE_NAME, ModuleSettings.FILE_NAME);
                    if (!settings.getBoolean(ModuleSettings.ENABLED, ModuleSettings.DEFAULT_ENABLED)) {
                        Log.i(TAG, "PC mode and mouse input are disabled in module settings");
                        return;
                    }
                    install(context, context.getClassLoader());
                    Log.i(TAG, "Installed input hooks for " + version);
                } catch (Exception | LinkageError error) {
                    Log.e(TAG, "Could not install input hooks", error);
                }
            }
        });
    }

    private void install(Context context, ClassLoader loader) throws Exception {
        ModeForce.start(context);
        Class<?> activityClass = loader.loadClass(GAME_ACTIVITY);
        Class<?> unityActivity = loader.loadClass(UNITY_ACTIVITY);
        Class<?> playerClass = loader.loadClass(UNITY_PLAYER);
        Method inject = playerClass.getMethod("injectEvent", InputEvent.class);
        Method actionButton = MotionEvent.class.getDeclaredMethod("setActionButton", int.class);
        actionButton.setAccessible(true);

        XposedHelpers.findAndHookMethod(unityActivity, "onCreate", Bundle.class, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                if (!activityClass.isInstance(param.thisObject)) return;
                Activity activity = (Activity) param.thisObject;
                View player = (View) XposedHelpers.getObjectField(activity, "mUnityPlayer");
                if (player != null) input = new PointerInput(activity, player, inject, actionButton);
            }
        });
        XposedHelpers.findAndHookMethod(unityActivity, "dispatchKeyEvent", KeyEvent.class, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                if (input != null && param.thisObject == input.activity) {
                    input.onKey((KeyEvent) param.args[0]);
                }
            }
        });
        XposedHelpers.findAndHookMethod(unityActivity, "onTouchEvent", MotionEvent.class, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                if (input != null && param.thisObject == input.activity) {
                    input.onTouch((MotionEvent) param.args[0]);
                }
            }
        });
        try {
            XposedHelpers.findAndHookMethod(Activity.class, "dispatchGenericMotionEvent", MotionEvent.class,
                    new XC_MethodHook() {
                        @Override protected void beforeHookedMethod(MethodHookParam param) {
                            if (input != null && param.thisObject == input.activity &&
                                    input.onUnityEvent((MotionEvent) param.args[0])) {
                                param.setResult(true);
                            }
                        }
                    });
        } catch (Throwable error) {
            Log.w(TAG, "Client motion hook unavailable", error);
        }
        XposedHelpers.findAndHookMethod(unityActivity, "onWindowFocusChanged", boolean.class, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                if (input != null && param.thisObject == input.activity) input.onFocus((Boolean) param.args[0]);
            }
        });
        XposedHelpers.findAndHookMethod(unityActivity, "onPause", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                if (input != null && param.thisObject == input.activity) input.onPause();
            }
        });
        XposedHelpers.findAndHookMethod(unityActivity, "onDestroy", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                if (input != null && param.thisObject == input.activity) {
                    input.onDestroy();
                    input = null;
                }
            }
        });
        try {
            XposedHelpers.findAndHookMethod(playerClass, "injectEvent", InputEvent.class, new XC_MethodHook() {
                private static final String CONSUMED = "com.silverwolf.glove.consumed";

                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    if (input != null && param.thisObject == input.player && param.args[0] instanceof MotionEvent &&
                            input.onUnityEvent((MotionEvent) param.args[0])) {
                        param.setObjectExtra(CONSUMED, Boolean.TRUE);
                        param.setResult(true);
                    }
                }

                @Override protected void afterHookedMethod(MethodHookParam param) {
                    if (input != null && param.thisObject == input.player && param.args[0] instanceof MotionEvent &&
                            param.getObjectExtra(CONSUMED) == null && Boolean.TRUE.equals(param.getResult()) &&
                            Looper.myLooper() == Looper.getMainLooper()) {
                        input.observeUncaptured((MotionEvent) param.args[0]);
                    }
                }
            });
        } catch (Throwable error) {
            Log.w(TAG, "Client event hook unavailable", error);
        }
        XC_MethodHook capturedEvent = new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                if (input != null && input.onCaptured((View) param.thisObject, (MotionEvent) param.args[0])) {
                    param.setResult(true);
                }
            }
        };
        XposedHelpers.findAndHookMethod(View.class, "dispatchCapturedPointerEvent", MotionEvent.class, capturedEvent);
        XposedHelpers.findAndHookMethod(ViewGroup.class, "dispatchCapturedPointerEvent", MotionEvent.class, capturedEvent);
    }

    private static final class PointerInput {
        private static final long CAPTURE_CHECK_MS = 50;
        private static final long CAPTURE_RETRY_MS = 200;
        private static final long MOTION_SETTLE_MS = 150;
        private static final long UI_INTENT_HOLD_MS = 1500;
        private static final long RELEARN_HOLD_MS = 900;
        private static final long CLICK_RESTORE_GAP_US = 1;
        /** Keys that open a full screen interface in the controller layout. */
        private static final int[] UI_KEYS = {
                KeyEvent.KEYCODE_C, KeyEvent.KEYCODE_B, KeyEvent.KEYCODE_M, KeyEvent.KEYCODE_J,
                KeyEvent.KEYCODE_L, KeyEvent.KEYCODE_TAB, KeyEvent.KEYCODE_P, KeyEvent.KEYCODE_U,
                KeyEvent.KEYCODE_F1, KeyEvent.KEYCODE_F2, KeyEvent.KEYCODE_F3, KeyEvent.KEYCODE_F4,
                KeyEvent.KEYCODE_F5};

        private static boolean isUiKey(int key) {
            if (key == KeyEvent.KEYCODE_ESCAPE || key == KeyEvent.KEYCODE_BACK) return true;
            for (int candidate : UI_KEYS) if (key == candidate) return true;
            return false;
        }

        final Activity activity;
        final View player;
        private final Method inject;
        private final Method actionButton;
        private final View decor;
        private final Handler main = new Handler(Looper.getMainLooper());
        private final Runnable monitor = new Runnable() {
            @Override public void run() {
                updateCapture();
                if (!stopped && activity.hasWindowFocus()) main.postDelayed(this, CAPTURE_CHECK_MS);
            }
        };
        private final MotionEvent.PointerProperties properties = new MotionEvent.PointerProperties();
        private final MotionEvent.PointerCoords coordinates = new MotionEvent.PointerCoords();
        private final MotionEvent.PointerProperties[] pointers = {properties};
        private final MotionEvent.PointerCoords[] positions = {coordinates};
        private final CapturedMouseGesture mouseGesture = new CapturedMouseGesture();
        private final MouseTouchClick altHudClick = new MouseTouchClick();
        private final MouseTouchClick dialogueClick = new MouseTouchClick();
        private final int dialogueDragSlop;
        private long dialogueDownTime;
        private float dialogueDownX, dialogueDownY, dialogueX, dialogueY;
        private boolean stopped;
        private boolean altHeld;
        private boolean forwarding;
        private boolean positioned;
        private boolean clickPositionTrusted;
        private boolean requested;
        private boolean captured;
        private boolean firstMotion;
        private boolean uiIntent;
        private long uiIntentAt;
        private long retryCaptureAt;
        private int lastState = Integer.MIN_VALUE;
        private String pageName = "";
        private long pageNameAt;
        private boolean touchDragging;
        private boolean topGesture;
        private long captureStartedAt;
        private float x, y;
        private int moves;
        private int accepted;
        private int clicks;
        private int releases;
        private int ignoredAbsoluteMouse;

        PointerInput(Activity activity, View player, Method inject, Method actionButton) {
            this.activity = activity;
            this.player = player;
            this.inject = inject;
            this.actionButton = actionButton;
            decor = activity.getWindow().getDecorView();
            dialogueDragSlop = ViewConfiguration.get(activity).getScaledTouchSlop();
            main.post(monitor);
            Log.i(TAG, "Pointer capture follows the client UI page state");
        }

        void onKey(KeyEvent event) {
            if (stopped) return;
            boolean pressed = event.getAction() == KeyEvent.ACTION_DOWN;
            int key = event.getKeyCode();
            if (event.isFromSource(InputDevice.SOURCE_GAMEPAD) ||
                    event.isFromSource(InputDevice.SOURCE_JOYSTICK)) {
                if (pressed) noteUiIntent("controller key");
                return;
            }
            if (!event.isFromSource(InputDevice.SOURCE_KEYBOARD)) return;
            if (pressed && event.getRepeatCount() == 0 && isUiKey(key) && ModeForce.worldState() == 0) {
                noteUiIntent("key " + KeyEvent.keyCodeToString(key));
            }
            if (key == KeyEvent.KEYCODE_ALT_LEFT) {
                altHeld = pressed;
                updateCapture();
            }
        }

        /**
         * Full screen pages must not see the mouse at all: moving the pointer would
         * rotate the character model and clicking would rotate it towards the click.
         * Mouse movement is swallowed and mouse clicks are replayed as touch taps,
         * which the page interfaces are designed for. Clicks still work, the system
         * cursor still moves, and the client's mouse position never changes.
         */
        boolean onUnityEvent(MotionEvent event) {
            if (forwarding) return false;
            if (stopped || !activity.hasWindowFocus()) return false;
            if (!event.isFromSource(InputDevice.SOURCE_MOUSE)) return false;
            boolean actual = decor.hasPointerCapture();
            int state = ModeForce.worldState();
            int action = event.getActionMasked();
            int buttons = event.getButtonState();
            int actionButton = event.getActionButton();
            if (handleDialogueMouse(event, state == ModeForce.DIALOGUE)) return true;
            MouseTouchClick.Result altClick = altHudClick.filter(action, buttons, actionButton,
                    state == 0 && altHeld);
            if (altClick != MouseTouchClick.Result.PASS) {
                if (altClick == MouseTouchClick.Result.TAP && state == 0) {
                    tapAt(event.getX(), event.getY(), event);
                    Log.i(TAG, "Routed left Alt click to HUD");
                }
                return true;
            }
            if (state == 0 && !altHeld &&
                    (requested || actual || uiIntent || lastState > 0 || lastState == ModeForce.DIALOGUE ||
                            lastState == ModeForce.CURRENCY_WARS_SETTLEMENT || lastState == ModeForce.MUSIC_ALBUM ||
                            lastState == ModeForce.MAZE_MINI_GAME)) {
                if (ignoredAbsoluteMouse++ < 3) {
                    Log.i(TAG, "Ignored absolute mouse during world capture, action=" + event.getActionMasked()
                            + ", position=" + event.getX() + ", " + event.getY() + ", active=" + actual);
                }
                return true;
            }
            if (actual) return false;
            clickPositionTrusted = false;
            // Only full screen pages need the rewrite. The open world, battles and the
            // login screen use the native mouse so the client's own mouse handling
            // (attack, skill, target selection) works untouched.
            if (state <= 0) {
                touchDragging = false;
                topGesture = false;
                return false;
            }
            String page = pageName();
            if (action == MotionEvent.ACTION_SCROLL) {
                float vertical = event.getAxisValue(MotionEvent.AXIS_VSCROLL);
                if (vertical == 0) return false;
                if ("SwitchAreaPage".equals(page)) {
                    float zoomX = player.getWidth() * (vertical > 0 ? .475f : .292f);
                    float zoomY = player.getHeight() * .92f;
                    tapAt(zoomX, zoomY, event);
                    return true;
                }
                if ("WorldMapPage".equals(page)) return false;
                return false;
            }
            boolean hovering = action == MotionEvent.ACTION_HOVER_MOVE || action == MotionEvent.ACTION_HOVER_ENTER ||
                    action == MotionEvent.ACTION_HOVER_EXIT;
            boolean avatarPage = "AvatarMainPage".equals(page);
            if ("SwitchAreaPage".equals(page) || avatarPage) {
                touchDragging = false;
                topGesture = false;
                return avatarPage && (hovering || (action == MotionEvent.ACTION_MOVE && event.getButtonState() == 0));
            }
            if (hovering) return true;
            if (action == MotionEvent.ACTION_DOWN) {
                if (buttons != 0 && (buttons & MotionEvent.BUTTON_PRIMARY) == 0) return true;
                touchDragging = true;
                // The top character bar must not spin the model while it is dragged,
                // so the whole gesture is held back and replayed as a tap on release.
                topGesture = event.getY() < player.getHeight() * .10f;
                if (!topGesture) forwardTouch(event, MotionEvent.ACTION_DOWN);
                return true;
            }
            if (action == MotionEvent.ACTION_MOVE) {
                if (!topGesture && touchDragging) forwardTouch(event, MotionEvent.ACTION_MOVE);
                return true;
            }
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                boolean tap = topGesture && action == MotionEvent.ACTION_UP;
                topGesture = false;
                if (tap) {
                    tapAt(event.getX(), event.getY(), event);
                } else if (touchDragging) {
                    forwardTouch(event, action == MotionEvent.ACTION_UP
                            ? MotionEvent.ACTION_UP : MotionEvent.ACTION_CANCEL);
                }
                touchDragging = false;
                return true;
            }
            if (action == MotionEvent.ACTION_BUTTON_PRESS || action == MotionEvent.ACTION_BUTTON_RELEASE) {
                if (event.getActionButton() != MotionEvent.BUTTON_PRIMARY) return true;
                if (action == MotionEvent.ACTION_BUTTON_PRESS) {
                    touchDragging = true;
                    forwardTouch(event, MotionEvent.ACTION_DOWN);
                } else {
                    touchDragging = false;
                    forwardTouch(event, MotionEvent.ACTION_UP);
                }
                return true;
            }
            return true;
        }

        /** Replays a wheel notch as a two finger pinch, which the pages support natively. */
        private void pinch(float centerX, float centerY, boolean zoomIn) {
            // Start the fingers far away so the initial touch never lands on a planet icon.
            float radius = Math.max(220f, Math.min(player.getWidth(), player.getHeight()) * .10f);
            float target = zoomIn ? radius * 2.4f : radius * .4f;
            long down = SystemClock.uptimeMillis();
            MotionEvent.PointerProperties[] properties = new MotionEvent.PointerProperties[2];
            MotionEvent.PointerCoords[] coords = new MotionEvent.PointerCoords[2];
            for (int i = 0; i < 2; i++) {
                properties[i] = new MotionEvent.PointerProperties();
                properties[i].id = i;
                properties[i].toolType = MotionEvent.TOOL_TYPE_FINGER;
                coords[i] = new MotionEvent.PointerCoords();
                coords[i].pressure = 1f;
                coords[i].size = 1f;
            }
            float cx = Math.max(radius + 20f, Math.min(centerX, player.getWidth() - radius - 20f));
            float cy = Math.max(radius + 20f, Math.min(centerY, player.getHeight() - radius - 20f));
            coords[0].x = cx - radius;
            coords[1].x = cx + radius;
            coords[0].y = coords[1].y = cy;
            MotionEvent first = MotionEvent.obtain(down, down, MotionEvent.ACTION_DOWN, 1,
                    new MotionEvent.PointerProperties[]{properties[0]},
                    new MotionEvent.PointerCoords[]{coords[0]}, 0, 0, 1f, 1f, 0, 0,
                    InputDevice.SOURCE_TOUCHSCREEN, 0);
            coords[0].x = cx - radius;
            coords[1].x = cx + radius;
            coords[0].y = coords[1].y = cy;
            MotionEvent second = MotionEvent.obtain(down, down + 14,
                    MotionEvent.ACTION_POINTER_DOWN | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT), 2,
                    properties, coords, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0);
            coords[0].x = centerX - target;
            coords[1].x = centerX + target;
            int steps = 10;
            MotionEvent[] events = new MotionEvent[steps + 4];
            events[0] = first;
            events[1] = second;
            for (int i = 0; i < steps; i++) {
                float progress = (i + 1f) / steps;
                coords[0].x = cx - (radius + (target - radius) * progress);
                coords[1].x = cx + (radius + (target - radius) * progress);
                coords[0].y = coords[1].y = cy;
                events[2 + i] = MotionEvent.obtain(down, down + 20 + i * 12, MotionEvent.ACTION_MOVE, 2,
                        properties, coords, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0);
            }
            coords[0].x = cx - target;
            coords[1].x = cx + target;
            coords[0].y = coords[1].y = cy;
            events[steps + 2] = MotionEvent.obtain(down, down + 20 + steps * 12 + 30,
                    MotionEvent.ACTION_POINTER_UP | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT), 2,
                    properties, coords, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0);
            events[steps + 3] = MotionEvent.obtain(down, down + 20 + steps * 12 + 60, MotionEvent.ACTION_UP, 1,
                    new MotionEvent.PointerProperties[]{properties[0]},
                    new MotionEvent.PointerCoords[]{coords[0]}, 0, 0, 1f, 1f, 0, 0,
                    InputDevice.SOURCE_TOUCHSCREEN, 0);
            forwarding = true;
            try {
                for (MotionEvent pinchEvent : events) inject.invoke(player, pinchEvent);
            } catch (ReflectiveOperationException error) {
                Log.e(TAG, "Could not forward the pinch", error);
            } finally {
                forwarding = false;
                for (MotionEvent pinchEvent : events) pinchEvent.recycle();
            }
            Log.i(TAG, "pinch " + (zoomIn ? "in" : "out") + " at " + centerX + "," + centerY);
        }

        private void tapAt(float x, float y, MotionEvent source) {
            long when = source.getEventTime();
            MotionEvent down = MotionEvent.obtain(when, when, MotionEvent.ACTION_DOWN, x, y, 0);
            down.setSource(InputDevice.SOURCE_TOUCHSCREEN);
            MotionEvent up = MotionEvent.obtain(when, when + 30, MotionEvent.ACTION_UP, x, y, 0);
            up.setSource(InputDevice.SOURCE_TOUCHSCREEN);
            forwarding = true;
            try {
                inject.invoke(player, down);
                inject.invoke(player, up);
            } catch (ReflectiveOperationException error) {
                Log.e(TAG, "Could not forward the page tap", error);
            } finally {
                forwarding = false;
                down.recycle();
                up.recycle();
            }
        }

        private void forwardTouch(MotionEvent source, int action) {
            forwardTouch(source.getDownTime(), source.getEventTime(), action, source.getX(), source.getY());
        }

        private void forwardTouch(long downTime, long eventTime, int action, float touchX, float touchY) {
            MotionEvent touch = MotionEvent.obtain(downTime, eventTime, action, touchX, touchY, 0);
            touch.setSource(InputDevice.SOURCE_TOUCHSCREEN);
            forwarding = true;
            try {
                inject.invoke(player, touch);
            } catch (ReflectiveOperationException error) {
                Log.e(TAG, "Could not forward the page tap", error);
            } finally {
                forwarding = false;
                touch.recycle();
            }
        }

        private boolean handleDialogueMouse(MotionEvent event, boolean inDialogue) {
            if (!inDialogue && dialogueClick.isDragging()) {
                cancelDialogueGesture();
                return true;
            }
            boolean wasPressed = dialogueClick.isPressed();
            float mouseX = event.getX(), mouseY = event.getY();
            float deltaX = mouseX - dialogueDownX, deltaY = mouseY - dialogueDownY;
            boolean pastSlop = deltaX * deltaX + deltaY * deltaY > dialogueDragSlop * dialogueDragSlop;
            MouseTouchClick.Result gesture = dialogueClick.filter(event.getActionMasked(), event.getButtonState(),
                    event.getActionButton(), inDialogue, pastSlop);
            if (inDialogue && !wasPressed && dialogueClick.isPressed()) {
                dialogueDownTime = event.getEventTime();
                dialogueDownX = mouseX;
                dialogueDownY = mouseY;
            }
            long eventTime = event.getEventTime();
            switch (gesture) {
                case TAP:
                    if (inDialogue) {
                        tapAt(mouseX, mouseY, event);
                        Log.i(TAG, "Routed dialogue click as touch");
                    }
                    break;
                case DRAG_START:
                    forwardTouch(dialogueDownTime, dialogueDownTime, MotionEvent.ACTION_DOWN, dialogueDownX, dialogueDownY);
                    forwardTouch(dialogueDownTime, eventTime, MotionEvent.ACTION_MOVE, mouseX, mouseY);
                    Log.i(TAG, "Started dialogue touch drag");
                    break;
                case DRAG_MOVE:
                    forwardTouch(dialogueDownTime, eventTime, MotionEvent.ACTION_MOVE, mouseX, mouseY);
                    break;
                case DRAG_END:
                    forwardTouch(dialogueDownTime, eventTime, MotionEvent.ACTION_UP, mouseX, mouseY);
                    break;
                case DRAG_CANCEL:
                    forwardTouch(dialogueDownTime, eventTime, MotionEvent.ACTION_CANCEL, dialogueX, dialogueY);
                    break;
                default:
                    break;
            }
            if (dialogueClick.isDragging()) {
                dialogueX = mouseX;
                dialogueY = mouseY;
            }
            return inDialogue || gesture != MouseTouchClick.Result.PASS;
        }

        private void cancelDialogueGesture() {
            if (dialogueClick.isDragging()) {
                forwardTouch(dialogueDownTime, SystemClock.uptimeMillis(), MotionEvent.ACTION_CANCEL, dialogueX, dialogueY);
            }
            dialogueClick.reset();
        }

        void onTouch(MotionEvent event) {
            if (stopped) return;
            int action = event.getActionMasked();
            if (action != MotionEvent.ACTION_DOWN && action != MotionEvent.ACTION_POINTER_DOWN) return;
            if (!event.isFromSource(InputDevice.SOURCE_TOUCHSCREEN) &&
                    !event.isFromSource(InputDevice.SOURCE_TOUCHPAD)) return;
            noteUiIntent("touch");
        }

        void onFocus(boolean focused) {
            main.removeCallbacks(monitor);
            if (focused && !stopped) {
                main.post(monitor);
            } else {
                altHeld = false;
                altHudClick.reset();
                cancelDialogueGesture();
                release("window focus lost");
            }
        }

        void onPause() {
            main.removeCallbacks(monitor);
            altHeld = false;
            altHudClick.reset();
            cancelDialogueGesture();
            release("activity paused");
        }

        void onDestroy() {
            stopped = true;
            main.removeCallbacks(monitor);
            cancelDialogueGesture();
            release("activity destroyed");
        }

        private void noteUiIntent(String reason) {
            uiIntent = true;
            uiIntentAt = SystemClock.uptimeMillis();
            release(reason);
        }

        private void updateCapture() {
            if (stopped) return;
            long now = SystemClock.uptimeMillis();
            boolean actual = decor.hasPointerCapture();
            if (requested && actual != captured) {
                if (actual) captureStarted(now);
                else {
                    captured = false;
                    Log.i(TAG, "Android dropped pointer capture while requested");
                }
            }
            if (uiIntent && now - uiIntentAt >= UI_INTENT_HOLD_MS) uiIntent = false;
            int state = ModeForce.worldState();
            if (state > 0 || state <= -200) uiIntent = false;
            if (state != lastState) {
                lastState = state;
                Log.i(TAG, "world state " + describe(state));
            }
            if (!activity.hasWindowFocus() || uiIntent || state != 0) {
                release(uiIntent ? "ui"
                        : state == -200 ? "login screen"
                        : state == ModeForce.DIALOGUE ? "dialogue"
                        : state == ModeForce.CURRENCY_WARS_SETTLEMENT ? "Currency Wars settlement"
                        : state == ModeForce.MUSIC_ALBUM ? "phonograph"
                        : state == ModeForce.MAZE_MINI_GAME ? "maze minigame"
                        : state <= -400 ? "non-adventure phase"
                        : state < 0 ? "world state unavailable" : "ui page " + state);
                return;
            }
            if (altHeld || altHudClick.isPressed()) {
                release("left Alt");
                return;
            }
            if (!actual && player.isAttachedToWindow() && now >= retryCaptureAt) {
                requested = true;
                retryCaptureAt = now + CAPTURE_RETRY_MS;
                decor.requestPointerCapture();
                Log.i(TAG, "Pointer capture requested, page=0 (world)");
            }
        }

        /** The active page controller name, refreshed a few times per second. */
        private String pageName() {
            long now = SystemClock.uptimeMillis();
            if (now - pageNameAt >= 250) {
                pageNameAt = now;
                pageName = ModeForce.controllerName();
            }
            return pageName;
        }

        private static String describe(int state) {
            if (state == 0) return "world";
            if (state == -200) return "login screen";
            if (state == ModeForce.DIALOGUE) return "dialogue";
            if (state == ModeForce.CURRENCY_WARS_SETTLEMENT) return "Currency Wars settlement";
            if (state == ModeForce.MUSIC_ALBUM) return "phonograph";
            if (state == ModeForce.MAZE_MINI_GAME) return "maze minigame";
            if (state <= -400) return "non-adventure phase";
            if (state < 0) return "unavailable (" + state + ")";
            return "page " + state;
        }

        private void captureStarted(long now) {
            captured = true;
            captureStartedAt = now;
            firstMotion = true;
            cancelDialogueGesture();
            mouseGesture.reset();
            if (!positioned) {
                x = player.getWidth() / 2f;
                y = player.getHeight() / 2f;
            }
            Log.i(TAG, "Android pointer capture active, position=" + x + ", " + y);
        }

        private void release(String reason) {
            if (!requested) return;
            requested = false;
            captured = false;
            retryCaptureAt = 0;
            if (decor.isAttachedToWindow()) decor.releasePointerCapture();
            if (releases++ % 20 == 0) {
                Log.i(TAG, "Released pointer, reason=" + reason + ", moves=" + moves + ", accepted=" + accepted);
            }
            moves = accepted = 0;
            ignoredAbsoluteMouse = 0;
            clickPositionTrusted = false;
        }

        void observeUncaptured(MotionEvent event) {
            if (!forwarding && !decor.hasPointerCapture() && event.isFromSource(InputDevice.SOURCE_MOUSE)) {
                x = event.getX();
                y = event.getY();
                positioned = true;
                clickPositionTrusted = false;
            }
        }

        /** True when the virtual pointer sits over a clickable part of the world HUD. */
        private boolean hudAt(float px, float py) {
            float w = player.getWidth(), h = player.getHeight();
            if (w <= 0 || h <= 0) return false;
            // top right shortcut icons, top left minimap and quest tracker,
            // right hand character list, bottom skill bar and bottom action bar.
            return (px > w * .60f && py < h * .10f)
                    || (px < w * .42f && py < h * .42f)
                    || (px > w * .84f && py > h * .24f && py < h * .66f)
                    || (px > w * .55f && py > h * .72f)
                    || (py > h * .78f);
        }

        private boolean safeClickPosition(float px, float py) {
            return player.getWidth() > 0 && player.getHeight() > 0 && !hudAt(px, py);
        }

        private void tapWorldAction(MotionEvent event, CapturedMouseGesture.Result gesture) {
            float width = player.getWidth(), height = player.getHeight();
            if (width <= 0 || height <= 0 || !activity.hasWindowFocus() || ModeForce.worldState() != 0) return;
            if (gesture == CapturedMouseGesture.Result.SPRINT) {
                tapAt(width - .110f * height, .922f * height, event);
                Log.i(TAG, "Routed captured right click to the world sprint button");
            } else {
                tapAt(width - .176f * height, .896f * height, event);
                Log.i(TAG, "Routed captured left click to the world attack button");
            }
        }

        private MotionEvent obtain(MotionEvent source, int action, float px, float py,
                                   float relativeX, float relativeY, int buttonState) {
            source.getPointerProperties(0, properties);
            properties.toolType = MotionEvent.TOOL_TYPE_MOUSE;
            source.getPointerCoords(0, coordinates);
            coordinates.x = px;
            coordinates.y = py;
            coordinates.setAxisValue(MotionEvent.AXIS_RELATIVE_X, relativeX);
            coordinates.setAxisValue(MotionEvent.AXIS_RELATIVE_Y, relativeY);
            return MotionEvent.obtain(source.getDownTime(), source.getEventTime(), action, 1,
                    pointers, positions, source.getMetaState(), buttonState,
                    source.getXPrecision(), source.getYPrecision(), source.getDeviceId(),
                    source.getEdgeFlags(), InputDevice.SOURCE_MOUSE, source.getFlags());
        }

        private synchronized boolean send(MotionEvent event) {
            if (event.getActionButton() != 0) {
                try {
                    actionButton.invoke(event, event.getActionButton());
                } catch (ReflectiveOperationException ignored) {
                }
            }
            forwarding = true;
            try {
                return Boolean.TRUE.equals(inject.invoke(player, event));
            } catch (ReflectiveOperationException error) {
                onDestroy();
                Log.e(TAG, "Could not forward the captured pointer", error);
                return false;
            } finally {
                forwarding = false;
            }
        }

        boolean onCaptured(View view, MotionEvent event) {
            if (view.getRootView() != decor || !decor.hasPointerCapture()) return false;
            boolean relativeMouse = event.isFromSource(InputDevice.SOURCE_MOUSE_RELATIVE);
            boolean touchpad = event.isFromSource(InputDevice.SOURCE_TOUCHPAD);
            if (!relativeMouse && !touchpad) return false;
            if (!requested || event.getPointerCount() != 1) return true;
            if (!captured) captureStarted(SystemClock.uptimeMillis());

            int action = event.getActionMasked();
            int buttons = event.getButtonState();
            int buttonCode = event.getActionButton();
            boolean motion = action == MotionEvent.ACTION_MOVE || action == MotionEvent.ACTION_HOVER_MOVE;
            if (!motion && (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_BUTTON_PRESS)
                    && ModeForce.worldState() != 0) {
                release("client left the world before button press");
                return true;
            }
            float dx = 0, dy = 0;
            if (motion) {
                int xAxis = touchpad ? MotionEvent.AXIS_RELATIVE_X : MotionEvent.AXIS_X;
                int yAxis = touchpad ? MotionEvent.AXIS_RELATIVE_Y : MotionEvent.AXIS_Y;
                for (int i = 0; i < event.getHistorySize(); i++) {
                    dx += event.getHistoricalAxisValue(xAxis, i);
                    dy += event.getHistoricalAxisValue(yAxis, i);
                }
                dx += event.getAxisValue(xAxis);
                dy += event.getAxisValue(yAxis);
                // Android can include a stale move when switching to relative input.
                boolean settling = event.getEventTime() <= captureStartedAt + MOTION_SETTLE_MS;
                float jumpLimit = Math.max(64f, Math.min(player.getWidth(), player.getHeight()) * .10f);
                boolean largeDelta = Math.abs(dx) > jumpLimit || Math.abs(dy) > jumpLimit;
                if (firstMotion || !Float.isFinite(dx) || !Float.isFinite(dy) || (settling && largeDelta)) {
                    if (largeDelta) {
                        Log.i(TAG, "Discarded pointer transition delta, x=" + dx + ", y=" + dy);
                    }
                    dx = dy = 0;
                }
                firstMotion = false;
                action = buttons == 0 ? MotionEvent.ACTION_HOVER_MOVE : MotionEvent.ACTION_MOVE;
                moves++;
            }
            float px = x + dx;
            float py = y + dy;
            boolean safePosition = safeClickPosition(px, py);
            CapturedMouseGesture.Result gesture = mouseGesture.filter(action, buttons, buttonCode,
                    clickPositionTrusted, safePosition);
            if (gesture == CapturedMouseGesture.Result.ATTACK || gesture == CapturedMouseGesture.Result.SPRINT) {
                tapWorldAction(event, gesture);
                return true;
            }
            if (gesture == CapturedMouseGesture.Result.CANCEL) {
                MotionEvent cancel = obtain(event, MotionEvent.ACTION_CANCEL, x, y, 0, 0, 0);
                send(cancel);
                cancel.recycle();
            }
            if (!motion && gesture != CapturedMouseGesture.Result.FORWARD) {
                if ((action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_BUTTON_PRESS) && clicks++ % 10 == 0) {
                    Log.i(TAG, "Blocked captured click at " + px + ", " + py + ", trusted=" + clickPositionTrusted
                            + ", safe=" + safePosition);
                }
                return true;
            }
            boolean neutralMotion = motion && buttons == 0;
            if (gesture != CapturedMouseGesture.Result.FORWARD) {
                action = MotionEvent.ACTION_HOVER_MOVE;
                buttons = buttonCode = 0;
            }
            if (motion && dx == 0 && dy == 0 && buttons == 0) return true;
            MotionEvent converted = obtain(event, action, px, py, dx, dy, buttons);
            if (buttonCode != 0) {
                try {
                    actionButton.invoke(converted, buttonCode);
                } catch (ReflectiveOperationException ignored) {
                }
            }
            if (send(converted)) {
                x = px;
                y = py;
                positioned = true;
                if (neutralMotion && (dx != 0 || dy != 0)) clickPositionTrusted = true;
                accepted++;
            }
            converted.recycle();
            if (motion && (moves <= 3 || moves % 500 == 0)) {
                Log.i(TAG, "Pointer events: " + moves + ", accepted: " + accepted
                        + ", virtual position: " + x + ", " + y + ", gesture: " + gesture);
            }
            return true;
        }
    }
}












































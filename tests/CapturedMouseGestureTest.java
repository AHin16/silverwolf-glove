package com.silverwolf.glove;

import static android.view.MotionEvent.*;
import static com.silverwolf.glove.CapturedMouseGesture.Result.*;

public final class CapturedMouseGestureTest {
    public static void main(String[] args) {
        CapturedMouseGesture gesture = new CapturedMouseGesture();

        expect(gesture, ACTION_DOWN, 0, false, true, DROP);
        expect(gesture, ACTION_BUTTON_PRESS, BUTTON_PRIMARY, false, true, DROP);
        expect(gesture, ACTION_BUTTON_RELEASE, 0, true, true, ATTACK);
        expect(gesture, ACTION_UP, 0, true, true, DROP);

        expect(gesture, ACTION_BUTTON_PRESS, BUTTON_PRIMARY, true, false, DROP);
        expect(gesture, ACTION_MOVE, BUTTON_PRIMARY, true, true, MOVE_WITHOUT_BUTTONS);
        expect(gesture, ACTION_BUTTON_RELEASE, 0, true, true, ATTACK);
        expect(gesture, ACTION_BUTTON_PRESS, BUTTON_PRIMARY, true, true, FORWARD);
        expect(gesture, ACTION_BUTTON_RELEASE, 0, true, true, FORWARD);
        expect(gesture, ACTION_UP, 0, true, true, FORWARD);

        expect(gesture, ACTION_DOWN, 0, true, true, FORWARD);
        expect(gesture, ACTION_BUTTON_PRESS, BUTTON_PRIMARY, true, true, FORWARD);
        expect(gesture, ACTION_MOVE, BUTTON_PRIMARY, true, false, CANCEL);
        expect(gesture, ACTION_BUTTON_RELEASE, 0, true, true, DROP);
        expect(gesture, ACTION_UP, 0, true, true, DROP);

        expect(gesture, ACTION_DOWN, BUTTON_PRIMARY, true, true, FORWARD);
        gesture.reset();
        expect(gesture, ACTION_MOVE, BUTTON_PRIMARY, true, true, MOVE_WITHOUT_BUTTONS);
        expect(gesture, ACTION_UP, 0, true, true, DROP);
        expect(gesture, ACTION_HOVER_MOVE, 0, false, false, FORWARD);
        expect(gesture, ACTION_DOWN, BUTTON_PRIMARY, true, true, FORWARD);
        expect(gesture, ACTION_UP, 0, true, true, FORWARD);

        expect(gesture, ACTION_DOWN, BUTTON_PRIMARY, false, false, DROP);
        expect(gesture, ACTION_UP, 0, false, false, ATTACK);
        expect(gesture, ACTION_DOWN, BUTTON_SECONDARY, true, false, DROP);
        expect(gesture, ACTION_UP, 0, true, false, SPRINT);
        expect(gesture, ACTION_DOWN, 0, false, false, DROP);
        expect(gesture, ACTION_BUTTON_PRESS, BUTTON_SECONDARY, BUTTON_SECONDARY, false, false, DROP);
        expect(gesture, ACTION_MOVE, BUTTON_SECONDARY, true, false, MOVE_WITHOUT_BUTTONS);
        expect(gesture, ACTION_BUTTON_RELEASE, 0, BUTTON_SECONDARY, true, false, SPRINT);
        expect(gesture, ACTION_UP, 0, true, false, DROP);
        expect(gesture, ACTION_BUTTON_PRESS, BUTTON_SECONDARY, BUTTON_SECONDARY, true, true, FORWARD);
        expect(gesture, ACTION_BUTTON_RELEASE, 0, BUTTON_SECONDARY, true, true, FORWARD);
        expect(gesture, ACTION_UP, 0, true, true, FORWARD);

        expect(gesture, ACTION_DOWN, BUTTON_PRIMARY, true, false, DROP);
        expect(gesture, ACTION_BUTTON_PRESS, BUTTON_PRIMARY | BUTTON_SECONDARY, BUTTON_SECONDARY, true, false, DROP);
        expect(gesture, ACTION_BUTTON_RELEASE, BUTTON_SECONDARY, BUTTON_PRIMARY, true, false, ATTACK);
        expect(gesture, ACTION_BUTTON_RELEASE, 0, BUTTON_SECONDARY, true, false, SPRINT);
        expect(gesture, ACTION_UP, 0, true, false, DROP);

        expect(gesture, ACTION_DOWN, BUTTON_SECONDARY, true, false, DROP);
        expect(gesture, ACTION_BUTTON_RELEASE, BUTTON_SECONDARY, BUTTON_PRIMARY, true, false, DROP);
        expect(gesture, ACTION_CANCEL, 0, false, false, DROP);
        expect(gesture, ACTION_UP, 0, true, true, DROP);
        expect(gesture, ACTION_DOWN, BUTTON_PRIMARY, false, false, DROP);
        expect(gesture, ACTION_CANCEL, 0, false, false, DROP);
        expect(gesture, ACTION_UP, 0, true, true, DROP);
        System.out.println("Captured mouse gesture cases passed");
    }

    private static void expect(CapturedMouseGesture gesture, int action, int buttons,
                               boolean trusted, boolean safe, CapturedMouseGesture.Result expected) {
        int actionButton = action == ACTION_BUTTON_PRESS || action == ACTION_BUTTON_RELEASE ? BUTTON_PRIMARY : 0;
        expect(gesture, action, buttons, actionButton, trusted, safe, expected);
    }

    private static void expect(CapturedMouseGesture gesture, int action, int buttons, int actionButton,
                               boolean trusted, boolean safe, CapturedMouseGesture.Result expected) {
        CapturedMouseGesture.Result actual = gesture.filter(action, buttons, actionButton, trusted, safe);
        if (actual != expected) {
            throw new AssertionError("action " + action + " expected " + expected + " but was " + actual);
        }
    }
}

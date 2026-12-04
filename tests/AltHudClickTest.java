package com.silverwolf.glove;

import static android.view.MotionEvent.*;
import static com.silverwolf.glove.MouseTouchClick.Result.*;

public final class AltHudClickTest {
    public static void main(String[] args) {
        MouseTouchClick click = new MouseTouchClick();

        expect(click, ACTION_HOVER_MOVE, 0, 0, true, PASS);
        expect(click, ACTION_DOWN, 0, 0, true, CONSUME);
        expect(click, ACTION_BUTTON_PRESS, BUTTON_PRIMARY, BUTTON_PRIMARY, true, CONSUME);
        expect(click, ACTION_MOVE, BUTTON_PRIMARY, 0, true, CONSUME);
        expect(click, ACTION_BUTTON_RELEASE, 0, BUTTON_PRIMARY, true, TAP);
        expect(click, ACTION_UP, 0, 0, true, CONSUME);

        expect(click, ACTION_DOWN, BUTTON_PRIMARY, 0, true, CONSUME);
        if (!click.isPressed()) throw new AssertionError("capture resumed before mouse release");
        expect(click, ACTION_UP, 0, 0, false, TAP);
        if (click.isPressed()) throw new AssertionError("capture stayed suspended after mouse release");
        expect(click, ACTION_DOWN, BUTTON_PRIMARY, 0, false, PASS);
        expect(click, ACTION_UP, 0, 0, false, PASS);

        expect(click, ACTION_BUTTON_PRESS, BUTTON_PRIMARY, BUTTON_PRIMARY, true, CONSUME);
        expect(click, ACTION_CANCEL, 0, 0, false, CONSUME);
        expect(click, ACTION_UP, 0, 0, false, PASS);
        expect(click, ACTION_BUTTON_RELEASE, 0, BUTTON_PRIMARY, true, CONSUME);
        expect(click, ACTION_DOWN, BUTTON_SECONDARY, 0, true, PASS);
        expect(click, ACTION_BUTTON_RELEASE, 0, BUTTON_SECONDARY, true, PASS);
        expect(click, ACTION_UP, 0, 0, true, PASS);

        expect(click, ACTION_DOWN, BUTTON_PRIMARY, 0, true, CONSUME);
        expect(click, ACTION_MOVE, BUTTON_PRIMARY, 0, true, false, CONSUME);
        expect(click, ACTION_UP, 0, 0, true, TAP);

        expect(click, ACTION_BUTTON_PRESS, BUTTON_PRIMARY, BUTTON_PRIMARY, true, CONSUME);
        expect(click, ACTION_MOVE, BUTTON_PRIMARY, 0, true, true, DRAG_START);
        expect(click, ACTION_MOVE, BUTTON_PRIMARY, 0, true, false, DRAG_MOVE);
        expect(click, ACTION_BUTTON_RELEASE, 0, BUTTON_PRIMARY, true, DRAG_END);
        expect(click, ACTION_UP, 0, 0, true, CONSUME);

        expect(click, ACTION_DOWN, BUTTON_PRIMARY, 0, true, CONSUME);
        expect(click, ACTION_MOVE, BUTTON_PRIMARY, 0, true, true, DRAG_START);
        expect(click, ACTION_CANCEL, 0, 0, true, DRAG_CANCEL);
        expect(click, ACTION_UP, 0, 0, true, PASS);
        System.out.println("Alt HUD click cases passed");
    }

    private static void expect(MouseTouchClick click, int action, int buttons, int actionButton,
                               boolean altHud, MouseTouchClick.Result expected) {
        expect(click, action, buttons, actionButton, altHud, false, expected);
    }

    private static void expect(MouseTouchClick click, int action, int buttons, int actionButton,
                               boolean translate, boolean pastDragSlop, MouseTouchClick.Result expected) {
        MouseTouchClick.Result actual = click.filter(action, buttons, actionButton, translate, pastDragSlop);
        if (actual != expected) {
            throw new AssertionError("action " + action + " expected " + expected + " but was " + actual);
        }
    }
}

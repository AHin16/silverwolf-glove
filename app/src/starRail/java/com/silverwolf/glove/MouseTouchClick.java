package com.silverwolf.glove;

import android.view.MotionEvent;

final class MouseTouchClick {
    enum Result { PASS, CONSUME, TAP, DRAG_START, DRAG_MOVE, DRAG_END, DRAG_CANCEL }

    private boolean pressed;
    private boolean swallowUp;
    private boolean dragging;

    boolean isPressed() {
        return pressed;
    }

    boolean isDragging() {
        return dragging;
    }

    void reset() {
        pressed = false;
        swallowUp = false;
        dragging = false;
    }

    Result filter(int action, int buttons, int actionButton, boolean translate) {
        return filter(action, buttons, actionButton, translate, false);
    }

    Result filter(int action, int buttons, int actionButton, boolean translate, boolean pastDragSlop) {
        boolean primary = (buttons & MotionEvent.BUTTON_PRIMARY) != 0;
        if (action == MotionEvent.ACTION_DOWN) {
            swallowUp = false;
            if (translate && (buttons == 0 || primary)) pressed = true;
        } else if (action == MotionEvent.ACTION_BUTTON_PRESS && actionButton == MotionEvent.BUTTON_PRIMARY && translate) {
            pressed = true;
            swallowUp = false;
        }

        if (swallowUp && (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL)) {
            reset();
            return Result.CONSUME;
        }
        if (pressed) {
            if (action == MotionEvent.ACTION_UP || (action == MotionEvent.ACTION_BUTTON_RELEASE &&
                    actionButton == MotionEvent.BUTTON_PRIMARY)) {
                Result result = dragging ? Result.DRAG_END : Result.TAP;
                dragging = false;
                pressed = false;
                swallowUp = action == MotionEvent.ACTION_BUTTON_RELEASE && buttons == 0;
                return result;
            }
            if (action == MotionEvent.ACTION_CANCEL || (action == MotionEvent.ACTION_HOVER_MOVE && !primary)) {
                Result result = dragging ? Result.DRAG_CANCEL : Result.CONSUME;
                reset();
                return result;
            }
            if (action == MotionEvent.ACTION_MOVE) {
                if (dragging) return Result.DRAG_MOVE;
                if (translate && pastDragSlop && primary) {
                    dragging = true;
                    return Result.DRAG_START;
                }
            }
            return Result.CONSUME;
        }
        if (translate && (primary || (action == MotionEvent.ACTION_BUTTON_RELEASE &&
                actionButton == MotionEvent.BUTTON_PRIMARY))) return Result.CONSUME;
        return Result.PASS;
    }
}

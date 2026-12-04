package com.silverwolf.glove;

import android.view.MotionEvent;

final class CapturedMouseGesture {
    enum Result { FORWARD, DROP, MOVE_WITHOUT_BUTTONS, CANCEL, ATTACK, SPRINT }

    private enum State { IDLE, FORWARDED, BLOCKED }

    private static final int WORLD_BUTTONS = MotionEvent.BUTTON_PRIMARY | MotionEvent.BUTTON_SECONDARY;

    private State state = State.IDLE;
    private boolean waitingForUp;
    private int pendingWorldButtons;

    void reset() {
        state = State.IDLE;
        waitingForUp = false;
        pendingWorldButtons = 0;
    }

    Result filter(int action, int buttons, int actionButton, boolean positionTrusted, boolean safePosition) {
        boolean move = action == MotionEvent.ACTION_MOVE || action == MotionEvent.ACTION_HOVER_MOVE;
        if (move && buttons == 0) {
            if (waitingForUp || state == State.BLOCKED) reset();
            return Result.FORWARD;
        }

        if (action == MotionEvent.ACTION_DOWN ||
                (action == MotionEvent.ACTION_BUTTON_PRESS && (state == State.IDLE || waitingForUp))) {
            state = positionTrusted && safePosition ? State.FORWARDED : State.BLOCKED;
            waitingForUp = false;
            pendingWorldButtons = state == State.BLOCKED ? buttons & WORLD_BUTTONS : 0;
        } else if (move && state == State.IDLE) {
            state = State.BLOCKED;
        }

        if (state == State.IDLE) {
            return action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_BUTTON_RELEASE ||
                    action == MotionEvent.ACTION_CANCEL ? Result.DROP : Result.FORWARD;
        }

        Result result = state == State.FORWARDED ? Result.FORWARD
                : move ? Result.MOVE_WITHOUT_BUTTONS : Result.DROP;
        if (state == State.FORWARDED && !safePosition) {
            state = State.BLOCKED;
            result = Result.CANCEL;
        }
        if (state == State.BLOCKED && action == MotionEvent.ACTION_BUTTON_PRESS) {
            pendingWorldButtons |= actionButton & WORLD_BUTTONS;
        }
        int releasedButton = 0;
        if (action == MotionEvent.ACTION_BUTTON_RELEASE) releasedButton = actionButton;
        else if (action == MotionEvent.ACTION_UP && Integer.bitCount(pendingWorldButtons) == 1) {
            releasedButton = pendingWorldButtons;
        }
        if ((pendingWorldButtons & releasedButton) != 0) {
            pendingWorldButtons &= ~releasedButton;
            result = releasedButton == MotionEvent.BUTTON_PRIMARY ? Result.ATTACK : Result.SPRINT;
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) reset();
        else if (action == MotionEvent.ACTION_BUTTON_RELEASE && buttons == 0) waitingForUp = true;
        return result;
    }
}

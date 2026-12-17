package duskis.gui;

import duskis.engine.Action;
import duskis.engine.BrickBreakerEngine;
import duskis.engine.Controller;

/**
 * You play when you press keys; the AI plays when you don't.
 *
 * <p>Pressing left/right takes control straight away. Once no key has been pressed for
 * {@code idleSeconds}, the AI takes over again. At the start of a game the AI is in control
 * until you press something.
 */
public final class AssistController implements Controller {
    private final KeyboardController keyboard;
    private final Controller ai;
    private final long idleSteps;
    private long stepsSinceInput;

    public AssistController(KeyboardController keyboard, Controller ai, double idleSeconds, double dt) {
        this.keyboard = keyboard;
        this.ai = ai;
        this.idleSteps = Math.max(1, Math.round(idleSeconds / dt));
        this.stepsSinceInput = idleSteps;
    }

    public KeyboardController keyboard() {
        return keyboard;
    }

    /** True while the AI is the one moving the paddle. */
    public boolean aiInControl() {
        return stepsSinceInput >= idleSteps;
    }

    @Override
    public Action decide(BrickBreakerEngine game) {
        Action player = keyboard.decide(game);
        if (player != Action.NONE || keyboard.anyKeyHeld()) {
            stepsSinceInput = 0;
            return player;
        }
        if (aiInControl()) {
            return ai.decide(game);
        }
        stepsSinceInput++;
        return Action.NONE;
    }

    @Override
    public void onNewGame() {
        keyboard.onNewGame();
        ai.onNewGame();
    }
}

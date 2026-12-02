package Duskis.sim;

import Duskis.engine.Action;
import Duskis.engine.Ball;
import Duskis.engine.BrickBreakerEngine;
import Duskis.engine.Controller;
import Duskis.engine.Paddle;

import java.util.Random;

/**
 * A simple scripted player: it follows the ball and, on each return, picks a random spot on the
 * paddle to catch it with so the ball sprays around the board. Seeded, so runs are repeatable.
 * Useful as a baseline and for exercising the headless runner before a real AI exists.
 */
public final class TrackingBot implements Controller {
    /** How close (in pixels) the paddle needs to be to its target before it stops moving. */
    private static final double DEAD_ZONE = 4;
    /** Furthest from the centre (as a fraction of half the paddle) the bot will aim. */
    private static final double MAX_AIM = 0.8;

    private final Random random;
    private double aimOffset;
    private boolean ballWasRising;

    public TrackingBot(long seed) {
        this.random = new Random(seed);
    }

    @Override
    public void onNewGame() {
        ballWasRising = false;
        pickNewAim();
    }

    @Override
    public Action decide(BrickBreakerEngine game) {
        Ball ball = game.ball();
        Paddle paddle = game.paddle();

        boolean rising = ball.vy < 0;
        if (ballWasRising && !rising) {
            // Ball just turned around and is coming back down: choose where to catch it.
            pickNewAim();
        }
        ballWasRising = rising;

        double target = ball.x - aimOffset * paddle.width / 2;
        if (target < paddle.x - DEAD_ZONE) {
            return Action.LEFT;
        }
        if (target > paddle.x + DEAD_ZONE) {
            return Action.RIGHT;
        }
        return Action.NONE;
    }

    private void pickNewAim() {
        aimOffset = (random.nextDouble() * 2 - 1) * MAX_AIM;
    }
}

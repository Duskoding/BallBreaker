package duskis.ai;

import duskis.engine.Ball;
import duskis.engine.BrickBreakerEngine;
import duskis.engine.Controller;
import duskis.engine.GameConfig;
import duskis.engine.StepResult;

import java.util.Random;

/**
 * A catching exercise: the paddle starts at a random spot and the ball is dropped from a random
 * spot at a random downward angle (up to 60 degrees from vertical). The drill ends when the ball
 * hits the paddle (caught) or falls past it (missed). No aiming involved.
 */
public final class CatchDrill {
    /** Height the ball is dropped from: below the bricks, well above the paddle. */
    public static final double DROP_Y = 260;
    public static final double MAX_ANGLE = Math.toRadians(60);
    private static final int MAX_STEPS = 2000;

    private final BrickBreakerEngine engine;

    public CatchDrill(BrickBreakerEngine engine) {
        this.engine = engine;
    }

    /** Run one drill. The seed decides the paddle start, drop spot and angle. */
    public boolean caught(Controller player, long seed) {
        return caught(player, new Random(seed));
    }

    /** Run one drill, taking the paddle start, angle and drop spot from {@code random}, in that order. */
    public boolean caught(Controller player, Random random) {
        engine.reset(random.nextLong());
        player.onNewGame();
        GameConfig c = engine.config();
        Ball ball = engine.ball();
        double angle = (random.nextDouble() * 2 - 1) * MAX_ANGLE;
        ball.x = c.ballRadius + random.nextDouble() * (c.width - 2 * c.ballRadius);
        ball.y = DROP_Y;
        ball.vx = c.ballSpeed * Math.sin(angle);
        ball.vy = c.ballSpeed * Math.cos(angle);
        for (int step = 0; step < MAX_STEPS; step++) {
            StepResult r = engine.step(player.decide(engine));
            if (r.paddleHit()) {
                return true;
            }
            if (r.lifeLost()) {
                return false;
            }
        }
        return false;
    }

    /** As an {@link Evaluation}: fitness 100 for a catch, 0 for a miss. */
    public Evaluation evaluate(Controller player, long seed) {
        boolean caught = caught(player, seed);
        return new Evaluation(caught ? 100 : 0, 0, caught ? 1 : 0, caught ? 0 : 1, engine.stepCount(),
                caught ? Evaluation.StopReason.NO_PROGRESS : Evaluation.StopReason.OUT_OF_LIVES);
    }
}

package duskis.ai;

import duskis.engine.BrickBreakerEngine;
import duskis.engine.Controller;
import duskis.engine.GameStatus;
import duskis.engine.StepResult;

/**
 * Plays one full game headlessly and scores it:
 * {@code bricks hit x 100 + paddle hits x 10}.
 *
 * <p>The game stops when it is won, when all lives are lost, or when the ball hits the paddle
 * {@link #MAX_PADDLE_HITS_WITHOUT_BRICK} times in a row without breaking a brick (so a network
 * that just keeps the ball bouncing can't run forever).
 */
public final class FitnessEvaluator {
    public static final int MAX_PADDLE_HITS_WITHOUT_BRICK = 5;

    private final BrickBreakerEngine engine;

    public FitnessEvaluator(BrickBreakerEngine engine) {
        this.engine = engine;
    }

    /** Play one game, starting from the given seed (which decides where the paddle starts). */
    public Evaluation play(Controller controller, long seed) {
        engine.reset(seed);
        controller.onNewGame();

        int bricksHit = 0;
        int paddleHits = 0;
        int paddleHitsSinceBrick = 0;

        while (true) {
            StepResult r = engine.step(controller.decide(engine));
            if (r.bricksBroken() > 0) {
                bricksHit += r.bricksBroken();
                paddleHitsSinceBrick = 0;
            }
            if (r.paddleHit()) {
                paddleHits++;
                paddleHitsSinceBrick++;
            }

            Evaluation.StopReason reason = null;
            if (engine.status() == GameStatus.WON) {
                reason = Evaluation.StopReason.WON;
            } else if (engine.status() == GameStatus.GAME_OVER) {
                reason = Evaluation.StopReason.OUT_OF_LIVES;
            } else if (paddleHitsSinceBrick >= MAX_PADDLE_HITS_WITHOUT_BRICK) {
                reason = Evaluation.StopReason.NO_PROGRESS;
            }
            if (reason != null) {
                int fitness = Evaluation.fitness(bricksHit, paddleHits);
                return new Evaluation(fitness, bricksHit, paddleHits, engine.stepCount(), reason);
            }
        }
    }
}

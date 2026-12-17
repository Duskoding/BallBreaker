package duskis.ai;

import duskis.engine.BrickBreakerEngine;
import duskis.engine.Controller;
import duskis.engine.GameStatus;
import duskis.engine.StepResult;

/**
 * Plays one full game headlessly and scores it with {@link TrainingRules}. With the default
 * rules: {@code bricks hit x 100 + target bricks x 400 + paddle hits x 10}.
 *
 * <p>The game stops when it is won, when all lives are lost, or when the ball hits the paddle
 * {@code maxPaddleHitsWithoutBrick} times in a row (default 5) without breaking a brick, so a
 * network that just keeps the ball bouncing can't run forever.
 */
public final class FitnessEvaluator {
    private final BrickBreakerEngine engine;
    private final TrainingRules rules;

    public FitnessEvaluator(BrickBreakerEngine engine) {
        this(engine, new TrainingRules());
    }

    public FitnessEvaluator(BrickBreakerEngine engine, TrainingRules rules) {
        this.engine = engine;
        this.rules = rules;
    }

    /** Play one game, starting from the given seed (which decides where the paddle starts). */
    public Evaluation play(Controller controller, long seed) {
        engine.reset(seed);
        controller.onNewGame();

        int bricksHit = 0;
        int paddleHits = 0;
        int paddleHitsSinceBrick = 0;
        int livesLost = 0;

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
            if (r.lifeLost()) {
                livesLost++;
            }

            Evaluation.StopReason reason = null;
            if (engine.status() == GameStatus.WON) {
                reason = Evaluation.StopReason.WON;
            } else if (engine.status() == GameStatus.GAME_OVER) {
                reason = Evaluation.StopReason.OUT_OF_LIVES;
            } else if (paddleHitsSinceBrick >= rules.maxPaddleHitsWithoutBrick) {
                reason = Evaluation.StopReason.NO_PROGRESS;
            }
            if (reason != null) {
                int targets = engine.targetsHit();
                int fitness = rules.fitness(bricksHit, paddleHits, livesLost, targets, engine.targetStreakSteps())
                        + (int) Math.round(rules.pointsPerAimCloseness * engine.aimCloseness());
                return new Evaluation(fitness, bricksHit, paddleHits, livesLost, engine.stepCount(), reason, targets);
            }
        }
    }
}

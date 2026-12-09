package duskis.ai;

import duskis.engine.Ball;
import duskis.engine.Brick;
import duskis.engine.BrickBreakerEngine;
import duskis.engine.Controller;
import duskis.engine.GameConfig;
import duskis.engine.StepResult;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * An aiming exercise. The board starts with a random, mostly cleared brick layout (a few columns
 * keep some bricks), the paddle starts at a random spot, and the ball is dropped from a random
 * spot at a random downward angle, like {@link CatchDrill}.
 *
 * <p>The player has to catch the ball, then send it into a brick. The drill ends when the ball
 * hits a brick (success), comes back down to the paddle again, or is missed.
 */
public final class AimDrill {
    /** How a drill went. */
    public enum Outcome {
        MISSED,
        /** Caught, but the return shot didn't hit a brick. */
        CAUGHT,
        /** Caught, and the return shot hit a brick. */
        HIT_BRICK
    }

    private static final int MAX_STEPS = 3000;

    private final BrickBreakerEngine engine;

    public AimDrill(BrickBreakerEngine engine) {
        this.engine = engine;
    }

    /** As an {@link Evaluation}: 100 points for a catch, 300 more if the return shot hits a brick. */
    public Evaluation evaluate(Controller player, long seed) {
        return evaluate(player, seed, 100, 300);
    }

    /** As an {@link Evaluation}: {@code catchPoints} for a catch, {@code hitPoints} more for hitting a brick. */
    public Evaluation evaluate(Controller player, long seed, int catchPoints, int hitPoints) {
        Outcome o = run(player, seed);
        int fitness = o == Outcome.MISSED ? 0 : o == Outcome.CAUGHT ? catchPoints : catchPoints + hitPoints;
        return new Evaluation(fitness, o == Outcome.HIT_BRICK ? 1 : 0, o == Outcome.MISSED ? 0 : 1,
                o == Outcome.MISSED ? 1 : 0, engine.stepCount(), Evaluation.StopReason.NO_PROGRESS);
    }

    public Outcome run(Controller player, long seed) {
        Random random = new Random(seed);
        engine.reset(random.nextLong());
        player.onNewGame();
        clearMostBricks(random);

        GameConfig c = engine.config();
        Ball ball = engine.ball();
        double angle = (random.nextDouble() * 2 - 1) * CatchDrill.MAX_ANGLE;
        ball.x = c.ballRadius + random.nextDouble() * (c.width - 2 * c.ballRadius);
        ball.y = CatchDrill.DROP_Y;
        ball.vx = c.ballSpeed * Math.sin(angle);
        ball.vy = c.ballSpeed * Math.cos(angle);

        boolean caught = false;
        for (int step = 0; step < MAX_STEPS; step++) {
            StepResult r = engine.step(player.decide(engine));
            if (r.lifeLost()) {
                return caught ? Outcome.CAUGHT : Outcome.MISSED;
            }
            if (caught && r.bricksBroken() > 0) {
                return Outcome.HIT_BRICK;
            }
            if (r.paddleHit()) {
                if (caught) {
                    // Came all the way back without hitting anything.
                    return Outcome.CAUGHT;
                }
                caught = true;
            }
        }
        return caught ? Outcome.CAUGHT : Outcome.MISSED;
    }

    /**
     * Keep bricks in only 1-3 random columns, and in each of those only a random number of the
     * lowest rows, so there is something specific to aim at and the layout differs every drill.
     */
    private void clearMostBricks(Random random) {
        int columns = engine.config().brickColumns;
        int keepColumns = 1 + random.nextInt(3);
        List<Integer> order = new ArrayList<>();
        for (int col = 0; col < columns; col++) {
            order.add(col);
        }
        Collections.shuffle(order, random);
        boolean[] keep = new boolean[columns];
        int[] rowsKept = new int[columns];
        for (int i = 0; i < keepColumns; i++) {
            int col = order.get(i);
            keep[col] = true;
            rowsKept[col] = 1 + random.nextInt(engine.config().brickRows);
        }
        int rows = engine.config().brickRows;
        for (Brick b : new ArrayList<>(engine.bricks())) {
            // Rows are numbered from the top; keep the bottom rowsKept rows of a kept column.
            boolean kept = keep[b.column] && b.row >= rows - rowsKept[b.column];
            if (!kept) {
                engine.removeBrick(b);
            }
        }
    }
}

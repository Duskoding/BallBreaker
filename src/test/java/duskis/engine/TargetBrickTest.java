package duskis.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class TargetBrickTest {
    @Test
    void targetIsAlwaysTheLowestBrickInItsColumn() {
        GameConfig full = new GameConfig();
        full.brickChance = 1;
        BrickBreakerEngine engine = new BrickBreakerEngine(full);
        Set<Integer> columns = new HashSet<>();
        for (long seed = 0; seed < 40; seed++) {
            engine.reset(seed);
            Brick t = engine.target();
            assertNotNull(t);
            assertEquals(engine.config().brickRows - 1, t.row, "full board: target is in the bottom row");
            columns.add(t.column);
        }
        assertTrue(columns.size() > 5, "targets should be spread over the columns: " + columns);

        // Clear the bottom two rows of the target's column: the new target must be reachable too.
        engine.reset(3);
        for (Brick b : engine.bricks()) {
            if (b.row >= engine.config().brickRows - 2) {
                engine.removeBrick(b);
            }
        }
        Brick t = engine.target();
        assertEquals(engine.config().brickRows - 3, t.row);
    }

    @Test
    void sameSeedSameTarget() {
        BrickBreakerEngine a = new BrickBreakerEngine();
        BrickBreakerEngine b = new BrickBreakerEngine();
        a.reset(11);
        b.reset(11);
        assertEquals(a.target().column, b.target().column);
    }

    @Test
    void breakingTheTargetScoresExtraAndPicksNewOne() {
        BrickBreakerEngine engine = new BrickBreakerEngine();
        engine.reset(5);
        Brick target = engine.target();
        // Put the ball just under the target, moving up.
        Ball ball = engine.ball();
        ball.x = target.x + target.width / 2;
        ball.y = target.y + target.height + ball.radius + 1;
        ball.vx = 0;
        ball.vy = -engine.config().ballSpeed;
        StepResult r = engine.step(Action.NONE);

        assertEquals(1, r.bricksBroken());
        assertEquals(target.points * engine.config().targetPointsMultiplier, r.pointsGained());
        assertEquals(1, engine.targetsHit());
        assertNotNull(engine.target());
        assertNotSame(target, engine.target());
    }

    @Test
    void ordinaryBricksScoreNormally() {
        BrickBreakerEngine engine = new BrickBreakerEngine();
        engine.reset(5);
        Brick other = null;
        for (Brick b : engine.bricks()) {
            if (b.row == engine.config().brickRows - 1 && b != engine.target()) {
                other = b;
                break;
            }
        }
        Ball ball = engine.ball();
        ball.x = other.x + other.width / 2;
        ball.y = other.y + other.height + ball.radius + 1;
        ball.vx = 0;
        ball.vy = -engine.config().ballSpeed;
        StepResult r = engine.step(Action.NONE);
        assertEquals(other.points, r.pointsGained());
        assertEquals(0, engine.targetsHit());
    }

    @Test
    void targetsCanBeSwitchedOff() {
        GameConfig config = new GameConfig();
        config.targetBrick = false;
        assertNull(new BrickBreakerEngine(config).target());
    }

    @Test
    void targetIsLowestPresentBrickWithRandomLayouts() {
        BrickBreakerEngine engine = new BrickBreakerEngine();
        for (long seed = 0; seed < 40; seed++) {
            engine.reset(seed);
            Brick t = engine.target();
            assertNotNull(t);
            for (Brick b : engine.bricks()) {
                if (b.alive && b.column == t.column) {
                    assertTrue(b.row <= t.row, "no brick below the target in its column");
                }
            }
        }
    }
}

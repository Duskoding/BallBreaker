package duskis.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class BrickBreakerEngineTest {
    private static final double EPS = 1e-9;

    /**
     * Drop the ball straight down onto the paddle and return the bounce angle (degrees).
     * {@code offset} is where it lands: -1 left edge, 0 centre, +1 right edge.
     */
    private static double bounceDegreesAt(double offset) {
        GameConfig config = new GameConfig();
        config.brickRows = 0;
        BrickBreakerEngine engine = new BrickBreakerEngine(config);
        Paddle p = engine.paddle();
        Ball ball = engine.ball();
        ball.x = p.x + offset * p.width / 2;
        ball.y = engine.paddle().y - 40;
        ball.vx = 0;
        ball.vy = config.ballSpeed;
        for (int i = 0; i < 30; i++) {
            if (engine.step(Action.NONE).paddleHit()) {
                return Math.toDegrees(Math.atan2(ball.vx, -ball.vy));
            }
        }
        throw new AssertionError("ball never hit the paddle");
    }

    @Test
    void centreHitGoesStraightUp() {
        assertEquals(0, bounceDegreesAt(0), EPS);
    }

    @Test
    void edgeHitsGoSixtyDegreesBackAcross() {
        assertEquals(-60, bounceDegreesAt(1), EPS);
        assertEquals(60, bounceDegreesAt(-1), EPS);
    }

    @Test
    void halfwayHitGoesThirtyDegrees() {
        assertEquals(-30, bounceDegreesAt(0.5), EPS);
        assertEquals(30, bounceDegreesAt(-0.5), EPS);
    }

    @Test
    void bounceKeepsBallSpeed() {
        GameConfig config = new GameConfig();
        config.brickRows = 0;
        BrickBreakerEngine engine = new BrickBreakerEngine(config);
        Ball ball = engine.ball();
        ball.x = engine.paddle().x + 30;
        ball.y = engine.paddle().y - 40;
        ball.vx = 0;
        ball.vy = config.ballSpeed;
        for (int i = 0; i < 30 && !engine.step(Action.NONE).paddleHit(); i++) {
            // keep stepping
        }
        assertEquals(config.ballSpeed, ball.speed(), 1e-6);
        assertTrue(ball.vy < 0);
    }

    @Test
    void ballStartsMovingImmediately() {
        BrickBreakerEngine engine = new BrickBreakerEngine();
        assertEquals(GameStatus.PLAYING, engine.status());
        assertEquals(engine.paddle().x, engine.ball().x, EPS);
        assertTrue(engine.ball().vy < 0);
        assertEquals(engine.config().ballSpeed, engine.ball().speed(), 1e-9);

        double startY = engine.ball().y;
        engine.step(Action.NONE);
        assertTrue(engine.ball().y < startY, "ball should already be moving up");
    }

    @Test
    void paddleStaysOnScreen() {
        BrickBreakerEngine engine = new BrickBreakerEngine();
        for (int i = 0; i < 500; i++) {
            engine.step(Action.LEFT);
        }
        assertEquals(engine.paddle().width / 2, engine.paddle().x, EPS);
    }

    @Test
    void ballBouncesOffSideWall() {
        GameConfig config = new GameConfig();
        config.brickRows = 0;
        BrickBreakerEngine engine = new BrickBreakerEngine(config);
        Ball ball = engine.ball();
        ball.x = 20;
        ball.y = 300;
        ball.vx = -300;
        ball.vy = -100;
        for (int i = 0; i < 10; i++) {
            engine.step(Action.NONE);
        }
        assertTrue(ball.vx > 0);
    }

    @Test
    void firstServeBreaksBrick() {
        BrickBreakerEngine engine = new BrickBreakerEngine();
        int total = engine.bricksRemaining();
        int broken = 0;
        for (int i = 0; i < 120 && broken == 0; i++) {
            broken += engine.step(Action.NONE).bricksBroken();
        }
        assertEquals(1, broken);
        assertEquals(total - 1, engine.bricksRemaining());
        assertTrue(engine.score() > 0);
        assertTrue(engine.ball().vy > 0, "ball should be heading back down");
    }

    @Test
    void missingTheBallCostsLife() {
        GameConfig config = new GameConfig();
        config.brickRows = 0;
        BrickBreakerEngine engine = new BrickBreakerEngine(config);
        Ball ball = engine.ball();
        ball.x = 20;
        ball.y = engine.paddle().y + 30;
        ball.vx = 0;
        ball.vy = config.ballSpeed;
        StepResult result = null;
        for (int i = 0; i < 60; i++) {
            result = engine.step(Action.NONE);
            if (result.lifeLost()) {
                break;
            }
        }
        assertTrue(result.lifeLost());
        assertEquals(config.startingLives - 1, engine.lives());
        // The next ball is served straight away.
        assertEquals(GameStatus.PLAYING, engine.status());
        assertTrue(engine.ball().vy < 0);
    }

    @Test
    void losingAllLivesEndsTheGame() {
        GameConfig config = new GameConfig();
        config.startingLives = 1;
        BrickBreakerEngine engine = new BrickBreakerEngine(config);
        StepResult result = null;
        // Park the paddle in the corner so the straight-up ball eventually falls past it.
        for (int i = 0; i < 10_000; i++) {
            result = engine.step(Action.LEFT);
            if (result.done()) {
                break;
            }
        }
        assertTrue(result.done());
        assertEquals(GameStatus.GAME_OVER, engine.status());
        assertTrue(engine.step(Action.NONE).done());
    }

    @Test
    void simulationIsDeterministic() {
        Action[] script = {Action.LEFT, Action.RIGHT, Action.NONE};
        BrickBreakerEngine a = new BrickBreakerEngine();
        BrickBreakerEngine b = new BrickBreakerEngine();
        for (int i = 0; i < 5_000; i++) {
            Action act = script[(i * 7 + i / 13) % script.length];
            a.step(act);
            b.step(act);
        }
        assertEquals(a.paddle().x, b.paddle().x);
        assertEquals(a.ball().x, b.ball().x);
        assertEquals(a.ball().y, b.ball().y);
        assertEquals(a.bricksRemaining(), b.bricksRemaining());
        assertEquals(a.score(), b.score());
    }

    @Test
    void trackingBotCanClearTheBoard() {
        BrickBreakerEngine engine = new BrickBreakerEngine();
        Paddle p = engine.paddle();
        Ball ball = engine.ball();
        // Simple bot: aim slightly off-centre so the ball sweeps across the bricks.
        for (int i = 0; i < 200_000 && engine.status() != GameStatus.WON
                && engine.status() != GameStatus.GAME_OVER; i++) {
            double target = ball.x + ((i / 600) % 2 == 0 ? 25 : -25);
            Action act = target < p.x - 4 ? Action.LEFT : target > p.x + 4 ? Action.RIGHT : Action.NONE;
            engine.step(act);
        }
        assertEquals(GameStatus.WON, engine.status(), "bricks left: " + engine.bricksRemaining());
    }

    @Test
    void paddleStartsAtRandomSpotOnScreen() {
        BrickBreakerEngine engine = new BrickBreakerEngine();
        Set<Long> starts = new HashSet<>();
        for (int i = 0; i < 50; i++) {
            engine.reset();
            Paddle p = engine.paddle();
            assertTrue(p.left() >= 0 && p.right() <= engine.config().width, "paddle on screen");
            assertEquals(p.x, engine.ball().x, EPS, "ball serves from the paddle");
            starts.add(Math.round(p.x));
        }
        assertTrue(starts.size() > 40, "starts should vary, got " + starts.size() + " distinct");
    }

    @Test
    void sameSeedSameStart() {
        BrickBreakerEngine a = new BrickBreakerEngine();
        BrickBreakerEngine b = new BrickBreakerEngine();
        a.reset(123);
        b.reset(123);
        assertEquals(a.paddle().x, b.paddle().x);
    }

    @Test
    void consecutiveSeedsGiveSpreadOutStarts() {
        BrickBreakerEngine engine = new BrickBreakerEngine();
        double min = Double.MAX_VALUE;
        double max = -Double.MAX_VALUE;
        for (long seed = 1000; seed < 1020; seed++) {
            engine.reset(seed);
            min = Math.min(min, engine.paddle().x);
            max = Math.max(max, engine.paddle().x);
        }
        assertTrue(max - min > engine.config().width / 2, "starts only spread over " + (max - min) + " px");
    }

    @Test
    void randomStartCanBeTurnedOff() {
        GameConfig config = new GameConfig();
        config.randomPaddleStart = false;
        BrickBreakerEngine engine = new BrickBreakerEngine(config);
        engine.reset(99);
        assertEquals(config.width / 2, engine.paddle().x, EPS);
    }

    @Test
    void serveAngleIsRandomWithinLimit() {
        BrickBreakerEngine engine = new BrickBreakerEngine();
        double max = Math.toRadians(engine.config().maxServeAngleDegrees);
        Set<Long> angles = new HashSet<>();
        for (long seed = 0; seed < 50; seed++) {
            engine.reset(seed);
            Ball ball = engine.ball();
            double angle = Math.atan2(ball.vx, -ball.vy);
            assertTrue(Math.abs(angle) <= max + 1e-9, "serve angle " + Math.toDegrees(angle));
            angles.add(Math.round(Math.toDegrees(angle)));
        }
        assertTrue(angles.size() > 30, "angles should vary, got " + angles.size());
    }

    @Test
    void serveAfterLostLifeIsAlsoRandom() {
        GameConfig config = new GameConfig();
        config.brickRows = 0;
        BrickBreakerEngine engine = new BrickBreakerEngine(config);
        Set<Long> angles = new HashSet<>();
        for (int life = 0; life < 2; life++) {
            // Let the ball fall past by moving away until a life is lost.
            while (!engine.step(engine.ball().x < engine.paddle().x ? Action.RIGHT : Action.LEFT).lifeLost()) {
                assertTrue(engine.stepCount() < 100_000);
            }
            Ball ball = engine.ball();
            angles.add(Math.round(Math.toDegrees(Math.atan2(ball.vx, -ball.vy)) * 1000));
        }
        assertEquals(2, angles.size(), "each new serve gets its own angle");
    }

    @Test
    void randomServeCanBeTurnedOff() {
        GameConfig config = new GameConfig();
        config.randomServeAngle = false;
        BrickBreakerEngine engine = new BrickBreakerEngine(config);
        assertEquals(0, engine.ball().vx, EPS);
        assertTrue(engine.ball().vy < 0);
    }

    @Test
    void layoutKeepsAboutEightyPercentOfBricks() {
        BrickBreakerEngine engine = new BrickBreakerEngine();
        int grid = engine.config().brickRows * engine.config().brickColumns;
        long total = 0;
        Set<Integer> counts = new HashSet<>();
        for (long seed = 0; seed < 200; seed++) {
            engine.reset(seed);
            int n = engine.bricksRemaining();
            assertTrue(n >= 1 && n <= grid);
            total += n;
            counts.add(n);
        }
        double share = total / (200.0 * grid);
        assertTrue(share > 0.75 && share < 0.85, "share kept: " + share);
        assertTrue(counts.size() > 5, "layouts should differ");
    }

    @Test
    void missingBricksLeaveGapsWithoutMovingOrOverlapping() {
        GameConfig fullConfig = new GameConfig();
        fullConfig.brickChance = 1;
        BrickBreakerEngine full = new BrickBreakerEngine(fullConfig);
        BrickBreakerEngine random = new BrickBreakerEngine();
        random.reset(5);
        Set<String> slots = new HashSet<>();
        for (Brick b : random.bricks()) {
            assertTrue(slots.add(b.row + "," + b.column), "one brick per grid slot");
            Brick same = full.bricks().get(b.row * fullConfig.brickColumns + b.column);
            assertEquals(same.x, b.x, EPS);
            assertEquals(same.y, b.y, EPS);
        }
        assertTrue(random.bricks().size() < full.bricks().size(), "some bricks missing");
    }

    @Test
    void sameSeedSameLayout() {
        BrickBreakerEngine a = new BrickBreakerEngine();
        BrickBreakerEngine b = new BrickBreakerEngine();
        a.reset(77);
        b.reset(77);
        assertEquals(a.bricks().size(), b.bricks().size());
        for (int i = 0; i < a.bricks().size(); i++) {
            assertEquals(a.bricks().get(i).row, b.bricks().get(i).row);
            assertEquals(a.bricks().get(i).column, b.bricks().get(i).column);
        }
    }

    @Test
    void neverStartsWithEmptyBoard() {
        GameConfig config = new GameConfig();
        config.brickChance = 0;
        BrickBreakerEngine engine = new BrickBreakerEngine(config);
        for (long seed = 0; seed < 20; seed++) {
            engine.reset(seed);
            assertEquals(1, engine.bricksRemaining());
        }
    }
}

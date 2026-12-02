package Duskis.engine;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class BrickBreakerEngineTest {
    private static final double EPS = 1e-9;

    /** Drop the ball straight down onto the paddle at a given x and return the bounce angle (degrees). */
    private static double bounceDegreesAt(double hitX) {
        GameConfig config = new GameConfig();
        config.brickRows = 0;
        BrickBreakerEngine engine = new BrickBreakerEngine(config);
        engine.step(Action.LAUNCH);
        Ball ball = engine.ball();
        ball.x = hitX;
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
        Paddle p = new BrickBreakerEngine().paddle();
        assertEquals(0, bounceDegreesAt(p.x), EPS);
    }

    @Test
    void edgeHitsGoSixtyDegrees() {
        Paddle p = new BrickBreakerEngine().paddle();
        assertEquals(60, bounceDegreesAt(p.right()), EPS);
        assertEquals(-60, bounceDegreesAt(p.left()), EPS);
    }

    @Test
    void halfwayHitGoesThirtyDegrees() {
        Paddle p = new BrickBreakerEngine().paddle();
        assertEquals(30, bounceDegreesAt(p.x + p.width / 4), EPS);
        assertEquals(-30, bounceDegreesAt(p.x - p.width / 4), EPS);
    }

    @Test
    void bounceKeepsBallSpeed() {
        GameConfig config = new GameConfig();
        config.brickRows = 0;
        BrickBreakerEngine engine = new BrickBreakerEngine(config);
        engine.step(Action.LAUNCH);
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
    void ballWaitsOnPaddleUntilLaunch() {
        BrickBreakerEngine engine = new BrickBreakerEngine();
        engine.step(Action.RIGHT);
        assertEquals(GameStatus.READY, engine.status());
        assertEquals(engine.paddle().x, engine.ball().x, EPS);

        engine.step(Action.LAUNCH);
        assertEquals(GameStatus.PLAYING, engine.status());
        assertEquals(0, engine.ball().vx, EPS);
        assertTrue(engine.ball().vy < 0);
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
        engine.step(Action.LAUNCH);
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
    void launchingStraightUpBreaksABrick() {
        BrickBreakerEngine engine = new BrickBreakerEngine();
        int total = engine.bricksRemaining();
        engine.step(Action.LAUNCH);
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
    void missingTheBallCostsALife() {
        GameConfig config = new GameConfig();
        config.brickRows = 0;
        BrickBreakerEngine engine = new BrickBreakerEngine(config);
        engine.step(Action.LAUNCH);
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
        assertTrue(result.reward() < 0);
        assertEquals(config.startingLives - 1, engine.lives());
        assertEquals(GameStatus.READY, engine.status());
    }

    @Test
    void losingAllLivesEndsTheGame() {
        GameConfig config = new GameConfig();
        config.startingLives = 1;
        BrickBreakerEngine engine = new BrickBreakerEngine(config);
        engine.step(Action.LAUNCH);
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
        assertFalse(engine.step(Action.LAUNCH).reward() != 0);
    }

    @Test
    void simulationIsDeterministic() {
        Action[] script = {Action.LAUNCH, Action.LEFT, Action.RIGHT, Action.NONE};
        BrickBreakerEngine a = new BrickBreakerEngine();
        BrickBreakerEngine b = new BrickBreakerEngine();
        for (int i = 0; i < 5_000; i++) {
            Action act = script[(i * 7 + i / 13) % script.length];
            a.step(act);
            b.step(act);
        }
        assertArrayEquals(a.observation(), b.observation());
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
            Action act;
            if (engine.status() == GameStatus.READY) {
                act = Action.LAUNCH;
            } else {
                double target = ball.x + ((i / 600) % 2 == 0 ? 25 : -25);
                act = target < p.x - 4 ? Action.LEFT : target > p.x + 4 ? Action.RIGHT : Action.NONE;
            }
            engine.step(act);
        }
        assertEquals(GameStatus.WON, engine.status(), "bricks left: " + engine.bricksRemaining());
    }
}

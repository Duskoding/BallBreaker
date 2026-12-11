package duskis.engine;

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
        engine.launch();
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
    void edgeHitsGoSixtyDegreesOutward() {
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
        engine.launch();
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
    void ballWaitsOnPaddleUntilLaunched() {
        BrickBreakerEngine engine = new BrickBreakerEngine();
        assertEquals(GameStatus.SERVING, engine.status());
        assertEquals(engine.paddle().x, engine.ball().x, EPS);
        assertEquals(0, engine.ball().vx, EPS);
        assertEquals(0, engine.ball().vy, EPS);

        engine.step(Action.RIGHT);
        assertEquals(GameStatus.SERVING, engine.status());
        assertEquals(engine.paddle().x, engine.ball().x, EPS);

        double startY = engine.ball().y;
        engine.step(Action.LAUNCH);
        assertEquals(GameStatus.PLAYING, engine.status());
        assertTrue(engine.ball().y < startY, "ball should move up on launch");
        assertTrue(Math.abs(engine.ball().vx) > 0, "serve should launch at a non-zero angle");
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
        engine.launch();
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
        engine.launch();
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
    void verticalCornerGrazeDeflectsInsteadOfTunneling() {
        BrickBreakerEngine engine = new BrickBreakerEngine();
        engine.launch();
        // Clear column 3 so column 4 has an exposed left edge.
        for (Brick b : engine.bricks()) {
            if (b.x < 325) {
                b.alive = false;
            }
        }
        Brick target = engine.bricks().get(5 * 10 + 4);
        Ball ball = engine.ball();
        ball.x = target.x - ball.radius + 1.0;
        ball.y = target.y + target.height + ball.radius + 4.0;
        ball.vx = 0;
        ball.vy = -engine.config().ballSpeed;

        int broken = 0;
        for (int i = 0; i < 10 && broken == 0; i++) {
            broken += engine.step(Action.NONE).bricksBroken();
        }
        assertEquals(1, broken);
        assertTrue(ball.vx < -50, "ball should deflect sideways off the brick corner");
    }

    @Test
    void ballBelowPaddleTopFaceDoesNotTeleportOntoPaddle() {
        GameConfig config = new GameConfig();
        config.brickRows = 0;
        BrickBreakerEngine engine = new BrickBreakerEngine(config);
        engine.launch();
        Paddle p = engine.paddle();
        Ball ball = engine.ball();
        ball.x = p.right() + ball.radius - 1.0;
        ball.y = p.y + 4.0;
        ball.vx = -50;
        ball.vy = config.ballSpeed;

        StepResult result = engine.step(Action.NONE);
        assertFalse(result.paddleHit(), "ball already below paddle top face must not teleport onto top");
    }

    @Test
    void ballSpeedRampsUpAndCapsAtMax() {
        GameConfig config = new GameConfig();
        config.speedGainPerBrick = 100;
        config.maxBallSpeed = 600;
        BrickBreakerEngine engine = new BrickBreakerEngine(config);
        engine.launch();
        double initialSpeed = engine.currentBallSpeed();
        for (int i = 0; i < 600 && engine.bricksRemaining() > config.brickRows * config.brickColumns - 3; i++) {
            engine.movePaddleTo(engine.ball().x);
            engine.step(Action.NONE);
        }
        assertEquals(config.maxBallSpeed, engine.currentBallSpeed(), EPS);
        assertTrue(engine.currentBallSpeed() > initialSpeed);
    }

    @Test
    void minimumVerticalSpeedPreventsHorizontalLoop() {
        GameConfig config = new GameConfig();
        config.brickRows = 0;
        BrickBreakerEngine engine = new BrickBreakerEngine(config);
        engine.launch();
        Ball ball = engine.ball();
        ball.x = 12;
        ball.y = 300;
        ball.vx = -config.ballSpeed;
        ball.vy = -1.0;

        for (int i = 0; i < 5; i++) {
            engine.step(Action.NONE);
        }
        double minExpectedVy = config.ballSpeed * Math.sin(Math.toRadians(config.minVerticalAngleDegrees));
        assertTrue(Math.abs(ball.vy) >= minExpectedVy - 1e-6, "vertical speed should be clamped above minimum");
    }

    @Test
    void missingTheBallCostsLife() {
        GameConfig config = new GameConfig();
        config.brickRows = 0;
        BrickBreakerEngine engine = new BrickBreakerEngine(config);
        engine.launch();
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
        assertEquals(GameStatus.SERVING, engine.status());
        assertEquals(0, engine.ball().vy, EPS);
    }

    @Test
    void losingAllLivesEndsTheGame() {
        GameConfig config = new GameConfig();
        config.startingLives = 1;
        BrickBreakerEngine engine = new BrickBreakerEngine(config);
        engine.launch();
        StepResult result = null;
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
        a.launch();
        b.launch();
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
        for (int i = 0; i < 200_000 && engine.status() != GameStatus.WON
                && engine.status() != GameStatus.GAME_OVER; i++) {
            if (engine.status() == GameStatus.SERVING) {
                engine.step(Action.LAUNCH);
                continue;
            }
            double target = ball.x + ((i / 600) % 2 == 0 ? 25 : -25);
            Action act = target < p.x - 4 ? Action.LEFT : target > p.x + 4 ? Action.RIGHT : Action.NONE;
            engine.step(act);
        }
        assertEquals(GameStatus.WON, engine.status(), "bricks left: " + engine.bricksRemaining());
    }
}

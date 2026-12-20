package duskis.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class LandingAndAimTest {

    /** An engine with no bricks, so the prediction (which ignores bricks) should be exact. */
    private static BrickBreakerEngine emptyBoard() {
        GameConfig config = new GameConfig();
        config.brickRows = 0;
        config.targetBrick = false;
        return new BrickBreakerEngine(config);
    }

    /** Let the ball fly (paddle out of the way where needed) and record x when it reaches paddle height. */
    private static double actualLandingX(BrickBreakerEngine engine) {
        Ball ball = engine.ball();
        double landingY = engine.paddle().y - ball.radius;
        for (int i = 0; i < 10_000; i++) {
            boolean wasAbove = ball.y < landingY || ball.vy < 0;
            double beforeX = ball.x;
            double beforeY = ball.y;
            engine.step(Action.NONE);
            if (wasAbove && ball.vy > 0 && beforeY <= landingY && ball.y >= landingY) {
                // Interpolate within the step.
                double f = (landingY - beforeY) / (ball.y - beforeY);
                return beforeX + f * (ball.x - beforeX);
            }
        }
        throw new AssertionError("ball never reached paddle height");
    }

    @Test
    void predictsStraightDrop() {
        BrickBreakerEngine engine = emptyBoard();
        Ball ball = engine.ball();
        ball.x = 300;
        ball.y = 200;
        ball.vx = 0;
        ball.vy = engine.config().ballSpeed;
        assertEquals(300, engine.predictLandingX(), 1e-9);
    }

    @Test
    void predictsWallBouncesAndCeilingBounce() {
        for (double angleDeg : new double[] {-55, -30, 20, 50}) {
            for (boolean goingUp : new boolean[] {false, true}) {
                BrickBreakerEngine engine = emptyBoard();
                Ball ball = engine.ball();
                double a = Math.toRadians(angleDeg);
                ball.x = 400;
                ball.y = 300;
                ball.vx = engine.config().ballSpeed * Math.sin(a);
                ball.vy = engine.config().ballSpeed * Math.cos(a) * (goingUp ? -1 : 1);
                // Keep the paddle away from where the ball comes down so nothing interferes.
                double predicted = engine.predictLandingX();
                engine.paddle().x = predicted < 400 ? 740 : 60;
                double actual = actualLandingX(engine);
                // The engine moves in small steps and snaps the ball back to the wall on each bounce,
                // so after several bounces the real path drifts a few pixels from the ideal one.
                assertEquals(actual, predicted, 8.0, "angle " + angleDeg + (goingUp ? " up" : " down"));
            }
        }
    }

    @Test
    void shotOnTargetCountsAsFullCloseness() {
        GameConfig config = new GameConfig();
        config.brickChance = 1;
        BrickBreakerEngine engine = new BrickBreakerEngine(config);
        Brick target = engine.target();
        Ball ball = engine.ball();
        // Put the ball just above the paddle centre, heading down, directly under the target.
        engine.paddle().x = target.x + target.width / 2;
        ball.x = engine.paddle().x;
        ball.y = engine.paddle().y - 40;
        ball.vx = 0;
        ball.vy = config.ballSpeed;
        for (int i = 0; i < 400 && target.alive; i++) {
            engine.step(Action.NONE);
        }
        assertTrue(!target.alive, "centre hit goes straight up into the target");
        assertEquals(1, engine.shotsTaken());
        assertEquals(1, engine.shotsOnTarget());
        assertEquals(1.0, engine.aimCloseness(), 1e-9);
    }

    @Test
    void missedShotScoresLessThanOne() {
        GameConfig config = new GameConfig();
        config.brickChance = 1;
        BrickBreakerEngine engine = new BrickBreakerEngine(config);
        Brick target = engine.target();
        Ball ball = engine.ball();
        // Same, but under a column far from the target.
        double x = target.x + target.width / 2 > 400 ? 60 : 740;
        engine.paddle().x = x;
        ball.x = x;
        ball.y = engine.paddle().y - 40;
        ball.vx = 0;
        ball.vy = config.ballSpeed;
        for (int i = 0; i < 400 && engine.shotsTaken() == 0; i++) {
            engine.step(Action.NONE);
        }
        assertEquals(1, engine.shotsTaken());
        assertEquals(0, engine.shotsOnTarget());
        assertTrue(engine.aimCloseness() < 1);
    }
}

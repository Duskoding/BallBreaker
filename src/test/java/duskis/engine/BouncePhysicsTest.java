package duskis.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import org.junit.jupiter.api.Test;

/** Brick corners, the paddle's sweep and the minimum bounce angle. */
class BouncePhysicsTest {

    private static BrickBreakerEngine plainGame() {
        GameConfig config = new GameConfig();
        config.randomPaddleStart = false;
        config.randomServeAngle = false;
        config.brickChance = 1;
        config.targetBrick = false;
        BrickBreakerEngine game = new BrickBreakerEngine(config);
        game.reset(1);
        return game;
    }

    @Test
    void ballGrazingBrickCornerBouncesOff() {
        BrickBreakerEngine game = plainGame();
        Brick only = game.bricks().get(game.bricks().size() / 2);
        for (Brick b : new ArrayList<>(game.bricks())) {
            if (b != only) {
                game.removeBrick(b);
            }
        }
        Ball ball = game.ball();
        // Straight up, just left of the brick: only the edge of the ball catches its corner.
        ball.x = only.x - ball.radius / 2;
        ball.y = only.y + only.height + ball.radius + 2;
        ball.vx = 0;
        ball.vy = -game.config().ballSpeed;
        for (int i = 0; i < 10 && only.alive; i++) {
            game.step(Action.NONE);
        }
        assertFalse(only.alive, "the corner was hit");
        assertTrue(ball.vx < 0, "glanced off to the left");
        assertTrue(ball.vy > 0, "and back down");
        assertEquals(game.config().ballSpeed, ball.speed(), 1e-6);
    }

    @Test
    void paddleCannotJumpSidewaysOntoTheBall() {
        BrickBreakerEngine game = plainGame();
        Paddle paddle = game.paddle();
        Ball ball = game.ball();
        // Just right of the paddle, already level with its top face and falling.
        ball.x = paddle.right() + ball.radius + 6;
        ball.y = paddle.y + 1;
        ball.vx = 0;
        ball.vy = game.config().ballSpeed;
        game.step(Action.RIGHT);
        assertTrue(ball.vy > 0, "the side of the paddle doesn't catch a ball that's already level with it");
    }

    @Test
    void ballNeverBouncesAlmostSideways() {
        BrickBreakerEngine game = plainGame();
        Ball ball = game.ball();
        double speed = game.config().ballSpeed;
        double shallow = Math.toRadians(3);
        ball.x = ball.radius + 1;
        ball.y = game.config().height / 2;
        ball.vx = -speed * Math.cos(shallow);
        ball.vy = -speed * Math.sin(shallow);
        game.step(Action.NONE);
        assertTrue(ball.vx > 0, "bounced off the left wall");
        double angle = Math.toDegrees(Math.asin(Math.abs(ball.vy) / ball.speed()));
        assertEquals(game.config().minVerticalAngleDegrees, angle, 1e-6);
        assertEquals(speed, ball.speed(), 1e-6);
    }
}

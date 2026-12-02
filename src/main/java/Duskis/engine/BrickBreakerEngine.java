package Duskis.engine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Headless brick breaker simulation.
 *
 * <p>The engine knows nothing about drawing or the keyboard: you call {@link #step(Action)} once
 * per frame and it advances the world by one fixed timestep. That makes it deterministic and
 * fast to run without a window, which is what you want when training an AI on it later.
 */
public final class BrickBreakerEngine {
    /** Reward given when the ball falls past the paddle. */
    public static final double LIFE_LOST_REWARD = -10;
    /** Reward given for clearing every brick. */
    public static final double WIN_REWARD = 50;

    private final GameConfig config;
    private final double maxBounceAngle;

    private Paddle paddle;
    private Ball ball;
    private final List<Brick> bricks = new ArrayList<>();
    private int bricksRemaining;
    private int score;
    private int lives;
    private long stepCount;
    private GameStatus status;

    public BrickBreakerEngine() {
        this(new GameConfig());
    }

    public BrickBreakerEngine(GameConfig config) {
        this.config = config;
        this.maxBounceAngle = Math.toRadians(config.maxBounceAngleDegrees);
        reset();
    }

    /** Start a brand new game. */
    public void reset() {
        paddle = new Paddle(config.width / 2, config.paddleY(), config.paddleWidth, config.paddleHeight);
        ball = new Ball(config.ballRadius);
        buildBricks();
        score = 0;
        lives = config.startingLives;
        stepCount = 0;
        placeBallOnPaddle();
    }

    private void buildBricks() {
        bricks.clear();
        double usable = config.width - 2 * config.brickSideMargin;
        double brickWidth = (usable - (config.brickColumns - 1) * config.brickGap) / config.brickColumns;
        for (int row = 0; row < config.brickRows; row++) {
            // Higher rows are worth more.
            int points = (config.brickRows - row) * 10;
            double y = config.brickTopOffset + row * (config.brickHeight + config.brickGap);
            for (int col = 0; col < config.brickColumns; col++) {
                double x = config.brickSideMargin + col * (brickWidth + config.brickGap);
                bricks.add(new Brick(x, y, brickWidth, config.brickHeight, row, points));
            }
        }
        bricksRemaining = bricks.size();
    }

    private void placeBallOnPaddle() {
        status = GameStatus.READY;
        ball.vx = 0;
        ball.vy = 0;
        stickBallToPaddle();
    }

    private void stickBallToPaddle() {
        ball.x = paddle.x;
        ball.y = paddle.y - ball.radius;
    }

    /** Advance the game by one fixed timestep. */
    public StepResult step(Action action) {
        if (status == GameStatus.WON || status == GameStatus.GAME_OVER) {
            return new StepResult(0, 0, 0, false, false, true, status);
        }
        stepCount++;

        movePaddle(action);

        if (status == GameStatus.READY) {
            stickBallToPaddle();
            if (action == Action.LAUNCH) {
                launchBall();
            }
            return new StepResult(0, 0, 0, false, false, false, status);
        }

        return moveBall();
    }

    private void movePaddle(Action action) {
        double dir = action == Action.LEFT ? -1 : action == Action.RIGHT ? 1 : 0;
        paddle.x += dir * config.paddleSpeed * config.dt;
        double half = paddle.width / 2;
        paddle.x = Math.max(half, Math.min(config.width - half, paddle.x));
    }

    private void launchBall() {
        // Launch as if the ball were hit by the centre of the paddle: straight up.
        setVelocityFromAngle(0);
        status = GameStatus.PLAYING;
    }

    private void setVelocityFromAngle(double angleFromVertical) {
        ball.vx = config.ballSpeed * Math.sin(angleFromVertical);
        ball.vy = -config.ballSpeed * Math.cos(angleFromVertical);
    }

    /**
     * Move the ball in small sub-steps so it can never tunnel through a brick or the paddle,
     * even at high speed.
     */
    private StepResult moveBall() {
        double distance = ball.speed() * config.dt;
        int subSteps = Math.max(1, (int) Math.ceil(distance / (ball.radius * 0.5)));
        double subDt = config.dt / subSteps;

        int broken = 0;
        int points = 0;
        boolean paddleHit = false;

        for (int i = 0; i < subSteps; i++) {
            ball.x += ball.vx * subDt;
            ball.y += ball.vy * subDt;

            collideWithWalls();

            Brick hit = collideWithBricks();
            if (hit != null) {
                broken++;
                points += hit.points;
            }

            if (collideWithPaddle()) {
                paddleHit = true;
            }

            if (ball.y - ball.radius > config.height) {
                return loseLife(broken, points, paddleHit);
            }
            if (hit != null && bricksRemaining == 0) {
                status = GameStatus.WON;
                score += points;
                return new StepResult(points + WIN_REWARD, broken, points, paddleHit, false, true, status);
            }
        }

        score += points;
        return new StepResult(points, broken, points, paddleHit, false, false, status);
    }

    private void collideWithWalls() {
        double r = ball.radius;
        if (ball.x - r < 0) {
            ball.x = r;
            ball.vx = Math.abs(ball.vx);
        } else if (ball.x + r > config.width) {
            ball.x = config.width - r;
            ball.vx = -Math.abs(ball.vx);
        }
        if (ball.y - r < 0) {
            ball.y = r;
            ball.vy = Math.abs(ball.vy);
        }
    }

    /** Break at most one brick per sub-step: the one the ball overlaps most deeply. */
    private Brick collideWithBricks() {
        Brick best = null;
        double bestOverlapX = 0;
        double bestOverlapY = 0;
        double bestDepth = 0;
        double r = ball.radius;

        for (Brick b : bricks) {
            if (!b.alive) {
                continue;
            }
            double closestX = Math.max(b.x, Math.min(ball.x, b.x + b.width));
            double closestY = Math.max(b.y, Math.min(ball.y, b.y + b.height));
            double dx = ball.x - closestX;
            double dy = ball.y - closestY;
            if (dx * dx + dy * dy >= r * r) {
                continue;
            }
            // How far the ball's bounding box pushes into the brick on each axis.
            double overlapX = Math.min(ball.x + r - b.x, b.x + b.width - (ball.x - r));
            double overlapY = Math.min(ball.y + r - b.y, b.y + b.height - (ball.y - r));
            double depth = Math.min(overlapX, overlapY);
            if (best == null || depth > bestDepth) {
                best = b;
                bestOverlapX = overlapX;
                bestOverlapY = overlapY;
                bestDepth = depth;
            }
        }

        if (best == null) {
            return null;
        }

        best.alive = false;
        bricksRemaining--;

        // Bounce off whichever face the ball penetrated least: that's the face it came through.
        double brickCenterX = best.x + best.width / 2;
        double brickCenterY = best.y + best.height / 2;
        if (bestOverlapX < bestOverlapY) {
            ball.vx = ball.x < brickCenterX ? -Math.abs(ball.vx) : Math.abs(ball.vx);
        } else {
            ball.vy = ball.y < brickCenterY ? -Math.abs(ball.vy) : Math.abs(ball.vy);
        }
        return best;
    }

    /**
     * The paddle acts as if it were curved: the outgoing direction depends only on where the
     * ball touches it. Centre = straight up, edges = maxBounceAngleDegrees from vertical.
     */
    private boolean collideWithPaddle() {
        if (ball.vy <= 0) {
            return false;
        }
        double r = ball.radius;
        double closestX = Math.max(paddle.left(), Math.min(ball.x, paddle.right()));
        double closestY = Math.max(paddle.y, Math.min(ball.y, paddle.y + paddle.height));
        double dx = ball.x - closestX;
        double dy = ball.y - closestY;
        if (dx * dx + dy * dy >= r * r) {
            return false;
        }
        // Ignore the ball once its centre has dropped below the paddle's top face; it's a miss.
        if (ball.y > paddle.y + paddle.height / 2) {
            return false;
        }

        double offset = paddle.hitOffset(ball.x);
        setVelocityFromAngle(Paddle.bounceAngle(offset, maxBounceAngle));
        ball.y = paddle.y - r;
        return true;
    }

    private StepResult loseLife(int broken, int points, boolean paddleHit) {
        score += points;
        lives--;
        boolean gameOver = lives <= 0;
        if (gameOver) {
            status = GameStatus.GAME_OVER;
        } else {
            placeBallOnPaddle();
        }
        return new StepResult(points + LIFE_LOST_REWARD, broken, points, paddleHit, true, gameOver, status);
    }

    /**
     * A compact numeric snapshot of the game, all values roughly in [-1, 1].
     * Layout: paddleX, ballX, ballY, ballVx, ballVy, ready flag, then one 0/1 per brick.
     * This is what an AI model will look at later.
     */
    public double[] observation() {
        double[] obs = new double[6 + bricks.size()];
        obs[0] = paddle.x / config.width;
        obs[1] = ball.x / config.width;
        obs[2] = ball.y / config.height;
        obs[3] = ball.vx / config.ballSpeed;
        obs[4] = ball.vy / config.ballSpeed;
        obs[5] = status == GameStatus.READY ? 1 : 0;
        for (int i = 0; i < bricks.size(); i++) {
            obs[6 + i] = bricks.get(i).alive ? 1 : 0;
        }
        return obs;
    }

    public GameConfig config() {
        return config;
    }

    public Paddle paddle() {
        return paddle;
    }

    public Ball ball() {
        return ball;
    }

    public List<Brick> bricks() {
        return Collections.unmodifiableList(bricks);
    }

    public int bricksRemaining() {
        return bricksRemaining;
    }

    public int score() {
        return score;
    }

    public int lives() {
        return lives;
    }

    public long stepCount() {
        return stepCount;
    }

    public GameStatus status() {
        return status;
    }
}

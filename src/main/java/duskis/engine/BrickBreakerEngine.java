package duskis.engine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Headless brick breaker simulation.
 *
 * <p>The engine knows nothing about drawing or the keyboard: you call {@link #step(Action)} once
 * per frame and it advances the world by one fixed timestep, so the game plays the same
 * regardless of frame rate.
 */
public final class BrickBreakerEngine {
    private static final int MAX_COMBO_MULTIPLIER = 4;

    private final GameConfig config;
    private final double maxBounceAngle;
    private final double serveAngle;
    private final double minVerticalSin;

    private Paddle paddle;
    private Ball ball;
    private final List<Brick> bricks = new ArrayList<>();
    private int bricksRemaining;
    private int score;
    private int lives;
    private int combo;
    private double currentBallSpeed;
    private int lastMoveDir = 1;
    private long stepCount;
    private GameStatus status;

    public BrickBreakerEngine() {
        this(new GameConfig());
    }

    public BrickBreakerEngine(GameConfig config) {
        this.config = config;
        this.maxBounceAngle = Math.toRadians(config.maxBounceAngleDegrees);
        this.serveAngle = Math.toRadians(config.serveAngleDegrees);
        this.minVerticalSin = Math.sin(Math.toRadians(config.minVerticalAngleDegrees));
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
        lastMoveDir = 1;
        serveBall();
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

    /** Rest the ball on the centre of the paddle until the player launches it. */
    private void serveBall() {
        ball.x = paddle.x;
        ball.y = paddle.y - ball.radius;
        ball.vx = 0;
        ball.vy = 0;
        combo = 0;
        currentBallSpeed = config.ballSpeed;
        status = GameStatus.SERVING;
    }

    /** Launch the ball from the paddle when waiting to serve. */
    public void launch() {
        if (status != GameStatus.SERVING) {
            return;
        }
        double dir = lastMoveDir < 0 ? -1 : 1;
        setVelocityFromAngle(dir * serveAngle);
        status = GameStatus.PLAYING;
    }

    /** Move the paddle directly to a target x-coordinate (e.g. from mouse input). */
    public void movePaddleTo(double targetX) {
        if (status == GameStatus.WON || status == GameStatus.GAME_OVER) {
            return;
        }
        double half = paddle.width / 2;
        double clamped = Math.max(half, Math.min(config.width - half, targetX));
        double delta = clamped - paddle.x;
        if (Math.abs(delta) > 0.5) {
            lastMoveDir = delta < 0 ? -1 : 1;
        }
        paddle.x = clamped;
        if (status == GameStatus.SERVING) {
            ball.x = paddle.x;
            ball.y = paddle.y - ball.radius;
        }
    }

    /** Advance the game by one fixed timestep. */
    public StepResult step(Action action) {
        if (status == GameStatus.WON || status == GameStatus.GAME_OVER) {
            return new StepResult(0, 0, false, false, true, status);
        }
        stepCount++;

        if (status == GameStatus.SERVING) {
            if (action == Action.LAUNCH) {
                launch();
                return moveBall(paddle.x, 0);
            }
            movePaddle(action);
            ball.x = paddle.x;
            ball.y = paddle.y - ball.radius;
            return new StepResult(0, 0, false, false, false, status);
        }

        double oldPaddleX = paddle.x;
        movePaddle(action);
        double paddleDx = paddle.x - oldPaddleX;
        return moveBall(oldPaddleX, paddleDx);
    }

    private void movePaddle(Action action) {
        double dir = action == Action.LEFT ? -1 : action == Action.RIGHT ? 1 : 0;
        if (dir != 0) {
            lastMoveDir = (int) dir;
        }
        paddle.x += dir * config.paddleSpeed * config.dt;
        double half = paddle.width / 2;
        paddle.x = Math.max(half, Math.min(config.width - half, paddle.x));
    }

    private void setVelocityFromAngle(double angleFromVertical) {
        ball.vx = currentBallSpeed * Math.sin(angleFromVertical);
        ball.vy = -currentBallSpeed * Math.cos(angleFromVertical);
    }

    /**
     * Move the ball (and interpolate paddle motion) in small sub-steps so the ball can never
     * tunnel through a brick or the paddle, even at high speed.
     */
    private StepResult moveBall(double startPaddleX, double paddleDx) {
        double distance = ball.speed() * config.dt;
        int subSteps = Math.max(1, (int) Math.ceil(distance / (ball.radius * 0.5)));
        double subDt = config.dt / subSteps;

        int broken = 0;
        int points = 0;
        boolean paddleHit = false;

        for (int i = 0; i < subSteps; i++) {
            paddle.x = startPaddleX + paddleDx * (i + 1) / subSteps;
            ball.x += ball.vx * subDt;
            ball.y += ball.vy * subDt;

            collideWithWalls();

            Brick hit = collideWithBricks();
            if (hit != null) {
                broken++;
                int multiplier = Math.min(MAX_COMBO_MULTIPLIER, Math.max(1, combo));
                points += hit.points * multiplier;
            }

            if (collideWithPaddle()) {
                paddleHit = true;
            }

            if (ball.y - ball.radius > config.height) {
                paddle.x = startPaddleX + paddleDx;
                return loseLife(broken, points, paddleHit);
            }
            if (hit != null && bricksRemaining == 0) {
                paddle.x = startPaddleX + paddleDx;
                status = GameStatus.WON;
                score += points;
                return new StepResult(broken, points, paddleHit, false, true, status);
            }
        }

        score += points;
        return new StepResult(broken, points, paddleHit, false, false, status);
    }

    private void collideWithWalls() {
        double r = ball.radius;
        boolean hitWall = false;
        if (ball.x - r < 0) {
            ball.x = r;
            ball.vx = Math.abs(ball.vx);
            hitWall = true;
        } else if (ball.x + r > config.width) {
            ball.x = config.width - r;
            ball.vx = -Math.abs(ball.vx);
            hitWall = true;
        }
        if (ball.y - r < 0) {
            ball.y = r;
            ball.vy = Math.abs(ball.vy);
            hitWall = true;
        }
        if (hitWall) {
            enforceMinVerticalSpeed();
        }
    }

    /**
     * Break at most one brick per sub-step: the one with deepest circle penetration.
     * Uses the circle-to-rectangle contact normal and separates the ball from the brick
     * so corner grazes deflect cleanly and never tunnel.
     */
    private Brick collideWithBricks() {
        Brick best = null;
        double bestDx = 0;
        double bestDy = 0;
        double bestDistSq = Double.POSITIVE_INFINITY;
        double r = ball.radius;
        double rSq = r * r;

        for (Brick b : bricks) {
            if (!b.alive) {
                continue;
            }
            double closestX = Math.max(b.x, Math.min(ball.x, b.x + b.width));
            double closestY = Math.max(b.y, Math.min(ball.y, b.y + b.height));
            double dx = ball.x - closestX;
            double dy = ball.y - closestY;
            double distSq = dx * dx + dy * dy;
            if (distSq >= rSq) {
                continue;
            }
            if (distSq < bestDistSq) {
                best = b;
                bestDx = dx;
                bestDy = dy;
                bestDistSq = distSq;
            }
        }

        if (best == null) {
            return null;
        }

        best.alive = false;
        bricksRemaining--;
        combo++;
        currentBallSpeed = Math.min(config.maxBallSpeed, currentBallSpeed + config.speedGainPerBrick);

        double dist = Math.sqrt(bestDistSq);
        if (dist > 1e-9) {
            double nx = bestDx / dist;
            double ny = bestDy / dist;
            // Push the ball cleanly outside the brick before reflecting.
            double penetration = r - dist;
            ball.x += nx * penetration;
            ball.y += ny * penetration;

            double dot = ball.vx * nx + ball.vy * ny;
            if (dot < 0) {
                ball.vx -= 2 * dot * nx;
                ball.vy -= 2 * dot * ny;
            }
        } else {
            // Fallback if ball centre somehow ended up inside the brick.
            double overlapX = Math.min(ball.x + r - best.x, best.x + best.width - (ball.x - r));
            double overlapY = Math.min(ball.y + r - best.y, best.y + best.height - (ball.y - r));
            if (overlapX < overlapY && Math.abs(ball.vx) > 1e-9) {
                ball.vx = -ball.vx;
            } else {
                ball.vy = -ball.vy;
            }
        }

        enforceMinVerticalSpeed();
        return best;
    }

    /** Keep ball speed exact and prevent near-horizontal infinite wall-to-wall loops. */
    private void enforceMinVerticalSpeed() {
        double speed = ball.speed();
        if (speed <= 1e-9) {
            return;
        }
        double scale = currentBallSpeed / speed;
        ball.vx *= scale;
        ball.vy *= scale;

        double minVy = currentBallSpeed * minVerticalSin;
        if (Math.abs(ball.vy) < minVy) {
            double signY = ball.vy < 0 ? -1 : 1;
            double signX = ball.vx < 0 ? -1 : 1;
            ball.vy = signY * minVy;
            ball.vx = signX * Math.sqrt(Math.max(0, currentBallSpeed * currentBallSpeed - minVy * minVy));
        }
    }

    /**
     * The paddle acts as if it were convex: the outgoing direction depends on where the ball
     * touches it. Centre = straight up, edges = maxBounceAngleDegrees outward towards the same
     * side.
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
        if (ball.y > paddle.y + 1.0) {
            return false;
        }

        double offset = paddle.hitOffset(ball.x);
        setVelocityFromAngle(Paddle.bounceAngle(offset, maxBounceAngle));
        ball.y = paddle.y - r;
        combo = 0;
        return true;
    }

    private StepResult loseLife(int broken, int points, boolean paddleHit) {
        score += points;
        lives--;
        boolean gameOver = lives <= 0;
        if (gameOver) {
            status = GameStatus.GAME_OVER;
        } else {
            serveBall();
        }
        return new StepResult(broken, points, paddleHit, true, gameOver, status);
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

    public int combo() {
        return combo;
    }

    public double currentBallSpeed() {
        return currentBallSpeed;
    }

    public long stepCount() {
        return stepCount;
    }

    public GameStatus status() {
        return status;
    }
}

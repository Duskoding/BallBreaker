package duskis.engine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.SplittableRandom;

/**
 * Headless brick breaker simulation.
 *
 * <p>The engine knows nothing about drawing or the keyboard: you call {@link #step(Action)} once
 * per frame and it advances the world by one fixed timestep, so the game plays the same
 * regardless of frame rate. The only randomness (paddle start, serve angle, target brick) comes from a seeded
 * {@link Random}, so a game can always be replayed exactly with {@link #reset(long)}.
 */
public final class BrickBreakerEngine {
    private final GameConfig config;
    private final double maxBounceAngle;
    private final Random random;

    private Paddle paddle;
    private Ball ball;
    private final List<Brick> bricks = new ArrayList<>();
    private int bricksRemaining;
    private int score;
    private int lives;
    private long stepCount;
    private int paddleHitsSinceBrick;
    private Brick target;
    private int targetsHit;
    private int targetStreak;
    private int targetStreakSteps;
    private GameStatus status;

    public BrickBreakerEngine() {
        this(new GameConfig());
    }

    public BrickBreakerEngine(GameConfig config) {
        this.config = config;
        this.maxBounceAngle = Math.toRadians(config.maxBounceAngleDegrees);
        this.random = new Random(config.seed);
        reset();
    }

    /** Start a brand new game, carrying on from the engine's random sequence. */
    public void reset() {
        paddle = new Paddle(startingPaddleX(), config.paddleY(), config.paddleWidth, config.paddleHeight);
        ball = new Ball(config.ballRadius);
        buildBricks();
        score = 0;
        lives = config.startingLives;
        stepCount = 0;
        paddleHitsSinceBrick = 0;
        targetsHit = 0;
        targetStreak = 0;
        targetStreakSteps = 0;
        serveBall();
        chooseTarget();
    }

    /** Start a brand new game from a specific seed. The same seed always gives the same game. */
    public void reset(long seed) {
        // java.util.Random gives almost the same first number for nearby seeds (1, 2, 3...),
        // so scramble the seed first to make every seed give an unrelated start.
        random.setSeed(new SplittableRandom(seed).nextLong());
        reset();
    }

    /**
     * Pick a new target: the lowest brick left in a random column (one the ball can reach
     * without going through other bricks). No target if the option is off or no bricks are left.
     */
    private void chooseTarget() {
        target = null;
        if (!config.targetBrick) {
            return;
        }
        Brick[] lowest = new Brick[config.brickColumns];
        for (Brick b : bricks) {
            if (b.alive && (lowest[b.column] == null || b.row > lowest[b.column].row)) {
                lowest[b.column] = b;
            }
        }
        List<Brick> choices = new ArrayList<>();
        for (Brick b : lowest) {
            if (b != null) {
                choices.add(b);
            }
        }
        if (!choices.isEmpty()) {
            target = choices.get(random.nextInt(choices.size()));
        }
    }


    private double startingPaddleX() {
        if (!config.randomPaddleStart) {
            return config.width / 2;
        }
        double half = config.paddleWidth / 2;
        return half + random.nextDouble() * (config.width - config.paddleWidth);
    }

    private void buildBricks() {
        bricks.clear();
        List<Brick> skipped = new ArrayList<>();
        double usable = config.width - 2 * config.brickSideMargin;
        double brickWidth = (usable - (config.brickColumns - 1) * config.brickGap) / config.brickColumns;
        for (int row = 0; row < config.brickRows; row++) {
            // Higher rows are worth more.
            int points = (config.brickRows - row) * 10;
            double y = config.brickTopOffset + row * (config.brickHeight + config.brickGap);
            for (int col = 0; col < config.brickColumns; col++) {
                double x = config.brickSideMargin + col * (brickWidth + config.brickGap);
                Brick brick = new Brick(x, y, brickWidth, config.brickHeight, row, col, points);
                // With a full board (brickChance 1) no random numbers are drawn, so games
                // replay exactly as they did before random layouts existed.
                if (config.brickChance >= 1 || random.nextDouble() < config.brickChance) {
                    bricks.add(brick);
                } else {
                    skipped.add(brick);
                }
            }
        }
        if (bricks.isEmpty() && !skipped.isEmpty()) {
            // Never start with an empty board.
            bricks.add(skipped.get(random.nextInt(skipped.size())));
        }
        bricksRemaining = bricks.size();
    }

    /** Put the ball on the centre of the paddle and serve it right away (straight up, or at a random angle). */
    private void serveBall() {
        ball.x = paddle.x;
        ball.y = paddle.y - ball.radius;
        double angle = 0;
        if (config.randomServeAngle) {
            angle = (random.nextDouble() * 2 - 1) * Math.toRadians(config.maxServeAngleDegrees);
        }
        setVelocityFromAngle(angle);
        status = GameStatus.PLAYING;
    }

    /** Advance the game by one fixed timestep. */
    public StepResult step(Action action) {
        if (isOver()) {
            return new StepResult(0, 0, false, false, true, status);
        }
        stepCount++;

        movePaddle(action);
        return moveBall();
    }

    private void movePaddle(Action action) {
        double dir = action == Action.LEFT ? -1 : action == Action.RIGHT ? 1 : 0;
        paddle.x += dir * config.paddleSpeed * config.dt;
        double half = paddle.width / 2;
        paddle.x = Math.max(half, Math.min(config.width - half, paddle.x));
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
                paddleHitsSinceBrick = 0;
                points += hit.points;
                if (hit == target) {
                    points += hit.points * (config.targetPointsMultiplier - 1);
                    targetsHit++;
                    targetStreak++;
                    // Every target after the first in a row adds one streak step to the bonus.
                    targetStreakSteps += targetStreak - 1;
                    points += config.targetStreakBonus * (targetStreak - 1);
                    chooseTarget();
                } else {
                    targetStreak = 0;
                }
            }

            if (collideWithPaddle()) {
                paddleHit = true;
                paddleHitsSinceBrick++;
            }

            if (ball.y - ball.radius > config.height) {
                return loseLife(broken, points, paddleHit);
            }
            if (hit != null && bricksRemaining == 0) {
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
     * The paddle acts as if it were concave: the outgoing direction depends only on where the
     * ball touches it. Centre = straight up, edges = maxBounceAngleDegrees from vertical,
     * angled back across towards the opposite side.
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
        targetStreak = 0;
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

    /**
     * Remove a brick without the ball hitting it (no points), e.g. to set up a practice layout.
     * Does nothing if it is already gone.
     */
    public void removeBrick(Brick brick) {
        if (brick.alive && bricks.contains(brick)) {
            brick.alive = false;
            bricksRemaining--;
            if (brick == target) {
                chooseTarget();
            }
        }
    }

    /** The brick worth extra points right now, or null if there is none. */
    public Brick target() {
        return target;
    }

    /** Target bricks hit in a row right now (reset by breaking any other brick or losing a ball). */
    public int targetStreak() {
        return targetStreak;
    }

    /**
     * Streak steps earned so far this game: the sum of (streak - 1) over every target hit, so
     * 3 targets in a row give 0 + 1 + 2 = 3. Used to add a streak bonus to the training fitness.
     */
    public int targetStreakSteps() {
        return targetStreakSteps;
    }

    /** Target bricks broken so far this game. */
    public int targetsHit() {
        return targetsHit;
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

    /** How many times the ball has hit the paddle since a brick was last broken. */
    public int paddleHitsSinceBrick() {
        return paddleHitsSinceBrick;
    }

    /** Number of bricks still standing in the given column. */
    public int bricksLeftInColumn(int column) {
        int count = 0;
        for (Brick b : bricks) {
            if (b.alive && b.column == column) {
                count++;
            }
        }
        return count;
    }

    public long stepCount() {
        return stepCount;
    }

    public GameStatus status() {
        return status;
    }

    /** True once the game is won or lost; {@link #step(Action)} does nothing after this. */
    public boolean isOver() {
        return status == GameStatus.WON || status == GameStatus.GAME_OVER;
    }

    /** Number of bricks the game started with. */
    public int totalBricks() {
        return bricks.size();
    }
}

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
    /** A shot that passes this far (pixels) or more from the target scores 0 closeness. */
    public static final double AIM_CLOSENESS_RANGE = 200;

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
    private double paddleVelocity;
    private Brick target;
    private int targetsHit;
    private int targetStreak;
    private int targetStreakSteps;
    /** Aim tracking: true while a return shot is in flight (from a paddle hit until it ends). */
    private boolean shotInFlight;
    private double shotClosest;
    private double aimCloseness;
    private int shotsTaken;
    private int shotsOnTarget;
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
        paddleVelocity = 0;
        targetsHit = 0;
        targetStreak = 0;
        targetStreakSteps = 0;
        shotInFlight = false;
        aimCloseness = 0;
        shotsTaken = 0;
        shotsOnTarget = 0;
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

        double startX = paddle.x;
        movePaddle(action);
        double endX = paddle.x;
        return moveBall(startX, endX);
    }

    /**
     * Move the paddle. It speeds up over the first few frames of a move (see
     * {@link GameConfig#paddleAcceleration}) and stops dead on NONE, on a change of direction, or
     * at a wall. So holding a direction covers ground quickly, and a single tap moves it only a
     * pixel or two, which lets it stop exactly where it should.
     */
    private void movePaddle(Action action) {
        int dir = action == Action.LEFT ? -1 : action == Action.RIGHT ? 1 : 0;
        if (dir == 0 || Math.signum(paddleVelocity) == -dir) {
            paddleVelocity = 0;
        }
        if (dir != 0) {
            paddleVelocity = dir * nextPaddleSpeed(Math.abs(paddleVelocity));
        }
        paddle.x += paddleVelocity * config.dt;
        double half = paddle.width / 2;
        double clamped = Math.max(half, Math.min(config.width - half, paddle.x));
        if (clamped != paddle.x) {
            paddle.x = clamped;
            paddleVelocity = 0;
        }
    }

    /** The paddle's speed after one more frame of pushing, starting from {@code speed}. */
    public double nextPaddleSpeed(double speed) {
        if (config.paddleAcceleration <= 0) {
            return config.paddleSpeed;
        }
        return Math.min(config.paddleSpeed, speed + config.paddleAcceleration * config.dt);
    }

    /** The paddle's current velocity in pixels per second (negative = moving left). */
    public double paddleVelocity() {
        return paddleVelocity;
    }

    private void setVelocityFromAngle(double angleFromVertical) {
        ball.vx = config.ballSpeed * Math.sin(angleFromVertical);
        ball.vy = -config.ballSpeed * Math.cos(angleFromVertical);
    }

    /**
     * Move the ball in small sub-steps so it can never tunnel through a brick or the paddle,
     * even at high speed. The paddle moves from {@code startX} to {@code endX} in the same
     * sub-steps, so it can't jump sideways onto a ball it would otherwise have missed.
     */
    private StepResult moveBall(double startX, double endX) {
        double distance = ball.speed() * config.dt;
        int subSteps = Math.max(1, (int) Math.ceil(distance / (ball.radius * 0.5)));
        double subDt = config.dt / subSteps;

        int broken = 0;
        int points = 0;
        boolean paddleHit = false;

        for (int i = 0; i < subSteps; i++) {
            paddle.x = startX + (endX - startX) * (i + 1) / subSteps;
            ball.x += ball.vx * subDt;
            ball.y += ball.vy * subDt;

            collideWithWalls();

            Brick hit = collideWithBricks();
            trackShot(hit);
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
                endShot(false);
                shotInFlight = target != null;
                shotClosest = Double.MAX_VALUE;
            }

            if (ball.y - ball.radius > config.height) {
                paddle.x = endX;
                endShot(false);
                return loseLife(broken, points, paddleHit);
            }
            if (hit != null && bricksRemaining == 0) {
                paddle.x = endX;
                status = GameStatus.WON;
                score += points;
                return new StepResult(broken, points, paddleHit, false, true, status);
            }
        }

        score += points;
        return new StepResult(broken, points, paddleHit, false, false, status);
    }

    /**
     * Follow the current return shot: how close the ball gets to the target. A shot ends when it
     * breaks a brick (on target or not), when the ball comes back to the paddle, or when it's lost.
     * Called before the target changes, so a hit is measured against the brick it was aimed at.
     */
    private void trackShot(Brick hit) {
        if (!shotInFlight) {
            return;
        }
        if (target != null) {
            double dx = ball.x - (target.x + target.width / 2);
            double dy = ball.y - (target.y + target.height / 2);
            shotClosest = Math.min(shotClosest, Math.hypot(dx, dy));
        }
        if (hit != null) {
            endShot(hit == target);
        }
    }

    private void endShot(boolean onTarget) {
        if (!shotInFlight) {
            return;
        }
        shotInFlight = false;
        shotsTaken++;
        if (onTarget) {
            shotsOnTarget++;
            aimCloseness += 1;
        } else {
            aimCloseness += Math.max(0, 1 - shotClosest / AIM_CLOSENESS_RANGE);
        }
    }

    /**
     * Where the ball will next reach the paddle's height (x, in pixels), following its path with
     * bounces off the side walls and the ceiling. Bricks are ignored, so it's exact when nothing
     * is in the way. Used as an input so a network doesn't have to work this out itself.
     */
    public double predictLandingX() {
        double r = ball.radius;
        double landingY = paddle.y - r;
        double distanceDown;
        if (ball.vy > 0) {
            distanceDown = Math.max(0, landingY - ball.y);
        } else {
            // Up to the ceiling, then all the way down.
            distanceDown = Math.max(0, ball.y - r) + (landingY - r);
        }
        double time = ball.vy == 0 ? 0 : distanceDown / Math.abs(ball.vy);
        double x = ball.x + ball.vx * time;
        // Fold the straight-line x back into the court, reflecting off the side walls.
        double span = config.width - 2 * r;
        double t = (x - r) % (2 * span);
        if (t < 0) {
            t += 2 * span;
        }
        return r + (t <= span ? t : 2 * span - t);
    }

    /**
     * Total aim score so far this game: for every return shot, 1 if it hit the target, otherwise
     * 1 - (closest distance to the target / {@link #AIM_CLOSENESS_RANGE}), floored at 0.
     */
    public double aimCloseness() {
        return aimCloseness;
    }

    /** Return shots finished so far this game (only counted while there is a target). */
    public int shotsTaken() {
        return shotsTaken;
    }

    /** Return shots that hit the target so far this game. */
    public int shotsOnTarget() {
        return shotsOnTarget;
    }

    private void collideWithWalls() {
        double r = ball.radius;
        boolean bounced = false;
        if (ball.x - r < 0) {
            ball.x = r;
            ball.vx = Math.abs(ball.vx);
            bounced = true;
        } else if (ball.x + r > config.width) {
            ball.x = config.width - r;
            ball.vx = -Math.abs(ball.vx);
            bounced = true;
        }
        if (ball.y - r < 0) {
            bounced = true;
            ball.y = r;
            ball.vy = Math.abs(ball.vy);
        }
        if (bounced) {
            keepSteepEnough();
        }
    }

    /**
     * Stop the ball travelling almost sideways, where it could bounce from wall to wall for a
     * very long time: its angle from horizontal is kept at least
     * {@link GameConfig#minVerticalAngleDegrees}. The speed doesn't change.
     */
    private void keepSteepEnough() {
        double speed = ball.speed();
        double minVy = speed * Math.sin(Math.toRadians(config.minVerticalAngleDegrees));
        if (speed == 0 || Math.abs(ball.vy) >= minVy) {
            return;
        }
        ball.vy = ball.vy < 0 ? -minVy : minVy;
        ball.vx = Math.copySign(Math.sqrt(speed * speed - minVy * minVy), ball.vx);
    }

    /**
     * Break at most one brick per sub-step: the one whose surface is closest to the ball's centre.
     * The ball bounces off the surface where it touches (a corner counts as a rounded surface). If
     * it touches two bricks at once, at the seam between them, it bounces off their combined
     * surface (flat across the seam), not off one brick's corner. It is pushed back out of every
     * brick it touches so it can't touch the same spot twice.
     */
    private Brick collideWithBricks() {
        Brick best = null;
        double bestDistSq = Double.MAX_VALUE;
        double normalX = 0;
        double normalY = 0;
        double pushX = 0;
        double pushY = 0;
        double r = ball.radius;
        List<Brick> inside = new ArrayList<>();

        for (Brick b : bricks) {
            if (!b.alive) {
                continue;
            }
            double closestX = Math.max(b.x, Math.min(ball.x, b.x + b.width));
            double closestY = Math.max(b.y, Math.min(ball.y, b.y + b.height));
            double dx = ball.x - closestX;
            double dy = ball.y - closestY;
            double distSq = dx * dx + dy * dy;
            if (distSq >= r * r) {
                continue;
            }
            if (distSq < bestDistSq) {
                best = b;
                bestDistSq = distSq;
            }
            double dist = Math.sqrt(distSq);
            if (dist > 1e-9) {
                normalX += dx / dist;
                normalY += dy / dist;
                // Push the ball back out of this brick along its own surface normal (after every
                // contact has been found, so moving out of one doesn't hide another).
                pushX += dx / dist * (r - dist);
                pushY += dy / dist * (r - dist);
            } else {
                inside.add(b);
            }
        }
        ball.x += pushX;
        ball.y += pushY;

        if (best == null) {
            return null;
        }

        best.alive = false;
        bricksRemaining--;

        double length = Math.hypot(normalX, normalY);
        if (length > 1e-9) {
            double nx = normalX / length;
            double ny = normalY / length;
            double along = ball.vx * nx + ball.vy * ny;
            if (along < 0) {
                ball.vx -= 2 * along * nx;
                ball.vy -= 2 * along * ny;
            }
        } else {
            // The centre is inside a brick (only possible if it was placed there): bounce off
            // whichever face the ball penetrated least.
            Brick b = inside.isEmpty() ? best : inside.get(0);
            double overlapX = Math.min(ball.x + r - b.x, b.x + b.width - (ball.x - r));
            double overlapY = Math.min(ball.y + r - b.y, b.y + b.height - (ball.y - r));
            if (overlapX < overlapY) {
                ball.vx = -ball.vx;
            } else {
                ball.vy = -ball.vy;
            }
        }
        keepSteepEnough();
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

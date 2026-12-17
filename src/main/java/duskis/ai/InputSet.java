package duskis.ai;

import duskis.engine.Ball;
import duskis.engine.Brick;
import duskis.engine.BrickBreakerEngine;
import duskis.engine.GameConfig;
import duskis.engine.Paddle;
import org.neuroph.core.NeuralNetwork;

/**
 * Which numbers the network sees each step. {@link #BASIC} is the original 6 inputs; the others
 * add extra information on top, for experiments.
 */
public enum InputSet {
    /** Ball x, ball y, paddle x, paddle y, ball vx, ball vy. */
    BASIC(false, false, false, false, false),
    /** BASIC plus paddle hits since the last brick was broken (lets it notice it's stuck). */
    HITS_SINCE_BRICK(true, false, false, false, false),
    /**
     * BASIC plus, for each column, how much of it has been cleared (0 = full, 1 = empty), so it
     * can see where bricks are. A full board gives all zeros, so these inputs don't disturb the
     * network until bricks start disappearing.
     */
    BRICK_COLUMNS(false, true, false, false, false),
    /** BASIC plus both of the above. */
    HITS_AND_COLUMNS(true, true, false, false, false),
    /**
     * BASIC plus where the target brick is (its centre x and y, scaled like the ball), so the
     * network can learn to aim at it. With target bricks switched off, the lowest brick in the
     * column nearest the ball stands in (see {@link #nearestReachableBrick}).
     */
    TARGET(false, false, true, false, false),
    /**
     * TARGET plus where the ball will next reach the paddle's height (predicted by the engine,
     * with wall and ceiling bounces), so the network only has to choose where to catch it.
     */
    TARGET_LANDING(false, false, true, true, false),
    /**
     * TARGET_LANDING plus the paddle's own speed (it speeds up over a few frames, so where it will
     * be next depends on how fast it is already going).
     */
    TARGET_LANDING_MOTION(false, false, true, true, true),
    /**
     * Only 3 inputs: ball x, paddle x, and the paddle's bounce angle at the ball (where the ball is
     * above the concave paddle decides the angle it would leave at: 0 in the centre, +/-1 = +/-60
     * degrees at the edges). No height, speed or target.
     */
    PADDLE_ANGLE(3, true),
    /**
     * PADDLE_ANGLE plus the angle to the target brick, measured from the ball's x at paddle height,
     * on the same scale (1 = 60 degrees). When the two angles match as the ball lands, the shot
     * goes at the target.
     */
    PADDLE_TARGET_ANGLES(4, true),
    /**
     * 3 inputs for aiming: ball x, paddle x, and the angle to the target brick (as in
     * PADDLE_TARGET_ANGLES). The paddle's bounce angle isn't given: it follows from ball x and
     * paddle x, so the network can work it out itself.
     */
    BALL_PADDLE_TARGET(3, false),
    /**
     * 3 inputs for aiming: ball x, the paddle's bounce angle at the ball, and the angle to the
     * target. Paddle x isn't given: what matters about it is the bounce angle. Moving until the two
     * angles match aims the shot at the target.
     */
    BALL_TWO_ANGLES(3, true, false),
    /**
     * The teacher's 3 inputs: ball x, paddle x, and the angle from the middle of the paddle's top
     * to the ball (0 = straight above, +/-1 = level with the paddle, to the right/left). With the
     * two x values, the angle also tells how high the ball is.
     */
    PADDLE_TO_BALL(3, "ball"),
    /**
     * The teacher's 3 inputs: ball x, paddle x, and the angle from the middle of the paddle's top
     * to the target brick (0 = straight above, scaled so 1 = 60 degrees to the right).
     */
    PADDLE_TO_TARGET(3, "target"),
    /**
     * Only raw game state, nothing worked out for the network: ball x, ball y, ball vx, ball vy,
     * paddle x, paddle velocity, target x, target y. (No paddle y: it never changes.) Has the same
     * count as TARGET, so networks with it carry the set's name as their label.
     */
    RAW_TARGET(true),
    /**
     * TARGET plus a light hint in the landing slot: where the ball would reach the paddle's height
     * in a straight line, ignoring the side walls ({@link NeuralController#straightLineX}). The
     * network works out wall bounces itself. Networks faded from TARGET_LANDING end up here.
     */
    TARGET_LINE(false, false, true, true, false),
    /** TARGET with the ball's x repeated in the landing slot (a TARGET_LANDING network with the hint faded out). */
    TARGET_BALL_X(false, false, true, true, false),
    /**
     * RAW_TARGET plus the straight-line guess: ball x, ball y, ball vx, ball vy, paddle x,
     * paddle speed, target x, target y, straight-line x. Only game state and one light hint.
     */
    RAW_LINE(true);

    private static final int RAW_COUNT = 8;
    /** Number of stand-in hints a raw set adds after its 8 inputs. */
    private static final int RAW_LINE_EXTRA = 1;

    private static final int BASIC_COUNT = 6;

    private final boolean hits;
    private final boolean columns;
    private final boolean target;
    private final boolean landing;
    private final boolean motion;
    /** 0 for the sets built on the 6 basic inputs; otherwise the size of an angle-only set. */
    private final int angleInputs;
    /** For angle-only sets: whether the paddle's bounce angle at the ball is one of the inputs. */
    private final boolean bounceAngle;
    /** For angle-only sets: whether paddle x is one of the inputs. */
    private final boolean paddleX;
    /** For the teacher's sets: the angle from the paddle to the ball. */
    private final boolean paddleToBall;
    /** For the teacher's sets: the angle from the paddle to the target brick. */
    private final boolean paddleToTarget;

    InputSet(boolean hits, boolean columns, boolean target, boolean landing, boolean motion) {
        this.hits = hits;
        this.columns = columns;
        this.target = target;
        this.landing = landing;
        this.motion = motion;
        this.angleInputs = 0;
        this.bounceAngle = false;
        this.paddleX = false;
        this.paddleToBall = false;
        this.paddleToTarget = false;
        this.raw = false;
    }

    /** Whether this is {@link #RAW_TARGET}'s layout. */
    private final boolean raw;

    InputSet(boolean raw) {
        this.hits = false;
        this.columns = false;
        this.target = false;
        this.landing = false;
        this.motion = false;
        this.angleInputs = 0;
        this.bounceAngle = false;
        this.paddleX = false;
        this.paddleToBall = false;
        this.paddleToTarget = false;
        this.raw = raw;
    }

    InputSet(int angleInputs, boolean bounceAngle) {
        this(angleInputs, bounceAngle, true);
    }

    /** The teacher's sets: ball x, paddle x, and the angle from the paddle to the ball or the target. */
    InputSet(int angleInputs, String angleTo) {
        this.hits = false;
        this.columns = false;
        this.target = false;
        this.landing = false;
        this.motion = false;
        this.angleInputs = angleInputs;
        this.bounceAngle = false;
        this.paddleX = true;
        this.paddleToBall = angleTo.equals("ball");
        this.paddleToTarget = angleTo.equals("target");
        this.raw = false;
    }

    InputSet(int angleInputs, boolean bounceAngle, boolean paddleX) {
        this.hits = false;
        this.columns = false;
        this.target = false;
        this.landing = false;
        this.motion = false;
        this.angleInputs = angleInputs;
        this.bounceAngle = bounceAngle;
        this.paddleX = paddleX;
        this.paddleToBall = false;
        this.paddleToTarget = false;
        this.raw = false;
    }

    /** Whether this set's landing slot holds the engine's real prediction. */
    public boolean hasRealLanding() {
        return landing && this != TARGET_LINE && this != TARGET_BALL_X;
    }

    /** Position of the "landing x" input, or -1 if this set has none. */
    public int landingIndex(GameConfig config) {
        if (!landing) {
            return -1;
        }
        return BASIC_COUNT + (hits ? 1 : 0) + (columns ? config.brickColumns : 0) + (target ? 2 : 0);
    }

    public int size(GameConfig config) {
        if (raw) {
            return RAW_COUNT + (this == RAW_LINE ? RAW_LINE_EXTRA : 0);
        }
        if (angleInputs > 0) {
            return angleInputs;
        }
        return BASIC_COUNT + (hits ? 1 : 0) + (columns ? config.brickColumns : 0) + (target ? 2 : 0)
                + (landing ? 1 : 0) + (motion ? 1 : 0);
    }

    /**
     * The input set a network was built for: the one named by its label (networks made by
     * {@link NetworkFactory} carry it), or else the first set with as many inputs as it has.
     */
    public static InputSet forNetwork(org.neuroph.core.NeuralNetwork<?> network, GameConfig config) {
        String label = network.getLabel();
        for (InputSet set : values()) {
            if (set.name().equals(label) && set.size(config) == network.getInputsCount()) {
                return set;
            }
        }
        return forInputCount(network.getInputsCount(), config);
    }

    /** The input set a network with this many inputs was built for. */
    public static InputSet forInputCount(int count, GameConfig config) {
        for (InputSet set : values()) {
            if (set.size(config) == count) {
                return set;
            }
        }
        throw new IllegalArgumentException("no input set has " + count + " inputs");
    }

    /** A short name for each input, in the same order as {@link #fill}. */
    public String[] labels(GameConfig config) {
        String[] out = new String[size(config)];
        if (raw) {
            String[] names = {"ball x", "ball y", "ball vx", "ball vy", "paddle x", "paddle vx",
                "target x", "target y", "line x"};
            return java.util.Arrays.copyOf(names, size(config));
        }
        if (angleInputs > 0) {
            int i = 0;
            out[i++] = "ball x";
            if (paddleX) {
                out[i++] = "paddle x";
            }
            if (bounceAngle) {
                out[i++] = "paddle angle";
            }
            if (paddleToBall) {
                out[i++] = "angle to ball";
            }
            if (paddleToTarget) {
                out[i++] = "target angle";
            }
            if (i < angleInputs) {
                out[i] = "target angle";
            }
            return out;
        }
        int i = 0;
        out[i++] = "ball x";
        out[i++] = "ball y";
        out[i++] = "paddle x";
        out[i++] = "paddle y";
        out[i++] = "ball vx";
        out[i++] = "ball vy";
        if (hits) {
            out[i++] = "hits w/o brick";
        }
        if (columns) {
            for (int col = 0; col < config.brickColumns; col++) {
                out[i++] = "col " + col + " cleared";
            }
        }
        if (target) {
            out[i++] = "target x";
            out[i++] = "target y";
        }
        if (landing) {
            out[i++] = this == TARGET_LINE ? "line x" : this == TARGET_BALL_X ? "ball x (again)" : "landing x";
        }
        if (motion) {
            out[i++] = "paddle vx";
        }
        return out;
    }

    /** Fill {@code out} (length {@link #size}) with this step's inputs, each scaled to about -1..1. */
    public void fill(BrickBreakerEngine game, double[] out) {
        if (raw) {
            fillRaw(game, out);
            if (this == RAW_LINE) {
                out[RAW_COUNT] = NeuralController.straightLineX(game);
            }
            return;
        }
        if (angleInputs > 0) {
            fillAngles(game, out);
            return;
        }
        GameConfig c = game.config();
        Ball ball = game.ball();
        Paddle paddle = game.paddle();
        int i = 0;
        out[i++] = ball.x / c.width;
        out[i++] = ball.y / c.height;
        out[i++] = paddle.x / c.width;
        out[i++] = paddle.y / c.height;
        out[i++] = ball.vx / c.ballSpeed;
        out[i++] = ball.vy / c.ballSpeed;
        if (hits) {
            out[i++] = Math.min(game.paddleHitsSinceBrick(), 10) / 10.0;
        }
        if (columns) {
            for (int col = 0; col < c.brickColumns; col++) {
                out[i++] = 1.0 - game.bricksLeftInColumn(col) / (double) Math.max(1, c.brickRows);
            }
        }
        if (target) {
            Brick t = game.target() != null ? game.target() : nearestReachableBrick(game);
            out[i++] = t == null ? 0 : (t.x + t.width / 2) / c.width;
            out[i++] = t == null ? 0 : (t.y + t.height / 2) / c.height;
        }
        if (landing) {
            out[i++] = this == TARGET_LINE ? NeuralController.straightLineX(game)
                    : this == TARGET_BALL_X ? ball.x / c.width
                    : game.predictLandingX() / c.width;
        }
        if (motion) {
            out[i++] = game.paddleVelocity() / c.paddleSpeed;
        }
    }

    private void fillAngles(BrickBreakerEngine game, double[] out) {
        GameConfig c = game.config();
        Ball ball = game.ball();
        Paddle paddle = game.paddle();
        final double maxAngle = Math.toRadians(c.maxBounceAngleDegrees);
        int i = 0;
        out[i++] = ball.x / c.width;
        if (paddleX) {
            out[i++] = paddle.x / c.width;
        }
        if (paddleToBall) {
            double dx = ball.x - paddle.x;
            double dy = paddle.y - ball.y;
            out[i++] = Math.atan2(dx, dy) / (Math.PI / 2);
        }
        if (paddleToTarget) {
            Brick t = game.target() != null ? game.target() : nearestReachableBrick(game);
            out[i++] = t == null ? 0
                    : Math.atan2(t.x + t.width / 2 - paddle.x, paddle.y - (t.y + t.height)) / maxAngle;
        }
        if (bounceAngle) {
            // Bounce angle the paddle would give a ball at this x, as a share of the maximum.
            out[i++] = Paddle.bounceAngle(paddle.hitOffset(ball.x), maxAngle) / maxAngle;
        }
        if (i < angleInputs) {
            Brick t = game.target() != null ? game.target() : nearestReachableBrick(game);
            if (t == null) {
                out[i] = 0;
            } else {
                double dx = t.x + t.width / 2 - ball.x;
                double dy = paddle.y - (t.y + t.height);
                out[i] = Math.atan2(dx, dy) / maxAngle;
            }
        }
    }

    /**
     * Stand-in target for games without target bricks: the lowest brick left in the column
     * nearest the ball (a brick the ball can reach). Without it the target inputs would be
     * 0, 0, a value a network trained with targets never sees, and it plays badly. Null once
     * every brick is gone.
     */
    static Brick nearestReachableBrick(BrickBreakerEngine game) {
        Brick[] lowest = new Brick[game.config().brickColumns];
        for (Brick b : game.bricks()) {
            if (b.alive && (lowest[b.column] == null || b.row > lowest[b.column].row)) {
                lowest[b.column] = b;
            }
        }
        double ballX = game.ball().x;
        Brick best = null;
        for (Brick b : lowest) {
            if (b != null && (best == null
                    || Math.abs(b.x + b.width / 2 - ballX) < Math.abs(best.x + best.width / 2 - ballX))) {
                best = b;
            }
        }
        return best;
    }

    private static void fillRaw(BrickBreakerEngine game, double[] out) {
        GameConfig c = game.config();
        Ball ball = game.ball();
        out[0] = ball.x / c.width;
        out[1] = ball.y / c.height;
        out[2] = ball.vx / c.ballSpeed;
        out[3] = ball.vy / c.ballSpeed;
        out[4] = game.paddle().x / c.width;
        out[5] = game.paddleVelocity() / c.paddleSpeed;
        Brick t = game.target() != null ? game.target() : nearestReachableBrick(game);
        out[6] = t == null ? 0 : (t.x + t.width / 2) / c.width;
        out[7] = t == null ? 0 : (t.y + t.height / 2) / c.height;
    }
}

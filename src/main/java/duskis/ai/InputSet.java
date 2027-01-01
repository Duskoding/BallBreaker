package duskis.ai;

import duskis.engine.Ball;
import duskis.engine.Brick;
import duskis.engine.BrickBreakerEngine;
import duskis.engine.GameConfig;
import duskis.engine.Paddle;
import org.neuroph.core.NeuralNetwork;

/**
 * Which numbers a network sees each step, each scaled to about -1..1. Networks made by
 * {@link NetworkFactory} carry their set's name as their label, because several sets have the same
 * number of inputs.
 */
public enum InputSet {
    /** The original 6: ball x, ball y, paddle x, paddle y, ball vx, ball vy. */
    BASIC(Layout.BASIC, false, Slot.NONE),
    /**
     * BASIC plus where the target brick is (its centre x and y). With target bricks switched off,
     * the lowest brick in the column nearest the ball stands in (see {@link #nearestReachableBrick}).
     */
    TARGET(Layout.BASIC, true, Slot.NONE),
    /** TARGET plus where the ball will next reach the paddle's height (the engine's prediction). */
    TARGET_LANDING(Layout.BASIC, true, Slot.LANDING),
    /**
     * TARGET plus a light hint in the landing slot: where the ball would reach the paddle's height
     * in a straight line, ignoring the side walls ({@link NeuralController#straightLineX}).
     */
    TARGET_LINE(Layout.BASIC, true, Slot.LINE),
    /** TARGET with the ball's x repeated in the landing slot (the landing hint faded out). */
    TARGET_BALL_X(Layout.BASIC, true, Slot.BALL_X),
    /**
     * The teacher's 3 inputs: ball x, paddle x, and the angle from the middle of the paddle's top
     * to the target brick (0 = straight above, scaled so 1 = 60 degrees to the right).
     */
    PADDLE_TO_TARGET(Layout.PADDLE_TO_TARGET, false, Slot.NONE),
    /**
     * Raw game state plus the straight-line guess: ball x, ball y, ball vx, ball vy, paddle x,
     * paddle speed, target x, target y, straight-line x.
     */
    RAW_LINE(Layout.RAW, false, Slot.LINE);

    /** How the inputs before the target and landing slot are laid out. */
    private enum Layout {
        /** The 6 basic inputs, then target x/y and the landing slot if the set has them. */
        BASIC,
        /** 8 raw inputs (ball x, y, vx, vy, paddle x, paddle speed, target x, y), then the slot. */
        RAW,
        /** The teacher's 3 inputs. */
        PADDLE_TO_TARGET
    }

    /** What the extra "landing" input holds, if there is one. */
    private enum Slot {
        NONE,
        /** The engine's real landing prediction (with wall and ceiling bounces). */
        LANDING,
        /** A straight-line guess that ignores the side walls. */
        LINE,
        /** The ball's x again (no hint at all). */
        BALL_X
    }

    private static final int BASIC_COUNT = 6;
    private static final int RAW_COUNT = 8;
    private static final int ANGLE_COUNT = 3;

    private final Layout layout;
    private final boolean target;
    private final Slot slot;

    InputSet(Layout layout, boolean target, Slot slot) {
        this.layout = layout;
        this.target = target;
        this.slot = slot;
    }

    /** Whether this set's landing slot holds the engine's real prediction. */
    public boolean hasRealLanding() {
        return slot == Slot.LANDING;
    }

    /** Position of the landing slot, or -1 if this set has none. */
    public int landingIndex(GameConfig config) {
        if (slot == Slot.NONE) {
            return -1;
        }
        return layout == Layout.RAW ? RAW_COUNT : BASIC_COUNT + (target ? 2 : 0);
    }

    public int size(GameConfig config) {
        int slotCount = slot == Slot.NONE ? 0 : 1;
        switch (layout) {
            case RAW:
                return RAW_COUNT + slotCount;
            case PADDLE_TO_TARGET:
                return ANGLE_COUNT;
            default:
                return BASIC_COUNT + (target ? 2 : 0) + slotCount;
        }
    }

    /**
     * The input set a network was built for: the one named by its label, or else the first set
     * with as many inputs as it has (older, unlabelled networks).
     */
    public static InputSet forNetwork(NeuralNetwork<?> network, GameConfig config) {
        String label = network.getLabel();
        for (InputSet set : values()) {
            if (set.name().equals(label) && set.size(config) == network.getInputsCount()) {
                return set;
            }
        }
        return forInputCount(network.getInputsCount(), config);
    }

    /** The first input set with this many inputs. */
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
        int i = 0;
        switch (layout) {
            case PADDLE_TO_TARGET:
                return new String[] {"ball x", "paddle x", "target angle"};
            case RAW:
                for (String name : new String[] {"ball x", "ball y", "ball vx", "ball vy", "paddle x",
                    "paddle vx", "target x", "target y"}) {
                    out[i++] = name;
                }
                break;
            default:
                for (String name : new String[] {"ball x", "ball y", "paddle x", "paddle y", "ball vx",
                    "ball vy"}) {
                    out[i++] = name;
                }
                if (target) {
                    out[i++] = "target x";
                    out[i++] = "target y";
                }
        }
        switch (slot) {
            case LANDING -> out[i] = "landing x";
            case LINE -> out[i] = "line x";
            case BALL_X -> out[i] = "ball x (again)";
            default -> {
            }
        }
        return out;
    }

    /** Fill {@code out} (length {@link #size}) with this step's inputs. */
    public void fill(BrickBreakerEngine game, double[] out) {
        GameConfig c = game.config();
        Ball ball = game.ball();
        Paddle paddle = game.paddle();
        int i = 0;
        switch (layout) {
            case PADDLE_TO_TARGET:
                out[0] = ball.x / c.width;
                out[1] = paddle.x / c.width;
                out[2] = angleFromPaddleToTarget(game);
                return;
            case RAW:
                out[i++] = ball.x / c.width;
                out[i++] = ball.y / c.height;
                out[i++] = ball.vx / c.ballSpeed;
                out[i++] = ball.vy / c.ballSpeed;
                out[i++] = paddle.x / c.width;
                out[i++] = game.paddleVelocity() / c.paddleSpeed;
                i = fillTarget(game, out, i);
                break;
            default:
                out[i++] = ball.x / c.width;
                out[i++] = ball.y / c.height;
                out[i++] = paddle.x / c.width;
                out[i++] = paddle.y / c.height;
                out[i++] = ball.vx / c.ballSpeed;
                out[i++] = ball.vy / c.ballSpeed;
                if (target) {
                    i = fillTarget(game, out, i);
                }
        }
        switch (slot) {
            case LANDING -> out[i] = game.predictLandingX() / c.width;
            case LINE -> out[i] = NeuralController.straightLineX(game);
            case BALL_X -> out[i] = ball.x / c.width;
            default -> {
            }
        }
    }

    /** Target x and y (or the stand-in's), from position {@code i}; returns the next position. */
    private static int fillTarget(BrickBreakerEngine game, double[] out, int i) {
        GameConfig c = game.config();
        Brick t = game.target() != null ? game.target() : nearestReachableBrick(game);
        out[i++] = t == null ? 0 : (t.x + t.width / 2) / c.width;
        out[i++] = t == null ? 0 : (t.y + t.height / 2) / c.height;
        return i;
    }

    /** The teacher's angle: from the middle of the paddle's top to the target's underside, / 60 degrees. */
    private static double angleFromPaddleToTarget(BrickBreakerEngine game) {
        Paddle paddle = game.paddle();
        Brick t = game.target() != null ? game.target() : nearestReachableBrick(game);
        if (t == null) {
            return 0;
        }
        double maxAngle = Math.toRadians(game.config().maxBounceAngleDegrees);
        return Math.atan2(t.x + t.width / 2 - paddle.x, paddle.y - (t.y + t.height)) / maxAngle;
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
}

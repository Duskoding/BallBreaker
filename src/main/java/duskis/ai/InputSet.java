package duskis.ai;

import duskis.engine.Ball;
import duskis.engine.BrickBreakerEngine;
import duskis.engine.GameConfig;
import duskis.engine.Paddle;

/**
 * Which numbers the network sees each step. {@link #BASIC} is the original 6 inputs; the others
 * add extra information on top, for experiments.
 */
public enum InputSet {
    /** Ball x, ball y, paddle x, paddle y, ball vx, ball vy. */
    BASIC(false, false),
    /** BASIC plus paddle hits since the last brick was broken (lets it notice it's stuck). */
    HITS_SINCE_BRICK(true, false),
    /**
     * BASIC plus, for each column, how much of it has been cleared (0 = full, 1 = empty), so it
     * can see where bricks are. A full board gives all zeros, so these inputs don't disturb the
     * network until bricks start disappearing.
     */
    BRICK_COLUMNS(false, true),
    /** BASIC plus both of the above. */
    HITS_AND_COLUMNS(true, true);

    private static final int BASIC_COUNT = 6;

    private final boolean hits;
    private final boolean columns;

    InputSet(boolean hits, boolean columns) {
        this.hits = hits;
        this.columns = columns;
    }

    public int size(GameConfig config) {
        return BASIC_COUNT + (hits ? 1 : 0) + (columns ? config.brickColumns : 0);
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
        return out;
    }

    /** Fill {@code out} (length {@link #size}) with this step's inputs, each scaled to about -1..1. */
    public void fill(BrickBreakerEngine game, double[] out) {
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
    }
}

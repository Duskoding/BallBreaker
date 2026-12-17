package duskis.ai;

import duskis.engine.Action;
import duskis.engine.BrickBreakerEngine;
import duskis.engine.Controller;

import java.util.Random;

/**
 * Wraps a player and, on each step, takes a random move instead with probability {@code noise}.
 * Used during training for exploration: networks are scored while being knocked off course now
 * and then, so the ones that recover well (and reach situations they'd otherwise never see) win.
 */
public final class NoisyController implements Controller {
    private static final Action[] MOVES = {Action.LEFT, Action.RIGHT, Action.NONE};

    private final Controller inner;
    private final double noise;
    private final Random random;

    public NoisyController(Controller inner, double noise, long seed) {
        this.inner = inner;
        this.noise = noise;
        this.random = new Random(seed);
    }

    @Override
    public Action decide(BrickBreakerEngine game) {
        Action chosen = inner.decide(game);
        return random.nextDouble() < noise ? MOVES[random.nextInt(MOVES.length)] : chosen;
    }

    @Override
    public void onNewGame() {
        inner.onNewGame();
    }
}

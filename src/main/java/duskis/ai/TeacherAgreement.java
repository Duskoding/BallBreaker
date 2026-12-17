package duskis.ai;

import duskis.engine.Action;
import duskis.engine.BrickBreakerEngine;
import duskis.engine.Controller;

/**
 * Wraps a player and counts how often its move matches what the teacher ({@link AimOracle})
 * would do in the same position. Used to reward agreement while training (a teacher bonus that
 * can fade out) and to measure how independent a trained network has become.
 */
public final class TeacherAgreement implements Controller {
    private final Controller player;
    private final Controller teacher = new AimOracle();
    private long steps;
    private long agreed;

    public TeacherAgreement(Controller player) {
        this.player = player;
    }

    @Override
    public Action decide(BrickBreakerEngine game) {
        Action move = player.decide(game);
        if (move == teacher.decide(game)) {
            agreed++;
        }
        steps++;
        return move;
    }

    @Override
    public void onNewGame() {
        player.onNewGame();
        teacher.onNewGame();
    }

    /** Share of steps (0..1) where the player made the teacher's move. */
    public double agreement() {
        return steps == 0 ? 0 : (double) agreed / steps;
    }

    public void reset() {
        steps = 0;
        agreed = 0;
    }
}

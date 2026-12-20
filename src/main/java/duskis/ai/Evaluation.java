package duskis.ai;

/** The result of letting one network play one game. */
public record Evaluation(int fitness, int bricksHit, int paddleHits, int livesLost, long steps,
                         StopReason stopReason, int targetsHit) {
    /** For results with no target bricks (drills). */
    public Evaluation(int fitness, int bricksHit, int paddleHits, int livesLost, long steps, StopReason stopReason) {
        this(fitness, bricksHit, paddleHits, livesLost, steps, stopReason, 0);
    }

    public static final int POINTS_PER_BRICK = 100;
    public static final int POINTS_PER_PADDLE_HIT = 10;

    public enum StopReason {
        /** Cleared every brick. */
        WON,
        /** Lost every life. */
        OUT_OF_LIVES,
        /** Hit the paddle too many times in a row without breaking a brick. */
        NO_PROGRESS
    }

    /** Fitness under the original rules (no penalty for lost lives). */
    public static int fitness(int bricksHit, int paddleHits) {
        return bricksHit * POINTS_PER_BRICK + paddleHits * POINTS_PER_PADDLE_HIT;
    }
}

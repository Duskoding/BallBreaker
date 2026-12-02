package duskis.sim;

/** How a single headless game ended. */
public record GameResult(Outcome outcome, int score, int bricksBroken, long steps) {
    public enum Outcome {
        WON,
        LOST,
        /** Hit the step limit before the game ended (e.g. ball stuck in a loop). */
        TIMED_OUT
    }
}

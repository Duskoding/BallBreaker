package duskis.ai;

/**
 * How a training game is scored and when it is stopped. The defaults: bricks x 100 + paddle
 * hits x 10, plus 400 more for each target brick (so a target is worth 5 bricks), plus a streak
 * bonus of 200 for each step of a target streak (targets hit one after another), no penalty for
 * missing, stop after 5 paddle hits in a row without breaking a brick.
 */
public final class TrainingRules {
    public int pointsPerBrick = 100;
    public int pointsPerPaddleHit = 10;
    /** Extra points, on top of {@link #pointsPerBrick}, for breaking the target brick. */
    public int pointsPerTargetBrick = 400;
    /**
     * Extra points per streak step: hitting targets one after another, the 2nd in a row adds 1
     * step, the 3rd 2 more, and so on (see {@code BrickBreakerEngine.targetStreakSteps()}).
     */
    public int pointsPerTargetStreak = 200;
    /**
     * Aim shaping: points per unit of aim closeness. Each return shot scores 1 if it hits the
     * target, or less the further from the target it passes (0 at 200 px or more). 0 = off.
     */
    public int pointsPerAimCloseness = 0;
    /** Points for each missed ball (use a negative number for a penalty). */
    public int pointsPerLifeLost = 0;
    /** Stop the game after this many paddle hits in a row without breaking a brick. */
    public int maxPaddleHitsWithoutBrick = 5;

    public int fitness(int bricksHit, int paddleHits, int livesLost) {
        return fitness(bricksHit, paddleHits, livesLost, 0);
    }

    public int fitness(int bricksHit, int paddleHits, int livesLost, int targetsHit) {
        return fitness(bricksHit, paddleHits, livesLost, targetsHit, 0);
    }

    public int fitness(int bricksHit, int paddleHits, int livesLost, int targetsHit, int streakSteps) {
        return bricksHit * pointsPerBrick + paddleHits * pointsPerPaddleHit + livesLost * pointsPerLifeLost
                + targetsHit * pointsPerTargetBrick + streakSteps * pointsPerTargetStreak;
    }

    public TrainingRules copy() {
        TrainingRules r = new TrainingRules();
        r.pointsPerBrick = pointsPerBrick;
        r.pointsPerPaddleHit = pointsPerPaddleHit;
        r.pointsPerTargetBrick = pointsPerTargetBrick;
        r.pointsPerTargetStreak = pointsPerTargetStreak;
        r.pointsPerAimCloseness = pointsPerAimCloseness;
        r.pointsPerLifeLost = pointsPerLifeLost;
        r.maxPaddleHitsWithoutBrick = maxPaddleHitsWithoutBrick;
        return r;
    }

    @Override
    public String toString() {
        return "brick " + pointsPerBrick + ", target +" + pointsPerTargetBrick
                + ", streak step +" + pointsPerTargetStreak + ", aim closeness +" + pointsPerAimCloseness
                + ", paddle hit " + pointsPerPaddleHit + ", life lost " + pointsPerLifeLost
                + ", stop after " + maxPaddleHitsWithoutBrick + " hits without a brick";
    }
}

package duskis.ai;

/**
 * How a training game is scored and when it is stopped. The defaults: bricks x 100 + paddle
 * hits x 10, plus 400 more for each target brick (so a target is worth 5 bricks), no penalty for
 * missing, stop after 5 paddle hits in a row without breaking a brick.
 */
public final class TrainingRules {
    public int pointsPerBrick = 100;
    public int pointsPerPaddleHit = 10;
    /** Extra points, on top of {@link #pointsPerBrick}, for breaking the target brick. */
    public int pointsPerTargetBrick = 400;
    /** Points for each missed ball (use a negative number for a penalty). */
    public int pointsPerLifeLost = 0;
    /** Stop the game after this many paddle hits in a row without breaking a brick. */
    public int maxPaddleHitsWithoutBrick = 5;

    public int fitness(int bricksHit, int paddleHits, int livesLost) {
        return fitness(bricksHit, paddleHits, livesLost, 0);
    }

    public int fitness(int bricksHit, int paddleHits, int livesLost, int targetsHit) {
        return bricksHit * pointsPerBrick + paddleHits * pointsPerPaddleHit + livesLost * pointsPerLifeLost
                + targetsHit * pointsPerTargetBrick;
    }

    public TrainingRules copy() {
        TrainingRules r = new TrainingRules();
        r.pointsPerBrick = pointsPerBrick;
        r.pointsPerPaddleHit = pointsPerPaddleHit;
        r.pointsPerTargetBrick = pointsPerTargetBrick;
        r.pointsPerLifeLost = pointsPerLifeLost;
        r.maxPaddleHitsWithoutBrick = maxPaddleHitsWithoutBrick;
        return r;
    }

    @Override
    public String toString() {
        return "brick " + pointsPerBrick + ", target +" + pointsPerTargetBrick
                + ", paddle hit " + pointsPerPaddleHit + ", life lost " + pointsPerLifeLost
                + ", stop after " + maxPaddleHitsWithoutBrick + " hits without a brick";
    }
}

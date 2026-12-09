package duskis.engine;

/**
 * All tunable numbers for the game in one place. Units are pixels and seconds.
 * The engine runs on a fixed timestep so the simulation is fully deterministic.
 */
public final class GameConfig {
    public double width = 800;
    public double height = 600;

    /** Fixed simulation timestep (seconds). One call to {@code step()} advances this much time. */
    public double dt = 1.0 / 60.0;

    public double paddleWidth = 110;
    public double paddleHeight = 14;
    /** Distance from the bottom of the screen to the bottom of the paddle. */
    public double paddleBottomMargin = 30;
    public double paddleSpeed = 520;

    public double ballRadius = 7;
    public double ballSpeed = 420;

    /**
     * Angle (from straight up) the ball leaves the paddle when it hits the very edge.
     * The paddle behaves as if it is concave: centre = straight up, edge = this angle
     * back towards the opposite side, linearly in between.
     */
    public double maxBounceAngleDegrees = 60;

    public int brickRows = 6;
    public int brickColumns = 10;
    public double brickHeight = 22;
    public double brickGap = 4;
    public double brickTopOffset = 60;
    public double brickSideMargin = 20;

    public int startingLives = 3;

    /** Start each game with the paddle at a random spot. If false it starts in the centre. */
    public boolean randomPaddleStart = true;
    /**
     * Serve the ball at a random angle (up to {@link #maxServeAngleDegrees} either side of
     * straight up) instead of straight up. Applies to every serve, including after a lost life.
     */
    public boolean randomServeAngle = true;
    public double maxServeAngleDegrees = 45;
    /**
     * One brick at a time is the target: the lowest brick left in a random column, so the ball
     * can always reach it. Breaking it is worth {@link #targetPointsMultiplier} times its normal
     * points, then a new target is picked.
     */
    public boolean targetBrick = true;
    public int targetPointsMultiplier = 5;
    /** Seed for the game's randomness (paddle start and serve angles). Same seed, same game. */
    public long seed = 0;

    /** A copy with the same settings, so one setting can be changed without touching this one. */
    public GameConfig copy() {
        GameConfig c = new GameConfig();
        for (java.lang.reflect.Field f : GameConfig.class.getFields()) {
            try {
                f.set(c, f.get(this));
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }
        return c;
    }

    public double paddleY() {
        return height - paddleBottomMargin - paddleHeight;
    }
}

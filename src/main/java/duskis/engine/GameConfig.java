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
    /**
     * How fast the paddle speeds up (pixels per second, per second) while a direction is held: at
     * 5200 it reaches full speed in 0.1 s (6 frames), and a one-frame tap moves it 1.4 pixels. It
     * stops dead when released. 0 means no speeding up: full speed at once (8.7 pixel steps).
     */
    public double paddleAcceleration = 5200;

    public double ballRadius = 7;
    public double ballSpeed = 420;

    /**
     * Angle (from straight up) the ball leaves the paddle when it hits the very edge.
     * The paddle behaves as if it is concave: centre = straight up, edge = this angle
     * back towards the opposite side, linearly in between.
     */
    public double maxBounceAngleDegrees = 60;

    /**
     * After bouncing off a wall or brick, the ball always travels at least this many degrees
     * from horizontal, so it can't get stuck bouncing almost sideways between the walls.
     */
    public double minVerticalAngleDegrees = 12;

    public int brickRows = 6;
    public int brickColumns = 10;
    /**
     * Chance (0..1) that each brick in the grid is there at the start of a game. Bricks keep
     * their grid positions, so some are just missing. 1 gives a full board. At least one brick is
     * always kept. Drawn from the game's seeded random, so a seed always gives the same layout.
     */
    public double brickChance = 0.8;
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
    /**
     * Streak bonus: target bricks hit one after another (no other brick broken and no ball
     * lost in between) earn this many extra points times (streak - 1). The 1st target in a row
     * gets nothing extra, the 2nd +50, the 3rd +100, and so on.
     */
    public int targetStreakBonus = 50;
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

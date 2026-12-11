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
    public double paddleSpeed = 620;

    public double ballRadius = 7;
    public double ballSpeed = 460;
    public double maxBallSpeed = 680;
    public double speedGainPerBrick = 4;

    /** Launch angle (degrees from straight up) when serving the ball. */
    public double serveAngleDegrees = 20;

    /**
     * Angle (from straight up) the ball leaves the paddle when it hits the very edge.
     * The paddle behaves as if it is convex: centre = straight up, edge = this angle
     * outward towards the same side, linearly in between.
     */
    public double maxBounceAngleDegrees = 60;

    /** Minimum angle (degrees from horizontal) to prevent near-horizontal infinite bounces. */
    public double minVerticalAngleDegrees = 12;

    public int brickRows = 6;
    public int brickColumns = 10;
    public double brickHeight = 22;
    public double brickGap = 4;
    public double brickTopOffset = 60;
    public double brickSideMargin = 20;

    public int startingLives = 3;

    public double paddleY() {
        return height - paddleBottomMargin - paddleHeight;
    }
}

package Duskis.engine;

/**
 * The player's paddle. Physically it is a rectangle, but it bounces the ball as if its top
 * surface were curved: where the ball lands decides where it goes, not how it came in.
 */
public final class Paddle {
    /** Centre x of the paddle. */
    public double x;
    public final double y;
    public final double width;
    public final double height;

    public Paddle(double x, double y, double width, double height) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
    }

    public double left() {
        return x - width / 2;
    }

    public double right() {
        return x + width / 2;
    }

    /**
     * Where along the paddle a point is: -1 at the left edge, 0 at the centre, +1 at the right edge.
     * Values outside the paddle are clamped.
     */
    public double hitOffset(double pointX) {
        double t = (pointX - x) / (width / 2);
        return Math.max(-1, Math.min(1, t));
    }

    /**
     * Bounce angle in radians measured from straight up (positive = to the right).
     * Centre hit gives 0 (straight up); edge hit gives +/- maxAngle; linear in between.
     */
    public static double bounceAngle(double hitOffset, double maxAngleRadians) {
        return hitOffset * maxAngleRadians;
    }
}

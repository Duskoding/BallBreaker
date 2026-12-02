package duskis.engine;

public final class Ball {
    public double x;
    public double y;
    public double vx;
    public double vy;
    public final double radius;

    public Ball(double radius) {
        this.radius = radius;
    }

    public double speed() {
        return Math.hypot(vx, vy);
    }
}

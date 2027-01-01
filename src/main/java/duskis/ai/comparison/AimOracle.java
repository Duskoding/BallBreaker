package duskis.ai.comparison;

import duskis.engine.Action;
import duskis.engine.Ball;
import duskis.engine.Brick;
import duskis.engine.BrickBreakerEngine;
import duskis.engine.Controller;
import duskis.engine.GameConfig;
import duskis.engine.Paddle;

/**
 * A hand-written player that aims: it works out where the ball will reach the paddle, then where
 * on the paddle it must land so the concave paddle sends it at the target brick (straight, or off
 * a side wall), and moves there. It isn't a neural network; it's the player that networks copy in
 * {@link ImitationTrainer}, and a measure of how well aiming can work in this game.
 */
public final class AimOracle implements Controller {
    /** Stop moving once the paddle is this close (pixels) to where it should be. */
    private final double tolerance;

    public AimOracle() {
        this(0.5);
    }

    public AimOracle(double tolerance) {
        this.tolerance = tolerance;
    }

    @Override
    public Action decide(BrickBreakerEngine game) {
        double gap = paddlePositionFor(game) - game.paddle().x;
        if (Math.abs(gap) <= tolerance) {
            return Action.NONE;
        }
        // How far one more frame of pushing towards the spot would move the paddle. If that
        // overshoots by more than stopping short would leave, stop now (the paddle stops dead) and
        // close the rest with small taps.
        double velocity = game.paddleVelocity();
        double speed = Math.signum(velocity) == Math.signum(gap) ? Math.abs(velocity) : 0;
        double step = game.nextPaddleSpeed(speed) * game.config().dt;
        if (Math.abs(gap) < step / 2) {
            return Action.NONE;
        }
        return gap > 0 ? Action.RIGHT : Action.LEFT;
    }

    /** Where the paddle's centre should be right now. */
    public static double paddlePositionFor(BrickBreakerEngine game) {
        Ball ball = game.ball();
        if (ball.vy <= 0) {
            // Going up: stay under the ball.
            return ball.x;
        }
        double landingX = game.predictLandingX();
        Double angle = shotAngle(game, landingX);
        if (angle == null) {
            if (game.target() == null) {
                return landingX;
            }
            // Out of reach: send it as steeply as the paddle allows towards the target, rather
            // than straight up (which can repeat the same path up an empty column forever).
            double toTarget = game.target().x + game.target().width / 2 - landingX;
            angle = Math.copySign(Math.toRadians(game.config().maxBounceAngleDegrees), toTarget);
        }
        Paddle paddle = game.paddle();
        GameConfig config = game.config();
        double half = paddle.width / 2;
        // bounceAngle = -offset x maxAngle, so this offset gives the angle we want.
        double offset = -angle / Math.toRadians(config.maxBounceAngleDegrees);
        return Math.max(half, Math.min(config.width - half, landingX - offset * half));
    }

    /**
     * The angle from straight up (radians, positive = right) that sends a ball from
     * {@code landingX} to the target's underside, straight or off one side wall: whichever is
     * nearest vertical and within the paddle's range. Null if there is no target or no such angle.
     */
    static Double shotAngle(BrickBreakerEngine game, double landingX) {
        Brick target = game.target();
        if (target == null) {
            return null;
        }
        GameConfig config = game.config();
        double r = game.ball().radius;
        double fromY = game.paddle().y - r;
        double toY = target.y + target.height + r;
        double toX = target.x + target.width / 2;
        double max = Math.toRadians(config.maxBounceAngleDegrees);
        Double best = null;
        // The target itself, and its mirror images in the left and right walls.
        for (double x : new double[] {toX, 2 * r - toX, 2 * (config.width - r) - toX}) {
            double angle = Math.atan2(x - landingX, fromY - toY);
            if (Math.abs(angle) <= max && (best == null || Math.abs(angle) < Math.abs(best))) {
                best = angle;
            }
        }
        return best;
    }
}

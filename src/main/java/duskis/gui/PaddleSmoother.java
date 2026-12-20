package duskis.gui;

/**
 * Where to draw the paddle so an AI's rapid left-right twitching doesn't make it vibrate.
 * Only the drawing is affected: the game still uses the real paddle position for everything.
 *
 * <p>The drawn paddle stays within {@code maxOffset} pixels of the real one, and eases towards
 * it a little each frame. Small back-and-forth moves stay inside that band and average out, so
 * the paddle glides; real moves drag it along, never more than {@code maxOffset} behind.
 */
final class PaddleSmoother {
    private final double maxOffset;
    private final double ease;
    private double x;
    private boolean started;

    PaddleSmoother(double maxOffset, double ease) {
        this.maxOffset = maxOffset;
        this.ease = ease;
    }

    /** Call once per frame with the real paddle x; returns where to draw it. */
    double update(double realX) {
        if (!started) {
            reset(realX);
            return x;
        }
        x = Math.max(realX - maxOffset, Math.min(realX + maxOffset, x));
        x += (realX - x) * ease;
        return x;
    }

    /** Jump straight to the real position, e.g. when a new game starts. */
    void reset(double realX) {
        x = realX;
        started = true;
    }

    /** Where the paddle is drawn right now. */
    double drawnX() {
        return x;
    }
}

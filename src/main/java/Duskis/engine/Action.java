package Duskis.engine;

/** Player inputs the engine accepts each step. */
public enum Action {
    NONE,
    LEFT,
    RIGHT,
    /** Release the ball if it is resting on the paddle. Does nothing otherwise. */
    LAUNCH
}

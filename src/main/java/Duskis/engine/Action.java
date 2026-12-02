package Duskis.engine;

/** Inputs the engine accepts each step. Small and discrete so an AI agent can use it directly. */
public enum Action {
    NONE,
    LEFT,
    RIGHT,
    /** Release the ball if it is resting on the paddle. Does nothing otherwise. */
    LAUNCH
}

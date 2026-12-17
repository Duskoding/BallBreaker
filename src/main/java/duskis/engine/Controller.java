package duskis.engine;

/**
 * Anything that can play the game: a human at the keyboard, a scripted bot, or (later) an AI.
 * The engine and the runners only talk to this interface, so they never need to know which
 * one is playing, or whether there is a window at all.
 */
public interface Controller {
    /** Called once per step to choose the next move. */
    Action decide(BrickBreakerEngine game);

    /** Called when a fresh game starts. Override if the controller keeps per-game state. */
    default void onNewGame() {
    }
}

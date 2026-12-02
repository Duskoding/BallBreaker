package Duskis.engine;

/**
 * What happened during one call to {@link BrickBreakerEngine#step(Action)}.
 * {@code reward} is a ready-made signal for reinforcement learning later on.
 */
public record StepResult(
        double reward,
        int bricksBroken,
        int pointsGained,
        boolean paddleHit,
        boolean lifeLost,
        boolean done,
        GameStatus status) {
}

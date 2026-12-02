package duskis.engine;

/** What happened during one call to {@link BrickBreakerEngine#step(Action)}. */
public record StepResult(
        int bricksBroken,
        int pointsGained,
        boolean paddleHit,
        boolean lifeLost,
        boolean done,
        GameStatus status) {
}

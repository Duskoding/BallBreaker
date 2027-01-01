package duskis.ai;

import java.util.List;

/** A network's results over several games. {@code fitness} is the average fitness per game. */
public record Score(double fitness, double bricksHit, double paddleHits, List<Evaluation> games) {
    public static Score of(List<Evaluation> games) {
        double fitness = games.stream().mapToInt(Evaluation::fitness).average().orElse(0);
        double bricks = games.stream().mapToInt(Evaluation::bricksHit).average().orElse(0);
        double hits = games.stream().mapToInt(Evaluation::paddleHits).average().orElse(0);
        return new Score(fitness, bricks, hits, List.copyOf(games));
    }

    /** Average target bricks broken per game. */
    public double targetsHit() {
        return games.stream().mapToInt(Evaluation::targetsHit).average().orElse(0);
    }
}

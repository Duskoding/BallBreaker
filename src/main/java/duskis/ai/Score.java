package duskis.ai;

import java.util.List;

/**
 * A network's results over several games. {@code fitness} is the average fitness per game, plus
 * a bonus for catch drills when training mixes drills in (see {@link #mixed}).
 */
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

    /** Games plus catch drills: average game fitness + {@code drillWeight} x share of drills caught. */
    public static Score mixed(List<Evaluation> games, int drillsCaught, int drills, double drillWeight) {
        Score base = of(games);
        double bonus = drills == 0 ? 0 : drillWeight * drillsCaught / drills;
        return new Score(base.fitness() + bonus, base.bricksHit(), base.paddleHits(), base.games());
    }
}

package duskis.ai;

/** Summary of one generation, after every network in it has played. */
public record GenerationStats(int generation, Evaluation best, double averageFitness, double[] bestWeights) {
}

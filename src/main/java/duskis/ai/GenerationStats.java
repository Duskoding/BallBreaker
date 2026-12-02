package duskis.ai;

/** Summary of one generation, after every network in it has played. */
public record GenerationStats(int generation, Score best, double averageFitness, double[] bestWeights) {
}

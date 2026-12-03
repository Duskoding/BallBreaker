package duskis.ai;

/** Settings for a genetic algorithm training run. */
public final class GaConfig {
    /** Networks in each generation. */
    public int populationSize = 1000;
    public int generations = 30;
    public int hiddenNeurons = 8;

    /**
     * Games each network plays per generation; its fitness is the average. Every network in a
     * generation gets the same random starting positions, and they change each generation.
     */
    public int gamesPerNetwork = 3;
    /** At the end, each generation's champion plays this many new games; the best average is saved. */
    public int validationGames = 100;

    /** The best this many networks are copied unchanged into the next generation. */
    public int eliteCount = 10;
    /** Parents are chosen as the best of this many randomly picked networks. */
    public int tournamentSize = 5;
    /** Chance that each weight is nudged when a child is made. */
    public double mutationRate = 0.1;
    /** Size (standard deviation) of each nudge. */
    public double mutationStrength = 0.3;
    /** Starting weights are random in [-initialWeightRange, initialWeightRange]. */
    public double initialWeightRange = 1.0;

    public long seed = 42;
    /** Where the best network is saved (after each generation, then the final pick). Null to skip saving. */
    public String saveBestTo = "best.nnet";
    public int threads = Runtime.getRuntime().availableProcessors();
}

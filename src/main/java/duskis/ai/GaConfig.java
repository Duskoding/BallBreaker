package duskis.ai;

/** Settings for a genetic algorithm training run. */
public final class GaConfig {
    /** Networks in each generation. */
    public int populationSize = 1000;
    public int generations = 30;
    public int hiddenNeurons = 8;
    /** What the networks see. BASIC is the original 6 inputs. */
    public InputSet inputSet = InputSet.BASIC;
    /**
     * Start weights from inputs beyond the original 6 at zero, so a new network ignores them
     * until evolution finds a use for them. Without this, those random weights only kick in
     * once bricks start disappearing, which a network trained on full-board drills never saw.
     */
    public boolean zeroExtraInputWeights = true;
    /** How training games are scored and stopped. Defaults are the original rules. */
    public TrainingRules rules = new TrainingRules();
    /**
     * Curriculum: for this many of the first generations, networks are scored only on catching
     * drills ({@link CatchDrill}) instead of games. 0 means games from the start.
     */
    public int drillGenerations = 0;
    /** Drills each network does per drill generation. */
    public int drillsPerNetwork = 20;
    /**
     * Of every {@link #gamesPerNetwork} games, this many are played with target bricks switched
     * off, so a network must also play well when there is no target. The final pick uses the same
     * mix. 0 means every game has targets.
     */
    public int noTargetGames = 0;

    /**
     * Games each network plays per generation; its fitness is the average. Every network in a
     * generation gets the same random starting positions, and they change each generation.
     */
    public int gamesPerNetwork = 3;
    /**
     * Fade the "landing x" input out over this many generations: in generation g it is a mix of
     * the engine's prediction and the stand-in (the ball's current x, or a straight-line guess),
     * (g - 1) / landingFadeGenerations of the way to the stand-in; after that it is only the
     * stand-in, and the final pick is made that way too. Lets a network trained with the
     * prediction learn, step by step, to manage without it. 0 = off.
     */
    public int landingFadeGenerations = 0;
    /**
     * Fade the landing input into a straight-line guess ({@link NeuralController#straightLineX})
     * instead of the ball's x.
     */
    public boolean landingFadeToStraightLine = false;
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

    /**
     * Carry on training from an already trained network instead of random weights: "bundled" for
     * the network that ships with the game, or a .nnet file. Null starts from random weights.
     * Its weights are copied into the new network (extra inputs start at 0, see
     * {@link NetworkFactory#transplant}); the first network of generation 1 is an exact copy and
     * the rest are mutated copies.
     */
    public String startFrom = null;

    public long seed = 42;
    /** Where the best network is saved (after each generation, then the final pick). Null to skip saving. */
    public String saveBestTo = "best.nnet";
    public int threads = Runtime.getRuntime().availableProcessors();
}

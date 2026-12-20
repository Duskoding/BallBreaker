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
     * After the catch drill generations, this many generations are scored on aiming drills
     * ({@link AimDrill}): catch the ball, then hit a brick with the return shot.
     */
    public int aimDrillGenerations = 0;
    /** Aim drills each network does per aim drill generation. */
    public int aimDrillsPerNetwork = 40;
    /** Aim drill points for catching the ball. */
    public int aimCatchPoints = 100;
    /** Aim drill points, on top of the catch, for hitting a brick with the return shot. */
    public int aimHitPoints = 300;
    /**
     * In game generations, each network also does this many catch drills, so it
     * can't forget how to catch while learning to aim. 0 means games only.
     */
    public int mixedDrillsPerNetwork = 0;
    /**
     * Of every {@link #gamesPerNetwork} games, this many are played with target bricks switched
     * off, so a network must also play well when there is no target (its target inputs are then
     * 0). The final pick uses the same mix. 0 means every game has targets.
     */
    public int noTargetGames = 0;
    /** In mixed generations, fitness = average game fitness + drillWeight x share of drills caught. */
    public double drillWeight = 3000;

    /**
     * Games each network plays per generation; its fitness is the average. Every network in a
     * generation gets the same random starting positions, and they change each generation.
     */
    public int gamesPerNetwork = 3;
    /**
     * Exploration: in training games, each step takes a random move instead of the network's with
     * this probability (0 = off). Same noise pattern for every network on the same game seed.
     */
    public double actionNoise = 0;
    /**
     * Teacher bonus: in training games, fitness gets teacherWeight x (share of moves that match
     * AimOracle). 0 = off. With teacherFadeGenerations > 0 the bonus shrinks linearly to 0 over
     * that many generations, so the teacher only guides the start.
     */
    public double teacherWeight = 0;
    public int teacherFadeGenerations = 0;
    /**
     * Chance that a training game is played with the "landing x" input hidden (it gets the ball's
     * current x instead), so networks learn to cope without the engine's prediction.
     */
    public double landingDropout = 0;
    /**
     * Fade the "landing x" input out over this many generations: in generation g it is a mix of
     * the engine's prediction and the ball's current x, (g - 1) / landingFadeGenerations of the
     * way to the ball's x; after that it is only the ball's x, and the final pick is made that way
     * too. Lets a network trained with the prediction learn, step by step, to manage without it.
     * 0 = off.
     */
    public int landingFadeGenerations = 0;
    /**
     * Curriculum for the paddle: for the first earlyAccelGenerations generations the paddle's
     * acceleration is earlyAccel (e.g. 0 = full speed at once, which is easier to discover), then
     * the game's own setting. 0 generations = off.
     */
    /**
     * Start from a mix of two trained networks: {@link #startFrom} and this one (a .nnet file).
     * They are merged side by side ({@link NetworkFactory#merge}); generation 1 holds both pure
     * parents and blends with random mixing weights, all mutated except the parents themselves.
     */
    public String mixWith = null;
    public int earlyAccelGenerations = 0;
    public double earlyAccel = 0;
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

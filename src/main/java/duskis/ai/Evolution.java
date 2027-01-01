package duskis.ai;

import java.util.Arrays;
import java.util.Comparator;
import java.util.Random;

/**
 * The genetic algorithm's operators, working on genomes: a network's weights as one array of
 * numbers. {@link GeneticTrainer} scores the networks by playing games; this class turns one scored
 * generation into the next.
 *
 * <p>The next generation is made of:
 * <ol>
 *   <li><b>Elitism:</b> the best {@link GaConfig#eliteCount} genomes, copied unchanged, so the best
 *       network found so far is never lost.</li>
 *   <li><b>Children</b> for every other place. Each child:
 *     <ul>
 *       <li>gets two parents, each picked by <b>tournament selection</b>: pick
 *           {@link GaConfig#tournamentSize} genomes at random and take the fittest, so fitter
 *           genomes become parents more often but weaker ones still get a chance;</li>
 *       <li>takes each weight from one parent or the other at random (<b>uniform crossover</b>);</li>
 *       <li>then has each weight, with chance {@link GaConfig#mutationRate}, nudged by a random amount
 *           from a normal distribution with standard deviation {@link GaConfig#mutationStrength}
 *           (<b>Gaussian mutation</b>).</li>
 *     </ul>
 *   </li>
 * </ol>
 */
public final class Evolution {
    private final GaConfig ga;
    private final Random random;

    /** {@code random} is shared with the trainer, so a whole run follows one seed. */
    public Evolution(GaConfig ga, Random random) {
        this.ga = ga;
        this.random = random;
    }

    /** A new genome with every weight random in [-initialWeightRange, initialWeightRange]. */
    public double[] randomGenome(int genes) {
        double[] genome = new double[genes];
        for (int i = 0; i < genes; i++) {
            genome[i] = (random.nextDouble() * 2 - 1) * ga.initialWeightRange;
        }
        return genome;
    }

    /** Indices of the population, best fitness first. Ties keep population order. */
    public static Integer[] rank(double[] fitness) {
        Integer[] order = new Integer[fitness.length];
        for (int i = 0; i < order.length; i++) {
            order[i] = i;
        }
        Arrays.sort(order, Comparator.comparingDouble((Integer i) -> fitness[i]).reversed());
        return order;
    }

    /**
     * Breed the next generation from this one. {@code ranking} is {@link #rank} of {@code fitness}.
     * Weights marked in {@code frozen} (may be null) are not mutated.
     */
    public double[][] nextGeneration(double[][] population, double[] fitness, Integer[] ranking,
                                     boolean[] frozen) {
        double[][] next = new double[population.length][];
        int elites = Math.min(ga.eliteCount, population.length);
        for (int i = 0; i < elites; i++) {
            next[i] = population[ranking[i]].clone();
        }
        for (int i = elites; i < next.length; i++) {
            double[] mum = population[tournament(fitness)];
            double[] dad = population[tournament(fitness)];
            next[i] = mutate(crossover(mum, dad), frozen);
        }
        return next;
    }

    /** Tournament selection: the fittest of {@link GaConfig#tournamentSize} random picks. */
    public int tournament(double[] fitness) {
        int best = random.nextInt(fitness.length);
        for (int i = 1; i < ga.tournamentSize; i++) {
            int challenger = random.nextInt(fitness.length);
            if (fitness[challenger] > fitness[best]) {
                best = challenger;
            }
        }
        return best;
    }

    /** Uniform crossover: each weight comes from {@code a} or {@code b}, 50/50. */
    public double[] crossover(double[] a, double[] b) {
        double[] child = new double[a.length];
        for (int i = 0; i < child.length; i++) {
            child[i] = random.nextBoolean() ? a[i] : b[i];
        }
        return child;
    }

    /**
     * Gaussian mutation, in place: each weight, with chance mutationRate, gets a normally
     * distributed nudge of standard deviation mutationStrength. Weights marked in {@code frozen}
     * (may be null) are left alone.
     */
    public double[] mutate(double[] genome, boolean[] frozen) {
        for (int i = 0; i < genome.length; i++) {
            if (random.nextDouble() < ga.mutationRate) {
                // Always draw, so freezing doesn't change the random sequence for other weights.
                double nudge = random.nextGaussian() * ga.mutationStrength;
                if (frozen == null || !frozen[i]) {
                    genome[i] += nudge;
                }
            }
        }
        return genome;
    }
}

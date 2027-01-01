package duskis.ai;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.Test;

/** The genetic algorithm's operators: ranking, elitism, tournament selection, crossover, mutation. */
class EvolutionTest {
    private static double[][] population(int size, int genes) {
        double[][] p = new double[size][genes];
        for (int i = 0; i < size; i++) {
            java.util.Arrays.fill(p[i], i);
        }
        return p;
    }

    @Test
    void rankPutsTheFittestFirstAndKeepsOrderOnTies() {
        assertArrayEquals(new Integer[] {2, 0, 3, 1}, Evolution.rank(new double[] {5, 1, 9, 5}));
    }

    @Test
    void elitesAreCopiedUnchanged() {
        GaConfig ga = new GaConfig();
        ga.eliteCount = 3;
        ga.mutationRate = 1.0;
        double[] fitness = {10, 50, 30, 40, 20, 0};
        double[][] population = population(6, 4);
        double[][] next = new Evolution(ga, new Random(1)).nextGeneration(population, fitness,
                Evolution.rank(fitness), null);
        assertEquals(6, next.length, "the population size stays the same");
        assertArrayEquals(population[1], next[0], "the best network first");
        assertArrayEquals(population[3], next[1]);
        assertArrayEquals(population[2], next[2]);
        assertTrue(next[0] != population[1], "elites are copies, so mutating children can't change them");
    }

    @Test
    void tournamentMostlyPicksTheFitter() {
        GaConfig ga = new GaConfig();
        ga.tournamentSize = 5;
        double[] fitness = new double[100];
        for (int i = 0; i < fitness.length; i++) {
            fitness[i] = i;
        }
        Evolution evolution = new Evolution(ga, new Random(2));
        int topHalf = 0;
        for (int i = 0; i < 1000; i++) {
            if (evolution.tournament(fitness) >= 50) {
                topHalf++;
            }
        }
        // Best of 5 random picks lands in the top half unless all 5 miss it: 1 - 0.5^5 = 97%.
        assertTrue(topHalf > 940 && topHalf < 995, "top half picked " + topHalf + " of 1000 times");

        ga.tournamentSize = 1;
        int randomTopHalf = 0;
        for (int i = 0; i < 1000; i++) {
            if (evolution.tournament(fitness) >= 50) {
                randomTopHalf++;
            }
        }
        assertTrue(randomTopHalf > 430 && randomTopHalf < 570, "size 1 is a plain random pick");
    }

    @Test
    void crossoverTakesEachWeightFromOneParent() {
        double[] mum = new double[1000];
        double[] dad = new double[1000];
        java.util.Arrays.fill(mum, 1);
        java.util.Arrays.fill(dad, 2);
        double[] child = new Evolution(new GaConfig(), new Random(3)).crossover(mum, dad);
        int fromMum = 0;
        for (double w : child) {
            assertTrue(w == 1 || w == 2, "every weight is one parent's");
            if (w == 1) {
                fromMum++;
            }
        }
        assertTrue(fromMum > 430 && fromMum < 570, "about half from each parent, was " + fromMum);
    }

    @Test
    void mutationNudgesAboutTenPercentOfWeights() {
        GaConfig ga = new GaConfig();
        double[] genome = new double[10_000];
        new Evolution(ga, new Random(4)).mutate(genome, null);
        int changed = 0;
        double sumSquares = 0;
        for (double w : genome) {
            if (w != 0) {
                changed++;
                sumSquares += w * w;
            }
        }
        assertTrue(changed > 900 && changed < 1100, "mutation rate 0.1, changed " + changed);
        double spread = Math.sqrt(sumSquares / changed);
        assertEquals(ga.mutationStrength, spread, 0.03, "nudges have standard deviation 0.3");
    }

    @Test
    void frozenWeightsAreNotMutated() {
        GaConfig ga = new GaConfig();
        ga.mutationRate = 1.0;
        boolean[] frozen = {true, false, true, false};
        double[] genome = new Evolution(ga, new Random(5)).mutate(new double[4], frozen);
        assertEquals(0, genome[0]);
        assertEquals(0, genome[2]);
        assertTrue(genome[1] != 0 && genome[3] != 0);
    }

    @Test
    void randomGenomeStaysInRange() {
        GaConfig ga = new GaConfig();
        for (double w : new Evolution(ga, new Random(6)).randomGenome(1000)) {
            assertTrue(Math.abs(w) <= ga.initialWeightRange);
        }
    }
}

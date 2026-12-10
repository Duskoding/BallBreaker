package duskis.ai;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import duskis.engine.BrickBreakerEngine;
import duskis.engine.GameConfig;
import org.junit.jupiter.api.Test;
import org.neuroph.core.NeuralNetwork;

class TransplantTest {
    private final GameConfig config = new GameConfig();

    @Test
    void bundledNetworkIsTheAimingOne() {
        assertEquals(InputSet.TARGET.size(config), BundledNetwork.load().orElseThrow().getInputsCount());
        assertEquals(InputSet.BASIC.size(config),
                BundledNetwork.load(BundledNetwork.BEFORE_AIMING).orElseThrow().getInputsCount());
    }

    @Test
    void transplantedNetworkPlaysExactlyLikeTheOriginal() {
        NeuralNetwork<?> trained = BundledNetwork.load(BundledNetwork.BEFORE_AIMING).orElseThrow();
        NeuralNetwork<?> bigger = NetworkFactory.create(8, InputSet.TARGET, config);
        bigger.setWeights(NetworkFactory.transplant(trained, bigger));

        // Same game, both networks: every move must be the same.
        BrickBreakerEngine a = new BrickBreakerEngine(config);
        BrickBreakerEngine b = new BrickBreakerEngine(config);
        a.reset(21);
        b.reset(21);
        NeuralController original = new NeuralController(trained);
        NeuralController grown = new NeuralController(bigger);
        for (int i = 0; i < 3000 && !a.isOver(); i++) {
            assertEquals(original.decide(a), grown.decide(b), "step " + i);
            a.step(original.decide(a));
            b.step(grown.decide(b));
        }
        assertEquals(a.score(), b.score());
    }

    @Test
    void sameShapeCopiesEveryWeight() {
        NeuralNetwork<?> trained = BundledNetwork.load(BundledNetwork.BEFORE_AIMING).orElseThrow();
        NeuralNetwork<?> copy = NetworkFactory.create(8);
        Double[] expected = trained.getWeights();
        // getWeights() returns Double[]; compare as primitives.
        double[] actual = NetworkFactory.transplant(trained, copy);
        double[] want = new double[expected.length];
        for (int i = 0; i < want.length; i++) {
            want[i] = expected[i];
        }
        assertArrayEquals(want, actual, 0);
    }

    @Test
    void trainingCanStartFromTheBundledNetwork() {
        GaConfig ga = new GaConfig();
        ga.populationSize = 12;
        ga.generations = 2;
        ga.gamesPerNetwork = 1;
        ga.validationGames = 2;
        ga.saveBestTo = null;
        ga.threads = 2;
        ga.inputSet = InputSet.TARGET;
        ga.startFrom = "bundled";
        // The bundled network is the aiming one (8 inputs, 12 hidden); continuing from it must work
        // too, and training grows to its hidden layer size even though GaConfig defaults to 8.
        TrainingResult result = new GeneticTrainer(ga, config).train(stats -> { });
        assertEquals(12, ga.hiddenNeurons);
        assertEquals(NetworkFactory.weightCount(12, InputSet.TARGET, config), result.champion().length);
    }

    @Test
    void sixInputNetworkIsBundled() {
        assertEquals(NetworkFactory.INPUTS,
                BundledNetwork.load(BundledNetwork.SIX_INPUT).orElseThrow().getInputsCount());
    }
}

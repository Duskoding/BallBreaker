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
        assertEquals(InputSet.TARGET_LANDING.size(config), BundledNetwork.load().orElseThrow().getInputsCount());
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
        // The bundled network is the imitation-trained one (9 inputs, 24 hidden); continuing from it
        // must work too. Training takes its hidden layer size and its inputs, even though GaConfig
        // defaults to 8 hidden and this run asked for TARGET's 8 inputs.
        TrainingResult result = new GeneticTrainer(ga, config).train(stats -> { });
        assertEquals(24, ga.hiddenNeurons);
        assertEquals(InputSet.TARGET_LANDING, ga.inputSet);
        assertEquals(NetworkFactory.weightCount(24, InputSet.TARGET_LANDING, config), result.champion().length);
    }

    @Test
    void sixInputNetworkIsBundled() {
        assertEquals(NetworkFactory.INPUTS,
                BundledNetwork.load(BundledNetwork.SIX_INPUT).orElseThrow().getInputsCount());
    }
}

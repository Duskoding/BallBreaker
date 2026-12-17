package duskis.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;

import duskis.engine.GameConfig;
import org.junit.jupiter.api.Test;

class StartFromBiggerNetworkTest {

    @Test
    void trainingFromBiggerNetworkKeepsItsHiddenLayer() {
        GaConfig ga = new GaConfig();
        ga.populationSize = 6;
        ga.generations = 1;
        ga.gamesPerNetwork = 1;
        ga.validationGames = 1;
        ga.saveBestTo = null;
        ga.inputSet = InputSet.TARGET;
        ga.startFrom = "src/main/resources/experiments/imitation-landing.nnet";
        // hiddenNeurons is left at its default of 8.
        TrainingResult r = new GeneticTrainer(ga, new GameConfig()).train(stats -> { });
        // That network has 24 hidden neurons and the landing input: training keeps both.
        assertEquals(24, ga.hiddenNeurons);
        assertEquals(InputSet.TARGET_LANDING, ga.inputSet);
        assertEquals(NetworkFactory.weightCount(24, InputSet.TARGET_LANDING, new GameConfig()), r.champion().length);
    }
}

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
        ga.startFrom = "src/main/resources/experiments/h12_g10_s21.nnet";
        // hiddenNeurons is left at its default of 8.
        TrainingResult r = new GeneticTrainer(ga, new GameConfig()).train(stats -> { });
        assertEquals(12, ga.hiddenNeurons);
        assertEquals(NetworkFactory.weightCount(12, InputSet.TARGET, new GameConfig()), r.champion().length);
    }
}

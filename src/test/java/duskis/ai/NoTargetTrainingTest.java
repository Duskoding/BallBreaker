package duskis.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import duskis.engine.GameConfig;
import org.junit.jupiter.api.Test;

class NoTargetTrainingTest {
    @Test
    void configCopyIsIndependent() {
        GameConfig original = new GameConfig();
        original.seed = 77;
        GameConfig copy = original.copy();
        assertEquals(77, copy.seed);
        copy.targetBrick = false;
        assertTrue(original.targetBrick, "changing the copy must not change the original");
    }

    @Test
    void someTrainingGamesHaveNoTargets() {
        GaConfig ga = new GaConfig();
        ga.populationSize = 6;
        ga.generations = 1;
        ga.gamesPerNetwork = 5;
        ga.noTargetGames = 2;
        ga.validationGames = 10;
        ga.saveBestTo = null;
        ga.threads = 2;
        ga.inputSet = InputSet.TARGET;
        ga.startFrom = "bundled";
        TrainingResult result = new GeneticTrainer(ga, new GameConfig()).train(stats -> { });

        // Validation plays 10 games in the same 2-of-5 mix: 4 without targets.
        int withoutTargets = 0;
        for (Evaluation e : result.championScore().games()) {
            if (e.targetsHit() == 0) {
                withoutTargets++;
            }
        }
        assertTrue(withoutTargets >= 4, "expected at least 4 games with no targets, got " + withoutTargets);
        assertFalse(result.championScore().games().stream().allMatch(e -> e.targetsHit() == 0),
                "the other games should have targets");
    }
}

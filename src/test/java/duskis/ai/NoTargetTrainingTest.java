package duskis.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import duskis.engine.Brick;
import duskis.engine.BrickBreakerEngine;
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

    @Test
    void withoutTargetsTheNearestReachableBrickStandsIn() {
        GameConfig noTargets = new GameConfig();
        noTargets.targetBrick = false;
        BrickBreakerEngine game = new BrickBreakerEngine(noTargets);
        game.ball().x = 30;
        double[] in = new double[InputSet.TARGET.size(noTargets)];
        InputSet.TARGET.fill(game, in);

        Brick standIn = InputSet.nearestReachableBrick(game);
        assertEquals(0, standIn.column, "ball at the far left: the leftmost column");
        assertEquals(noTargets.brickRows - 1, standIn.row, "the lowest brick in it");
        assertEquals((standIn.x + standIn.width / 2) / noTargets.width, in[6], 1e-9);
        assertEquals((standIn.y + standIn.height / 2) / noTargets.height, in[7], 1e-9);
    }

    @Test
    void realTargetIsUsedWhenThereIsOne() {
        BrickBreakerEngine game = new BrickBreakerEngine(new GameConfig());
        Brick target = game.target();
        double[] in = new double[InputSet.TARGET.size(game.config())];
        InputSet.TARGET.fill(game, in);
        assertEquals((target.x + target.width / 2) / game.config().width, in[6], 1e-9);
    }
}

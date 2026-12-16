package duskis.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import duskis.engine.Action;
import duskis.engine.BrickBreakerEngine;
import duskis.engine.GameConfig;
import org.junit.jupiter.api.Test;

class TeacherIndependenceTest {

    @Test
    void teacherAgreesWithItselfCompletely() {
        BrickBreakerEngine game = new BrickBreakerEngine();
        TeacherAgreement t = new TeacherAgreement(new AimOracle());
        for (int i = 0; i < 500 && !game.isOver(); i++) {
            game.step(t.decide(game));
        }
        assertEquals(1.0, t.agreement(), 1e-12);
    }

    @Test
    void standingStillAgreesOnlyWhenTeacherAlsoStops() {
        BrickBreakerEngine game = new BrickBreakerEngine();
        TeacherAgreement t = new TeacherAgreement(g -> Action.NONE);
        for (int i = 0; i < 500 && !game.isOver(); i++) {
            game.step(t.decide(game));
        }
        assertTrue(t.agreement() > 0 && t.agreement() < 1, "agreement " + t.agreement());
        t.reset();
        assertEquals(0, t.agreement());
    }

    @Test
    void hidingLandingReplacesItWithBallX() {
        GameConfig config = new GameConfig();
        final BrickBreakerEngine game = new BrickBreakerEngine(config);
        int index = InputSet.TARGET_LANDING.landingIndex(config);
        assertEquals(8, index);
        assertEquals(-1, InputSet.TARGET.landingIndex(config));

        NeuralController plain = new NeuralController(NetworkFactory.create(8, InputSet.TARGET_LANDING, config));
        NeuralController hidden = new NeuralController(NetworkFactory.create(8, InputSet.TARGET_LANDING, config));
        hidden.setHideLanding(true);
        plain.decide(game);
        hidden.decide(game);
        double plainLanding = plain.network().getInputNeurons()[index].getOutput();
        double hiddenLanding = hidden.network().getInputNeurons()[index].getOutput();
        assertEquals(game.predictLandingX() / config.width, plainLanding, 1e-12);
        assertEquals(game.ball().x / config.width, hiddenLanding, 1e-12);
    }

    @Test
    void teacherBonusFadesAndChangesTraining() {
        GaConfig base = small();
        GaConfig withTeacher = small();
        withTeacher.teacherWeight = 5000;
        withTeacher.teacherFadeGenerations = 2;
        TrainingResult a = new GeneticTrainer(base, new GameConfig()).train(s -> { });
        TrainingResult b = new GeneticTrainer(withTeacher, new GameConfig()).train(s -> { });
        // Generation 1 is scored with the bonus, so the best fitness is higher.
        assertTrue(b.history().get(0).best().fitness() > a.history().get(0).best().fitness());
    }

    private static GaConfig small() {
        GaConfig ga = new GaConfig();
        ga.populationSize = 8;
        ga.generations = 3;
        ga.gamesPerNetwork = 1;
        ga.validationGames = 1;
        ga.saveBestTo = null;
        ga.inputSet = InputSet.TARGET;
        return ga;
    }
}

package duskis.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import duskis.engine.Action;
import duskis.engine.BrickBreakerEngine;
import java.awt.event.KeyEvent;
import javax.swing.JPanel;
import org.junit.jupiter.api.Test;

class AssistControllerTest {
    private static final double DT = 1.0 / 60;
    private final JPanel source = new JPanel();
    private final BrickBreakerEngine game = new BrickBreakerEngine();
    private final KeyboardController keys = new KeyboardController();
    /** An "AI" that always moves right, so we can tell when it's in control. */
    private final AssistController assist = new AssistController(keys, g -> Action.RIGHT, 1.0, DT);

    private void press(int key) {
        keys.keyPressed(new KeyEvent(source, KeyEvent.KEY_PRESSED, 0, 0, key, KeyEvent.CHAR_UNDEFINED));
    }

    private void release(int key) {
        keys.keyReleased(new KeyEvent(source, KeyEvent.KEY_RELEASED, 0, 0, key, KeyEvent.CHAR_UNDEFINED));
    }

    @Test
    void aiPlaysFromTheStartUntilYouPressSomething() {
        assertTrue(assist.aiInControl());
        assertEquals(Action.RIGHT, assist.decide(game));
    }

    @Test
    void pressingKeyTakesControlImmediately() {
        press(KeyEvent.VK_LEFT);
        assertEquals(Action.LEFT, assist.decide(game));
        assertFalse(assist.aiInControl());
    }

    @Test
    void aiTakesBackOverAfterOneSecondWithNoInput() {
        press(KeyEvent.VK_LEFT);
        assist.decide(game);
        release(KeyEvent.VK_LEFT);

        int stepsUntilAi = 0;
        while (assist.decide(game) == Action.NONE) {
            stepsUntilAi++;
        }
        assertEquals(60, stepsUntilAi, "one second at 60 steps per second");
        assertTrue(assist.aiInControl());
    }
}

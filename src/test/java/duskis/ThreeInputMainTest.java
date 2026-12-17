package duskis;

import static org.junit.jupiter.api.Assertions.assertEquals;

import duskis.ai.InputSet;
import duskis.engine.GameConfig;
import duskis.gui.AiViewerPanel;
import java.util.List;
import org.junit.jupiter.api.Test;

class ThreeInputMainTest {

    @Test
    void listsOnlyTheThreeInputRoundsNewestFirst() {
        List<AiViewerPanel.Choice> choices = ThreeInputMain.choices(new String[0]);
        assertEquals(3, choices.size());
        assertEquals("3 inputs, final (round 3)", choices.get(0).source());
        for (AiViewerPanel.Choice c : choices) {
            assertEquals(InputSet.PADDLE_TO_TARGET, InputSet.forNetwork(c.network(), new GameConfig()), c.source());
        }
    }
}

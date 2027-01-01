package duskis.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class TrainThreeInputTest {
    @Test
    void eachRoundStartsFromTheOneBefore() {
        String[][] rounds = TrainThreeInput.rounds();
        assertEquals(3, rounds.length);
        assertTrue(Arrays.stream(rounds[0]).noneMatch(a -> a.startsWith("from=")), "round 1 starts from scratch");
        for (int r = 1; r < rounds.length; r++) {
            List<String> args = List.of(rounds[r]);
            String previousOut = Arrays.stream(rounds[r - 1]).filter(a -> a.startsWith("out=")).findFirst()
                    .orElseThrow().substring(4);
            assertTrue(args.contains("from=" + previousOut), "round " + (r + 1) + " starts from round " + r);
            assertTrue(args.contains("hidden=12"));
        }
        for (String[] round : rounds) {
            assertEquals("1000", round[0], "1000 networks per generation");
            assertTrue(List.of(round).contains("inputs=PADDLE_TO_TARGET"));
        }
    }
}

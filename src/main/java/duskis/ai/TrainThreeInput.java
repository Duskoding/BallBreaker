package duskis.ai;

/**
 * Trains the teacher's 3-input AI from scratch with the genetic algorithm, the same 3 rounds that
 * made the bundled {@code three-input.nnet}, each round starting from the one before:
 * <ol>
 *   <li>from random weights: 8 hidden neurons, 1000 networks x 30 generations, 5 games each;</li>
 *   <li>grown to 12 hidden neurons, 20 generations, 10 games each;</li>
 *   <li>20 more generations, 10 games each.</li>
 * </ol>
 * Saves {@code three-input-round1.nnet}, {@code -round2} and {@code -round3} in the project folder.
 * Watch the result with {@code ./gradlew runThree -Pnet=three-input-round3.nnet}.
 *
 * <p>Run with {@code ./gradlew trainThree} or the "Train 3-input AI" run configuration.
 */
public final class TrainThreeInput {
    private TrainThreeInput() {
    }

    /** The genetic algorithm settings of each round, as {@code ./gradlew train} arguments. */
    static String[][] rounds() {
        return new String[][] {
            {"1000", "30", "5", "inputs=PADDLE_TO_TARGET", "seed=42", "out=three-input-round1.nnet"},
            {"1000", "20", "10", "inputs=PADDLE_TO_TARGET", "from=three-input-round1.nnet", "hidden=12", "seed=3",
                "out=three-input-round2.nnet"},
            {"1000", "20", "10", "inputs=PADDLE_TO_TARGET", "from=three-input-round2.nnet", "hidden=12", "seed=4",
                "out=three-input-round3.nnet"},
        };
    }

    public static void main(String[] args) {
        String[][] rounds = rounds();
        for (int r = 0; r < rounds.length; r++) {
            System.out.println();
            System.out.println("=== Round " + (r + 1) + " of " + rounds.length + ": " + String.join(" ", rounds[r]));
            GeneticTrainer.main(rounds[r]);
        }
        System.out.println();
        System.out.println("Done. Watch it: ./gradlew runThree -Pnet=three-input-round3.nnet");
    }
}

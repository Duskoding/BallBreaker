package duskis.ai;

import java.util.List;

/**
 * Everything a training run produced. {@code champion} is the network that did best when every
 * generation's winner was re-tested on {@code validationGames} fresh random starts.
 */
public record TrainingResult(List<GenerationStats> history, double[] champion, int championGeneration,
                             Score championScore) {
}

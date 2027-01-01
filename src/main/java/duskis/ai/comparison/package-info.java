/**
 * Used only to make the <b>comparison AI</b> (the 9-input network in {@code best.nnet}), not the
 * graded 3-input AI, which is trained by the genetic algorithm alone ({@link duskis.ai.GeneticTrainer}).
 *
 * <p>The comparison AI started by copying {@link duskis.ai.comparison.AimOracle}, a hand-written
 * player that works out where to hit the ball, using backpropagation
 * ({@link duskis.ai.comparison.ImitationTrainer}, {@link duskis.ai.comparison.Backprop}). Copying a
 * hand-written player counts as cheating for this project, so none of this code is used by the
 * 3-input AI. The comparison AI was then trained further with the genetic algorithm, scored on game
 * score only, and is kept to show what more inputs and a different starting method can reach.
 */
package duskis.ai.comparison;

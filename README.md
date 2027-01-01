### Ball Breaker

A brick breaker game in Java, with AI players that learn it by **neuroevolution**: Neuroph neural
networks whose weights are evolved by a **genetic algorithm**, 1000 networks per generation, with
fitness based on the score each network gets playing the game.

- **The AI: the 3-input AI** (the teacher's design). It sees only ball x, paddle x, and the angle
  from the paddle to the target brick, and is trained by the genetic algorithm alone. It wins 99% of
  games, and 50% of the bricks it breaks are the target brick (about 10-12% would be chance).
- **For comparison only: a 9-input AI.** It sees more of the game state and aims better (about 77%
  targets, 100% wins), but it started by copying a hand-written aimer, which counts as cheating
  here, so it is not the project's AI. Its imitation code is kept apart, in `duskis.ai.comparison`.

#### How to run it

**In IntelliJ (no terminal needed):** open the Run menu (the dropdown next to the green ▶ at the
top), pick one of these, then press ▶:

| Run configuration | What it opens |
|---|---|
| **3-input AI viewer** | The teacher's 3-input AI playing, with its network drawn live; L switches to its earlier training rounds |
| **Comparison AI viewer** | The 9-input comparison AI, with its network drawn live; L switches to the steps that made it |
| **Play the game** | Play it yourself: ←/→ or A/D to move, R to restart |
| **Train 3-input AI** | Trains the 3-input AI from scratch, all 3 rounds (about 5 minutes on a 4-core computer); saves `three-input-round1/2/3.nnet` in the project folder |

They are shared run configurations in the `.run` folder. If they don't show up, reload the Gradle
project once (Gradle tool window → reload).

**From a terminal:**

| Command | What it does |
|---|---|
| `./gradlew runThree` | 3-input AI viewer (`duskis.ThreeInputMain`; `./gradlew run` does the same) |
| `./gradlew view` | Comparison AI viewer (`duskis.Main --view`) |
| `./gradlew play` | Play the game yourself |
| `./gradlew test` | Run the JUnit tests |
| `./gradlew trainThree` | Train the 3-input AI from scratch, all 3 rounds |
| `./gradlew train --args="..."` | Train a network with the genetic algorithm (see below) |
| `./gradlew runHeadless` | Play 1000 games with no window and print wins, scores and speed |

Either viewer can show any saved network: `./gradlew runThree -Pnet=some.nnet`,
`./gradlew view -Pnet=some.nnet`.

**Viewer keys:** L switch network, Space pause, N step one frame, +/- speed (0.25x to 64x),
R new game, A auto-restart, W show all weights or only active ones, S paddle smoothing (only changes
how the paddle is drawn). The network panel shows every input with its current value, every hidden
neuron and output, and every weight (orange = positive, blue = negative, thicker = bigger, brighter =
more signal right now); the move it picked is outlined. It keeps a tally of games, wins and average
score. The window can be resized and everything scales to fit.

#### The game

- **Concave paddle:** the ball leaves it based only on where it hits: straight up at the centre,
  60° from vertical at either edge but angled back across (hit the right edge and it goes up-left),
  linear in between. `GameConfig.maxBounceAngleDegrees` tunes it.
- **Paddle control:** the paddle speeds up over its first 6 frames of a move and stops dead when
  released, so a tap moves it about 1.4 pixels and it can stop exactly where it should.
- **Bounces:** the ball bounces off a brick at the exact point it touches, so clipping a corner sends
  it off at an angle. After any wall or brick bounce it travels at least 12° from horizontal, so it
  can't get stuck going almost sideways.
- **Random starts:** the paddle starts at a random spot and the ball is served from it at a random
  angle up to 45° either side of straight up. Each brick of the 6 × 10 grid has an 80% chance to be
  there. Everything is seeded, so a game replays exactly.
- **Target brick:** one brick at a time is the target (pulsing outline, crosshair, "x5"). It's always
  the lowest brick left in some column, so the ball can reach it. Breaking it scores 5 times the
  normal points, then a new target is picked.
- **Target streak:** targets hit one after another (no other brick broken and no ball lost in
  between) earn a growing bonus: 2nd in a row +50, 3rd +100, and so on.
- 3 lives. The game is won when every brick is broken.

#### The AI: neural networks evolved by a genetic algorithm

- **Network:** a Neuroph `MultiLayerPerceptron` with one hidden layer (tanh) and 3 outputs: left,
  right, stop. The biggest output is the move, chosen every frame (60 per second).
- **Fitness per game:** bricks × 100 + target bricks × 400 more (so a target is worth 5 bricks) +
  paddle hits × 10 + 200 per target-streak step. A game ends when it's won, when all lives are lost,
  or after **5 paddle hits in a row without breaking a brick**, so it can't go on forever.
  The original formula, used to compare networks fairly, is bricks × 100 + paddle hits × 10.
- **Each network plays several games per generation** and its fitness is the average. Every network
  in a generation plays the same random games; they change every generation, so a network can't
  memorise one game.
- **Each generation:** 1000 networks. The top 10 are kept unchanged; the rest are children of two
  parents picked by tournament (best of 5), with uniform crossover and Gaussian mutation (10% of
  weights, σ 0.3). Settings are in `GaConfig`.
- **Picking the champion:** at the end, every generation's best network plays the same 100 new games,
  and the one with the best average is saved.
- **Training in rounds:** a round can start from an earlier network (`from=some.nnet`) instead of
  random weights. Generation 1 is then an exact copy of it plus 999 mutated copies. `hidden=12`
  can grow its hidden layer: the new neurons start with no effect, so the network first plays
  exactly as before.

#### The 3-input AI (the teacher's design)

- **Inputs:**
  1. ball x (0-1 across the screen)
  2. paddle x (0-1)
  3. the angle from the middle of the paddle's top to the target brick, divided by 60°.
     With target bricks off, the lowest brick in the column nearest the ball stands in.
- **Network:** 3 inputs (+ bias) → 12 hidden neurons (tanh) → 3 outputs, 87 weights. Input set
  `PADDLE_TO_TARGET`; the network's label records it.
- **Training:** the genetic algorithm only (no teacher, no landing hint), in 3 rounds, each starting
  from the previous round's best network:

| Round | Settings | Targets % of bricks | Shots on target | Wins | Misses / game |
|---|---|---|---|---|---|
| 1 | from scratch, 8 hidden, 30 generations, 5 games each (seed 42) | 13.8% | 14.1% | 30% | 0.74 |
| 2 | grown to 12 hidden, 20 generations, 10 games each (seed 3) | 32.9% | 34.1% | 59% | 0.05 |
| 3 (bundled) | 20 more generations, 10 games each (seed 4) | **50.4%** | **59.5%** | **99%** | **0.04** |

Measured on 500 test games with target bricks on. Under the original formula (no target bricks) the
final network scores 5,264 and wins 99% of games.

**Repeated with new seeds:** the whole 3-round recipe was run 3 more times with seeds never used
before (best of 3 seeds per round), and every network was then tested on 1,000 games none of them
had seen:

| Network | Targets % of bricks | Shots on target | Wins | Misses / game |
|---|---|---|---|---|
| bundled (the run above) | 50.5% | 59.3% | 99% | 0.06 |
| repeat A | 44.6% | 51.5% | 93% | 0.34 |
| repeat B | 51.0% | 59.9% | 99% | 0.02 |
| repeat C | 44.0% | 52.7% | 68% | 1.61 |

Every repeat learned to aim (about 4 times chance), and one matched the bundled network. The bundled
network scored the same on the unseen games as on its test games, so its result wasn't luck. Repeat
C aims as well as A but drops more balls: each round kept the seed that aimed best, without looking
at catching.

- **Files:** `src/main/resources/three-input.nnet` (final), and
  `src/main/resources/experiments/three-input-round1.nnet` and `three-input-round2.nnet`.
- **Retrain it:** the **Train 3-input AI** run configuration (`./gradlew trainThree`) runs all 3
  rounds; watch the result with `./gradlew runThree -Pnet=three-input-round3.nnet`. The rounds are:
  1. `./gradlew train --args="1000 30 5 inputs=PADDLE_TO_TARGET seed=42 out=round1.nnet"`
  2. `./gradlew train --args="1000 20 10 inputs=PADDLE_TO_TARGET from=round1.nnet hidden=12 seed=3 out=round2.nnet"`
  3. `./gradlew train --args="1000 20 10 inputs=PADDLE_TO_TARGET from=round2.nnet hidden=12 seed=4 out=round3.nnet"`

Why rounds: from random weights, a network first has to learn to catch the ball; aiming only pays
off once it survives long enough. Each round starts from a network that already does the earlier
part, and rounds 2 and 3 play 10 games per network, so luck in a single game matters less.

#### For comparison: the 9-input AI (not the graded AI)

Kept to show what more inputs and a different starting method can reach. It is **not** the
project's AI: step 1 below copies a hand-written player, which the teacher counts as cheating.

`src/main/resources/best.nnet`, input set `RAW_LINE`, 24 hidden neurons. It sees game state: ball x,
y, vx, vy; paddle x and speed; target x, y; plus one light hint, "line x": where the ball would reach
the paddle's height in a straight line, ignoring the side walls (working out wall bounces is left to
the network).

How it was made:
1. **Imitation** (`./gradlew imitate`, `ImitationTrainer`): a network with the engine's landing
   prediction as an input learned by backpropagation to copy `AimOracle`, a hand-written aimer
   (`experiments/imitation-landing.nnet`).
2. **Genetic algorithm, scored on game score only (no teacher):** the landing prediction was faded
   into the straight-line guess over 10 generations (`landingFade=10 fadeTo=line`,
   `experiments/peeled-line.nnet`), then moved onto raw inputs (`NetworkFactory.convertInputs`) and
   trained 30 more generations.
3. **One more genetic algorithm round**, score only:
   `./gradlew train --args="500 30 10 from=bundled life=-1000 seed=11 mutStrength=0.15"`.

500 new games (shots on target = return shots that hit the target):

| Network (L switches in the Comparison AI viewer) | Shots on target | Targets % of bricks | Score | Wins | Misses |
|---|---|---|---|---|---|
| bundled: raw inputs + line x | 86.2% | 76.7% | 14,200 | 100% | 0.24 |
| previous bundled (before step 3) | 84.6% | 75.9% | 13,998 | 99% | 0.26 |
| `peeled-line.nnet` | 83.4% | 74.4% | 13,519 | 100% | 0.16 |
| `ball-x-only.nnet` (no landing hint at all) | 71.5% | 61.4% | 8,845 | 100% | 0.05 |
| `imitation-landing.nnet` (copied the hand-written aimer) | 82.2% | 74.9% | 13,879 | 100% | 0.02 |

#### Project layout

| Package | What it is | Uses GUI code? |
|---|---|---|
| `duskis.engine` | All game rules. `BrickBreakerEngine.step(Action)` advances one 1/60 s tick. | No |
| `duskis.sim` | Runs games with no window, as fast as possible (`HeadlessRunner`), plus a scripted `TrackingBot`. | No |
| `duskis.ai` | Networks, inputs (`InputSet`), fitness (`FitnessEvaluator`, `TrainingRules`), the genetic algorithm (`GeneticTrainer`), imitation for the comparison AI (`comparison.ImitationTrainer`). | No |
| `duskis.gui` | The Swing window and the AI viewer. | Yes |

Anything that plays the game (keyboard, bot, AI) implements `Controller`, so the same engine runs
with or without a window (`runHeadless` plays about 250 games per second). A test enforces that
`engine`, `sim` and `ai` never import GUI code.

#### More training options

`./gradlew train --args="<population> <generations> <games per network> key=value ..."`. Keys:
`inputs=` (an `InputSet`: `BASIC`, the original 6 inputs; `TARGET`; `TARGET_LANDING`; `TARGET_LINE`;
`TARGET_BALL_X`; `PADDLE_TO_TARGET`; `RAW_LINE`), `hidden=`, `from=`, `seed=`, `out=`, `stop=`
(paddle hits without a brick before a game ends), `life=` (points per missed ball, e.g. -1000),
`target=`, `streak=`, `noTarget=2` (2 of every N games without target bricks), `drillGens=` and
`drills=` (start with catch drills), `mutRate=`, `mutStrength=`, `init=`.
`./gradlew experiments --args="'name key=value ...' ..."` trains setups side by side on several seeds
and tests them on the same 500 games.

Earlier networks kept for comparison: `before-aiming.nnet` and `six-input.nnet` (the original 6
inputs; `six-input.nnet` came from `drillGens=15 drills=40 seed=99`).

#### Write-ups

- `docs/code-walkthrough.md`: a guided tour of the code, and questions a grader might ask.
- `docs/consolidation-report.md`: how the project got here, including the 3-input results.
- `docs/ai-training-findings.md`, `docs/freeroam-findings.md`, `docs/aiming-experiments-results.md`,
  `docs/teaching-experiments-results.md`: the experiments along the way. Some describe training
  options that have since been removed from the code because they didn't help (aim drills, a
  teacher bonus, random moves, other 3-input sets, and others); git history has them.

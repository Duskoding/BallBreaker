### Ball Breaker

A brick breaker game built in Java, split into three packages:

| Package | What it is | Uses GUI code? |
|---|---|---|
| `duskis.engine` | All game rules. `BrickBreakerEngine.step(Action)` advances one 1/60 s tick. | No |
| `duskis.sim` | Runs games with no window, as fast as possible (`HeadlessRunner`), plus a scripted `TrackingBot`. | No |
| `duskis.ai` | Neuroph neural networks trained with a genetic algorithm (`GeneticTrainer`). | No |
| `duskis.gui` | The Swing window: draws the engine and reads the keyboard. | Yes |

Anything that plays the game (keyboard, bot, a future AI) implements `Controller`,
so the same engine runs with or without the GUI. A test enforces that `engine`,
`sim` and `ai` never import GUI code.

**Curved paddle:** the paddle is concave (dips in the middle). The ball leaves
it based only on where it hits: straight up at the centre, 60° from vertical at
either edge but angled back across (hit the right edge and it goes up-left),
linear in between (e.g. halfway to the edge = 30°). Tune it with `GameConfig.maxBounceAngleDegrees`.

**Bounces:** the ball bounces off a brick at the exact point it touches, so clipping a corner
sends it off at an angle. After any wall or brick bounce it travels at least 12° from horizontal
(`GameConfig.minVerticalAngleDegrees`), so it can't get stuck going almost sideways. The paddle
moves in the same small steps as the ball, so it can't jump sideways onto a ball it has missed.

**Paddle control:** the paddle speeds up over its first 6 frames of a move
(`GameConfig.paddleAcceleration`, 0 = full speed at once) and stops dead when released, so a tap
moves it about 1.4 pixels and it can stop exactly where it should. Before, it moved in 8.7 pixel
steps, which was the main reason aimed shots missed. A ball that touches two bricks at once, at
the seam between them, bounces off their combined surface rather than one brick's corner.

**Target brick:** one brick at a time is the target, marked with a pulsing outline, a crosshair
and "x5". It's always the lowest brick left in some column, so the ball can reach it. Breaking it
scores 5 times its normal points, then a new target is picked. `GameConfig.targetBrick` switches
it off; `targetPointsMultiplier` sets the bonus.

**Target streak:** hitting targets one after another (no other brick broken and no ball lost in
between) earns a growing bonus: the 2nd target in a row +50, the 3rd +100, the 4th +150, and so
on (`GameConfig.targetStreakBonus`). The current streak is shown next to the score.

**Brick layout:** same 6 rows × 10 columns, but each brick has an 80% chance to be there
(`GameConfig.brickChance`; 1 gives a full board). Seeded, so a game replays with the same layout.

#### Two viewers: the main program's AIs and the 3-input AI

**In IntelliJ, no terminal needed:** open the Run menu (the dropdown next to the green ▶ at the
top) and pick **3-input AI viewer**, **Main AI viewer** or **Play the game**, then press ▶. These
are shared run configurations in the `.run` folder. If they don't show up, reload the Gradle
project once (Gradle tool window → reload).


| Command | IDE: run this class | What it shows (L switches network) |
|---|---|---|
| `./gradlew run` (or `./gradlew view`) | `duskis.Main` | The main program's AIs: the bundled AI and a few comparisons |
| `./gradlew runThree` | `duskis.ThreeInputMain` | Only the teacher's 3-input AI, and its earlier training rounds |

Either one takes a file instead: `./gradlew view -Pnet=some.nnet`, `./gradlew runThree -Pnet=some.nnet`.

#### The 3-input AI (teacher's inputs)

The teacher's design: **3 inputs**, all read from the game with nothing worked out for the network
beyond one angle. Trained by the **genetic algorithm only**: no teacher, no landing hint.

- **Inputs:**
  1. ball x (0-1 across the screen)
  2. paddle x (0-1)
  3. the angle from the middle of the paddle's top to the target brick, divided by 60 degrees.
     With target bricks off, the lowest brick in the column nearest the ball stands in.
- **Network:** 3 inputs (+ bias) -> 12 hidden neurons (tanh) -> 3 outputs (left, right, stop),
  87 weights. Input set `PADDLE_TO_TARGET`; the network's label records it.
- **Fitness per game:** bricks x 100 + target bricks x 400 more + paddle hits x 10 + 200 per
  target-streak step. A game ends when won, when all 3 lives are lost, or after 5 paddle hits in
  a row without a brick. A network's fitness is its average over its games.
- **Training:** 1000 networks per generation; each generation keeps the top 10 and breeds the rest
  (tournament selection, crossover, mutation). Each round starts from the previous round's best
  network with a new seed:

| Round | Settings | Targets % of bricks | Shots on target | Wins | Misses / game |
|---|---|---|---|---|---|
| 1 | from scratch, 8 hidden, 30 generations, 5 games each (seed 42) | 13.8% | 14.1% | 30% | 0.74 |
| 2 | grown to 12 hidden, 20 generations, 10 games each (seed 3) | 32.9% | 34.1% | 59% | 0.05 |
| 3 (bundled) | 20 more generations, 10 games each (seed 4) | **50.4%** | **59.5%** | **99%** | **0.04** |

  Measured on 500 test games with target bricks on (about 10-12% of bricks would be targets by
  chance). Under the original formula (bricks x 100 + paddle hits x 10, no target bricks) the
  final network scores 5,264 and wins 99%.
- **Files:** `src/main/resources/three-input.nnet` (final) and
  `src/main/resources/experiments/three-input-round1.nnet`, `three-input-round2.nnet`.
- **Retrain it** (three rounds, each starting from the last):
  `./gradlew train --args="1000 30 5 inputs=PADDLE_TO_TARGET seed=42 out=round1.nnet"`, then
  `./gradlew train --args="1000 20 10 inputs=PADDLE_TO_TARGET from=round1.nnet hidden=12 seed=3 out=round2.nnet"`,
  then `./gradlew train --args="1000 20 10 inputs=PADDLE_TO_TARGET from=round2.nnet hidden=12 seed=4 out=round3.nnet"`.
- **Other 3-input sets tried** (code kept, results in `docs/consolidation-report.md`):
  `PADDLE_ANGLE` (ball x, paddle x, paddle's bounce angle at the ball) catches well but can't aim;
  `BALL_PADDLE_TARGET` and `PADDLE_TO_BALL` learned poorly.

#### Run

```
./gradlew run
```

A plain run, or pressing Run on `duskis.Main` in your IDE, opens
the **AI viewer**: the trained AI plays by itself (see below). To play yourself:

```
./gradlew run --args="--play"
```

Controls: ←/→ or A/D to move, R to restart after win/game over.

Other modes:
- `./gradlew run --args="--assist"`: AI takeover. When you're not pressing anything, the
  trained AI (`src/main/resources/best.nnet`) plays; ←/→ takes control back, and it
  returns after 1 s idle. Off by default until the AI plays better.
- `./gradlew run --args="--ai"`: watch the AI play (or `--ai some.nnet` for another network)
- `./gradlew run --args="--bot"`: watch the scripted bot
- `./gradlew view`: **AI viewer**. Watch the trained AI play with its network drawn live
  beside the game: every input (with its current value), hidden neuron and output, and every
  weight (orange = positive, blue = negative, thicker = bigger, brighter = more signal right now).
  The output it picked is outlined. It starts with the current AI; L switches to the next of a
  short list (the heading says which one is playing, e.g. "AI 2/4"):
  1. current: raw inputs + straight-line guess (`best.nnet`)
  2. the step before: straight-line guess with the paddle y input (`experiments/peeled-line.nnet`)
  3. no landing hint at all: it works out where the ball lands itself (`experiments/ball-x-only.nnet`)
  4. where it started: copied the teacher, with the engine's landing prediction
     (`experiments/imitation-landing.nnet`)

  Your own `best.nnet` from the last `./gradlew train` in the project folder is added at the end.
  `./gradlew view -Pnet=some.nnet` picks a file (same as `./gradlew run --args="--view some.nnet"`).
  Keys: Space pause, N step one frame, +/- speed (0.25x to 64x), R new game, A auto-restart,
  W show all weights / only active ones, L switch network, S paddle smoothing. Smoothing (on by
  default) only changes how the paddle is drawn, so the AI's frame-to-frame twitching doesn't make it
  vibrate; the game and the AI play exactly the same either way. The window opens sized to fit your
  screen; drag its edges or maximize it to make it any size you like, and everything scales to fit. If the AI leaves the paddle still for
  3 seconds the viewer says so.
  It also keeps a tally of games, wins and average score.

The paddle starts at a random spot each game, and the ball is served from it at a random angle
up to 45° either side of straight up (also after each lost life). `GameConfig.maxServeAngleDegrees`
sets the range; `randomServeAngle = false` gives a straight-up serve.

#### Run without a GUI

```
./gradlew runHeadless                  # 1000 games
./gradlew runHeadless --args="10000"   # any number
```

Plays the games back to back with no window and prints wins, scores and speed
(about 250 games per second; each game is about 2 minutes of game time).

#### Test

```
./gradlew test
```

#### The main AI: lighter inputs, no teacher in training

The bundled AI (`src/main/resources/best.nnet`, `RAW_LINE`: 9 inputs, 24 hidden) sees only game
state (ball x, y, vx, vy; paddle x and speed; target x, y) plus one light hint, "line x": where
the ball would reach the paddle's height in a straight line, ignoring the side walls. Working out
wall bounces is left to the network. It came from the imitation-trained AI by peeling layers off
with the genetic algorithm, scored on game score only (no teacher):
1. `landingFade=10 fadeTo=line`: the engine's landing prediction is blended into the straight-line
   guess over 10 generations (`experiments/peeled-line.nnet`).
2. `NetworkFactory.convertInputs` to `RAW_LINE` (paddle y folded into the bias, paddle speed added
   at weight 0), then 30 more generations (`mutStrength=0.15`).

500 fresh games (aim rate = return shots that hit the target):

| Network (L switches in the viewer) | Aim rate | Targets / bricks | Score | Wins | Misses |
|---|---|---|---|---|---|
| bundled: raw inputs + line x | 84.6% | 75.9% | 13,998 | 99% | 0.26 |
| `peeled-line.nnet` | 83.4% | 74.4% | 13,519 | 100% | 0.16 |
| peeled and CC10 merged (`mixWith=`; not kept) | 82.9% | 72.7% | 12,763 | 100% | 0.18 |
| `ball-x-only.nnet` (no landing hint at all) | 71.5% | 61.4% | 8,845 | 100% | 0.05 |
| `imitation-landing.nnet` (copied the teacher, previous bundled AI) | 82.2% | 74.9% | 13,879 | 100% | 0.02 |

The teacher's trace: the bundled AI's moves match the teacher's 52% of the time (CC10, which never
saw it: 51%; the imitation AI: 72%), but it still hits the ball within 5 px of the teacher's chosen
spot 97% of the time (that spot is also simply the correct one).

#### Train the AI to aim (imitation)

```
./gradlew imitate                                        # the bundled AI's settings
./gradlew imitate --args="rounds=10 hidden=24 seed=2 out=imitated.nnet"
./gradlew run --args="--ai imitated.nnet"
```

The bundled AI (`src/main/resources/best.nnet`, 9 inputs = `TARGET_LANDING`, 24 hidden neurons)
learned to aim by copying `AimOracle`, a hand-written player. The oracle works out where the ball
will reach the paddle (`predictLandingX`), then where on the concave paddle it must land to send the
ball at the target, straight or off a side wall, and moves there. It hits the target with 73% of its
return shots. Evolution alone got the networks to 42%: the computation is too hard to find by
random mutation from a network that already plays well.

How the network learns (`ImitationTrainer`, the DAgger method):
- Round 0: the oracle plays 150 games; the network learns its moves by backpropagation
  (`Backprop`, plain stochastic gradient descent on the Neuroph network's weights).
- Rounds 1-10: the network plays (with 10% oracle moves so games go on), the oracle labels every
  position it reaches, and the network learns from everything collected so far. So it also learns
  to recover from its own mistakes.
- The learning rate shrinks to 0.8x each round, and the round that scores best on 300 test games is
  kept. Without the shrinking, results jumped around between rounds.

Results on 1000 fresh games, three training seeds (best.nnet is seed 2):

| | Previous AI (GA, 12 hidden) | Imitation, seeds 1 / 2 / 3 | Hand-written aimer |
|---|---|---|---|
| Score | 4,637 | 9,342 / 9,417 / 9,113 | 9,637 |
| Targets, share of bricks | 37% | 63% / 64% / 63% | 63% |
| Wins | 97% | 100% / 100% / 99% | 100% |
| Missed balls per game | 0.52 | 0.08 / 0.02 / 0.05 | 0 |
| Original formula, no targets (cleared) | 5,119 (92%) | 5,227 / 5,233 / 5,231 (99-100%) | |

With the accelerating paddle (13 December) the hand-written aimer hits the target with 88% of
its return shots (was 73%), and the bundled network, unchanged, now gets 75% of its bricks from
targets (was 63%), score 13,878, 100% wins, 0.02 missed balls per game over 500 fresh games.
Networks retrained for the new paddle (`inputs=TARGET_LANDING_MOTION`, which adds the paddle's
speed; 32 hidden, 15 rounds, `decay=0.85`) reached 75-77% in two of three seeds but stalled at
58% in the third, so the bundled network was kept.

Without the landing input, imitation stalls at about 38% of shots on target: the network needs
to be told where the ball will come down. `./gradlew train ... from=bundled` still works on the new
network; training takes its hidden layer size and inputs.

#### Train the AI (genetic algorithm)

```
./gradlew train                        # 1000 networks x 30 generations x 3 games
./gradlew train --args="200 10 5"      # population, generations, games per network
./gradlew run --args="--ai best.nnet"  # watch the network you just trained
```

- **Network** (Neuroph `MultiLayerPerceptron`, tanh): 6 inputs (ball x, ball y,
  paddle x, paddle y, ball vx, ball vy, scaled to about -1..1), 8 hidden neurons,
  3 outputs (left, right, stop). The biggest output is the move.
- **Fitness:** bricks hit × 100 + target bricks × 400 more (so a target is worth 5 bricks) +
  paddle hits × 10 + 200 per target-streak step (2nd target in a row +200, 3rd +400, ...;
  `streak=0` switches it off).
- **Aiming:** `inputs=TARGET` adds two inputs, the target brick's x and y, so a network can learn
  to aim at it. With target bricks switched off (`GameConfig.targetBrick = false`), the lowest
  brick in the column nearest the ball stands in as the target, so the aiming AI still plays well
  in the original game.
- **Games without targets in training:** `noTarget=2` plays 2 of every 5 training games with target
  bricks off, so networks are also scored on the original game.
- **Carry on from a trained network:** `from=bundled` (or `from=some.nnet`) starts training from
  an existing network instead of random weights. Its weights are copied into the new network and
  any new inputs start with weight 0, so generation 1 begins by playing exactly like it; the rest
  of generation 1 are mutated copies.
- **Missed balls:** `life=-1000` takes 1000 points off for each ball missed (a lost life).
- **The bundled aiming AI** came from two rounds: `./gradlew train --args="1000 40 5 inputs=TARGET from=bundled"`
  from the network now kept as `before-aiming.nnet`, then the same again with `life=-1000` from that
  result. Over 3000 games it wins 100% and misses no balls, and 29.9% of the bricks it breaks are
  targets (about 10% would be chance). In the second round the penalty made no difference: runs with
  no penalty, `life=-2000` and `paddle=100` gave the identical network, because the winner was
  already one of generation 1's mutated copies and nothing later beat it.
  A third round, after random brick layouts and the streak bonus were added, used
  `./gradlew train --args="1000 40 5 inputs=TARGET from=bundled life=-1000 noTarget=2 seed=7"`.
  On random layouts (original formula, 3000 games) it scores 5,083 without target bricks and 5,135
  with them (boards cleared 81% and 83%). In full games 32% of its bricks are targets, at about 0.4
  missed balls per game. The same run with seed 42 (and with seed 11 and stronger mutation) never beat
  the previous network.
- **CC10, an earlier bundled AI (12 hidden neurons),** came from the `freeroam` experiments, continuing from
  that network: first `hidden=12 games=10 seed=21`, then `seed=3`, then `seed=10` (each
  `./gradlew train --args="1000 20 10 inputs=TARGET from=<previous> life=-1000 noTarget=2 seed=N"`).
  On 500 random-layout games it wins 93% with target bricks (was 87%), 38% of its bricks are targets
  (was 32%), 41% of its return shots hit the target (was 33%), and it averages 12.2 streak steps per
  game (was 8.0). It and the experiment networks from that session are no longer kept in
  the project (git history has them). Details: `docs/freeroam-findings.md`.
- **Random starts:** each network plays several games per generation (default 3)
  and its fitness is the average. Every network in a generation gets the same
  random paddle starts; they change every generation so it can't memorise one game.
- **A game ends** when it's won, all lives are lost, or the ball hits the paddle
  5 times in a row without breaking a brick.
- **Each generation:** the top 10 are kept unchanged. The rest are children of two
  tournament-selected parents (best of 5), with uniform crossover and Gaussian
  mutation (10% of weights, σ 0.3). Settings are in `GaConfig`.
- **Teaching experiments:** `./gradlew experiments --args="'name key=value ...'"` trains and
  tests setups side by side. Keys include `stop`, `life`, `paddle`, `drillGens`, `drills`,
  `inputs`, `seeds`. Findings are in `docs/ai-training-findings.md`.
- **`six-input.nnet`** is the best network that uses only the original 6 inputs (from the
  `Aiming` branch): `./gradlew train --args="drillGens=15 drills=40 seed=99"`, i.e. 15 generations
  of catch drills, then 15 of normal games under the original fitness.
- **Picking the best:** at the end, every generation's winner plays the same 100
  fresh games and the best average is saved to `best.nnet` (git-ignored).
  To make it the AI that ships with the game, copy it to `src/main/resources/best.nnet`.


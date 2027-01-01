# Consolidation report: `Aiming` + `temp-view-aim` → `consoladation`

Two Claude sessions worked in parallel from the same starting point (the catch-drill AI
from `GenAlgTest`, PR #4):

- **`Aiming`**: finding how to train aiming, and why training stalled.
- **`temp-view` / `temp-view-aim`**: an AI viewer, and aiming at target bricks.

`consoladation` holds both. It is `temp-view-aim`, with `Aiming` merged in.

## What each branch did

| | `Aiming` | `temp-view-aim` |
|---|---|---|
| Main goal | Make training teach aiming | See the AI play, then teach it to aim at a target brick |
| Key idea | Serve at a random angle; catch drills first, then normal games | Target bricks worth 5× that the AI can see; carry on training from the existing AI |
| Inputs | The original 6 | The original 6 + target x and y (8) |
| Scoring | The original formula (bricks × 100 + paddle hits × 10, 5-hit stop) | The original formula + 400 per target brick (+ −1000 per missed ball in round 2) |
| Training size | 1000 networks × 30 generations | 1000 networks × 40 generations, 5 games each |
| Network it made | `six-input.nnet` | `best.nnet` |

## Problems and how each branch solved them

| Problem | `Aiming` | `temp-view-aim` |
|---|---|---|
| AI never learned to catch or aim in games | Found the cause: with a straight-up serve, standing still never misses. Added a **random serve angle** (±45°). | Built the same fix independently; kept `Aiming`'s version when merging. |
| AI can't see where to aim | Tried "bricks left per column" inputs and aim drills. **Did not work** (documented in `docs/ai-training-findings.md`). | **Target brick**: one reachable brick at a time is worth 5×, and its position is 2 new inputs. **Worked**: 29% of the bricks it breaks are targets, about 3× chance. |
| Training starts from scratch each time | Catch drills for 15 generations, then 15 generations of normal games. | **Transplant**: copy the trained network into the bigger one, new inputs starting at 0, and carry on training from it. |
| You couldn't watch what the AI is doing | — | **AI viewer**: the game plus the live network (inputs, neurons, weights). It is now the default `./gradlew run`. |
| Paddle looked like it was vibrating | — | Smooth the drawing only (622 → 38 direction flips a minute). The AI itself is unchanged. |
| Viewer showed a weak network that didn't move | — | Start with the bundled network, and warn if the paddle hasn't moved for 3 s. |

## Head to head: same 500 games for every player

All tests use the random serve angle.

**A. Your original game and formula** (no target bricks; bricks × 100 + paddle hits × 10, 5-hit stop)

| Player | Fitness | Bricks / game | Won |
|---|---|---|---|
| PR #4 network (`before-aiming.nnet`) | 5,951 | 55.2 | 14% |
| **`Aiming`: `six-input.nnet`** | **6,179** | 57.2 | **42%** |
| `temp-view-aim`: `best.nnet` | 3,654 | 34.1 | 0% |
| Scripted bot | 6,158 | 56.6 | 28% |

**B. Target bricks in the game, original formula** (the target counts as a normal brick)

| Player | Fitness | Bricks / game | Targets (share of bricks) | Won |
|---|---|---|---|---|
| PR #4 network | 5,949 | 55.2 | 4.3 (8%) | 14% |
| `six-input.nnet` | 6,193 | 57.3 | 6.6 (11%) | 39% |
| **`best.nnet`** | **6,331** | 58.2 | **17.0 (29%)** | **77%** |
| Scripted bot | 6,195 | 57.0 | 6.2 (11%) | 33% |

**C. Target bricks with `temp-view-aim`'s scoring** (+400 per target)

| Player | Fitness | Won |
|---|---|---|
| `six-input.nnet` | 8,818 | 39% |
| **`best.nnet`** | **13,143** | **77%** |

The catch drill (1,000 random drops) is about the same for all three networks: 88–89.5%.

**In short:**

- `best.nnet` is the only network that really aims. It is the best whenever target bricks
  are in the game, even under your original formula.
- Without target bricks, its target inputs are always 0. It then plays too safely, the
  5-hit rule ends its games early, and `six-input.nnet` is better. The other session
  confirmed this on its own 1,000 games (3,536 fitness, 1% of boards cleared).
- `six-input.nnet` is the best network that sticks to your original 6 inputs and
  original game.

## What's in `consoladation`

- **Everything from both branches.** `best.nnet` is the target-aiming network. The
  `Aiming` network is added as `six-input.nnet` and can be picked in the viewer (L key),
  along with `before-aiming.nnet`.
- **5 checkstyle warnings fixed** that came from `temp-view-aim` (CI fails on any
  warning).
- **Tests:** 61 pass, and checkstyle is clean. The other session reviewed the merge and
  confirmed this.

## Departures from the original spec, for you to decide

1. **Target bricks are ON by default, and the default fitness adds +400 per target.** Set
   `targetBrick = false` and `pointsPerTargetBrick = 0` for the original game and formula.
2. **`best.nnet` was trained with 40 generations and 5 games per network**, not 30. Its
   second round also used a −1000 miss penalty. That made no difference: runs with no
   penalty, −2000, or paddle hits worth 100 gave the identical network, so the gains came
   from the extra training.
3. **`six-input.nnet` used catch drills** for its first 15 of 30 generations.
4. **Both branches added the random serve angle** and random paddle start, which you
   asked for.

One caveat on the numbers: `temp-view-aim`'s commit reports 100% wins for `best.nnet`
over 3,000 games. Under the tests here (5-hit stop rule on), it wins 77%, and the other
session's own 1,000-game check found 75% of boards cleared. The difference is the test
conditions, not the network.

## Update, 9 December 2026: `best.nnet` without target bricks

*Added by the `temp-view-aim` session.*

The user asked for `best.nnet` to be fixed for games without target bricks (condition A,
where it scored 3,654 and won 0%).

**The cause:** with no target brick, its two target inputs were 0, 0. That's a value it
never saw in training, so it played badly.

**The fix:** when there are no target bricks, the lowest brick in the column nearest the
ball now stands in as the target (`InputSet.nearestReachableBrick`). The network is
unchanged. Games with target bricks are unaffected.

Original formula (bricks × 100 + paddle hits × 10, 5-hit stop), the same 1,000 games for
each player (seeds 9,000,000+):

| Player | A. no target bricks | B. target bricks |
|---|---|---|
| `best.nnet` before the fix | 3,536, board cleared 1% | 6,331, cleared 75% |
| **`best.nnet` with the stand-in target** | **5,869, cleared 64%** | **6,331, cleared 75%** |
| `six-input.nnet` | 6,239, cleared 45% | 6,231, cleared 45% |

Without target bricks it now clears the board more often than `six-input.nnet`. Its
average is still lower, because a few games go badly (the worst scored 760).
`six-input.nnet` is still the best player for the original game by average fitness.

**Retraining didn't help.** A new option, `noTarget=2`, plays 2 of every 5 training games
without target bricks. It ran twice from `best.nnet` (1000 × 40, 5 games each, `life=-1000`):
once before the stand-in and once after. Both times the winner was generation 1's exact copy
of `best.nnet`, so the result was byte-identical. None of the 40,000 mutated networks beat
it. `best.nnet` is therefore unchanged. Only the stand-in target is new.

## Update, 9 December 2026: random brick layouts and the target streak

Two changes you asked for, made in `consoladation` by both sessions working together:

- **Random brick layout:** the same 6 × 10 grid, but each brick has an 80% chance to be
  there (`GameConfig.brickChance`). Missing bricks just leave gaps; nothing moves or
  overlaps. The layout is seeded, so a seed replays the same layout.
- **Target streak bonus:** targets hit one after another (no other brick broken and no
  ball lost in between) earn a growing bonus.
  - In the game: +50 for the 2nd in a row, +100 for the 3rd, and so on.
  - In the training fitness: +200 per streak step.
  - The streak is shown next to the score.
- **`best.nnet` retrained with the streak** by the other session: from `best.nnet`, seed 7,
  1000 × 40, 5 games each. Unlike the three retrains before it, this one beat the old
  network.

Same 500 random-layout games for every player (seeds 1,000,000+). Fitness is lower than
before only because boards now average about 48 bricks instead of 60.

| Player | A. no target bricks, original formula | B. target bricks, original formula | Targets (share of bricks) |
|---|---|---|---|
| `six-input.nnet` | 4,993, won 49% | 5,011, won 49% | 13% |
| `best.nnet` before the streak retrain | 4,663, won 66% | 5,072, won 76% | 29% |
| **`best.nnet` now** | **5,104, won 81%** | **5,145, won 87%** | **32%** |
| Scripted bot | 4,913, won 31% | 4,966, won 31% | 12% |

- **`best.nnet` is now the best player in every test**, including your original game and
  formula with no target bricks, where `six-input.nnet` used to lead.
- **More aiming:** on the other session's 3,000-game test, streak steps per game went from
  7.5 to 8.2, and targets from 30% to 32% of bricks.
- **Cost:** it misses slightly more often (0.4 balls per game, against almost 0 before),
  but it still wins more.

## Update, 10 December 2026: freeroam experiments, a better aiming AI

Both sessions spent about an hour on the `freeroam` branch trying ways to improve aiming.
Full details are in [`freeroam-findings.md`](freeroam-findings.md).

- **Tried:**
  - a landing-point input
  - a near-miss reward
  - target-focused scoring
  - random moves during training
  - training from scratch
  - many seeds
  - 12 and 16 hidden neurons
  - 10 games per network
  - chaining runs, each continuing from the previous best
- **What worked:** 12 hidden neurons with 10 games per network (the other session), then
  chaining continuations with new seeds (this session).
- **What didn't:**
  - The landing input never got used once the network was strong.
  - Scoring changes made no difference starting from a strong network.
  - Random moves didn't improve aiming, though at 10% they cut misses to 0.08 per game.
  - Training from scratch with the extra inputs failed.
- **New `best.nnet` (12 hidden neurons):** on the same 500 random-layout games:

| | Previous `best.nnet` | **New `best.nnet`** |
|---|---|---|
| Wins, target bricks (B) | 87% | **93%** |
| Wins, no target bricks (A) | 81% | **83%** |
| Targets (share of bricks) | 32.0% | **38.4%** |
| Return shots that hit the target | 33.3% | **41.4%** |
| Streak steps per game | 7.95 | **12.18** |
| Misses per game | 0.42 | **0.35** |
| Fitness, original formula (A / B) | 5,104 / 5,145 | 4,990 / 5,171 |

The new network aims much better and wins more. Its average fitness without target bricks
is slightly lower (4,990 against 5,104): it goes after targets instead of the nearest
bricks. The previous network is kept as `src/main/resources/experiments/previous-best.nnet`.

**Code added to `consoladation`:**
- The landing input (`InputSet.TARGET_LANDING`).
- Aim tracking (`shotsTaken`, `shotsOnTarget`, `aimCloseness`), with the `aim=N` reward.
- Random moves during training (`noise=p`).
- The other session's transplant into a wider hidden layer.
- Training from a bigger network keeps its hidden layer size.
- The experiment networks, in `src/main/resources/experiments/`.

## Update, 11 December 2026: bounce physics from pull request 5

Pull request 5 (someone else's AI, written against `main`) suggested several physics fixes. Three
were taken, keeping the concave paddle and the automatic random serve:

- Brick bounces use the circle-to-rectangle contact point. Before, a ball moving straight up that
  clipped a brick's corner broke the brick without bouncing.
- The paddle moves in the same sub-steps as the ball, so it can't jump sideways onto a ball that
  is already level with its top face.
- After a wall or brick bounce the ball travels at least 12° from horizontal.

Each has a test in `BouncePhysicsTest` that fails on the old engine. Three tests that relied on the
ball going straight up the seam between the two middle columns now use 9 columns (the middle is a
brick, not a seam) or follow the ball.

best.nnet under the new physics (1000 games; original formula is bricks x 100 + paddle hits x 10):

| | Old physics | New physics |
|---|---|---|
| Original formula, no targets | 5008 (cleared 85%) | 5119 (cleared 92%) |
| Original formula, with targets | 5125 (cleared 92%) | 5111 (cleared 92%) |
| Targets share of bricks | 37.4% | 37.7% |
| Misses per game | 0.35 | 0.50 |
| Wins | 99% | 97% |

Two retrains from best.nnet under the new physics (seeds 5 and 17, 1000 x 20 generations,
10 games each) returned best.nnet unchanged, so it stays.

## Update, 11 December 2026: aiming by imitation

A hand-written aimer (`AimOracle`) showed how far aiming can go: 73% of return shots on target,
against 42% for the evolved network. The genetic algorithm had stalled, so networks now learn to
aim by copying the oracle (`ImitationTrainer`, DAgger with a shrinking learning rate, then keep the
best round). With the landing input and 24 hidden neurons, three seeds all reach the oracle's level
(1000 fresh games: score 9,113-9,417, 63-64% of bricks are targets, 99-100% wins, 0.02-0.08 missed
balls per game, against 4,637 / 37% / 97% / 0.52 before). Seed 2 is the new best.nnet; the
previous one is `experiments/ga-cc10.nnet`. Training from a network now also keeps its inputs, and
copying weights refuses to drop inputs. Full table in the README.

## Update, 13 December 2026: why aimed shots missed, and a finer paddle

Classifying 19,619 of the hand-written aimer's shots: 13% missed because the paddle couldn't stop
at the right spot (it moved in 8.7 px steps; a few pixels is several degrees), 8% clipped a
neighbouring brick despite good positioning, 5% had targets beyond the paddle's 60 degrees, and
1% had another brick in the way. Paddle speed itself was never the problem.

Changes: the paddle now speeds up over 6 frames and stops dead (a tap moves 1.4 px); a ball
touching two bricks at once bounces off their combined surface; the aimer stops short and taps
into place, and aims as steeply as it can at out-of-reach targets (straight up repeated the same
path up an empty column forever once positioning was exact). Result: the aimer hits 88% of shots
(was 73%). The bundled network, without retraining, went from 63% to 75% of bricks being targets
(500 games: score 13,878, 100% wins, 0.02 misses). Retrained networks with the paddle's speed as
an extra input reached 75-77% in two seeds and 58% in a third, so the bundled network stays.
`ImitationTrainer` now saves its best round as it goes (a 30-minute limit stopped the last runs
before they saved).

## Update, 17 December 2026: the teacher's 3-input AI

The teacher asked for an AI that works with very few inputs and nothing calculated for it (no
landing prediction, no copying the hand-written aimer). After trying several 3-input designs, the
teacher's final choice is **ball x, paddle x, and the angle from the paddle to the target brick**
(`InputSet.PADDLE_TO_TARGET`). It is trained by the genetic algorithm only.

**Designs tried** (from scratch, 1000 networks x 30 generations, best of 6 runs; 500 test games):

| Inputs | Targets % of bricks | Wins | Note |
|---|---|---|---|
| ball x, paddle x, paddle's bounce angle at the ball | 12% | 41-45% | catches 88% of drops but can't see the target |
| ball x, paddle x, target angle measured from the ball | ~10% | low | 18-43 bricks per game |
| ball x, paddle x, angle from paddle to ball | (stopped early) | | superseded by the teacher's clarification |
| **ball x, paddle x, angle from paddle to target** | 13.8% | 30% | the teacher's design; chosen |
| (4 inputs: bounce angle + target angle, for comparison) | 46-52% | 93-100% | aims well from scratch |

**Improving the teacher's design** (each round starts from the previous best, with a new seed):

| Round | Settings | Targets % | Shots on target | Wins | Misses / game |
|---|---|---|---|---|---|
| 1 | from scratch, 8 hidden, 5 games per network | 13.8% | 14.1% | 30% | 0.74 |
| 2 | 12 hidden, 10 games per network (3 seeds: 26-33%) | 32.9% | 34.1% | 59% | 0.05 |
| 3 | 20 more generations (3 seeds: 46-50%) | **50.4%** | **59.5%** | **99%** | **0.04** |

Bigger starting weights (from scratch, 12 hidden) were tried too and did worse (8-14% targets).
Round 3 is bundled as `three-input.nnet`. Under the original formula without target bricks it
scores 5,264 and wins 99%. Watch it with `./gradlew runThree`.

**Why it needed several rounds:** to aim, the network needs where the ball is relative to the
paddle (ball x minus paddle x). Evolution has to discover that subtraction, and the difference is
small on the 0-1 scale. A bigger hidden layer, 10 games per network (less luck in selection) and
restarting from the best network with fresh seeds got it there.

**Caveat:** the best of three seeds was kept in each round, judged partly on the same 500 test
games reported here, so these numbers are slightly optimistic. Rerunning the recipe with new seeds
would confirm them.

## Update, 1 January 2027: cleanup for grading

Training options and input sets that didn't help were removed from the code, so the project shows
its core design first. Removed: the other 3-input and 4-input sets (`PADDLE_ANGLE`,
`PADDLE_TARGET_ANGLES`, `BALL_PADDLE_TARGET`, `BALL_TWO_ANGLES`, `PADDLE_TO_BALL`), the board inputs
(`HITS_SINCE_BRICK`, `BRICK_COLUMNS`, `HITS_AND_COLUMNS`), `RAW_TARGET`, `TARGET_LANDING_MOTION`, aim
drills, drills mixed into game generations, the aim-closeness reward, random moves (`noise=`), the
teacher bonus (`teacher=`), landing dropout, the landing pretrainer, network merging (`mixWith=`) and
the early paddle-acceleration curriculum. The sections above still describe them; git history (before
this update) has the code.

Nothing that made a bundled network was removed, and the cleanup changed no results: all 9 bundled
networks play the same 100 test games exactly as before, and training runs with the same seed
produce the same network as before.

**Same day: the 3-input AI is the project's AI.** The 9-input network (`best.nnet`) is kept as a
labelled comparison, because it started by copying a hand-written aimer. Its imitation code
(`ImitationTrainer`, `AimOracle`, `Backprop`) moved to the package `duskis.ai.comparison`, whose
package note explains this. Running `duskis.Main` with no arguments (or `./gradlew run`) now opens
the 3-input AI viewer; the 9-input AI has the **Comparison AI viewer** run configuration (`./gradlew view`).

**Same day: the 3-input result confirmed.** The 3-round recipe was rerun 3 times with new seeds (A:
101-123, B: 201-223, C: 301-323; best of 3 seeds per round, picked by target share on the 500 games
from seed 1,000,000), then all were tested on 1,000 unseen games (seeds 77,000,000+): bundled 50.5%
targets / 99% wins, A 44.6% / 93%, B 51.0% / 99%, C 44.0% / 68% (1.61 misses per game). This
answers the caveat above: the bundled network held up on unseen games, and the recipe reliably
learns to aim, with the catching varying between runs.

**Same day: one-click retraining reproduces the 3-input AI exactly.** The **Train 3-input AI** run
configuration (`./gradlew trainThree`, class `TrainThreeInput`) runs the 3 rounds in a row. On this
machine (4 cores) it produced `three-input-round1.nnet`, `-round2` and `-round3` byte-identical to the
bundled networks. The genetic algorithm's operators also moved into their own class, `Evolution`,
with unit tests, without changing any training result. `docs/code-walkthrough.md` is a guided tour of
the code.

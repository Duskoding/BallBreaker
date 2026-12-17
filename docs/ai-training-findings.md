# Why the AI stops improving: training findings

## The setup

- **Network:** Neuroph multilayer perceptron with 6 inputs (ball x, ball y, paddle x,
  paddle y, ball vx, ball vy), 8 hidden neurons and 3 outputs (left, right, stop).
  The strongest output is the move.
- **Fitness:** bricks hit × 100 + paddle hits × 10.
- **A game ends** when it's won, when all 3 lives are lost, or when the ball hits the
  paddle 5 times in a row without breaking a brick.
- **Genetic algorithm:** 1000 networks per generation, 30 generations. Each network plays
  3 games from random paddle starts and its fitness is the average.
- **Paddle:** concave. A centre hit goes straight up; an edge hit goes 60° back across.

## What we see

- **Flat population:** the population's average fitness hardly moves over 30 generations
  (about 800 → 870).
- **Weak champion:** the best network breaks about 24 of 60 bricks per game and loses all
  3 lives in almost every game.
- **Hardly moves:** it chooses "stop" 95% of the time.
- **Repeats itself:** when the ball bounces straight up and down, the AI never tries
  anything different.

## Why it happens

### 1. A good catcher gets stuck, then cut off

The easiest way to catch is to line the paddle up under the ball. With the concave
paddle, a centre hit sends the ball **straight up**:

1. It breaks a brick in the column above, falls straight down, and is caught at the
   centre again.
2. After about 6 trips that column is empty. The ball now flies up the empty gap,
   bounces off the ceiling and comes straight back down, forever.
3. After 5 of those hits the "5 paddle hits without a brick" rule ends the game.

A perfect catcher breaks only about 7 bricks, because the ball never moves sideways to
reach the other columns.

### 2. The network can't notice it's stuck

The network only sees the 6 numbers describing **right now**. It never sees the bricks
and has no memory of earlier moves. On every trip up the empty column those 6 numbers
are identical, so it makes the identical choice. Its weights are also fixed during a
game; learning only happens between generations. So no network can realise mid-game
that it isn't hitting anything and change.

### 3. The fitness rewards luck over catching

| Player (tested on the same 500 random starts) | Bricks / game | Fitness | How games ended |
|---|---|---|---|
| Stand still | 6.8 | 781 | always stuck (5-hit rule) |
| Perfect catcher, centre | 6.7 | **778** | always stuck |
| Perfect catcher, 30% off centre | 26.1 | 2,819 | always stuck |
| Perfect catcher, 50% off centre | 35.7 | 3,787 | always stuck |
| **Trained AI** | **~24** | **~2,500** | lost all lives in ~99% |
| Scripted bot (random catch spot each time) | 57.0 | 6,197 | 30% won, 70% stuck |

The "perfect catcher" rows are simple hand-written players that use only the same 6
inputs.

Catching the ball at the centre, which is the first thing a learner would discover,
scores **less than flailing around**. A network that drops the ball still breaks bricks
by luck on the way, and at 100 points a brick against 10 a paddle hit, luck dominates
the score. The genetic algorithm is doing its job: it selects what the fitness rewards,
and the fitness doesn't reward catching.

### 4. Tuning the genetic algorithm doesn't fix it

We kept the inputs, the fitness, 1000 networks and 30 generations fixed, and tried
different genetic algorithm settings:

| Run | Start weights | Mutation σ | Other change | GA seed | Lost all 3 lives (of 500) | Bricks / game |
|---|---|---|---|---|---|---|
| Current settings | ±1 | 0.3 | none | 42 | 497 | 23.8 |
| | ±3 | 0.6 | none | 42 | 470 | 20.4 |
| | ±3 | 0.6 | 4 hidden neurons | 42 | 213 | 21.9 |
| | ±3 | 0.6 | 16 hidden neurons | 42 | 332 | 22.5 |
| | ±3 | 1.0 | mutation rate 5% (instead of 10%) | 42 | 479 | 23.4 |
| | ±3 | 0.6 | tournament of 3, 50 elites | 42 | 500 | 23.3 |
| | ±5 | 1.0 | none | **42** | **181** | **34.9** |
| | ±5 | 1.0 | none | **7** | **387** | 24.9 |
| | ±5 | 1.0 | none | **99** | **496** | 22.4 |
| | ±5 | 1.0 | 4 hidden neurons | 42 | 491 | 23.1 |
| | ±5 | 1.0 | 16 hidden neurons | 42 | 354 | 21.4 |
| | ±5 | 0.5 | none | 42 | 500 | 28.3 |
| | ±5 | 1.0 | 5 games per network | 42 | 402 | 24.8 |
| | ±10 | 2.0 | none | 42 | 500 | 35.7 |

All runs kept the same 6 inputs, fitness, 1000 networks and 30 generations. "GA seed" is
the genetic algorithm's own random seed, so rows that differ only by seed have identical
settings.

The best result (181) was luck: the same settings with seeds 7 and 99 fell back to 387 and 496.
Most rows were run with only one seed, so any single good number (like 213) may be luck too.
No setting reliably teaches catching, because the problem is what the fitness rewards,
not how the search runs.

## Possible solutions

To teach **catching first** (not aiming yet):

| Option | What changes | Pros | Cons |
|---|---|---|---|
| **A. Penalise lost lives** (recommended) | Keep bricks × 100 + paddle hits × 10, but subtract points (e.g. 200) for each missed ball. | Smallest change. Dropping the ball finally costs something, so catching pays. | One new number to choose. |
| **B. Paddle hits worth more** | For the catching stage, paddle hits worth 100 instead of 10. | Directly rewards catching. | Still stopped by the 5-hit rule after the column clears. |
| **C. Loosen the 5-hit stop** | Allow e.g. 20 hits without a brick before stopping. | A good catcher isn't cut off right after its column clears. | Doesn't by itself make catching beat flailing; games run longer. |
| **D. A + C together** | Both. | Strongest signal for catching. | Two changes at once, so harder to tell which helped. |

Later, for **aiming** (these change the inputs, so they belong to the next stage):

- **E. Add "paddle hits since the last brick" as an input.** The network can then
  notice it's stuck and learn to move so the ball comes off at an angle.
- **F. Let the network see the bricks**, for example how many bricks are left in each
  column. Then it can aim at the bricks that remain.

## How these numbers were measured

- **Test games:** every row was scored on the same 500 random paddle starts. These were
  not used in training.
- **Training runs:** about 40 s each on a 4-core machine (15–200 s in the teaching experiments).
- **Bug fixed along the way:** nearby seeds (1000, 1001, …) gave almost identical paddle
  starts, because `java.util.Random` produces near-identical first numbers for
  consecutive seeds. The engine now scrambles the seed in `reset(seed)`. This affected
  only one comparison run before the fix, never training.

## Teaching experiments (branch `GenAlgTest`)

We tried every option above, plus a new one (G, catching drills). Each setup was trained
3 times with different GA seeds, always with **1000 networks × 30 generations**. Every
champion was then tested the same way:

- **Catch drill (the key number):** 1000 times, the paddle starts at a random spot and
  the ball is dropped from a random spot at a random downward angle. The score is the
  share it catches.
  - Standing still catches 15.6%, by luck.
  - A perfect hand-written follower catches 89.5%. Some drops can't be reached in time.
- **Full games:** the same 500 random starts, scored with the original rules.

Full per-seed results are in [`teaching-experiments-results.md`](teaching-experiments-results.md).
To rerun them: `./gradlew experiments --args="'name key=value ...'"`.

### Results (average of 3 GA seeds)

| Setup | Catch drill | Misses / game | Bricks / game | Lost all lives | Won |
|---|---|---|---|---|---|
| *Stand still (reference)* | *15.6%* | *0.00* | *6.9* | *0%* | *0%* |
| *Scripted bot (reference)* | *89.5%* | *0.00* | *56.8* | *0%* | *31%* |
| Original rules | 15.6% | 2.86 | 23.6 | 91% | 0% |
| A. Lost life −200 | 14.7% | 2.50 | 22.3 | 69% | 0% |
| A. Lost life −500 | 17.7% | 2.08 | 21.0 | 40% | 0% |
| B. Paddle hit 100 | 15.6% | 2.55 | 24.5 | 68% | 0% |
| A+B. Paddle hit 100, lost life −200 | 16.4% | 2.63 | 23.1 | 73% | 0% |
| C. Stop after 20 hits | 48.3% (61, 17, 67) | 2.49 | 29.9 | 70% | 1% |
| C. Stop after 40 hits | 39.3% (18, 84, 16) | 2.05 | 29.6 | 50% | 2% |
| C. Stop 20 + start weights ±5 | 15.8% | 2.14 | 21.4 | 43% | 0% |
| D. Lost life −200 + stop 20 | 14.0% | 2.45 | 22.4 | 66% | 0% |
| E. "Hits since brick" input + stop 20 | 15.7% | 0.81 | 8.9 | 1% | 0% |
| F. "Bricks per column" inputs + stop 20 | 14.9% | 1.31 | 11.8 | 24% | 0% |
| **G. 30 generations of catch drills** (20 per network) | **69.3%** | 2.40 | 25.5 | 63% | 2% |
| G. Same, GA seeds 1, 2, 3 | 56.7% | 2.96 | 17.3 | 97% | 0% |
| **G. Drills, 40 per network** | **76.7%** (89.5, 75, 65) | 1.86 | 34.8 | 57% | 7% |
| G. Drills, 16 hidden neurons | 63.6% | 2.76 | 21.4 | 84% | 0% |
| G. Drills, start weights ±5 | 63.2% | 2.15 | 25.5 | 53% | 0% |
| G. Drills, 40 per network + start weights ±5 | 60.2% | 2.87 | 16.4 | 91% | 0% |
| G then games: 10 drill generations, then 20 game generations | 46.9% | 2.67 | 27.1 | 82% | 0% |
| G then C: same, with stop after 20 | 16.2% | 2.67 | 26.4 | 79% | 0% |

### What we learned

1. **Normal games can't teach catching, whatever the scoring.** The serve always goes
   straight up, and bricks only reverse the ball's vertical direction. A paddle that
   never moves therefore gets the ball straight back every time and never misses. The
   only thing that ever causes a miss is moving. Games punish moving, so evolution
   settles on standing still.
   - A (penalising misses) made this worse: networks missed less by standing still more,
     and bricks went down.
   - E and F (extra inputs) went the same way: the networks stood still (0.8–1.3 misses,
     9–12 bricks).
2. **Loosening the stop rule (C) sometimes works, but it's a gamble.** Some seeds learned
   to catch very well (84%), while others learned nothing (16–18%). It is also 2–4×
   slower to train.
3. **Catching drills (G) work every time.** All 18 drill-trained runs learned to catch
   (49%–89.5%), against 15.6% for the original setup.
   - **The 6 original inputs are enough to learn catching.** What was missing was a
     training task that rewards it.
   - Drill training is also the fastest: 15–30 s per run, against 40–200 s.
4. **Going back to games afterwards mostly undoes it.** With 10 drill generations
   followed by 20 game generations:
   - With the original rules, catching ended at 15%, 49% and 77% for the three seeds.
   - With stop-after-20, it fell to about 16% for all three.

   Pure drill training averaged 69%. The games reward standing still again.
5. **Drills don't yet turn into reliable game play.** Even good drill catchers often lose
   all their lives in real games (57% on average), except the best one. Real game balls
   come off bricks higher up and at different speeds and angles than the drill drops.

### Best result

**Catch drills for all 30 generations, 40 drills per network, GA seed 42:**
`./gradlew train --args="drillGens=30 drills=40"`.

- **Catching:** 89.5%, the same as a perfect hand-written follower.
- **Games:** 0 misses in 500 games, 55.4 bricks per game, wins 21% of games.
- **Original fitness:** 5,959. The original setup reached 2,544.

This network is bundled on `GenAlgTest` as `src/main/resources/best.nnet`.

**Caution:** with the same settings, seeds 7 and 99 catch 75% and 65% and still lose
balls in games. The method is reliable; how good the very best network is still depends
on the seed.

### Suggested next steps

- **Make drills more like real games:** drop the ball from different heights (up to just
  under the bricks) and at the speeds and angles that brick bounces produce. This should
  close the gap between catching drills and playing games.
- **Then teach aiming:** once catching is solid, train on games while still mixing in some
  drills, so catching isn't forgotten. Then try the E/F inputs and the stop-rule changes
  for aiming.

## Aiming (branch `Aiming`)

Goal: once the AI can catch, teach it to send the ball where the bricks are. Every
setup used 1000 networks × 30 generations, trained with 3 GA seeds, and the same tests
as above. There is also a new **aim drill**: the board is mostly cleared (1–3 columns
keep some bricks), the ball is dropped at a random angle, and the drill succeeds if the
player catches it **and** the return shot hits a brick. Full results are in
[`aiming-experiments-results.md`](aiming-experiments-results.md).

### How much aiming is possible

On the aim drill, with the ball always caught:

| Strategy | Return shot hits a brick |
|---|---|
| Catch at the centre | 31.1% |
| Catch 50% off centre | 49.1% |
| Always catch at the edge (steep return) | 62.6% |
| Best catch spot chosen per drill | **88.9%** |

So aiming is worth up to about +40 percentage points over plain catching.

### Attempt 1: aim drills and board inputs (straight-up serve)

- **Training stages added:** catch drills, then aim drills (1 point for a catch, more for
  hitting a brick), and optionally games with some catch drills mixed in.
- **Board inputs (option F)** report how much of each column is cleared (0 = full).
- **Two bugs fixed along the way:**
  - The column inputs used to read 1.0 for a full board. Ten constant 1.0 inputs swamped
    the hidden neurons, and catching fell from 77% to 52%. They now read 0 for a full
    board.
  - Their weights now start at 0 and are not mutated during catch drills. Otherwise they
    drift to random values while nothing can select them, then disrupt the network as
    soon as bricks start breaking. With both fixes, column inputs no longer hurt
    catching (71% against 77%).
- **Result: no setup learned to aim.** Aim-drill scores of trained networks were 29–37%,
  below what a good catcher gets by luck (45–52%).
  - When hitting a brick is worth a lot, selection chases lucky hits and catching decays.
  - When catching is worth more, the population keeps catching but doesn't improve its
    aim.

### The real blocker: the straight-up serve

The serve always went straight up, and bricks only reverse the ball's vertical
direction. So a paddle that never moved never missed. In real games, standing still was
always safe, and only moving was ever punished. Games could therefore never teach
catching **or** aiming, and anything learned in drills was undone by later game
generations.

**Fix:** the serve now leaves at a random angle up to 45° either side of vertical, on
every serve (`GameConfig.randomServeAngle`, `maxServeAngleDegrees`). Standing still now
loses every game (it used to lose none).

| Player (500 games) | Bricks / game | Lost all lives |
|---|---|---|
| Stand still, straight serve | 6.9 | 0% |
| Stand still, angled serve | 4.7 | **100%** |

### Attempt 2: with the random serve angle (6 original inputs unless stated)

| Setup (mean of 3 seeds) | Catch drill | Bricks / game | Lost all lives | Won |
|---|---|---|---|---|
| Games only, original rules | 49.7% (was 15.6%) | 22.7 | 82% | 0% |
| Games only, + column inputs | 37.9% | 7.3 | 100% | 0% |
| 10 catch-drill generations → 20 game generations, + column inputs | 49.0% | 11.1 | 99% | 0% |
| 30 generations of catch drills | 76.7% | 32.2 | 66% | 5% |
| 10 catch-drill generations → 20 game generations | 63.9% | 19.7 | 80% | 0% |
| **15 catch-drill generations → 15 game generations** | **75.1%** | **37.1** | **38%** | **15%** |
| 15 catch-drill generations → 15 game generations with drills mixed in | 68.5% | 23.9 | 93% | 3% |
| 15 catch-drill generations → 15 aim-drill generations | 77.1% | 32.9 | 62% | 5% |

### What we learned

1. **With an angled serve, plain games now teach catching.** Using your original rules
   and inputs, catching rose from 15.6% to 49.7%. The 5-hit stop rule hardly ever
   triggers now, because the ball rarely gets stuck in a loop.
2. **Best recipe: catch drills first, then plain games.** With the straight serve, the
   game generations undid the catching. Now they build on it: in the best run, the game
   score climbed from about 2,000 to about 6,400 during the game generations.
3. **The 6 original inputs are enough.** The column inputs still make games training
   worse: networks lose every game, and the champion comes from an early generation.
   Getting those to help is future work.
4. **Seeds still matter.** In the best recipe, 2 of 3 seeds are strong and one is weak
   (13 bricks).

### Best network (bundled on `Aiming`)

`./gradlew train --args="drillGens=15 drills=40 seed=99"`:

| | Catch drill | Bricks / game | Misses / game | Won |
|---|---|---|---|---|
| Previous best (PR 4), angled serve | 89.5% | 55.2 | 0.01 | 14% |
| **New best** | 88.2% | **57.2** | 0.65 | **42%** |
| Scripted bot (reference) | 89.5% | 56.9 | 0.00 | 34% |

It wins three times as often as the previous network, and more often than the scripted
bot.

**Caution:** its aim-drill score (43.8%) is no better than a good catcher gets by luck, so
this is **not yet proof of deliberate aiming**. More likely the game generations taught it
to keep the ball in play from awkward angles and to return it at useful angles, which lets
it finish more boards. Real aiming, where it picks the catch spot from where the bricks
are, is still open.

### Suggested next steps

- **Use more seeds:** train the best recipe with 5–10 seeds and keep the best. Each run
  takes about 30 s.
- **Fix the column inputs for games:** for example, a smaller mutation size for those
  weights only, or a few more hidden neurons.
- **Try other serve angles:** ±30° and ±60°.

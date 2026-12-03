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
- **Training runs:** about 40 s each on a 4-core machine.
- **Bug fixed along the way:** nearby seeds (1000, 1001, …) gave almost identical paddle
  starts, because `java.util.Random` produces near-identical first numbers for
  consecutive seeds. The engine now scrambles the seed in `reset(seed)`. This affected
  only one comparison run before the fix, never training.

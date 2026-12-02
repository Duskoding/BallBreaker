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

#### Run

```
./gradlew run
```

Controls: ←/→ or A/D to move, R to restart after win/game over.
Watch the bot play instead: `./gradlew run --args="--bot"`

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

#### Train the AI (genetic algorithm)

```
./gradlew train                     # 1000 networks x 30 generations (~20 s)
./gradlew train --args="200 10"     # population, generations
./gradlew run --args="--ai best.nnet"   # watch the best network play
```

- **Network** (Neuroph `MultiLayerPerceptron`, tanh): 6 inputs (ball x, ball y,
  paddle x, paddle y, ball vx, ball vy, scaled to about -1..1), 8 hidden neurons,
  3 outputs (left, right, stop). The biggest output is the move.
- **Fitness:** bricks hit × 100 + paddle hits × 10.
- **A game ends** when it's won, all lives are lost, or the ball hits the paddle
  5 times in a row without breaking a brick.
- **Each generation:** the top 10 are kept unchanged. The rest are children of two
  tournament-selected parents (best of 5), with uniform crossover and Gaussian
  mutation (10% of weights, σ 0.3). Settings are in `GaConfig`.
- The best network of each generation is saved to `best.nnet` (git-ignored).


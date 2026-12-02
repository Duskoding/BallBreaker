### Ball Breaker

A brick breaker game built in Java, split into three packages:

| Package | What it is | Uses GUI code? |
|---|---|---|
| `Duskis.engine` | All game rules. `BrickBreakerEngine.step(Action)` advances one 1/60 s tick. | No |
| `Duskis.sim` | Runs games with no window, as fast as possible (`HeadlessRunner`), plus a scripted `TrackingBot`. | No |
| `Duskis.gui` | The Swing window: draws the engine and reads the keyboard. | Yes |

Anything that plays the game (keyboard, bot, a future AI) implements `Controller`,
so the same engine runs with or without the GUI. A test enforces that `engine`
and `sim` never import GUI code.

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

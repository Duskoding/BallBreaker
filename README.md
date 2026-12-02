### Ball Breaker

A brick breaker game built in Java. The game engine is headless and deterministic
(`Duskis.engine`); the Swing window (`Duskis.ui`) is just a renderer and
keyboard input on top of it.

**Curved paddle:** the paddle is concave (dips in the middle). The ball leaves
it based only on where it hits: straight up at the centre, 60° from vertical at
either edge but angled back across (hit the right edge and it goes up-left),
linear in between (e.g. halfway to the edge = 30°). Tune it with `GameConfig.maxBounceAngleDegrees`.

#### Run

```
./gradlew run
```

Controls: ←/→ or A/D to move, Space to launch, R to restart after win/game over.

#### Test

```
./gradlew test
```

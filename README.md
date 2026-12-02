### Ball Breaker

A brick breaker game built in Java. The game engine is headless and deterministic
(`Duskis.engine`), so it can later be driven by an AI agent; the Swing window
(`Duskis.ui`) is just a renderer and keyboard input on top of it.

**Curved paddle:** the ball leaves the paddle based only on where it hits:
straight up at the centre, 60° from vertical at either edge, linear in between
(e.g. halfway to the edge = 30°). Tune it with `GameConfig.maxBounceAngleDegrees`.

#### Run

```
./gradlew run
```

Controls: ←/→ or A/D to move, Space to launch, R to restart after win/game over.

#### Test

```
./gradlew test
```

#### Using the engine without a window (for AI later)

```java
BrickBreakerEngine engine = new BrickBreakerEngine();
StepResult r = engine.step(Action.LAUNCH);   // NONE, LEFT, RIGHT, LAUNCH
double[] obs = engine.observation();         // paddle, ball, velocity, brick flags
// r.reward(), r.done(), r.lifeLost(), r.bricksBroken() ...
```

### Ball Breaker

A brick breaker game built in Java. The game engine is headless and deterministic
(`duskis.engine`); the Swing window (`duskis.ui`) is a renderer with keyboard/mouse
input, particle effects, and synthesized retro audio on top of it.

**Convex paddle:** the paddle is arched (convex). The ball leaves it based on where
it hits: straight up at the centre, 60° from vertical outward at either edge (hit the
right edge and it goes up-right), linear in between. Tune it with
`GameConfig.maxBounceAngleDegrees`.

**Ball physics & pacing:** circle-vs-rectangle contact normals deflect cleanly off
brick faces and corners, ball speed ramps up as bricks break (capped at
`GameConfig.maxBallSpeed`), and consecutive brick breaks build up to a 4× combo
multiplier.

#### Run

```
./gradlew run
```

Controls:
- `←`/`→`, `A`/`D`, or mouse to move the paddle
- `Space`/`↑`/`W` or click to launch the ball
- `P`/`Esc` to pause, `R` to restart, `M` to mute sound

#### Test

```
./gradlew test
```

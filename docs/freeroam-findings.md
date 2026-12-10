# Freeroam: experiments to improve aiming

Both Claude sessions experimented on the `freeroam` branch, starting from `consoladation`,
whose `best.nnet` is the 8-input target network retrained with the streak bonus.

## How every network is scored

- **Test set:** the same 500 random-layout games for every network (seeds 1,000,000+),
  with the random serve.
- **A:** no target bricks, original formula (bricks × 100 + paddle hits × 10, 5-hit stop).
- **B:** target bricks in the game, same original formula.
- **Targets %:** the share of broken bricks that were the target.
- **Shot accuracy:** the share of return shots (paddle → first brick) that hit the target.
  This is the most direct aiming measure.
- **Streak steps / game:** how many consecutive-target steps per game (the streak bonus).

## What was tried

| Idea | Who | Result |
|---|---|---|
| **Landing input** (where the ball will reach the paddle) | Aiming session | Helped aim a little (targets 34.5%, accuracy 36.2%) but won slightly less. |
| **Near-miss reward** (`aim=300`) | Aiming session | No effect: it returned the same network as without it (see below). |
| **Target-focused scoring** (brick 20, target 1000, streak 400) | Aiming session | About the same as `best.nnet`. |
| **Random moves during training** (`noise=0.05 / 0.15 / 0.1`) | Aiming session | 0.05 kept `best.nnet` unchanged; 0.15 was worse; 0.1 (no landing input) helped aim slightly and cut misses to 0.08. |
| **Seed sweep** with the landing input (seeds 1–6, 8 generations) | Aiming session | Big spread; the best (seed 3) aimed better but won less without targets. |
| **From scratch** with target + landing inputs (catch drills then games) | Aiming session | Failed: 12–16 bricks per game. |
| **12 hidden neurons** (was 8), transplanted from `best.nnet` | Other session | Better on almost everything. |
| **10 games per network** (was 5) | Other session | Less luck in selection; the best network so far used it. |

## Key finding: from a strong start, the seed matters more than the scoring

Retraining from `best.nnet` with seed 7 and the landing input returned **byte-identical
networks** for three different scorings: default rules, the near-miss reward, and
target-focused scoring. The winner is one particular mutated copy from generation 1 that
nothing later beats. So changing the fitness hardly matters when starting from a strong
network. What matters is which random copies get tried, which is set by the seed, the
mutation size and the network size. The other session found the same thing with plain
`best.nnet` retrains.

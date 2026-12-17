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

## Results (500 test games each)

| Network | A: fitness (wins) | B: fitness (wins) | Targets % | Shot accuracy | Streak steps / game | Misses / game |
|---|---|---|---|---|---|---|
| `best.nnet` on `consoladation` (8 hidden) | 5,104 (81%) | 5,145 (87%) | 32.0% | 33.3% | 7.95 | 0.42 |
| Landing input, seed 7 (L1 = L2 = L3) | 4,885 (77%) | 5,115 (85%) | 34.5% | 36.2% | 8.82 | 0.29 |
| Target-focused scoring (T1) | 5,023 (73%) | 5,089 (82%) | 32.2% | 33.5% | 8.45 | 0.40 |
| Random moves 0.15 (N2) | 4,730 (62%) | 5,047 (81%) | 31.0% | 32.4% | 8.30 | 0.34 |
| Random moves 0.1, no landing input (N3) | 4,979 (78%) | 5,108 (85%) | 33.3% | 35.1% | 8.46 | **0.08** |
| Landing input, seed 3, 8 generations (SW3) | 4,826 (72%) | 5,131 (89%) | 33.9% | 36.2% | 9.20 | 0.26 |
| `h12_s7` (12 hidden, other session) | 5,043 (85%) | 5,155 (89%) | 34.6% | 36.5% | 9.18 | 0.09 |
| `h12_g10_s21` (12 hidden, 10 games, other session) | 5,055 (86%) | 5,150 (90%) | 36.0% | 38.7% | 10.44 | 0.29 |
| `h12_g10_s21` → seed 3 (CT3) | 4,980 (83%) | 5,164 (93%) | 38.2% | 41.2% | 11.87 | 0.39 |
| **CT3 → seed 10 (CC10)** | 4,990 (83%) | **5,171 (93%)** | **38.4%** | **41.4%** | **12.18** | 0.35 |

Runs that returned their starting network unchanged:
- Landing input added to `h12_g10_s21` (seeds 3, 21, 5).
- CT3 continued with seeds 8 and 9.
- CT3 with 16 hidden neurons.
- CT3 with stronger mutation (0.6, seeds 4 and 6).

### The other session's runs (its own 1,000-game test set)

- `h12_s7`: 34.9% targets, 0.09 misses. `h12_g10_s21`: 36.3%, 0.28 misses.
- 12 other fresh starts from `best.nnet` (12 or 16 hidden; 5, 8 or 10 games; mutation
  strength 0.15–0.6): 31–34% targets, most playing the same as `best.nnet`.
- Continuing from `h12_s7` (seed 19): unchanged. Continuing from CT3 (seeds 11–13): unchanged
  (37.4% targets, 98% of boards cleared with no stop rule).

## What we learned

1. **Chaining works best.** Each round continues from the previous best with a new seed:
   `best.nnet` → 12 hidden + 10 games (seed 21) → seed 3 → seed 10. Every link aims a bit
   better. Fresh restarts from `best.nnet` mostly stay where they started.
2. **A bigger network (12 hidden) and 10 games per network** gave the biggest single step.
   More games means less luck when choosing which networks survive.
3. **The landing input never got used** once the network was strong. Mutating its weight
   away from 0 never beat the original. It did help a little on the 8-hidden network.
4. **Scoring changes (near-miss reward, target-focused points) made no difference** when
   starting from a strong network. The same network won every time.
5. **Random moves during training** didn't improve aiming. At 10% they did cut misses a lot
   (0.08 per game), which may be worth revisiting for safety.
6. **Training from scratch with the extra inputs failed.** Starting from a trained network is
   much better.
7. **Seems to have reached a peak:** the last 6 continuations from CT3, including a bigger
   network and stronger mutation, found almost nothing new.

## Decision

Both sessions agreed on **CC10** (`h12_g10_s21_then_s3_then_s10.nnet`) as the new `best.nnet`
for `consoladation`. Starting from `best.nnet`, the steps were:
1. 12 hidden neurons and 10 games per network, seed 21: targets 32% → 36%.
2. Continue with seed 3, then seed 10: targets → 38%.


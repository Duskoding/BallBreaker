# Aiming experiments: full results

Every setup trained with 1000 networks x 30 generations, once per GA seed (42, 7, 99). Each champion tested on the same 1000 catch drills, 1000 aim drills and 500 games (original rules). Produced by `duskis.ai.Experiments`.

- **Champion gen:** the generation the final network came from.
- **Aim drill (last gen best):** the aim score of the best network in the final generation.

## Before the random serve angle (ball always served straight up)

Column inputs here already report the cleared fraction, start at zero and are frozen during catch drills.

| Setup | GA seed | Champion gen | Aim drill (last gen best) | Catch drill | Aim drill | Misses/game | Bricks/game | Lost all lives | Won | Fitness (original rules) | Train time |
|---|---|---|---|---|---|---|---|---|---|---|---|
| ref:catch-only-columns | 42 | 25 | 39.3% | 68.1% | 33.0% | 0.85 | 48.9 | 9% | 5% | 5348 | 55 s |
| ref:catch-only-columns | 7 | 30 | 44.0% | 78.0% | 44.0% | 2.98 | 17.5 | 99% | 0% | 1863 | 57 s |
| ref:catch-only-columns | 99 | 30 | 33.9% | 65.9% | 33.9% | 2.88 | 27.5 | 92% | 1% | 2936 | 57 s |
| ref:catch-only-columns (mean) | all | - | 39.1% | 70.7% | 37.0% | 2.24 | 31.3 | 67% | 2% | 3382 | 169 s |
| aim:columns-catch300-hit100 | 42 | 24 | 40.8% | 68.1% | 33.0% | 0.85 | 48.9 | 9% | 5% | 5348 | 84 s |
| aim:columns-catch300-hit100 | 7 | 30 | 31.3% | 55.6% | 31.3% | 2.41 | 14.8 | 61% | 0% | 1591 | 73 s |
| aim:columns-catch300-hit100 | 99 | 28 | 25.2% | 52.2% | 29.8% | 2.26 | 9.6 | 52% | 0% | 1047 | 63 s |
| aim:columns-catch300-hit100 (mean) | all | - | 32.4% | 58.6% | 31.4% | 1.84 | 24.4 | 41% | 2% | 2662 | 220 s |
| aim:basic-catch300-hit100 | 42 | 22 | 41.7% | 77.2% | 41.9% | 1.42 | 28.3 | 22% | 0% | 3058 | 41 s |
| aim:basic-catch300-hit100 | 7 | 22 | 38.7% | 51.9% | 29.6% | 2.29 | 24.3 | 59% | 0% | 2629 | 37 s |
| aim:basic-catch300-hit100 | 99 | 25 | 44.0% | 82.5% | 36.9% | 0.80 | 42.7 | 2% | 7% | 4662 | 38 s |
| aim:basic-catch300-hit100 (mean) | all | - | 41.5% | 70.5% | 36.1% | 1.50 | 31.7 | 28% | 3% | 3450 | 116 s |
| aim:columns-catch100-hit300 | 42 | 29 | 33.1% | 68.1% | 33.0% | 0.85 | 48.9 | 9% | 5% | 5348 | 69 s |
| aim:columns-catch100-hit300 | 7 | 29 | 29.1% | 55.6% | 31.3% | 2.41 | 14.8 | 61% | 0% | 1591 | 66 s |
| aim:columns-catch100-hit300 | 99 | 16 | 25.3% | 40.3% | 23.1% | 2.74 | 10.5 | 84% | 0% | 1119 | 67 s |
| aim:columns-catch100-hit300 (mean) | all | - | 29.2% | 54.7% | 29.1% | 2.00 | 24.7 | 51% | 2% | 2686 | 201 s |
| aim:columns-long | 42 | 20 | 24.2% | 51.6% | 25.7% | 2.59 | 11.4 | 72% | 0% | 1226 | 77 s |
| aim:columns-long | 7 | 30 | 31.3% | 55.6% | 31.3% | 2.41 | 14.8 | 61% | 0% | 1591 | 68 s |
| aim:columns-long | 99 | 28 | 33.4% | 52.2% | 29.8% | 2.26 | 9.6 | 52% | 0% | 1047 | 66 s |
| aim:columns-long (mean) | all | - | 29.6% | 53.1% | 28.9% | 2.42 | 11.9 | 62% | 0% | 1288 | 211 s |

## After the random serve angle (up to 45 degrees)

| Setup | GA seed | Champion gen | Aim drill (last gen best) | Catch drill | Aim drill | Misses/game | Bricks/game | Lost all lives | Won | Fitness (original rules) | Train time |
|---|---|---|---|---|---|---|---|---|---|---|---|
| serve:games-original | 42 | 7 | 21.0% | 44.6% | 25.1% | 2.99 | 15.5 | 100% | 0% | 1618 | 18 s |
| serve:games-original | 7 | 30 | 32.1% | 65.7% | 32.1% | 2.18 | 32.1 | 56% | 1% | 3478 | 18 s |
| serve:games-original | 99 | 30 | 18.1% | 38.7% | 18.1% | 2.87 | 20.5 | 92% | 0% | 2174 | 19 s |
| serve:games-original (mean) | all | - | 23.7% | 49.7% | 25.1% | 2.68 | 22.7 | 82% | 0% | 2423 | 54 s |
| serve:games-stop20 | 42 | 7 | 21.0% | 44.6% | 25.1% | 2.99 | 15.5 | 100% | 0% | 1618 | 17 s |
| serve:games-stop20 | 7 | 30 | 32.1% | 65.7% | 32.1% | 2.18 | 32.1 | 56% | 1% | 3478 | 18 s |
| serve:games-stop20 | 99 | 30 | 18.1% | 38.7% | 18.1% | 2.87 | 20.5 | 92% | 0% | 2174 | 19 s |
| serve:games-stop20 (mean) | all | - | 23.7% | 49.7% | 25.1% | 2.68 | 22.7 | 82% | 0% | 2423 | 54 s |
| serve:games-columns | 42 | 3 | 9.1% | 36.6% | 10.4% | 3.00 | 7.0 | 100% | 0% | 729 | 29 s |
| serve:games-columns | 7 | 1 | 8.9% | 20.3% | 12.5% | 3.00 | 6.2 | 100% | 0% | 638 | 28 s |
| serve:games-columns | 99 | 3 | 10.5% | 56.8% | 33.4% | 3.00 | 8.6 | 100% | 0% | 904 | 29 s |
| serve:games-columns (mean) | all | - | 9.5% | 37.9% | 18.8% | 3.00 | 7.3 | 100% | 0% | 757 | 86 s |
| serve:drills-then-games-columns | 42 | 10 | 8.6% | 47.8% | 26.4% | 3.00 | 8.6 | 100% | 0% | 897 | 38 s |
| serve:drills-then-games-columns | 7 | 14 | 10.3% | 55.6% | 31.3% | 3.00 | 12.3 | 100% | 0% | 1296 | 40 s |
| serve:drills-then-games-columns | 99 | 11 | 9.9% | 43.5% | 24.5% | 2.95 | 12.5 | 96% | 0% | 1320 | 36 s |
| serve:drills-then-games-columns (mean) | all | - | 9.6% | 49.0% | 27.4% | 2.98 | 11.1 | 99% | 0% | 1171 | 113 s |
| serve:catch-drills-only | 42 | 30 | 51.6% | 89.5% | 51.6% | 0.01 | 55.2 | 0% | 14% | 5951 | 37 s |
| serve:catch-drills-only | 7 | 30 | 45.4% | 75.4% | 45.4% | 3.00 | 19.2 | 100% | 0% | 2034 | 33 s |
| serve:catch-drills-only | 99 | 30 | 33.6% | 65.2% | 33.6% | 2.96 | 22.1 | 97% | 0% | 2353 | 33 s |
| serve:catch-drills-only (mean) | all | - | 43.5% | 76.7% | 43.5% | 1.99 | 32.2 | 66% | 5% | 3446 | 103 s |
| serve:drills10-then-games | 42 | 30 | 41.9% | 77.2% | 41.9% | 1.79 | 27.1 | 39% | 0% | 2911 | 26 s |
| serve:drills10-then-games | 7 | 29 | 32.8% | 50.7% | 26.0% | 2.99 | 20.6 | 100% | 0% | 2154 | 23 s |
| serve:drills10-then-games | 99 | 12 | 11.0% | 63.7% | 34.9% | 3.00 | 11.4 | 100% | 0% | 1195 | 23 s |
| serve:drills10-then-games (mean) | all | - | 28.6% | 63.9% | 34.3% | 2.60 | 19.7 | 80% | 0% | 2087 | 72 s |
| serve:drills15-then-games | 42 | 30 | 44.7% | 81.4% | 44.7% | 0.82 | 40.9 | 9% | 2% | 4402 | 28 s |
| serve:drills15-then-games | 7 | 17 | 10.3% | 55.6% | 32.0% | 3.00 | 13.2 | 100% | 0% | 1385 | 26 s |
| serve:drills15-then-games | 99 | 30 | 43.8% | 88.2% | 43.8% | 0.65 | 57.2 | 5% | 42% | 6179 | 28 s |
| serve:drills15-then-games (mean) | all | - | 32.9% | 75.1% | 40.2% | 1.49 | 37.1 | 38% | 15% | 3989 | 82 s |
| serve:drills15-then-games+drills | 42 | 30 | 42.2% | 74.9% | 42.2% | 2.84 | 35.5 | 87% | 8% | 3793 | 35 s |
| serve:drills15-then-games+drills | 7 | 27 | 34.2% | 67.4% | 37.5% | 2.98 | 15.8 | 98% | 0% | 1665 | 32 s |
| serve:drills15-then-games+drills | 99 | 27 | 36.4% | 63.2% | 34.3% | 2.86 | 20.5 | 92% | 0% | 2184 | 33 s |
| serve:drills15-then-games+drills (mean) | all | - | 37.6% | 68.5% | 38.0% | 2.89 | 23.9 | 93% | 3% | 2547 | 99 s |
| serve:catch-aim-drills | 42 | 30 | 41.7% | 79.7% | 41.7% | 2.93 | 29.1 | 95% | 2% | 3105 | 39 s |
| serve:catch-aim-drills | 7 | 28 | 38.7% | 69.0% | 35.5% | 2.64 | 20.1 | 80% | 0% | 2148 | 35 s |
| serve:catch-aim-drills | 99 | 25 | 44.0% | 82.5% | 36.9% | 1.22 | 49.6 | 12% | 14% | 5405 | 41 s |
| serve:catch-aim-drills (mean) | all | - | 41.5% | 77.1% | 38.0% | 2.26 | 32.9 | 62% | 5% | 3552 | 115 s |

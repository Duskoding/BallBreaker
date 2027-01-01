# Code walkthrough

A guided tour of the code, in the order to read it, followed by questions a grader might ask, with
short answers. Every class named here is in `src/main/java/duskis`.

## 1. The game: `engine`

- **`BrickBreakerEngine`**: all the game rules. `step(Action)` moves the game forward one frame
  (1/60 s): it moves the paddle, moves the ball in small sub-steps, and handles bounces off walls,
  bricks and the paddle, bricks breaking, the target brick and lost lives. It knows nothing about
  windows or neural networks.
- **`GameConfig`**: every setting (screen size, ball speed, paddle acceleration, bounce angles,
  brick chance, lives, target brick on or off).
- **`Controller`**: anything that plays. It has one method, `decide(game)`, which returns LEFT,
  RIGHT or NONE. The keyboard, the scripted bot and the neural network all implement it, so the same
  engine runs with a window or without one.
- **`reset(seed)`**: the same seed always gives the same game: paddle start, serve angle and brick
  layout. This is what makes training fair and repeatable.

## 2. How a network plays: `ai`

- **`InputSet`**: which numbers the network sees each frame. The 3-input AI uses
  `PADDLE_TO_TARGET`: ball x / screen width, paddle x / screen width, and
  `atan2(target x - paddle x, paddle y - target bottom) / 60°`, the angle from the middle of the
  paddle to the target brick.
- **`NetworkFactory.create`**: builds the Neuroph `MultiLayerPerceptron`: inputs → hidden layer
  (tanh) → 3 outputs, each layer with a bias.
- **`NeuralController.decide`**: fills the inputs, runs the network, and picks the move with the
  biggest output (`toAction`).

## 3. How a network is scored

- **`FitnessEvaluator.play(controller, seed)`**: plays one whole game with no window and counts
  bricks, target bricks, paddle hits and lost lives. The game stops when it's won, when all lives are
  lost, or after 5 paddle hits in a row without a brick.
- **`TrainingRules.fitness`**: turns those counts into one number: bricks × 100 + targets × 400 +
  paddle hits × 10 + streak steps × 200.
- **`Score`**: a network's average over all its games in a generation.

## 4. The genetic algorithm

- **`Evolution`**: the genetic algorithm's operators, about 100 lines:
  - `rank`: sort by fitness
  - `nextGeneration`: 10 elites, then children
  - `tournament`: the fittest of 5 random picks
  - `crossover`: each weight from one parent or the other
  - `mutate`: 10% of weights nudged by a random amount with standard deviation 0.3
- **`GeneticTrainer.train`**: the loop around it:
  1. Make 1000 genomes: random weights, or copies of a starting network (`from=`).
  2. Each generation: pick new random game seeds, let every network play them (on all CPU cores at
     once), rank them, record the best, and breed the next generation with `Evolution`.
  3. At the end, `pickChampion`: every generation's best network plays the same 100 new games, and
     the best average is saved.
- **`GaConfig`**: every training setting, with its default.
- **`TrainThreeInput`**: the 3 rounds that made the 3-input AI, in one run (`./gradlew trainThree`).

## 5. Watching it: `gui`, `Main`, `ThreeInputMain`

- **`AiViewerPanel`**: draws the game and, beside it, the network with its live input values,
  neurons and weights. L switches network.
- **`ThreeInputMain`**: opens the viewer with the 3-input AI's 3 rounds. **`Main`** opens the
  comparison viewer (`--view`) or lets you play (`--play`).

## 6. The comparison AI: `ai.comparison`

This code is not used by the 3-input AI. It made the 9-input comparison AI, which first copied
`AimOracle`, a hand-written aimer, using backpropagation (`ImitationTrainer`, `Backprop`), then was
evolved further by the genetic algorithm.

---

## Questions a grader might ask

**What does the genetic algorithm actually evolve?**
The network's weights. The layout is fixed: 3 inputs, 12 hidden, 3 outputs. Each network's 87
weights form one list of numbers, its genome: (3 inputs + bias) × 12 hidden + (12 hidden + bias) × 3
outputs = 48 + 39 = 87.

**Why keep 10 elites?**
So the best networks found so far can never be lost to an unlucky crossover or mutation: they carry
on into the next generation unchanged. Their scores can still dip, because each generation plays new
games.

**Why tournament selection instead of always breeding the top few?**
Fitter networks become parents more often (best of 5 random picks lands in the top half 97% of the
time), but weaker ones still get a chance, which keeps variety in the population so it doesn't get
stuck.

**What do crossover and mutation each do?**
Crossover mixes two good networks, taking each weight from one or the other. Mutation tries small
random changes. Without mutation, nothing new could appear; without crossover, good parts of
different networks could never combine.

**Why does every network play the same games in a generation?**
Fairness. If one network got an easy layout and another a hard one, fitness would measure luck.
The games change every generation, so no network can memorise one game.

**Why several games per network, and why 10 in rounds 2 and 3?**
One game is mostly luck (the serve, the layout). The average over 10 games measures skill much
better, which matters more once networks are close to each other in skill.

**Why the 5-hit stop?**
A network that keeps the ball bouncing without breaking bricks would score paddle-hit points
forever. Stopping after 5 hits in a row without a brick ends those games and removes the reward for
stalling.

**How is the champion chosen?**
Each generation plays different games, so generation scores can't be compared directly. At the end,
each generation's best network plays the same 100 new games, and the best average is saved.

**Why 3 rounds instead of one long run?**
From random weights, the first thing to learn is catching; aiming only pays off once a network
survives. Round 1 learns to catch. Round 2 adds hidden neurons (room to learn aiming) and 10 games
per network (a fairer score). Round 3 carries on from the best. Each round starts from the previous
round's best network: generation 1 is an exact copy of it plus 999 mutated copies.

**Is starting from the previous round still evolution?**
Yes. Only the starting population changes. Every weight is still found by selection, crossover and
mutation, scored only on playing the game. Nothing tells the network what the right move is.

**How do you know the result isn't luck?**
The whole recipe was rerun 3 times with new seeds and tested on 1,000 games no network had seen.
All 3 learned to aim (44-51% of bricks were targets, about 4 times chance), one matched the bundled
network, and the bundled network scored the same on the unseen games (50.5% targets, 99% wins).

**Why the angle to the target, and not its x and y?**
The angle is what the paddle has to match. The concave paddle sends the ball off at an angle set by
where it lands on the paddle, so comparing that with the angle to the target is the whole aiming
problem in one number.

**Why can't it aim better than about 50%?**
Its inputs don't include the ball's height or direction, so it can't know exactly where the ball will
come down. It has to track the ball's x as it falls. The comparison AI, which sees the ball's
height and speed, reaches about 77%.

**What is the bias?**
An extra input that is always 1. Its weight lets a neuron shift its output up or down, independently
of the inputs.

**Why tanh?**
It gives outputs between -1 and 1 and is smooth, so small weight changes make small changes in
behaviour, which is what mutation needs.

**What do the tests check?**
The game rules (bounce angles, walls, lives, seeds), the fitness formula and 5-hit stop, the
genetic algorithm's operators (`EvolutionTest`), that training with the same seed gives the same
network, and that the bundled networks load and play. One test also checks that the game and AI
code never use GUI code.

# Architecture

How the Abstract Game Engine is put together. Library behavior is in [spec.md](spec.md).

## Layers

Everything is under `src/main/kotlin/com/castlefrog/agl`.

- **Core** (`com.castlefrog.agl`) — the interfaces `Simulator`, `State`, `Action`, `Agent`, plus `History`, `IllegalActionException`, and `requireLegalAction`, which every simulator calls to validate its actions list.
- **util** — extension helpers on `LegalActions` (a `List<Set<A>>`).
- **agents** — `Agent` implementations. Depend only on core and util. `MctsAgent` is configured by `MctsConfig`, and takes its domain-specific hooks, `PlayoutPolicy` and `StateEvaluator`, as interfaces from this package so domain code can supply them without core depending on domains.
- **domains** — one package per game, each with an `Action`, a `State`, and a `Simulator`. `domains/Util.kt` holds `AdversarialRewards` and `nextPlayerTurnSequential`, shared by the two-player domains. A domain may also hold its own agent, or `MctsAgent` hooks (`PlayoutPolicy`, `StateEvaluator`), so domains may depend on `agents`; Go and Hex have hooks. Go's simulator and policy check and play a move with `GoBoard`, an internal one-pass map of the position's groups and liberties built per call.

Dependencies point inward: domains and agents depend on core, and domains may depend on agents; core depends on nothing here.

Data flow for one step: a caller asks the simulator for legal actions, an agent picks one, the caller builds a per-player actions list and calls `stateTransition`. The simulator validates the action for the player to move with `requireLegalAction`, copies the state, applies the move to the copy, and returns it. Rewards and terminality are computed from the state alone, with no cache.

`isLegalAction` defaults to generating every legal action and looking the given one up. A domain overrides it when one action can be checked more cheaply. Go does, with one map of the position's groups and a superko check by hash; Hex and Havannah do, by checking the one cell and the game-over test; Breakthrough does, by checking the one square and the win test. Chess and Grand Chess do, by checking the draw counters, generating moves for the moving piece only, and testing that one move for check. Shogi does the same for a board move, and checks a drop by the drop rules alone. Xiangqi does as Chess does: the moving piece's moves, one check test, then the draw rules. Amazons does, by walking the move's and the arrow's two lines. Lines of Action does, by counting the one line and walking the one path; it also overrides `isTerminalState`, which is the connection and repetition test, since a player with no move always has a pass. Domains on the default still pass `calculateLegalActions` to `requireLegalAction`.

`isTerminalState` defaults to generating every legal action for every player and checking that none exist. Lines of Action overrides it, and Go reads only its pass counter. Chess, Grand Chess, Shogi and Xiangqi override it as `!hasLegalMove(state) || isDrawByRule(state)`. Each domain's own `hasLegalMove` walks the side to move's pieces one at a time and stops at the first move that leaves its king or general safe (Shogi then tries drops), so a position still in play costs a few check tests instead of one per legal move. Chess and Grand Chess also find mate in `calculateRewards` with `hasLegalMove`. Each override is tested against the default over seeded random games in its domain's simulator test.

Domain-specific state:

- Draughts tracks an unfinished multi-jump (`mustContinueFromX`, pending captures) in the state. For the draw rules it also keeps the positions since the last man move or capture, a king-move counter, and the endgame material group with its move counter; these update only when a turn ends.
- Hexdame tracks a multi-jump and the draw history the way Draughts does, with a king-move counter but no endgame groups. The hexagon is stored in a 9×9 array indexed by letter and number file; the cells with the two more than 4 apart are unused.
- Amazons keeps only the board (amazons and arrows) and the side to move: a turn is one action and there are no draw rules.
- Lines of Action keeps the position keys since the last capture, for threefold repetition. Its connection test flood-fills a 64-bit mask of one colour's pieces.
- Go keeps the board colorings seen so far in the state for superko, as immutable snapshots that copies share, and a pass counter. `isTerminalState` reads only the pass counter, since a pass is legal whenever the game is on.
- Chess keeps castling rights, en-passant file, the halfmove clock, and the position keys seen since the last pawn move or capture (for threefold repetition) in the state.
- Grand Chess keeps the en-passant file, the halfmove clock, and the position keys since the last pawn move or capture, like Chess, but no castling rights. The pieces a pawn may promote to are not stored: they are worked out from the pieces missing from the board.
- Shogi keeps both hands (counts by unpromoted piece type) and the keys of every earlier position of the game, for sennichite and the ply limit. Nothing resets the history, since a capture or a pawn move does not stop a position recurring when pieces can be dropped back. Each key ends with whether the side to move is in check, so the perpetual-check test reads the keys instead of rebuilding positions.
- Xiangqi keeps a ply counter, for the ply limit, and the keys of the positions since the last capture or forward soldier step, for repetition; a sideways soldier step can be undone, so it does not reset them. Each key ends with whether the side to move is in check, as in Shogi. The check test counts the enemy general on the same open file as an attack, so the flying-general rule needs no test of its own.
- Connect 4 uses bit operations for its win check. Hex stores its board as bitboards, but its win check is a depth-first search over a byte array of cells.
- Havannah keeps only the board and the side to move. Its win check flood-fills a flat array of cell indices, using per-cell neighbour lists and corner/side masks the simulator builds once from the base.
- Breakthrough keeps only the board and the side to move; a win is read from the board (a piece on the far rank, or no opposing pieces).

Domain-specific agents live in their domain's package. `ChessAlphaBetaAgent` is in `domains/chess` so it can use the simulator's `internal` move helpers. `legalMoves` is the move list behind `calculateLegalActions`. `applyMove` plays a move already known to be legal, still on a copy; it takes the parent's position key as an optional argument, so the search builds the key once per node rather than once per child. `hasLegalMove` generates one piece's pseudo-legal moves at a time and stops at the first legal one, and `legalCapturesAndPromotions` tests only captures and promotions for check. They skip the per-player sets and the second legality check in `stateTransition`.

## Build

Gradle with the Kotlin DSL and the bundled wrapper. Kotlin version, JVM toolchain, and library version are in `build.gradle.kts`; Gradle version is in `gradle/wrapper/gradle-wrapper.properties`. `./gradlew build` compiles, tests, and packages the JAR.

## Tests

JUnit 4 via `kotlin-test-junit`, in `src/test/kotlin` mirroring the main packages.

- Each domain has a `*SimulatorTest` for rules and a `*StateTest` for copy, equality, and formatting. Some rule groups have their own file beside it, such as `ShogiUchifuzumeTest`. Domains with published perft results have a `*PerftTest` that counts legal moves to a small depth against them.
- `SimulatorContract` holds the library-wide checks (no input mutation, deep copy, `isLegalAction` agreeing with `calculateLegalActions` and `isTerminalState` agreeing with "no player has a legal action" over random playouts, equal states hashing equally). `CrossDomainSimulatorContractTest` runs them against every domain.
- `TestSimulator`, `TestState`, and `TestAction` are a minimal domain for testing core code.

## Benchmark

`src/benchmark/kotlin` is its own Gradle source set, `benchmark`, that depends on the main output. It is not in the library JAR and `./gradlew test` does not run it; `./gradlew check` and `build` only compile it. `./gradlew benchmark` plays random games from the initial state to the end in each domain and size it lists, with a fixed seed, and prints games per second, moves per second, and the share of time in `calculateLegalActions`, `stateTransition`, `isTerminalState`, `calculateRewards`, and the move choice. `--args` takes `--only`, `--games-scale`, `--seed` and `--mode`; see `PlayoutBenchmark.kt`. In the default `random` mode Go games pick from the full legal set by the stopping rule in [decisions.md](decisions.md). `--mode mcts` plays each case as an `MctsAgent` playout does, policy then transition, once with `UniformRandomPlayoutPolicy` and once with the domain's own policy and evaluator where it has them.

CI (`.github/workflows/test.yml`) runs `./gradlew check` (tests, and compiling the benchmark) on JDK 21 for every pull request and every push to `main`.

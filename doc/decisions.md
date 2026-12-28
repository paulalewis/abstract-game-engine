# Decisions

Why the Abstract Game Engine is this way. The behavior itself is in [spec.md](spec.md). These are the choices a later edit will be tempted to "clean up."

These are current choices, not permanent ones. Any of them may be revisited. Change one deliberately, when asked, and update its entry in the same change.

## One instruction file for every coding agent

`AGENTS.md` is the file Grok, Codex, Cursor, and Copilot read. `CLAUDE.md` is one line, `@AGENTS.md`, so Claude Code loads the same rules. A second copy of the rules would drift. Product rules live in `doc/` so the agent file can point at them instead of becoming another spec.

## History stores actions, not states

History is kept concise: each step is the per-player action list, and states are rebuilt by replaying from the initial state. The shape of `History` may change.

## Deterministic, perfect-information domains only, for now

Chance and hidden information were dropped, along with Backgammon and Yahtzee, because they forced `History` to hold states as well as actions. They may come back. Until then, do not add random or hidden state to `Simulator` or `State`.

## State transitions never mutate their input

Agents doing tree search and callers keeping history hold on to earlier states, so a transition must leave its input alone and `State.copy()` must be deep. `SimulatorContract` enforces this for every domain.

## No caches in simulators

Earlier simulators cached legal actions, column heights, or the previous action (an LRU cache, a Connect 4 cache, the Havannah `prevActionCache`). Each cache went stale when a state was reused or reached a different way, and gave wrong wins or moves. Simulators compute everything from the state passed in. That includes scratch memory: Connect 4 kept its column-heights array as a field after the cache was removed, and two threads sharing one simulator overwrote each other's heights. Keep working arrays local to the call, so one simulator can be shared across threads. Read-only tables built in the constructor from its arguments, such as the Havannah neighbour and edge tables, are not caches: they depend on the board size, not on a state. Passing a value in is not a cache: `ChessSimulator.applyMove` takes the parent's position key from the search, which builds it once per node and keeps nothing between calls.

## Actions are a list with one entry per player

`stateTransition` takes `List<A?>` and legal actions are `List<Set<A>>`, even though every current domain is turn-based. One interface covers any number of players and simultaneous moves. `requireLegalAction` checks the entry for the player to move.

## stateTransition validates only the action given

Apps rebuild a position by replaying its history through `stateTransition`. Validating by generating every legal action made replay cost grow with the number of legal moves: in Go, a trial board and a superko scan per empty point, 98% of a 300-move 19×19 replay. Validating one action with `isLegalAction` checks that one point. Do not go back to `calculateLegalActions` inside `stateTransition` for a domain that overrides `isLegalAction`. An override must agree with `calculateLegalActions`; `SimulatorContract` checks this for every domain. Draughts and Hexdame keep the default because the majority-capture rule needs every capture found anyway. Shogi overrides it like Chess: a board move needs only the moving piece's moves and one check test, and a drop needs only the drop rules, so replay does not generate every drop on every empty square. Xiangqi overrides it like Chess too: one piece's moves and one check test, instead of every move with a check test each.

## Chess-like terminal checks stop at the first legal move

The default `isTerminalState` lists every legal action, so random playouts in Chess, Grand Chess, Shogi and Xiangqi spent half their time generating the move list a second time. These domains override it with `!hasLegalMove(state) || isDrawByRule(state)`, which stops at the first legal move; Chess and Grand Chess do the same in `calculateRewards`. In the benchmark this roughly doubled random-playout moves per second in Chess and Xiangqi, and raised it by about 1.6–1.8× in Shogi and Grand Chess. Keep the overrides and keep them equal to the default; each domain's simulator test compares them over seeded random games.

## Each domain keeps its own code

Domains do not share rule code with each other, even when the games are close. Grand Chess has its own move generation, attack test and repetition key instead of sharing them with Chess: the boards differ in size, Grand Chess has two more pieces, no castling, and different pawn and promotion rules, and a shared generator would make a change for one game risk the other. Shared code is limited to the small helpers in `domains/Util.kt`. Extract more only when asked.

## Grand Chess draws follow Chess

The Grand Chess rules name only stalemate as a draw. The engine also applies the fifty-move rule and threefold repetition, automatically as in Chess (see "Draws are automatic"), so random playouts end and the two chess domains agree. Repetition compares the same things as in Chess, less castling rights, which Grand Chess does not have.

## Grand Chess promotion choices come from the board

A pawn may promote only to a captured piece of its own side. Since no promotion can add a piece beyond the starting set, the captured pieces are the starting set minus the pieces on the board, so the state stores nothing for them and two states with the same board always agree. Do not add a captured-pieces field to the state; it could disagree with the board.

## Hexdame plays a multi-jump as several actions

As in Draughts, each jump is its own action, and the state holds the jumping piece and the pieces jumped so far until the capture ends. Agents then see the same kind of move in both draughts domains, and a king's landing is a choice at each step. A capture that would turn back 180° needs no rule of its own: the piece it would jump is still on the board and already jumped.

## Hexdame adds a 25-king-move draw

The Hexdame rules name only threefold repetition as a draw. With flying kings, play could go on without end, so the engine also draws after 25 king moves each without a capture, the rule from international draughts. The endgame limits of international draughts are not copied: they are tuned to the square board, and three kings are said to beat one king in Hexdame. If this cuts off real wins, raise the limit rather than drop it.

## Breakthrough actions carry a capture flag

The ticket asks for `b2-b3` and `b2xc3`, and an action alone cannot tell a capture from a move without the board. So `BreakthroughAction` has a `capture` field, and a diagonal move and a diagonal capture to the same square are different actions; only the one that matches the target square is legal. Do not drop the flag to make actions smaller, or `toString` loses the capture and callers must look at the board to print a move.

## Breakthrough is 8×8 only

The rules allow other sizes, filling two rows at each end. The code reads the size from `BreakthroughState.SIZE` throughout, so a square board of another size would work by changing that constant, but it is not an option: there is no constructor parameter and other sizes are untested. Add one when a size is asked for, and test the 22-move start and the no-draw bound for it.
## An Amazons turn is one action

A turn, the move and its arrow, is one `AmazonsAction`, so the start position has 2,176 legal actions. The alternative was two actions by the same player, move then shoot, with the moved amazon held in the state as Hexdame holds a multi-jump; at the start that is 80 moves, then up to 32 shots. One action was chosen because every action is then a whole turn: the state is only the board and the side to move, no state is ever half a turn, `History` records one entry per turn, and the notation (`d1-d7/g7`) names one thing. The large sets are cheap to check, since `isLegalAction` walks two lines, but costly to list; an agent or playout policy that wants smaller branching can pick a move and then a shot itself. Change to two actions only together with whatever agent needs it, and keep the rule that a move is offered only if it leaves a shot (it always does: see the next entry).

## An Amazons player who can move can always shoot

After an amazon moves, the square it left is empty and the line back to it is clear, so shooting back is always legal. A player loses exactly when none of its amazons has an empty square next to it, and `calculateRewards` and `isTerminalState` test only that, without listing actions. There is no position where a player can move but has no shot, so no test or rule for one.
## Lines of Action scores a double connection as a draw

A capture can leave both sides connected at once. Sackson's *A Gamut of Games* scored this a draw in its first edition (1969) and a win for the mover in its second. The engine follows the first edition because, as Wikipedia's Lines of Action article reports, most tournaments today, including the World Championship at the Mind Sports Olympiad, score it a draw. It also lets `calculateRewards` judge from the board alone, without knowing who moved last.

## Lines of Action passes with an action

A player with no move gets one legal action, `pass`, instead of being skipped. Every turn then belongs to the player whose turn it is, agents see the pass as a move like Go's, and a replayed history has one action per ply. It is illegal while any move exists. If both players are stuck, their passes repeat the position and the game ends by threefold repetition.

## Lines of Action actions carry a capture flag

The action holds whether it captures, so its `toString` can write `b1xd3`. The flag is decided by the board, so a move whose flag is wrong is illegal rather than ignored; otherwise two actions for the same move would both be legal.

## Lines of Action draws by repetition only

The published rules have no draw by repetition or move count. Random play could repeat forever, so threefold repetition is an automatic draw as in the other domains (see "Draws are automatic"), counting positions since the last capture. No ply limit is added: a game has at most 22 captures, between captures there are finitely many positions, and each may occur only twice, so every game ends. Random games in the benchmark average about 210 plies, and `MctsConfig.maxPlayoutLength` caps playouts anyway. A connection is checked before repetition, so a connecting move that also repeats a position still wins.
## Shogi draws after 512 plies

Drops put captured pieces back, so random Shogi games rarely repeat a position and may never end. After `ShogiSimulator.MAX_PLIES` (512) plies the game is an automatic draw, like the other automatic draws (see "Draws are automatic"); a player with no legal move still loses on that ply. 512 is longer than almost any real game, so it should rarely cut off real play; in the benchmark, uniform random games average about 400 plies and about two in five end drawn. Lower it only for playouts, through `MctsConfig.maxPlayoutLength`, not here.

## Shogi has no impasse rule

When both kings have entered the enemy camp, a game may stall. Professional play settles this by agreement and then the 24-point count; amateur and computer play use point-count declaration rules, which differ between organizations, with conditions on pieces in the camp. None is a rule of the board alone that fires without a player's choice, and picking one would make the engine disagree with the others. The ply limit ends a stalled game as a draw instead. Add a declaration action if a caller needs one.

## Shogi perpetual check counts from the first occurrence

Sennichite with perpetual check loses for the checking player. The engine counts the moves from the position's first occurrence to its fourth, and the checking player is one whose every move in that span gave check. Rule texts speak of the moves of the repetition without fixing its start; counting from the first occurrence asks the most of a claim of perpetual check, so a player who mixed in quiet moves draws rather than loses. If both players checked on every move, it is a draw.

## Shogi uchifuzume tests board replies only

A pawn drop is illegal if it gives checkmate, which means asking whether the opponent has a legal reply. A pawn checks from the adjacent square, so nothing can be interposed and no drop can be a reply; only a board move can capture the pawn or move the king. The reply test therefore generates board moves only and never asks whether a drop is legal, so it cannot recurse. Do not "complete" it by calling the full legal-move generator there.

## Xiangqi repetition is threefold, and perpetual check loses

The Asian Xiangqi Federation rules forbid perpetual check and perpetual chasing and otherwise let a repeated position be ruled a draw. The engine needs a fixed point at which to end the game, and ends it automatically (see "Draws are automatic") when the same board and side to move occur for the third time, as in Chess. A player who gave check with every one of their moves from the position's first occurrence to its third loses, counted as in Shogi (see "Shogi perpetual check counts from the first occurrence"); if both did, or neither, it is a draw. Positions are kept only since the last capture or forward soldier step, since neither can be undone.

## Xiangqi has no perpetual-chase rule

The chase rules depend on which pieces are attacked, whether they are protected, and which pieces are exempt, and they take pages to state. The engine leaves them out: a repetition without perpetual check is a draw, even when one side was chasing. This can score as a draw a game that the federation rules would score as a loss for the chaser. Add the chase rules, or a simpler version, when a caller needs them, and keep perpetual check checked first.

## Xiangqi draws when neither side can cross the river

When only generals, advisors and elephants are left, neither side can ever give check: advisors stay in their palace, elephants on their own side of the river, and generals in their palace, and a move that would make the generals face each other is illegal. Random play would then wander until the ply limit, so the game is an automatic draw as soon as no chariot, horse, cannon or soldier is on the board. A player with no legal move still loses on that turn, checked first. A soldier counts wherever it stands, even if it can no longer reach the enemy general.

## Xiangqi draws after 512 plies

The rules have no move-count draw. Random play can go on for a long time without a capture or a threefold repetition, so after `XiangqiSimulator.MAX_PLIES` (512) plies the game is an automatic draw, the same limit as Shogi; a player with no legal move still loses on that ply. In 2,000 uniform random games about a third reached the limit; the rest ended by mate or no legal move (about half), no attacking pieces (about one in eight) or repetition. Lower it only for playouts, through `MctsConfig.maxPlayoutLength`, not here.

## Core does not depend on domains

`AdversarialRewards` and turn helpers live in `domains`, not core, so the core interfaces do not assume two-player zero-sum games.

## No third-party dependencies

Arrow and Google Truth were removed. The library ships with only the Kotlin standard library, and tests use `kotlin-test-junit`.

## Go uses Tromp–Taylor or Chinese rules; draughts uses international rules

These are the rule sets the domains implement. Both Go rule sets score by area, so no agreement about dead stones is needed, and both use positional superko for the Chinese rule against repeating a position. They differ only in self-capture, which Chinese rules forbid. Tromp–Taylor stays the default so existing callers keep the same legal moves and results; apps that want Chinese rules pass `GoRules.CHINESE`.

## Hex and Havannah boards are capped at byte coordinates

`HexAction` and `HavannahAction` store coordinates as signed `Byte`s to keep actions small, so a coordinate above 127 would wrap negative. Hex boards are capped at 128 and Havannah bases at 64 (127 cells wide), and larger sizes are rejected. Real boards are far smaller. Raising a cap means widening the action coordinates first.

## Havannah finds rings in two passes

A ring may enclose empty cells, the opponent's stones, or the player's own stones. The first pass flood-fills everything that is not the mover's stone and looks for an area touching no edge; it finds any ring whose inside holds at least one cell that is not the mover's. The second pass finds the rest: if every enclosed cell is the mover's, each of them has six neighbours of the mover's colour, which is itself a ring. Flood-filling around each connected group of the mover's stones does not work, because an own stone inside a ring touches the ring and joins its group, leaving nothing enclosed.

## Draws are automatic

The fifty-move rule and threefold repetition in Chess and Grand Chess, the draughts and Hexdame draw rules, Lines of Action repetition, Shogi's sennichite and ply limit, and Xiangqi's repetition, ply limit and no-attacker draw end the game as soon as the condition holds, with neutral rewards and no legal actions. Over the board a player must claim these draws; here no player can claim, and agents doing random playouts would otherwise never finish drawn endgames such as king against king. In the draughts domains, Shogi and Xiangqi a player with no legal move still loses on the same turn, a chess mate still wins even if it also completes a repetition, and so does a Lines of Action connection.

## The chess agent weakens by sampling near-best moves

`ChessAlphaBetaAgent` levels set the depth and time first. A shallow search alone plays oddly rather than weakly: it never errs at depth 1 when a capture is there, and it never loses a tactic it can see. So the weak levels also pick among the root moves scored within a margin of the best, by a softmax over their scores at a temperature. This is the same idea as `MctsAgent`'s temperature over visit counts (see "MCTS weakens low levels with a temperature over visit counts"). The margin keeps the mistakes small. Mates are always played, so a weak level does not toss a win it has found. Scores within the margin are exact because the root searches with its lower bound lowered by the margin.

## The chess agent uses killer moves but no transposition table

Killer moves cut the nodes searched by 2 to 6 times with the same results, at almost no cost. A transposition table needs a cheap position hash, and the position key is a 64-character string, so it is left out until a Zobrist hash is worth adding.

## Draw history lives in the state

Draughts and chess repetition need earlier positions. They are kept in `DraughtsState`, `HexdameState`, `ChessState` and `GrandChessState`, reset by any man or pawn move or capture; in `LinesOfActionState`, reset by any capture; in `ShogiState`, never reset because drops let any position recur; and in `XiangqiState`, reset by any capture or forward soldier step. They are not kept in the simulator, so a state reached by different paths or reused in a search gives the same answer. See "No caches in simulators."

## MCTS weakens low levels with a temperature over visit counts

A small search budget alone does not make a weak player that feels human: with few playouts the visit counts are noisy, and the agent makes odd moves while still never missing some tactics. Low `MctsLevel`s instead pick the final move with probability proportional to `visits^(1/temperature)`, a softmax over log visit counts. Moves the search likes are still the likeliest, so the agent plays plausible moves and makes plausible mistakes; temperature 0 is the usual most-visited move. The alternative, sometimes playing a random move, was rejected because a random move in a board game is often absurd. The level presets may be retuned, but keep the weakening in the final move choice, not in the search.

## MCTS playouts are capped and an unfinished game scores neutral at the cap

Random Go games may not end, and long random games in any domain cost time without telling the search much. A playout stops after `MctsConfig.maxPlayoutLength` steps and is scored by the `StateEvaluator` if there is one. Otherwise a game that has already finished at the cap gets its real rewards, since the result is known and throwing it away would only add noise; an unfinished game scores 0 for every player, the draw reward. A neutral score adds no bias toward either side; it only dilutes the estimate. The benchmark's `--mode mcts` scores the cap the same way, so its timings and results match what the agent does. Domains where random playouts are poor, such as Go, should supply a playout policy or evaluator rather than rely on the cap.

## Random Go playouts stop by not filling own eyes

Uniform random Go never ends: players fill their own eyes, groups die, and the board refills. In a playout the mover picks uniformly among legal placements that do not fill one of its own single-point eyes, and passes only when none is left. An eye is an empty point whose on-board orthogonal neighbours are all the mover's stones, with at most one opponent stone on its diagonals in the middle of the board and none on the edge or in a corner. The diagonal test leaves false eyes fillable, so a group that needs that point to connect can still be saved. A cap of three plies per board point backs this up. Two passes then end the game by the normal rules. `GoPlayoutPolicy` in `domains/go` implements it, and the benchmark uses its eye test. Do not drop the diagonal test or let random play pass early to make games shorter.

## Go checks a placement from the groups next to it

`GoSimulator` used to build a trial board for every placement it checked and scan the whole board twice for captures, then do the same again to apply the move. Now `GoBoard` maps the position's groups and liberties once per call, and `calculateLegalActions`, `isLegalAction`, `stateTransition` and `GoPlayoutPolicy` all decide a placement from the groups next to the point; `stateTransition` validates and applies in one pass, and the board it built for the check becomes the next state. Superko compares Zobrist hashes and builds and compares the whole board only when a hash matches, so a collision cannot make a legal move illegal. Each Zobrist key is a fixed 64-bit mix of the point and color, not a table, so it is not a cache and works for any board size a `GoState` can hold, including states larger than the simulator's 19×19 limit built by hand. If a position has a group with no liberty, which play never produces, a placement falls back to a trial board that clears every such group, as the rules say. `GoTrialBoardRules` in the tests is the old trial-board code, kept as an oracle, and `GoReferenceGamesTest` holds fingerprints of seeded games recorded with the old simulator under both rule sets. In the benchmark (seed 52) this made `stateTransition` 2.4 to 3.3 times faster on 9×9, 3.7 to 6.8 times on 13×13 and 5 to 8 times on 19×19, Go policy playouts 3.6 to 4.6 times faster, and random-mode Go 20 to 127 times faster, mostly because legal-move generation no longer builds a board per empty point. Do not replace these checks with a heuristic that may let an illegal move through.

## Go history snapshots are shared between copies

`GoState.positionHistory` was a `MutableList<ByteArray>`, so a deep `copy()` had to copy every earlier board: each transition cost O(moves × N²), every MCTS node held its own history, and holding the states of 20 random 19×19 games needed about 820 MB. It is now a read-only list of immutable `GoBoardSnapshot`s, which copies share; a deep copy only has to avoid sharing mutable data. A transition copies the list's references, not the boards. The same 20 games now hold in about 20 MB, about 2.2 KB per state instead of 89 KB. This changed the public type, a breaking change for callers that wrote to the history. Do not go back to mutable arrays in the history, or to copying snapshots in `copy()`.

## Go's terminal test reads the pass counter

The default `isTerminalState` generates every legal action. In Go a pass is legal for the player to move whenever fewer than two passes in a row have been played, and nothing is legal after two, so the game is over exactly when `consecutivePasses >= 2`. `GoSimulator.isTerminalState` returns that, and a test compares it with the default over seeded random games under both rule sets. Before this, the terminal test was half the time of a random-mode Go game.

## Go playout tactics are off by default

`GoPlayoutPolicy(preferTactics = true)` captures groups in atari and extends its own first. In a 16-game 9×9 match between two 300-iteration MCTS agents, alternating colors, the tactical side won 6, so the bias did not show a gain at that budget. The default is the plain stopping rule. Turn it on by default only after a larger match shows it plays better.

## Playout policies only where the benchmark shows a gain

`./gradlew benchmark --args="--mode mcts"` decides. Go gains 20 to 40 times and Hex about 3 times. A fast uniform Havannah policy gained about 6%, because its win check, run again in `stateTransition`, dominated, so there is none. That was measured before the win check became about 4 times faster, so it may be worth measuring again. Draughts must find every capture for the majority rule and Chess must generate moves to test check, so a policy would not avoid the legal-move work. Add one when a measurement shows it pays.

## The benchmark is a source set, not a test

Timings vary by machine and load, so they cannot be test assertions, and a run takes about 40 seconds. Keeping the benchmark in its own source set keeps it out of the JAR and the test run while `build` still compiles it against the current API.

## The Hex win check stays a search over a byte array

Hex stores stones in bitboards, but `HexSimulator` finds a connection with a depth-first search over a byte array of cells. Moving the search onto the bitboards (flood-filling masks, as Lines of Action does) would be a modest gain, since rewards run twice per Hex step, but it is a rewrite of a correct rule for speed alone. The docs describe the search as it is. Do it when a benchmark asks for it, and keep `SimulatorContract` and the Hex win tests passing.

## stateTransition ignores extra entries in the actions list

`requireLegalAction` rejects a list too short to hold the entry for the player to move, and ignores any entries after it, even non-null ones. Rejecting extra non-null entries would be stricter, but it would change what every domain accepts and could break callers that pass a full-length list with stale entries for other players. The `IllegalActionException` KDoc and the spec state the current rule instead. Tighten it only together with a spec change and a test in every domain.

## Hex and Havannah states are plain classes

`HexState` and `HavannahState` hold arrays, so a `data class` would generate a public `copy(agentTurn = …)` that shares the board with the original and breaks "State transitions never mutate their input" for any caller who used it. They are plain classes with their own `equals`, `hashCode`, `toString` and deep `copy()`. Do not turn them back into data classes.

## History.nodes is an unmodifiable view

`History.nodes` wraps the backing list in `Collections.unmodifiableList`, so a caller cannot cast it to `MutableList` and change the history. It is a view rather than a copy so reading it in a loop allocates nothing, and it shows later `add` calls.

## Go, Hex and Havannah actions print 1-based coordinates

Go actions print in GTP coordinates, the notation Go programs exchange: columns `A` to `T` skipping `I`, which looks like `J` or `1`, and rows from 1 at the bottom, matching `GoState.toString`, which prints row 0 last. Hex and Havannah have no single standard, so they use the same letter and 1-based row as Go without skipping `I`; the row counts from the bottom row their `toString` prints. Their boards can be wider than 26, so columns past `Z` continue `AA`, `AB` as in spreadsheets. The old 0-based form (`A0`) disagreed with every published notation. Nothing in the library parses these strings; change them only with the spec and the action tests.

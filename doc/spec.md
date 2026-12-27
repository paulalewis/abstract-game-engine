# Product spec

What the Abstract Game Engine does. How it is built is in [architecture.md](architecture.md). Why it is this way is in [decisions.md](decisions.md).

The engine is a Kotlin library. It defines game domains (simulators) and agents that play them. It has no UI and no executable entry point; callers drive the game loop.

## Principles

- Domains are deterministic and have perfect information. The same state and actions always give the same next state.
- States are values. `Simulator.stateTransition` returns a new state and never changes the one passed in, so callers can keep old states for history and tree search.
- Every domain answers the same questions: initial state, legal actions per player, rewards per player, next state, number of players, and whether a state is terminal.
- An illegal transition always throws `IllegalActionException`, in every domain.

## Public API

- `Simulator<S, A>` — rules of one domain. Actions are passed as a list with one entry per player; `null` means that player takes no action. Legal actions come back the same way, one set per player.
- `Simulator.isLegalAction(state, agentTurn, action)` — whether one action is legal for a player. It always agrees with `calculateLegalActions`.
- `requireLegalAction` — the check simulators run in `stateTransition`. It takes either the player's set of legal actions or a predicate such as `isLegalAction`, and throws `IllegalActionException` with the same messages either way.
- `State<S>` — a domain state with a deep `copy()`. Equal states have equal hash codes, so states work as `HashSet` members and `HashMap` keys.
- `Action` — marker for a domain move. Actions are immutable and compare by value.
- `Agent` — picks an action for a player from a state, or `null` if it has none.
- `History<A>` — records the actions taken at each step, root first. It stores actions, not states.
- `LegalActions` helpers (`playerHasLegalActions`, `getPlayerActions`) in `util`.
- `GoSimulator.score(state)` — the Go area score as a `GoScore`: stones and territory for each side, and komi. Territory is empty points whose region reaches only that color; a region reaching both counts for neither. It works for any state, finished or not. `calculateRewards` decides the winner from these totals, so the two always agree, ties included.
- `ChessSimulator.isInCheck(state)` — whether the side to move is in check, meaning its king is attacked. A pinned piece still gives check. True at checkmate, false at stalemate.
- `GrandChessSimulator.isInCheck(state)` — the same question for Grand Chess. A pawn on its 9th rank that cannot move for want of a captured piece still gives check.
- `GrandChessSimulator.promotionChoices(state, player)` — the piece types that player's pawns may promote to now: the types with fewer of its pieces on the board than it starts with, strongest first.
- `LinesOfActionSimulator.isConnected(state, color)` — whether all of one colour's pieces form one group, connected orthogonally or diagonally. One piece is connected; none is not.
- `ShogiSimulator.isInCheck(state)` — the same question for Shogi. A pinned piece still gives check.
- `ShogiSimulator.MAX_PLIES` — the number of plies after which a Shogi game is an automatic draw.
- `AdversarialRewards` — two-player rewards: `[1, -1]` first player wins, `[-1, 1]` second player wins, `[0, 0]` otherwise.

A state is terminal when no player has a legal action.

## Domains

All domains are two-player and zero-sum. Player 0 moves first.

| Domain | Rules | Options |
| --- | --- | --- |
| Breakthrough | Troyka's game on 8×8. White fills ranks 1–2, black ranks 7–8, 16 pieces each. A piece moves one square straight or diagonally forward; a straight move needs an empty square, a diagonal move lands on an empty square or captures the opposing piece there. Captures are optional, one per move. Win by reaching the opponent's home rank or by capturing every opposing piece. No draw rules: the most advanced piece of the side to move always has a diagonal move or capture, and every move advances a piece, so every game ends with a winner. Actions print as `b2-b3`, captures as `b2xc3`; a diagonal move carries a `capture` flag, and only the one matching the target square is legal. | none |
| Amazons | Game of the Amazons on 10×10. White's amazons start on a4, d1, g1 and j4, black's on a7, d10, g10 and j7. A turn is one action: move one amazon like a queen over empty squares, then shoot an arrow from where it lands, also like a queen, onto an empty square; the arrow may cross or land on the square just left. Arrows stay and block amazons and arrows. No captures, no passing. Actions print as `d1-d7/g7`. A player who cannot complete a turn loses; that is exactly when none of its amazons can move, since an amazon that moved can always shoot back to the square it left. Every turn fills a square, so a game ends within 92 turns and no draw rule is needed. | none |
| Chess | Standard chess: castling, en passant, promotion, check, checkmate, stalemate. Stalemate, the fifty-move rule, and threefold repetition are automatic draws; mate is checked first. Repetition compares pieces, side to move, castling rights, and en passant only when a legal en passant capture exists. | none |
| Connect 4 | 7 wide, 6 high. Four in a row in any direction wins. | none |
| Draughts | International draughts on 10×10. Captures are mandatory and the longest sequence must be taken; kings fly. A multi-jump is several actions by the same player but one move. A player with no moves loses. Automatic draws (FMJD article 6): threefold repetition with the same player to move, 25 king moves each without a capture, and the endgame limits against a lone king (16 moves each when the other side has three pieces including a king, 5 moves each when it has one or two pieces including a king, counted from when that material is reached). The no-move loss is checked first. | none |
| Grand Chess | Freeling's 10×10 chess. Each side adds a marshal (rook + knight) and a cardinal (bishop + knight); rooks start alone in the back corners, the other pieces on the second rank (N B Q K M C B N on files b–i), pawns on the third. Pawns step one or two from the third rank and capture en passant. No castling. A pawn may promote on its 8th or 9th rank and must on its 10th, only to a captured piece of its own side, so with none captured it cannot reach the 10th rank; it still gives check from the 9th. A move that reaches the 8th or 9th rank and stays a pawn has `promotion = 0`. Draws as in Chess: stalemate, the fifty-move rule and threefold repetition are automatic, mate is checked first, and repetition compares pieces, side to move, and en passant only when a legal en passant capture exists. | none |
| Go | Positional superko, two passes end the game, area scoring (stones plus territory, komi to white). Two rule sets differ only in self-capture: Tromp–Taylor allows it if the position is new, and the mover's group is removed; Chinese forbids it, so a play must leave its own group a liberty after opponent captures. Player 0 is black. | board size, komi, rules (default 19, 7 and Tromp–Taylor) |
| Havannah | Hexagonal board. Win by a ring (a loop of stones around one or more cells, whatever they hold, including the player's own stones), a bridge (two corners), or a fork (three sides). Only the player who just moved is checked for a ring. | base 2 to 64, pie rule (default 10 and on) |
| Hex | Rhombus board. Player 0 connects one pair of sides, player 1 the other. | board size 3 to 128, pie rule (default 11 and on) |
| Hexdame | International draughts on a hexagon of 61 cells, 5 to a side. A cell is a letter file a–i and a number file 1–9, as in MindSports notation; actions use 0-based (letter, number), and a cell is on the board when the two differ by at most 4. White starts on a1–d4 and black on f6–i9, 16 men each; white's back rank is the a-file and 1-file, black's the i-file and 9-file. Men step forward in three directions (white to higher letter, higher number, or both) and capture in all six. Kings fly along the six lines. Captures are mandatory and the most pieces must be taken, a king counting as one; jumped pieces stay until the capture ends and cannot be jumped twice. A multi-jump is several actions by the same player but one move. A man promotes only if its move ends on the far back rank. A player with no moves loses, checked first. Automatic draws: threefold repetition with the same player to move, and 25 king moves each without a capture. | none |
| Lines of Action | Soucie's connection game on 8×8. Black (player 0) starts on b1–g1 and b8–g8, white on a2–a7 and h2–h7. A piece moves in any of the eight directions exactly as many squares as there are pieces of both colours, itself included, on that whole rank, file or diagonal. It may pass over its own pieces but not opposing ones, and lands on an empty square or captures an opposing piece. Actions are 0-based (file, rank) and carry a capture flag, which must match the board; `toString` is `b1-b3` or `b1xd3`. A player whose pieces form one group, orthogonally or diagonally connected, wins; one piece is a group. Both players are checked after every move, so a capture can win for the captured side; both connected at once is a draw. A player with no move has one action, `pass`. Threefold repetition with the same player to move is an automatic draw, checked after connection. | none |
| Shogi | Japanese chess on 9×9 with drops. Player 0 is black (sente). Squares and actions use USI notation: x is the file minus one (file 1 on black's right), y the rank letter's index (rank a, white's back rank, is 0); `toString` gives `7g7f`, `8h2b+`, `P*5e`. A move that starts or ends in the far three ranks may promote; a pawn or lance on the last rank and a knight on the last two must. A captured piece goes to the captor's hand unpromoted, and a player may instead of a board move drop a piece from hand, unpromoted, on any empty square, except where it could never move (pawn or lance on the last rank, knight on the last two), a pawn on a file holding the player's own unpromoted pawn (nifu), or a pawn drop that checkmates (uchifuzume). A player with no legal move loses, checkmated or not, checked first. Sennichite: the same board, hands and side to move for the fourth time is an automatic draw, unless one player gave check with every move since the position's first occurrence, who then loses. After `MAX_PLIES` plies the game is an automatic draw. No impasse (jishogi) rule. | none |

Not implemented: draws by insufficient material, in Chess and Grand Chess.

Domain rules and options may be revised.

## Agents

- `RandomAgent` — picks a legal action uniformly at random. Takes an optional `Random` for reproducible play.
- `MctsAgent` — Monte Carlo Tree Search (UCT) for any domain, using only `Simulator`. Each player's statistics hold that player's own reward from `calculateRewards`, so it handles any number of players. Settings are an `MctsConfig`:
  - Budget: an iteration count, a time limit, or both; the search stops at the first reached. `search(playerId, state, simulator, shouldStop)` also stops when `shouldStop` returns true or the thread is interrupted, and still returns its best move so far. It returns an `MctsResult` with the move, the iterations run, and the root visit counts. A player with one legal action gets it without a search.
  - Strength: the budget, plus `temperature` for the final move: 0 plays the most visited move, above 0 draws a move with probability proportional to `visits^(1/temperature)`. `MctsLevel` gives five presets, `BEGINNER` to `EXPERT`.
  - Hooks: a `PlayoutPolicy` picks playout moves and reports, by returning null, when a playout state is truly terminal (default `UniformRandomPlayoutPolicy`); a policy that wants to stop early uses a `StateEvaluator` instead, and a joint action of the wrong shape throws `IllegalActionException` from `stateTransition`; the agent computes no legal actions for playout states itself, so a policy can avoid full legal-move generation. An optional `StateEvaluator` can end a playout with estimated rewards. Tree nodes compute their legal actions when first chosen from, not when added.
  - Playout cap: a playout stops after `maxPlayoutLength` steps. It is then scored by the evaluator if there is one, and otherwise as neutral, 0 for every player.
  - Domain hooks: `GoPlayoutPolicy` plays a random legal point that is not the mover's own single-point eye and passes only when none is left (the stopping rule in [decisions.md](decisions.md)); with `preferTactics` on (off by default) it first captures an opponent group in atari, then extends an own group in atari to two or more liberties. `GoPlayoutPolicy.isOwnEye` is the eye test and `GoPlayoutPolicy.moveCap(boardSize)` the suggested `maxPlayoutLength`. `GoAreaEvaluator` scores a playout that reaches the cap by `GoSimulator.score` instead of as neutral. `HexPlayoutPolicy` plays a uniformly random empty cell, the same moves and odds as the default, without building the legal set. Each throws `IllegalArgumentException` for another domain. Every move they play is legal by the simulator's rules.
  - Takes a `Random`; a seeded agent repeats its moves. The search tree is local to each call, so a call can run on a background thread; one instance should not run two searches at once with a seeded `Random`.
- `ChessAlphaBetaAgent` (in `domains.chess`) — plays chess only, and throws `IllegalArgumentException` for another domain. It returns null when it is not the player's turn or the game is over.
  - Search: negamax with alpha-beta and iterative deepening, then a quiescence search over captures and promotions (and every reply when in check). Evaluation is material plus piece-square tables, in centipawns.
  - Game ends are scored from `ChessSimulator.calculateRewards`, so the agent knows exactly the draws the simulator has: stalemate, the fifty-move rule and threefold repetition. A mate `n` plies away scores `MATE_SCORE - n`.
  - Budget: `maxDepth` in plies, `timeLimitMillis` (0 for none), and an `isCancelled` callback that another thread can use to stop the search. The move comes from the last depth searched in full. Stopped before depth 1 finishes, it returns the best move found so far, or the first legal move.
  - Strength: `ChessStrength` levels (`BEGINNER` to `EXPERT`) set a depth, a time limit, a margin and a temperature. At a level with a margin, the agent picks among root moves scored within the margin of the best, by a softmax over their scores at that temperature. It always plays a forced mate.
  - `search(state)` returns a `ChessSearchResult`: the move, its score, the depth completed, the nodes visited and the time taken.
  - With a seeded `Random` and no time limit, the same position gives the same move.

## Non-goals

Current scope, open to change:

- Games with chance (dice, shuffled cards) or hidden information, for now. Backgammon and Yahtzee were removed; see [decisions.md](decisions.md).
- A user interface, network play, or a game-loop runner.

package com.castlefrog.agl

import com.castlefrog.agl.domains.breakthrough.BreakthroughSimulator
import com.castlefrog.agl.domains.breakthrough.BreakthroughState
import com.castlefrog.agl.domains.amazons.AmazonsSimulator
import com.castlefrog.agl.domains.amazons.AmazonsState
import com.castlefrog.agl.domains.chess.ChessSimulator
import com.castlefrog.agl.domains.chess.ChessState
import com.castlefrog.agl.domains.connect4.Connect4Simulator
import com.castlefrog.agl.domains.connect4.Connect4State
import com.castlefrog.agl.domains.draughts.DraughtsSimulator
import com.castlefrog.agl.domains.draughts.DraughtsState
import com.castlefrog.agl.domains.grandchess.GrandChessSimulator
import com.castlefrog.agl.domains.grandchess.GrandChessState
import com.castlefrog.agl.domains.go.GoRules
import com.castlefrog.agl.domains.go.GoSimulator
import com.castlefrog.agl.domains.go.GoState
import com.castlefrog.agl.domains.havannah.HavannahSimulator
import com.castlefrog.agl.domains.havannah.HavannahState
import com.castlefrog.agl.domains.hex.HexSimulator
import com.castlefrog.agl.domains.hex.HexState
import com.castlefrog.agl.domains.hexdame.HexdameSimulator
import com.castlefrog.agl.domains.hexdame.HexdameState
import com.castlefrog.agl.domains.linesofaction.LinesOfActionSimulator
import com.castlefrog.agl.domains.linesofaction.LinesOfActionState
import com.castlefrog.agl.domains.shogi.ShogiSimulator
import com.castlefrog.agl.domains.shogi.ShogiState
import com.castlefrog.agl.domains.xiangqi.XiangqiSimulator
import com.castlefrog.agl.domains.xiangqi.XiangqiState
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/**
 * Parameterized harness: every domain must satisfy [SimulatorContract], including
 * [Simulator.isLegalAction] agreeing with [Simulator.calculateLegalActions].
 */
@RunWith(Parameterized::class)
class CrossDomainSimulatorContractTest(
    @Suppress("unused") private val domainName: String,
    private val runContracts: () -> Unit
) {

    @Test
    fun stateTransitionAndCopyContracts() {
        runContracts()
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun domains(): Collection<Array<Any>> = listOf(
            arrayOf(
                "Connect4",
                {
                    SimulatorContract.assertDomainContracts(
                        simulator = Connect4Simulator(),
                        mutateNested = { state: Connect4State -> state.bitBoards[0] = state.bitBoards[0] xor 1L }
                    )
                }
            ),
            arrayOf(
                "Hex",
                {
                    SimulatorContract.assertDomainContracts(
                        simulator = HexSimulator(boardSize = 5),
                        mutateNested = { state: HexState ->
                            state.setLocation(0, 0, HexState.LOCATION_BLACK)
                        }
                    )
                }
            ),
            arrayOf(
                "Havannah",
                {
                    SimulatorContract.assertDomainContracts(
                        simulator = HavannahSimulator(base = 5),
                        mutateNested = { state: HavannahState ->
                            state.locations[0][0] = HavannahState.LOCATION_BLACK
                        }
                    )
                }
            ),
            arrayOf(
                "Chess",
                {
                    SimulatorContract.assertDomainContracts(
                        simulator = ChessSimulator(),
                        mutateNested = { state: ChessState ->
                            state.set(0, 1, ChessState.EMPTY)
                        }
                    )
                }
            ),
            arrayOf(
                "Grand Chess",
                {
                    SimulatorContract.assertDomainContracts(
                        simulator = GrandChessSimulator(),
                        mutateNested = { state: GrandChessState ->
                            state.set(0, 2, GrandChessState.EMPTY)
                        }
                    )
                }
            ),
            arrayOf(
                "Shogi",
                {
                    SimulatorContract.assertDomainContracts(
                        simulator = ShogiSimulator(),
                        mutateNested = { state: ShogiState ->
                            state.hands[0][ShogiState.PAWN] += 1
                        }
                    )
                }
            ),
            arrayOf(
                "Xiangqi",
                {
                    SimulatorContract.assertDomainContracts(
                        simulator = XiangqiSimulator(),
                        mutateNested = { state: XiangqiState ->
                            state.set(0, 3, XiangqiState.EMPTY)
                            state.positionHistory.add("mutated")
                        }
                    )
                }
            ),
            arrayOf(
                "Draughts",
                {
                    SimulatorContract.assertDomainContracts(
                        simulator = DraughtsSimulator(),
                        mutateNested = { state: DraughtsState ->
                            state.set(0, 2, DraughtsState.EMPTY)
                        }
                    )
                }
            ),
            arrayOf(
                "Hexdame",
                {
                    SimulatorContract.assertDomainContracts(
                        simulator = HexdameSimulator(),
                        mutateNested = { state: HexdameState ->
                            state.set(0, 0, HexdameState.EMPTY)
                        }
                    )
                }
            ),
            arrayOf(
                "Breakthrough",
                {
                    SimulatorContract.assertDomainContracts(
                        simulator = BreakthroughSimulator(),
                        mutateNested = { state: BreakthroughState ->
                            state.set(0, 0, BreakthroughState.EMPTY)
                        }
                    )
                }
            ),
            arrayOf(
                "Amazons",
                {
                    SimulatorContract.assertDomainContracts(
                        simulator = AmazonsSimulator(),
                        mutateNested = { state: AmazonsState ->
                            state.set(4, 4, AmazonsState.ARROW)
                        }
                    )
                }
            ),
            arrayOf(
                "Lines of Action",
                {
                    SimulatorContract.assertDomainContracts(
                        simulator = LinesOfActionSimulator(),
                        mutateNested = { state: LinesOfActionState ->
                            state.set(1, 0, LinesOfActionState.EMPTY)
                        }
                    )
                }
            ),
            arrayOf(
                "Go",
                {
                    SimulatorContract.assertDomainContracts(
                        simulator = GoSimulator(boardSize = 5),
                        mutateNested = { state: GoState ->
                            state.set(0, 0, GoState.LOCATION_BLACK)
                        }
                    )
                }
            ),
            arrayOf(
                "Go (Chinese rules)",
                {
                    SimulatorContract.assertDomainContracts(
                        simulator = GoSimulator(boardSize = 5, rules = GoRules.CHINESE),
                        mutateNested = { state: GoState ->
                            state.set(0, 0, GoState.LOCATION_BLACK)
                        }
                    )
                }
            )
        )
    }
}

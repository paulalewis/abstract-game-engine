package com.castlefrog.agl.domains.go

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.random.Random

/**
 * Seeded games under both rule sets and several board sizes, each folded into one
 * fingerprint of every ply's legal actions, rewards, terminal flag, board, turn, pass
 * and capture counters, plus the final position history.
 *
 * The expected fingerprints were recorded with the simulator as it was before the
 * one-pass placement and shared history snapshots (#77), so they pin superko, suicide
 * and capture behaviour to the old code path. A change here is a rule change.
 */
class GoReferenceGamesTest {

    @Test
    fun seededGamesMatchTheRecordedFingerprints() {
        val actual = CASES.map { (rules, size, seed) -> "$rules/$size/$seed" to fingerprint(rules, size, seed) }
        val mismatches = actual.filter { (key, value) -> EXPECTED[key] != value }
        assertEquals(
            "fingerprints changed:\n" + actual.joinToString("\n") { (k, v) -> "\"$k\" to ${v}L," },
            emptyList<Pair<String, Long>>(),
            mismatches
        )
    }

    @Test
    fun playoutPolicyGamesMatchTheRecordedFingerprints() {
        val actual = POLICY_CASES.map { (rules, size, seed) ->
            "$rules/$size/$seed" to policyFingerprint(rules, size, seed)
        }
        val mismatches = actual.filter { (key, value) -> EXPECTED_POLICY[key] != value }
        assertEquals(
            "fingerprints changed:\n" + actual.joinToString("\n") { (k, v) -> "\"$k\" to ${v}L," },
            emptyList<Pair<String, Long>>(),
            mismatches
        )
    }

    private class Digest {
        var value = -0x340d631b7bdddcdbL // FNV-1a 64-bit offset basis

        fun add(x: Int) {
            value = (value xor x.toLong()) * 0x100000001b3L
        }
    }

    /**
     * Mostly the playout stopping rule (no own-eye fills), with some uniform picks over
     * every legal action, passes and eye fills included, so self-capture and superko
     * come up. Capped at four plies per point.
     */
    private fun fingerprint(rules: GoRules, size: Int, seed: Long): Long {
        val simulator = GoSimulator(boardSize = size, rules = rules)
        val random = Random(seed)
        val digest = Digest()
        var state = simulator.initialState
        var plies = 0
        while (true) {
            val legal = simulator.calculateLegalActions(state)
            addPly(digest, simulator, state, legal)
            if (legal.all { it.isEmpty() } || plies >= 4 * size * size) break
            val turn = state.agentTurn.toInt()
            val moves = legal[turn].sortedWith(ACTION_ORDER)
            val stone = if (turn == 0) GoState.LOCATION_BLACK else GoState.LOCATION_WHITE
            val action = if (random.nextInt(10) == 0) {
                moves[random.nextInt(moves.size)]
            } else {
                val candidates = moves.filter { !it.isPass && !GoPlayoutPolicy.isOwnEye(state, it.x, it.y, stone) }
                if (candidates.isEmpty()) GoAction.pass() else candidates[random.nextInt(candidates.size)]
            }
            state = simulator.stateTransition(state, List(2) { if (it == turn) action else null })
            plies += 1
        }
        addHistory(digest, state)
        return digest.value
    }

    /** A game played by [GoPlayoutPolicy], with tactics on for odd seeds. */
    private fun policyFingerprint(rules: GoRules, size: Int, seed: Long): Long {
        val simulator = GoSimulator(boardSize = size, rules = rules)
        val policy = GoPlayoutPolicy(preferTactics = seed % 2 == 1L)
        val random = Random(seed)
        val digest = Digest()
        var state = simulator.initialState
        var plies = 0
        while (plies < GoPlayoutPolicy.moveCap(size)) {
            val action = policy.selectAction(state, simulator, random) ?: break
            digest.add(if (action.isPass) -1 else action.x * size + action.y)
            val turn = state.agentTurn.toInt()
            state = simulator.stateTransition(state, List(2) { if (it == turn) action else null })
            addBoard(digest, state)
            plies += 1
        }
        addHistory(digest, state)
        return digest.value
    }

    private fun addPly(digest: Digest, simulator: GoSimulator, state: GoState, legal: List<Set<GoAction>>) {
        addBoard(digest, state)
        for (set in legal) {
            digest.add(set.size)
            for (action in set.sortedWith(ACTION_ORDER)) {
                digest.add(if (action.isPass) -1 else action.x * state.boardSize + action.y)
            }
        }
        simulator.calculateRewards(state).forEach { digest.add(it) }
        digest.add(if (simulator.isTerminalState(state)) 1 else 0)
    }

    private fun addBoard(digest: Digest, state: GoState) {
        for (x in 0 until state.boardSize) {
            for (y in 0 until state.boardSize) {
                digest.add(state.get(x, y).toInt())
            }
        }
        digest.add(state.agentTurn.toInt())
        digest.add(state.consecutivePasses)
        digest.add(state.capturedByBlack)
        digest.add(state.capturedByWhite)
        digest.add(state.positionHistory.size)
    }

    private fun addHistory(digest: Digest, state: GoState) {
        for (snapshot in state.positionHistory) {
            for (x in 0 until state.boardSize) {
                for (y in 0 until state.boardSize) {
                    digest.add(snapshotCell(snapshot, state.boardSize, x, y).toInt())
                }
            }
        }
    }

    private fun snapshotCell(snapshot: GoBoardSnapshot, boardSize: Int, x: Int, y: Int): Byte {
        assertEquals(boardSize, snapshot.boardSize)
        return snapshot.get(x, y)
    }

    companion object {
        private val ACTION_ORDER = compareBy<GoAction>({ !it.isPass }, { it.x }, { it.y })

        private val CASES = buildList {
            for (rules in GoRules.entries) {
                for (size in listOf(3, 4, 5, 7, 9)) {
                    for (seed in 1L..4L) add(Triple(rules, size, seed))
                }
                add(Triple(rules, 13, 1L))
            }
        }

        private val POLICY_CASES = buildList {
            for (rules in GoRules.entries) {
                for (size in listOf(5, 9, 13)) {
                    for (seed in 1L..4L) add(Triple(rules, size, seed))
                }
            }
        }

        private val EXPECTED: Map<String, Long> = mapOf(
            "TROMP_TAYLOR/3/1" to 3479233559150300502L,
            "TROMP_TAYLOR/3/2" to -883381854692804015L,
            "TROMP_TAYLOR/3/3" to -4242267554807333270L,
            "TROMP_TAYLOR/3/4" to -8790376345267626086L,
            "TROMP_TAYLOR/4/1" to 5153206983977374855L,
            "TROMP_TAYLOR/4/2" to -1215924178380753891L,
            "TROMP_TAYLOR/4/3" to 6112244525964357051L,
            "TROMP_TAYLOR/4/4" to 6839654746850138841L,
            "TROMP_TAYLOR/5/1" to 1179823037230892549L,
            "TROMP_TAYLOR/5/2" to -2911503040910450008L,
            "TROMP_TAYLOR/5/3" to 3037748444220424965L,
            "TROMP_TAYLOR/5/4" to -7965791693087897230L,
            "TROMP_TAYLOR/7/1" to 4207755879703206144L,
            "TROMP_TAYLOR/7/2" to 686895936792751723L,
            "TROMP_TAYLOR/7/3" to 4749816543402650342L,
            "TROMP_TAYLOR/7/4" to -5990609881706167458L,
            "TROMP_TAYLOR/9/1" to 1122941081532933900L,
            "TROMP_TAYLOR/9/2" to 7439705936062303888L,
            "TROMP_TAYLOR/9/3" to 5625480613081740639L,
            "TROMP_TAYLOR/9/4" to -7087310391608389202L,
            "TROMP_TAYLOR/13/1" to -6401456399699499357L,
            "CHINESE/3/1" to 3479233559150300502L,
            "CHINESE/3/2" to -4834334968895528869L,
            "CHINESE/3/3" to -8854327138915631406L,
            "CHINESE/3/4" to -5200829472279123147L,
            "CHINESE/4/1" to 1789642147781439065L,
            "CHINESE/4/2" to 315546036234383749L,
            "CHINESE/4/3" to 4512194954337675082L,
            "CHINESE/4/4" to 2796328760813788631L,
            "CHINESE/5/1" to -3586521187561263214L,
            "CHINESE/5/2" to 1748256251372928616L,
            "CHINESE/5/3" to -1946509118553700411L,
            "CHINESE/5/4" to -3005391834822432019L,
            "CHINESE/7/1" to 3457355410548277158L,
            "CHINESE/7/2" to -8183034085043039802L,
            "CHINESE/7/3" to 4108943456984991886L,
            "CHINESE/7/4" to -1243040857284913875L,
            "CHINESE/9/1" to 6754008457398400675L,
            "CHINESE/9/2" to 3075247113005808301L,
            "CHINESE/9/3" to 6611054897896208890L,
            "CHINESE/9/4" to 4798463664014367157L,
            "CHINESE/13/1" to 7684428593011484047L
        )

        private val EXPECTED_POLICY: Map<String, Long> = mapOf(
            "TROMP_TAYLOR/5/1" to -6497998115172277517L,
            "TROMP_TAYLOR/5/2" to 1267109016243458264L,
            "TROMP_TAYLOR/5/3" to 4093977210275628630L,
            "TROMP_TAYLOR/5/4" to 734035151850721840L,
            "TROMP_TAYLOR/9/1" to 6372347544435840942L,
            "TROMP_TAYLOR/9/2" to 1934593127051579824L,
            "TROMP_TAYLOR/9/3" to 2902814519032905329L,
            "TROMP_TAYLOR/9/4" to -6521163243318454973L,
            "TROMP_TAYLOR/13/1" to -2996216599735852756L,
            "TROMP_TAYLOR/13/2" to -15352994317383989L,
            "TROMP_TAYLOR/13/3" to -385118551011712891L,
            "TROMP_TAYLOR/13/4" to 7125612049597586486L,
            "CHINESE/5/1" to 5516225927574689243L,
            "CHINESE/5/2" to 4446058942180148511L,
            "CHINESE/5/3" to 4093977210275628630L,
            "CHINESE/5/4" to 8081151609880898041L,
            "CHINESE/9/1" to 6372347544435840942L,
            "CHINESE/9/2" to 3987102842066005127L,
            "CHINESE/9/3" to 2902814519032905329L,
            "CHINESE/9/4" to 8667222098108411706L,
            "CHINESE/13/1" to -2996216599735852756L,
            "CHINESE/13/2" to 5694335154204379992L,
            "CHINESE/13/3" to -385118551011712891L,
            "CHINESE/13/4" to 4565415816531714436L
        )
    }
}

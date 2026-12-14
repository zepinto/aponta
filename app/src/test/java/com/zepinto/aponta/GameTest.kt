package com.zepinto.aponta

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

class GameTest {
    private fun pool(n: Int) = (1..n).map { i -> Card(Deck.LIGHT, Lang.entries.associateWith { "card $i" }) }
    private val names = listOf("Ana", "Rui", "Eva", "Tom")

    private fun voteAll(game: Game, targets: List<Int>): Game {
        var g = Engine.answer(game)
        repeat(g.players.size) {
            g = Engine.ready(g)
            val voter = g.voter
            g = Engine.vote(g, targets[voter])
        }
        return g
    }

    @Test
    fun everyDeckParsesFullyWithoutDuplicates() {
        val dir = File("src/main/assets/cards")
        val all = Deck.entries.flatMap { deck ->
            val text = File(dir, "${deck.key}.txt").readText()
            val cards = Cards.parse(deck, text)
            assertEquals("every block of ${deck.key} is a card", text.trim().split(Regex("\n\\s*\n")).size, cards.size)
            assertTrue("${deck.key} has enough cards", cards.size >= 50)
            cards.forEach { c ->
                assertTrue(c.key, c.say(Lang.EN).startsWith("Who is most likely to "))
                assertTrue(c.key, c.say(Lang.PT).startsWith("Quem é o mais provável de "))
                assertTrue(c.key, c.say(Lang.ES).startsWith("¿Quién es más probable que "))
            }
            cards
        }
        assertEquals("no card twice", all.size, all.map { it.key.lowercase() }.toSet().size)
    }

    @Test
    fun namesAreCleanedAndNotRepeated() {
        assertTrue(Engine.canAdd(listOf("Ana"), "  Rui "))
        assertFalse(Engine.canAdd(listOf("Ana"), "ana"))
        assertFalse(Engine.canAdd(listOf("Ana"), "   "))
        assertEquals("Ana Maria", Engine.cleanName("  Ana   Maria "))
        assertFalse(Engine.canStart(listOf("Ana", "Rui"), Settings()))
        assertFalse(Engine.canStart(names, Settings(decks = emptySet())))
    }

    @Test
    fun aGameHasTheCardsAskedFor() {
        val game = Engine.start(names, Settings(cards = 5), pool(30), Random(1))
        assertEquals(5, game.cards.size)
        assertEquals(25, game.spare.size)
        val skipped = Engine.skip(game)
        assertFalse(skipped.card.key == game.card.key)
        assertEquals(24, skipped.spare.size)
    }

    @Test
    fun votingWithTheMajorityScores() {
        val game = Engine.start(names, Settings(cards = 5), pool(30), Random(1))
        // Ana, Rui and Eva point at Rui; Tom points at himself
        val g = voteAll(game, listOf(1, 1, 1, 3))
        assertEquals(Phase.REVEAL, g.phase)
        assertEquals(setOf(1), g.tops)
        assertEquals(listOf(1, 1, 1, 0), g.players.map { it.score })
        assertEquals(listOf(0, 1, 0, 0), g.players.map { it.crowns })
        assertEquals(listOf(0, 3, 0, 1), g.players.map { it.fingers })
    }

    @Test
    fun aTieCrownsEveryoneTied() {
        val game = Engine.start(names, Settings(cards = 5), pool(30), Random(1))
        val g = voteAll(game, listOf(1, 0, 1, 0))
        assertEquals(setOf(0, 1), g.tops)
        assertEquals(listOf(1, 1, 1, 1), g.players.map { it.score })
    }

    @Test
    fun everyPlayerVotesOnceAndTheFirstVoterMovesOn() {
        var g = Engine.start(names, Settings(cards = 2), pool(30), Random(1))
        val first = g.first
        g = Engine.answer(g)
        val order = mutableListOf<Int>()
        repeat(4) {
            order += g.voter
            g = Engine.vote(Engine.ready(g), 0)
        }
        assertEquals(setOf(0, 1, 2, 3), order.toSet())
        assertEquals(first, order.first())
        g = Engine.next(g)
        assertEquals(Phase.CARD, g.phase)
        assertEquals((first + 1) % 4, g.first)
        g = Engine.next(voteAll(g, listOf(2, 2, 2, 2)))
        assertEquals(Phase.OVER, g.phase)
    }

    @Test
    fun outLoudCountsWhoWasPointedAt() {
        var g = Engine.start(names, Settings(mode = Mode.ALOUD, cards = 1), pool(30), Random(1))
        g = Engine.answer(g)
        assertEquals(Phase.REVEAL, g.phase)
        g = Engine.point(Engine.point(Engine.point(g, 2), 3), 3)
        assertEquals(setOf(2), g.tops)
        g = Engine.next(g)
        assertEquals(Phase.OVER, g.phase)
        assertEquals(listOf(0, 0, 1, 0), g.players.map { it.crowns })
        assertEquals(listOf(1, 2, 2, 2), Engine.standings(g.players) { it.crowns }.map { it.first })
    }
}

package com.zepinto.aponta

import kotlin.random.Random

/** The packs of cards, from the tamest to the cheekiest. */
enum class Deck(val key: String, val emoji: String) {
    LIGHT("light", "🌤️"),
    PARTY("party", "🎉"),
    SPICY("spicy", "🌶️"),
}

/** One "who is most likely to…" question, in every language of the game. */
data class Card(val deck: Deck, val text: Map<Lang, String>) {
    val key: String get() = text.getValue(Lang.EN)
    fun say(lang: Lang) = text[lang] ?: text.getValue(Lang.EN)
}

object Cards {
    /** Blocks of three lines (en:, pt:, es:) separated by empty lines. A block missing a language is left out. */
    fun parse(deck: Deck, text: String): List<Card> =
        text.replace("\r", "").split(Regex("\n\\s*\n")).mapNotNull { block ->
            val lines = block.lines().mapNotNull { line ->
                val lang = Lang.fromCode(line.substringBefore(':').trim()) ?: return@mapNotNull null
                val said = line.substringAfter(':').trim()
                if (said.isEmpty()) null else lang to said
            }.toMap()
            if (lines.size == Lang.entries.size) Card(deck, lines) else null
        }
}

/** How the group answers a card. */
enum class Mode {
    /** Everybody points at somebody on the count of three. Nothing is counted but who got the most fingers. */
    ALOUD,

    /** The phone goes round and everybody votes without the others seeing. Voting with the majority scores. */
    SECRET,
}

data class Settings(val decks: Set<Deck> = setOf(Deck.LIGHT, Deck.PARTY), val mode: Mode = Mode.SECRET, val cards: Int = 10) {
    companion object {
        val CARD_OPTIONS = listOf(5, 10, 15)
    }
}

enum class Phase { CARD, PASS, VOTE, REVEAL, OVER }

/**
 * [score] is how often the player voted with the majority, [crowns] how often they were the one most pointed at,
 * [fingers] how many votes they got in all.
 */
data class Player(val name: String, val score: Int = 0, val crowns: Int = 0, val fingers: Int = 0)

data class Game(
    val players: List<Player>,
    val settings: Settings,
    val cards: List<Card>,
    /** Cards to swap in when one is skipped. */
    val spare: List<Card> = emptyList(),
    val index: Int = 0,
    val phase: Phase = Phase.CARD,
    /** Who votes first on this card; it moves one place with every card. */
    val first: Int = 0,
    /** How many players have voted on this card. */
    val turn: Int = 0,
    /** Who each player voted for, by player index. */
    val votes: List<Int?> = List(players.size) { null },
    /** The players most pointed at on this card (more than one on a tie). */
    val tops: Set<Int> = emptySet(),
) {
    val card: Card get() = cards[index]
    val voter: Int get() = (first + turn) % players.size
    val last: Boolean get() = index == cards.lastIndex

    /** How many votes each player got on this card. */
    fun tally(): List<Int> = players.indices.map { p -> votes.count { it == p } }
}

object Engine {
    const val MIN_PLAYERS = 3
    const val MAX_PLAYERS = 16
    const val MAX_NAME = 14

    fun cleanName(raw: String) = raw.trim().replace(Regex("\\s+"), " ").take(MAX_NAME)

    fun canAdd(names: List<String>, raw: String): Boolean {
        val name = cleanName(raw)
        return name.isNotEmpty() && names.size < MAX_PLAYERS && names.none { it.equals(name, ignoreCase = true) }
    }

    fun canStart(names: List<String>, settings: Settings) = names.size >= MIN_PLAYERS && settings.decks.isNotEmpty()

    /** [pool] is every card of the chosen decks that may come up, the ones not seen lately first. */
    fun start(names: List<String>, settings: Settings, pool: List<Card>, rng: Random = Random): Game {
        val drawn = pool.take(settings.cards).shuffled(rng)
        return Game(
            players = names.map { Player(it) },
            settings = settings,
            cards = drawn,
            spare = pool.drop(settings.cards),
            first = rng.nextInt(names.size),
        )
    }

    /** Another card instead of this one, while it has not been voted on. */
    fun skip(game: Game): Game {
        if (game.phase != Phase.CARD || game.spare.isEmpty()) return game
        return game.copy(cards = game.cards.toMutableList().also { it[game.index] = game.spare.first() }, spare = game.spare.drop(1))
    }

    /** The card has been read: the phone goes to the first voter, or everybody points. */
    fun answer(game: Game): Game = when {
        game.phase != Phase.CARD -> game
        game.settings.mode == Mode.ALOUD -> game.copy(phase = Phase.REVEAL, tops = emptySet())
        else -> game.copy(phase = Phase.PASS, turn = 0, votes = List(game.players.size) { null })
    }

    /** The voter has the phone. */
    fun ready(game: Game): Game = if (game.phase == Phase.PASS) game.copy(phase = Phase.VOTE) else game

    /** The voter's choice. A player may vote for themselves. After the last vote the result is counted. */
    fun vote(game: Game, target: Int): Game {
        if (game.phase != Phase.VOTE || target !in game.players.indices) return game
        val votes = game.votes.toMutableList().also { it[game.voter] = target }
        if (game.turn + 1 < game.players.size) return game.copy(votes = votes, turn = game.turn + 1, phase = Phase.PASS)
        val counted = game.copy(votes = votes)
        val tally = counted.tally()
        val most = tally.max()
        val tops = tally.indices.filter { tally[it] == most }.toSet()
        return counted.copy(
            phase = Phase.REVEAL,
            tops = tops,
            players = counted.players.mapIndexed { i, p ->
                p.copy(
                    score = p.score + if (votes[i] in tops) 1 else 0,
                    crowns = p.crowns + if (i in tops) 1 else 0,
                    fingers = p.fingers + tally[i],
                )
            },
        )
    }

    /** Out loud: the group says who got the most fingers (tap again to take it back). */
    fun point(game: Game, target: Int): Game {
        if (game.phase != Phase.REVEAL || game.settings.mode != Mode.ALOUD || target !in game.players.indices) return game
        return game.copy(tops = if (target in game.tops) game.tops - target else game.tops + target)
    }

    /** The next card, or the end of the game. */
    fun next(game: Game): Game {
        if (game.phase != Phase.REVEAL) return game
        val players = if (game.settings.mode == Mode.ALOUD) {
            game.players.mapIndexed { i, p -> if (i in game.tops) p.copy(crowns = p.crowns + 1) else p }
        } else game.players
        if (game.last) return game.copy(players = players, phase = Phase.OVER)
        return game.copy(
            players = players, index = game.index + 1, phase = Phase.CARD,
            first = (game.first + 1) % game.players.size, turn = 0, votes = List(game.players.size) { null }, tops = emptySet(),
        )
    }

    /** Players by [value], best first, with their place: players level with each other share it. */
    fun standings(players: List<Player>, value: (Player) -> Int): List<Pair<Int, Player>> {
        val sorted = players.sortedByDescending(value)
        return sorted.map { p -> (sorted.indexOfFirst { value(it) == value(p) } + 1) to p }
    }
}

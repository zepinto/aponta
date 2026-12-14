package com.zepinto.aponta

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.sin

import kotlinx.coroutines.delay

@Composable
fun ApontaApp(vm: GameViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val t = state.lang.strings
    var showRules by rememberSaveable { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf(false) }

    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) vm.onPause()
            if (event == Lifecycle.Event.ON_RESUME) vm.onResume()
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    val game = state.game
    BackHandler(enabled = game != null) { if (game?.phase == Phase.OVER) vm.quit() else confirmLeave = true }
    BackHandler(enabled = showRules) { showRules = false }

    val tilt = rememberTilt()
    CompositionLocalProvider(LocalStrings provides t, LocalTilt provides tilt, LocalSfx provides vm::play) {
        Backdrop(Modifier.fillMaxSize())
        val screenKey = when {
            showRules -> "rules"
            game == null -> "setup"
            else -> "${game.phase}-${game.index}-${game.turn}-${game.card.key.hashCode()}"
        }
        key(screenKey) {
            Entering {
                when {
                    showRules -> RulesScreen(onBack = { showRules = false })
                    game == null -> SetupScreen(state, vm, onRules = { showRules = true })
                    game.phase == Phase.CARD -> CardScreen(state, game, vm, onLeave = { confirmLeave = true })
                    game.phase == Phase.PASS -> PassScreen(game, vm::ready)
                    game.phase == Phase.VOTE -> VoteScreen(state, game, vm::vote)
                    game.phase == Phase.REVEAL -> RevealScreen(state, game, vm)
                    else -> OverScreen(game, onAgain = vm::again, onSetup = vm::quit)
                }
            }
        }
        if (game?.phase == Phase.OVER && !showRules) Confetti(Modifier.fillMaxSize())

        if (confirmLeave) {
            PartyDialog(
                title = t.leaveTitle, text = t.leaveText, confirm = t.leave, dismiss = t.stay,
                onConfirm = { confirmLeave = false; vm.quit() },
                onDismiss = { confirmLeave = false },
            )
        }
    }
}

// ---------------------------------------------------------------- setting up

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SetupScreen(state: UiState, vm: GameViewModel, onRules: () -> Unit) {
    val t = LocalStrings.current
    val focus = LocalFocusManager.current
    var name by rememberSaveable { mutableStateOf("") }
    val settings = state.settings
    fun add() {
        if (vm.addPlayer(name)) name = ""
    }
    Page {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Mascot(Modifier.size(96.dp))
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text("Aponta!", fontSize = 36.sp, fontWeight = FontWeight.Bold)
                Text(t.tagline, color = Palette.Lilac, fontSize = 14.sp)
            }
            MusicButton(state.musicOn) { vm.setMusic(!state.musicOn) }
            Spacer(Modifier.width(8.dp))
            HelpButton(onRules)
        }
        LanguagePicker(state.lang, vm::setLanguage)

        Text(t.playersTitle(state.names.size), fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(Engine.MAX_NAME) },
                placeholder = { Text(t.nameHint) },
                singleLine = true,
                shape = Pill,
                colors = fieldColors(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { add() }),
                modifier = Modifier.weight(1f),
            )
            PillButton(t.add, { add() }, enabled = Engine.canAdd(state.names, name), color = Palette.Aqua, cue = null)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            state.names.forEachIndexed { i, n ->
                Row(
                    Modifier
                        .clip(Pill)
                        .background(Color.White.copy(alpha = 0.10f))
                        .clickable { vm.removePlayer(i) }
                        .semantics { contentDescription = t.removePlayer(n) }
                        .padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Token(n, i, size = 30.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(n, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(8.dp))
                    Text("✕", color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp)
                }
            }
        }
        if (state.names.size < Engine.MIN_PLAYERS) Text(t.needPlayers, color = Palette.Sun, fontSize = 14.sp)

        Text(t.decksTitle, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Deck.entries.forEachIndexed { i, deck ->
                Choice("${deck.emoji} ${t.deckName(deck)}", deck in settings.decks, Modifier.weight(1f), color = Palette.avatar(i)) { vm.toggleDeck(deck) }
            }
        }
        if (settings.decks.isEmpty()) Text(t.needDeck, color = Palette.Sun, fontSize = 14.sp)

        Panel(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(t.modeTitle, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Choice("🤫 ${t.modeSecret}", settings.mode == Mode.SECRET, Modifier.weight(1f)) { vm.setMode(Mode.SECRET) }
                    Choice("🗣️ ${t.modeAloud}", settings.mode == Mode.ALOUD, Modifier.weight(1f)) { vm.setMode(Mode.ALOUD) }
                }
                Text(if (settings.mode == Mode.SECRET) t.modeSecretDesc else t.modeAloudDesc, fontSize = 13.sp, lineHeight = 17.sp, color = Color.White.copy(alpha = 0.75f))
                Text(t.lengthTitle, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Settings.CARD_OPTIONS.forEach { n -> Choice("$n", settings.cards == n, Modifier.weight(1f)) { vm.setCards(n) } }
                }
            }
        }
        PillButton("▶  ${t.start}", { focus.clearFocus(); vm.start() }, Modifier.fillMaxWidth(), enabled = Engine.canStart(state.names, settings), color = Palette.Sun, cue = null)
    }
}

// ---------------------------------------------------------------- a card

/** The question, as a big card. */
@Composable
private fun QuestionCard(game: Game, lang: Lang, modifier: Modifier = Modifier, small: Boolean = false) {
    val t = LocalStrings.current
    val deck = game.card.deck
    Panel(modifier.fillMaxWidth(), tint = Palette.avatar(deck.ordinal)) {
        Column(
            Modifier.padding(horizontal = 20.dp, vertical = if (small) 14.dp else 26.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (!small) Chip("${deck.emoji} ${t.deckName(deck)}", Palette.avatar(deck.ordinal))
            Text(
                game.card.say(lang),
                fontSize = if (small) 19.sp else 28.sp, lineHeight = if (small) 24.sp else 35.sp,
                fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun CardScreen(state: UiState, game: Game, vm: GameViewModel, onLeave: () -> Unit) {
    val t = LocalStrings.current
    val sfx = LocalSfx.current
    // out loud: three, two, one, point
    var count by remember { mutableStateOf(0) }
    LaunchedEffect(count) {
        if (count > 0) {
            sfx(Cue.TICK, 1f + (3 - count) * 0.12f)
            delay(800)
            if (count == 1) vm.answer() else count -= 1
        }
    }
    Page(scroll = false) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(t.cardOf(game.index + 1, game.cards.size), color = Color.White.copy(alpha = 0.75f), modifier = Modifier.weight(1f))
            TextButton(onClick = onLeave) { Text(t.leave, color = Palette.Coral, fontWeight = FontWeight.Bold) }
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
            if (count > 0) {
                Text("$count", fontSize = 120.sp, fontWeight = FontWeight.Bold, color = Palette.Sun)
            } else {
                Mascot(Modifier.size(110.dp))
            }
            QuestionCard(game, state.lang)
            Text(t.readAloud, color = Palette.Lilac, textAlign = TextAlign.Center)
        }
        if (game.settings.mode == Mode.SECRET) {
            PillButton("🤫  ${t.voteButton}", vm::answer, Modifier.fillMaxWidth(), color = Palette.Sun, cue = null)
        } else {
            PillButton("👉  ${t.pointButton}", { if (count == 0) count = 3 }, Modifier.fillMaxWidth(), enabled = count == 0, color = Palette.Sun, cue = null)
        }
        TextButton(onClick = vm::skip, enabled = game.spare.isNotEmpty() && count == 0, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text("↻ ${t.skip}", color = Palette.Aqua, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun PassScreen(game: Game, onReady: () -> Unit) {
    val t = LocalStrings.current
    val voter = game.players[game.voter]
    Page(scroll = false) {
        Text(t.voteOf(game.turn + 1, game.players.size), color = Color.White.copy(alpha = 0.75f))
        Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
            Token(voter.name, game.voter, size = 110.dp)
            Text(t.passTo(voter.name), fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text("🙈 ${t.passHint}", color = Palette.Lilac, textAlign = TextAlign.Center)
        }
        PillButton(t.itsMe(voter.name), onReady, Modifier.fillMaxWidth(), color = Palette.avatar(game.voter), cue = null)
    }
}

@Composable
private fun VoteScreen(state: UiState, game: Game, onVote: (Int) -> Unit) {
    val t = LocalStrings.current
    val voter = game.players[game.voter]
    Page {
        QuestionCard(game, state.lang, small = true)
        Text(t.whoVote(voter.name), fontWeight = FontWeight.Bold, fontSize = 20.sp)
        game.players.chunked(2).forEachIndexed { row, pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEachIndexed { col, p ->
                    val i = row * 2 + col
                    Press3D({ onVote(i) }, Modifier.weight(1f), color = Palette.avatar(i), radius = 20.dp, depth = 5.dp, cue = null, padding = PaddingValues(horizontal = 12.dp, vertical = 14.dp)) {
                        Text(p.name, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Palette.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        Text(t.selfAllowed, color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
    }
}

// ---------------------------------------------------------------- who got the fingers

@Composable
private fun RevealScreen(state: UiState, game: Game, vm: GameViewModel) {
    val t = LocalStrings.current
    val aloud = game.settings.mode == Mode.ALOUD
    val tally = game.tally()
    val most = (tally.maxOrNull() ?: 0).coerceAtLeast(1)
    Page {
        QuestionCard(game, state.lang, small = true)
        if (aloud) {
            Text("👉 ${t.whoGotMost}", fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text(t.whoGotMostHint, color = Palette.Lilac, fontSize = 14.sp)
            game.players.chunked(2).forEachIndexed { row, pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEachIndexed { col, p ->
                        val i = row * 2 + col
                        val on = i in game.tops
                        Press3D({ vm.point(i) }, Modifier.weight(1f), color = if (on) Palette.Sun else Color(0xFF4A3F7A), radius = 20.dp, depth = 5.dp, cue = null, padding = PaddingValues(horizontal = 12.dp, vertical = 14.dp)) {
                            Text((if (on) "👉 " else "") + p.name, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = if (on) Palette.Ink else Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        } else {
            val names = game.tops.map { game.players[it].name }
            Text(
                if (names.size == 1) "👉 " + t.itsYou(names[0]) else t.itsATie(names.joinToString(", ")),
                fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, color = Palette.Sun,
            )
            Text(t.tellStory, color = Palette.Lilac, fontSize = 14.sp)
            game.players.indices.sortedByDescending { tally[it] }.forEach { i ->
                val p = game.players[i]
                val grow = remember { Animatable(0f) }
                LaunchedEffect(Unit) { grow.animateTo(1f, tween(700)) }
                Panel(Modifier.fillMaxWidth(), tint = if (i in game.tops) Palette.Sun else Color.White) {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Token(p.name, i, size = 34.dp)
                            Spacer(Modifier.width(10.dp))
                            Text(p.name, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            // who pointed at this player
                            Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
                                game.votes.forEachIndexed { v, target -> if (target == i) Token(game.players[v].name, v, size = 24.dp) }
                            }
                            Spacer(Modifier.width(10.dp))
                            Text(t.fingersCount(tally[i]), fontWeight = FontWeight.Bold, color = if (i in game.tops) Palette.Sun else Color.White.copy(alpha = 0.8f))
                        }
                        Box(Modifier.fillMaxWidth().height(8.dp).clip(Pill).background(Color.White.copy(alpha = 0.10f))) {
                            Box(Modifier.fillMaxWidth(grow.value * tally[i] / most.toFloat()).height(8.dp).clip(Pill).background(Palette.avatar(i)))
                        }
                    }
                }
            }
        }
        PillButton(if (game.last) "🏆  ${t.seeResult}" else "${t.nextCard}  ▶", vm::next, Modifier.fillMaxWidth(), color = Palette.Sun, cue = null)
    }
}

// ---------------------------------------------------------------- the end

@Composable
private fun Ranking(title: String, game: Game, value: (Player) -> Int, label: (Int) -> String) {
    Text(title, fontWeight = FontWeight.Bold, fontSize = 19.sp, color = Palette.Sun)
    Engine.standings(game.players, value).forEach { (place, p) ->
        val i = game.players.indexOf(p)
        Panel(Modifier.fillMaxWidth(), tint = if (place == 1) Palette.Sun else Color.White) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(when (place) { 1 -> "🥇"; 2 -> "🥈"; 3 -> "🥉"; else -> "$place." }, fontSize = 19.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(36.dp))
                Token(p.name, i, size = 34.dp)
                Spacer(Modifier.width(10.dp))
                Text(p.name, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(label(value(p)), fontWeight = FontWeight.Bold, color = Palette.Sun)
            }
        }
    }
}

@Composable
private fun OverScreen(game: Game, onAgain: () -> Unit, onSetup: () -> Unit) {
    val t = LocalStrings.current
    val crowned = Engine.standings(game.players) { it.crowns }.filter { it.first == 1 && it.second.crowns > 0 }.map { it.second.name }
    Page {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Mascot(Modifier.size(140.dp), mood = 1f)
            Text(t.overTitle, color = Palette.Lilac)
            Text(
                if (crowned.isEmpty()) t.nobodyPointed else "👉 " + crowned.joinToString(", "),
                fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, color = Palette.Sun,
            )
        }
        Ranking("👉 ${t.mostPointed}", game, { it.crowns }, t.times)
        if (game.settings.mode == Mode.SECRET) Ranking("🧠 ${t.bestReader}", game, { it.score }, t.points)
        PillButton(t.playAgain, onAgain, Modifier.fillMaxWidth(), color = Palette.Sun, cue = null)
        TextButton(onClick = onSetup, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text(t.changeSetup, color = Palette.Aqua, fontWeight = FontWeight.Bold) }
    }
}

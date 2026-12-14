# Aponta!

"Who is most likely to…?" for one phone. A card asks who in the group is most likely to do something, everybody
answers with one of the players, and then the arguing starts. For 3 to 16 players, in English, European Portuguese
and Spanish ("aponta" is Portuguese for "point").

## How it plays

1. Add the players, choose the packs of cards and how many cards to play (5, 10 or 15).
2. A card comes up and somebody reads it out loud. A card that does not suit the group can be swapped.
3. The group answers in one of two ways:
   - **Secret vote**: the phone goes round and each player taps a name without the others seeing (their own
     included). Then the phone shows how many fingers each player got and who pointed at whom. Whoever voted for
     the most pointed player scores a point.
   - **Point out loud**: on the count of three everybody points at a player. Tap who got the most fingers to keep
     count. No points: the quick way to play.
4. At the end: who was pointed at most often and, with the secret vote, who knows the group best.

## The cards

220 cards in three packs, each card in the three languages, in `app/src/main/assets/cards/`:

| Pack | Cards | For |
|---|---|---|
| 🌤️ Light | 80 | people who have just met, colleagues |
| 🎉 Party | 80 | sillier, hypothetical situations |
| 🌶️ Spicy | 60 | close friends: cheeky, never explicit |

A card is three lines and an empty line:

    en: Who is most likely to fall asleep at the cinema?
    pt: Quem é o mais provável de adormecer no cinema?
    es: ¿Quién es más probable que se duerma en el cine?

To add cards, add blocks to a file; the unit tests check that every block is well formed. The game brings the cards
not played lately first.

## Build

    ./gradlew testDebugUnitTest assembleRelease     # app/build/outputs/apk/release/app-release.apk

Android 8 (API 26) or later; Kotlin and Jetpack Compose. The release is signed with the debug key, for sharing
among friends. The game needs no permissions and no network.

## Layout

- `Game.kt`: the cards, the players and the rules (`Engine`), free of Android.
- `GameViewModel.kt`: what is on the screen, the sounds, and what is remembered between games.
- `Screens.kt`: the screens. `Kit.kt`, `Fx.kt`, `Theme.kt`, `Sfx.kt`, `Mascot.kt`: the look and the sounds, shared with
  the other pass-the-phone games.
- `Strings.kt`: every text, in English, European Portuguese and Spanish.

## Known limits

- Tried on an emulator only, not yet on a real phone.
- The cards were written with AI models and checked for format, not one by one.
- A game is not saved: closing the app ends it.

## Licences

The Fredoka typeface is under the SIL Open Font License (`licenses/`). Sound effects and music made with ElevenLabs.

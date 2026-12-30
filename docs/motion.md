# Motion kit

How everything in Siansa moves, on the phone and the TV. It lives in `ui/Motion.kt`. Every animation takes its
length, curve or spring from it, and every buzz is one of its three. `MotionPolicyTest` fails on one that brings its own.

## Lengths

Material 3's short3, medium2 and long2.

| Name | Length | For |
|---|---|---|
| **Fast** (`Motion.fast`) | 150 ms | A press, a dim, a label, a thumb, a control's colour |
| **Medium** (`Motion.medium`) | 300 ms | Most changes: something swaps, folds, opens or moves by itself |
| **Slow** (`Motion.slow`) | 500 ms | Colours taken from a cover, big pictures |

## Curves

| Name | For |
|---|---|
| `Motion.Standard` | Fades, colours and whatever stays on screen |
| `Motion.In` (`Motion.enter`) | Something coming in: it slows down as it lands |
| `Motion.Out` (`Motion.exit`) | Something leaving: Fast, speeding up as it goes |
| `Motion.Even` | A turn at an even pace |
| `Motion.Settle` (`Motion.settle`) | Winding down from a turn: starts gently, slows to rest |

## Springs

For what a finger moves or lets go. Only `gentle` (a hint) and `bounce` bounce.

| Name | For |
|---|---|
| `Motion.drag` | Back to its place after a finger lets go; rows and pages gliding to theirs |
| `Motion.sheet` | What slides up from the bottom and follows the finger: the queue, the player, the DJ bar |
| `Motion.snappy` | What keeps close to the finger: a letter bubble, the TV's focus; the Floating bar's pill growing and shrinking on a change of tab (Material's own spring for it) |
| `Motion.gentle` | A menu or a dot moving to a new place, with a hint of bounce |
| `Motion.bounce` | The one bouncy landing, kept for play: the dice, the playing bars coming to rest, the mini player coming back as its player closes |

## Patterns

| Pattern | How | Where |
|---|---|---|
| **Swap** | One crossfade, both in place, no gap: Medium, or Fast where a tap asks for it | A header's pictures, a restore's steps; cover and lyrics at Fast (`CoverOrLyrics`) |
| **Page** | Fade through: the old page out in 90 ms, the new one in over 210 ms (`Motion.pageIn`, `pageOut`) | Between pages on the phone. The TV changes pages at once (issue #947) |
| **Expand** | Grows down at Medium; its arrow turns with it (`Motion.expandIn`, `expandOut`) | A card or panel opening |
| **Show** | In at Fast, out at Medium (`Motion.showIn`, `showOut`) | A scroll handle, a label |
| **List move** | `Motion.drag` | Rows taking a new place |
| **Scroll** | Medium, where the scroll takes a length | To a chosen pill, year or spot. A list scrolling to a row uses Compose's own glide, which takes none |
| **Busy** | One turn in 1.2 s (`Motion.busy`) | Syncing, checking |
| **Ambient** | Very slow, there and back or round (`Motion.ambient`) | Glow's lights, a glint, the TV's wave |
| **Record** | A turn in 1.8 s, then 700 ms to wind down on `Motion.settle` | Home's pull to load, the TV's logo |
| **Highlight** | Stays, then fades over 1.5 s (`Motion.fade`) | A setting just found |

## Buzzes

`rememberBuzz()` gives the three. The phone's touch-feedback setting decides whether any is felt.

| Buzz | When |
|---|---|
| `tick` | Something passes under a dragging finger: a letter, a row's place, a step |
| `hold` | A hold has taken (`holdClickable` gives it by itself) |
| `confirm` | A gesture did something: a swipe let go past its line, a pull far enough. Felt as `hold` for now: the Compose version Siansa stays on has no confirm buzz of its own |

## With animations off

With Android's animations off (Settings › Accessibility › Remove animations) everything jumps to where it ends, and
what loops stands still. `motionOn()` is the one place that asks.

## Adding or changing motion

- Use a name from this page. A call that names nothing of the kit's fails the test.
- A vibration of its own (`QueueHaptics`, the queue swipe's click) says `// motion: exact` and why.
- A line that must be exact (a row that follows the finger with no animation) says `// motion: exact` and why.
- Something the kit lacks is added to `Motion.kt` and to this page, in a pull request of its own. `Motion.kt`, this
  page and the test have an owner (`.github/CODEOWNERS`), so the kit never changes without a review.
- What isn't in the kit on purpose: sheets that Material draws (their slide is Material's own).

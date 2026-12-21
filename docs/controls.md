# Controls kit

Each job has one control, and each control is one piece. `ControlsPolicyTest` fails on any other.

| Job | Control | Piece | Never |
|---|---|---|---|
| A word on a small rounded button: a filter, a tag, a notice, a chip | **Pill** | `SiansaPill`, or `SiansaChip` when it carries an icon of its own | Material's chips |
| On or off | **Switch** | `SiansaSwitch`, on a row through `SwitchRow`, `SwitchLine` or `StyleSwitchRow` | Material's switch, a checkbox |
| Pick one of a few | **Choice bar** | `PickBar` (through `PickOne`), `GlassPickBar` on glass, `MoodSegment` in Flow | Material's segmented or radio buttons |
| Pick one of many, or with a line on each | **Pick list** | Rows with `PickMark` | Material's radio button |
| Pick many rows in a list | **Checkbox** | Material's `Checkbox` | Anywhere but a list |
| An amount | **Slider** | `SliderRow` | |

## The pill

The same on every page: Home's notices, Your Library's filters, an artist's release types, an album's genres, every
chip in Settings.

- One line of Detail text in the middle weight, 16 dp at its sides and 8 dp above and below, fully round.
- Not chosen: filled and edged as the Design lab's Surfaces says (Glass or Solid). Chosen: the theme's chosen colour,
  or the page's Play colour on an artist's page.
- Outlined, with the edge alone, for a tag a step below the filters.

## The choice bar

- The chosen pill glides to a new choice, front edge first (`rememberPillGlide`, `drawPill`), in one colour from edge
  to edge. A choice shows nothing of its own when pressed: the pill arriving is the answer.
- A bar is as tall as its longest name needs, and every choice as tall as the tallest.
- A name that wraps is broken into lines of even length (`PickWords`).

## The switch

The knob stretches as it slides and lands round (docs/motion.md). Its colours change at Fast.

## Adding a control

Every toggle, choice bar, checkbox and pick list is counted, file by file, in the lists in `ControlsPolicyTest`. A new
one fails the test until its list is brought up to date. That file, the kit's pieces' docs and this page have an owner
(`.github/CODEOWNERS`), so a control is never added without a review.

Before adding one, say in the pull request: what it is for, why none there already does that job, and which control
from the table it is.

# Controls kit

Each job has one control, and each control is one piece. `ControlsPolicyTest` fails on Material's own controls, and
counts every control in the app, whether made from a piece or by hand with a role (a row with `Role.Switch`,
`Role.RadioButton` or `Role.Checkbox`), so a new one is never added unnoticed.

| Job | Control | Piece | Never |
|---|---|---|---|
| A word on a small rounded button: a filter, a tag, a notice, a chip | **Pill** | `SiansaPill`, or `SiansaChip` when it carries an icon of its own | Material's chips |
| On or off | **Switch** | `SiansaSwitch`, on a row through `SwitchRow` or `SwitchLine` | Material's switch, a checkbox |
| Pick one of a few | **Choice bar** | `PickBar` (through `PickOne`), `GlassPickBar` on glass, `MoodSegment` in Create a Vibe | Material's segmented or radio buttons |
| Pick one of many, or with a line on each | **Pick list** | Rows with `PickMark` | Material's radio button |
| Pick many rows in a list | **Checkbox** | Material's `Checkbox`; `TickMark` on a song row | Anywhere but a list |
| An amount | **Slider** | `SliderRow`, or `SheetSlider` on one line of a sheet | |

## The pill

The same on every page: Home's notices, Your Library's filters, an album's genres, every
chip in Settings.

- One line of Detail text in the middle weight, 16 dp at its sides and 8 dp above and below, fully round.
- Not chosen: filled and edged as the Design Lab's Surfaces says (Glass or Solid). Chosen: the theme's chosen colour,
  or the page's Play colour on an artist's page.
- Outlined, with the edge alone, for a tag a step below the filters.

## The choice bar

- Always a pill: the bar and the chosen choice in it are both fully round, on every page. `drawPill` draws no other shape,
  and `ControlsPolicyTest` fails on a bar with any other corner.
- The chosen pill glides to a new choice, front edge first (`rememberPillGlide`, `drawPill`), in one colour from edge
  to edge. A choice shows nothing of its own when pressed: the pill arriving is the answer.
- A bar is as tall as its longest name needs, and every choice as tall as the tallest.
- A name that wraps is broken into lines of even length (`PickWords`).

## The switch

The knob stretches as it slides and lands round (docs/motion.md). Its colours change at Fast.

## A row's cog

Every row of Home has the same cog: one sheet (`RowSheet`), with the lines that change something for that row, in one order, built from the
card types' strip (`LookStrip`), `SwitchLine` and `ValueLine`. A card of your own has no sheet: its cog opens its page,
with the same strip and lines (`CardLookLines`). `RowSheetTest` checks which lines are there for every row and every card type, in large text too, and
`RowChoicesDrawnTest` draws each row with every choice its cog offers: one that changes nothing fails it.

- A new choice is a line for every row it does something for. Where a card type or what the row holds settles it, the line
  is left out (`rowLines`), and so is a card type that draws the row as another does (`cardTypes`).
- What only one row has goes in the last part, **This row** (`RowOwn`).
- A line's words fit one line at 130 % text.

## Adding a control

Every toggle, choice bar, checkbox and pick list is counted, file by file, in the lists in `ControlsPolicyTest`, and so
is every row given a control's role by hand. A new one fails the test until its list is brought up to date. That test
and this page have an owner (`.github/CODEOWNERS`), so a control is never added without a review. The pieces
themselves (`SiansaPill`, `PickBar`…) are changed like any other code: a change to how one looks or moves is reviewed
in its pull request, not through the owner file.

Before adding one, say in the pull request: what it is for, why none there already does that job, and which control
from the table it is.

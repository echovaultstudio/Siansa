# Glass: one look for Siansa

**Status: a proposal on the `experiment/glass` branch. Nothing here is in the app yet.**

Siansa's cards, pages and sheets were each designed on their own, so they look like separate designs. Glass gives
them one frame. These two pages are what gets built from, in this order:

1. [The rules](rules.md): what every card, button, bar, sheet and page looks like.
2. [Settings and states](states.md): every setting and situation that changes what a screen shows, so each piece is
   built for its worst case and no option is lost.

Both are agreed. What was decided is at the end of each page.

When the code lands, the rules move into [the design set](../design-set.md), which stays the one source the tests
check, and these pages go.

## How it gets built

1. The rules and the list (these pages).
2. The shared pieces, with the **Design lab** (Settings › Theme, behind a switch): a live preview and sliders for
   blur, glass strength, corner, edge and button size. Siansa Dev also has a gallery of every piece and card look in
   every state from the list. The numbers found there become Siansa's own look; the lab stays in the app for anyone
   who wants their own.
3. The app, a slice at a time, each its own pull request against that branch: now playing, Home, album and artist
   pages, Your Library and Search, Settings, then the TV app.
4. Screenshot scenes for every slice, so it can't drift afterwards.

The branch stays apart from `dev` until the whole look is ready, so releases aren't held up by it. Each push to it
builds a test app (the Siansa Dev workflow builds every `experiment/` branch), published as **Siansa Dev, experiment
glass**. It is Siansa Dev under another build: it installs over Siansa Dev and beside Siansa itself.

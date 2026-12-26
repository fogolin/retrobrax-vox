# Design

Living doc: how the app looks, where that comes from, and the rules a new
screen follows.

---

## Where it comes from

**Retrobrax Tabula**, the visual language of the Retrobrax apps, kept in the
website's repo (`fogolin/retrobrax-site`, shown at
[retrobrax.com/brandcenter](https://retrobrax.com/brandcenter)):

| What | Where in `retrobrax-site` |
| --- | --- |
| Rules, components, the section about Vox | `docs/design/tabula/HANDOFF.md` |
| Colours, sizes, type | `public/brand/tabula.tokens.json` |
| The reference screen | `src/assets/brand/vox-settings-headunit-night.png` |
| Icons | `public/brand/icons/app/vox.svg`, `public/brand/icons/ui/` |

**The tokens file wins on colours.** The family's palette was merged on
2026-12-21 (45 values became 25), and the tables in the handoff and in the brand
book, and the reference screen, still show the old ones.

## Rules

- **Roles, not values.** A look fills in the roles of
  `res/values/attrs.xml` (`voxSurface`, `voxTextMuted`…); screens use the roles
  and the styles of `res/values/styles.xml`, never a colour, a font or a text
  size of their own.
- **Always night**, day or not: the display needs a dark screen.
- **One action colour**, `colorAccent`: the primary button (one a screen), a
  switch that is on, the chosen chip, the Talk button.
- **State is never colour alone.** `Lamp` has a shape for each: circle, triangle,
  diamond, ring. The words are beside it.
- **The wave shows the microphone's own level**, and only while Vox listens to a
  command. Dots the rest of the time: the screen never looks as if Vox heard
  when it doesn't. With Android's animations off it stays still.
- **For the head unit**, 1024×600 dp: touch targets of 64 dp, 8 dp apart, no text
  under 15 sp. The status bar hides there (a swipe from the top brings it back).
  A narrow screen gets the same panels in one column (`layout/` against
  `layout-w840dp/`).
- **Texts at 4.5:1 or more, controls and lamps at 3:1**, in every look.
  `LooksTest` works it out from the resources, and checks that every look fills
  in every role.

## Looks

Chosen under Settings → Look, drawn at once, kept apart from *Save and restart*
(the service doesn't change). `Looks.all` lists the build's looks; with only one,
the section doesn't show.

| Look | Colours | Font | In |
| --- | --- | --- | --- |
| **Retrobrax** (the default) | Tabula's night tokens | Saira | Every build |
| **Toyota** | The SW4 Companion's ("Optitron"): black, Toyota red for what is lit, no stripes | Barlow | Debug builds |

### Toyota

For the owner's own car, as in Retrobrax Viso and the SW4 Companion. **It can't
go into a release** under that name, with Toyota's red as its mark, so its
theme, its font and its entry in the list live in `src/debug/`; `src/release/`
has an empty list. A release installed over it falls back to Retrobrax.

Values come from the Companion's `design/tokens.json` (dark). Two choices are
Vox's: controls' borders take a lighter neutral (`#5A6069`; the Companion's
`#2E3036` is 1.6:1 on black), and the display is lit in white, not red, because
red is also the colour of an error.

### Adding a look

1. A theme that fills in **every** role of `attrs.xml` (a role left out takes
   Retrobrax's, silently; `LooksTest` fails).
2. A `Look` in `Looks.all`, or in `src/debug`'s `BUILD_LOOKS`.
3. Its name in the strings, and its theme's name in `LooksTest`.

## Icon

Converted from the brand's master, strokes kept as strokes. The master's 1024
units are the 72 dp a launcher shows of the adaptive icon's 108, and the paper
and the seal run on to its edges. Under a round mask the orange stripe loses its
outer edge and all three still show (seen on the emulator, 2026-12-26). When the
brand sends a new master, convert it again; don't edit the drawables.

On the owner's unit the launcher theme draws its own icon for Vox (a microphone,
in `fogolin/android-auto`).

## Differences from the reference screen

- The rail has only the brand and the lit Settings icon: Vox has one screen. The
  reference's other two icons are features that don't exist.
- Settings sits at the rail's foot, as in SW4 Companion, not under the brand
  (owner, 2026-12-26).
- The state's line has the lamp and what Vox is doing ("Say "oi vox""), instead
  of "Active" and a second line.
- What is missing (a permission, a voice) shows only while it is missing,
  instead of a list with what is fine too.
- *Start* / *Stop*, the microphone's section and the look aren't in the
  reference; they follow its components.

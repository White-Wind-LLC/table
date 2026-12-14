# README demo image — design

## Intent

The README image was a dull dark screenshot of filter chips over plain text cells. The new image should
sell the table at a glance: rich cells, filtering, sorting, pinning, selection, collapsible row blocks
and a footer, in a polished frame, in both GitHub themes.

## Goals

- One hero frame, rendered from real library UI, in a light and a dark variant.
- README picks the variant by the reader's theme (`<picture>` + `prefers-color-scheme`); the docs site
  picks it by its palette toggle (`#only-light` / `#only-dark`).
- Rendering is headless and reproducible with one documented command; no manual screenshots.

## Non-goals

- No change to the library API or to the interactive sample app.
- No GIF, no per-feature tiles.

## Constraints

- Neutral, invented data (a product catalogue). The repository is public.
- Verification through `qualityCheck` and targeted compile/test tasks, not a full `./gradlew build`.

## Approaches

| Option | Trade-off |
|--------|-----------|
| **A. Hero, light + dark via `<picture>`** (picked) | Native look in both themes; two PNGs to keep in sync, both produced by the same test. |
| B. One image split diagonally light/dark | Works without `<picture>`, but each theme is only half visible. |
| C. Hero + three captioned feature tiles | Most information, but a very tall image with small text. |

Chosen by the user from draft renders of all three.

## Design

- `table-sample/src/jvmTest/.../docs/ReadmeShowcase.kt`: fixtures (ten products in four categories)
  and a `ReadmeShowcase(dark)` composable: a gradient backdrop, a window card with traffic-light dots,
  and a `Table` showing
  - a status chip with a colour and an icon per status, a stock bar, a rating, a 7-day sparkline,
    an avatar with initials and SKU;
  - active filter chips (rating ≥ 4.4, price 20–400) and a descending sort on revenue;
  - pinned columns on both sides (checkbox + product at the start, revenue at the end);
  - checkbox selection with a tri-state header;
  - row blocks per category with a summary header, one block collapsed;
  - a footer with the product count, selection count and revenue total.
- `ReadmeScreenshotsTest`: renders the showcase at 1280×720 dp, density 2, light and dark, with
  `runSkikoComposeUiTest`. Without an export directory it renders into a temp directory and checks the
  two frames differ (a smoke test that keeps the showcase compiling and rendering). With
  `-PreadmeScreenshotsDir=<absolute path>` it writes `readme-demo-light.png` and `readme-demo-dark.png`
  there; the Gradle property is forwarded to the test JVM by `table-sample/build.gradle.kts`.
- The old `docs/content/images/datatable-example.png` is removed; README and `docs/content/index.md`
  point to the new pair.

## Left to the builder

Exact column widths, colours of the chips in each theme, and the backdrop gradient.

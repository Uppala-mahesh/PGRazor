# PGRazor interface prototypes

For a source checkout, run `python prototypes/pgrazor/prepare_art.py` once to fetch the game artwork. The downloadable ZIP already contains it. Open `index.html` directly in a browser. All fonts, scripts and GPX-derived data are bundled for offline use. Choose Field guide, Night watch or Trail journal to compare the main panel and icons-only quick menu.

Close the main panel and tap R to open quick access. Drag R to reposition it. Hold an icon for its name. Display & Shortcuts changes order, text size and theme. The browser stores settings locally. Reset demo restores defaults.

Hunting, Routes and rally sessions simulate progress, pause, resume, errors and completion. Daily Cells simulates three cells. Loop defaults to five runs and accepts 1–20. Party Play uses two sample parties and validates nine-digit codes. Gym defenders use sample timers and estimated coins. Gameplay actions are demonstrations.

The five supplied GPX files are normalized in data.js. Hawlucha uses eight route points. Poké Lid is retained as a named collection of 476 stops within All Japan's 516. Lake St. Clair retains its 122-point walking path. Rally rewards and availability are unverified.

Roboto, Inter and DM Sans come from Google Fonts under the SIL Open Font License. Their licenses are included in fonts/. The map is a procedural illustration. The rally previews plot the supplied coordinates.

For a local HTTP preview, run `python -m http.server 3000 --directory prototypes/pgrazor` from the repository root.

Run `node prototypes/pgrazor/verify.cjs` with the local server running to verify the flows and capture screenshots in a temporary directory. It uses the website’s installed Playwright and Chromium at `/usr/bin/chromium`, overridable with `CHROMIUM_PATH`.

The rail, grid and dock share the same PNGs and ordering. The field map previews the supplied Lake St. Clair walking track against an illustrated shoreline. Offline demo markers open their associated panels. The source bundle includes the artwork and [asset provenance](art/SOURCES.md).

Design references were the W3C guidance on [target size](https://www.w3.org/WAI/WCAG22/Understanding/target-size-minimum.html) and [text contrast](https://www.w3.org/WAI/WCAG22/Understanding/contrast-minimum.html). Map shortcuts have 48-pixel hit areas. White game glyphs use dark backing for visibility on the light menu.

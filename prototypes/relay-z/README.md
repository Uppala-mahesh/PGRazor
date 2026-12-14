# PGRazor · Relay × Z

Open Relay-Z.html in a browser. This is a private interactive design study built from the user-provided PGRazor-prototype.html and the previous Relay concept. Desktop widths of 1024px and above show three independent examples with scene selectors. Phones open the main screen. Fusion.html is the standalone one-screen version, also useful when a viewer disallows embedded frames. Both are self-contained with synthetic data.

- The icon beside the Play / Automation / App tabs switches between Z-style rows and Relay tiles. Select the top avatar to switch example profiles. Display settings also control text size and theme.
- Use Menu to open the 20 actions. Hold for a name. Along its bottom, the sliders edit visibility and order, the book switches labels, the layers switch between grid and side dock, and the X closes. Settings cannot be hidden. The rail scrolls on short phones.
- Close the main screen to drag overlays by their title bars. The chevron folds and the X dismisses. Use the R launcher then Settings to go back. Timers and encounters are simulated. The tour can be stopped independently.
- In Hunt, pick Dust ≤ 1 km, then require a confirmed background. Only Audino should remain. CP, IV and distance limits reject negative, inverted and fractional inputs. The real Android provider capabilities are unchanged.

## Build a local copy

This study has no APK integration. The original design input is private. Put the unmodified PGRazor-prototype.html next to make.py as Z.html and run `python make.py` from this directory. Both output pages work offline. Keep the input and generated files local.

For browser checks, start `python -m http.server 8431 --bind 127.0.0.1` here. Run `python verify.py` and `python gallery_test.py` in another terminal with Python Playwright and Chromium available. Tests exercise sample data only. See prior/studio/art for artwork attribution.

# Nearby overlay scrolling

Swipe inside the Nearby panel to scroll through the filtered items. Drag
the gear to move the panel, tap it to open Nearby settings, and drag the
bottom-right grip to resize. The overlay displays at most 40 existing
filtered items. It does not change sources, filters, or item actions.

## Device smoke check

1. Use a narrow overlay with more items than fit. Swipe the middle in both
   directions. Contents should scroll, the panel should stay put, and no
   item action should fire. Repeat in a wide overlay, and at minimum size.
2. Tap the gear. Nearby settings should open without a position change.
   Drag the gear instead. The panel should move without opening settings.
3. Resize from the bottom right. The grip must not move the panel or scroll
   the list. Repeat after rotating; check the panel still fits the screen.
4. With an empty or short list, confirm the original empty message or
   items remain readable, and scrolling does not move the panel.

The JVM fixture checks the production drag listener with view doubles. It
does not exercise the real Android ScrollView or device touch dispatch.

```sh
python -B -m unittest discover -s pgrazor/test -p test_overlay_drag_handle_java.py
```

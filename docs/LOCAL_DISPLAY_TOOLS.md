# Local display tools

These tools change presentation only. They do not change sign-in, gameplay,
feed requests, or feed refresh behavior.

| Tool | Where to find it | Default and fallback |
| --- | --- | --- |
| Search accounts | Open **Accounts**. **Search accounts** appears when more than five profiles are listed. | With five or fewer profiles, the original list is shown without a search field. The match count updates as you type; **Clear search** restores the original list order without a reload. |
| Card format preview | Open **Settings → Pokémon & Transfer → IV display → Card format preview**. | Customization is off until enabled and saved. The preview uses fictional sample data and falls back to Standard when disabled or the saved format is unknown. It never changes the in-game IV display. |
| Two-pane preview | In the **PoGoCoordinates** feed, enable **Two-pane preview**, then choose **Compare loaded results**. | Off by default. The original feed remains available. A window narrower than 600 dp or no loaded rows uses the original single list. |

On settings import, the selected file is read and validated once. The review
shows counts and affected sections, not saved values or account identifiers.
Cancel leaves controls unchanged; confirmation applies the reviewed copy only.

Account search matches a folded, whitespace-normalized substring of the
saved display label. The active profile keeps its **(current)** marker in
matching results. If it is filtered out, a separate **Current account**
line remains visible. **Add account** and **Reset sign-in choices** retain
their existing availability, and **Switch** uses the existing confirmation.

The feed preview freezes just the display names already visible when it
opens. It shows the same entries twice: in current order and in alphabetical
order. Neither list has row actions. Open it again to compare a newly loaded
set; opening the comparison does not request more data.

## Offline checks

From the repository root with a JDK available:

```sh
python -B -m unittest discover -s pgrazor/test -p test_accounts_dialog_java.py
python -B -m unittest discover -s pgrazor/test -p test_iv_card_preview_java.py
python -B -m unittest discover -s pgrazor/test -p test_feed_panes_java.py
```

The account harness checks the dialog with local Android test doubles. The
preview and feed tests cover the formatter and immutable projection, not
device rendering. A Java compile against SDK 36 is not an APK or device test.

# Local presentation and compatibility

New UI lives inside existing sections. The Accounts dialog owns name matching;
IV display owns the fictional card preview; PoGoCoordinates owns comparison of
its already-loaded list; Display & Performance owns Notification preview.
The Settings search can find the account, backup review, card and notification
entry points. No extra quick-menu entry bypasses visibility preferences.

**Notification preview** uses two fixed examples. “Feed hint” is unverified;
“Recorded result” is explicitly an example. Neither includes account or
location details. It does not subscribe to notifications, send data, or claim
to inspect a live event. There is no setting to turn on.

A missing or unverified runtime capability is documented as unavailable, not
as a disabled setting that could imply support. The shipped baseline and
screenshots do not identify another compatible build or offset. No live
feature settings, runtime shell, delivery endpoint, or game action is added.

| Candidate | Safe treatment in this patch |
| --- | --- |
| F04, F15 | Shared notification preview illustrates recorded-result versus unverified-hint wording, not a hunt, scan, or encounter implementation. |
| F10, F22 | Reuse the existing task groups, visibility controls, and scale. Search descriptions are added for new local tools only. |
| F11, F28, F29 | No new status fields or controls. This patch does not establish an additional live-data source. |
| F21 | Read-only loaded feed comparison is the shared local view; no radar or additional live scan. |
| F25, F32 | One local preview for alert wording. No webhook, location transmission or spawn detection. |
| F27, F30, F31, F34 | No new game-list projection was verified as independent of the requested live actions. No placeholder rows or toggles. |

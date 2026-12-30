# Goal save acknowledgements

Save and Delete now write through one background worker and wait for the persistence result. The dialog keeps the goal form open and reports failure when storage rejects a write. UI callbacks check the active profile and dialog lifetime. A failed write attempts to restore the previous preference value, including an absent key.

A failed read is displayed as unavailable and blocks Save/Delete, so it cannot be mistaken for an empty goal list.

The JVM fixture exercises successful writes, a failed commit that changed the in-memory preference, a thrown storage exception, restoring an absent key, and retry. Existing collection and medal tests cover the unchanged goal evaluation. This fix does not port the old integration base to current upstream.

Device behavior and failing real device storage remain unverified. If both the initial write and rollback fail on disk, persistence cannot be guaranteed and the UI reports failure.

Verified in this session with Android javac, the focused storage fixture, the four collection/medal tests and python -B tools/check.py (237 Python tests, 4 skipped).

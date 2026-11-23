> Describes pgrazor-src (frame 23). Clean upstream base is pgrazor-main (frame 23, 145 files).

# Feature inventory — other feature folder vs base-stock

Source folder: `D:\Parker\Sandbox\PGRazor-main\PGRazor-main` (divergent 0.3.2-era branch, frame 20).
Base: clean upstream 0.1.8 (frame 22/23, 145 Java files).

| Feature | Files | Tier | Collides with |
|---|---|---|---|
| Generated feature registry | `FeatureRegistry.java` | java-only | `FeatureStatus`, `SettingsPanel` |
| Live feature-status board | `FeatureStatus.java` | java-only | `FeatureSignals`, `DiagnosticsActivity` |
| Runtime-event→feature-signal translation | `FeatureSignals.java` | java-only | `Control.java` event hooks, `NativeRuntimeTransport` event kinds |
| In-game diagnostics screen | `DiagnosticsActivity.java`, `pgrazor/AndroidManifest.xml` | java-only | registry/status, `QuickMenu`, Manifest |
| Tabbed quick-menu shell | `QuickMenu.java`, `MenuIcon.java` | java-only | `PreviewActivity`, `Pad`, `SettingsPanel`, `MenuIcon` glyph IDs |
| Quick-menu preview shortcut | `QuickMenuPreviewActivity.java`, `PreviewActivity.java`, Manifest | java-only | `QuickMenu`, `PreviewActivity`, Manifest |

## Contract notes

- The other folder is an older, divergent branch: it removes `shinyScanConfig`, `setShinyTarget`, `routeGiftConfig`, encounter/route-gift settings; downgrades smart-catch transport 7→6; sets `FRAME_VERSION` 22→20 and `ACTION_COUNT` 60→59.
- Do not merge its `Control.java`, `SettingsBackupRules.java`, or `NativeRuntimeTransport.java`; base-stock already supersedes those.
- G2 `CoordinateInput`: base already supports space-separated input and `find()`; the other folder removes both.
- G3 removed settings: base already retains all keys and transport slots 23/24 at frame 22/23.

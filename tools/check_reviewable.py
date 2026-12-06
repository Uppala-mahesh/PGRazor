"""Run only the offline fixtures for the reviewable UI, privacy, and release work."""
from dataclasses import dataclass
from pathlib import Path
import sys
import unittest

ROOT = Path(__file__).resolve().parents[1]


@dataclass(frozen=True)
class Check:
    label: str
    file: str
    minimum: int


CHECKS = (
    Check('UI / settings search and notification preview', 'pgrazor/test/test_settings_search_java.py', 1),
    Check('UI / saved-account search', 'pgrazor/test/test_accounts_dialog_java.py', 1),
    Check('UI / manual Defender Bonus ledger', 'pgrazor/test/test_defender_coin_ledger_java.py', 1),
    Check('UI / local feed panes', 'pgrazor/test/test_feed_panes_java.py', 1),
    Check('UI / IV card preview', 'pgrazor/test/test_iv_card_preview_java.py', 1),
    Check('UI / Control integration', 'pgrazor/test/test_control_java.py', 1),
    Check('Settings / pre-import review', 'pgrazor/test/test_settings_backup_preview_java.py', 1),
    Check('Settings / write and recovery', 'pgrazor/test/test_settings_writer_java.py', 1),
    Check('Privacy / exported diagnostic bundle', 'pgrazor/test/test_log_export_java.py', 1),
    Check('Privacy / diagnostic projections', 'pgrazor/test/test_diagnostic_privacy_java.py', 2),
    Check('Release / bundle integrity', 'pgrazor/test/test_release_bundle.py', 7),
    Check('Release / consumer verification', 'pgrazor/test/test_release_consumer.py', 15),
    Check('Release / device claim validation', 'pgrazor/test/test_release_device_smoke.py', 7),
    Check('Review gate / strict outcomes', 'tools/test_check_reviewable.py', 5),
)


def run_check(root, check, stream):
    path = root / check.file
    print(f'\n[{check.label}] {check.file}', file=stream, flush=True)
    if not path.is_file():
        print('FAIL: required test file is missing', file=stream)
        return False

    initial_path = sys.path[:]
    try:
        loader = unittest.TestLoader()
        suite = loader.discover(str(path.parent), pattern=path.name)
        result = unittest.TextTestRunner(stream=stream, verbosity=1).run(suite)
    except (ImportError, OSError) as exc:
        print(f'FAIL: test discovery failed: {exc}', file=stream)
        return False
    finally:
        sys.path[:] = initial_path

    reasons = []
    if loader.errors:
        reasons.append('discovery errors')
    if not result.wasSuccessful():
        reasons.append('unsuccessful tests')
    if result.testsRun < check.minimum:
        reasons.append(f'ran {result.testsRun}, expected at least {check.minimum}')
    if result.skipped or result.expectedFailures:
        reasons.append(f'{len(result.skipped)} skipped / {len(result.expectedFailures)} expected failures')
    print('FAIL: ' + '; '.join(reasons) if reasons else f'PASS: {result.testsRun} checks', file=stream)
    return not reasons


def main(*, root=ROOT, checks=CHECKS, stream=None):
    if stream is None:
        stream = sys.stdout
    outcomes = [run_check(root, check, stream) for check in checks]
    print(f'\nOffline review gate: {sum(outcomes)}/{len(outcomes)} suites passed.', file=stream)
    return 0 if outcomes and all(outcomes) else 1


if __name__ == '__main__':
    if len(sys.argv) != 1:
        sys.exit('Usage: python -B tools/check_reviewable.py')
    sys.exit(main())

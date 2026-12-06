"""Validate device-smoke evidence shape and bind it to release bytes and source."""
import re

from release_validation_json import load_object


APK_CHECKS = frozenset({'install', 'cold_start', 'clean_exit'})
ZIP_CHECKS = frozenset({'install', 'boot', 'clean_disable'})


def verify_claims(folder, report_file, expected_source_commit, actual, claims):
    """claims contains (receipt, names) for each bundle flavor."""
    required = {}
    for receipt, names in claims:
        tested = receipt.get('device_tested', False)
        if type(tested) is not bool:
            raise ValueError('device_tested must be a JSON boolean')
        if tested:
            required.update(dict.fromkeys(names, receipt.get('source_commit')))
    if not required:
        if report_file is not None:
            raise ValueError('No device_tested:true claim matches the supplied device smoke report')
        return
    if report_file is None or expected_source_commit is None:
        raise ValueError('device_tested:true requires --device-smoke-report and --expected-source-commit')
    if not re.fullmatch(r'[a-f0-9]{40}', expected_source_commit):
        raise ValueError('--expected-source-commit must be a full lowercase Git SHA')
    if any(commit != expected_source_commit for commit in required.values()):
        raise ValueError('device_tested receipt source commit does not match expected source')

    report_file = report_file.resolve()
    if report_file.is_relative_to(folder.resolve()):
        raise ValueError('device smoke report must be supplied separately from the release downloads')
    report = load_object(report_file)
    if (set(report) != {'schema_version', 'source_commit', 'artifacts'}
            or type(report['schema_version']) is not int or report['schema_version'] != 1):
        raise ValueError('Expected a schema_version 1 device smoke report')
    if report['source_commit'] != expected_source_commit:
        raise ValueError('Device smoke report source commit does not match expected source')
    records = report['artifacts']
    if not isinstance(records, dict) or set(records) != set(required):
        raise ValueError('Device smoke report must cover exactly the artifacts claiming device testing')
    for name, record in records.items():
        if not isinstance(record, dict) or set(record) != {'sha256', 'checks'}:
            raise ValueError(f'{name}: invalid device smoke report record')
        if record['sha256'] != actual[name]:
            raise ValueError(f'{name}: device smoke artifact SHA-256 mismatch')
        expected = APK_CHECKS if name.endswith('.apk') else ZIP_CHECKS
        checks = record['checks']
        if not isinstance(checks, dict) or set(checks) != expected or any(status != 'pass' for status in checks.values()):
            raise ValueError(f'{name}: required device smoke checks did not all pass')

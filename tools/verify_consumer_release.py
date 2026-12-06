"""Verify published Android artifacts without trusting release receipts."""
import argparse
import hashlib
from pathlib import Path
import re
import stat
import subprocess
import sys
import zipfile

from release_validation_json import load_object


ARTIFACTS = ('PGRazor.apk', 'PGRazor-Root.apk', 'PGRazor-Root-module.zip')
REPO = 'jpitty03/PGRazor'
WORKFLOW = f'{REPO}/.github/workflows/release.yml'
MAX_ENTRIES = 50_000
MAX_EXPANDED_BYTES = 4 * 1024**3
APK_SIGNER = re.compile(r'^Signer #\d+ certificate SHA-256 digest: ([a-fA-F0-9]{64})\s*$', re.M)


def inspect_zip(path, required):
    """Validate structure and contents without extracting untrusted files."""
    with zipfile.ZipFile(path) as archive:
        entries = archive.infolist()
        if len(entries) > MAX_ENTRIES or sum(e.file_size for e in entries) > MAX_EXPANDED_BYTES:
            raise ValueError(f'{path.name}: archive exceeds inspection limits')
        names = set()
        for entry in entries:
            name = entry.orig_filename
            normalized = name.rstrip('/')
            if ('\\' in name or '\x00' in name or ':' in name
                    or any(part in ('', '.', '..') for part in normalized.split('/'))):
                raise ValueError(f'{path.name}: unsafe archive member {name!r}')
            canonical = normalized.casefold()
            if canonical in names:
                raise ValueError(f'{path.name}: duplicate archive member {name!r}')
            names.add(canonical)
            mode = stat.S_IFMT(entry.external_attr >> 16)
            if mode not in (0, stat.S_IFDIR, stat.S_IFREG) or entry.flag_bits & 1:
                raise ValueError(f'{path.name}: unsafe archive member type {name!r}')
        if required not in archive.namelist() or archive.getinfo(required).is_dir():
            raise ValueError(f'{path.name}: missing {required}')
        try:
            bad = archive.testzip()
        except zipfile.BadZipFile as exc:
            raise ValueError(f'{path.name}: invalid ZIP data: {exc}') from exc
        if bad is not None:
            raise ValueError(f'{path.name}: CRC mismatch in {bad!r}')


def checked_run(command, artifact):
    try:
        return subprocess.run(command, check=True, text=True, capture_output=True, timeout=180)
    except subprocess.CalledProcessError as exc:
        detail = (exc.stderr or exc.stdout or '').strip()
        raise ValueError(f'{artifact.name}: {command[0]} rejected the artifact: {detail}') from exc


def verify_apk_signature(artifact, fingerprint):
    result = checked_run(['apksigner', 'verify', '--print-certs', str(artifact)], artifact)
    observed = [match.lower() for match in APK_SIGNER.findall(result.stdout)]
    if observed != [fingerprint.lower()]:
        raise ValueError(f'{artifact.name}: signer fingerprint does not match the trusted pin')


def verify_provenance(artifact, commit, source_ref):
    checked_run([
        'gh', 'attestation', 'verify', str(artifact),
        '--repo', REPO, '--signer-workflow', WORKFLOW,
        '--source-digest', commit, '--source-ref', source_ref,
        '--predicate-type', 'https://slsa.dev/provenance/v1',
        '--deny-self-hosted-runners',
    ], artifact)


def verify(folder, apk_pin, installer_pin, commit, source_ref):
    game, installer, module = [folder.resolve() / name for name in ARTIFACTS]
    for path in (game, installer, module):
        if path.is_symlink() or not path.is_file():
            raise ValueError(f'{path.name}: expected a regular local release file')
        if path.stat().st_size > MAX_EXPANDED_BYTES:
            raise ValueError(f'{path.name}: file exceeds inspection limits')
    inspect_zip(game, 'AndroidManifest.xml')
    inspect_zip(installer, 'AndroidManifest.xml')
    inspect_zip(module, 'module.prop')

    with zipfile.ZipFile(installer) as archive:
        nested = [name for name in archive.namelist() if name.startswith('assets/') and name.endswith('.zip')]
        if len(nested) != 1:
            raise ValueError(f'{installer.name}: expected exactly one embedded module')
        with archive.open(nested[0]) as embedded, module.open('rb') as published:
            if hashlib.file_digest(embedded, 'sha256').digest() != hashlib.file_digest(published, 'sha256').digest():
                raise ValueError(f'{installer.name}: embedded module differs from the published ZIP')

    verify_apk_signature(game, apk_pin)
    verify_apk_signature(installer, installer_pin)
    for artifact in (game, installer, module):
        verify_provenance(artifact, commit, source_ref)


def hex_argument(size):
    def parse(value):
        if not re.fullmatch(rf'[a-fA-F0-9]{{{size}}}', value):
            raise argparse.ArgumentTypeError(f'expected {size} hexadecimal characters')
        return value.lower()
    return parse


PIN_FIELDS = ('apk_cert_sha256', 'installer_cert_sha256', 'source_commit', 'source_ref')


def read_pin(pin, artifact_folder):
    pin = pin.resolve()
    if pin.is_relative_to(artifact_folder.resolve()):
        raise ValueError('--pin must be kept outside the artifact download folder')
    manifest = load_object(pin)
    if set(manifest) != {'schema_version', *PIN_FIELDS} or type(manifest['schema_version']) is not int or manifest['schema_version'] != 1:
        raise ValueError('--pin must be a schema_version 1 manifest with exactly the four trust fields')
    if not all(isinstance(manifest[key], str) for key in PIN_FIELDS):
        raise ValueError('--pin trust fields must be strings')
    try:
        return (hex_argument(64)(manifest['apk_cert_sha256']),
                hex_argument(64)(manifest['installer_cert_sha256']),
                hex_argument(40)(manifest['source_commit']), manifest['source_ref'])
    except argparse.ArgumentTypeError as exc:
        raise ValueError(f'--pin: {exc}') from exc


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('folder', type=Path)
    parser.add_argument('--pin', type=Path, help='local independently authenticated JSON')
    parser.add_argument('--apk-cert-sha256', type=hex_argument(64))
    parser.add_argument('--installer-cert-sha256', type=hex_argument(64))
    parser.add_argument('--source-commit', type=hex_argument(40))
    parser.add_argument('--source-ref')
    args = parser.parse_args(argv)
    explicit = tuple(getattr(args, key) for key in PIN_FIELDS)
    if args.pin and any(value is not None for value in explicit):
        parser.error('--pin cannot be mixed with explicit trust fields')
    if args.pin is None and not all(explicit):
        parser.error('supply --pin or all four explicit trust fields')
    try:
        pins = read_pin(args.pin, args.folder) if args.pin else explicit
        if not re.fullmatch(r'refs/(heads|tags)/[^\s]+', pins[3]):
            raise ValueError('source_ref must be a fully qualified branch or tag ref')
        verify(args.folder, *pins)
    except (ValueError, OSError, RuntimeError, zipfile.BadZipFile, subprocess.SubprocessError) as exc:
        print(f'Verification failed: {exc}', file=sys.stderr)
        return 1
    print('All three artifacts passed structural, signature (APKs), and provenance checks.')
    return 0


if __name__ == '__main__':
    sys.exit(main())

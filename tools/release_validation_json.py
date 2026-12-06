"""Read small, unambiguous local verification manifests."""
import json
from pathlib import Path


def load_object(path):
    path = Path(path)
    if not path.is_file():
        raise ValueError(f'{path.name}: expected a regular local JSON file')
    with path.open('rb') as stream:
        data = stream.read(65_537)
    if len(data) > 65_536:
        raise ValueError(f'{path.name}: verification JSON exceeds 64 KiB')

    def distinct(entries):
        result = {}
        for key, value in entries:
            if key in result:
                raise ValueError(f'{path.name}: duplicate JSON key {key!r}')
            result[key] = value
        return result

    result = json.loads(data.decode('utf-8'), object_pairs_hook=distinct)
    if not isinstance(result, dict):
        raise ValueError(f'{path.name}: expected a JSON object')
    return result

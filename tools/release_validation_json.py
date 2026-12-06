"""Read small, unambiguous local verification manifests."""
import json
from pathlib import Path


MAX_NESTING = 32


def check_nesting(text, name):
    """Bound JSON container depth before recursing, ignoring quoted text."""
    depth = 0
    quoted = escaped = False
    for char in text:
        if quoted:
            if escaped:
                escaped = False
            elif char == '\\':
                escaped = True
            elif char == '"':
                quoted = False
        elif char == '"':
            quoted = True
        elif char in '{[':
            depth += 1
            if depth > MAX_NESTING:
                raise ValueError(f'{name}: verification JSON nesting is too deep (limit {MAX_NESTING})')
        elif char in '}]':
            depth -= 1
    # The JSON parser below is still responsible for matching containers and syntax.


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

    text = data.decode('utf-8')
    check_nesting(text, path.name)
    result = json.loads(text, object_pairs_hook=distinct)
    if not isinstance(result, dict):
        raise ValueError(f'{path.name}: expected a JSON object')
    return result

from pathlib import Path
import re, sys

root = Path(r'pgrazor/research/stubs/src/main/kotlin/dev/pgrazor/spoof')
state = (root / 'SpooferState.kt').read_text(encoding='utf-8')

m = re.search(r'data class SpooferState\((.*?)\n\)', state, re.S)
assert m, 'SpooferState not found'
fields = set(re.findall(r'val (\w+):', m.group(1)))
required = {'active','mode','providerName','position','speedKmh','bearing','altitudeM','accuracyM',
            'cooldownUntilMs','cooldownHistory','joystick','route','scan','automation','feeds',
            'integrity','overlay','settings'}
missing = required - fields
extra = fields - required
assert not missing, f'missing fields: {sorted(missing)}'
assert not extra, f'extra fields: {sorted(extra)}'

decls = set()
for p in root.rglob('*.kt'):
    text = p.read_text(encoding='utf-8')
    text = re.sub(r'//.*', '', text)
    assert text.count('{') == text.count('}'), f'unbalanced braces: {p}'
    assert 'package dev.pgrazor.spoof' in text, f'bad package: {p}'
    decls |= set(re.findall(r'(?:data class|class|interface|object|enum class)\s+(\w+)', text))

required_types = {'GeoPoint','SpooferState','LocationEngine','SpoofFix','RealFix','DeliveryChannel',
                  'ReflectiveDeliveryChannel','CooldownGate','GateResult','JoystickController','Vector2',
                  'JoystickTouch','RoutePlayer','Route','Persistence','SpoofController','ScanLoop','Encounter',
                  'CatchAutomation','CatchDecision','IntegrityGuard','IntegrityBanner','NativeBridge',
                  'ZygiskModule','AppSpecializeArgs','OverlayService','CooldownEntry','JoystickState',
                  'RouteState','ScanFilters','ScanResult','ScanState','AutomationState','FeedItem','FeedState',
                  'IntegrityState','OverlayState','SettingsState'}
missing_types = required_types - decls
assert not missing_types, f'missing types: {sorted(missing_types)}'

screens = (root / 'ui' / 'Screens.kt').read_text(encoding='utf-8')
composables = re.findall(r'fun (\w+Screen)\(state: SpooferState\)', screens)
assert len(composables) == 10, f'expected 10 screens, got {len(composables)}'
assert screens.count('@Preview') == 10, 'expected 10 previews'

tests = list(Path(r'pgrazor/research/stubs/src/test/kotlin/dev/pgrazor/spoof').glob('*Test.kt'))
assert len(tests) == 10, f'expected 10 tests, got {len(tests)}'

for p in Path(r'pgrazor/research/stubs').rglob('*'):
    if p.is_file() and p.suffix in {'.kt', '.cpp', '.md'}:
        assert 'hush-GPS' not in p.read_text(encoding='utf-8'), f'legacy provider name in {p}'

print('OK fields=18 types=%d screens=10 tests=10' % len(decls))

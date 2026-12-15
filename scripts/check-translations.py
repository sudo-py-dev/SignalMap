"""Require translated resource keys and formatter slots to match the default locale."""
from collections import Counter
from pathlib import Path
import re
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1] / 'app/src/main/res'
SLOT = re.compile(r'%\d+\$[.\d]*[dsf]')

def resources(path):
    items = list(ET.parse(path).getroot())
    result = {(item.tag, item.attrib['name']): item for item in items}
    if len(items) != len(result):
        raise SystemExit(f'{path}: duplicate keys')
    return result

def slots(element):
    if element.tag == 'plurals':
        return {child.attrib['quantity']: Counter(SLOT.findall(child.text or '')) for child in element}
    return Counter(SLOT.findall(element.text or ''))

default = {key: item for key, item in resources(ROOT / 'values/strings.xml').items()
           if item.attrib.get('translatable') != 'false'}
for path in ROOT.glob('values-*/strings.xml'):
    translated = resources(path)
    if translated.keys() != default.keys():
        raise SystemExit(f'{path}: missing {default.keys() - translated.keys()}, extra {translated.keys() - default.keys()}')
    for key, item in translated.items():
        actual, expected = slots(item), slots(default[key])
        if item.tag == 'plurals' and path.parent.name == 'values-iw':
            if actual.pop('two', None) != Counter():
                raise SystemExit(f'{path}: expected a spelled-out Hebrew dual for {key}')
        if item.tag == 'plurals' and path.parent.name == 'values-ar':
            for quantity, template in (('zero', 'one'), ('two', 'one'), ('few', 'other'), ('many', 'other')):
                if actual.pop(quantity, None) != expected[template]:
                    raise SystemExit(f'{path}: formatting slots differ for {key} ({quantity})')
        if actual != expected:
            raise SystemExit(f'{path}: formatting slots differ for {key}')
    print(f'{path.parent.name}: {len(translated)} localized resources match')

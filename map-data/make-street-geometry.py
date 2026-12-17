"""Build the offline export road index from the same OSM extract as names.bin."""
import gzip
import struct
import sys
import unicodedata
from array import array

import osmium
from shapely.geometry import LineString


# Include paths and unnamed roads as competing evidence at crossings. Do not use them as names.
ROADS = {
    'motorway', 'trunk', 'primary', 'secondary', 'tertiary', 'motorway_link',
    'trunk_link', 'primary_link', 'secondary_link', 'tertiary_link', 'residential',
    'living_street', 'pedestrian', 'unclassified', 'service', 'track', 'path',
    'footway', 'cycleway', 'road', 'steps', 'corridor', 'bridleway',
}


class Extract(osmium.SimpleHandler):
    def __init__(self):
        super().__init__()
        self.parents = {}
        self.named_nodes = {}
        self.names = {}
        self.ways = []

    def root(self, key):
        while key != self.parents[key]:
            self.parents[key] = key = self.parents[self.parents[key]]
        return key

    def way(self, way):
        if way.tags.get('highway') not in ROADS or len(way.nodes) < 2:
            return
        if any(not node.location.valid() for node in way.nodes):
            return
        # No installed SignalMap pack extends outside this union envelope.
        if not any(29.39 <= node.location.lat <= 33.35 and 34.09 <= node.location.lon <= 35.97 for node in way.nodes):
            return
        names = tuple(' '.join(way.tags.get(tag, '').split()) for tag in ('name', 'name:en', 'name:he', 'name:ar'))
        if names[0]:
            self.parents[way.id] = way.id
            self.names[way.id] = names
            identity = unicodedata.normalize('NFC', names[0]).casefold()
            for node in way.nodes:
                previous = self.named_nodes.setdefault((identity, node.ref), way.id)
                first, second = self.root(previous), self.root(way.id)
                if first != second:
                    self.parents[max(first, second)] = min(first, second)
        line = LineString([(node.location.lat, node.location.lon) for node in way.nodes]).simplify(0.000008)
        points = array('i', (round(component * 1_000_000) for pair in line.coords for component in pair))
        self.ways.append((way.id, points))

    def write(self, output):
        # Connected same-name ways share one identity, but same-name streets elsewhere do not.
        street_names = {}
        for way_id, names in self.names.items():
            root = self.root(way_id)
            current = street_names.get(root, ())
            street_names[root] = tuple(a or b for a, b in zip(current, names)) if current else names
        output.write(b'SRG2')
        output.write(struct.pack('>I', len(street_names)))
        for key, names in sorted(street_names.items()):
            output.write(struct.pack('>Q', key))
            for name in names:
                data = name.encode('utf-8')
                output.write(struct.pack('>H', len(data)))
                output.write(data)
        output.write(struct.pack('>I', len(self.ways)))
        for way_id, points in self.ways:
            key = self.root(way_id) if way_id in self.parents else -way_id
            output.write(struct.pack('>qI', key, len(points) // 2))
            payload = bytearray()
            previous = [0, 0]
            for index, point in enumerate(points):
                axis = index % 2
                delta = point - previous[axis]
                previous[axis] = point
                value = 2 * delta if delta >= 0 else -2 * delta - 1
                while value >= 128:
                    payload.append((value & 127) | 128)
                    value >>= 7
                payload.append(value)
            output.write(payload)



if __name__ == '__main__':
    extract = Extract()
    extract.apply_file(sys.argv[1], locations=True, idx='flex_mem')
    with open(sys.argv[2], 'wb') as target, gzip.GzipFile(filename='', mode='wb', fileobj=target, mtime=0) as output:
        extract.write(output)

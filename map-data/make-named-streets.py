"""Build the lines of named streets, or with --numbers of roads that only have a number, from the same OSM extract as names.bin."""
import gzip
import sys
import unicodedata

import osmium
from shapely.geometry import LineString


# About 3 m. Weak areas look 150 m around, so finer lines only make the app larger.
TOLERANCE = 0.00003
GRID = 100_000
ROADS = {
    'motorway', 'trunk', 'primary', 'secondary', 'tertiary', 'motorway_link',
    'trunk_link', 'primary_link', 'secondary_link', 'tertiary_link', 'residential',
    'living_street', 'pedestrian', 'unclassified', 'service', 'track', 'path',
    'footway', 'cycleway', 'road', 'steps', 'corridor', 'bridleway',
}

# The same roads as route-refs.bin.
NUMBERED = {'motorway', 'trunk', 'primary', 'secondary', 'tertiary'}


class Extract(osmium.SimpleHandler):
    def __init__(self, numbers):
        super().__init__()
        self.numbers = numbers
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
        if self.numbers:
            if any(names) or way.tags['highway'] not in NUMBERED:
                return
            names = (way.tags.get('ref', '').strip(), '', '', '')
        if not names[0]:
            return
        self.parents[way.id] = way.id
        self.names[way.id] = names
        identity = unicodedata.normalize('NFC', names[0]).casefold()
        for node in way.nodes:
            previous = self.named_nodes.setdefault((identity, node.ref), way.id)
            first, second = self.root(previous), self.root(way.id)
            if first != second:
                self.parents[max(first, second)] = min(first, second)
        self.ways.append((way.id, [(node.location.lat, node.location.lon) for node in way.nodes]))

    def streets(self):
        # Connected same-name ways share one identity, but same-name streets elsewhere do not.
        streets = {}
        for way_id, names in self.names.items():
            root = self.root(way_id)
            current = streets.get(root)
            streets[root] = tuple(a or b for a, b in zip(current, names)) if current else names
        return streets, [(self.root(way_id), points) for way_id, points in self.ways]


def number(value):
    data = bytearray()
    while value >= 128:
        data.append((value & 127) | 128)
        value >>= 7
    data.append(value)
    return data


def write(output, streets, ways):
    """Names first, then the lines. Every point is the distance from the point before it, also between lines."""
    lines = []
    for key, points in ways:
        line = LineString(points).simplify(TOLERANCE)
        lines.append((key, [(round(lat * GRID), round(lon * GRID)) for lat, lon in line.coords]))
    # Neighbors next to each other keep the distances small.
    lines.sort(key=lambda line: (line[1][0][0] // 2000, line[1][0][1], line[0]))
    order = {}
    for key, _ in lines:
        order.setdefault(key, len(order))
    output.write(b'SRG3')
    output.write(number(len(order)))
    for key in order:
        for name in streets[key]:
            data = name.encode('utf-8')
            output.write(number(len(data)) + data)
    output.write(number(len(lines)))
    previous = (0, 0)
    for key, points in lines:
        data = number(order[key]) + number(len(points))
        for point in points:
            for now, before in zip(point, previous):
                delta = now - before
                data += number(2 * delta if delta >= 0 else -2 * delta - 1)
            previous = point
        output.write(data)


if __name__ == '__main__':
    extract = Extract('--numbers' in sys.argv)
    extract.apply_file(sys.argv[1], locations=True, idx='flex_mem')
    with open(sys.argv[2], 'wb') as target, gzip.GzipFile(filename='', mode='wb', fileobj=target, mtime=0) as output:
        write(output, *extract.streets())

"""Build the offline name index from a regional OSM extract with osmium 4.4."""
import sys
import osmium


class Names(osmium.SimpleHandler):
    def __init__(self):
        super().__init__()
        self.rows = {}

    def add(self, obj, position, rank):
        names = [obj.tags.get(key, "").strip() for key in ("name", "name:en", "name:he", "name:ar")]
        if not names[0] or not position.valid():
            return
        lat, lon = position.lat, position.lon
        cell = (rank, int(lat * 500), int(lon * 500), names[0])
        self.rows.setdefault(cell, [rank, round(lat * 1e6), round(lon * 1e6), *names])

    def node(self, node):
        rank = {"city": 0, "town": 1, "village": 2, "suburb": 2, "neighbourhood": 3}.get(node.tags.get("place"))
        if rank is not None:
            self.add(node, node.location, rank)

    def way(self, way):
        if "name" not in way.tags or len(way.nodes) < 2:
            return
        road = way.tags.get("highway")
        if road in ("motorway", "trunk", "primary", "secondary", "tertiary"):
            rank = 4
        elif road in ("residential", "living_street", "pedestrian", "unclassified"):
            rank = 5
        else:
            return
        i = len(way.nodes) // 2
        a, b = way.nodes[i - 1].location, way.nodes[i].location
        if a.valid() and b.valid():
            self.add(way, osmium.osm.Location((a.lon + b.lon) / 2, (a.lat + b.lat) / 2), rank)


names = Names()
names.apply_file(sys.argv[1], locations=True, idx="flex_mem")
for row in sorted(names.rows.values()):
    print("\t".join(" ".join(str(value).split()) for value in row))

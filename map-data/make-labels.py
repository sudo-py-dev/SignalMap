"""Build the offline name index from a regional OSM extract with osmium 4.4."""
import argparse
import osmium


class Names(osmium.SimpleHandler):
    def __init__(self, route_refs):
        super().__init__()
        self.rows = {}
        self.route_refs = route_refs

    def add(self, position, rank, names):
        if not names[0] or not position.valid():
            return
        lat, lon = position.lat, position.lon
        cell = (rank, int(lat * 500), int(lon * 500), names[0])
        self.rows.setdefault(cell, [rank, round(lat * 1e6), round(lon * 1e6), *names])

    @staticmethod
    def names(obj):
        return [obj.tags.get(key, "").strip() for key in ("name", "name:en", "name:he", "name:ar")]

    def node(self, node):
        if self.route_refs:
            return
        rank = {"city": 0, "town": 1, "village": 2, "suburb": 2, "neighbourhood": 3}.get(node.tags.get("place"))
        if rank is not None:
            self.add(node.location, rank, self.names(node))

    def way(self, way):
        if len(way.nodes) < 2 or (not self.route_refs and "name" not in way.tags):
            return
        road = way.tags.get("highway")
        if road in ("motorway", "trunk", "primary", "secondary", "tertiary"):
            rank = 4
        elif road in ("residential", "living_street", "pedestrian", "unclassified"):
            rank = 5
        else:
            return
        names = self.names(way)
        if self.route_refs:
            if rank != 4 or any(names):
                return
            ref = way.tags.get("ref", "").strip()
            if not ref:
                return
            names = [ref, "", "", ""]
        i = len(way.nodes) // 2
        a, b = way.nodes[i - 1].location, way.nodes[i].location
        if a.valid() and b.valid():
            self.add(osmium.osm.Location((a.lon + b.lon) / 2, (a.lat + b.lat) / 2), rank, names)


parser = argparse.ArgumentParser()
parser.add_argument("extract")
parser.add_argument("--route-refs", action="store_true")
args = parser.parse_args()
names = Names(args.route_refs)
names.apply_file(args.extract, locations=True, idx="flex_mem")
for row in sorted(names.rows.values()):
    print("\t".join(" ".join(str(value).split()) for value in row))

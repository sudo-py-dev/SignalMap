import math,json,pathlib,sys
import shapefile
from shapely.geometry import shape,mapping
root=sys.argv[1]
R=6378137
out=[]
for record in shapefile.Reader(root).iterShapes():
 if abs((record.bbox[2]-record.bbox[0])*(record.bbox[3]-record.bbox[1]))<1_200_000_000:continue
 g=shape(record.__geo_interface__).simplify(33000,preserve_topology=True)
 def cv(arr):
  if not arr:return []
  if isinstance(arr[0],(int,float)):
   x,y=arr
   return [round(math.degrees(x/R),3),round(math.degrees(math.atan(math.sinh(y/R))),3)]
  return [cv(a) for a in arr]
 d=mapping(g)
 if 'coordinates' in d:out.append({'type':'Feature','properties':{},'geometry':{'type':d['type'],'coordinates':cv(d['coordinates'])}})
p=pathlib.Path(sys.argv[2]);p.write_text(json.dumps({'type':'FeatureCollection','features':out},separators=(',',':'))+'\n')
print(len(out),p.stat().st_size)

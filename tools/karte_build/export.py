#!/usr/bin/env python3
"""Step 2 of the map: writes license-plate-app/app/src/main/assets/karte.txt.

Inputs: map.json from geo.py and the districts with their official names (BKG, VG250-EW) as GeoJSON
  https://sgx.geodatenzentrum.de/wfs_vg250-ew?service=WFS&version=2.0.0&request=GetFeature&typeNames=vg250-ew:vg250_krs&propertyName=ars,gen,bez,gf,ewz,kfl&outputFormat=application/json

Line 1 has the points (x, y in km from the north-west corner, invented height), then one line per region with
codes|state|name|triangles, and the last line has the borders as point, point, region, other region or -1.

Usage: python3 export.py map.json kreise.geojson
"""
import csv,json,math,os,random,collections,sys
ASSETS=os.path.join(os.path.dirname(os.path.abspath(__file__)),'..','..','license-plate-app','app','src','main','assets')
sys.path.insert(0,os.path.join(os.path.dirname(os.path.abspath(__file__)),'..','statistik_build'))
from kreise import region_name,read_districts
NAMES=read_districts(sys.argv[2])
m=json.load(open(sys.argv[1]));P=m['points'];R=m['regions'];x0,y1=m['origin']
# codes that KFZ250 does not have yet, by another code of their region or by its official key
add={'PM':['BEL'],'VS':['DS'],'LIP':['DT','LE'],'MI':['LK'],'TF':['JB','LUK','ZS'],'WT':['SÄK']}
byars={'08215':['BR'],'09184':['MU'],'09162':['MUC'],'08315':['MÜL','NEU'],'08226':['SNH']}
for r in R:
    for k,v in add.items():
        if k in r['codes']: r['codes']+=v
    for c in byars.get(r['ars'],[]): r['codes'].append(c)
# eight towns lie on top of their district, which has no hole for them: draw them last
R.sort(key=lambda r:len(r['ars'])>5)
def covers(r,q):
    for t in r['tris']:
        a,b,c=(P[i] for i in t)
        s=[(v[0]-u[0])*(q[1]-u[1])-(v[1]-u[1])*(q[0]-u[0]) for u,v in ((a,b),(b,c),(c,a))]
        if min(s)>=0 or max(s)<=0: return True
    return False
def around(town,a,b):
    # the district on the other side of a town's border, or -1 at the coast
    dx,dy=P[b][0]-P[a][0],P[b][1]-P[a][1];l=math.hypot(dx,dy)
    for way in (1,-1):
        q=((P[a][0]+P[b][0])/2-dy/l*.4*way,(P[a][1]+P[b][1])/2+dx/l*.4*way)
        if not covers(R[town],q):
            for i,r in enumerate(R):
                if i!=town and covers(r,q): return i
    return -1
def utm(lon,lat):
    a=6378137;f=1/298.257;e2=f*(2-f);p=math.radians(lat);l=math.radians(lon-9);n=a/math.sqrt(1-e2*math.sin(p)**2);T=math.tan(p)**2;C=e2/(1-e2)*math.cos(p)**2;A=l*math.cos(p)
    M=a*((1-e2/4-3*e2*e2/64)*p-(3*e2/8+3*e2*e2/32)*math.sin(2*p)+(15*e2*e2/256)*math.sin(4*p))
    return ((.9996*n*(A+(1-T+C)*A**3/6)+500000-x0)/1000,(y1-.9996*(M+n*math.tan(p)*(A*A/2+(5-T+9*C)*A**4/24)))/1000)
# ranges: line, height, half width in km
G=[([(9.9,47.35),(11.1,47.35),(12.2,47.55),(13.0,47.5)],40,26),([(7.95,47.75),(8.3,48.6)],17,19),([(8.8,48.1),(10.3,48.75)],10,15),([(12.7,49.3),(13.7,48.8)],16,17),
([(12.4,50.35),(13.8,50.75)],13,16),([(10.3,50.85),(11.2,50.45)],12,12),([(10.3,51.85),(10.9,51.7)],15,14),([(10.0,50.45)],11,15),([(11.9,50.05)],12,14),([(7.8,51.2),(8.6,51.25)],11,22),
([(6.4,50.4),(7.0,50.3)],9,22),([(7.0,49.75),(7.6,50.0)],9,14),([(8.4,50.25)],9,13),([(8.8,49.6)],8,14),([(9.3,50.0)],7,13),([(9.2,50.5)],8,13),([(8.0,50.6)],7,14),([(7.8,49.3)],8,14),([(9.4,51.8)],6,16),([(14.2,50.9)],8,12)]
G=[([utm(*p) for p in l],h,w) for l,h,w in G]
rnd=random.Random(5)
def z(p):
    s=rnd.uniform(0,2.2)
    for l,h,w in G:
        segs=list(zip(l,l[1:])) or [(l[0],l[0])]
        d=1e9
        for a,b in segs:
            dx,dy=b[0]-a[0],b[1]-a[1];L=dx*dx+dy*dy;t=max(0,min(1,((p[0]-a[0])*dx+(p[1]-a[1])*dy)/L)) if L else 0
            d=min(d,math.hypot(p[0]-a[0]-t*dx,p[1]-a[1]-t*dy))
        s+=h*math.exp(-(d/w)**2)*rnd.uniform(.62,1.25)
    return round(s,1)
E=collections.defaultdict(list)
for i,r in enumerate(R):
    for g in r['rings']:
        for k in range(len(g)): E[tuple(sorted((g[k-1],g[k])))].append(i)
for (a,b),v in E.items():
    if len(v)==1 and len(R[v[0]]['ars'])>5: v.append(around(v[0],a,b))
with open(os.path.join(ASSETS,'karte.txt'),'w') as f:
    f.write(' '.join(f'{p[0]} {p[1]} {z(p)}' for p in P)+'\n')
    f.write('\n'.join(','.join(r['codes'])+'|'+r['land']+'|'+region_name(r['ars'],NAMES)+'|'+' '.join(str(i) for t in r['tris'] for i in t) for r in R)+'\n')
    f.write('E '+' '.join(f'{a} {b} {v[0]} {v[1] if len(v)>1 else -1}' for (a,b),v in E.items())+'\n')
have={c for r in R for c in r['codes']}
with open(os.path.join(ASSETS,'kennzeichen.csv'),encoding='utf-8-sig') as f:
    print('codes without a region:',[r['Kürzel'] for r in csv.DictReader(f,delimiter=';') if r['Kürzel'] not in have])

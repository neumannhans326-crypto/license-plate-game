#!/usr/bin/env python3
"""Step 1 of the map: simplifies the borders of the license plate regions and cuts them into triangles.

Input (not part of this repository, download it yourself): the regions of the BKG data set KFZ250 as GeoJSON
  https://sgx.geodatenzentrum.de/wfs_kfz250?service=WFS&version=2.0.0&request=GetFeature&typeNames=kfz:kfz250&outputFormat=application/json
Neighbours share their simplified border, so there are no gaps. Islands and holes below 25 km2 are left out.

Usage: python3 geo.py kfz250.geojson map.json      (then export.py)
"""
import json,re,math,random,collections,sys
TOL=2600
d=json.load(open(sys.argv[1]))['features']
LAND={'01':'Schleswig-Holstein','02':'Hamburg','03':'Niedersachsen','04':'Bremen','05':'Nordrhein-Westfalen','06':'Hessen','07':'Rheinland-Pfalz','08':'Baden-Württemberg','09':'Bayern','10':'Saarland','11':'Berlin','12':'Brandenburg','13':'Mecklenburg-Vorpommern','14':'Sachsen','15':'Sachsen-Anhalt','16':'Thüringen'}
def area(r): return sum(r[i-1][0]*r[i][1]-r[i][0]*r[i-1][1] for i in range(len(r)))/2
regs=[]
for f in d:
    p=f['properties']; polys=[]
    for poly in f['geometry']['coordinates']:
        polys.append([[(round(x,1),round(y,1)) for x,y,*_ in ring][:-1] for ring in poly])
    big=max(abs(area(q[0])) for q in polys)
    polys=[q for q in polys if abs(area(q[0]))>=25e6 or abs(area(q[0]))==big]
    polys=[[q[0]]+[h for h in q[1:] if abs(area(h))>=25e6] for q in polys]
    regs.append(dict(codes=re.findall('[A-ZÄÖÜ]+',p['kfz'] or ''),ars=p['ars'],polys=polys))
nb=collections.defaultdict(set)
for r in regs:
    for q in r['polys']:
        for ring in q:
            for i in range(len(ring)): nb[ring[i]].add(ring[i-1]); nb[ring[i-1]].add(ring[i])
arcs={}
def canon(a):
    if a[0]==a[-1]:
        b=a[:-1]; k=b.index(min(b)); b=b[k:]+b[:k]
        if b[1]>b[-1]: b=[b[0]]+b[:0:-1]
        return tuple(b+[b[0]])
    t=tuple(a); u=t[::-1]
    return min(t,u)
def cut(ring):
    ns=[i for i,p in enumerate(ring) if len(nb[p])!=2]
    if not ns: return [canon(ring+[ring[0]])],[None]
    ring=ring[ns[0]:]+ring[:ns[0]]; ns=[i for i,p in enumerate(ring) if len(nb[p])!=2]+[len(ring)]
    ring=ring+[ring[0]]; out=[];di=[]
    for a,b in zip(ns,ns[1:]):
        s=ring[a:b+1]; c=canon(s); out.append(c); di.append(c==tuple(s))
    return out,di
for r in regs: r['cut']=[[cut(ring) for ring in q] for q in r['polys']]
tol=collections.defaultdict(lambda:TOL)
def dp(pts,t):
    keep={0,len(pts)-1}; st=[(0,len(pts)-1)]
    while st:
        a,b=st.pop()
        if b-a<2: continue
        ax,ay=pts[a];bx,by=pts[b];dx,dy=bx-ax,by-ay;L=math.hypot(dx,dy);m=-1;k=0
        for i in range(a+1,b):
            x,y=pts[i]; e=abs((x-ax)*dy-(y-ay)*dx)/L if L else math.hypot(x-ax,y-ay)
            if e>m:m=e;k=i
        if m>t: keep.add(k); st+=[(a,k),(k,b)]
    return [pts[i] for i in sorted(keep)]
cache={}
def simp(c):
    k=(c,tol[c])
    if k not in cache: cache[k]=dp(c,tol[c])
    return cache[k]
def build(ringcut):
    out=[]
    for c,fw in zip(*ringcut):
        s=simp(c)
        if fw is False: s=s[::-1]
        out+=s[:-1]
    return out
def cross(o,a,b): return (a[0]-o[0])*(b[1]-o[1])-(a[1]-o[1])*(b[0]-o[0])
def bad(rings):
    segs=[(r[i-1],r[i]) for r in rings for i in range(len(r))]
    for r in rings:
        if len(r)<3 or len(set(r))<len(r) or abs(area(r))<1e6: return True
    for i in range(len(segs)):
        a,b=segs[i]
        for j in range(i):
            c,e=segs[j]
            if a in(c,e) or b in(c,e): continue
            if cross(a,b,c)*cross(a,b,e)<=0 and cross(c,e,a)*cross(c,e,b)<=0: return True
    return False
for it in range(12):
    n=0
    for r in regs:
        for q in r['cut']:
            if bad([build(x) for x in q]):
                n+=1
                for x in q:
                    for c in x[0]: tol[c]*=0.6
    print('pass',it,'bad',n)
    if not n: break
V={};P=[]
def vid(p):
    if p not in V: V[p]=len(P); P.append(p)
    return V[p]
rnd=random.Random(3)
def tri(rings):
    o=rings[0]; o=o if area(o)>0 else o[::-1]
    hs=[h if area(h)<0 else h[::-1] for h in rings[1:]]
    con=set()
    for r in [o]+hs:
        for i in range(len(r)): con.add(frozenset((vid(r[i-1]),vid(r[i]))))
    segs=[(r[i-1],r[i]) for r in [o]+hs for i in range(len(r))]
    poly=list(o)
    for h in sorted(hs,key=lambda h:-max(p[0] for p in h)):
        best=None
        for i,a in enumerate(poly):
            for j,b in enumerate(h):
                L=math.dist(a,b)
                if best and L>=best[0]: continue
                extra=[(poly[k-1],poly[k]) for k in range(len(poly))]
                if any(a not in s and b not in s and cross(a,b,s[0])*cross(a,b,s[1])<0 and cross(*s,a)*cross(*s,b)<0 for s in segs+extra): continue
                pv,nx=poly[i-1],poly[(i+1)%len(poly)]
                ins=(cross(pv,a,b)>0 and cross(a,nx,b)>0) if cross(pv,a,nx)>0 else not(cross(pv,a,b)<=0 and cross(a,nx,b)<=0)
                if not ins: continue
                best=(L,i,j)
        _,i,j=best
        poly=poly[:i+1]+h[j:]+h[:j]+[h[j]]+poly[i:]
    T=[];pl=[vid(p) for p in poly]
    while len(pl)>3:
        bi=None
        for i in range(len(pl)):
            a,b,c=pl[i-1],pl[i],pl[(i+1)%len(pl)]
            A,B,C=P[a],P[b],P[c]
            cr=cross(A,B,C)
            if cr<=0: continue
            if any(k not in(a,b,c) and cross(A,B,P[k])>=0 and cross(B,C,P[k])>=0 and cross(C,A,P[k])>=0 for k in pl): continue
            l=max(math.dist(A,B),math.dist(B,C),math.dist(C,A)); s=cr/l/l
            if bi is None or s>bi[0]: bi=(s,i)
        if bi is None: print('ear fail',len(pl)); break
        i=bi[1]; T.append((pl[i-1],pl[i],pl[(i+1)%len(pl)])); del pl[i]
    if len(pl)==3:T.append(tuple(pl))
    def flips(T):
        ch=True;g=0
        while ch and g<200:
            ch=False;g+=1; E={}
            for n,t in enumerate(T):
                for k in range(3): E[(t[k],t[(k+1)%3])]=(n,t[(k+2)%3])
            for (a,b),(n,c) in list(E.items()):
                if a>b or frozenset((a,b)) in con or (b,a) not in E: continue
                m,e=E[(b,a)]
                A,B,C,D=P[a],P[b],P[c],P[e]
                if cross(C,D,B)<=0 or cross(D,C,A)<=0: continue
                def ang(p,q,r):
                    u=(q[0]-p[0],q[1]-p[1]);v=(r[0]-p[0],r[1]-p[1]);return math.atan2(abs(u[0]*v[1]-u[1]*v[0]),u[0]*v[0]+u[1]*v[1])
                if ang(C,A,B)+ang(D,A,B)>math.pi+1e-6:
                    T[n]=(c,e,b);T[m]=(e,c,a);ch=True;break
        return T
    T=flips(T)
    xs=[p[0] for p in o];ys=[p[1] for p in o];S=15000
    y=min(ys);row=0
    while y<max(ys):
        x=min(xs)+(row%2)*S/2
        while x<max(xs):
            p=(round(x+rnd.uniform(-.28,.28)*S),round(y+rnd.uniform(-.28,.28)*S)); x+=S
            def sd(s):
                (ax,ay),(bx,by)=s;t=max(0,min(1,((p[0]-ax)*(bx-ax)+(p[1]-ay)*(by-ay))/((bx-ax)**2+(by-ay)**2)));return math.hypot(p[0]-ax-t*(bx-ax),p[1]-ay-t*(by-ay))
            if min(map(sd,segs))<5200: continue
            for n,t in enumerate(T):
                if all(cross(P[t[k]],P[t[(k+1)%3]],p)>0 for k in range(3)):
                    v=vid(p);a,b,c=t;T[n]=(a,b,v);T+=[(b,c,v),(c,a,v)];break
        y+=S*.87;row+=1
    return flips(T)
out=[]
for r in regs:
    T=[]; rings=[]
    for q in r['cut']:
        R=[build(x) for x in q]; T+=tri(R); rings+=[[vid(p) for p in x] for x in R]
    out.append(dict(codes=r['codes'],land=LAND[r['ars'][:2]],ars=r['ars'],tris=T,rings=rings))
x0=min(p[0] for p in P);y1=max(p[1] for p in P)
pts=[(round((p[0]-x0)/1000,2),round((y1-p[1])/1000,2)) for p in P]
print('regions',len(out),'points',len(pts),'tris',sum(len(r['tris']) for r in out),'extent',max(p[0] for p in pts),max(p[1] for p in pts))
json.dump(dict(points=pts,regions=out,origin=[x0,y1]),open(sys.argv[2],'w'),ensure_ascii=False)

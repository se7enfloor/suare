import math,sys
from shapely.geometry import LineString,Polygon,box,Point
from shapely.ops import unary_union as U
from shapely import affinity as AF
from fontTools.fontBuilder import FontBuilder
from fontTools.pens.ttGlyphPen import TTGlyphPen
from fontTools.feaLib.builder import addOpenTypeFeaturesFromString
T12=math.tan(math.radians(12)); K=.88
X,C,A,D=510,700,735,-195
class St: pass
def style(name):
    z=St(); z.name=name
    z.nt,z.nb,z.O,z.slit,z.slant,z.tilt,z.ov={'Perde':(2.25,2.25,530,1,1,0,9),'Kemer':(2.1,4.6,500,0,0,0,0),'Isik':(2.0,2.0,556,0,0,1,10)}[name]
    return z
class F:
    def __init__(f,z,s):
        f.z=z; f.s=s; f.v=s*K; f.h=s/2; f.q=f.v/2; f.dw=(s-80)*.55
    # --- temel
    def st(f,pts,k=1):
        g=LineString([(x,y/K) for x,y in pts]).buffer(f.h*k,cap_style=2,join_style=1,resolution=24)
        return AF.scale(g,1,K,origin=(0,0))
    def arc(f,cx,cy,rx,ry,a,b,nt=None,nb=None):
        z=f.z; nt=nt or z.nt; nb=nb or z.nb; n=max(8,int(abs(b-a)/2)); r=[]
        for i in range(n+1):
            t=math.radians(a+(b-a)*i/n); c,s=math.cos(t),math.sin(t); e=nt if s>=0 else nb
            r.append((cx+rx*math.copysign(abs(c)**(2/e),c),cy+ry*math.copysign(abs(s)**(2/e),s)))
        return r
    def ring(f,x0,x1,y0,y1,**k):
        cx,cy=(x0+x1)/2,(y0+y1)/2; p=f.arc(cx,cy,(x1-x0)/2-f.h,(y1-y0)/2-f.q,0,360,**k)
        return f.st(p+p[1:3])
    def stem(f,x,y0,y1,cut=True):
        c=f.s*T12 if f.z.slant and cut else 0
        return Polygon([(x-f.h,y0),(x+f.h,y0),(x+f.h,y1),(x-f.h,y1-c)])
    def bar(f,x0,x1,y): return box(x0,y-f.q,x1,y+f.q)
    def dg(f,p,q,y0,y1,k=1):
        dx,dy=q[0]-p[0],q[1]-p[1]; t=.35
        L=LineString([(p[0]-dx*t,p[1]-dy*t),(q[0]+dx*t,q[1]+dy*t)]).buffer(f.h*k*.96,cap_style=2)
        return L.intersection(box(-3000,y0,3000,y1))
    def edge(f,pt,to,side):
        """Bir kenarı tam [pt] köşesinden geçen çapraz: side=1 sol kenar, -1 sağ kenar. (merkez, yön) döner; çentik kalmaz."""
        px,py=pt[0],pt[1]/K; tx,ty=to[0],to[1]/K; cx,cy=px,py
        for _ in range(30):
            n=math.hypot(tx-cx,ty-cy); ux,uy=(tx-cx)/n,(ty-cy)/n
            cx,cy=px+side*f.h*uy,py-side*f.h*ux
        return (cx,cy*K),(ux,uy*K)
    def dot(f,cx,y,k=1.12):
        w=f.s*k/2; z=f.z
        if z.name=='Isik': return Point(cx,y+w).buffer(w*1.06,resolution=24)
        if z.name=='Kemer': return U([Point(cx,y+w).buffer(w,resolution=24),box(cx-w,y,cx+w,y+w)])
        return Polygon([(cx-w,y),(cx+w,y+2*w*T12),(cx+w,y+2*w),(cx-w,y+2*w-2*w*T12)])
    # --- parçalar
    def bowl(f,x0,x1,right):
        """gövdeli yuvarlak: a b d g p q"""
        ov=f.z.ov; cx,cy=(x0+x1)/2,X/2; rx,ry=(x1-x0)/2-f.h,X/2+ov-f.q
        if not f.z.slit: return f.ring(x0,x1,-ov,X+ov)
        g=66+f.dw*.55
        return f.st(f.arc(cx,cy,rx,ry,0,360-g) if right else f.arc(cx,cy,rx,ry,180,-180+g))
    def arch(f,x0,x1,top,y=0):
        rx=(x1-x0)/2; ry=min(rx*1.0,top*.5) ; cy=top+f.z.ov-f.q-ry
        return f.st([(x1,y)]+f.arc((x0+x1)/2,cy,rx,ry,0,180,nt=max(2.2,f.z.nt)))
    def cup(f,x0,x1,top,bot=0):
        rx=(x1-x0)/2; ry=min(rx,top*.5); cy=bot-f.z.ov+f.q+ry
        return f.st([(x0,top)]+f.arc((x0+x1)/2,cy,rx,ry,180,360)+[(x1,top)])
    def hook(f,x,y0,y1,w,r,sx):
        """yukarıdan inip altta yana dönen uç"""
        a=f.arc(x+sx*r,y1+f.q+r,r,r,180 if sx>0 else 0,270 if sx>0 else -90)
        return f.st([(x,y0)]+a+[(x+sx*abs(w),y1+f.q)])
    def db(f,x0,x1,y0,y1):
        ry=(y1-y0)/2-f.q; cy=(y0+y1)/2; rx=min((x1-x0)*.62,ry*1.12); cx=x1-f.h-rx
        n=2.3 if f.z.name=='Kemer' else None
        return f.st([(x0,y1-f.q)]+f.arc(cx,cy,rx,ry,90,-90,nt=n,nb=f.z.nb if y0<=0 and not n else (3.4 if n and y0<=0 else n))+[(x0,y0+f.q)])
    def ess(f,x0,x1,y0,y1,a=38,b=-142):
        cx=(x0+x1)/2; H=(y1-y0-f.v); r=H/4; m=(y0+y1)/2+H*.012; rx=(x1-x0)/2-f.h
        top=y1-f.q; bot=y0+f.q; r1=(top-m)/2; r2=(m-bot)/2
        return f.st(f.arc(cx,m+r1,rx*.95,r1,a,270,2.3,2.3)+f.arc(cx,m-r2,rx,r2,90,b,2.3,2.3)[1:])
    def glyphs(f):
        z=f.z; s,h,q,v=f.s,f.h,f.q,f.v; N=z.name; G={}; O=z.O+f.dw; ov=z.ov; n1=O*.90
        def g(ch,parts,l='s',r='s',sub=None):
            p=U([a for a in parts]); 
            if sub is not None: p=p.difference(sub)
            G[ch]=(p,l,r)
        xr=O-h; xl=h
        # küçük harfler
        g('a',[f.bowl(0,O,1),f.stem(xr,0,X)],'r','s'); g('d',[f.bowl(0,O,1),f.stem(xr,0,A)],'r','s')
        g('b',[f.bowl(0,O,0),f.stem(xl,0,A)],'s','r'); g('p',[f.bowl(0,O,0),f.stem(xl,D,X)],'s','r')
        g('q',[f.bowl(0,O,1),f.stem(xr,D,X)],'r','s')
        tail=f.hook(xr,X*.5,D,-O*.72,min(150,O*.3),-1)
        g('g',[f.bowl(0,O,1),f.stem(xr,X*.4,X),tail],'r','s')
        cx,cy=O/2,X/2; rx,ry=O/2-h,X/2+ov-q; o9=O*.94
        def cc(w,a0,a1,top=X): return f.st(f.arc(w/2,top/2,w/2-h,top/2+ov-q,a0,a1))
        g('c',[cc(o9,44,316)],'r','o'); g('o',[f.ring(0,O,-ov,X+ov)],'r','r')
        if z.tilt:
            e=[f.st(f.arc(cx,cy,rx,ry,13,322)),f.st([(cx-rx*.98,cy-rx*T12),(cx+rx*1.0,cy+rx*T12)],.94)]
        else:
            e=[f.st(f.arc(cx,cy,rx,ry,-2,318)),f.bar(h+(s*1.05 if z.slit else 0),O-h*1.02,cy+2)]
        g('e',e,'r','r')
        r=min(125,A*.2)
        g('f',[f.st([(100+h,0)]+f.arc(100+h+r,A-q-r,r,r,180,90)+[(100+h+r+55,A-q)]),f.bar(0 if not z.tilt else 100,100+s+150,X-q)],'t','o')
        x1=n1-h
        g('h',[f.stem(xl,0,A),f.arch(xl,x1,X)]); g('n',[f.stem(xl,0,X),f.arch(xl,x1,X)])
        m1=n1*.80
        g('m',[f.stem(xl,0,X),f.arch(xl,xl+m1-s*.55,X),f.arch(xl+m1-s*.55,xl+2*(m1-s*.55),X)])
        g('r',[f.stem(xl,0,X),f.st(f.arc(xl+n1*.42,X+ov-q-n1*.40,n1*.42,n1*.40,180,62 if N!='Kemer' else 78))],'s','o')
        g('u',[f.cup(xl,x1,X),f.stem(x1,0,X)] )
        g('ı',[f.stem(xl,0,X)]); g('i',[f.stem(xl,0,X),f.dot(xl,X+80)])
        jj=f.hook(150,X,D,-150,110,-1); g('ȷ',[jj],'o','s'); g('j',[jj,f.dot(150,X+80)],'o','s')
        g('l',[f.stem(xl,0,A)] if z.tilt else [f.hook(xl,A-q,0,150,95,1),f.stem(xl,130,A)],'s','s' if z.tilt else 'o')
        kx=n1*.98
        g('k',[f.stem(xl,0,A),f.dg((s*.8,X*.36),(kx-h,X),X*.2,X).intersection(box(h,0,2000,X)),f.dg((s+n1*.17,X*.50),(kx-h*.8,0),0,X*.62).intersection(box(h,0,2000,X))],'s','d')
        g('s',[f.ess(0,O*.80,-ov,X+ov)],'o','o')
        g('t',[f.hook(100+h,X+150,0,215,110,1),f.bar(0 if not z.tilt else 100,100+s+165,X-q)],'t','o')
        vw=n1*1.04
        def V(w,y0,y1,x=0): return [f.dg((x+h*1.02,y1),(x+w/2,y0),y0,y1).intersection(box(x-9,y0,x+w/2+h*1.0,y1)),f.dg((x+w/2,y0),(x+w-h*1.02,y1),y0,y1).intersection(box(x+w/2-h*1.0,y0,x+w+9,y1))]
        g('v',V(vw,0,X),'d','d'); g('w',V(vw*.86,0,X)+V(vw*.86,0,X,vw*.86-s*1.06),'d','d')
        g('x',[f.dg((h*1.1,X),(vw-h*1.1,0),0,X),f.dg((h*1.1,0),(vw-h*1.1,X),0,X)],'d','d')
        if N=='Kemer': g('y',[f.cup(xl,x1,X),f.stem(x1,X*.2,X),f.hook(x1,X*.5,D,-n1*.66,130,-1)])
        else:
            sl=(vw/2-h)/X; g('y',[f.dg((h*1.02,X),(vw/2,0),0,X).intersection(box(-9,0,vw/2+h*.3,X)),f.dg((vw/2-sl*195,D),(vw-h*1.02,X),D,X)],'d','d')
        zw=O*.80
        def Z(w,t): return [f.bar(0,w,t-q),f.bar(0,w,q),f.dg((h*1.15,q),(w-h*1.15,t-q),0,t).intersection(box(0,0,w,t))]
        g('z',Z(zw,X),'o','o')
        # büyükler
        W=O*1.20; Hw=O*1.14; Ew=O*.94; t=C
        if N=='Kemer':
            g('A',[f.st([(h,0)]+f.arc(Hw/2,C-q-(Hw/2-h),Hw/2-h,Hw/2-h,180,0)+[(Hw-h,0)]),f.bar(h,Hw-h,C*.33)])
        else:
            aw=W*1.05; 
            hole=[f.dg((h*1.04,0),(aw/2,C),0,C).intersection(box(-9,0,aw/2+h,C)),f.dg((aw/2,C),(aw-h*1.04,0),0,C).intersection(box(aw/2-h,0,aw+9,C))]
            y=C*.25; m=aw/2; k=(aw/2-h)/C
            b=f.bar(h+k*y+(s*1.0 if z.slit else 0),aw-h-k*y,y) if not z.tilt else f.st([(h+k*(y-45),y-45),(aw-h-k*(y+48),y+48)],.94)
            g('A',hole+[b],'d','d')
        Bm=C*.53
        g('B',[f.stem(xl,0,C,False),f.db(h,Ew*.96,Bm-q,C),f.db(h,Ew*1.02,0,Bm+q)],'s','r')
        g('C',[cc(W*1.02,46,314,C)],'r','o'); g('O',[f.ring(0,W*1.08,-ov,C+ov)],'r','r')
        g('G',[cc(W*1.04,46,360,C),f.bar(W*.54,W*1.04-h*.0,C*.5-q*.0)],'r','s')
        g('D',[f.stem(xl,0,C,False),f.db(h,Hw*1.02,0,C)],'s','r')
        E3=[f.stem(xl,0,C,False)]; ew=Ew*.86
        g('E',E3+[f.bar(h,ew,C-q),f.bar(h+(s*1.05 if z.slit else 0),ew*.93,C*.515),f.bar(h,ew,q)],'s','o')
        g('F',E3+[f.bar(h,ew,C-q),f.bar(h+(s*1.05 if z.slit else 0),ew*.93,C*.49)],'s','o')
        g('H',[f.stem(xl,0,C),f.stem(Hw-h,0,C),f.bar(h+(s*1.05 if z.slit else 0),Hw-h,C*.51)]); g('I',[f.stem(xl,0,C)])
        jw=Ew*.78; g('J',[f.st([(jw-h,C)]+f.arc(jw/2,-ov+q+jw*.44,jw/2-h,jw*.44,0,-150))],'o','s')
        kw=Hw*1.0
        g('K',[f.stem(xl,0,C),f.dg((s*.7,C*.33),(kw-h*1.1,C),C*.1,C).intersection(box(h,0,2000,C)),f.dg((s+Hw*.17,C*.53),(kw-h*.9,0),0,C*.62).intersection(box(h,0,2000,C))],'s','d')
        g('L',[f.stem(xl,0,C),f.bar(h,ew*.96,q)],'s','o')
        mw=W*1.22
        g('M',[f.stem(xl,0,C,False),f.stem(mw-h,0,C,False),f.dg((h*1.15,C),(mw/2,C*.16),C*.16,C).intersection(box(0,0,mw/2+h,C)),f.dg((mw/2,C*.16),(mw-h*1.15,C),C*.16,C).intersection(box(mw/2-h,0,mw,C))])
        if N=='Kemer': g('N',[f.stem(xl,0,C),f.st([(Hw-h,0)]+f.arc(Hw/2,C-q-(Hw/2-h),Hw/2-h,Hw/2-h,0,180))])
        else: g('N',[f.stem(xl,0,C,False),f.stem(Hw-h,0,C,False),f.dg((h*1.2,C),(Hw-h*1.2,0),0,C).intersection(box(0,0,Hw,C))])
        g('P',[f.stem(xl,0,C,False),f.db(h,Ew,C*.42,C)],'s','r')
        qw=W*1.08; g('Q',[f.ring(0,qw,-ov,C+ov),f.dg((qw*.58,C*.26),(qw*.93,-30),-30,C*.26)],'r','r')
        g('R',[f.stem(xl,0,C,False),f.db(h,Ew,C*.41,C),f.dg((Ew*.45,C*.44),(Ew*1.0-h,0),0,C*.44)],'s','d')
        g('S',[f.ess(0,Ew*1.0,-ov,C+ov)],'o','o')
        tw=W*.96; g('T',[f.stem(tw/2,0,C,False),f.bar(0,tw,C-q)],'t','t')
        g('U',[f.cup(xl,Hw-h,C)]); g('V',V(W*1.03,0,C),'d','d'); g('W',V(W*.88,0,C)+V(W*.88,0,C,W*.88-s*1.06),'d','d')
        g('X',[f.dg((h*1.15,C),(W-h*1.15,0),0,C),f.dg((h*1.15,0),(W-h*1.15,C),0,C)],'d','d')
        yw=W*1.0; ym=C*.40; g('Y',V(yw,ym-s*.35,C)+[f.stem(yw/2,0,ym+10,False)],'d','d')
        g('Z',Z(Ew*1.02,C),'o','o')
        # rakamlar
        d=O*1.02; c2=d/2; rd=d/2-h
        g('0',[f.ring(0,d*1.04,-ov,C+ov)],'r','r')
        g('1',[f.stem(190+h,0,C,False),f.dg((0,C*.72),(190+h,C-q*.2),C*.60,C,1).intersection(box(0,C*.6,190+h,C))],'o','s')
        ry2=C*.285; cy2=C+ov-q-ry2; rx2=rd*.97; T=(c2+rx2*.80,cy2-ry2*.82)
        P,dr=f.edge((0,v),T,1); Q=(P[0]+(T[0]-P[0])*.55,P[1]+(T[1]-P[1])*.55)
        B=[(c2+rx2,cy2),(c2+rx2,cy2-ry2*.60),(Q[0]+(T[0]-Q[0])*.72,Q[1]+(T[1]-Q[1])*.72),Q]
        bz=[tuple(sum(w*b[i] for w,b in zip(((1-k)**3,3*k*(1-k)**2,3*k*k*(1-k),k**3),B)) for i in (0,1)) for k in [j/40 for j in range(41)]]
        two=f.st(f.arc(c2,cy2,rx2,ry2,165,0,2.2,2.2)+bz[1:]+[(P[0]-dr[0]*3*s,P[1]-dr[1]*3*s)])
        g('2',[two.intersection(box(0,0,3000,3000)),f.bar(0,d*.97,q)],'o','o')
        m3=C*.53
        g('3',[f.st(f.arc(c2-6,(C+ov-q+m3)/2,rd*.92,(C+ov-q-m3)/2,150,-90,2.2,2.2)+[(c2*.72,m3)]),f.st([(c2*.72,m3)]+f.arc(c2-6,(m3-ov+q)/2,rd,(m3+ov-q)/2,90,-152,2.2,2.2))],'o','r')
        fw=d*1.10; y4=C*.21; T=(fw*.74-h*.2,C); P,dr=f.edge((0,y4+q),T,1)
        g('4',[f.stem(fw*.74,0,C,False),f.bar(0,fw,y4),f.st([(P[0]-dr[0]*3*s,P[1]-dr[1]*3*s),(T[0]+dr[0]*3*s,T[1]+dr[1]*3*s)]).intersection(box(0,y4-q,fw*.74+h,C))],'d','d')
        b5=C*.61
        # Gövde, karnın iç kenarının ona değdiği yükseklikte biter
        x5=d*.10+2*h; bowl=f.st(f.arc(c2-6,(b5-ov)/2,rd,(b5+ov)/2-q,176,-150,2.2,2.2)).difference(box(-500,(b5-ov)/2,x5,3000))
        e5=bowl.intersection(box(x5,b5/2,x5+1,3000)).bounds[1]
        g('5',[f.bar(d*.13,d*.90,C-q),Polygon([(d*.13,C),(d*.13+2*h,C),(x5,e5),(d*.10,e5)]),bowl.union(box(x5-2,e5,x5+1,bowl.intersection(box(x5,b5/2,x5+1,3000)).bounds[3]))],'o','r')
        r6=C*.62
        six=[f.ring(0,d,-ov,r6,nt=2.2,nb=2.2 if N!='Kemer' else 3),f.st(f.arc(d*.98,r6/2-ov/2,d*.98-h,C-q-r6/2+ov/2,180,112,2.1,2.1))]
        if N=='Kemer': six=[f.ring(0,d,0,r6,nt=2.2,nb=3.4),f.st([(h,r6/2)]+f.arc(h+190,C-q-190,190,190,180,90)+[(d*.84,C-q)])]
        g('6',six,'r','r')
        nine=AF.rotate(U(six),180,origin=(d/2,C/2)); g('9',[nine],'r','r')
        w7=d*.96; P,dr=f.edge((w7,C-v),(d*.26,0),1)
        g('7',[f.bar(0,w7,C-q),f.st([(P[0]-dr[0]*4*s,P[1]-dr[1]*4*s),(P[0]+dr[0]*3000,P[1]+dr[1]*3000)]).intersection(box(0,0,w7,C))],'o','d')
        g('8',[f.ring(d*.05,d*.95,m3-q,C+ov,nt=2.2,nb=2.2),f.ring(0,d,-ov,m3+q,nt=2.2,nb=2.2 if N!='Kemer' else 3)],'r','r')
        # noktalama
        P=lambda x,y:f.dot(x,y,1.2); w=s*.6
        cm=Polygon([(0,s*1.2),(s*1.2,s*1.2),(s*.75,-s*.95),(s*.05,-s*.95)])
        g('.',[P(w,0)],'p','p'); g(',',[cm],'p','p'); g(':',[P(w,0),P(w,X-s*1.3)],'p','p'); g(';',[cm,P(w,X-s*1.3)],'p','p')
        g('…',[P(w,0),P(w+210,0),P(w+420,0)],'p','p'); g('·',[P(w,C*.36)],'p','p'); g('•',[f.dot(s,C*.32,2)],'p','p')
        g('!',[P(w,0),f.stem(w,200,C)],'s','s')
        g('?',[P(c2*.86,0),f.st(f.arc(c2*.86,C+ov-q-C*.24,rd*.84,C*.24,165,-70,2.2,2.2)+[(c2*.86,200)])],'o','o')
        g('-',[f.bar(0,250,X*.5)],'p','p'); g('–',[f.bar(0,430,X*.5)],'p','p'); g('—',[f.bar(0,760,X*.5)],'p','p')
        ap=AF.translate(cm,0,C-s*1.2); ql=AF.rotate(ap,180,origin='center')
        tk=box(0,C-235,s*.9,C)
        g('’',[ap],'p','p'); g('‘',[ql],'p','p'); g('”',[ap,AF.translate(ap,s*1.75,0)],'p','p'); g('“',[ql,AF.translate(ql,s*1.75,0)],'p','p')
        g("'",[tk],'p','p'); g('"',[tk,AF.translate(tk,s*1.7,0)],'p','p')
        par=f.st(f.arc(260,C*.44,260-h,C*.62,130,230,2,2)); g('(',[par],'r','o'); g(')',[AF.scale(par,-1,1,origin=(0,0))],'o','r')
        g('/',[f.dg((0,-80),(290,C+30),-80,C+30)],'d','d')
        g('+',[f.bar(0,460,X*.55),box(230-h,X*.55-230,230+h,X*.55+230)],'o','o'); g('=',[f.bar(0,440,X*.75),f.bar(0,440,X*.35)],'o','o')
        dgc=AF.scale(f.ring(0,270,0,270,nt=2,nb=2),1,1); g('°',[AF.translate(dgc,0,C-270)],'p','p')
        sm=AF.scale(f.ring(0,d,-ov,C+ov),.56,.50,origin=(0,0)); g('%',[AF.translate(sm,0,C*.5),AF.translate(sm,430,0),f.dg((170,0),(560,C),0,C,.8)],'r','r')
        def bz(p0,p1,p2,p3,n=24): return [tuple((1-t)**3*a+3*t*(1-t)**2*b+3*t*t*(1-t)*c+t**3*d_ for a,b,c,d_ in zip(p0,p1,p2,p3)) for t in [i/n for i in range(n+1)]]
        T_=C-q; am=[(505,0),(158,470)]+bz((158,470),(95,560),(135,T_),(245,T_))+bz((245,T_),(365,T_),(385,535),(285,470))+[(150,385)]+bz((150,385),(h-5,300),(h-5,q),(225,q))+bz((225,q),(365,q),(455,140),(462,345))
        g('&',[f.st(am,.94).intersection(box(-50,0,900,C+9))],'r','o')
        g('#',[f.dg((120,0),(200,C),0,C,.82),f.dg((320,0),(400,C),0,C,.82),f.bar(0,500,C*.33),f.bar(20,520,C*.67)],'o','o')
        ast=[f.st([(130-115*math.cos(a),C-120-115*math.sin(a)),(130+115*math.cos(a),C-120+115*math.sin(a))],.8) for a in (math.pi/2,math.pi/6,-math.pi/6)]
        g('*',ast,'p','p'); g('×',[f.dg((60,X*.2),(380,X*.9),X*.2,X*.9),f.dg((60,X*.9),(380,X*.2),X*.2,X*.9)],'o','o'); g('_',[f.bar(0,460,-60)],'p','p')
        aw_=760; at=f.st(f.arc(aw_/2,250,aw_/2-h*.8,390-q,-52,-360+38 if 0 else 300,2.1,2.1)[:0] or f.arc(aw_/2,250,aw_/2-h*.8,390-q,0,310,2.1,2.1),.8)
        g('@',[at,AF.translate(AF.scale(f.bowl(0,O,1),.68,.72,origin=(0,0)),205,65),f.st([(205+O*.68-h*.7,430),(205+O*.68-h*.7,170)]+f.arc((205+O*.68-h*.7+aw_-h*.8)/2,170,(aw_-h*.8-205-O*.68+h*.7)/2,95,180,360,2,2)+[(aw_-h*.8,250)],.75)],'r','r')
        # vurgular
        def up(ch,base,acc,cap):
            p,l,r=G[base]; b=p.bounds; c=(b[0]+b[2])/2; y=(C if cap else X)+(72 if not cap else 55)
            if base in 'aıȷ' and base=='a': c-=h*.4
            k=.84
            if acc=='di': m=[f.dot(c-s*.95-18,y,1.05),f.dot(c+s*.95+18,y,1.05)]
            elif acc=='dot': m=[f.dot(c,y+ (8 if not cap else 0))]
            elif acc=='br': m=[f.st(f.arc(c,y+146,128,128-q*k,192,348,2.1,2.1),k)]
            elif acc=='ci': m=[f.st([(c-125,y+8),(c,y+118),(c+125,y+8)],k)]
            elif acc=='ac': m=[f.st([(c-50,y),(c+75,y+140)],k)]
            elif acc=='gr': m=[f.st([(c+50,y),(c-75,y+140)],k)]
            elif acc=='ti': m=[f.st([(c-150+i*10,y+62+34*math.sin(i/30*2*math.pi)) for i in range(31)],k)]
            elif acc=='ri': m=[AF.translate(AF.scale(f.ring(0,280,0,280,nt=2,nb=2),.75,.75,origin=(0,0)),c-105,y-12)]
            else:
                a=[(c+6,20)]+[(c+6,-52)]+f.arc(c-2,-112,72,60,75,-110,2,2)+[(c-80,-172)]
                m=[f.st(a,.74)]
            G[ch]=(U([p]+m),l,r)
        for ch,b,a in [('ç','c','ce'),('ş','s','ce'),('Ç','C','ce'),('Ş','S','ce'),('ğ','g','br'),('Ğ','G','br'),('ö','o','di'),('Ö','O','di'),('ü','u','di'),('Ü','U','di'),('İ','I','dot'),
            ('â','a','ci'),('Â','A','ci'),('î','ı','ci'),('Î','I','ci'),('û','u','ci'),('Û','U','ci'),('é','e','ac'),('É','E','ac'),('è','e','gr'),('È','E','gr'),('ê','e','ci'),('ë','e','di'),('á','a','ac'),('à','a','gr'),('ä','a','di'),('Ä','A','di'),('å','a','ri'),('ã','a','ti'),('í','ı','ac'),('ï','ı','di'),('ó','o','ac'),('ò','o','gr'),('ô','o','ci'),('õ','o','ti'),('ú','u','ac'),('ù','u','gr'),('ñ','n','ti'),('Á','A','ac'),('Ó','O','ac')]:
            up(ch,b,a,b.isupper())
        return G
def prof(p,right):
    r=[]
    for y in range(-180,740,20):
        i=p.intersection(box(-500,y,3000,y+20)); r.append(None if i.is_empty else (i.bounds[2] if right else i.bounds[0]))
    return r
def build(name,wname,w,s,out):
    f=F(style(name),s); G=f.glyphs(); sb=78-(s-80)*.42
    cl={'s':1,'r':.60,'o':.52,'d':.16,'t':.26,'p':.85}
    names={c:'uni%04X'%ord(c) for c in G}; order=['.notdef','space']+[names[c] for c in G]
    gl={};mt={};pl={};pr={}
    pen=TTGlyphPen(None); gl['.notdef']=pen.glyph(); mt['.notdef']=(500,0); gl['space']=TTGlyphPen(None).glyph(); mt['space']=(500,0)
    for c,(p,l,r) in G.items():
        b=p.bounds
        if c.isdigit(): l,r=('o','s') if c=='1' else ('r','r')
        L=sb*cl[l]; R=sb*cl[r]
        if c in 'Şşçğ' or c in 'âîûıïí': b=G[{'Ş':'S','ş':'s','ç':'c','ğ':'g'}.get(c,c)][0].bounds
        p=AF.translate(p,L-b[0],0).simplify(.35); adv=b[2]-b[0]+L+R
        if c.isdigit() and 0: adv=0
        pen=TTGlyphPen(None)
        for q in (p.geoms if hasattr(p,'geoms') else [p]):
            if q.geom_type!='Polygon' or q.area<30: continue
            for ring,cw in [(q.exterior,True)]+[(i,False) for i in q.interiors]:
                pts=list(ring.coords)[:-1]
                if ring.is_ccw==cw: pts=pts[::-1]
                pen.moveTo(tuple(round(v*2) for v in pts[0])); [pen.lineTo(tuple(round(v*2) for v in a)) for a in pts[1:]]; pen.closePath()
        n=names[c]; gl[n]=pen.glyph(); mt[n]=(round(adv*2),0)
        if c.isalpha() or c in ".,’'-": pl[c]=prof(p,False); pr[c]=[None if v is None else adv-v for v in prof(p,True)]
    cap=130
    def gap(a,b):
        t=n=0
        for u,v in zip(pr[a],pl[b]):
            if u is None and v is None: continue
            t+=min((cap if u is None else u)+(cap if v is None else v),cap*1.5); n+=1
        return t/max(n,1)
    def near(a,b): return min([u+v for i,(u,v0) in enumerate(zip(pr[a],pl[b])) if u is not None for j in (-1,0,1) if 0<=i+j<len(pl[b]) for v in [pl[b][i+j]] if v is not None] or [150])
    ref=gap('n','o'); fea='feature kern {\n'
    for a in pr:
        for b in pl:
            if a.islower() and b.isupper(): continue
            k=-(gap(a,b)-ref-8)*.62; k=max(-95,min(0,k)); k=max(k,-(near(a,b)-sb*.62)) if k<0 else k
            if k<-9: fea+=f'pos {names[a]} {names[b]} {round(k*2)};\n'
    fea+='} kern;'
    fb=FontBuilder(2000,isTTF=True); fb.setupGlyphOrder(order); cm={ord(c):n for c,n in names.items()}; cm[32]=cm[0xA0]='space'; fb.setupCharacterMap(cm)
    fb.setupGlyf(gl); 
    for n in mt: mt[n]=(mt[n][0],getattr(fb.font['glyf'][n],'xMin',0) or 0)
    fb.setupHorizontalMetrics(mt); fb.setupHorizontalHeader(ascent=1900,descent=-500)
    fam='Suare '+name; fb.setupNameTable({'familyName':fam,'styleName':wname,'fullName':fam+' '+wname,'psName':fam.replace(' ','')+'-'+wname,'uniqueFontIdentifier':fam+wname})
    fb.setupOS2(sTypoAscender=1900,sTypoDescender=-500,sTypoLineGap=0,usWinAscent=1950,usWinDescent=520,usWeightClass=w,sxHeight=X*2,sCapHeight=C*2); fb.setupPost()
    addOpenTypeFeaturesFromString(fb.font,fea); fb.save(out)
if __name__=='__main__':
    for n in sys.argv[1:] or ['Perde','Kemer','Isik']:
        for wn,w,s in [('Medium',500,84),('Semibold',600,98),('Bold',700,113)]: build(n,wn,w,s,f'{n.lower()}_{wn.lower()}.ttf')

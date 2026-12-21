def levels(w):
    code=w.get('code')
    mm=max(0,w.get('mm') or 0)
    snow=code in (71,73,75,77,85,86)
    wet=not snow and (w.get('wetNow') or mm>=.2 or code in (51,53,55,56,57,61,63,65,66,67,80,81,82,95,96,99))
    rain=0
    if wet:
        rain=3 if mm>=4 or code in (65,82) else 2 if mm>=1 or code in (55,63,81) else 1
    clouds=w.get('clouds')
    if clouds is None: clouds={0:0,1:25,2:55}.get(code,90)
    clouds=max(80 if wet else 0,min(100,clouds))
    wind=w.get('wind') or 0
    gust=w.get('gust') or 0
    breeze=2 if wind>=25 or gust>=45 else 1 if wind>=15 or gust>=30 else 0
    return clouds,rain,breeze

def environment(w,layer,draw,svg,tr,anim,group,path,line,val):
    import math
    clouds,rain,breeze=levels(w)
    sky=list(svg)
    base=[draw(sky[1]),draw(sky[2])]
    if clouds<75 and w.get('daylight') is not False:
        base.append(draw('sun'))
    else:
        base.append(path('M158 51A26 26 0 1 1 210 51A26 26 0 1 1 158 51Z',
                         '#aaa5e1' if rain else '#c9c6e2'))
    layer('Décor · ciel',*base)
    if clouds>=15:
        shape='M-23 0C-34 0 -33 -14 -22 -15C-20 -30 1 -31 5 -18C13 -23 21 -17 21 -11C33 -11 33 0 23 0Z'
        for i,(x,y,size) in enumerate([(191,63,78+clouds*.28),(51,53,70),(207,86,54)]):
            if clouds<[15,48,75][i]:continue
            def pos(t):
                return [round(x+(4+breeze*2)*math.cos(math.pi*t/30+i*1.6),3),y]
            col=(['#8581c6','#a29fd9','#c5c2ea'] if rain else ['#bab5e6','#d1cdf2','#ddd9fa'])[i]
            layer('Nuage '+str(i+1),group([path(shape,col)],tr(p=anim(pos,5),s=size)))
    layer('Décor · ville',draw(sky[4]),draw(sky[5]))
    # Déplacement entre deux positions invisibles. Le raccord est décalé par motif.
    def sweep(item,x,y,dx,dy,period,offset,alpha):
        def keys(a,b):
            times=sorted({0,60}|{t for t in range(61) if (t+offset)%period in (0,1,3,period-3)})
            k=[]
            for t in times:
                u=(t+offset)%period
                end=period if u==0 and t else u
                def sample(v):
                    if a is None:return [round(alpha*max(0,min(1,(v-1)/2,(period-v)/3)),3)]
                    return [round(p+d*v/period,3) for p,d in zip(a,b)]
                if k:k[-1]['e']=sample(end)
                k.append(dict(t=t,s=sample(u),i={'x':[.667],'y':[.667]},o={'x':[.333],'y':[.333]}))
                if u==0 and t and a is not None:
                    # Une image transparente pour revenir au départ.
                    k[-1]['s']=sample(period)
            return dict(a=1,k=k)
        T=tr(p=keys([x,y],[dx,dy]))
        T['o']=keys(None,None)
        return group([item],T)
    if breeze:
        marks=[]
        for i,(x,y) in enumerate([(41,70),(65,60),(216,101),(78,45),(202,32)]):
            if i>=2 and breeze==1:break
            stroke='M-15 0H9C19 0 18 -11 11 -9Q8 -8 9 -5' if i in (0,2) else 'M-12 0H12'
            marks.append(sweep(line(stroke,'#7366ca',2.2),x+12,y,-24-8*breeze,0,30 if breeze==2 else 60,(i*11+4)%30,83))
        layer('Vent · filets',*marks)
    if rain:
        drops=[]
        for i in range([0,13,22,32][rain]):
            x=35+(i*73)%202
            y=10+(i*37)%86
            dy=55+rain*7
            dx=-dy*(.18+.13*breeze)
            length=7+rain*1.5
            drops.append(sweep(line('M0 0l%.2f %.2f'%(dx*length/dy,length),'#5485e5',1.8 if i%2 else 2.3),x,y,dx,dy,[0,30,20,15][rain],i*7+2,82 if i%2 else 100))
        layer('Pluie · gouttes',*drops)

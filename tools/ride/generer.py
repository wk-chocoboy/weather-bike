from ciel import environment
"""Export de tenues à partir des identifiants Gear de Bike Weather."""
from pathlib import Path
ROOT=Path(__file__).resolve().parent
import json,cmath,math,xml.etree.ElementTree as ET
from svgpathtools import parse_path,Arc,QuadraticBezier,CubicBezier
svg=ET.parse(ROOT/'ride_dry.svg').getroot()
ids={x.get('id'):x for x in svg.iter()}
def xy(z):return [round(z.real,4),round(z.imag,4)]
def val(x):return dict(a=0,k=x)
def anim(f,step=2):
 k=[]
 for t in range(0,61,step):
  x=f(t)
  v=x if isinstance(x,list) else [round(x,5)]
  if k:k[-1]['e']=v
  k.append(dict(t=t,s=v,i=dict(x=[.667],y=[.667]),o=dict(x=[.333],y=[.333])))
 return dict(a=1,k=k)
def tr(a=0,p=None,r=0,s=100):
 if p is None:p=xy(a)
 return dict(ty='tr',a=val(xy(a)),p=p if isinstance(p,dict) else val(p),r=r if isinstance(r,dict) else val(r),s=val([s,s]),o=val(100),sk=val(0),sa=val(0))
def group(items,T=None,name='Forme'):
 return dict(ty='gr',nm=name,it=items[::-1]+[T or tr()])
def shape(path):
 v=[xy(path[0].start)]; i=[[0,0]];o=[]
 for seg in path:
  for b in (seg.as_cubic_curves(4) if isinstance(seg,Arc) else [seg]):
   u=w=0
   if isinstance(b,QuadraticBezier):u=(b.control-b.start)*2/3;w=(b.control-b.end)*2/3
   if isinstance(b,CubicBezier):u=b.control1-b.start;w=b.control2-b.end
   v.append(xy(b.end));i.append(xy(w));o.append(xy(u))
 c=v[-1]==v[0]
 if c:v.pop();i[0]=i.pop()
 else:o.append([0,0])
 return dict(ty='sh',ks=val(dict(v=v,i=i,o=o,c=c)))
def draw(x,style={},T=None):
 if type(x)==str:x=ids[x]
 d={**style,**x.attrib};tag=x.tag.split('}')[-1]
 if tag=='g':return group([draw(y,d) for y in x],T,x.get('id','Groupe'))
 if tag=='path':items=[shape(z) for z in parse_path(d['d']).continuous_subpaths()]
 else:items=[dict(ty='el',p=val([float(d[k]) for k in ['cx','cy']]),s=val([2*float(d.get('r') or d[k]) for k in ['rx','ry']]),d=1)]
 for prop in ['fill','stroke']:
  color=d.get(prop,'none')
  if color=='none':continue
  if len(color)==4:color='#'+''.join(c*2 for c in color[1:])
  pen=dict(c=val([round(int(color[j:j+2],16)/255,6) for j in (1,3,5)]+[1]),o=val(100*float(d.get('opacity',1))))
  items.insert(0,dict(ty='st',w=val(float(d.get('stroke-width',1))),lc=2,lj=2,**pen) if prop=='stroke' else dict(ty='fl',r=1,**pen))
 return group(items,T,x.get('id','Tracé'))
def path(d,c):return draw(ET.Element('path',d=d,fill=c))
def line(d,c,w):
 return draw(ET.Element('path',d=d,stroke=c,**{'stroke-width':str(w)}))

def outfit(wear):
 tops={'LIGHT','LONG','WINTER'}
 bottoms={'PANTS','TIGHTS','SHORTS'}
 unknown=wear-tops-bottoms-{'RAIN','SHELL','ARM','LEG','THERMAL','BASE'}
 if unknown:raise ValueError(f'Pièces non gérées : {unknown}')
 if len(wear&tops)!=1 or len(wear&bottoms)!=1:raise ValueError('Choisir un haut et un bas')
 if {'BASE','THERMAL'}<=wear or ('ARM' in wear and 'LIGHT' not in wear) or ('LEG' in wear and 'SHORTS' not in wear):
  raise ValueError('Superposition incompatible')
 return 'RAIN' if 'RAIN' in wear else 'SHELL' if 'SHELL' in wear else next(iter(wear&tops)),next(iter(wear&bottoms))

def lower(thigh,calf,near,color,bottom,wear):
 if bottom=='PANTS':return thigh,calf
 skin='#ff966f' if near else '#c86756'
 if bottom=='TIGHTS':
  fabric='#302754' if near else '#514784'
  thigh=path('M0 -14Q24 -13 44 -9A9 9 0 0 1 44 9L0 14A14 14 0 0 1 0 -14Z',fabric)
  calf=group([path('M0 -9Q17 -10 41 -5L41 5Q17 5 0 9A9 9 0 0 1 0 -9Z',fabric),path('M32 -6.5L35 -6L35 5.3L32 5.6Z','#b6aaff')])
  return thigh,calf
 limb=skin if 'LEG' not in wear else ('#524397' if near else '#39345e')
 # Le genou commun appartient aux deux segments dans leurs repères locaux.
 thigh=group([path('M20 -11L44 -8.7A8.7 8.7 0 0 1 44 8.7L20 11Z',limb),
              path('M0 -14Q14 -14 28 -12L28 12L0 14A14 14 0 0 1 0 -14Z',color),
              path('M24 -12.6L27 -12.2V12.2L24 12.6Z','#6853d3' if near else '#5f559d')],name='SHORTS')
 calf=path('M0 -8.7Q16 -10 41 -5.3L41 5.3Q17 5 0 8.7A8.7 8.7 0 0 1 0 -8.7Z',limb)
 return thigh,calf

def upper(top,wear,layer,sway):
 c={'LIGHT':'#fc6448','LONG':'#fc6448','WINTER':'#633f9f','RAIN':'#4166d5','SHELL':'#008e92'}[top]
 body=[path(ids['jacket'].get('d'),c),draw('jacket_shadow')]
 arm=[line('M122 50l11 23 30 6',c,13),line('M152 73l-1 8','#fff',3.5)]
 if top=='LIGHT':
  arm=[line('M122 50l11 23 30 6','#ff966f' if 'ARM' not in wear else '#524397',10.5),
       path('M115 53Q115 43 127 46L135 60L121 67Z',c),
       path('M120 64L133 57L135 60L121 67Z','#ffcb62')]
 if top in ('SHELL','RAIN'):
  body=[path('M66 76Q76 56 113 40L119 31L138 45L107 89Z',c),
        path('M66 76L109 64L107 89Z','#096578'),
        path('M114 40Q96 44 96 53L121 45Z','#095876'),
        line('M74 70L108 81','#9bf5d4',2.8)]
  arm=[line('M122 50L133 73L159 78',c,15),line('M150 70L147 82','#9bf5d4',4)]
 if top=='RAIN':
  body=[path('M65 77Q76 56 113 40L119 31L138 45L107 89Z',c),path('M114 40Q96 44 96 53L121 45Z','#29469d'),line('M74 70L108 81','#bbdaff',2.8)]
  arm=[line('M122 50L133 73L159 78',c,15),line('M150 70L147 82','#fff',4)]
 if top=='WINTER':
  body.extend([path('M114 40L122 31L139 44L131 55Z','#433176'),path('M70 73L104 84L107 80L73 69Z','#392e6c')])
  arm=[line('M122 50L133 73L159 78',c,14),line('M137 67L134 79','#ffb754',5),line('M153 72L151 84','#392e6c',6)]
 body.append(line('M92 59l6 9','#fff',3.5))
 layer('Cycliste · buste',group([draw('ponytail',T=tr(134+28j,r=anim(lambda t:3*math.sin(t*math.pi/15-.6)))),draw('head_and_helmet'),group(body,name=top)],tr(90+77j,r=anim(sway))))
 layer('Bras et gant',group(arm,name=top),draw('glove'))
def generate(name,wear,weather):
 top,bottom=outfit(wear)
 layers=[]
 scale=582/202
 def layer(name,*items):
  ks=tr(p=[(723-245*scale)/2,0],s=scale*100);del ks['ty']
  layers.insert(0,dict(nm=name,ind=len(layers)+1,ty=4,ks=ks,shapes=list(items[::-1]),ip=0,op=60,st=0,sr=1,ao=0,bm=0,ddd=0))
 environment(weather,layer,draw,svg,tr,anim,group,path,line,val)
 ink='#1c1d34'
 for x,key in [(59,'rear'),(190,'front')]:
  wheel=ids[key+'_wheel']
  layer('Roue '+('arrière' if x==59 else 'avant'),draw(wheel[0],dict(stroke=ink)),draw(wheel[1],dict(stroke=ink),tr(59+148j,[x,148],anim(lambda t:t*12,60))))
 def rot(deg):return cmath.rect(1,math.radians(deg))
 def angle(z):return math.degrees(cmath.phase(z))
 C=108+150j
 H=89+86j
 def leg(near):
  name='proche' if near else 'éloignée'
  color='#17192f' if near else '#474176'
  def phase(t):return 91+6*t+(0 if near else 180)
  def pedal(t):return C+20.5*rot(phase(t))
  def tilt(t):return 5-10*math.sin(math.radians(phase(t)-35))
  def ankle(t):return pedal(t)+(-5-10j)*rot(tilt(t))
  def knee(t):
   z=ankle(t)-H
   h=(abs(z)**2+44**2-41**2)/(2*abs(z))
   return H+z/abs(z)*(h-1j*math.sqrt(44**2-h**2))
  def part(item,anchor,point,deg):
   return group([item],tr(anchor,anim(lambda t:xy(point(t)),1),anim(deg,1)))
  crank=draw(ET.Element('path',d='M0 0H20.5',stroke=ink,**{'stroke-width':'3.3'}))
  layer('Manivelle '+name,group([crank],tr(0,xy(C),anim(phase,60))))
  thigh=path('M0 -14 Q21 -14 44 -10 A10 10 0 0 1 44 10 L0 14 A14 14 0 0 1 0 -14Z',color)
  calf=path('M0 -10 Q18 -11 41 -5.6 L41 5.6 Q20 6 0 10 A10 10 0 0 1 0 -10Z',color)
  thigh,calf=lower(thigh,calf,near,color,bottom,wear)
  shoe=group([draw('sock'),draw('near_shoe')]) if near else group([path('M118 131L128 131L129 139H117Z',color),path('M118 140H142V143H118Z',ink),draw('far_shoe')])
  layer('Jambe '+name,part(thigh,0,lambda t:H,lambda t:angle(knee(t)-H)),part(calf,0,knee,lambda t:angle(ankle(t)-knee(t))),part(shoe,112+174j if near else 128+144j,pedal,tilt))
 leg(False)
 layer('Vélo et sac',*[draw(x,dict(stroke=ink)) for x in list(ids['bike'])[2:]],draw('bag'))
 leg(True)
 def sway(t):return .85*math.sin(t*math.pi/15)
 upper(top,wear,layer,sway)
 return dict(v='5.9.6',nm='Bike Weather · '+name,w=723,h=582,fr=30,ip=0,op=60,ddd=0,assets=[],layers=layers)

# Fragments JSON ordonnés du premier plan au fond. Les indices restent
# indépendants du nombre de calques météo et aucune forme ne dépend d'un parent.
def export():
    out = ROOT.parents[1] / 'src/main/assets/ride'
    out.mkdir(parents=True, exist_ok=True)
    def save(key, parts, start):
        for i, part in enumerate(parts):
            part['ind'] = start+i
        (out / (key+'.json')).write_text(json.dumps(parts, separators=(',',':'))+'\n')

    def scene(pieces='LONG PANTS', **weather):
        return generate('Bike Weather',set(pieces.split()),weather)['layers']

    for top in ['LIGHT','LIGHT ARM','LONG','WINTER','LONG RAIN','LONG SHELL']:
        key = top.split()[-1]
        save(key,scene(top+' PANTS')[:2],1)
    for lower in ['SHORTS','SHORTS LEG','PANTS','TIGHTS','RAIN_PANTS']:
        parts = scene('LONG '+('PANTS' if lower=='RAIN_PANTS' else lower))
        if lower=='RAIN_PANTS':
            for part in (parts[2],parts[5]):
                # Élargir le tissu perpendiculairement aux segments articulés.
                for segment in part['shapes'][1:]:
                    segment['it'][-1]['s']=val([100,119])
        save(lower.split()[-1],parts[2:9],3)
    for wind in range(3):
        for rain in range(4):
            parts=scene(wind=[0,17,28][wind],mm=[0,.5,2,5][rain],clouds=90)
            effects=[p for p in parts if p['nm'].startswith(('Pluie','Vent'))]
            save(f'fx_{wind}_{rain}',effects,10)
        for sky,cover in enumerate([0,25,55,90,90,0]):
            parts=scene(wind=[0,17,28][wind],mm=int(sky==4),clouds=cover,daylight=sky!=5)
            city=next(i for i,p in enumerate(parts) if p['nm']=='Décor · ville')
            save(f'sky_{wind}_{sky}',parts[city:],12)

if __name__=='__main__':
    export()

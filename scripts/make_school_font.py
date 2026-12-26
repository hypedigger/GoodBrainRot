from fontTools.ttLib import TTFont
from fontTools.pens.ttGlyphPen import TTGlyphPen
from fontTools.pens.recordingPen import DecomposingRecordingPen
import sys,copy
src,dst,family=sys.argv[1:4]
f=TTFont(src); cm=f.getBestCmap(); g=f['glyf']; h=f['hmtx']
d=g[cm[ord('d')]]; print('d',d.numberOfContours, list(d.coordinates), d.endPtsOfContours)
xh=f['OS/2'].sxHeight
top=max(y for x,y in d.coordinates)
new=copy.deepcopy(d); c=new.coordinates
for i,(x,y) in enumerate(c):
    if y>xh+60: c[i]=(x,y-(top-xh))
new.recalcBounds(g); an=cm[ord('a')]; g[an]=new; adv=h[cm[ord('d')]]; h[an]=(adv[0],new.xMin)
if ord('а') in cm: g[cm[ord('а')]]=copy.deepcopy(new); h[cm[ord('а')]]=(adv[0],new.xMin)
# accents : composites sur le nouveau a
oldw=None
for ch in 'àâäáãå':
    n=cm.get(ord(ch)); 
    if not n: continue
    G=g[n]; print(ch,n,G.isComposite(), [(k.glyphName,k.x,k.y) for k in G.components] if G.isComposite() else '')
pen=TTGlyphPen(None); pen.moveTo((65,710)); pen.lineTo((178,710)); pen.qCurveTo((188,710),(188,700)); pen.lineTo((188,178)); pen.qCurveTo((188,112),(246,112)); pen.lineTo((264,112)); pen.qCurveTo((274,112),(274,102)); pen.lineTo((274,10)); pen.qCurveTo((274,0),(264,0)); pen.lineTo((222,0)); pen.qCurveTo((55,0),(55,168)); pen.lineTo((55,700)); pen.qCurveTo((55,710),(65,710)); pen.closePath()
n=cm[ord('l')]; g[n]=pen.glyph(); g[n].recalcBounds(g); h[n]=(300,55)
for r in f['name'].names:
    if r.nameID in (1,4,16): r.string=family
    if r.nameID in (3,6): r.string=family.replace(' ','')+'-Medium'
for t in ('GPOS','GSUB','DSIG','kern'):
    if t in f: del f[t]
f.save(dst)

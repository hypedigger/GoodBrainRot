"""Pictures of the magic mirror's animals, made on the PC from the app's own shapes and shaders (WebGL in a headless Chrome).

  mkdir .tmp/beasts ; gradlew :app:testDebugUnitTest --tests "*BeastTest*"     writes .tmp/beasts/data.js
  python scripts/render_beasts.py sheet     one contact sheet per animal, in .tmp/beasts/
  python scripts/render_beasts.py icons     the chooser's pictures, in app/src/main/res/drawable-nodpi/mirror_*.webp
"""
import base64, io, pathlib, re, subprocess, sys
from PIL import Image

ROOT = pathlib.Path(__file__).resolve().parent.parent; DIR = ROOT / ".tmp" / "beasts"
CHROME = next(p for p in (r"C:\Program Files\Google\Chrome\Application\chrome.exe", r"C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe") if pathlib.Path(p).exists())
PAGE = r"""<!DOCTYPE html><meta charset="utf-8"><body><script src="data.js"></script><script>
const N=%d, WHOLE=%s, POSE=%s, BACK=%s;
const cv=document.createElement('canvas'); cv.width=cv.height=N; const gl=cv.getContext('webgl',{alpha:true,antialias:true,preserveDrawingBuffer:true,premultipliedAlpha:true});
const say=t=>{const p=document.createElement('p'); p.className='log'; p.textContent=t; document.body.append(p)};
function sh(t,s){const x=gl.createShader(t); gl.shaderSource(x,s); gl.compileShader(x); if(!gl.getShaderParameter(x,gl.COMPILE_STATUS)) say(gl.getShaderInfoLog(x)); return x}
const P=gl.createProgram(); gl.attachShader(P,sh(gl.VERTEX_SHADER,VERT)); gl.attachShader(P,sh(gl.FRAGMENT_SHADER,FRAG)); ['aP','aN','aX'].forEach((n,i)=>gl.bindAttribLocation(P,i,n)); gl.linkProgram(P); if(!gl.getProgramParameter(P,gl.LINK_STATUS)) say(gl.getProgramInfoLog(P)); gl.useProgram(P);
const U=n=>gl.getUniformLocation(P,n), bytes=s=>Uint8Array.from(atob(s),c=>c.charCodeAt(0)), buf={};
function mesh(n){ if(!buf[n]){const v=gl.createBuffer(),i=gl.createBuffer(),b=bytes(MESH[n][1]); gl.bindBuffer(gl.ARRAY_BUFFER,v); gl.bufferData(gl.ARRAY_BUFFER,bytes(MESH[n][0]),gl.STATIC_DRAW); gl.bindBuffer(gl.ELEMENT_ARRAY_BUFFER,i); gl.bufferData(gl.ELEMENT_ARRAY_BUFFER,b,gl.STATIC_DRAW); buf[n]=[v,i,b.length/2]} return buf[n]}
const sub=(a,b)=>a.map((x,i)=>x-b[i]), dot=(a,b)=>a.reduce((s,x,i)=>s+x*b[i],0), unit=a=>{const l=Math.hypot(...a);return a.map(x=>x/l)}, cross=(a,b)=>[a[1]*b[2]-a[2]*b[1],a[2]*b[0]-a[0]*b[2],a[0]*b[1]-a[1]*b[0]];
function camera(fov,e,t){const f=unit(sub(t,e)),s=unit(cross(f,[0,1,0])),u=cross(s,f),k=1/Math.tan(fov/2),n=0.5,z=40,V=[s[0],u[0],-f[0],0,s[1],u[1],-f[1],0,s[2],u[2],-f[2],0,-dot(s,e),-dot(u,e),dot(f,e),1],Q=[k,0,0,0,0,k,0,0,0,0,(z+n)/(n-z),-1,0,0,2*z*n/(n-z),0],o=[];
 for(let j=0;j<4;j++)for(let i=0;i<4;i++){let r=0;for(let c=0;c<4;c++)r+=Q[c*4+i]*V[j*4+c];o[j*4+i]=r} return o}
for(const S of SCENES){ if(S.whole!==WHOLE||(POSE&&S.pose!==POSE)) continue;
 let tall=S.tall,mid=S.mid,e; if(S.whole){tall=3.62;mid=tall/2-0.08*tall; const d=tall/2/Math.tan(0.2); e=[0,mid+d*0.10,d]} else {const d=tall/2/Math.tan(0.2); e=[-d*0.10,mid+d*0.04,d]}
 gl.viewport(0,0,N,N); gl.enable(gl.DEPTH_TEST); if(BACK) gl.clearColor(0.25,0.24,0.50,1); else gl.clearColor(0,0,0,0); gl.clear(gl.COLOR_BUFFER_BIT|gl.DEPTH_BUFFER_BIT);
 gl.uniformMatrix4fv(U('uVP'),false,camera(0.40,e,[0,mid,0])); gl.uniform3fv(U('uEye'),e); gl.uniform1f(U('uPx'),tall/N*1.25); gl.uniform1f(U('uJaw'),S.jaw); gl.uniform3fv(U('uBrowInk'),S.ink); for(const k in S.u) gl.uniform4fv(U(k),S.u[k]);
 for(const p of S.parts){const b=mesh(p.n); gl.bindBuffer(gl.ARRAY_BUFFER,b[0]); gl.bindBuffer(gl.ELEMENT_ARRAY_BUFFER,b[1]); [[3,0],[3,12],[2,24]].forEach((a,i)=>{gl.enableVertexAttribArray(i); gl.vertexAttribPointer(i,a[0],gl.FLOAT,false,32,a[1])});
  gl.uniformMatrix4fv(U('uM'),false,p.m); gl.uniform4fv(U('uPal'),p.p); gl.uniform4fv(U('uCoat'),p.c); gl.uniform4fv(U('uGrow'),p.g); gl.uniform4fv(U('uSway'),p.s); gl.uniform4fv(U('uCurl'),p.t); gl.uniform1f(U('uFace'),p.f); gl.drawElements(gl.TRIANGLES,b[2],gl.UNSIGNED_SHORT,0)}
 const i=document.createElement('i'); i.id=S.beast+'.'+S.pose; i.textContent=cv.toDataURL('image/png'); document.body.append(i)}
</script>"""

def render(n, whole, pose, back):
    js = lambda v: "null" if v is None else str(v).lower() if isinstance(v, bool) else repr(v)
    page = DIR / "page.html"; page.write_text(PAGE % (n, js(whole), js(pose), js(back)), encoding="utf-8")
    r = subprocess.run([CHROME, "--headless=new", "--no-first-run", "--allow-file-access-from-files", f"--user-data-dir={DIR / 'chrome'}", "--virtual-time-budget=60000", "--timeout=120000", "--dump-dom", page.as_uri()], capture_output=True, text=True, encoding="utf-8")
    for l in re.findall(r'<p class="log">(.*?)</p>', r.stdout, re.S): print("shader:", l)
    return {tuple(k.split(".")): Image.open(io.BytesIO(base64.b64decode(d))).convert("RGBA") for k, d in re.findall(r'<i id="([\w.]+)">data:image/png;base64,([^<]+)</i>', r.stdout)}

if __name__ == "__main__":
    if sys.argv[1] == "icons":
        for (beast, _), im in render(900, False, "ICON", False).items():
            out = ROOT / f"app/src/main/res/drawable-nodpi/mirror_{beast.lower()}.webp"; b = im.getbbox(); k = 196 / max(b[2] - b[0], b[3] - b[1]); im = im.crop(b).resize((round((b[2] - b[0]) * k), round((b[3] - b[1]) * k)), Image.LANCZOS)
            sq = Image.new("RGBA", (200, 200)); sq.paste(im, ((200 - im.width) // 2, (200 - im.height) // 2)); sq.save(out, quality=88, method=6); print(out.name, out.stat().st_size)
    else:
        n = int(sys.argv[2]) if len(sys.argv) > 2 else 460; by = {}
        for (beast, pose), im in render(n, True, None, True).items(): by.setdefault(beast, []).append(im)
        for beast, ims in by.items():
            s = Image.new("RGB", (4 * n, 2 * n)); [s.paste(im.convert("RGB"), (i % 4 * n, i // 4 * n)) for i, im in enumerate(ims)]; s.save(DIR / f"{beast}.jpg", quality=90); print(beast, len(ims))

"""Pictures of the friends at home, made on the PC from the app's own meshes, skeleton and shaders (WebGL 2 in a headless Chrome).

  mkdir .tmp/friends ; write .tmp/friends/shots.txt (see FriendSheetTest) ; gradlew :app:testDebugUnitTest --tests "*FriendSheetTest*"
  python scripts/render_friends.py sheet.jpg [side] [columns]     a contact sheet, in .tmp/friends/
  python scripts/render_friends.py icon                            the choosers' pictures: the shots named dra, ban..., in drawable-nodpi/dino_pick_*.webp
                                                                   (dra dra 28,8,3.15,0.80 1   and   ban ban 18,4,2.1,1.0 1)
"""
import base64, io, pathlib, re, subprocess, sys
import numpy as np
from PIL import Image

ROOT = pathlib.Path(__file__).resolve().parent.parent; DIR = ROOT / ".tmp" / "friends"
CHROME = next(p for p in (r"C:\Program Files\Google\Chrome\Application\chrome.exe", r"C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe") if pathlib.Path(p).exists())
PAGE = r"""<!DOCTYPE html><meta charset="utf-8"><body><script src="data.js"></script><script>
const N=%d, ICON=%s, FOV=%s, BG=%s; const cv=document.createElement('canvas'); cv.width=cv.height=N; const gl=cv.getContext('webgl2',{alpha:true,antialias:true,preserveDrawingBuffer:true,premultipliedAlpha:true});
const say=t=>{const p=document.createElement('p'); p.className='log'; p.textContent=t; document.body.append(p)};
function prog(v,f){const P=gl.createProgram(); for(const [t,s] of [[gl.VERTEX_SHADER,v],[gl.FRAGMENT_SHADER,f]]){const x=gl.createShader(t); gl.shaderSource(x,s); gl.compileShader(x); if(!gl.getShaderParameter(x,gl.COMPILE_STATUS)) say(gl.getShaderInfoLog(x)); gl.attachShader(P,x)} gl.linkProgram(P); if(!gl.getProgramParameter(P,gl.LINK_STATUS)) say(gl.getProgramInfoLog(P)); const l={}; return {P,u:n=>n in l?l[n]:(l[n]=gl.getUniformLocation(P,n))}}
const bytes=s=>Uint8Array.from(atob(s),c=>c.charCodeAt(0)); const up=(t,d)=>{const b=gl.createBuffer(); gl.bindBuffer(t,b); gl.bufferData(t,d,gl.STATIC_DRAW); return b};
const buf=new Map(); const mesh=o=>{if(!buf.has(o)){const i=bytes(o.i); buf.set(o,{v:up(gl.ARRAY_BUFFER,bytes(o.v)),w:o.w?up(gl.ARRAY_BUFFER,bytes(o.w)):null,i:up(gl.ELEMENT_ARRAY_BUFFER,i),n:i.length/2})} return buf.get(o)};
function bind(m){gl.bindBuffer(gl.ARRAY_BUFFER,m.v); [[3,0],[3,12],[2,24],[4,32]].forEach((a,i)=>{gl.enableVertexAttribArray(i); gl.vertexAttribPointer(i,a[0],gl.FLOAT,false,48,a[1])}); for(const k of [5,6]) if(m.w){gl.bindBuffer(gl.ARRAY_BUFFER,m.w); gl.enableVertexAttribArray(k); gl.vertexAttribPointer(k,4,gl.FLOAT,false,32,(k-5)*16)} else gl.disableVertexAttribArray(k); gl.bindBuffer(gl.ELEMENT_ARRAY_BUFFER,m.i)}
const sub=(a,b)=>a.map((x,i)=>x-b[i]), dot=(a,b)=>a.reduce((s,x,i)=>s+x*b[i],0), unit=a=>{const l=Math.hypot(...a);return a.map(x=>x/l)}, cross=(a,b)=>[a[1]*b[2]-a[2]*b[1],a[2]*b[0]-a[0]*b[2],a[0]*b[1]-a[1]*b[0]];
const mul=(Q,V)=>{const o=[]; for(let j=0;j<4;j++)for(let i=0;i<4;i++){let r=0;for(let c=0;c<4;c++)r+=Q[c*4+i]*V[j*4+c];o[j*4+i]=r} return o};
function lookAt(e,t){const f=unit(sub(t,e)),s=unit(cross(f,[0,1,0])),u=cross(s,f); return [s[0],u[0],-f[0],0,s[1],u[1],-f[1],0,s[2],u[2],-f[2],0,-dot(s,e),-dot(u,e),dot(f,e),1]}
const persp=(fov,n,z)=>{const k=1/Math.tan(fov/2); return [k,0,0,0,0,k,0,0,0,0,(z+n)/(n-z),-1,0,0,2*z*n/(n-z),0]}, ortho=(r,n,f)=>[1/r,0,0,0,0,1/r,0,0,0,0,-2/(f-n),0,0,0,-(f+n)/(f-n),1];
const lit=prog(LIT_VS,LIT_FS), dep=prog(DEPTH_VS,DEPTH_FS), ID=[1,0,0,0,0,1,0,0,0,0,1,0,0,0,0,1], KEY=unit([-0.62,0.86,0.42]);
const st=gl.createTexture(); gl.bindTexture(gl.TEXTURE_2D,st); gl.texImage2D(gl.TEXTURE_2D,0,gl.DEPTH_COMPONENT24,2048,2048,0,gl.DEPTH_COMPONENT,gl.UNSIGNED_INT,null); for(const [a,b] of [[gl.TEXTURE_MIN_FILTER,gl.LINEAR],[gl.TEXTURE_MAG_FILTER,gl.LINEAR],[gl.TEXTURE_WRAP_S,gl.CLAMP_TO_EDGE],[gl.TEXTURE_WRAP_T,gl.CLAMP_TO_EDGE],[gl.TEXTURE_COMPARE_MODE,gl.COMPARE_REF_TO_TEXTURE],[gl.TEXTURE_COMPARE_FUNC,gl.LEQUAL]]) gl.texParameteri(gl.TEXTURE_2D,a,b);
const fb=gl.createFramebuffer(); gl.bindFramebuffer(gl.FRAMEBUFFER,fb); gl.framebufferTexture2D(gl.FRAMEBUFFER,gl.DEPTH_ATTACHMENT,gl.TEXTURE_2D,st,0); gl.drawBuffers([gl.NONE]); gl.readBuffer(gl.NONE);
for(const S of SHOTS){ const K=KIND[S.s], sv=mul(ortho(3.0,0.1,14),lookAt(KEY.map((x,i)=>x*6.6+[0,0.6,0][i]),[0,0.6,0])), items=[{k:K,skin:true,m:ID,g:1,sss:0.85}];
 for(const p of S.solids) items.push({k:MESH[p.n],m:p.m,g:p.g,sss:p.s}); if(!ICON) items.push({k:MESH.floor,m:ID,g:1,sss:0.1,flat:1},{k:MESH.felt,m:ID,g:1,sss:0.2,kind:2,flat:1});
 const shape=(p,i)=>{gl.uniformMatrix4fv(p.u('uModel'),false,i.m); gl.uniform1f(p.u('uHose'),0); gl.uniform4f(p.u('uWave'),0,0,0,0); gl.uniform1f(p.u('uSkin'),i.skin?1:0); gl.uniform4f(p.u('uCoat'),0,0,0,0); if(i.skin) gl.uniformMatrix4fv(p.u('uBone'),false,S.bones)};
 gl.bindFramebuffer(gl.FRAMEBUFFER,fb); gl.viewport(0,0,2048,2048); gl.enable(gl.DEPTH_TEST); gl.depthFunc(gl.LEQUAL); gl.clear(gl.DEPTH_BUFFER_BIT); gl.enable(gl.POLYGON_OFFSET_FILL); gl.polygonOffset(1.6,3); gl.useProgram(dep.P); gl.uniformMatrix4fv(dep.u('uVP'),false,sv);
 for(const i of items) if(!i.flat){shape(dep,i); const m=mesh(i.k); bind(m); gl.drawElements(gl.TRIANGLES,m.n,gl.UNSIGNED_SHORT,0)} gl.disable(gl.POLYGON_OFFSET_FILL);
 gl.bindFramebuffer(gl.FRAMEBUFFER,null); gl.viewport(0,0,N,N); if(ICON) gl.clearColor(BG,BG,BG,1); else gl.clearColor(0.93,0.87,0.80,1); gl.clear(gl.COLOR_BUFFER_BIT|gl.DEPTH_BUFFER_BIT); gl.useProgram(lit.P); const u=lit.u;
 gl.uniformMatrix4fv(u('uVP'),false,mul(persp(FOV,0.12,40),lookAt(S.eye,S.at))); gl.uniformMatrix4fv(u('uShadowVP'),false,sv); gl.uniform3fv(u('uEye'),S.eye); gl.uniform3fv(u('uKeyDir'),KEY); gl.uniform3f(u('uKeyCol'),2.35,2.12,1.80); gl.uniform3f(u('uSky'),0.64,0.63,0.68); gl.uniform3f(u('uGround'),0.46,0.37,0.30); gl.uniform3f(u('uRim'),0.22,0.20,0.20);
 gl.uniform4fv(u('uSpotPos'),new Float32Array(16)); gl.uniform4fv(u('uSpotDir'),new Float32Array(16)); gl.uniform3fv(u('uSpotCol'),new Float32Array(12)); gl.uniform4fv(u('uBall'),new Float32Array(40)); gl.uniform3f(u('uFog'),0.5,0.6,0.8); gl.uniform2f(u('uFogK'),0,10); gl.uniform1f(u('uExpo'),0.62); gl.uniform1f(u('uTime'),0); gl.uniform1i(u('uShadow'),0); gl.uniform1f(u('uShadowPx'),1/2048);
 gl.uniform4f(u('uTint'),1,1,1,1); gl.colorMask(true,true,true,false);
 for(const i of items){ shape(lit,i); gl.uniform4f(u('uMat'),i.g,0,i.sss,0); gl.uniform1f(u('uKind'),i.kind||0); const m=mesh(i.k); bind(m);
  if(i.skin){ for(const [n,v] of [['uSpotA',K.dark],['uSpotB',K.light],['uInk',K.ink],['uBrowInk',K.brow],['uMark',K.mark],['uTrimA',K.trimA],['uTrimB',K.trimB]]) gl.uniform3fv(u(n),v); gl.uniform4fv(u('uSpot'),K.spots); gl.uniform1f(u('uRoot'),0.84); gl.uniform4fv(u('uMuzzle'),K.muzzle); gl.uniform4fv(u('uCoat'),K.coat); gl.uniform4fv(u('uFace'),S.look) }
  gl.drawElements(gl.TRIANGLES,m.n,gl.UNSIGNED_SHORT,0);
  if(i.skin&&K.furry){ gl.enable(gl.SAMPLE_ALPHA_TO_COVERAGE); gl.colorMask(true,true,true,false); for(let l=1;l<=11;l++){gl.uniform4f(u('uCoat'),K.coat[0],K.coat[1],l/11,K.coat[3]); gl.drawElements(gl.TRIANGLES,K.furry,gl.UNSIGNED_SHORT,0)} gl.disable(gl.SAMPLE_ALPHA_TO_COVERAGE); gl.colorMask(true,true,true,ICON) } }
 const i=document.createElement('i'); i.id=S.name; i.textContent=cv.toDataURL('image/png'); document.body.append(i)}
</script>"""


def render(n, icon, fov, back=0):
    page = DIR / "page.html"; page.write_text(PAGE % (n, str(icon).lower(), fov, back), encoding="utf-8")
    r = subprocess.run([CHROME, "--headless=new", "--no-first-run", "--allow-file-access-from-files", f"--user-data-dir={DIR / 'chrome'}", "--virtual-time-budget=90000", "--timeout=180000", "--dump-dom", page.as_uri()], capture_output=True, text=True, encoding="utf-8")
    for l in re.findall(r'<p class="log">(.*?)</p>', r.stdout, re.S): print("shader:", l[:1500])
    return [(k, Image.open(io.BytesIO(base64.b64decode(d)))) for k, d in re.findall(r'<i id="([\w.-]+)">data:image/png;base64,([^<]+)</i>', r.stdout)]


def icons():
    """The shots named after a species, cut out (seen once on black, once on white) and saved at the size of the other choosers' pictures."""
    for (k, b), (_, w) in zip(render(1152, True, 0.42, 0), render(1152, True, 0.42, 1)):
        if k not in ("dra", "ban"): continue
        b = np.asarray(b.convert("RGB"), np.float32) / 255; w = np.asarray(w.convert("RGB"), np.float32) / 255; a = np.clip(1 - (w - b).mean(2, keepdims=True), 0, 1); im = np.concatenate([np.clip(b / np.maximum(a, 1e-3), 0, 1), a], 2)
        Image.fromarray((im * 255 + 0.5).astype(np.uint8), "RGBA").resize((288, 288), Image.LANCZOS).save(ROOT / f"app/src/main/res/drawable-nodpi/dino_pick_{k}.webp", quality=90, method=6); print("icon", k)


if __name__ == "__main__":
    if sys.argv[1:2] == ["icon"]: sys.exit(icons())
    n = int(sys.argv[2]) if len(sys.argv) > 2 else 460; cols = int(sys.argv[3]) if len(sys.argv) > 3 else 4; ims = [(k, i.convert("RGB")) for k, i in render(n, False, 0.42)]
    s = Image.new("RGB", (cols * n, (len(ims) + cols - 1) // cols * n)); [s.paste(im, (i % cols * n, i // cols * n)) for i, (_, im) in enumerate(ims)]; s.save(DIR / sys.argv[1], quality=90); print([k for k, _ in ims])

package com.goodbrainrot.app.ui.toy

/** Shaders de l'atelier de jouets (GLSL ES 3.00). */
internal object ToyShaders {
    private const val H = "#version 300 es\nprecision highp float;\nprecision highp int;\nprecision highp sampler3D;\nprecision highp sampler2DShadow;\n"

    /** [skin] : sommets portés par des os ; [fur] : coques de fourrure ; [depth] : passe d'ombre. */
    fun toyVs(skin: Boolean, fur: Boolean, depth: Boolean) = H +
        (if (skin) "#define SKIN\n" else "") + (if (fur) "#define FUR\n" else "") + (if (depth) "#define DEPTH\n" else "") + """
layout(location=0) in vec3 aPos; layout(location=1) in vec3 aNrm; layout(location=2) in vec4 aCol;
layout(location=3) in vec4 aMat; layout(location=4) in vec4 aBone; layout(location=5) in vec4 aWgt;
uniform mat4 uVP; uniform mat4 uModel;
#ifdef SKIN
uniform vec4 uBone[72];
#endif
#ifdef FUR
uniform vec4 uShell; // x : hauteur 0..1, y : longueur, z : balancement du poil, w : gravite
uniform vec3 uSway;
#endif
out vec3 vW; out vec3 vN; out vec4 vC; out vec4 vM; out vec3 vL;
void main(){
  vec4 p=vec4(aPos,1.); vec3 n=aNrm;
#ifdef SKIN
  ivec4 b=ivec4(aBone+.5)*3;
  vec4 r0=uBone[b.x]*aWgt.x+uBone[b.y]*aWgt.y+uBone[b.z]*aWgt.z+uBone[b.w]*aWgt.w;
  vec4 r1=uBone[b.x+1]*aWgt.x+uBone[b.y+1]*aWgt.y+uBone[b.z+1]*aWgt.z+uBone[b.w+1]*aWgt.w;
  vec4 r2=uBone[b.x+2]*aWgt.x+uBone[b.y+2]*aWgt.y+uBone[b.z+2]*aWgt.z+uBone[b.w+2]*aWgt.w;
  float s=1./max(.001,aWgt.x+aWgt.y+aWgt.z+aWgt.w);
  p=vec4(dot(r0,p)*s,dot(r1,p)*s,dot(r2,p)*s,1.);
  n=vec3(dot(cross(r1.xyz,r2.xyz),n),dot(cross(r2.xyz,r0.xyz),n),dot(cross(r0.xyz,r1.xyz),n));
#endif
  vec3 c0=uModel[0].xyz,c1=uModel[1].xyz,c2=uModel[2].xyz;
  n=normalize(cross(c1,c2)*n.x+cross(c2,c0)*n.y+cross(c0,c1)*n.z);
  vec4 w=uModel*p;
#ifdef FUR
  float h=uShell.x; w.xyz+=(n+(uSway-vec3(0.,uShell.w,0.))*h)*(h*uShell.y*aMat.z);
#endif
  vW=w.xyz; vN=n; vC=aCol; vM=aMat; vL=aPos;
  gl_Position=uVP*w;
}
"""

    const val DEPTH_FS = "#version 300 es\nprecision mediump float;\nvoid main(){}\n"

    /** Lumière commune : soleil doux avec ombre portée, ciel et sol, reflets de studio, liseré, brume, ton photographique. */
    fun toyFs(fur: Boolean) = H + (if (fur) "#define FUR\n" else "") + """
in vec3 vW; in vec3 vN; in vec4 vC; in vec4 vM; in vec3 vL;
uniform vec3 uKey,uKeyCol,uRim,uRimCol,uSky,uGnd,uEyeP; uniform vec4 uFog; uniform float uExpo;
uniform vec4 uTint; uniform vec2 uGlow; uniform vec4 uEye; uniform vec4 uLid; uniform vec4 uGrain;
uniform sampler2DShadow uShadow; uniform mat4 uShadowM; uniform vec3 uShadowP; uniform sampler3D uNoise;
#ifdef FUR
uniform vec4 uShell; uniform float uFurScale;
#endif
out vec4 o;
float shade(vec3 w,vec3 n){
  vec3 p=(uShadowM*vec4(w+n*uShadowP.y,1.)).xyz*.5+.5;
  vec2 e=abs(p.xy-.5)*2.; float edge=smoothstep(.98,.82,max(e.x,e.y)); if(edge<=0.||p.z>=1.) return 1.;
  float a=0.; float r=uShadowP.x*1.7;
  for(int i=-1;i<=1;i++) for(int j=-1;j<=1;j++) a+=texture(uShadow,vec3(p.xy+vec2(i,j)*r,p.z-.0012))*(2.-abs(float(i)))*(2.-abs(float(j)));
  return mix(1.,mix(uShadowP.z,1.,a/16.),edge);
}
vec3 env(vec3 r,float rough){
  vec3 c=mix(uGnd,uSky,smoothstep(-.6-rough,.6+rough,r.y));
  float k=dot(r,uKey); float box=smoothstep(mix(.93,.4,rough),mix(.965,1.,rough),k);
  float w=smoothstep(mix(.90,.3,rough),mix(.95,1.,rough),dot(r,normalize(vec3(-uKey.x,uKey.y*.6+.25,uKey.z*.8))));
  return c+uKeyCol*box*mix(1.5,.12,rough)+uSky*w*mix(1.4,.1,rough);
}
void main(){
  vec3 N=normalize(vN); vec3 V=normalize(uEyeP-vW);
  vec3 c=vC.rgb*uTint.rgb; float ao=vC.a; float gloss=vM.x; float emis=vM.y; float sss=vM.w;
  if(uEye.w>0.){
    // oeil : pupille, iris et paupiere calcules ici, nets a toute distance
    vec3 l=normalize(vL); float d=acos(clamp(dot(l,normalize(uEye.xyz)),-1.,1.)); float f=fwidth(d);
    c=mix(c,vec3(.055,.045,.08),smoothstep(uEye.w+f,uEye.w-f,d));
    vec3 g=normalize(uEye.xyz+vec3(-.17,.22,.1)*(uEye.w*2.)); float s=acos(clamp(dot(l,g),-1.,1.));
    float g2=smoothstep(uEye.w*.3+f,uEye.w*.3-f,s); c=mix(c,vec3(1.),g2);
    float s2=acos(clamp(dot(l,normalize(uEye.xyz+vec3(.14,-.16,0.)*(uEye.w*2.))),-1.,1.)); c=mix(c,vec3(.8,.85,1.),smoothstep(uEye.w*.15+f,uEye.w*.15-f,s2));
    float k=l.y+l.z*.12; float fk=fwidth(k); float lid=max(smoothstep(uLid.w-fk,uLid.w+fk,k),smoothstep(-uLid.w-.12+fk,-uLid.w-.12-fk,k)*step(uLid.w,.35));
    c=mix(c,uLid.rgb,lid); gloss=mix(1.,.6,lid); emis=g2*.25*(1.-lid);
  }
  if(uGrain.x>0.){ vec3 q=vW*uGrain.y; float n=texture(uNoise,q).r+texture(uNoise,q*2.7).r*.5-.75; c*=1.+n*uGrain.x;
    // paillettes de neige : quelques grains face a l'oeil
    vec3 q2=vW*uGrain.z; float sp=texture(uNoise,q2*.31+V*.35).g; emis+=smoothstep(.80,.93,sp)*uGrain.w*max(0.,dot(N,uKey)); }
  c=pow(c,vec3(2.2));
#ifdef FUR
  float h=uShell.x; vec3 q=vL*uFurScale; float n=texture(uNoise,q).b;
  float clump=texture(uNoise,q*.17).r; float need=h*(.95+.35*(1.-clump));
  if(vM.z<.02&&h>0.) discard; if(h>0.&&n<need) discard;
  ao*=mix(.52,1.06,h)*mix(.86,1.08,clump); gloss*=1.-min(1.,vM.z*4.); N=normalize(N+(vec3(texture(uNoise,q*.5).rg,n)-.5)*.55*step(.02,vM.z));
#endif
  float ndl=dot(N,uKey); float sh=shade(vW,N);
  float wr=.18+.5*sss; float dif=clamp((ndl+wr)/(1.+wr),0.,1.); dif*=dif*(1.6-.6*dif);
  float lit=dif*mix(1.,sh,smoothstep(-.25,.25,ndl));
  vec3 bleed=mix(vec3(1.),pow(c+.02,vec3(-.28)),sss*.6*(1.-dif));
  vec3 amb=mix(uGnd,uSky,N.y*.5+.5)*mix(.35,1.,ao)*ao;
  vec3 col=c*(uKeyCol*lit*bleed*mix(.55,1.,ao)+amb);
  float ndv=clamp(dot(N,V),0.,1.); float rough=mix(.95,.12,gloss); float fr=.04+.96*pow(1.-ndv,5.)*gloss*.6;
  vec3 R=reflect(-V,N); col+=env(R,rough)*fr*mix(.4,1.,ao)*mix(.4,1.4,gloss)*mix(.45,1.,sh);
  vec3 Hh=normalize(uKey+V); float sp=pow(max(dot(N,Hh),0.),mix(6.,420.,gloss*gloss)); col+=uKeyCol*sp*mix(.02,.85,gloss*gloss)*sh*step(0.,ndl+.2);
  float rim=pow(1.-ndv,2.6)*clamp(dot(N,uRim)*.75+.4,0.,1.); col+=uRimCol*rim*mix(.35,1.,ao)*(.35+.65*sss+.3*gloss);
  float e=emis+uGlow.x; col=mix(col,c*(1.6+uGlow.y),clamp(e,0.,1.));
  float fog=1.-exp(-max(0.,length(uEyeP-vW)-uFog.w*.0)*uFog.w); col=mix(col,uFog.rgb,clamp(fog,0.,1.));
  col*=uExpo; col=clamp((col*(2.51*col+.03))/(col*(2.43*col+.59)+.14),0.,1.);
  o=vec4(pow(col,vec3(1./2.2)),clamp(e*.9*(1.-fog),0.,1.));
}
"""

    const val QUAD_VS = "#version 300 es\nout vec2 vUv;\nvoid main(){ vec2 p=vec2(float((gl_VertexID<<1)&2),float(gl_VertexID&2)); vUv=p; gl_Position=vec4(p*2.-1.,1.,1.); }\n"

    /** Ciel : dégradé en trois tons, halo, voiles colorés de l'espace. */
    const val SKY_FS = H + """
in vec2 vUv; out vec4 o; uniform vec3 uR,uU,uF; uniform vec3 uTop,uMid,uLow; uniform vec4 uHalo; uniform vec4 uHaloCol; uniform vec4 uVeil; uniform float uHor; uniform sampler3D uNoise;
void main(){
  vec2 p=vUv*2.-1.; vec3 d=normalize(uF+uR*p.x+uU*p.y);
  float h=d.y-uHor; vec3 c=h>0.?mix(uMid,uTop,pow(smoothstep(0.,.75,h),.75)):mix(uMid,uLow,pow(smoothstep(0.,.55,-h),.8));
  float k=max(0.,dot(d,normalize(uHalo.xyz))); c+=uHaloCol.rgb*(pow(k,uHalo.w)*uHaloCol.a+pow(k,uHalo.w*.2)*uHaloCol.a*.35);
  if(uVeil.a>0.){ float n=texture(uNoise,d*.55+uVeil.w*0.).r*.6+texture(uNoise,d*1.3).r*.3+texture(uNoise,d*2.9).r*.15; c+=uVeil.rgb*smoothstep(.5,.85,n)*uVeil.a; }
  o=vec4(c,0.);
}
"""

    const val SPRITE_VS = H + """
layout(location=0) in vec3 aPos; layout(location=1) in vec3 aUv; layout(location=2) in vec4 aCol; uniform mat4 uVP; out vec3 vUv; out vec4 vC;
void main(){ vUv=aUv; vC=aCol; gl_Position=uVP*vec4(aPos,1.); }
"""
    /** Lutins calculés : 0 lueur, 1 étoile à quatre branches, 2 anneau, 3 bouffée, 4 confetti, 5 ombre, 6 flocon. */
    const val SPRITE_FS = H + """
in vec3 vUv; in vec4 vC; out vec4 o;
void main(){
  vec2 p=vUv.xy; float r=length(p); float k=vUv.z; float a;
  if(k<.5){ float g=max(0.,1.-r); a=g*g*g*.9+smoothstep(.22,.08,r)*.6; }
  else if(k<1.5){ vec2 q=abs(p); float s=pow(q.x+.0001,.55)+pow(q.y+.0001,.55); a=smoothstep(.96,.70,s)+pow(max(0.,1.-r),3.)*.55; }
  else if(k<2.5){ a=smoothstep(.16,.0,abs(r-.8))*.9; }
  else if(k<3.5){ float g=smoothstep(1.,.35,r); a=g*g; o=vec4(vC.rgb*mix(.82,1.,smoothstep(.7,-.6,p.x-p.y))*a*vC.a,a*vC.a); return; }
  else if(k<4.5){ vec2 q=abs(p)-.72; a=smoothstep(.28,.2,length(max(q,0.))+min(max(q.x,q.y),0.)); }
  else if(k<5.5){ a=exp(-r*r*3.6)*(1.-smoothstep(.8,1.,r)); }
  else { a=smoothstep(1.,.5,r); }
  a=clamp(a,0.,1.); o=vec4(vC.rgb*a,vC.a*a);
}
"""
    /** Copie en réduisant ; [uKeep] = 1 garde l'image, 0 ne garde que ce qui brille (alpha). */
    const val DOWN_FS = H + """
in vec2 vUv; out vec4 o; uniform sampler2D uTex; uniform vec2 uPx; uniform float uKeep;
void main(){ vec4 a=texture(uTex,vUv+uPx*vec2(-1,-1)),b=texture(uTex,vUv+uPx*vec2(1,-1)),c=texture(uTex,vUv+uPx*vec2(-1,1)),d=texture(uTex,vUv+uPx*vec2(1,1));
  vec4 s=(a+b+c+d)*.25; vec4 g=(vec4(a.rgb*a.a,0.)+vec4(b.rgb*b.a,0.)+vec4(c.rgb*c.a,0.)+vec4(d.rgb*d.a,0.))*.25; o=mix(g,s,uKeep); }
"""
    const val BLUR_FS = H + """
in vec2 vUv; out vec4 o; uniform sampler2D uTex; uniform vec2 uPx;
void main(){ o=texture(uTex,vUv)*.227027+(texture(uTex,vUv+uPx*1.3846)+texture(uTex,vUv-uPx*1.3846))*.316216+(texture(uTex,vUv+uPx*3.2308)+texture(uTex,vUv-uPx*3.2308))*.070270; }
"""
    const val COPY_FS = H + "in vec2 vUv; out vec4 o; uniform sampler2D uTex; void main(){ o=texture(uTex,vUv); }\n"
    const val FINAL_FS = H + """
in vec2 vUv; out vec4 o; uniform sampler2D uTex,uB1,uB2; uniform vec3 uK; uniform vec4 uFlash;
void main(){ vec3 c=texture(uTex,vUv).rgb; vec3 g=texture(uB1,vUv).rgb*uK.x+texture(uB2,vUv).rgb*uK.y; c=1.-(1.-c)*(1.-clamp(g,0.,1.));
  vec2 q=vUv-.5; c*=1.-dot(q,q)*uK.z; float l=dot(c,vec3(.3,.59,.11)); c=mix(vec3(l),c,1.08); c=mix(c,uFlash.rgb,uFlash.a);
  c+=(fract(52.9829189*fract(dot(gl_FragCoord.xy,vec2(.06711056,.00583715))))-.5)/255.; o=vec4(c,1.); }
"""
}

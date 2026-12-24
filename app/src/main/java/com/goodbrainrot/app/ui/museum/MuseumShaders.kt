package com.goodbrainrot.app.ui.museum

/**
 * Nuanceurs du musée (OpenGL ES 3.0). Tout est éclairé pareil : un soleil avec ombre portée, et la lumière du paysage
 * lui-même (le panorama peint, très flouté, sert de ciel et de reflets), pour que l'animal appartienne à son décor.
 */
internal object MuseumShaders {
    const val MAX_BONES = 56

    /** Commun aux nuanceurs de points : soleil, ombre, panorama, fondu au loin, rendu final. */
    const val LIGHT = """#version 300 es
precision highp float; precision highp sampler2DShadow;
uniform sampler2D uPano; uniform sampler2DShadow uShade; uniform mat4 uShadeM;
uniform vec3 uEye, uSun, uSunCol; uniform vec4 uAir; // couleur de l'air, densité
uniform vec4 uSky; // horizon (part de l'image), lumière du ciel, exposition, eau (0 ou 1)
uniform vec2 uEdge; uniform float uTime; uniform vec4 uFeet[4];
float rim(vec3 w){ float r=length(w.xz); return smoothstep(uEdge.x,uEdge.y,r)*smoothstep(-0.35,0.25,-dot(w.xz/max(r,0.01),normalize(uEye.xz+1e-4))); } // le sol se fond dans le paysage au loin, jamais sous nos pieds
vec3 lin(vec3 c){ return c*(c*(c*0.305306011+0.682171111)+0.012522878); }
vec3 pano(vec3 d, float lod){ float a=atan(d.x,d.z)*0.1591549431; float e=atan(d.y,length(d.xz))*0.6366197724; vec2 p=vec2(a, clamp(uSky.x-e, 0.004, 0.996)); return lin(textureLod(uPano,p,lod).rgb); }
vec3 around(vec3 n){ float z=2.5*smoothstep(0.55,0.95,abs(n.y)); vec3 c=(pano(normalize(n+vec3(0.0,0.12,0.0)),7.0+z)*0.75+pano(n,8.5+z)*0.45)*uSky.y; return uSky.w>0.5?c:mix(c,vec3(dot(c,vec3(0.30,0.52,0.18))),0.45); } // au zénith, tous les azimuts se touchent : on lit plus flou
float shade(vec3 w, vec3 n){ vec4 q=uShadeM*vec4(w+n*0.0,1.0); vec3 p=q.xyz*0.5+0.5; if(p.x<0.01||p.x>0.99||p.y<0.01||p.y>0.99||p.z>1.0) return 1.0;
  float s=0.0; vec2 px=1.0/vec2(textureSize(uShade,0)); float b=0.0012;
  for(int i=-1;i<=1;i++) for(int j=-1;j<=1;j++) s+=texture(uShade,vec3(p.xy+vec2(float(i),float(j))*px*1.35,p.z-b));
  return s/9.0; }
float caustic(vec3 w){ vec2 p=w.xz+w.y*0.35; float t=uTime*0.55; float c=0.0; mat2 m=mat2(1.6,1.2,-1.2,1.6); p*=85.0/uEdge.y; for(int i=0;i<3;i++){ p+=vec2(sin(p.y*1.3+t),cos(p.x*1.2-t*0.8))*0.55; c+=abs(sin(p.x+t*0.6)+cos(p.y*1.1-t*0.5)); p=m*p*0.62; } return pow(clamp(1.25-c*0.36,0.0,1.0),3.0)*1.7; }
vec3 air(vec3 c, vec3 w){ vec3 d=w-uEye; float l=length(d); float f=1.0-exp(-l*uAir.w); vec3 far=mix(uAir.rgb,pano(d/l,5.0),0.55); return mix(c,far,f); }
vec4 done(vec3 c){ c*=uSky.z; c=(c*(2.51*c+0.03))/(c*(2.43*c+0.59)+0.14); return vec4(pow(clamp(c,0.0,1.0),vec3(0.4545)),1.0); }
"""

    /** L'animal (et les objets du décor, qui n'ont qu'un os). uShell > 0 : couches de poils, une par exemplaire. */
    const val SKIN_V = """#version 300 es
precision highp float;
layout(location=0) in vec4 aPos; layout(location=1) in vec4 aNor; layout(location=2) in vec2 aUv; layout(location=3) in uvec4 aBone; layout(location=4) in vec4 aW; layout(location=5) in vec4 aEx;
uniform mat4 uVP, uModel; uniform vec3 uSc, uOf; uniform vec4 uB[168]; uniform float uBreath; uniform vec4 uFur; // couches, longueur (m), pesanteur, vent
uniform float uTime;
out vec3 vW, vN, vR, vM, vA, vB; out vec2 vUv; out vec4 vEx; out float vH;
void main(){
  vec3 p=aPos.xyz*uSc+uOf; vR=p; vec3 n=aNor.xyz;
  p+=n*(aEx.z*uBreath);
  vec4 a=vec4(0.0), b=vec4(0.0), c=vec4(0.0);
  for(int i=0;i<4;i++){ int k=int(aBone[i])*3; float w=aW[i]; a+=uB[k]*w; b+=uB[k+1]*w; c+=uB[k+2]*w; }
  float s=1.0/max(aW.x+aW.y+aW.z+aW.w,0.001); a*=s; b*=s; c*=s;
  vec4 q=vec4(p,1.0); vec3 w=vec3(dot(a,q),dot(b,q),dot(c,q)); vec3 m=normalize(vec3(dot(a.xyz,n),dot(b.xyz,n),dot(c.xyz,n)));
  w=(uModel*vec4(w,1.0)).xyz; m=normalize(mat3(uModel)*m);
  vH=0.0;
  if(uFur.x>0.5){ vH=pow((float(gl_InstanceID)+1.0)/uFur.x,0.72); float l=uFur.y*aEx.y; vec3 g=vec3(uFur.w*sin(uTime*1.7+w.x*2.0+w.z*3.0),-uFur.z,uFur.w*cos(uTime*1.3+w.y*2.0)); w+=(m*vH+g*vH*vH)*l; }
  vW=w; vN=m; vUv=aUv; vEx=aEx; vM=aNor.xyz; vA=a.xyz; vB=b.xyz; gl_Position=uVP*vec4(w,1.0);
}"""

    const val DEPTH_F = """#version 300 es
precision mediump float; void main(){}"""

    /** Le doigt : quel point de la peau, quel os. */
    const val PICK_F = """#version 300 es
precision highp float; precision highp int; in vec3 vR; uniform vec3 uSc, uOf; layout(location=0) out uvec4 o;
void main(){ vec3 p=(vR-uOf)/uSc*0.5+0.5; o=uvec4(uvec3(clamp(p,0.0,1.0)*65535.0),1u); }"""

    const val SKIN_F = LIGHT + """
in vec3 vW, vN, vR, vM, vA, vB; in vec2 vUv; in vec4 vEx; in float vH; layout(location=0) out vec4 o;
uniform sampler2D uCol, uNor, uPore; uniform vec4 uGrain; // grain de la peau : motifs par mètre, relief, teinte, creux
 uniform vec4 uMat; // rugosité, force du relief, duvet au contour, transparence des bords (oreilles)
uniform vec3 uTint; uniform vec4 uFur; uniform vec4 uFurB; // poils par mètre, densité, contraste, -
uniform vec4 uEyeC[2]; uniform vec4 uEyeN[2]; uniform vec3 uEyeU[2]; uniform vec3 uIris; uniform vec4 uLook; // regard x y, paupière, pupille (0 ronde, 1 fente droite, 2 couchée)
uniform vec3 uLid; uniform float uEyes; uniform float uGlow;
float hash(vec2 p){ p=fract(p*vec2(123.34,456.21)); p+=dot(p,p+45.32); return fract(p.x*p.y); }
void main(){
  vec3 n0=normalize(vN); vec3 V=normalize(uEye-vW); vec4 tx=texture(uCol,vUv); vec3 alb=lin(tx.rgb)*uTint; float rough=uMat.x; float wet=0.0; float eye=0.0;
  vec3 n=n0;
  if(uMat.y>0.0){ vec3 dp1=dFdx(vW), dp2=dFdy(vW); vec2 d1=dFdx(vUv), d2=dFdy(vUv); vec3 a=cross(dp2,n0), b=cross(n0,dp1); vec3 T=a*d1.x+b*d2.x, B=a*d1.y+b*d2.y; float k=inversesqrt(max(max(dot(T,T),dot(B,B)),1e-20)); vec3 m=texture(uNor,vUv).xyz*2.0-1.0; m.xy*=uMat.y; if(!gl_FrontFacing) m.y=m.y; n=normalize(T*k*m.x+B*k*m.y+n0*m.z); }
  float ao=vEx.x;
  // le grain de la peau, posé sur l'animal au repos selon trois axes : il suit les plis sans jamais glisser
  if(uGrain.x>0.0){ vec3 bw=abs(normalize(vM)); bw=bw*bw; bw*=bw; bw/=bw.x+bw.y+bw.z; vec3 r=vR*uGrain.x; vec3 a=texture(uPore,vec2(r.z,-r.y)).xyz, b=texture(uPore,vec2(r.x,r.z)).xyz, c=texture(uPore,vec2(r.x,-r.y)).xyz;
    float h=dot(bw,vec3(a.x,b.x,c.x)); vec2 ga=(a.yz-0.5)*bw.x, gb=(b.yz-0.5)*bw.y, gc=(c.yz-0.5)*bw.z; vec3 g=vec3(gb.x+gc.x,-ga.y-gc.y,ga.x+gb.y); vec3 A=normalize(vA), B=normalize(vB); g=vec3(dot(A,g),dot(B,g),dot(cross(A,B),g)); float z=uFurB.z>0.0?1.0:1.0-vEx.y; n=normalize(n-g*uGrain.y*z); alb*=1.0+(h-0.5)*uGrain.z*z; ao*=1.0-uGrain.w*z*smoothstep(0.5,0.1,h); }
  if(uEyes>0.5) for(int i=0;i<2;i++){ vec3 d=vR-uEyeC[i].xyz; float R=uEyeC[i].w; if(dot(d,d)<R*R*6.0){ vec3 N=uEyeN[i].xyz, U=uEyeU[i], W=cross(N,U); vec2 q=vec2(dot(d,W),dot(d,U))/R; float asp=uEyeN[i].w; float up=1.0-2.0*uLook.z; float lim=asp*sqrt(max(0.0,1.0-q.x*q.x));
      float open=min(lim*0.92*max(up,-0.92)-q.y, q.y+lim*0.86); float inside=smoothstep(0.0,0.10,open); float ring=smoothstep(1.55,1.0,length(vec2(q.x,q.y/asp)));
      vec2 g=q-uLook.xy*vec2(i==0?1.0:-1.0,1.0); float r=length(g); vec2 pp=uLook.w<0.5?g:(uLook.w<1.5?g*vec2(3.2,1.0):g*vec2(0.75,2.0)); float pu=smoothstep(0.40,0.34,length(pp)); vec3 ir=lin(uIris)*(0.55+0.75*smoothstep(0.75,0.2,r))*(0.85+0.3*hash(floor(vec2(atan(g.y,g.x)*14.0,1.0)))); vec3 ball=mix(lin(uIris)*0.10+0.004,ir,smoothstep(0.80,0.70,r)); ball=mix(ball,vec3(0.004),pu);
      { float e1=length(vec2(q.x,q.y/max(asp,0.5))); alb*=1.0-0.62*smoothstep(1.9,1.05,e1); } vec3 lid=lin(uLid)*(0.72+0.28*smoothstep(0.0,0.5,abs(open))); alb=mix(alb,mix(alb,lid,0.85*ring),step(open,0.0)*smoothstep(1.35,1.0,length(vec2(q.x,q.y/asp)))); alb=mix(alb,ball,inside); eye=max(eye,inside);
      vec3 bn=normalize(N+W*q.x*0.55+U*q.y*0.55); n=normalize(mix(n,normalize(mat3(1.0)*n0+ (bn-N)*0.6),inside)); ao=mix(ao,max(ao,0.8),inside)*(1.0-0.45*inside*smoothstep(0.35,0.0,lim*0.92*up-q.y)); rough=mix(rough,0.08,inside); } }
  float cover=1.0;
  if(uFur.x>0.5){ vec2 c=vUv*uFurB.x; float h=hash(floor(c)); vec2 f=fract(c)-0.5; float th=vH; if(eye>0.0||vEx.y<0.02) discard; if(h<th*0.92 || length(f)>0.62*(1.0-th*0.62)*uFurB.y) discard; alb*=mix(1.0-uFurB.z,1.0+uFurB.z*0.55,th)*(0.86+0.28*hash(floor(c)+7.0)); ao*=0.62+0.38*th; }
  else if(uFurB.z>0.0 && vEx.y>0.02) alb*=1.0-uFurB.z*0.75*smoothstep(0.0,0.2,vEx.y);
  float nl=dot(n,uSun); float wrap=clamp((nl+0.22)/1.22,0.0,1.0); float s=shade(vW+n0*0.02*uMat.w,n0); float lit=wrap*mix(1.0,s,smoothstep(-0.25,0.05,nl));
  vec3 sun=uSunCol*lit; if(uSky.w>0.5) sun*=0.45+caustic(vW)*clamp(n0.y*0.8+0.35,0.0,1.0);
  vec3 term=mix(vec3(1.0),vec3(1.10,0.94,0.86),smoothstep(0.35,0.0,abs(nl))*0.6);
  vec3 c=alb*(sun*term+around(n)*ao);
  // les oreilles laissent passer un peu de lumière
  float thin=vEx.w; c+=alb*vec3(1.0,0.42,0.26)*uSunCol*thin*0.35*clamp(-nl,0.0,1.0)*(0.3+0.7*s);
  vec3 H=normalize(V+uSun); float nh=max(dot(n,H),0.0), nv=max(dot(n,V),0.02); float a2=rough*rough*rough*rough+1e-4; float D=a2/(3.14159*pow(nh*nh*(a2-1.0)+1.0,2.0)); float F=0.04+0.96*pow(1.0-max(dot(H,V),0.0),5.0); float Vis=0.25/mix(nv,1.0,rough);
  c+=uSunCol*min(D*F*Vis,6.0)*clamp(nl,0.0,1.0)*s*(1.0-0.75*step(0.5,uFur.x));
  vec3 R=reflect(-V,n); float fr=(0.04+(1.0-rough)*0.55*pow(1.0-nv,5.0))*smoothstep(-0.10,0.12,dot(n0,V))*(uSky.w>0.5?1.0:mix(0.15,1.0,smoothstep(-0.75,0.0,n0.y))); vec3 sky=pano(R,mix(2.0,7.5,rough)); sky=mix(sky,vec3(dot(sky,vec3(0.30,0.52,0.18))),0.45*rough); c+=sky*uSky.y*fr*ao*mix(0.8,1.3,eye);
  c+=around(n)*alb*uMat.z*pow(1.0-nv,3.0)*2.2+uSunCol*alb*uMat.z*pow(1.0-nv,3.0)*0.8*clamp(nl+0.4,0.0,1.0)*s;
  c+=alb*uGlow*(0.5+0.5*sin(uTime*7.0));
  o=done(air(c,vW));
}"""

    /** Le paysage : un grand rectangle derrière tout. */
    const val PANO_V = """#version 300 es
precision highp float; uniform mat4 uInv; out vec3 vD; void main(){ vec2 p=vec2(float((gl_VertexID<<1)&2),float(gl_VertexID&2))*2.0-1.0; vec4 a=uInv*vec4(p,-1.0,1.0), b=uInv*vec4(p,1.0,1.0); vD=b.xyz/b.w-a.xyz/a.w; gl_Position=vec4(p,0.99999,1.0); }"""
    const val PANO_F = LIGHT + """
in vec3 vD; layout(location=0) out vec4 o;
void main(){ vec3 d=normalize(vD); vec3 c=pano(d,uFeet[3].w);
  if(uSky.w>0.5){ float a=atan(d.x,d.z); float r=0.0; for(int i=0;i<3;i++){ float k=3.0+float(i)*5.0; r+=smoothstep(0.35,1.0,sin(a*k+uTime*(0.05+0.03*float(i))+float(i)*2.1+d.y*0.8))*0.33; } c+=uSunCol*0.10*r*smoothstep(-0.25,0.9,d.y); }
  else { float s=max(dot(d,uSun),0.0); c+=uSunCol*(0.10*pow(s,9.0)+0.05*pow(s,48.0))*uSky.y; }
  o=done(c); }"""

    /** Le sol : une matière photographique, posée à deux échelles pour qu'on ne voie pas la répétition. */
    const val GROUND_V = """#version 300 es
precision highp float; layout(location=0) in vec2 aP; uniform mat4 uVP; uniform vec4 uGround; out vec3 vW; // hauteur, bosses, échelle, -
void main(){ float r=length(aP); float h=uGround.x+uGround.y*(sin(aP.x*0.31+1.3)*sin(aP.y*0.27+0.4)+0.35*sin(aP.x*0.83-aP.y*0.61))*smoothstep(uGround.w,uGround.w*2.2,r); vW=vec3(aP.x,h,aP.y); gl_Position=uVP*vec4(vW,1.0); }"""
    const val GROUND_F = LIGHT + """
in vec3 vW; layout(location=0) out vec4 o; uniform sampler2D uCol; uniform vec4 uGMat; uniform vec3 uTint; // tuiles par mètre, relief, rugosité, mouillé
void main(){ vec2 p=vW.xz*uGMat.x; float l=length(vW-uEye); mat2 m=mat2(0.8,0.6,-0.6,0.8); float mixk=smoothstep(0.35,0.65,0.5+0.5*sin(vW.x*0.9*uGMat.x+1.7*sin(vW.z*0.7*uGMat.x)));
  vec3 a=texture(uCol,p).rgb, b=texture(uCol,m*p*0.43+0.37).rgb; vec3 t=mix(a,b,uGMat.w>0.45?0.0:mix(0.25,0.75,mixk)); // un dallage ne se mélange pas à lui-même
  vec3 alb=lin(t)*uTint; if(uGMat.w<0.45){ vec2 g=vW.xz*uGMat.x; float h=0.5+0.5*sin(g.x*0.55+1.9*sin(g.y*0.38+0.6))*sin(g.y*0.47+1.3*sin(g.x*0.31)); alb*=mix(vec3(0.84,0.88,0.80),vec3(1.10,1.06,1.02),h); }
  vec2 e=vec2(0.0035,0.0); float g0=dot(a,vec3(0.33)); float gx=dot(texture(uCol,p+e.xy).rgb,vec3(0.33))-g0, gz=dot(texture(uCol,p+e.yx).rgb,vec3(0.33))-g0; vec3 n=normalize(vec3(-gx*uGMat.y,1.0,-gz*uGMat.y)*vec3(exp(-l*uAir.w*2.0),1.0,exp(-l*uAir.w*2.0)));
  float ao=1.0, touch=1.0; for(int i=0;i<4;i++){ vec4 f=uFeet[i]; if(i==3) f.w=uFeet[2].w; if(f.w>0.0){ vec2 d=vW.xz-f.xz; float q=dot(d,d)/(f.w*f.w); float up=max(f.y-vW.y,0.0)/f.w; ao*=1.0-0.70*exp(-q*0.8/(1.0+up*up))*clamp(1.0-up*0.5,0.0,1.0); touch*=1.0-0.72*smoothstep(1.35,0.25,sqrt(q))*clamp(1.0-up*1.6,0.0,1.0); } } // le pied écrase la lumière là où il touche
  float s=shade(vW,vec3(0.0,1.0,0.0)); float nl=max(dot(n,uSun),0.0); vec3 sun=uSunCol*nl*s; if(uSky.w>0.5) sun*=0.45+caustic(vW);
  vec3 c=alb*(sun+around(n)*ao*mix(0.72,1.0,s))*touch; vec3 V=normalize(uEye-vW); float fr=0.02+0.9*pow(1.0-max(V.y,0.0),5.0); c+=pano(reflect(-V,n),4.0)*uSky.y*fr*uGMat.w;
  vec3 H=normalize(V+uSun); c+=uSunCol*s*uGMat.w*0.6*pow(max(dot(n,H),0.0),70.0);
  c=air(c,vW); float k=rim(vW); c=mix(c,pano(normalize(vW-uEye),uFeet[3].w),k); o=done(c); }"""

    /** Herbes : des touffes de vrais brins, une par exemplaire, que le vent couche. */
    const val GRASS_V = """#version 300 es
precision highp float; layout(location=0) in vec4 aP; layout(location=1) in vec4 aI; layout(location=2) in vec4 aT; // brin : x, y, z, teinte ; exemplaire : x, z, taille, tour ; teinte
uniform mat4 uVP; uniform float uTime; uniform vec4 uWind; uniform vec4 uFeet[4]; uniform vec4 uGround; out vec3 vW; out vec3 vC; out float vY;
void main(){ float c=cos(aI.w), s=sin(aI.w); vec3 p=vec3(aP.x*c-aP.z*s,aP.y,aP.x*s+aP.z*c)*aI.z; float r=length(aI.xy); float gust=0.6+0.4*sin(aI.x*0.35+aI.y*0.22-uTime*0.9); float k=aP.y*aP.y; p.xz+=uWind.xy*k*aI.z*(gust*(0.55+0.45*sin(uTime*2.3+aI.x*1.9+aI.y*2.7+aP.w*9.0)));
  for(int i=0;i<3;i++){ vec3 d=vec3(aI.x+p.x,0.0,aI.y+p.z)-vec3(uFeet[i].x,0.0,uFeet[i].z); float q=length(d.xz)/max(uFeet[i].w*1.25,0.001); if(q<1.0) p.y*=mix(0.12,1.0,q); }
  vW=vec3(aI.x,uGround.x+uGround.y*(sin(aI.x*0.31+1.3)*sin(aI.y*0.27+0.4)+0.35*sin(aI.x*0.83-aI.y*0.61))*smoothstep(uGround.w,uGround.w*2.2,r),aI.y)+p; vC=mix(aT.rgb*0.42,aT.rgb*(0.85+0.4*aP.w),aP.y); vY=aP.y; gl_Position=uVP*vec4(vW,1.0); }"""
    const val GRASS_F = LIGHT + """
in vec3 vW; in vec3 vC; in float vY; layout(location=0) out vec4 o;
void main(){ vec3 alb=lin(vC); float s=shade(vW,vec3(0.0,1.0,0.0)); vec3 V=normalize(uEye-vW); float back=pow(max(dot(-V,uSun),0.0),4.0); vec3 c=alb*(uSunCol*s*(0.50+0.30*vY+back*1.1*vY)+around(vec3(0.0,1.0,0.0))*(0.35+0.65*vY)); c=air(c,vW); float k=rim(vW); c=mix(c,pano(normalize(vW-uEye),uFeet[3].w),k); o=done(c); }"""

    /** Feuillages découpés (images sur fond transparent) qui bougent un peu. */
    const val CARD_V = """#version 300 es
precision highp float; layout(location=0) in vec4 aP; layout(location=1) in vec4 aI; layout(location=2) in vec4 aT; // coin : x, y, u, v ; exemplaire : x, z, taille, tour ; aT : coin de l'image, hauteur du pied
uniform mat4 uVP; uniform float uTime; uniform vec4 uWind, uGround; uniform vec3 uEye; out vec3 vW; out vec2 vUv; out vec3 vN; flat out float vTone;
void main(){ vec2 to=normalize(uEye.xz-aI.xy); float c=to.y, s=-to.x; float y=aP.y*aI.z; float x=aP.x*aI.z*aT.w; float sw=uWind.z*aP.y*aP.y*sin(uTime*1.1+aI.x*1.7+aI.y)*aI.z; float r=length(aI.xy); float h=uGround.y*(sin(aI.x*0.31+1.3)*sin(aI.y*0.27+0.4)+0.35*sin(aI.x*0.83-aI.y*0.61))*smoothstep(uGround.w,uGround.w*2.2,r); if(dot(aI.xy/r,normalize(uEye.xz+1e-4))>0.25) y=0.0; // jamais entre l'œil et l'animal
  vW=vec3(aI.x+c*(x+sw),aT.z+h+y,aI.y+s*(x+sw)); vUv=vec2((aP.z+aT.x)*uWind.w,aP.w); vN=normalize(vec3(-s,0.65,c)); vTone=0.9+0.2*fract(aI.x*7.3); gl_Position=uVP*vec4(vW,1.0); }"""
    const val CARD_F = LIGHT + """
in vec3 vW; in vec2 vUv; in vec3 vN; flat in float vTone; layout(location=0) out vec4 o; uniform sampler2D uCol; uniform vec3 uTint;
void main(){ vec4 t=texture(uCol,vUv); if(t.a<0.5) discard; vec3 alb=lin(t.rgb)*uTint*vTone; float s=shade(vW,vN); vec3 c=alb*(uSunCol*s*0.42+around(vec3(0.0,1.0,0.0))*0.6); o=done(air(c,vW)); }"""

    /** Poussières dorées, neige, plancton : des points doux. */
    const val MOTE_V = """#version 300 es
precision highp float; layout(location=0) in vec4 aP; uniform mat4 uVP; uniform float uTime; uniform vec4 uMote; uniform vec3 uDrift; uniform float uPx; out float vA; // boîte, taille, éclat, -
void main(){ vec3 p=fract(aP.xyz+uDrift*uTime+0.02*sin(uTime*vec3(0.7,0.9,0.6)+aP.w*40.0))*2.0-1.0; vA=(1.0-pow(max(abs(p.x),max(abs(p.y),abs(p.z))),4.0))*(0.35+0.65*fract(aP.w*7.0)); vec4 q=uVP*vec4(p*uMote.x+vec3(0.0,uMote.x*0.55,0.0),1.0); gl_Position=q; gl_PointSize=clamp(uMote.y*uPx/q.w,1.0,26.0); }"""
    const val MOTE_F = """#version 300 es
precision mediump float; in float vA; uniform vec4 uMote; uniform vec3 uTint; layout(location=0) out vec4 o; void main(){ float r=length(gl_PointCoord-0.5)*2.0; float a=smoothstep(1.0,0.0,r)*vA*uMote.z; o=vec4(uTint*a,a*0.0); }"""
}

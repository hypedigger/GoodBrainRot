#!/usr/bin/env bash
# fc.sh mesh axis real yaw pitch x0,y0,x1,y1 grid [cfg] : close view with grid
bash .tmp/musee/py.sh - "$@" <<'P'
import sys; sys.path.insert(0,".tmp/musee"); import rigs, rig
k,ax,real,yaw,pi,box,g=sys.argv[1:8]; ex=eval("dict("+(sys.argv[8] if len(sys.argv)>8 else "")+")")
rig.face(k,float(yaw),float(pi),[float(x) for x in box.split(",")],float(g),f".tmp/musee/f_{k}.png",dict(dict(glb=f".tmp/musee/mesh/{k}.glb",axis=ax,real=float(real),sym=False),**ex))
P

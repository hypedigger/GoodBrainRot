#!/usr/bin/env bash
# lk.sh id axis real grid views extra-cfg : look at a raw mesh
bash .tmp/musee/py.sh - "$@" <<'P'
import sys; sys.path.insert(0,".tmp/musee"); import rigs, rig
k,ax,real,g,vs=sys.argv[1:6]; ex=eval("dict("+(sys.argv[6] if len(sys.argv)>6 else "")+")")
rig.get=lambda q: dict(cfg=dict(dict(glb=f".tmp/musee/mesh/{k}.glb",axis=ax,real=float(real),sym=False),**ex)); rig.look(k,float(g),tuple(vs.split(",")))
P
bash .tmp/musee/py.sh .tmp/musee/four.py $1 .tmp/musee/l_$1.png $5

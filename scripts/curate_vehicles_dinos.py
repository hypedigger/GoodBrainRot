# -*- coding: utf-8 -*-
"""Noms et ordre relus à la main pour vehicles.json et dinos.json (du plus connu au plus rare)."""
import json, io

L = ["en", "fr", "it", "es", "ru"]
FIX = {
    "vehicles": {
        "order": "car bus train plane boat bike truck tractor fire_truck police ambulance helicopter motorcycle rocket ship excavator submarine crane_vehicle".split(),
        "names": {
            "motorcycle": "motorcycle|moto|moto|moto|мотоцикл",
            "truck": "truck|camion|camion|camión|грузовик",
            "submarine": "submarine|sous-marin|sottomarino|submarino|подводная лодка",
            "excavator": "excavator|pelleteuse|escavatore|excavadora|экскаватор",
            "crane_vehicle": "crane|grue|gru|grúa|подъёмный кран",
            "ship": "ship|paquebot|nave|barco|корабль",
        },
    },
    "dinos": {
        "order": "trex triceratops stegosaurus diplodocus brachiosaurus velociraptor pteranodon ankylosaurus spinosaurus brontosaurus parasaurolophus iguanodon allosaurus pachycephalosaurus dimetrodon compsognathus".split(),
        "names": {
            "trex": "T-Rex|T-Rex|T-Rex|T-Rex|Тираннозавр",
            "triceratops": "Triceratops|Tricératops|Triceratopo|Triceratops|Трицератопс",
            "stegosaurus": "Stegosaurus|Stégosaure|Stegosauro|Estegosaurio|Стегозавр",
            "brachiosaurus": "Brachiosaurus|Brachiosaure|Brachiosauro|Braquiosaurio|Брахиозавр",
            "velociraptor": "Velociraptor|Vélociraptor|Velociraptor|Velociraptor|Велоцираптор",
            "pteranodon": "Pteranodon|Ptéranodon|Pteranodonte|Pteranodón|Птеранодон",
            "ankylosaurus": "Ankylosaurus|Ankylosaure|Anchilosauro|Anquilosaurio|Анкилозавр",
            "parasaurolophus": "Parasaurolophus|Parasaurolophus|Parasaurolofo|Parasaurolofo|Паразауролоф",
            "spinosaurus": "Spinosaurus|Spinosaure|Spinosauro|Espinosaurio|Спинозавр",
            "diplodocus": "Diplodocus|Diplodocus|Diplodoco|Diplodocus|Диплодок",
            "allosaurus": "Allosaurus|Allosaure|Allosauro|Alosaurio|Аллозавр",
            "iguanodon": "Iguanodon|Iguanodon|Iguanodonte|Iguanodonte|Игуанодон",
            "brontosaurus": "Brontosaurus|Brontosaure|Brontosauro|Brontosaurio|Бронтозавр",
            "dimetrodon": "Dimetrodon|Dimétrodon|Dimetrodonte|Dimetrodonte|Диметродон",
            "pachycephalosaurus": "Pachycephalosaurus|Pachycéphalosaure|Pachicefalosauro|Paquicefalosaurio|Пахицефалозавр",
            "compsognathus": "Compsognathus|Compsognathus|Compsognato|Compsognathus|Компсогнат",
        },
    },
}
for name, fix in FIX.items():
    path = "app/src/main/assets/content/%s.json" % name
    data = json.load(io.open(path, encoding="utf-8"))
    assert {e["key"] for e in data} == set(fix["order"]), name
    for e in data:
        if e["key"] in fix["names"]:
            p = fix["names"][e["key"]].split("|")
            assert len(p) == 5 and "names" in e
            e["names"] = dict(zip(L, p))
        e["rank"] = fix["order"].index(e["key"]) + 1
    data.sort(key=lambda e: e["rank"])
    with io.open(path, "w", encoding="utf-8", newline="\n") as f:
        f.write("[\n" + ",\n".join("  " + json.dumps(e, ensure_ascii=False) for e in data) + "\n]\n")
    print(name, len(data))

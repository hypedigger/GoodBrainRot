# 🧠 GoodBrainRot

**An offline Android play-and-learn app for toddlers and young kids — in 5 languages.**

Instruments, picture quizzes, mini-games and drawing, wrapped in a colorful hub UI. Everything runs on the device: **no ads, no tracking, no account, no network**. The app holds no internet permission: it asks for `VIBRATE`, and for two more only inside the activity that uses them, when a parent allows it: the microphone (`RECORD_AUDIO`) to blow out the birthday candles and, in the parrot game, to repeat what the child just said (the sound stays in memory for the time of the reply), and the camera (`CAMERA`): the front one in *Magic Mirror*, where each picture is turned into a few numbers (mouth, eyes, head), then overwritten by the next one, and never shown; the back one in *A friend at home*, where the animal is drawn over the picture, which is kept only when the child takes a photo, in an album private to the app. Nothing is ever sent, no sound or video is saved, and these activities also work without them. Built in Kotlin + Jetpack Compose.

*(Yes, the name is a joke — this is the good kind of brain rot.)*

## Activities

- 🧠 **BrainRot, the mascot** — a little pink brain in real-time 3D who greets the child, follows the finger with its eyes, laughs when tickled, speaks with moving lips, cheers at the end of every round dances to whatever is played on the instrument, lives in a 3D doll's house to furnish with the coins won by playing, and brings a cake on the child's birthdays. It has moods through the day and ten costumes won by learning only.
- ✋ **Little hands** — for ages 3-4, nothing to read and no way to lose: **Scribbles** for toddlers from 18 months (one finger, a new colour at every touch, big undo and redo buttons, nothing else), matching socks and mittens on a washing line, sorting into baskets, smallest to biggest, and 18 photo puzzles in 4 to 12 pieces. Every instruction is spoken, a paper hand shows the gesture, and a wrong drop floats back home.
- 🎵 **Music** — piano (candy-coloured keyboard with a toy-piano sound or classic keyboard with a real piano, each with its own rows, keys and sound), xylophone (toy bars or wooden bars, one tap to switch), guitar (eight hand-drawn instruments — folk, pop, blues, rock, metal, psychedelic, ukulele, bass — with vibrating strings), and two MPC-style pads (hip-hop in C minor / electro in A minor, 24 pads each: drums, tuned 808 or synth bass, piano or synth chords, scratches, vocal shots and effects — CC0 samples plus original synthesis), all playable by tiny fingers; outside baby mode a gear on each instrument opens its settings right on the screen. A **Learn** section teaches short public-domain tunes on xylophone or piano (easy / medium / hard, listen button on each): songs are cut into sung phrases ("Au clair de la lune" / "mon ami Pierrot"): the app plays the first phrase and the child plays it back; then the app plays only the next phrase and the child plays everything from the start. Each phrase of note dots already heard can be tapped to replay just those notes and carry on from there (sound and lit bars/keys); after a mistake nothing is lost: the lesson simply waits for the right note, and the child can listen again without losing their place. The next group only comes once the current one has been played right.
- 🖼️ **Recognize** — guess the animal (~230 of them), vehicle, dinosaur or flower (50 garden and countryside flowers) from a photo, plus 196 drawn flags, 52 jobs, 12 mother-and-baby pairs, and listening quizzes (which animal cries, which instrument is playing); names in FR/EN/IT/ES/RU checked by hand and ordered from the most familiar to the most exotic, photos from Wikipedia/Commons (fully credited in [`CREDITS-ASSETS.md`](CREDITS-ASSETS.md)).
- 🔤 **Guess** — an **adventure map** whose chain of islands offers the activities in the right order for each age; letters, numbers, colors, shapes, counting; **Read and write** (from 5: trace letters and digits that then come alive, first sounds, first words) and **Maths** (from 7: counting to 100, comparing, adding and taking away, telling the time, paying at the shop, with a level that adapts by itself).
- 🔎 **Discover** — everything to explore without questions or scores: a **journey into the body** where a small submarine follows a bite of apple, a **journey into space** from the garden to Neptune with planets of the right relative size, **a friend at home** (a baby triceratops, a diplodocus, a rescue puppy, a kitten, a penguin or a tiger cub walks on the real floor through the camera); three pop-up books that unfold in 3D with a hero who looks like the child, an evening story built from a hero, a place and an object, both read aloud with each word lit as it is spoken; tap a photo of an animal or a vehicle to hear it (a switch on the screen says the name after the sound, or not). Every quiz has a spaced-repetition review mode, stars for first-try answers, gentle naming of what was touched on a mistake, and an album of the round's pictures at the end.
- 🎒 **One purse, one album, per child** — quizzes and music lessons pay coins (best for first-try answers and newly mastered words) that buy vehicles in the car game and tools in the zen gardener; a 266-sticker album fills with what the child really knows; a trophy room covers quizzes, music and every game. Scores, coins and unlocked items belong to each child profile, and an age band (3-4, 5-6, 7+) tunes difficulty and hides what does not suit yet. No streaks to keep, no timers, no real money.
- 🎮 **Games** — picked from a toy-like island rendered in animated real-time 3D that follows the phone's clock, from morning mist to lanterns and moonlight (cars racing on the circuit, a plane looping over the island, rotating observatory dome, bubbles popping in the lagoon, lighthouse beam) where each game has its own place (airport, race track, harbor, zen garden, bubble lagoon, observatory, lighthouse for trophies), with a second island at the end of a wooden bridge and a third one, the Wonder Island, at the end of a path of pebbles — drag the little hot-air balloon at the bottom to orbit around the island and tilt the view, and tap the scenery (palm trees dropping coconuts, a gull, a crab, a leaping dolphin, spinning windsock…) for small surprises: soap-bubble popping rendered in real-time 3D (iridescent bubbles, five animated worlds whose scenery grows richer as bubbles are popped, a golden ten-tap bubble with a surprise inside, and a two-player mode on one screen, face to face or side by side, that ends with one shared total), star rain, a match-three game with wobbly jelly animals (72 levels over six worlds with ice, honey, balloons and eggs, plus a calm mode, and a board that never gets stuck), a sticky ball that rolls up everything it touches, from buttons to houses, and names it aloud, a watermelon slingshot with 32 block towers to topple and count, a frog astronaut that climbs to the moon by counting clouds, a snowy long-throw game measured in numbers, a forest arena, a sunlit clearing or a lantern garden at night, where a furry animal the child picks and dresses plays short, harmless matches with ferns, pine cones and mushrooms, with 15 of its 16 powers earned by learning in the quizzes, a drift-only boat racer on clear real-time water with fish schools, turtles, rays and whales under the surface (gamepad-style controls: a left/right D-pad and a Drift button — the longer the drift the bigger the turbo, and left/right tightens or widens the slide; islands, reefs, mangroves, cliffs and a rock arch shape the course; older touch schemes still selectable; golden starfish to collect, turbo bubbles, optional mini-map), a cute shmup (squadron waves, bosses that cycle through several bullet patterns, score attack and boss rush), a 3D arcade racer (8-car races with live positions, time trial with bronze/silver/gold medals, mirror and turbo variants, cup boss duel, risk-or-calm forks, podium and championship points over five 4-race cups, slipstream, coin wallet with unlockable rides, paints and boost trails, driver ranks, three missions per circuit, cup-end surprise chest and a 71-sticker album, an illustrated world map to pick the cup, tunnels, bridges and crests that make the car hop, light that shifts from morning to night during the race, 20 circuits each with its own twist and its own mid-race set piece (giant T-Rex, leaping whale, UFO, lava rain…), a real finish line with crowd and grandstands, tap-to-burn four-level boost gauge built into the boost button, animated podium ceremony, rocket start, themed spring pads with mid-air spins, per-ride stats, slow-motion on big hits, takedowns and revenge on rival racers, bounce chains on traffic, item boxes with bombs/laser/flamethrower/magnet/shield, hand-designed road patterns, ghost racer, a real-time 3D race mode on three rainbow tracks with banked turns and loops, 2-player split screen with a face-to-face layout in portrait), a zen gardener (a fully 3D topiary where you clip dead shoots off a leafy sculpture turning on its stone plinth in a spring zen courtyard, a 3D hedge rush where shoots burst out of a leafy wall under the eye of an animated gardener holding the tool bought in the workshop — up to a legendary flame sword, and a fully 3D slicing mode where fruit, bamboo, logs and hives split along your finger and show their insides) — plus a trophy wall gathering stars and dated records.
- 🐉 **Dragon Flight** — fly on a dragon's back through eight lands, from a valley of giant bridges to a night of floating islands: hold a finger to beat the wings, slide to turn, light the beacons, pass through the gate that bears the right number or letter, free a baby dragon; there is no way to lose, and stars unlock four more dragons
- 🧹 **Flying broom** — a young wizard glides through ruins, woods and castles: hold a finger to climb, lift it to come down
- 🌗 **Sun and Moon** — two players face to face over one phone or tablet, each side with questions of its own level, so a small child can play against a big one
- 🔮 **Marble machine** — place rails, drums and other parts, drop the marble and watch it roll all the way down
- 🕳️ **The hungry hole** — a hole that swallows a toy town, from crumbs to the castle, and grows as it eats; everything comes back at the end, and a tap on what was swallowed says its name
- 🐘 **The living museum** — 14 animals in 3D, two dinosaurs among them, to turn around, touch and listen to: each part of the body moves and tells what it is for, and a true-to-scale view sets them beside a child and a car
- 🌈 **Colour hunter** — "find me something red!": the child points the camera at real things around the house, the app names the colour, cuts the object out and sticks it in an album; pictures never leave the phone, and a drawn house replaces the camera for those who prefer
- 🧪 **The little laboratory** — a foam volcano, magnets and iron filings, a prism that splits light, a tank where things float or sink: experiments to touch, get wrong and start again, with a card to try some of them for real with a grown-up
- 🧊 **Cubidoo** — three floating islands made of cubes to build on, with running water, day and night, animals, a character to walk around with, and 14 plans to copy, mirror and count
- 🎨 **Create** — a **magic mirror** where one of 12 animals and dinosaurs in 3D pulls the same faces as the child, live; a **parrot** game where the mascot repeats what the child says; a clear box where sand, water, snow, seeds and lava flow, mix and react under the finger; and a drawing studio: crayon, felt pen, paint and glitter that each look like the real thing, 30 colours, paint pot, eraser, undo/redo, 49 stamps to move, resize and turn with two fingers, and 18 colouring pages whose fills never leak. Every child has their own gallery; drawings are kept automatically and stay on the device.
- 👨‍👩‍👧 **Parent corner** (behind a 3-second gate): screen-time view, per-category mastery, "classic → exotic" spaced introduction of new items.
- ⏸️ **One pause for every game** — back never loses a game: resume, start again, quit, sound on/off; one sheet per child in two-player games.
- 👶 **Baby mode** pins the screen so random taps can't leave the app.
- Multiple child profiles, all local. The first launch opens with a short film, then asks for the child's age and birthday; the date is only used for the birthday animation.
- Menus and islands follow the seasons, with small celebrations that parents can switch off.
- Made for phones and tablets, upright or lying down, with scenery that reaches the screen edges.

## Building

```bash
git clone https://github.com/hypedigger/GoodBrainRot.git
cd GoodBrainRot
# open in Android Studio, or:
gradlew.bat assembleDebug
```

Content is **data-driven**: `app/src/main/assets/content/*.json` + images per category.
Optional content scripts (PowerShell):

- `scripts/fetch_content.ps1` — fetch Wikidata names and Wikipedia images for new entries.
- `scripts/curate_animals.py`, `scripts/curate_vehicles_dinos.py` — the hand-checked names and display order (run after a fetch; they overwrite Wikidata labels).
- `scripts/normalize_sounds.py` — bring every animal and vehicle sound to the same loudness, with clean fades (needs ffmpeg, path given in the `FFMPEG` environment variable).
- `scripts/build_mpc_kits.py` — rebuild the two MPC kits (downloads the CC0 sources, synthesizes the tuned pads, balances and encodes them).
- `tools/content-admin/serve.ps1` — local web admin to spot missing images/translations.
- `scripts/smoke_test.ps1` — installs the debug APK on an emulator/device, opens every hub and every activity, and fails if anything crashed.

## Download
Get both files from the [latest release](https://github.com/hypedigger/GoodBrainRot/releases/latest) (Android 10 or newer):

1. **GoodBrainRot.apk** — the app itself. It never goes online.
2. **GoodBrainRot-Updater.apk** — optional: it installs the next versions and usually downloads only what changed.

## Updating
The app itself never goes online. A separate 0.2 MB companion app, **GoodBrainRot Updater** (`updater/`), compares the installed app with the new version, downloads only the parts that changed (usually a few MB instead of the whole APK), rebuilds the APK, checks its hash and signature, and hands it to Android's installer. Profiles and scores are kept. It reads either the latest GitHub release or a PC address you type in.

- `python scripts/publish_pc.py` — build the `light` variant and prepare the files for a local server.
- `python scripts/publish_release.py` — build and check the `public` variant for a GitHub release (dry run unless `--publish` is given).

## Licenses & credits

Code: [MIT](LICENSE). Asset licensing is documented in [`CREDITS.md`](CREDITS.md) (tooling, fonts, samples) and [`CREDITS-ASSETS.md`](CREDITS-ASSETS.md) (per-image Wikimedia Commons attribution — author and license for every photo). The app shows all of it in Options > Credits: that screen is generated from those two files at every build, which fails if a bundled photo, sound, font or library has no credit line.

The app's voice clips were generated locally with Qwen3-TTS (Qwen3-TTS-12Hz-1.7B-Base by the Qwen team, Apache-2.0 licence); only the resulting audio clips are included.

## Support

If GoodBrainRot bought you a quiet car ride:

[![ko-fi](https://ko-fi.com/img/githubbutton_sm.svg)](https://ko-fi.com/hypedigger)

The same link lives in the app (Options → General → **☕ Support on Ko-fi**; it just opens your browser). A small reminder pops up on the home screen at the 10th launch, then every 100 launches — one tap to close, a "Don't ask me again" box to silence it for good, and it never shows while Baby mode is on.

# Create: Signalworks

[简体中文](README.md) · **English**　|　0.5.2 · Minecraft Java 1.21.1 · NeoForge

Connect switches, base stations and cameras to a Create Electro Energetics (CEE) grid. Run fiber to your workshop and operate it from a handset. Watch pandas by a lake 587 blocks away, send a robot out to mine or follow raw gold through a furnace line.

[Download the mod](https://github.com/creeper349/Create-Signalworks/releases/download/v0.5.2/signalworks-0.5.2.jar) · [Showcase world](https://github.com/creeper349/Create-Signalworks/releases/download/v0.5.2/Signalworks-Showcase-0.5.2.zip) · [Simplified Chinese resource pack](https://github.com/creeper349/Create-Signalworks/releases/download/v0.5.2/Signalworks-zh_CN-0.5.2.zip)

[Download the play bundle](https://github.com/creeper349/Create-Signalworks/releases/download/v0.5.2/Signalworks-0.5.2-Play.zip) · [All releases](https://github.com/creeper349/Create-Signalworks/releases) · [Offline documentation](https://github.com/creeper349/Create-Signalworks/releases/download/v0.5.2/Signalworks-0.5.2-Docs.zip)

![The visitor handset at the science center entrance shows pandas, salmon and a wooden bridge through camera C07](docs/images/lake-en.png)

| Goal | Start here |
| --- | --- |
| Try a working network | [Science center visitor guide](docs/Exhibition.en.md) · Open hotbar slot 1, select **Devices** and find C07 |
| Build your own | [First network](#your-first-network) · [Power and wiring](#power-poles-and-cables) · [Radio coverage](#radio-coverage-and-routing) |
| View cameras, operate devices and cast media | [Terminals and devices](#terminals-and-devices) · [Workshop automation](#workshop-automation) |
| Program a robot | [Tasks and Python API](docs/Robots.en.md) · [Four sample programs](examples) |
| Run a server or develop the mod | [Server settings](#server-settings) · [Power, cabling and factory benchmarks](docs/Benchmarks.en.md) · [Build and test](#build-and-test) |

## Installation and languages

1. Use **Java 21** with **Minecraft 1.21.1**. Tested combinations use NeoForge 21.1.249, Create 6.0.9 or 6.0.10 and Create Electro Energetics (CEE) 1.21.1-1.1.1. Optional mods include JourneyMap 6.0.7 or 6.0.9 for base station markers and JEI for recipes.
2. Place Create, CEE and `signalworks-0.5.2.jar` in the instance's `mods` folder. Use the same version on the server and each client. Back up your world before replacing an older JAR. The 0.5.0 and 0.5.1 showcases still work. Legacy fiber blocks, eight-port patch panels and wireless variants retain their registry IDs and connections.
3. **English (US) and Simplified Chinese are built in.** Switch between them under **Options → Language**. For a separate Chinese override, leave the resource pack zipped, place it in the client's `resourcepacks` folder and enable it under **Options → Resource Packs**. Move it above other packs that translate Signalworks and select Simplified Chinese.
4. Take equipment from the Signalworks creative tab. Hover over an item with a Ponder prompt and hold Create's Ponder key (**W** by default). Seventeen scenes in both languages walk through wiring, assembly, operation and troubleshooting.

**Rendering compatibility.** Release 0.5.1 fixed a startup crash and missing camera terrain with Sodium 0.6.13. Camera switching was tested in that release with Iris 1.8.12 (no shader pack enabled), Distant Horizons 2.2.1-a and JourneyMap 6.0.7 together. The feed draws the chunks it receives. The player's world keeps its distant terrain and map.

## Your first network

1. Place a Fiber Switch, a Workstation, a compact base station, a camera and a Handset Charging Dock. Set the CEE creative source to **220 V**. Its default 300 V exceeds the devices' operating range. Use CEE wire to connect one source terminal to A on each device and the other to B. Right-click a device with the Network Tester to check its readings.
2. Hold a Fiber Spool and right-click a switch port, then the workstation's optical port. Connect the station and camera to two more switch ports. The Fiber Switch has eight ports and the Core Switch has 24. Power the switch to forward traffic.
3. Right-click the workstation with an empty hand. Under **Devices**, select the camera, choose **Pair** and then **Open Camera**. Use the handset on the dock to charge it. Right-click in the air to open it. The handset joins through the base station. Pair each terminal separately.
4. Rename a name tag on an anvil and use it on a device. Search by name, type or position in the directory. Use the star filter to see paired devices. Owners can sneak and right-click a side with an empty hand to toggle sharing on this network.
5. Workstations, cameras, redstone controllers, printers, turrets, speakers, LCDs, industrial machines and smart home devices accept Wireless Network Cards. Use a card on the device to install it. Sneak and right-click the top with an empty hand to retrieve it. A working fiber link takes priority. Switches and base stations use fiber uplinks. The handset dock only needs power.

## Power, poles and cables

### Electrical supply

Fixed devices connect directly to CEE's circuit solver through its native terminals and electrical model. Between **110 and 250 V** they draw constant power for the current operating state. AC uses an RMS voltage across ticks and DC uses the voltage magnitude. Outside that range, the load disconnects while a high-impedance input keeps measuring voltage. Allow a few ticks to about two seconds for startup and changes in load.

On a three-phase brush, terminal 0 is neutral (N) and terminals 1, 2 and 3 are the phases. Connect ordinary devices between N and one phase. Right-click a three-phase brush or distribution box with the tester to read phase-to-neutral voltage, line-to-line voltage, phase separation and phase order.

| Devices in order | Operating power in the same order |
| --- | --- |
| Fiber Switch, Core Switch | 22 W, 52 W |
| Compact, medium-range and long-range base stations | 18 W, 55 W, 140 W |
| Workstation, handset dock, printer | 16 W, 48 W, 30 W |
| Fixed camera, ceiling PTZ camera, turret | 9 W, 16 W, 64 W |
| Redstone controller, network speaker, single LCD | 4 W, 14 W, 24 W |
| Electric furnace, furnace array controller, robot dock | 800 W, 32 W, 500 W |
| Sensor, logic controller, access reader, lamp, storage rack | 5 W, 14 W, 6 W, 18 W, 85 W |

### Exposed runs and towers

- A spool holds 512 blocks of fiber. A single span can reach 128 blocks. Place a Fiber Jack against a block face. Keep using jacks on the desired positions to fit up to eight independent jacks in one block space. Each accepts two cables and acts as an anchor or splice. Jacks contribute distance to the route. Use powered switches for branches.
- Sneak and right-click with the spool to cancel a selection or remove a cable. Sneak and right-click with an empty hand to remove a jack. To trace a route, sneak and right-click the first device with the Network Tester, then click the other normally. The result shows length, switch count and bottleneck capacity.
- The Line Surveyor builds a 10-block distribution pole, an 18-block double-circuit tower or an 11-block radio mast. Sneak and right-click the air to cycle designs. The preview starts on the top face of the target block. In Survival, collect the listed materials, right-click the air to pack them, then use the tool on the ground. Sneak-use in the air to unpack. In Creative, select the design and build directly.
- Three-phase pin crossarms, four-wire distribution crossarms, service drop brackets and insulators carry CEE terminals. A low Twin Fiber Saddle supports two independent fiber runs. Use a Create wrench to rotate fittings after wiring.
- Enable the optional **Signalworks · CEE Distribution Fittings** pack to match selected CEE parts to the colors and surface detail of the Signalworks poles. It leaves the original CEE files intact.

### Concealed wiring

1. Place a Power and Fiber Service Box by the wall and attach the external lines. Right-click in the air with a Concealed Cable Reel to cycle between twin power, single conductor and concealed fiber. Twin power connects 0 to 0 and 1 to 1 between two-terminal devices. Select each conductor separately at a multiphase terminal.
2. Click the starting port, each bend inside a wall or floor and the destination port. Each run allows up to 64 blocks and eight bends. The reel holds 512 m. Twin power consumes the lengths of both conductors. The route stores bend coordinates and leaves the building blocks in place.
3. While routing, sneak and right-click a block to undo the last step or right-click the air to cancel. When idle, sneak and right-click a port to remove its concealed line. Hold the reel or tester to reveal nearby concealed wiring. Put it away to return to the ordinary view.
4. Resistance follows the standard CEE conductor and total routed length. The 16 A thermal protection accumulates overload over time. After a trip, reduce the load and sneak and right-click an endpoint with the tester to reset. An exposed CEE wire between the same endpoints takes priority. Removing an endpoint clears the connection. Editing a wall along the route keeps it.

## Radio coverage and routing

Compact, medium-range and long-range stations have straight-line limits of **512, 1,024 and 2,048 blocks**. Elevate stations to clear ridges. When a receiver refreshes, a worker thread samples cached surface heights along the path. The model accounts for penetration depth, obstruction position, close-range smoothing and diffraction. Unknown columns initially count as open terrain. Chunk loads and block changes refresh the cache.

Contributions from stations on the same fiber network combine. Other networks contribute interference. A 15% handoff margin reduces switching between similar signals. The three radio tiers simulate 100, 500 and 1,000 Mbit/s. A Fiber Switch handles 1,000 Mbit/s and a Core Switch 10,000 Mbit/s. A full-rate feed reserves 20 Mbit/s in each direction. Endpoints, switches and stations along the path share their respective bandwidth. Control commands use a separate queue.

The server persists wired connections. A background thread recomputes routes in affected areas and looks for alternatives after a break. Switches and stations in unloaded chunks keep forwarding as long as CEE supplies power. Network status and the device directory sync on changes. Recipes, entity behavior and redstone still follow Minecraft's chunk activity rules.

With JourneyMap installed, the minimap and fullscreen map can show visible stations in the same dimension within 2,048 blocks. Bright markers indicate power and fiber connectivity. Gray markers indicate offline stations.

## Terminals and devices

### Handsets, workstations and messages

Each handset has a UUID, inbox and pairing history. Its 600 J battery uses about 1 J/s while you operate the terminal in Survival. The ID stays with the item as you pick it up, drop it, move it in a menu, put it in robot cargo or equipment, or store it in an ordinary container. Destroying a dropped handset, letting it despawn, clearing its inventory slot or losing it from tracked storage triggers cleanup of the corresponding communications records.

- **Messages** is live chat on the current network. **Inbox** reaches across networks and dimensions. Offline terminals receive mail when they reconnect.
- Select a terminal in **Contacts** for a private message. Shift-click contacts to add members or enter comma-separated IDs. Enter the group name and choose **New Group**. Leaving the recipient blank broadcasts to all registered terminals on the server. Each terminal keeps the latest 32 messages.
- Click a text message to read it. Scroll long messages with the wheel or arrow keys. **Reply** fills in the sender or group ID. Shift-click an attachment to read its caption, copy text or reply.
- Send text, pictures, three-second voice clips or locations. The client converts PNG and JPEG uploads to JPEGs up to 320 pixels on the longest side and 24 KB in size. Voice clips use the local microphone. Click a picture to view it, a clip to play it or a location to copy its coordinates and dimension.
- Use paper or a plain book on a printer to load one item. Sneak to load a stack. Enter text on a paired terminal and choose **Print Note** or **Print Book**. Right-click the printer with an empty hand to collect the result.
- The Network Speaker plays chimes, alarms and three-second voice announcements. Record, play, replay or stop from a terminal. The sound originates at the speaker and carries up to 32 blocks. Adjust it with the **Blocks** volume slider. A power cut stops playback. The speaker retains its latest recording.
- A Redstone Controller supplies a front output of 0–15. Loss of power resets the output to zero. On reconnection it resumes the previous setting.

### Cameras and photos

A fixed camera looks in the direction of its block. Install a ceiling PTZ camera under a full support face. It pans through 360° and tilts ±45°. The auxiliary light emits light level 15. Press **F** to enter or leave full screen. **Take Photo** saves the current view without terminal controls to `screenshots/signalworks-camera-*.png` in the game directory. Click the standard screenshot link in chat to open it.

For a remote camera in the same dimension, the server temporarily holds chunks around the lens. The client uses Minecraft's `GameRenderer.renderLevel` to draw terrain, block entities, lighting, weather, particles, moving entities, contraptions and cables from the camera's surroundings. The feed waits for the central 5×5 chunks and nearby models. Fog recedes as the rest loads. By default, entities simulate in a 5×5 area and extra terrain fills a 9×9 view. The camera releases its tickets after the last viewer leaves. Ordinary unloading rules then apply. Your character stays by the terminal.

Signal quality and shared bandwidth determine the simulated frame rate of 2–60 fps and added latency of 0–500 ms. World state is sampled up to 20 times per second. The image is 16∶9, up to 1920×1080. The server controls view distance. Moving mobs, weather, smoke and machinery reflect their state at the time of sampling. Check third-party shaders and custom modpack renderers with your own setup.

### Turrets

Connect a Network Turret to power and the network. Right-click with arrows, snowballs or other ammunition to load one. Sneak to load a stack. Modpacks can add items to the `signalworks:turret_ammunition` tag. Use a Turret Camera Module to install a camera along the firing axis. Sneak-use the same type of module to remove it.

In manual mode, set yaw and tilt and press **Fire**. Automatic mode selects the nearest visible hostile mob within 24 blocks and the turret's tilt range. Aim accounts for the per-tick drag and fall of vanilla arrows and snowballs. Lower launch power shortens the effective range.

Under **Devices → Network Turret → Targets**, enter up to 16 comma-separated entity IDs such as `minecraft:zombie,minecraft:skeleton`. Clear the list to restore the hostile-mob filter. The device panel and camera feed both offer launch power from 25% to 100% in 5% steps. Initial speed scales linearly with the setting. The electrical load remains 64 W.

### LCD video walls

Mount each LCD on a solid vertical face. Power each panel and connect it by fiber or wireless card. Coplanar panels facing the same way form a single screen when they fill a rectangle up to 8×8. The directory shows one entry per wall, preferring an online panel that is already paired.

Right-click with a Create wrench to separate the panels and restore their individual pairings. Click again to rejoin them. The top-left panel, viewed from the front, stores the wall content. A powered screen emits light level 15 when on. Switching it off or disconnecting power preserves its content. A paired terminal can cast scrolling text or add up to four pictures to a slideshow.

## Workshop automation

### Furnaces

The Electric Furnace processes ordinary smelting recipes in half their usual time. Right-click with an empty hand to open the inventory. Feed from above or the sides and extract underneath. The heater draws 800 W while running. It disconnects when idle, out of input or blocked. A power interruption preserves progress. Collect output manually to receive experience.

Join furnaces belonging to the same owner face to face, including vertical stacks. Place a Furnace Array Controller on any side. Each controller manages up to 64 furnaces. Wire power to every unit. The controller handles the shared input and output and provides the network connection for the array. From the terminal, start or pause production, set a batch size and input filter, and check progress, output, power use and estimated time. Leave the batch blank for continuous production.

- **Fast** uses as many free furnaces as possible.
- **Eco** adjusts concurrency to the remaining input.
- **Power Cap** limits simultaneous heaters. Two active furnaces and their controller draw 2 × 800 W + 32 W.

### Field robots

Each Field Robot has 40 health points, 27 cargo slots, player equipment slots and a 500 kJ battery. Deploy it within radio coverage, then select and pair it under **Robots**. It can follow, mine, fill a volume, build from a blueprint, fell logs, harvest and replant, haul items, patrol, guard or return. A CEE-powered dock charges nearby robots. A spare battery pack adds 100 kJ and an iron ingot restores six health points.

Drag a UTF-8 `.py` file into the programming screen, save a draft, run it, pause, resume or export it locally. The built-in interpreter implements a game-oriented subset of Python 3 and exposes the `robot` and `network` APIs. See the [robot guide](docs/Robots.en.md) for tasks, supported syntax, execution limits, checkpoints and examples.

### Sensors, automation and storage

- A Multi-sensor reads players, hostiles, ambient light, the inventory below, precipitation, time of day or rear redstone. Its front outputs the reading. The owner can sneak-use an Access Card to enroll it on a reader. A card holds up to 16 readers. Tapping the card produces a three-second redstone pulse. Revoke access remotely.
- A Programmable Logic Controller holds four rules. Pair the controller, inputs and outputs on the same terminal. Use a threshold to turn on a lamp when someone enters a room or trigger the speaker when a container fills. Outputs include lamps, redstone, LCDs, speakers, furnaces and camera lights. Linked devices must be loaded, powered and on the same network.
- The Network Storage Rack has eight bays for text, pictures, voice clips, Python programs and blueprints. Use the `.py` extension for programs. Pictures and voice clips arrive in the retrieving terminal's inbox. Use a Flash Drive on the rack to copy the selected file. Sneak-use it to import. Use a blueprint to archive it.
- Furnish a control room with operator desks, chairs, dual monitors, keyboards, server bays, cooling cabinets, raised floors, cable trays, partitions and ceiling panels. Items marked **Decor** serve as furnishings.

## Server settings

Edit `signalworks-server.toml` in the game configuration directory and reload the world. Larger view distances increase terrain generation, initial transfer and client mesh costs.

| Key | Default | Range | Effect |
| --- | ---: | --- | --- |
| `cameraRadius` | 4 | 2–8 | Visible chunk radius, giving a 5×5 to 17×17 view |
| `cameraSimulationRadius` | 2 | 0–8 | Entity simulation radius, capped by the visible radius |
| `activeCamerasPerDimension` | 4 | 1–24 | Distinct cameras being watched per dimension |
| `viewersPerDimension` | 16 | 1–128 | Total viewing terminals per dimension |
| `activeRobotTickets` | 32 | 0–256 | Robots allowed to request work chunks per dimension. Zero disables these requests. |
| `adaptiveThreePhaseSampling` | false | true / false | Increase CEE sampling on all circuits in a dimension with high-speed three-phase generation and Signalworks loads |

## Build and test

Run the following PowerShell commands from the project root containing `gradlew.bat`. Use JDK 21. Put one Create JAR and one CEE JAR in `reference-mods`. You can point `-PreferenceMods` at another folder containing both. The development client loads any other JARs in that directory too. The first build downloads dependencies including NeoForge and the JourneyMap API. Use `--offline` once the cache is ready.

```powershell
$mods = (Resolve-Path .\reference-mods).Path
.\gradlew.bat build gameTestClasses probeClasses "-PreferenceMods=$mods"
.\gradlew.bat runGameTestServer -PtestCase=clean01 "-PreferenceMods=$mods"
.\gradlew.bat runCameraQa "-PreferenceMods=$mods"
.\gradlew.bat runPonderQa "-PreferenceMods=$mods"
```

Look for the mod in `build/libs`. On Linux and macOS use `./gradlew`. To use a local JourneyMap API, supply `-PjourneyMapApiJar=path-to-api-jar`. For runtime integration tests also pass `-PjourneyMapTestJar=path-to-mod-jar`.

### Testing and packaging the showcase

- `src/gameTest` contains server and scene tests. Set distinct `-PtestCase` names for isolated server worlds. The client tasks are `runVisualQa`, `runIndustryQa`, `runSmartQa`, `runLineQa`, `runCableQa`, `runCameraQa`, `runWildQa` and `runPonderQa`. Their screenshots go to `run/<scene>/screenshots`, for example `run/cameraQa/screenshots`. See the [benchmarks](docs/Benchmarks.en.md) for performance experiments.
- `src/probe` drives an independent visitor client against the packaged JAR. The commands below generate, package and visit the showcase. Replace `world-folder-name` with the name created under `run/exhibitionQa/saves`. The asset tools use Python 3.11. The robot editor runs on the built-in interpreter.

```powershell
python -m pip install Pillow numpy nbtlib
python -X utf8 tools/check_assets.py
.\gradlew.bat runExhibitionQa -Pmuseum=full -Ptour=complete "-PreferenceMods=$mods"
python -X utf8 tools/tour.py --pack "world-folder-name"
python -X utf8 tools/tour.py --test monitors --mods "$mods"
python -X utf8 tools/release.py
```

Choose `entry`, `field`, `monitors`, `home`, `robot`, `factory`, `range` or `compact` for `--test`. Compact mode uses a 960×720 window with GUI scale 3. For the full tour, pass `--test all --mods "$mods" --journeymap "path-to-journeymap-jar"`. Play and source archives go to `build/distributions`. The offline gallery uses `tools/handbook.py` and `markdown-it-py` to render the manuals as web pages.

### Models and assets

The source includes models, PNGs, translations, recipes and Ponder structures. Materials use a 16-pixel base density, panel details use 32-pixel atlases and smaller parts use UV areas matched to their visible size. Regenerate resources with `tools/generate_assets.py` and `tools/ponder.py`. Run `tools/check_assets.py` to check references, texture regions, recipes and Ponder text.

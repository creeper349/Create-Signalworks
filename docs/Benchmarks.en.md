# Signalworks 0.5 integration and performance tests

[Create: Signalworks](../README.en.md) · [简体中文](Benchmarks.md) · **English** · [Field robots and Python](Robots.en.md)

## Choosing settings for your world

- For everyday power distribution, use 220 V DC from Create Electro Energetics (CEE). The three-phase exhibit runs at 36 rpm with two rotor sections and three stators per section. Connect each device between one phase and neutral (N). Spread the devices across all three branches. Right-click the three-phase brush or four-terminal distribution box with the Network Tester and wait 64 game ticks for a reading.
- Devices accept **110–250 V** across their terminals, inclusive. For DC the mod uses the absolute voltage and for AC it uses the root mean square (RMS) voltage. The exhibit delivers about 220 V between a phase and N. Between two phases it delivers about 381 V, which disconnects the device’s working load. All values here describe the in-game simulation.
- For a standard 36 rpm three-phase generator, CEE’s default `microTicks = 1` is sufficient. For faster rotors, try `microTicks = 2` or enable `adaptiveThreePhaseSampling` in `signalworks-server.toml`. Adaptive sampling defaults to off. When needed, it increases the sampling rate for every circuit in that dimension. DC-only grids use the CEE setting.
- Concealed wiring works well for indoor routes with multiple bends, tight wall cavities or many visible cables. Exposed cables suit short, straight overhead runs. Concealed wiring reduces the number of intermediate connections, the amount of cable data sent to clients and the amount of drawing in normal play.

## Test conditions and units

The test system ran Minecraft 1.21.1, NeoForge 21.1.249, Java 21, Create 6.0.9 and Create Electro Energetics 1.1.1 on a Windows laptop with a Ryzen 9 8945HX. Unless specified otherwise, each run started a fresh world on a standalone NeoForge GameTest server. All devices went through the normal block, power and network lifecycle. JVM compilation, asynchronous tasks and operating system scheduling contributed to variation in the samples.

CEE solver times came from `SimulationTicker.profiler.getSolverNanos()` inside `FinishElectricSimulationEvent`. Server tick times came from Minecraft’s `getTickTimesNanos()`. These measurements overlap because some work runs asynchronously. P50 and P95 are the times within which 50% and 95% of samples finished, respectively. Timings are in microseconds unless labeled otherwise. There are 1,000 μs in 1 ms. GameTest uses an accelerated clock, so these results are most useful for comparing equal workloads. Client frame rates also depend on the GPU, render distance and rendering mods.

## Three-phase generation and constant-power loads

The [generator fixture](../src/gameTest/java/com/mcdev/signalworks/AcFixture.java) places a Create Creative Motor, two CEE alternator rotor sections and an east-facing three-phase brush in a line along the X axis. Each section has three stators facing the rotor, one above, one below and one to the south. CEE copper wire runs from the brush to the loads. Terminal 0 is neutral. Terminals 1, 2 and 3 supply a 22 W network switch, a 16 W workstation and a 9 W fixed camera, respectively. A Redstone Controller between terminals 1 and 2 serves as a line-to-line reference load.

### Standard generator

At 36 rpm with one CEE solve per game tick, the test recorded 256 consecutive ticks after the circuit settled. Phase-to-neutral RMS voltages were 219.67, 220.31 and 219.79 V. Line-to-line voltages were 381.16, 381.36 and 380.25 V. Adjacent phase angles differed by 120.06°, 120.11° and 119.82°. Multiplying voltage by measured branch current for each sample and averaging the products gave 21.95, 16.06 and 8.99 W. All three phase-to-neutral loads stayed online for 256 ticks each. The line-to-line reference load was online for 0 ticks.

With one sample per tick, CEE reports signed instantaneous voltage. With multiple samples it reports the RMS value over the tick. Checking each tick’s reading directly caused repeated dropouts on normal AC. Before the change, at one sample per tick, the three devices were online for only 51, 51 and 52 ticks. Signalworks now estimates AC voltage with a Blackman-weighted RMS over 8–32 ticks and adjusts CEE load resistance using `R = U²/P`. Steady DC takes a faster path. Give the meter one to two seconds to settle after switching on power, changing speed or making a large change to the load.

| Action | Voltage at the loads | Observed behavior |
| --- | --- | --- |
| Disconnect the second phase | 219.92, 0, 219.93 V | The switch and camera stayed online. The workstation went offline. |
| Reconnect the second phase | About 219.92 V on each phase | All three phase-to-neutral loads came back online. |
| Slow to 14 rpm | 85.53 V phase-to-neutral, 148.14 V line-to-line | All three phase-to-neutral loads stopped. The line-to-line reference load came online. |
| Increase to 48 rpm | About 293 V phase-to-neutral, 508 V line-to-line | All four loads stopped. |
| Stop the rotor | 0 V | All loads stopped. |
| Reverse to −36 rpm | About 220 V on each phase | All three devices recovered. The phase sequence changed from 1→3→2 to 1→2→3. |

### Heavy loads and voltage thresholds

A separate test added six Electric Furnaces split evenly across the three phases. At each speed the test recorded 128 ticks after stabilization, giving 768 furnace samples per group.

- At 36 rpm, the furnaces received about 218.47 V and drew an average of 800.0 W each. All 768 samples showed active heating.
- At 18 rpm, the RMS voltage was about 109.97 V and all furnaces stopped. At 19 rpm, it was about 114.44 V and all furnaces heated.
- At 41 rpm under load, the switch received about 249.18 V and the furnaces about 249.04 V. All stayed online. Removing the furnace load let the voltage rise to 250.47–250.50 V. The switch stayed disconnected for 64 consecutive ticks.
- At 43 rpm, the voltage reached about 262.7 V and all loads stopped.

The heavy-load test passed with `microTicks` set to 1, 4 and 8.

### High-speed rotor

A generator with one rotor section and three stators ran at 36, 48, 54, 60, 62, 64, 66, 68, 72, 80 and 84 rpm in sequence. At high speeds, sampling once per tick can repeatedly hit the same points on the voltage waveform. At 64 rpm, the three devices were online for only 95, 16 and 65 of 128 ticks with a single sample. Adaptive sampling raised the rate to two samples per tick. The three RMS readings were 195.77, 195.26 and 195.44 V, and all devices stayed online for 128 ticks each. Operation was also stable at 72 rpm. At 84 rpm the voltage reached about 257 V and overvoltage protection engaged.

Every five ticks the adaptive routine checks CEE three-phase generators producing power. If the dimension contains Signalworks loads, it divides the highest absolute rotor speed by 56 and rounds up to set the minimum number of samples, capped at 32. A higher CEE setting remains in effect. This rule was tested with the CEE 1.1.1 three-phase generator. For large networks running at a fixed speed, a low fixed sampling rate may be sufficient.

### Scaling the grid

After 180 ticks of warm-up, each run recorded 400 ticks. Extra Redstone Controllers were spread evenly across the phases to bring the total to 28 and then 94 powered devices. The table shows one run at each sampling rate. Each cell gives CEE solver P50 / P95.

| Samples per tick | 60 nodes (μs) | 192 nodes (μs) |
| ---: | ---: | ---: |
| 1 | 38.4 / 164.1 | 139.7 / 197.0 |
| 2 | 48.0 / 110.9 | 284.9 / 405.4 |
| 4 | 204.1 / 344.4 | 496.3 / 578.2 |
| 8 | 143.2 / 218.6 | 1,000.2 / 1,126.3 |
| 16 | 279.5 / 473.6 | 1,194.9 / 2,095.0 |
| 32 | 559.0 / 776.2 | 2,431.4 / 4,142.7 |

For 192 nodes, going from one to eight samples raised P50 from 0.14 ms to 1.00 ms. The 36 rpm generator supplied uninterrupted power at all six rates. Lowering an unnecessarily high sample count is a good first step when tuning this setup.

## Indoor wiring

The [wiring fixture](../src/gameTest/java/com/mcdev/signalworks/CableLab.java) uses one 220 V CEE creative power supply, one 24-port Core Switch and 24 Redstone Controllers. Both power conductors and the fiber follow the same branches. The exposed layout with two junctions adds two physical service boxes to each branch. The concealed layout records bends at the same positions. Measurements began after confirming that every load had power and all devices shared a network. The first controller received about 219.997 V in both layouts with bends.

Each of the four layouts ran in three fresh worlds. Each run warmed up for 400 ticks and recorded 750 ticks. The table gives the median of the three results for each percentile. CEE used its default graph optimization and one sample per tick.

| Layout | CEE nodes | Exposed power / fiber segments | Solver P50 / P95 (μs) | Server P50 / P95 (μs) |
| --- | ---: | ---: | ---: | ---: |
| Straight, exposed | 52 | 50 / 24 | 27.8 / 154.4 | 184.9 / 363.3 |
| Straight, concealed | 52 | 0 / 0 | 27.9 / 171.9 | 191.2 / 388.6 |
| Exposed, two junctions | 148 | 146 / 72 | 38.7 / 170.2 | 190.1 / 386.9 |
| Concealed, two bends | 52 | 0 / 0 | 27.7 / 160.3 | 186.5 / 361.2 |

Straight runs had similar node counts and solver costs. With two bends, concealed wiring removed 96 electrical nodes and cut median solver time by about 28%. Three additional runs per layout in separate worlds with CEE’s `optimizeGraph` disabled gave 283.5 / 384.3 μs for the exposed route and 155.2 / 232.3 μs for the concealed route with two bends. Keep CEE’s default graph optimization enabled for this setup.

| Layout | One encoded wiring update in normal view | Extra inspection data with tool in hand | Quads with all fiber visible |
| --- | ---: | ---: | ---: |
| Straight, exposed | 3,356 B | 0 B | 468 |
| Straight, concealed | 21 B | 3,721 B | 0 |
| Exposed, two junctions | 9,885 B | 0 B | 1,152 |
| Concealed, two bends | 21 B | 4,873 B | 0 |

The test serialized one set of visible lines using the CEE and Signalworks network codecs. The exposed layout with bends included 5,112 B of power cables and 4,773 B of fiber. The 21 B in the concealed layouts came from an empty fiber list and its dimension field. Actual traffic also depends on packet splitting, compression, movement and other block data. The quad count covers Signalworks fiber only.

The client receives nearby concealed routes during inspection and stops displaying them when you put the tool away. CEE solves the hidden circuits continuously. Every segment contributes its length to the resistance. Renovating a wall along the route preserves the wiring. Removing an endpoint clears the connection. Concealed runs support neither midspan contact with bare wire nor cutting a wire midway.

### In-game client measurements

[WirePerfQa](../src/gameTest/java/com/mcdev/signalworks/WirePerfQa.java) built the two layouts with bends on flat sites 512 blocks apart. Both used the same view direction, lighting, render distance of 6 chunks and resolution of 1920×1080 with VSync off. The OpenGL renderer was an AMD Radeon 610M. After warming up each scene once, the test visited exposed, concealed, concealed, exposed, exposed and concealed in that order. Each visit waited 83 ticks and sampled 70 ticks. The client reported 146 CEE cable segments in the exposed scene and 0 in the concealed scene. Each result is the median of the percentiles for the three measured visits per scene.

| Layout | Frames sampled | Frame interval P50 / P95 (ms) | After-entities stage P50 / P95 (μs) |
| --- | ---: | ---: | ---: |
| Exposed | 2,099 | 5.20 / 9.12 | 153.6 / 232.6 |
| Concealed | 2,925 | 2.16 / 7.51 | 1.7 / 3.7 |

Frame intervals measure the time between successive `RenderFrameEvent.Post` events. The after-entities measurement spans the highest- and lowest-priority `AFTER_ENTITIES` callbacks. It includes CPU work for fiber, power cables and other mods in that stage. Full frame intervals also include other rendering, scheduling and GPU waits. The test deliberately put a dense network with all endpoints in view. Results vary with hardware and room layout. On the same fixture, before fiber used a vertex cache updated per line, the exposed layout’s P50 for this stage was 181.3 μs.

## Networking, cameras and factory loads

- **Topology updates.** A network of 100 switches, 1,000 terminals and 50 base stations was divided into independent sections. When a switch lost power, the local update involved just 9 nodes. The other networks stayed online. In a separate failover test on a running client, cutting power to the primary route switched the stream from a 208.57-block path to a 216.71-block backup. The viewing session continued and released its bandwidth on the old route.
- **Device directory.** The network codec sent 1,024 devices in an initial series of batches totaling 36,281 B. Changing one lamp’s state took 59 B. An unchanged directory took 0 B.
- **Terrain cache.** A deterministic terrain sample contained 4,096 chunks and 1,048,576 height values. One quarter of the chunks were flat. The test used 8 base stations, 1,000 warm-up refreshes and 4,000 receiver refreshes. Raw serialized NBT fell from 4,313,106 B to 554,114 B. Every column’s height matched, and the total signal score was 445,077 both before and after the change. Across three tests, refresh P50 / P95 dropped from 308.4 / 513.5 μs to 78.4 / 119.2 μs.
- **Concurrent viewers.** Viewers of the same scene in the same tick share an entity snapshot. Each terminal tracks its own progress through the updates. When this cache was introduced, the same protocol and 16 concurrent streams gave a drop in P50 / P95 per capture and serialization pass from 581.1 / 985.5 μs to 105.0 / 190.7 μs.
- **Full factory retest.** The workload included 32 robots running scripts, 64 electric furnaces, 128 entities in camera range, 4 cameras and 16 viewer states. The server built the scenes and encoded network data for each viewer state over 800 rounds after warm-up. In all three runs, 64 furnaces heated simultaneously and 960 products finished and transferred. With the extra entity spawn data included, each complete capture and encoding pass took a median of 117.1 μs and a P95 of 217.2 μs. A full entity scene averaged 31,934 B per viewer. Incremental updates averaged 487 B including periodic keyframes. These figures cover scene frames alone. Terrain, light and wiring use separate payloads. The 16 viewer states reproduced the server workload. A separate game client verified the image.

## Repeat the tests in a development checkout

`tools/bench.py` creates a fresh directory under `run/gridLab` for each run and writes logs under `build`. The tests use the project’s Gradle Wrapper and the local dependency cache. Run these commands from the project root.

```powershell
python tools/bench.py rotor -s 1
python tools/bench.py heater -s 4
python tools/bench.py sweep --adaptive
python tools/bench.py openbent -n 3
python tools/bench.py hiddenbent -n 3
python tools/bench.py openbent --raw -n 3
python tools/bench.py terrain -n 3
python tools/bench.py factory -n 3
.\gradlew.bat -p . runWirePerfQa --offline
```

For `rotor`, `-s` accepts 1–32. The `open` and `hidden` cases test straight exposed and concealed runs, respectively. The `--raw` option disables CEE graph optimization only for the current test world. System load, mod settings and game versions affect the readings.

## Comparing camera frames with the player’s view

The test used a game client at 1920×1080 to capture the player’s view, the terminal interface and photos taken through the camera. The player’s viewpoint matched the lens center, pitch, yaw, render distance and field of view. The player then left the site. After confirming that the camera’s chunk had unloaded, the tester connected to the camera. The comparison used an in-game screenshot and a camera frame without the interface, with pixels at their original coordinates. The match rate is the percentage of pixels for which the absolute difference in **each** color channel was at most 6 on a scale of 0–255.

### Mountain meadow, weak handset signal and wireless PTZ camera

In naturally generated terrain on seed 208, the handset was about 459 blocks away. At 23% signal, the interface reported 5 frames per second and 400 ms additional delay. A fox, a wolf and a llama stood nearby. A red-and-white weather vane 22 blocks from the camera sat in the outermost ring at minimum render distance. While the vanilla mesh builder waited for neighboring chunks outside the view, the red pixel count stayed at 0 even after the weather vane data arrived. Supplying an outer ring of empty vanilla neighbors to the camera world resolved this while keeping the transmitted area unchanged.

| Area in chunks | Terrain samples / mismatches | Red pixels, player / camera | Match rate | Mean absolute RGB difference |
| --- | ---: | ---: | ---: | ---: |
| 5×5 | 2,040 / 0 | 8,966 / 8,966 | 99.88% | 0.070 |
| 9×9 | 4,851 / 0 | 8,966 / 8,966 | 99.88% | 0.065 |
| 13×13 | 4,851 / 0 | 8,966 / 8,966 | 99.50% | 0.329 |

All three runs checked the outer marker blocks, rendered sections and three animals. The sensor returned from 15 to 0 when the player left and stayed at 0 when the camera opened. The nearby mob spawner’s countdown stayed at 999. The chunks unloaded after the view closed. Camera-loaded chunks can process regular entity activity and block updates. Mechanics requiring a nearby player still check actual player positions.

### Wired plaza and moving machinery

The player connected to a PTZ camera from a workstation about 208 blocks away. The view showed a 9×9 area of chunks, six test entities, nine power cable segments, four fiber segments, Create gears and a rotating contraption. In the 0.5.0 retest the minecart moved 2.12 blocks and the mechanical bearing’s angle changed from −244.80° to −307.20°. Cutting power to the main route switched the stream to the backup fiber path without interrupting playback. At night, changing a light source at the site produced a lighting update in the camera.

With the viewpoints aligned, the mean absolute RGB differences between captures were 2.38 in daylight, 1.99 at night and 8.55 in rain. The minecart, shaft, campfire smoke and random raindrops moved between captures. Useful points of comparison include terrain at the edges, wall outlines, entity poses and the extent of rain and fog. Photos preserve the native pixel dimensions of the camera render target.

### Two game clients

`python -X utf8 tools/duo.py` launches a host and a separate guest process. The host opens the test scene. The guest loads the project’s built JAR directly from its game directory’s `mods` folder. An additional guest test mod only clicks through the interface, listens for chat events and takes screenshots. The server listens on the loopback address and uses local test identities. Two base stations stand 336 blocks apart in a straight line. Two wireless handsets connect through their respective stations to the same fiber network, with three 112-block fiber runs between them.

1. With the handset in hand and the terminal closed, the guest received the host’s first LAN message. The guest opened the handset and replied. The host verified the reply.
2. The guest set a remote Redstone Controller to 15. The server confirmed the block output and checked that the adjacent redstone lamp lit up.
3. Both handsets viewed the same wired PTZ camera over the wireless access network. The guest saw the host player, a gold helmet, a diamond chestplate, a spyglass and two animals, then used **Take Photo** to save the original frame.
4. The host moved left, changed to a diamond helmet and put an amethyst shard in the off hand. After checking the equipment on the player replica, the host closed the camera. The guest could still watch the updated scene in full screen. The connection count fell from 2 to 1 to 0 as the views closed.

Repeat the wireless test with `.\gradlew.bat -p . runWildQa -PwildRadius=2 --offline` and the wired test with `.\gradlew.bat -p . runCameraQa --offline`. The mountain test also accepts a radius of 4 or 6. The test directories are separate from normal game directories.

## Release package and exhibition

The full `runExhibitionQa` route generated the exhibition. Verification used `level.dat`, counts of placed blocks in the saved chunks and saved network data. An independent guest process unpacked and opened the single-player world. Its `mods` folder contained only the release JAR, with the other mods provided by the test launch configuration. The checks used vanilla interactions, Signalworks screens and server readings.

- The world contained 1,029 blocks of 56 current types. The atrium’s 7×3 screen used 21 LCD panels, and the home theater used another 8. All 93 powered devices passed their power checks. The hall contained 85 fiber segments, 192 concealed conductors, three base stations and two robots. Each of the two separate handsets and fifteen workstations had 31 paired devices.
- The player stayed at `8 -57 51` and opened wireless camera `C07` about 587 blocks away. The number of loaded chunks in its 9×9 viewing area rose from 0 to 81. The central 5×5 area contained two pandas and eight salmon. After closing the view the count returned to 0. No chunks were permanently force-loaded. Cameras C01, C03, C05 and C07 all saved photos.
- Using a card at A01 set A02 to 15 and opened the iron door. Entering the sensor area set A03 and A04 to 15. The light turned off on exit. D01 copied R01’s program to a flash drive. A wrench separated and rejoined all 21 panels of M01. The printer produced a printed note and a written book.
- R01’s script turned on the work light, removed and replaced three cobblestone blocks, then turned off the light. R02 hauled eight copper ingots to the outbound barrel. F01 made six iron ingots in a batch. F02 made three gold ingots that reached the final barrel at ticks 217, 317 and 417 after startup. Each took 112 ticks to travel from the furnace to the barrel.
- At 65% and 80% power, T01’s snowballs traveled at about 1.69 and 2.08 blocks per tick, respectively. In automatic mode the target list selected only husks. Separate game tests confirmed arrow hits on a husk 24 blocks away at full power and one 8 blocks away at 25% power. A closer target outside the elevation limit, an obstructed target and a target 25 blocks away all remained unharmed.

The combined local test used Create, CEE, JourneyMap 6.0.9, JEI, Framework and Refurbished Furniture. At each point after the guest entered the hall, the test sampled the latest 100 integrated-server ticks. Times are in milliseconds. CPU, world data, JVM warm-up, chunk generation and background activity affect the results.

| Sample point | P50 | P95 |
| --- | ---: | ---: |
| Idle after closing the terminal | 1.45 | 2.11 |
| C01 atrium camera | 1.75 | 2.58 |
| C07 wireless lakeside camera | 2.53 | 3.18 |
| Production line output | 1.62 | 3.72 |
| Robot exhibit | 1.68 | 2.99 |

### Robots crossing chunk boundaries

A standalone GameTest built three sites outside the main test area. The server renewed temporary work-area tickets and kept requests active through asynchronous loading on the entity’s first tick.

- `tunnelExample` ran the bundled `tunnel.py` at a chunk boundary. It checked the two-block-high, eight-block-long passage, the intact floor and the robot’s return.
- `remotePatrol` sent a robot 80 blocks across five chunk boundaries. By the time it arrived, the base station’s chunk had unloaded. The robot still had a wireless link at 46% signal and returned on its own.
- `pauseAndReload` paused execution after a variable reached 43, let the chunk unload and reloaded the same robot UUID from disk. After resuming, the variable reached 50.

All three tests checked that the temporary chunks were released.

### Small windows and long messages

`python -X utf8 tools/tour.py --test compact` ran on a freshly unpacked exhibition world. The window was 960×720 with GUI scale 3, giving a reported logical size of 320×240. The instance contained only Create, CEE, Signalworks and the test mod that handled interactions and screenshots.

- The guide handset opened the welcome letter from the service desk. The test selected **Reply**, checked the address and sent a 417-character private message. It reopened the first message and used the page keys and scroll wheel to reach the final marker `【完】` at the end of entry 14. **Esc** returned to the list.
- Screenshots covered the C07 camera, T01 power and target list, LCD casting, printing, the storage rack, the logic controller and the robot editor. The narrow layout showed firing power as a percentage and placed the editor’s character count above the buttons.
- The same save completed jobs with both robots, the six-furnace array and belt output, access control, panel separation and reassembly, printing and the snowball range. The compact window centered the 16∶9 camera view.

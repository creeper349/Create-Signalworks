# Signalworks Science Center · Visitor guide

[Create: Signalworks](../README.en.md) · [简体中文](Exhibition.md) · **English** · [Download the showcase world](https://github.com/creeper349/Create-Signalworks/releases/download/v0.5.2/Signalworks-Showcase-0.5.2.zip)

![The entrance to the science center, seen from spawn with the visitor handset in hand](images/hall.png)

**Try the lake camera before walking through the doors.** Select hotbar slot 1 and right-click in the air. Open **Devices**, search for `C07` and select **Open Camera**. Give the feed a few seconds. Look for two pandas on the bank, salmon in the pond and a wooden bridge. Press **F** for full screen. **Take Photo** saves the image without the handset controls. Close the feed and you are still at the entrance.

## Open the world

1. Install Create, Create Electro Energetics (CEE) and [`signalworks-0.5.2.jar`](https://github.com/creeper349/Create-Signalworks/releases/download/v0.5.2/signalworks-0.5.2.jar) in the same Minecraft 1.21.1 instance. The tested combinations use Java 21, NeoForge 21.1.249, Create 6.0.9 or 6.0.10 and CEE 1.1.1. JourneyMap 6.0.7 or 6.0.9 adds base stations to the map. The optional Signalworks pack for CEE distribution fittings matches the poles and towers.
2. Extract the `Signalworks 0.5.2` folder into the instance's `saves` directory. Check for `saves/Signalworks 0.5.2/level.dat`. Keep a single version of Signalworks in `mods`.
3. In Singleplayer, select **信号工坊 | 光网科技馆 0.5**. The world starts in Creative mode with clear skies and daylight. Natural mob spawning and mob griefing are off. Try a render distance of 10 chunks and a simulation distance of 7. Allow a few seconds for the power grid and network to start up.
4. Spawn is at `8 -57 51` facing north toward the entrance. To return to this view, use `/tp @s 8.5 -57 51.5 180 -12`. Try `/time set night` for an evening visit and `/time set 2400` to restore daylight. To start over, extract another copy under a different folder name.

The in-world guidebook, signs and custom device names use Chinese. Switch the client to **English (US)** for English controls. The short codes in this guide match the ones on the handset in either language.

## Your hotbar

| Slot | How to use it |
| --- | --- |
| 1 · Visitor handset | Fully charged and paired with 31 devices. Read the welcome message in **Inbox**. |
| 2 · Guidebook | Twelve pages of routes and instructions in Chinese. |
| 3 · Visitor pass | Right-click A01 in the west wing to open the door for about three seconds. |
| 4 · Create wrench | Split and rejoin M01, or turn a line fitting. |
| 5 · Network Tester | Hold to reveal concealed cables. Right-click for readings. Sneak and right-click the start and then click the other end to trace a route. |
| 6 · Flash Drive | Right-click D01 to copy its selected file. Use it on a robot to import a program draft. |
| 7 · Fiber Spool | Select two optical ports to string a visible cable. |
| 8 · Concealed Cable Reel | Right-click in the air to cycle through twin power, single conductor and fiber. Select both ports with the bends in between. |
| 9 · Empty hand | Operate workstations, collect printouts and open a robot's cargo inventory. |

Look in your inventory for a Line Surveyor, a Wireless Network Card, a Survey Scanner, a battery pack and spare devices. Hold **W** over any item with a Ponder prompt to watch a tutorial.

The barrel on the left of the information desk contains a spare handset with its own ID, another visitor pass and a guidebook. Paper and books are on the right. In multiplayer, the first person to assign a job to a robot becomes its owner. Dedicated servers maintain separate player inventories, so collect a spare kit at the desk.

## Plan your route

Face the entrance. Follow teal signs west or copper signs east. Walk through the atrium and around the video wall to the north exit. The power corridor runs between the two radio masts outside. Coordinates below mark the **device blocks**.

| Area | Landmark | What to try |
| --- | --- | --- |
| Atrium | Desk `8 -56 19` | Print a ticket on P02, play the P01 chime and adjust the redstone lamp with L01. Look up at the dome. Walk around the Circuit sculpture to see a Create bearing drive the double helix. |
| North atrium | Top left of M01 `5 -53 -7` | Cast text or an image to the 7×3 wall. Right-click a panel with a wrench to split it off, then click again to reconnect. Find tools and parts in the barrel behind it. |
| West 01 | A01 reader `-19 -56 8` | Tap the pass and walk toward the sofa. The network lamp comes on as you approach and goes out as you leave. Check A05's rules on the home workstation and cast to the M02 theater screen. |
| West 02 | D01 storage `-22 -56 -9` | Copy the R01 program. At the patch panel `-13 -55 -9`, trace the separate optical paths to the test workstation and the D02 lamp. |
| East 03 | R01 dock `33 -57 16` and R02 dock `45 -57 16` | Under **Robots**, select a unit, open **Python 3** and press **F5**. Watch C03 from a second terminal. |
| East 04 | F01 `32 -56 -8` and F02 `42 -55 -5` | Start both lines. Watch C04 as gold ingots ride the Create belt into the barrel at `50 -56 -5`. |
| Yard 05 | Three-phase distribution box `34 -55 -32` | Right-click with the tester to read the three phases. Follow the four overhead wires and switch G01, G02 and G03 in turn. Match them to phase lamps A, B and C. |
| Yard 06 | T01 `-19 -56 -26` | Open the turret feed, fire a snowball manually and try a different launch power. Switch to auto mode and watch the husks on either side. Spare snowballs are in the barrel nearby. |
| North end | Observation workstation `8 -56 -55` | Choose C07. At `8 -52 -536`, about 587 blocks from the front door, the camera uses its own CEE power source and a wireless card. |

## Three repeatable experiments

**Dispatch the robots.** Stand behind the yellow and black line. R01 turns on work lamp R03, mines three cobblestone blocks, rebuilds them from the drops, switches off the lamp and returns. R02 carries eight copper ingots from the input barrel to the output barrel in two trips. Move the ingots back to repeat the run. The rack holds the original programs and the lamp gate blueprint. See the [robot programming guide](Robots.en.md).

**Compare throughput.** F01 starts with 24 raw iron and a batch of six ingots, with up to three furnaces heating at once. Adjust the concurrency limit and compare total power with completion time. F02 has three raw gold. A chute and belt deliver the results to the end of the line, so allow for transit after smelting finishes. The supply barrel has extra minerals, sand and food.

**Trace a hidden circuit.** At the desk, hold the tester and follow the underground wiring to the distribution point and switch. Put the tester away to see only the exposed runs and devices. The west data center has independent ports, cables and a service box. The yard has four-wire crossarms, insulator strings and a double-circuit tower. Try the Line Surveyor in open ground outside the exhibits. See the [power and cabling tests](Benchmarks.en.md).

## Camera directory

![C07 on the visitor handset with the lake, pandas and bridge in view](images/lake.png)

| Code | View |
| --- | --- |
| C01 | Atrium entrance, revolving sculpture and video wall |
| C02 | Data center racks and patch cords |
| C03 | Robots mining, building and hauling in the east wing |
| C04 | Furnace line and output belt |
| C05 | Fixed view down the firing range |
| C06 | Wireless pan-and-tilt camera by the targets, facing the turret |
| C07 | Wireless lake camera showing remote chunks, mobs, water and lighting |
| T01 | Onboard view along the turret's firing direction |

C07 sends video through a base station. The signal at the bottom describes the handset's uplink. The frame rate and latency at the top also reflect the camera's link. By default, the center 5×5 chunks simulate entities and terrain fills a 9×9 view. The camera releases its chunk tickets when the last viewer leaves. Nearby players or other loading sources can keep those chunks active.

Each wing uses 220 V CEE creative sources buried under the switches. An independent CEE three-phase generator and overhead lines feed the three lamps in the yard. All exhibits share a fiber backbone through local switches, the three types of base station and the installed cabling. Removing a terminal, cutting the power or obstructing a radio path affects the devices on that route.

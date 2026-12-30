# Field robots and Python

[Create: Signalworks](../README.en.md) · [简体中文](Robots.md) · **English** · [Performance tests](Benchmarks.en.md)

## Set up your first robot

1. Supply the Fiber Network Switch, radio base station and Robot Charging Dock with power from Create Electro Energetics (CEE). Connect the switch to the station with fiber. The robot uses the station’s radio signal. Connect your workstation or handset to the same network.
2. Place the Field Robot beside the dock. Right-click it with an empty hand. Put tools and armor in the slots on the left and materials in the 27 cargo slots on the right. The robot has 40 health points and a 500 kJ battery. Right-click with an iron ingot to restore 6 health points or a Spare Battery Pack to add 100 kJ.
3. On a workstation or handset, open **Robots**, select the robot and pair it. Assign a job directly or choose **Python 3** to write a program. The robot’s owner and server operators can manage it.
4. The robot binds to a nearby dock automatically. Charging draws 500 W. Below 10% charge, a robot with a bound dock returns to recharge. At about 99% it resumes its previous job. Outside radio coverage it pauses ordinary work. After about five seconds without a signal it tries to return to its dock. To change docks, open the robot’s inventory and select **Unbind**.

A robot placed from an item belongs to the player who placed it. In a premade world such as the exhibition, the first person to operate an unowned robot can claim it. Opening its cargo with an empty hand or a handset, pairing it, successfully assigning a job or saving a script claims the robot. Browsing the directory leaves ownership unchanged.

## Assign jobs from a terminal

Enter whole-block coordinates in the same dimension for A and B. Use `~ ~ ~` for the robot’s feet or `~2 ~ ~-1` for the block two blocks east and one north of the robot. Area jobs cover the box between A and B, including both corners. The box can contain up to 4,096 blocks and have a diagonal of up to 96 blocks.

| Job | Coordinates and setup | Item or target |
| --- | --- | --- |
| Move, Follow, Recall | Move goes to A. Follow tracks the owner. Recall returns to the bound dock or the starting point. | Leave blank. |
| Mine | Mark opposite corners at A and B. Equip a suitable pickaxe in the main hand and leave room for the robot to stand, enter and leave. | Leave blank to mine every eligible block, or enter `iron_ore` to mine only iron ore. |
| Build | Fill the box between A and B. For a blueprint, put it in cargo and set A to the corner with the lowest coordinates. | Enter a block item ID to fill the area, or leave blank to use the blueprint. |
| Fell logs, Farm | Mark opposite corners. Fell logs selects logs. Farm revisits the area to harvest mature crops and replant them. | Keep seeds in cargo for farming. |
| Haul | A is the source container and B is the destination. | An item ID is optional. The robot tracks each load by item type and components, waiting at B with any items still to deliver. |
| Guard, Patrol | Guard centers on A. Patrol travels between A and B. | Leave blank for hostile mobs or list entity IDs separated by commas. |

To make a blueprint, right-click each corner with a Survey Scanner. Sneak and right-click to reset the first corner. The blueprint records block states for supported materials. Containers and machines with block entities stay in place.

The robot builds one layer at a time, working from far to near and consuming real materials from cargo. It travels on the ground and needs a reachable place to stand with a clear line of sight. For raised structures, prepare scaffolding, stairs and work platforms. If an area job runs out of materials or needs a different tool, the robot waits for supplies. Check the skipped-block count when the job ends.

## Edit, run and save

- Type or paste code, or drop one UTF-8 `.py` file into the editor. After importing, press **Ctrl+Z** to restore the previous draft.
- **Tab** indents four spaces. **Ctrl+S** compiles and saves the draft. **F5** starts the program from the first line. **Ctrl+Shift+S** exports a copy to `signalworks/scripts` in your game directory. The running program and your latest draft are saved separately.
- The console shows the line number and diagnostic in the client language. For example, `print(5 / 0)` on line 2 produces “Line 2 · division by zero” in English. Text sent to `print` stays in the language you wrote it in.
- **Pause** and **Resume** preserve variables, function calls and loop positions. After you close the terminal, the robot continues on server time. When the world reopens and the robot’s chunk becomes active, execution resumes from a checkpoint.
- By default, up to 32 robots per dimension can keep their work areas loaded temporarily. As a robot approaches a boundary, it loads neighboring chunks and releases those it leaves behind. Pausing, stopping, running out of charge or finishing a job releases the chunks. If a paused robot disappears from the list after crossing a chunk boundary, visit the spot where it stopped to load it again.
- Use a Flash Drive to transfer source code between a robot and a Network Storage Rack. A script controls devices through the pairings of the terminal that launched it.

### Four example files

| Script | Setup and result |
| --- | --- |
| [inventory.py](../examples/inventory.py) | Run immediately to see position, health, battery, network signal, equipment and cargo totals. |
| [tunnel.py](../examples/tunnel.py) | Face the robot toward a two-block-high stone wall with a solid floor. Equip a diamond pickaxe or put one in cargo. The robot digs up to eight blocks forward, then returns home. |
| [wall.py](../examples/wall.py) | Leave a space five blocks wide and two high, centered two blocks south of the robot. Put ten cobblestone in cargo. |
| [furnace.py](../examples/furnace.py) | Place a powered, connected and paired Electric Furnace two blocks east of the robot. Load one raw iron. The script starts the furnace and retrieves the finished item. |

## Supported Python syntax

The server runs a built-in subset of Python 3. It supports indentation, comments, local functions, return values, numbers, booleans, strings, lists, dictionaries, indexing, unpacking, arithmetic, comparison, short-circuit logic and `in`. Control flow includes `if / elif / else`, `for`, `while`, `break`, `continue` and `pass`. Import the game interfaces with `from signalworks import robot, network`.

| Category | Functions and methods |
| --- | --- |
| Sequences and calculations | `range`, `len`, `enumerate`, `zip`, `min`, `max`, `sum`, `all`, `any`, `abs`, `round` |
| Conversion and output | `int`, `float`, `bool`, `str`, `print` |
| Dictionaries | `get`, `keys`, `values`, `items` |
| Strings | `startswith`, `endswith`, `strip`, `lower`, `upper` |

Scripts use the functions above and the game interfaces below. The runtime has no access to third-party packages, desktop files, external networks or system commands. Each source file can contain up to 256 lines and 8,192 characters. Each robot executes up to 96 internal instructions per game tick. After 100,000 consecutive instructions without an action, execution stops with an error. Strings hold up to 1,024 characters. Lists and dictionaries hold up to 256 entries each. The console on the right shows the latest 8 lines. In long loops, call `robot.wait(seconds)` or perform another action at suitable intervals.

## Robot API

| Call | Effect and return value |
| --- | --- |
| `robot.position()`, `robot.home()` | Return `[x, y, z]` for the robot’s feet or its dock. With no dock bound, home is the starting position. |
| `robot.direction()` | Returns the program’s reference direction. Turn commands change it. Looking around while navigating leaves it unchanged. |
| `robot.health()`, `robot.battery()`, `robot.energy()`, `robot.signal()` | Return health points, battery percentage, energy in joules and signal percentage, respectively. |
| `robot.inventory()`, `robot.equipment()` | Return dictionaries mapping cargo item IDs to counts or equipped slots to item IDs. |
| `robot.count("stone")` | Returns the total number of this item in cargo. The default namespace is `minecraft`. |
| `robot.equip("iron_pickaxe")`, `robot.equip("iron_helmet", "head")`, `robot.unequip("head")` | Equip an item from cargo or return it to cargo. The default slot is `mainhand`. Other slots are `offhand`, `head`, `chest`, `legs` and `feet`. Return whether the operation succeeded. |
| `robot.go_to(x, y, z)`, `robot.move(dx, dy, dz)` | Use absolute coordinates or relative offsets, respectively. Each destination can be up to 2,048 blocks away. The program waits for the move to finish. |
| `robot.forward(n)`, `robot.back(n)`, `robot.turn_left()`, `robot.turn_right()` | Move relative to the reference direction. The default distance is 1 block. Each turn is 90°. |
| `robot.inspect("front")` | Returns the ID of a loaded block within 16 blocks, or `None` if out of range or unloaded. |
| `robot.mine("front")`, `robot.place("stone", "front")` | Mine or place a block and return whether the operation succeeded. Mining air counts as clearing the space. `robot.dig` is an alias for `robot.mine`. |
| `robot.take(x, y, z, item, count)`, `robot.deposit(x, y, z, item, count)` | Transfer items from or into a container or machine. Both `item` and `count` are optional. Use `None` to match any item. The quantity is 1–64. Return the number transferred. |
| `robot.attack(8)`, `robot.collect()` | Search within a radius of 1–16 blocks, approach and attack. The attack call returns whether it found a target. The collect call picks up drops at the robot’s feet. |
| `robot.wait(seconds)`, `robot.return_home()` | Wait for the specified amount of game time or walk back to the vicinity of the dock or starting point. |

For `inspect`, `mine` and `place`, supply a direction string or three absolute integer coordinates. The supported directions are `front`, `front_up`, `front_down`, `back`, `left`, `right`, `up`, `down`, `north`, `east`, `south` and `west`. The default is `front`. Assigning a different job manually ends the current program.

## Network API

| Call | Effect |
| --- | --- |
| `network.connected()`, `network.send("Progress")` | Check connectivity or send a message to the current LAN chat. Allow about two seconds between messages. |
| `network.status(x, y, z)` | Returns a dictionary with `type`, `voltage`, `watts`, `output`, `progress` and `products`. Returns `None` if the device is offline, unpaired or inaccessible. |
| `network.redstone(x, y, z, 15)` | Set a paired Redstone Controller to an output strength of 0–15. |
| `network.furnace(x, y, z, True)` | Start a paired Electric Furnace or Furnace Array Controller. Pass `False` to pause it. |

The device must be loaded, powered and on the same network. It must belong to the robot’s owner or be public. Pairings remain valid after the programming terminal closes.

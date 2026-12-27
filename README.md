# Structure Placer – WorldPainter Plugin Documentation

Structure Placer puts Minecraft structures into your WorldPainter maps: mineshafts, dungeons, strongholds, villages, mansions, monuments and more, 30 kinds in all. Place them one at a time exactly where you want them, or paint an area and have them scattered at random.

![Placed structures and a painted area of random dungeons](images/map.png)

*A mineshaft, a stronghold and a mansion placed by hand (white dots), and an area painted with random dungeons (green dots).*

## Contents

- [Overview](#overview)
- [Installing](#installing)
- [Quick start](#quick-start)
- [Placing structures one by one](#placing-structures-one-by-one)
- [Scattering structures at random](#scattering-structures-at-random)
- [The structures](#the-structures)
- [Heights](#heights)
- [Mobs](#mobs)
- [Limitations](#limitations)
- [Troubleshooting](#troubleshooting)
- [Building from source](#building-from-source)

## Overview

| Item | Value |
|---|---|
| Plugin name | Structure Placer (`org.structureplacer`), version 1.0.0 |
| WorldPainter | 2.27.1 (the version the plugin is built against) |
| Java | 17 |
| Minecraft | 1.20.1 recommended (see [The structures](#the-structures) for older versions) |

The plugin adds two things to WorldPainter:

- **The Structures tool**, for placing single structures by clicking on the map or typing in coordinates.
- **The RandomStructures layer**, for painting where structures may appear at random.

The structures are built when you export the world. The map shows where they are, and the outline of the ones you placed yourself.

## Installing

You must use Dude's plugin loader to use this plugin.

## Quick start

1. Click the **Structures** tool (the little house) in the Tools panel.
2. Choose a structure in the Tool Settings panel, and leave Height on **Automatic**.
3. Click on the map. The outline of the structure appears, with a white dot at its location.
4. Export the world.

## Placing structures one by one

![Settings of the Structures tool](images/tool-settings.png)

| Action | What it does |
|---|---|
| Click on the map | Places the chosen structure |
| Click a dot | Opens its settings, to change or remove it |
| Right-click a structure | Removes it |
| **Place at coordinates...** | Places a structure at an exact X and Z |
| **List of structures...** | Lists everything you have placed, to edit, remove or find on the map |
| **Minecraft version...** | Chooses which Minecraft installation to take structures from |

Undo and redo work as usual. Erasing a dot also removes its structure.

| Setting | What it does |
|---|---|
| Structure | What to place |
| Height: Automatic | Picks a height that suits the structure and your land (see [Heights](#heights)) |
| Height: Floor at Y | Puts the floor at exactly that height, even if that is above the ground |
| Height: Depth | Puts the floor that many blocks below the surface |
| Rotation | Random, or a fixed quarter turn |
| New layout every time | Gives every structure a different layout. Untick it to choose a layout number yourself |
| Layout no. | The same number gives the same layout, as long as the land and the other settings stay the same |

## Scattering structures at random

1. In the Layers panel, click **+** and choose **Add a RandomStructures layer**.
2. Tick the structures you want.
3. Set the distance between them, and click **OK**.
4. Paint the layer on the map. Coloured dots with a black rim show where the structures will be.

![Settings of the RandomStructures layer](images/random-layer-settings.png)

| Setting | Default | What it does |
|---|---|---|
| Structures | Dungeon | Which structures can appear |
| Share | 5 | How common each structure is compared to the others. One with a share of 10 appears twice as often as one with 5 |
| Distance | 100 blocks | Roughly how far apart the structures are |
| Chance | 80% | How likely it is that there is a structure at each spot |
| Height: Automatic | On | Picks a suitable height for each structure |
| Height: Floor between Y | -40 to 40 | Keeps the floor between two Y levels |
| Height: Between … blocks below the surface | 20 to 60 | Keeps the floor between two depths |
| Arrangement | Random | The number that decides where everything goes. **Shuffle** picks another one |

The two height ranges only apply to dungeons, mineshafts, strongholds, ancient cities and trial chambers, and never bring them above the ground.

You can make several of these layers, each with its own structures and settings.

To adjust the structures one at a time, right-click the layer and choose **Turn into individually placed structures**.

## The structures

![A mansion, an ocean monument, an end city and a nether fortress](images/structures.png)

*Drawings of a woodland mansion, ocean monument, end city and nether fortress made by the plugin.*

| Where | Built in | From your Minecraft installation |
|---|---|---|
| Underground | Dungeon, mineshaft, badlands mineshaft, stronghold, buried treasure | Ancient city, trail ruins, trial chambers |
| Surface | Desert pyramid, desert well, jungle temple, swamp hut | Villages (plains, desert, savanna, snowy, taiga), pillager outpost, woodland mansion, igloo, ruined portal |
| Sea | Ocean monument | Shipwreck, cold ocean ruins, warm ocean ruins |
| Nether | Nether fortress | Bastion remnant, blackstone ruined portal, nether fossil |
| The End | | End city |

### Built-in structures

Minecraft makes these with code, so the plugin has its own versions of them. They use Minecraft's loot and mobs, but their layouts are not block for block the same as in the game.

- Every stronghold has one end portal room, with all twelve frames in place.
- The jungle temple does not have the lever puzzle.

These work with Minecraft 1.15 or later. The desert pyramid and desert well need 1.20.

### Structures from your Minecraft installation

These are put together from the building pieces in your own copy of Minecraft, version 1.19.3 or later. Trial chambers need 1.21 or later.

The plugin looks for Minecraft by itself, and prefers 1.20.1 if you have it. To use another version, click **Minecraft version...** in the tool's settings. Choose the version you play with.

## Heights

Automatic heights are worked out from your land and the bottom of your world, so they suit worlds of any height. They are worked out again at every export, so if you reshape the land, the structures move with it.

| Structure | Automatic height |
|---|---|
| Surface structures | Level with the land. The ground around most of the larger buildings is evened out to meet them |
| Shipwrecks and ocean ruins | On the sea bed |
| Ocean monument | With its top just below the water |
| Dungeon, mineshaft | Anywhere from near the bottom of the world to just below the surface |
| Stronghold | The same, but not in the lowest fifth |
| Trial chambers | About a fifth to a third of the way up from the bottom of the world to the surface |
| Ancient city | About a tenth of the way up |
| Trail ruins, buried treasure | Just below the surface |
| Nether fortress | Above the land or lava |

Underground structures stay underground: rooms and tunnels that would stick out are left out, so a mineshaft under low land is smaller.

They also need enough ground between the bottom of the world and the surface. Where there is less, the structure is left out and the plugin tells you.

| Structure | Ground needed |
|---|---|
| Ancient city | About 51 blocks |
| Trial chambers | About 46 blocks |
| Stronghold | About 28 blocks |
| Mineshaft | About 24 blocks |
| Dungeon | About 16 blocks |

## Mobs

Mob spawners work as normal, and villagers, witches, illagers, shulkers and elder guardians are placed along with their structures.

Some mobs, such as wither skeletons, only keep appearing where Minecraft knows there is a structure. The plugin records nether fortresses, ocean monuments, pillager outposts and swamp huts in the exported world for this. It needs an export to Minecraft 1.18 or later.

Guardians are a special case. Minecraft only lets them appear between Y 39 and 61, which fits a sea level of 62. With the sea at another level the monument is still in the right place, but only its three elder guardians are there.

## Limitations

- **Finding structures:** `/locate`, eyes of ender and explorer maps do not find these structures, because Minecraft works out where to look from the world seed.
- **Rivers, caves and other layers:** heights come from WorldPainter's height map. Changes that other layers make to the ground during the export, such as a river cut by Better Rivers, are not taken into account. Keep structures a little away from those.
- **Moving the map:** rotating, shifting or scaling the map does not move the structures you placed one by one.
- **Ocean monuments** move up to eight blocks to line up with Minecraft's chunks. They need water about 25 blocks deep; where it is shallower, the sea bed around them is lowered.
- **Villages** come without their usual trees and flowers, so that you can place your own.
- **Opening the world elsewhere:** a WorldPainter world with structures in it can only be opened with this plugin installed. The exported Minecraft world does not need the plugin.

## Troubleshooting

**A structure says it needs the files of your Minecraft installation.**
Click **Minecraft version...** and choose your version. If it is not in the list, choose **Browse for a file...** and select its jar, for example `.minecraft/versions/1.20.1/1.20.1.jar`.

**There are no dots in the area I painted.**
The area is probably smaller than the distance between structures. Paint a larger area, lower the distance or raise the chance.

**Structures in a random layer overlap.**
Raise the distance. The largest ones, such as ancient cities, nether fortresses and strongholds, can be 200 blocks across or more. The layer's settings warn you when the distance is too small.

**A structure is missing from the exported world.**
Look for a message from the plugin after the export. The usual reasons are that the ground is not deep enough, or that your Minecraft version could not be found.

## Building from source

Open the folder in IntelliJ as a Maven project and run `mvn package`. The plugin ends up in `target/StructurePlacer-1.0.0.jar`.

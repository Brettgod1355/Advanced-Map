# Third-party notices

Advanced Map is an independent project. It is not an official RuneLite product and is not affiliated with
Jagex.

## RuneLite (BSD 2-Clause)

The build and launcher follow the official [example plugin](https://github.com/runelite/example-plugin),
commit `46e14f2c448fab6cbc599df1015b9631dcf1fc52`. RuneLite is a build/runtime dependency and is not bundled
in the plugin JAR.

`src/main/resources/com/advancedmap/places.tsv`, the dungeon and minigame entrances the search finds by name, is the
names and tiles of RuneLite's world map plugin's `DungeonLocation` and `MinigameLocation` lists
(`runelite-client/src/main/java/net/runelite/client/plugins/worldmap/`, release 1.13.4, the same commit as below).

More data from the same RuneLite release (BSD 2-Clause), kept as tables in `src/main/resources/com/advancedmap/`:

- `fishing-hunter.tsv`: the fishing spots and hunter areas of the world map plugin's `FishingSpotLocation` and
  `HunterAreaLocation` (names, tiles, creatures and Hunter levels), with what each spot catches from
  `net.runelite.client.game.FishingSpot`.
- `farming.tsv`: the farming patches of the Time Tracking plugin's `FarmingWorld` (region, patch, varbit, kind), what a
  patch's game value means from its `PatchImplementation` and `Produce` (what grows, its state, stage and tick rate,
  written out once by a tool run against the 1.13.4 client; no RuneLite code is included), and where each farming site
  is from the world map plugin's `FarmingPatchLocation`. How `Farming.java` estimates when a patch is ready follows
  Time Tracking's `FarmingTracker` (`predictPatch`, `getTickTime`), written anew.
- `spawns.tsv`: the tiles of the six Barrows brothers, their mounds in the Barrows plugin's `BarrowsBrothers`
  (release 1.13.8).
- `slayer-tasks.tsv`: the Slayer plugin's `Task` names and the other monsters each covers. `SlayerTask.java` matches
  monsters the way that plugin does (`targetNamePattern`: whole words, the task's name without its last "s"),
  written anew. Changes: the task's name is also matched with its last "s" and without a leading "The", for the
  bosses' tasks; the table's "Dagannoth Kings" and "Tzhaar" rows name the three kings and four TzHaar, which that
  plugin's list does not; and a target written "-Name" leaves out a monster whose words match but which is not the
  task's (Sailing's sea krakens on the two Kraken tasks, the Vampyre kraken on Vampyres, the rock crabs and rock
  lobster on Trolls, the Brine Rat Cavern's giant bats on Rats), which that plugin's list and matcher do not.

The files those four tables are transcribed from carry the license above under their own holders, whose notices
are reproduced here: `places.tsv` from "Copyright (c) 2020, Arman S <https://github.com/Rman887>"
(`DungeonLocation.java`) and "Copyright (c) 2018, Magic fTail" (`MinigameLocation.java`); `fishing-hunter.tsv` from
"Copyright (c) 2020, melky <https://github.com/melkypie>" (`FishingSpotLocation.java`, `HunterAreaLocation.java`)
and "Copyright (c) 2017, Seth <Sethtroll3@gmail.com>" (`FishingSpot.java`); `farming.tsv` from "Copyright (c) 2018,
NotFoxtrot <https://github.com/NotFoxtrot>" and "Copyright (c) 2018 Abex" (`FarmingWorld.java`, `Produce.java`),
"Copyright (c) 2019 Abex" (`PatchImplementation.java`) and "Copyright (c) 2018, Torkel Velure
<https://github.com/TorkelV>" (`FarmingPatchLocation.java`); `slayer-tasks.tsv` from "Copyright (c) 2017, Tyler
<https://github.com/tylerthardy>" and "Copyright (c) 2018, Shaun Dreclin <shaundreclin@gmail.com>" (`Task.java`).

Advanced Map reads, and never changes, what the Time Tracking and Slayer plugins saved for the player, under their
own setting names, and the markers other plugins put on the world map (through `WorldMapPointManager`). RuneLite's
Key Remapping plugin was read (release 1.13.4) to learn how it rewrites a key event it remaps, so that a letter typed
into the map's search while it is on can be recovered (`MapInput.java`); nothing of it is copied.

The map is drawn with code from RuneLite's cache library (`net.runelite:cache`), taken from the
`runelite-parent-1.13.4` release of [runelite/runelite](https://github.com/runelite/runelite) (commit
`ad137adad1cb5052a5fef6e391888a8895d09830`, the published `cache-1.13.4-sources.jar`). The files keep their
original copyright notices and are in `src/main/java/com/advancedmap/cache/`:

| File here | From `cache/src/main/java/net/runelite/cache/` | Changes |
|---|---|---|
| `MapImageRenderer.java` | `MapImageDumper.java` | Draws one region at a time from a `MapSource` instead of a cache folder on disk; the command-line tool, whole-world images, world map labels, inter-map link icons, the render switches and the out-of-bounds print are left out; map scenery comes as ready-made `MapSprite`s; the 32 tile shapes are a table of the numbers `MapImageDumper`'s generator methods give, in place of those methods; the wall and door colours are the constants its fixed `random()` gave; map icons are left out of the pictures (Advanced Map draws them itself, so they can be clicked and turned off); pictures are see-through where a floor has no tile (ARGB), so a floor can be drawn over the floors below it; a map scenery picture cut by the left or top edge of a region's picture is drawn from the cut on, where `MapImageDumper` starts at the picture's first pixel again; a region's objects are grouped by tile once instead of the whole list being gone through for every tile (the same pictures); the pixel runs of walls, corners, pillars and diagonals go through two small helpers, a map scenery picture is copied with whole numbers (its scale is 1 at the game's own 4 pixels a tile), the neighboring regions' objects are drawn in a loop, and the ground's draw offset, always 0, is dropped (the same pictures: 1,600 made-up regions drawn before and after) |
| `Region.java`, `Location.java`, `Position.java` | `region/` | Package only; a method nothing here calls removed from `Region.java` and from `Position.java`; the tile heights, which a flat map never reads, are not worked out or kept (`HeightCalc.java` is not copied); `Region.loadTerrain` reads the ground straight from the map file's bytes with the loop of `definitions/loaders/MapLoader.java`, so that file and `MapDefinition.java`, which it filled for `Region` to copy from, are not copied |
| `LocationsDefinition.java`, `UnderlayDefinition.java`, `OverlayDefinition.java`, `ObjectDefinition.java`, `AreaDefinition.java` | `definitions/` | Package only; `OverlayDefinition` and `UnderlayDefinition` take a colour's hue, saturation and lightness from one `JagexColor.hsl`, the arithmetic each has written out in the original; `ObjectDefinition` keeps, of an object's models, only whether the first is ordinary scenery (which is all `ObjectLoader` asks of them), and not its category or horizontal offset |
| `LocationsLoader.java`, `UnderlayLoader.java`, `OverlayLoader.java`, `ObjectLoader.java`, `AreaLoader.java`, `EntityOpsLoader.java` | `definitions/loaders/` | Package only; the object, area, underlay and overlay loaders end a record at an opcode they do not know (a game update's) instead of reading on; a method nothing here calls removed from `ObjectLoader.java` |
| `EntityOpsDefinition.java` | `EntityOpsDefinition.java` | Package only; only an object's plain options are kept: its sub-options and the options a variable's value shows, which nothing here reads, are left out with their classes and their decoders in `EntityOpsLoader.java`, and `ObjectLoader.java` reads past their bytes |
| `JagexColor.java` | `models/JagexColor.java` | Package only; methods nothing here calls removed |
| `InputStream.java` | `io/InputStream.java` | Package only, no longer extends `java.io.InputStream`, and readers nothing here calls removed; the characters of bytes 128 to 159 are one string with the `?` of the empty ones in it; `readParams` is `skipParams`, which reads past the parameters without building the map of them nothing here reads |
| `WorldMapElements.java` | `definitions/loaders/WorldMapCompositeLoader.java`, `definitions/loaders/WorldMapDataLoader.java`, `definitions/loaders/WorldMapElementLoader.java`, `definitions/WorldMapCompositeDefinition.java` | Combined into one reader of a composite map file that returns its elements at their world positions; the current format only; the definition classes are left out |

The license text, as it appears with the first holder's notice:

```
Copyright (c) 2016-2017, Adam <Adam@sigterm.info>
All rights reserved.

Redistribution and use in source and binary forms, with or without
modification, are permitted provided that the following conditions are met:

1. Redistributions of source code must retain the above copyright notice, this
   list of conditions and the following disclaimer.
2. Redistributions in binary form must reproduce the above copyright notice,
   this list of conditions and the following disclaimer in the documentation
   and/or other materials provided with the distribution.

THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND
ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED
WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT OWNER OR CONTRIBUTORS BE LIABLE FOR
ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES
(INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES;
LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND
ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
(INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS
SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
```

The teleport destinations in `src/main/resources/com/advancedmap/teleports.tsv` (read by `Teleport.java`) are
transcribed from RuneLite's world map plugin,
`runelite-client/src/main/java/net/runelite/client/plugins/worldmap/TeleportLocationData.java` at the same release (the published `client-1.13.4-sources.jar`): every destination, its kind, item, Magic level, tile and icon
file name. The 92 icons themselves, in `src/main/resources/com/advancedmap/teleports/`, are copied unchanged from
the same plugin's resources in the published `client-1.13.4.jar` (`net/runelite/client/plugins/worldmap/`). The
16 runecrafting altars at the end of `teleports.tsv` (name, Runecraft level and tile) are transcribed from that
plugin's `RunecraftingAltarLocation.java` in the published `client-1.13.6-sources.jar`, and their 15 rune icons
(`*_altar_icon.png`, in the same folder) are copied unchanged from `client-1.13.6.jar`. The agility shortcuts' levels come from RuneLite's
`net.runelite.client.game.AgilityShortcut`, used through the client at runtime and not copied.

The rocks at each mining site in `src/main/resources/com/advancedmap/mining-sites.tsv` (167 sites, as "2 Iron", "3
Coal") are transcribed from the same plugin's `MiningSiteLocation.java` at the same release (runelite/runelite
`ad137adad1cb5052a5fef6e391888a8895d09830`): each site's tile and its rock counts, nothing else. That file carries the
license above under "Copyright (c) 2020, dekvall <https://github.com/dekvall>".

The trees at each rare trees icon in `src/main/resources/com/advancedmap/rare-trees.tsv` (183 tiles, as "Yew tree",
Woodcutting 60) are transcribed from the same plugin's `RareTreeLocation.java` at the same release: each tree's name,
level and tiles, nothing else. That file carries the license above under "Copyright (c) 2018, Spedwards
<https://github.com/Spedwards>". Its last three rows (the trees at the rare trees icon in Lumbridge) are from the
Old School RuneScape Wiki's `locline` table, read on 2026-12-06, under the wiki's license below.

The names of the transport icons in `src/main/resources/com/advancedmap/transport-points.tsv` (207 icons, as
"Minecart to Keldagrim", and where 77 of them go) are transcribed from the same plugin's
`TransportationPointLocation.java` at the same release: each icon's name, tile and destination, nothing else. That
file carries the license above under "Copyright (c) 2019, Kyle Sergio <https://github.com/ksergio39>", "Copyright (c)
2019, Bryce Altomare <https://github.com/Twinkiel0ver>" and "Copyright (c) 2019, Kyle Stead
<http://github.com/kyle1elyk>".

The other copied files carry the same license under their own holders, named in each file's header: Adam
<Adam@sigterm.info> (2016-2017 and 2017), Abex (2020 and 2026), Christopher Brown <christoabrown@gmail.com> (2024,
`WorldMapElements.java`), Morgan Lewis <https://github.com/MESLewis> (2018, `teleports.tsv`) and Dava96
<https://github.com/Dava96> (2019, the runecrafting altars in `teleports.tsv`).

The test-only `logback-test.xml` comes from the example plugin (same license, Adam's notice kept in the file).

## Shortest Path's transport lists (BSD 2-Clause)

`src/main/resources/com/advancedmap/transports.tsv`, where spirit trees, gnome gliders, fairy rings, hot air balloons,
magic carpets, magic mushtrees, quetzals, minecarts, canoes, boats, ships, charter ships and levers go, is derived from
[Shortest Path](https://github.com/Skretzo/shortest-path)'s `src/main/resources/transports/` files of those names, at
its Plugin Hub pin `50f30435f37d1d5c5e2af790925fa7aa70b7840d` (authors on the Plugin Hub: Skretzo, FIrgolitsch,
wvanderp, mpickering). Kept: each origin and destination tile and its name; boarding tiles within 4 tiles of each other
merged into one spot; everything else (items, quests, skills, durations, varbits) left out.
`src/main/resources/com/advancedmap/transport-costs.tsv` takes from the same files at the same pin each trip's fare
(the coins it needs) and what it needs to be taken (quests, skill levels, other items), by origin and destination
tile (the Keldagrim carts' rows by the cart icons' tiles in `transport-points.tsv`); durations and varbits are left
out. 28 rows of
`src/main/resources/com/advancedmap/dungeon-links.tsv`, where surface dungeon entrances the game's own map does not
link lead, are taken from its `transports.tsv` at the same pin (origin and destination tiles only), and so are the
ways between two underground places (ladders, ropes, stairs, tunnels) in `src/main/resources/com/advancedmap/inner-links.tsv`,
which a dungeon's preview follows to its lower floors (origin and destination tiles only). The 25 teleports at the end
of `src/main/resources/com/advancedmap/teleports.tsv` that RuneLite's list lacks (10 items, 15 minigame teleports) take
their tile and item id from its `teleportation_items.tsv` and `teleportation_minigames.tsv` at the same pin, and the
house portal of each house location in `houses.tsv` (read by `YourPlaces.java`) takes its tile from that pin's "Teleport to House" rows in
`teleportation_spells.tsv` (the outside tile of each varbit 2187 value). Shortest Path's license,
as published in that repository (its copyright line is the license template's, unfilled):

```
BSD 2-Clause License

Copyright (c) <YEAR>, <COPYRIGHT HOLDER>
All rights reserved.

Redistribution and use in source and binary forms, with or without
modification, are permitted provided that the following conditions are met:

1. Redistributions of source code must retain the above copyright notice, this
   list of conditions and the following disclaimer.

2. Redistributions in binary form must reproduce the above copyright notice,
   this list of conditions and the following disclaimer in the documentation
   and/or other materials provided with the distribution.

THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE
FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL
DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR
SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER
CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY,
OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE
OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
```

## Multi Lines and Wilderness Lines (BSD 2-Clause)

`src/main/resources/com/advancedmap/multi-combat.tsv`, where combat is multi-way, is taken from two Plugin Hub plugins:
outside the Wilderness, the areas of [Multi Lines](https://github.com/tsbreuer/Multi-Lines) (its
`MultiLinesData.json` on the `geoJSON` branch at `694b258744a4dcb2c9d19b18a7aae38875eb9113`, 2026-06-08: the areas
it marks enabled and not removed); in the Wilderness, the rectangles of
[Wilderness Lines](https://github.com/Nightfirecat/plugin-hub-plugins) (`WILDERNESS_MULTI_AREAS` in
`WildernessLinesPlugin.java` at its Plugin Hub pin `d81bb4c444c3772b1563be8a8fcc2252c84a0a4f`). Only the areas' names
and tiles are kept; no code is included, and nothing is downloaded while the plugin runs. `WildernessLinesPlugin.java`
itself carries the license under its own holders, reproduced here: "Copyright (c) 2018, Woox
<https://github.com/wooxsolo>", "Copyright (c) 2021, Jordan <nightfirecat@protonmail.com>" and "Copyright (c) 2024,
tsbreuer <tsbreuer@gmail.com>". Both repositories publish the same license, with the same copyright line:

```
BSD 2-Clause License

Copyright (c) 2022, Jordan
All rights reserved.

Redistribution and use in source and binary forms, with or without
modification, are permitted provided that the following conditions are met:

1. Redistributions of source code must retain the above copyright notice, this
   list of conditions and the following disclaimer.

2. Redistributions in binary form must reproduce the above copyright notice,
   this list of conditions and the following disclaimer in the documentation
   and/or other materials provided with the distribution.

THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE
FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL
DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR
SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER
CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY,
OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE
OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
```

## The map itself

Nothing of the map is bundled or downloaded. Advanced Map draws it, while you play, from the game data your own
client has already downloaded from Jagex, the same way the game's world map and RuneLite's own tools read it.
The game and its data are Jagex's; this plugin is not affiliated with or endorsed by Jagex.

## Images

`icon.png` and the map window's icon are this project's own drawing, made in code (`MapIcon.java`) and licensed with
the rest of the project under the BSD 2-Clause License. So are the pictures a player's markers can have
(`MarkerIcons.java`). The only game artwork included is the monster pictures below.

## Monster pictures (Jagex's artwork, from the Old School RuneScape Wiki)

`src/main/resources/com/advancedmap/monsters/` holds one picture for each monster the map shows (847). They are
the monster images from the [Old School RuneScape Wiki](https://oldschool.runescape.wiki/), each the main image of
the monster's page there, downloaded once on 2026-11-14 (Nex's on 2026-11-15, 26 bosses' on 2026-11-29). The images are Jagex's artwork, which the wiki uses with
Jagex's permission; they are not covered by the wiki's CC BY-NC-SA licence and are not under this project's BSD
license. They are included under Jagex's
[Fan Content Policy](https://legal.jagex.com/docs/policies/fan-content-policy):

Created using intellectual property belonging to Jagex Limited under the terms of Jagex's Fan Content Policy.
This content is not endorsed by or affiliated with Jagex.

Changes: each picture trimmed to the monster, scaled so its longest side is 64 pixels, and reduced to 128 colours;
named after the monster as the map names it. Nothing is fetched while the plugin runs. Ground items' pictures are
not bundled: they are the game's own item icons, drawn by RuneLite while you play.

## Facts from the Old School RuneScape Wiki

What the buildable bank chests need (Construction and Sailing levels, quests, materials) and which quest opens the
Corsair Cove and Ape Atoll banks, the Culinaromancer's Chest and the hole from Lumbridge Castle's cellar were checked
on the [Old School RuneScape Wiki](https://oldschool.runescape.wiki/) on 2026-10-26 (pages "Buildable bank chests",
"Lumbridge Castle", "Corsair Cove" and "Ape Atoll bank"; the wiki's text is licensed CC BY-NC-SA 3.0). The
underground tiles of the Tonali Cavern, Shayzien Prison, Scabaras Dungeon, Ogre Enclave and Skavid caves in
`dungeon-links.tsv` are those pages' map coordinates, checked on 2026-10-27. Only those
game facts are written in `unlockables.tsv` (read by `Unlockable.java`); no wiki text or image is included, and nothing is fetched while the
plugin runs. Which chests and banks there are, and whether a player has built or opened one, come from the game.

Three more data files hold game facts checked on the same wiki, under the same license and credit. In
`src/main/resources/com/advancedmap/named-icons.tsv` (read 2026-10-31 to 2026-12-05), the names of icons the game's
map gives only a kind, the wiki page each one opens, and what it needs (a skill level), with each icon's tile taken
from the game's map. In `src/main/resources/com/advancedmap/shortcuts.tsv` (read 2026-11-07), which achievement diary
an agility shortcut needs. In `src/main/resources/com/advancedmap/label-names.tsv` (read 2026-11-10), the tiles of
the 13 random event areas, from each event's page map, checked against the game's map moves. Changes: only names,
tiles, page names and needs kept; no wiki text or image is included.

## Data from the Old School RuneScape Wiki (CC BY-NC-SA 3.0)

`src/main/resources/com/advancedmap/shops.tsv` (shops, where they are, what they sell, the price, currency and
stock) and `src/main/resources/com/advancedmap/spawns.tsv` (where monsters, NPCs and items lying on the ground are,
and monsters' combat levels) are adapted from the [Old School RuneScape Wiki](https://oldschool.runescape.wiki/)'s
structured data (its Bucket tables `infobox_shop`, `storeline`, `map`, `locline`, `infobox_monster` and
`infobox_npc`, read on 2026-10-27, with `locline` read again on 2026-12-06 for the spawns the wiki added, moved or
renamed since and `infobox_shop` and `storeline` for one new shop; and the item names of `infobox_item`, read on
2026-10-30, to tell items' spawns
in `locline` from scenery's; and, read on 2026-11-01, the Slayer masters, skill masters, tutors and quest-starting
NPCs of its categories and `quest` table, placed at the map in each one's page infobox). The wiki's content is
licensed under
[CC BY-NC-SA 3.0](https://creativecommons.org/licenses/by-nc-sa/3.0/); these two files are adaptations and are
shared under the same license, credited to the Old School RuneScape Wiki's contributors. Changes: only names,
tiles, prices and levels kept; each shop placed by its page's map, else its owner's spawn; tiles the wiki gives on
one of the game's other world maps (a dungeon that map draws somewhere else, such as the Kalphite Queen's chamber)
moved back to where they are in the world, using that map's squares as the game's cache lists them; pages in the
wiki's "Discontinued content" category (removed from the game, such as the Realm of Memories) left out; a tile on a
floor where the game's own map draws no ground (a platform up a tree, an upstairs room it leaves out) put on the
nearest floor below that has ground, with the floor the wiki gives kept beside it; prices and stock
as the wiki gave them that day (they can be out of date). The Shilo Village cart's fare, and that the Karamja elite
diary makes it free, are from the wiki's "Shilo Village cart system", "Hajedy" and "Vigroy" pages, checked the same day.
Nothing is fetched from the wiki while the plugin runs.

`src/main/resources/com/advancedmap/hunter-wiki.tsv` (hunter areas RuneLite's list leaves out, each with its creature
and Hunter level) is adapted from the same wiki under the same license: tiles from its Bucket table `locline` (read
on 2026-10-27, and on 2026-12-06 for five rows at the game's new hunter icons), and the crab trapping levels from its "Red crab (Hunter)", "Blue crab (Hunter)" and "Rainbow crab
(Hunter)" pages (read on 2026-10-30). Changes: each area's tiles reduced to their middle; areas within 25 tiles of
one RuneLite's list has left out.

`src/main/resources/com/advancedmap/icon-notes.tsv` (what each minigame is, what it needs and its main rewards, shown
in the minigame's info box) is written for this plugin from the facts on each minigame's page on the same wiki
(read on 2026-11-07 and 2026-11-29, and on 2026-12-05 for the three Barracuda Trials), and is shared under the same
license. Changes: a few short lines a minigame,
in the plugin's own words; only rewards and requirements the page names.

`src/main/resources/com/advancedmap/sailing-docks.tsv` (where a boat can dock, the Sailing level and quest it needs) is
adapted from the same wiki under the same license: the "Dock at" lines of its "Sailing/Level up table" page (read on
2026-10-31, and on 2026-12-05 for The Graveyard and Red Rock's quest) and the table of its "Mooring point" page
(read on 2026-12-05) for the quests and other needs that table adds. Changes: each place's name, level, quest and
other need only, the need cut to a few words, one row per place; Port Piscarilius spelled as the game spells it;
the four docks the first page left out on the
first day (Red Rock, Last Light, Remote Island, Wyrmscraig Cavern) added with the
names and levels of the game's own dock table; and, for a dock the game's map labels do not lead to, the tile of the
game's docking icon. The last row of
`src/main/resources/com/advancedmap/transport-points.tsv`, the group ironmen's portal from Lumbridge to the Node, takes
the Node's place from the same wiki's "The Node" page (read on 2026-10-31). The two rows in
`src/main/resources/com/advancedmap/transports.tsv` for fairy ring DLP at Grimstone take the ring from the same wiki's
"Fairy ring" page (read on 2026-10-31). The rows for the Gemstone Crab's caves take the caves and the crab's three mines from the same
wiki's "Cave (Gemstone Crab)" and "Gemstone Crab" pages (read on 2026-10-31).

`src/main/resources/com/advancedmap/monsters.tsv` (each searchable monster's hitpoints, max hit, attack styles, whether
it is aggressive or poisonous, Slayer level, the Slayer masters who assign it, what it is weak to) and
`src/main/resources/com/advancedmap/drops.tsv` (every drop of each searchable monster's main version, with its
quantity and rate) are adapted from the same wiki's Bucket tables `infobox_monster` and `dropsline`, read on
2026-10-28, under the same license and credit. Changes: one line a monster, the versions of a monster merged
(hitpoints and max hit as a range), weakness taken as its lowest defence bonus and its elemental weakness; the rare
drop table's own rows left out, as are drops given only during a quest (found with the same wiki's item table
and the monsters' pages, read 2026-11-30), and the drops put in an order of Advanced Map's: always, the rare ones only a few
monsters drop, the other rare ones, then the rest most common first. The Wiki button under a monster's list opens its
wiki page in the browser; nothing is fetched.

`src/main/resources/com/advancedmap/quest-needs.tsv` (what 11 quests and 4 parts of Recipe for Disaster need where the
game's own quest table and the wiki differ, the levels 50 need only to be finished, and the levels recommended for 38), and the quests' rows of `icon-notes.tsv`, are adapted from the same wiki's
Bucket table `quest` and its quest pages, read on 2026-12-14, under the same license and credit.

## Behavior references (no code copied)

- Where each map link leads (a dungeon's entrance to the dungeon and back) is read at runtime from the game's own
  client script for it, `worldmap_intermap_op` (script 1705), found in RuneLite's published decompiled scripts
  ([runelite/cs2-scripts](https://github.com/runelite/cs2-scripts), commit `1d418ff`); the Wilderness level rules
  `Wilderness.java` re-derives were read from the same scripts' `wilderness_level`. How a compiled script is laid
  out was learned from RuneLite's cache library (`ScriptLoader`, BSD 2-Clause, release 1.13.4); `MapLinks.java` is
  this project's own decoder, and no code or data from either is included.
- [Shortest Path](https://github.com/Skretzo/shortest-path) (BSD 2-Clause) was also read, at its Plugin Hub version
  1.22.1 (commit `50f30435f37d1d5c5e2af790925fa7aa70b7840d`), to learn which plugin messages it sends and takes, so
  its route can be drawn. Its transport data above is the only part of it included.
- [Extended Render Distance](https://github.com/Conrad33/extended-render-distance) was read to confirm that a
  plugin can read map regions from the client's cache through `Client.getIndex`. Nothing from it is included.

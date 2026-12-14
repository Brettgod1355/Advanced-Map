# Advanced Map

[![Plugin Hub installs](https://img.shields.io/badge/dynamic/json?url=https%3A%2F%2Fbrettgod1355.github.io%2Fhub-installs%2Fdata%2Fbadges.json&query=%24.counts%5B%27advanced-map%27%5D&label=installs&color=dc8a00)](https://runelite.net/plugin-hub/show/advanced-map)

**A world map for RuneLite that shows the whole world at once, zooms in to a single tile, and finds anything on it.**

<!-- ANIMATION: the whole world zooming in to Prifddinas, the search box empty. 9 seconds, loops; a click opens the tour. -->
[<img src="docs/images/tour.webp" alt="Zooming from the whole world in to a single tile" width="100%">](https://www.youtube.com/watch?v=_sWqHCQ0dEQ)

[▶ Watch the full tour on YouTube](https://www.youtube.com/watch?v=_sWqHCQ0dEQ)

Install **Advanced Map** from RuneLite's Plugin Hub, then press **Ctrl+M** or click the **world map orb**.

## A map that builds and updates itself

Advanced Map does not ship a picture of the world. It draws one on your computer from the game data your client
already has, and keeps it current by itself.

- **Builds itself.** The first time, it draws the whole world in the background while you play, nearest you
  first, using spare processor time. A few minutes, once per computer, shared by every account and profile.
- **Checks for changes.** It compares what it has saved with the game's current data, place by place.
- **Updates itself.** When Jagex changes the world (a new island, a moved wall, a new icon), the changed places
  are redrawn: as you look at them, or all of them in the background after an update that changes the whole
  map's look. No plugin update needed, and nothing for you to do.
- **Then stays fast.** Once built, the map opens within a second.
- **Nothing downloaded, nothing sent.** It all comes from your own client.

<details>
<summary><b>Good to know: while it builds, plugin updates, memory</b></summary>

- **While it builds.** Places not built yet are blank or blurry, and the map says "Building the map... N to go"
  at the top left; the Welcome page in its menu shows the same count.
- **What needs a plugin update.** New shops, monsters and their drops show in the search once the plugin is
  updated, and a brand-new quest's started or finished state once RuneLite knows the quest.
- **Memory.** While the map is open it keeps the pictures it has drawn at hand, so moving back over them is
  instant; closing it lets go of all but the smallest ones (about 32 MB at most), which a reopening needs first.
- **Key Remapping**: with RuneLite's Key Remapping plugin on, the letters it remaps are still typed into the search,
  but Enter on a result also unlocks the game's chat, as that plugin does for any Enter. Press Escape or click the
  chat to lock it again.

</details>

## What it does

<table>
<tr>
<td width="50%" valign="top">

<!-- ANIMATION B2: Type "d scim": the results list fills, click a shop, its stock opens. 6 seconds, loops. -->
<img src="docs/images/search.webp" alt="Search" width="100%">

**Find anything**<br>Places, shops and what they sell, monsters, fishing spots, fairy ring codes, even coordinates. Loose spelling and nicknames work.

</td>
<td width="50%" valign="top">

<!-- ANIMATION B3: Point at a monster picture: stats and drops slide in on the right. 6 seconds, loops. -->
<img src="docs/images/monsters.webp" alt="Monsters and drops" width="100%">

**Monsters, drops and ground items**<br>Zoomed in, every monster and ground item is on the map as its own picture, with stats and every drop a point away.

</td>
</tr>
<tr>
<td width="50%" valign="top">

<!-- ANIMATION B4: Point at a dungeon entrance for its preview, click in, back button out. 6 seconds, loops. -->
<img src="docs/images/dungeon-preview.webp" alt="Dungeon preview" width="100%">

**Dungeon preview**<br>A dungeon’s entrance shows a small map of where you come out and every monster inside. Click to go there; your mouse’s back button takes you back to where you were.

</td>
<td width="50%" valign="top">

<!-- ANIMATION B5: Point at a charter ship: lines fan out to every port with the fares listed. 5 seconds, loops. -->
<img src="docs/images/transport-lines.webp" alt="Transport lines" width="100%">

**See where it goes**<br>Ships, canoes, spirit trees and fairy rings draw lines to where they go, with fares and what the trip needs.

</td>
</tr>
<tr>
<td width="50%" valign="top">

<!-- PICTURE B6: The map in a small box in a corner of the game view while the character fights or banks beside it. -->
<img src="docs/images/over-the-game.webp" alt="Over the game" width="100%">

**Out of the way**<br>A box you can move and size, the whole game view, or its own window. The game keeps going around it.

</td>
<td width="50%" valign="top">

<!-- LOOP B7: The settings beside the map, Monster size and Icon size dragged up and down. -->
<img src="docs/images/sizes.webp" alt="Icon and monster sizes changing" width="100%">

**Make it yours**<br>Your own markers, your marker’s look, how big icons and monsters are drawn, which icons show and from which zoom level.

</td>
</tr>
<tr>
<td width="50%" valign="top">

<!-- PICTURE B10: A minigame's icon pointed at (Barbarian Assault or Tempoross): its box at the top right with what it is, what it needs, its rewards and the Wiki button. -->
<img src="docs/images/minigames.webp" alt="A minigame's details" width="100%">

**Bosses and minigames**<br>Every boss stands where you go in to fight it, and a minigame’s icon says what it is, what it needs and what it gives.

</td>
<td width="50%" valign="top">

<!-- ANIMATION B11: Right-click a spot, choose Nearby teleports: the list of ten opens, click a row, the map goes there and the spot is ringed. 6 seconds, loops. -->
<img src="docs/images/nearest-teleport.webp" alt="Nearby teleports" width="100%">

**Get there**<br>Right-click any spot for the ten teleports and transports that land closest to it.

</td>
</tr>
</table>

**What's new:** every version's changes are in the [release notes on GitHub](https://github.com/Brettgod1355/Advanced-Map/releases).

## Everything in detail

Click a line to open it.

<details>
<summary><b>Controls</b></summary>

| To | Do |
|---|---|
| Move the map | Drag it |
| Zoom | Scroll, around the pointer |
| Go back to your character | The round button at the bottom right (it keeps following you until you drag). A map you moved opens where you left it until you press it |
| Go back after a jump (into a dungeon, to a search result or a pin) | The mouse's back button; its forward button goes on again |
| Go to your clue scroll's spot or Quest Helper's next step | Click its icon on the map (it waits at the map's edge when the spot is out of view), or click the globe in the bottom right corner of the clue's own window, or right-click the clue or the world map orb and pick "Open Advanced Map: Clue Scroll" (or Quest Helper on the orb), or press the key you set under "Show clue or quest spot" |
| Change floor | The arrows at the top right, with the floor's name between them |
| Switch surface / underground | Click the floor's name between those arrows |
| See what an icon is | Rest the pointer on it; click it to keep its box open |
| Add a marker, route somewhere, hide an icon | Right-click the spot or the icon |
| Find the teleports and transports near a spot | Right-click a spot and choose "Nearby teleports" |
| Choose which icons show, show monsters and ground items, mark your Slayer task, tint multi-combat areas | The Filters button at the top left |
| Open the menu: help, settings, what's new, where to write | The three lines at the top left |
| Search | Click the search box at the top and type; Enter or a click on a result goes there |
| Choose what the search looks in | The three lines beside the magnifying glass |
| Move or size the box over the game | Drag its top or bottom bar, or a corner |
| Fill the game view with the map | The square button next to the close button |
| Pop the map out into its own window | The button with an arrow leaving a window, at the top right |
| Close a search, a list or an info box | Escape, with the pointer on the map (then Escape again closes the map) |

While the box is open the game goes on around it: a click beside the box is the game's, and so is Escape with
the pointer over the game (closing the bank, say), unless you are typing in the search box. While you type in the
search box, the F-keys still open the game's tabs.

</details>

<details>
<summary><b>Search</b></summary>

<!-- VIDEO B8: Searching in depth. The same as the search clip above but slower and with the "Search in" list opened and a kind unticked. 30 seconds.
     To add it: edit this file on github.com and drag the .mp4 onto this line; GitHub puts a player here. -->

The box at the top finds places, dungeon and minigame entrances, everything shops sell, monsters and NPCs, matched
loosely the way the Grand Exchange does ("d scim" and "dragon sim" both find the dragon scimitar, "kbd" the King
Black Dragon). Places come first, the bigger first, and nicknames work ("ardy", "fally", "zeah").

- **A place** moves the map there.
- **An item** lists the shops that sell it and the price, nearest first. Items that lie on the ground (a knife on a
  table, a bucket by a well, flax in a field) are a result of their own: every spot marked, listed by area, nearest
  first.
- **A monster or NPC** marks every spawn and lists them by area. A monster comes with its hitpoints, max hit,
  weakness, Slayer level and masters, every drop with its rate (what it always drops first, then its own rare drops,
  then the rest), and a Wiki button kept under the list.
- **Fairy ring codes** ("cks"), **fishing spots by catch** ("lobster"), **hunter areas by creature**
  ("chinchompa") and **kinds of icon** ("bank", "anvil", "altar": every one, nearest first) are found too.
- **Coordinates** go to that tile: "3222, 3218", with or without the comma, and a third number for the floor
  ("3222 3218 1").

Shops are found through what they sell; turn on "Search finds shops by name" to list them by name as well.

**Search in**: the three lines beside the magnifying glass open a list of every kind of result (places, dungeons and
minigames, map icons, fairy rings, shops and what they sell, items on the ground, monsters, NPCs, fishing and hunter
spots, your markers). Untick a kind to leave it out of the results; "Search everything" ticks them all again. The
lines light up while something is left out, and a search that finds nothing says how many kinds are off. The choice
is kept between sessions.

</details>

<details>
<summary><b>Icons, shops and transports</b></summary>

Banks, quests, shops, shortcuts, teleports and every other icon of the game's map, each with details on hover or
click: a quest's difficulty and everything it needs, a shortcut's Agility level, a spell's Magic level and quest.
A shortcut or a rope that needs an achievement diary says which one, green once it is done and red until.
Where the game's map only says what kind of place it is, this one says what is there: a mining site's rocks, a
fishing spot's catch, a hunter area's creature and Hunter level, a rare tree's kind, and each minigame's name.

- **Quests** you haven't started wear a blue "!" when you have everything they need, an orange one when you can
  start but not finish them, and a red mark when you can't start. The box
  at the top right lists the levels, quest points and quests, green or red, then the levels recommended besides, green
  or yellow, with a Wiki button under it.
- Agility shortcuts and teleport spells you can't use yet are grayed out with a red mark, and finished quests are
  left out (both can be turned off).
- Banks the game's map leaves out get an icon too (the Culinaromancer's Chest in Lumbridge Castle's cellar, the
  Lovakengj blast mine's other chests ...). Bank chests you build yourself and banks a quest opens stay grayed out
  until you have built or opened them; click one for what it needs.
- **Shops**: point at one, general stores included, for what it sells and for how much; click it to keep the list
  open. Shops the game's map leaves out get an icon too (the Blast Furnace's ore seller and armour store).
- **Teleports** each show their own icon (a spell its spellbook's, jewellery and other items their item), including
  the item and minigame teleports RuneLite's own list leaves out.
- **Transports**: point at a charter ship, a canoe, a spirit tree, a Wilderness obelisk, a lever or another
  transport for lines to where it goes and a list of each place with the fare and what the trip needs; click it to
  keep them. Fairy ring codes and spirit tree destinations show beside them when zoomed in.
- **Docking points and ports** name their place and the Sailing level docking there needs, green when you have it.
- **Minigames**: point at a minigame's icon for what it is, what it needs and its main rewards, in the box at the
  top right with a Wiki button under it; click the icon to keep the box. Minigames the game's map leaves out
  get an icon of their own, such as Tempoross at the Sea Spirit Dock.

- **Filters** at the top left lists every kind of icon, grouped (Banks, Quests, Shops ...) and searchable: tick or
  untick a whole group or a single kind. Right-click any one icon to hide just that one; "Show hidden icons" brings
  them back faded so they can be unhidden.

</details>

<details>
<summary><b>Monsters and ground items</b></summary>

On by default (unticked at the top of the Filters list). zoomed in close, one
icon for each area a monster lives in or an item lies in, each drawn as its own picture. Point at a
monster for its stats and every drop on the right and dots on its spawns in that area, or at an item for its
spots there; a click keeps them. Under a monster's list, **All spots** shows every place it lives (Back returns)
and **Wiki** opens its page. Right-click either to hide it or open its wiki page.

A boss fought in an instance or behind a door (Zulrah, the Barrows brothers, TzTok-Jad, the Nightmare and
others) has its mark where you go in to fight it. A boss with several forms names each one's max hit. Drops a
monster gives only once, during a quest, are left out of its list.

</details>

<details>
<summary><b>Dungeons and floors</b></summary>

- **Dungeon preview**: point at a dungeon's entrance for its name, a small map of where you come out, and every
  monster inside, down its ladders and ropes to the lower floors too. Click the entrance to go in, at the zoom
  you were at: the spot you come out on is ringed and lands where you clicked, so the map does not slide. The
  mouse's back button takes you back to where you were. The Kalphite Lair, the Kalphite Queen's chamber and the
  Motherlode Mine can be clicked into and out of as well.

- **Floors**: the floors below the one shown are drawn darkened underneath, so you can see where you are. Zoomed
  out, the ground floor shows every floor's icons, as the game's map does; from Zoom 15 in, each icon is on its own
  floor.
- **Prifddinas** is drawn inside its walls in Tirannwn, with its icons, teleports and transports, although the game
  keeps the city on a map of its own.

</details>

<details>
<summary><b>Your own markers</b></summary>

Right-click anywhere and choose "Add marker here", give it a name and pick one of 13 pictures and 9 colors.
Right-click a marker to edit or remove it; the search finds markers too. Markers are shared by every account you play
on this computer, two clients at once included; turn off "Share markers between accounts" to keep each account's own.

</details>

<details>
<summary><b>Extra layers: Wilderness lines, multi-combat, farming, Slayer task</b></summary>

<!-- PICTURE B9: The Wilderness with the level 20 and 30 lines and the multi-combat tint. -->
<img src="docs/images/multi-combat.webp" alt="Wilderness lines and multi-combat" width="100%">

- **Wilderness teleport limits**: zoomed in, red dashed lines show where the Wilderness passes level 20 and level
  30, above which most teleports stop working.

- **Multi-combat areas** (off by default, ticked at the top of the Filters list): tinted red with a solid edge
  when zoomed in, in the Wilderness and everywhere else.
- **Farming patches**: a dot on each patch icon, green ready, yellow growing, red diseased or dead, gray empty;
  click one for its crop and when it is ready. Read from what RuneLite's Time Tracking plugin saved.
- **Your Slayer task** (off by default): tick it at the top of the Filters list to mark every spawn of your task's
  monsters, with how many are left. The row names the task RuneLite's Slayer plugin keeps, or says there is none.
- **Your house and boats**: a pin at your player-owned house's portal, and one at the dock where each of your boats
  is moored.
- **Other plugins' markers**: a clue scroll's spot, Quest Helper's next step and other plugins' world map markers
  show on this map as well. A clue's or Quest Helper's icon waits at the map's edge while its spot is out of view,
  on another floor or on the other map (surface or underground), clear of the map's buttons: click it and the map
  goes to the spot, on its floor. A clue's own window has a globe in its bottom right corner that opens the map
  on its spot. While one is active, a right click on the world map orb lists "Open Advanced Map: Clue Scroll"
  (or Quest Helper), which opens the map there; with none active the menu is as it was. One key, set under
  "Show clue or quest spot", does the same: the nearest spot first, and the next when pressed again.
- **Arrow to you**: when you are out of view, an arrow at the map's edge points to you with how many tiles away.

</details>

<details>
<summary><b>Routes and the nearest teleport</b></summary>

Right-click anywhere on the map, or on an icon, and choose "Route here" to have
[Shortest Path](https://runelite.net/plugin-hub/show/shortest-path) show the way, with its route drawn on the map
("Route with" in the settings). Shortest Path must be installed and on.

Right-click anywhere and choose "Nearby teleports" for the ten teleports and transports (fairy rings, spirit trees,
charter ships and the rest) that land closest to that spot, nearest first, each with how many tiles away it lands
in a straight line. Click one to go to where it lands, ringed on the map. A spell you cannot cast yet says in red
what it needs.

</details>

<details>
<summary><b>The menu</b></summary>

The three lines at the top left open a menu down the left side of the map; each entry opens a page beside it, and
Escape closes the page, then the menu.

- **Welcome**: how far the map is built, and in a few lines how it is built and kept up to date. It opens by itself the first
  time you open the map, and once each time the client starts while the map is still first being built.
- **How the map works**: this help, inside the map.
- **Your markers**: every marker you made, nearest first, in the list on the right; click one to go there.
- **Hidden icons**: every icon you hid with a right-click, nearest first; click one to go there, where it shows
  faded so you can right-click it and choose Unhide.
- **Settings**: opens Advanced Map's page in RuneLite's own settings.
- **What's new**: what this version brings, with the full release notes on GitHub a click away. It opens by itself
  the first time you open the map after the Plugin Hub has updated the plugin with something new.
- **Help improve the map**: where to send ideas, suggestions and bug reports (Discord or GitHub, in your browser).
  On the map, right-click a spot, an icon or another plugin's marker and choose **Report a problem here**: a new
  GitHub issue opens with the place already filled in, and a picture of the map with the spot ringed is put on your
  clipboard to paste into it (Ctrl+V). The picture is only the map: nothing of the game, its chat or names.
- **Build the map again**: deletes the map saved on this computer and builds it again from the game's data.

The GitHub and Discord buttons at the bottom of the menu open the project's pages in your browser.

</details>

<details>
<summary><b>Settings</b></summary>

Every setting is in Advanced Map's entry in RuneLite's configuration panel. Which kinds of icon show is easiest to
choose with Filters on the map itself.

| Setting | Default | What it does |
|---|---|---|
| Open or close the map | Ctrl+M | The key that opens and closes the map |
| Show clue or quest spot | Not set | The key that opens the map on your clue scroll's spot or Quest Helper's next step: the nearest first, press again for the next |
| Route with | Shortest Path | The plugin "Route here" asks |
| World map orb menu entry | On | "Open Advanced Map" in the world map orb's right-click menu, when the left click is the game's |
| World map orb opens Advanced Map | On | A left click on the orb opens this map; the game's own map stays in the orb's menu |
| Open in its own window | Off | Opens the map popped out instead of over the game |
| Open where you left it | On | Once moved, the map opens where you left it until the round button takes it back to you; off, it always opens on you |
| Info on hover | On | Shows an icon's details when the pointer rests on it; off, a click shows them |
| Dungeon monsters | Highest level first | The order a dungeon preview lists its monsters in |
| Arrow to you | On | The arrow at the edge pointing to you when you are out of view |
| Wilderness teleport limits | On | The level 20 and 30 lines |
| Farming patch status | On | The dots on farming patch icons |
| Other plugins' markers | On | Other plugins' world map markers |
| Search finds shops by name | Off | Shops in the search results by their own names |
| Share markers between accounts | On | Your markers on every account, or only on the one they were made on |
| Your house and boats | On | The pins at your house's portal and your boats' docks |
| Place names | On | Kingdom, town and place names |
| Floor numbers | Ground, 2, 3, 4 | How floors above the ground are numbered (or Ground, 1, 2, 3) |

The **Icons** section holds "Hide completed quests", "Mark what you can't use yet", "Icon size", "Monster size",
"Ground item size", "Transport names" and your marker's look (crosshair, dot, pin or X), color and size;
the sizes scale monsters, ground items and your marker on their own. The **Zoom** section sets the zoom level (1, the
furthest out, to 22, the closest) that icons, town and place names, monsters and ground items, and the Wilderness and
multi-combat overlays show from (monsters and ground items from 12 at the furthest), and "Show zoom level" puts the level you are at beside the coordinates. Which kinds of icon show, your Slayer task and the multi-combat areas are ticked in Filters on the map.

</details>

<details>
<summary><b>For plugin authors</b></summary>

Other plugins can draw lines and markers on the map through RuneLite's `PluginMessage`, in world coordinates
(`WorldPoint`). Namespace `advancedmap`:

| Message | Data | Does |
|---|---|---|
| `layer` | `id` (String, required, start it with your plugin's name), `order` (Number, higher on top), `lines` (List of Maps: `points` List of `WorldPoint`, `color` `Color`, `width` Number, `dashed` Boolean), `markers` (List of Maps: `point` `WorldPoint`, `color` `Color`, `shape` `"circle"`, `"square"` or `"diamond"`, `size` Number, `label` String) | Draws a layer, replacing one with the same `id` |
| `removeLayer` | `id` | Removes a layer |
| `show` | `point` (`WorldPoint`), `zoom` (Number, optional: screen pixels per tile) | Opens the map on a point |

The map posts `state` with `open` (Boolean) when it opens or closes.

```java
Map<String, Object> line = new HashMap<>();
line.put("points", List.of(new WorldPoint(3222, 3218, 0), new WorldPoint(3210, 3424, 0)));
line.put("color", Color.CYAN);

Map<String, Object> layer = new HashMap<>();
layer.put("id", "myplugin:route");
layer.put("lines", List.of(line));
eventBus.post(new PluginMessage("advancedmap", "layer", layer));
```

Plugins that put markers on RuneLite's world map through `WorldMapPointManager` show on this map without any change.

</details>

## Privacy

- **The map is drawn from your own client's game data.** Nothing is downloaded, at startup or ever, and the plugin
  makes no network connections.
- **Shops, prices, monster spawns, stats and drops** come from the Old School RuneScape Wiki, bundled with the
  plugin when it is built (see Credits). They are updated with each release of the plugin.
- **What it reads in the client**: your position, levels, quest states and what you have unlocked (for the locked
  marks and the finished quests), and, read only, what RuneLite's Time Tracking and Slayer plugins have saved. It
  changes nothing of theirs.
- **What it keeps on your computer**, in RuneLite's plugin data folder: the built map (about 60 MB for the whole
  world), so it opens at once, one small file per marker, and a small file of what it remembers about this computer
  (the version last run, whether the Welcome page has opened).
- **What opens your browser**, each only when you click it: the GitHub and Discord buttons in the map's menu,
  "Help improve the map" (Discord, GitHub issues), "What's new" (the release notes on GitHub),
  "Report a problem here" (a new GitHub issue) and "Open its wiki page" on any icon.

## Feedback

Questions, ideas and bug reports: [GitHub issues](https://github.com/Brettgod1355/Advanced-Map/issues), or ask on
[Discord](https://discord.gg/c85DK83jWx).

## Credits and license

- The map drawing is RuneLite's own map renderer from its cache library (BSD 2-Clause), adapted to read the running
  client.
- Shops, their stock and prices, monster spawns, stats and drops, and the hunter areas RuneLite's list leaves out
  come from the [Old School RuneScape Wiki](https://oldschool.runescape.wiki/) (CC BY-NC-SA 3.0).
- Mining sites, rare trees, fishing spots, hunter areas, dungeon and minigame entrances come from RuneLite's own
  world map plugin (BSD 2-Clause).
- Transport routes and fares come from [Shortest Path](https://github.com/Skretzo/shortest-path) (BSD 2-Clause).
- Monster pictures are Jagex's artwork, from the [Old School RuneScape Wiki](https://oldschool.runescape.wiki/),
  included under Jagex's [Fan Content Policy](https://legal.jagex.com/docs/policies/fan-content-policy):

  Created using intellectual property belonging to Jagex Limited under the terms of Jagex's Fan Content Policy.
  This content is not endorsed by or affiliated with Jagex.

Every bundled source, its license and what was changed are listed in
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). Advanced Map itself is under the BSD 2-Clause license
([LICENSE](LICENSE)).

Advanced Map is not affiliated with Jagex or RuneLite. Old School RuneScape is a trademark of Jagex Ltd.

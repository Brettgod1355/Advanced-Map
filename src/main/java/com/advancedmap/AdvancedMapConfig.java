/*
 * SPDX-License-Identifier: BSD-2-Clause
 * Copyright (c) 2026, Brettgod1355 <github.com/Brettgod1355>
 * See LICENSE for redistribution conditions and disclaimer.
 */
package com.advancedmap;

import java.awt.Color;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;
import net.runelite.client.config.Keybind;
import net.runelite.client.config.Range;
import net.runelite.client.config.Units;

@ConfigGroup(AdvancedMapConfig.GROUP)
public interface AdvancedMapConfig extends Config
{
	String GROUP = "advancedmap";
	String HIDDEN_ICONS = "hiddenIcons";
	String WINDOW_BOUNDS = "windowBounds";
	String GAME_BOUNDS = "gameBounds";
	String GAME_MAXIMIZED = "gameMaximized";
	String SHOW_HIDDEN = "showHidden";
	String ICONS_OFF = "iconsOff";
	String HIDDEN_TYPES = "hiddenTypes";
	String MARKERS = "markers";
	String MULTI_COMBAT = "multiCombat";
	String FARMING_STATUS = "farmingStatus";
	String PLUGIN_MARKERS = "pluginMarkers";
	/** A new key: the earlier "slayerShown" was the map button's, under a setting that is gone. */
	String SLAYER_SHOWN = "slayerTaskShown";
	/** Monster and ground item spawns drawn on the map when zoomed in (pinned at the top of Filters). */
	String MONSTER_SPAWNS = "monsterSpawns";
	String ITEM_SPAWNS = "itemSpawns";
	String SHARE_MARKERS = "shareMarkers";
	String SEARCH_SHOPS = "searchShops";
	/** What the search does not look in, as the "Search in" list by its box left it: "MONSTERS;NPCS". */
	String SEARCH_SKIPPED = "searchSkipped";
	String INFO_ON_HOVER = "infoOnHover";
	/** An earlier version's "version last run", moved to the plugin's state file on this computer ({@link StateFile}). */
	String LAST_VERSION = "lastVersion";
	/** Before each hidden icon's own setting: "hidden.a1234@3222,3218" = true. */
	String HIDDEN_PREFIX = "hidden.";

	@ConfigSection(
		name = "Icons",
		description = "Which icons the map shows is chosen with Filters at the top left of the map. Point at or click an"
			+ " icon for its details; right-click it to hide just that one.",
		position = 18
	)
	String ICONS = "icons";

	@ConfigSection(
		name = "Zoom",
		description = "The zoom level things show from: 1 is the furthest out, " + MapViewport.LEVELS + " the closest."
			+ " \"Show zoom level\" puts the level you are at beside the coordinates.",
		position = 19
	)
	String ZOOM = "zoom";

	@ConfigSection(
		name = "Farming",
		description = "Farming patches, as RuneLite's Time Tracking plugin last saw them.",
		position = 20
	)
	String FARMING = "farming";

	@ConfigItem(keyName = "showZoom", name = "Show zoom level", description = "Show the zoom level you are at beside"
		+ " the coordinates at the bottom left of the map.", section = ZOOM, position = 0)
	default boolean showZoom()
	{
		return false;
	}

	@Range(min = 1, max = MapViewport.LEVELS)
	@ConfigItem(keyName = "zoomIcons", name = "Icons from", description = "Icons show from this zoom level in.",
		section = ZOOM, position = 1)
	default int zoomIcons()
	{
		return 8;
	}

	@Range(min = SpawnMarks.MIN_LEVEL, max = MapViewport.LEVELS)
	@ConfigItem(keyName = "zoomSpawns", name = "Monsters and items from", description = "Monsters and ground items"
		+ " show from this zoom level in: " + SpawnMarks.MIN_LEVEL + " at the furthest, there are thousands of them.",
		section = ZOOM, position = 2)
	default int zoomSpawns()
	{
		return 16;
	}

	@Range(min = 1, max = MapViewport.LEVELS)
	@ConfigItem(keyName = "zoomTowns", name = "Town names from", description = "Town names show from this zoom level"
		+ " in.", section = ZOOM, position = 3)
	default int zoomTowns()
	{
		return 6;
	}

	@Range(min = 1, max = MapViewport.LEVELS)
	@ConfigItem(keyName = "zoomPlaces", name = "Small place names from", description = "Smaller places' names, and"
		+ " transport and marker names, show from this zoom level in.", section = ZOOM, position = 4)
	default int zoomPlaces()
	{
		return 11;
	}

	@Range(min = 1, max = MapViewport.LEVELS)
	@ConfigItem(keyName = "zoomKingdoms", name = "Kingdom names until", description = "Kingdom names show while"
		+ " further out than this zoom level.", section = ZOOM, position = 5)
	default int zoomKingdoms()
	{
		return 8;
	}

	@Range(min = 1, max = MapViewport.LEVELS)
	@ConfigItem(keyName = "zoomLines", name = "Wilderness and multi-combat from", description = "The Wilderness"
		+ " teleport limits and multi-combat areas show from this zoom level in.", section = ZOOM, position = 6)
	default int zoomLines()
	{
		return 8;
	}

	@ConfigItem(
		keyName = "toggleKey",
		name = "Open or close the map",
		description = "The key that opens the map, and closes it again. Escape closes it too. Ctrl+M takes the place"
			+ " of the game's own world map hotkey; pick another key here to keep the game's.",
		position = -2
	)
	default Keybind toggleKey()
	{
		return new Keybind(KeyEvent.VK_M, InputEvent.CTRL_DOWN_MASK);
	}

	@ConfigItem(
		keyName = "targetKey",
		name = "Show clue or quest spot",
		description = "Opens the map on your clue scroll's spot or Quest Helper's next step: the nearest first, press"
			+ " again for the next. Also in the world map orb's right-click menu.",
		position = -1
	)
	default Keybind targetKey()
	{
		return Keybind.NOT_SET;
	}

	@ConfigItem(
		keyName = "orbMenu",
		name = "World map orb menu entry",
		description = "Add \"Open Advanced Map\" to the right-click menu of the world map orb by the minimap, right"
			+ " under the game's own world map. Only matters with \"World map orb opens Advanced Map\" off: with that"
			+ " on, the entry is the orb's left click.",
		position = -4
	)
	default boolean orbMenu()
	{
		return true;
	}

	@ConfigItem(
		keyName = "orbLeftClick",
		name = "World map orb opens Advanced Map",
		description = "Left-click the world map orb to open Advanced Map. The game's own world map stays in the orb's"
			+ " right-click menu. Turn this off to have the orb open the game's map again.",
		position = -3
	)
	default boolean orbLeftClick()
	{
		return true;
	}

	@ConfigItem(
		keyName = "popOut",
		name = "Open in its own window",
		description = "Open the map in a window of its own instead of over the game, to keep beside the game's own"
			+ " world map. The pop out button at the map's top right changes this too.",
		position = 2
	)
	default boolean popOut()
	{
		return false;
	}

	@ConfigItem(
		keyName = "openWhereLeft",
		name = "Open where you left it",
		description = "Once you have moved the map, it opens where you left it, until the round button at the bottom"
			+ " right takes it back to you. Off: the map always opens on you.",
		position = 3
	)
	default boolean openWhereLeft()
	{
		return true;
	}

	@ConfigItem(
		keyName = INFO_ON_HOVER,
		name = "Info on hover",
		description = "Show an icon's info box when the mouse rests on it, without a click; a click keeps it open. A"
			+ " dungeon's entrance shows the dungeon: a small map of it and the monsters inside. Off: click for info.",
		position = 4
	)
	default boolean infoOnHover()
	{
		return true;
	}

	@ConfigItem(
		keyName = "monsterOrder",
		name = "Dungeon monsters",
		description = "The order a dungeon's preview (point at its entrance) lists the monsters inside in.",
		position = 5
	)
	default MonsterOrder monsterOrder()
	{
		return MonsterOrder.HIGHEST_FIRST;
	}

	@ConfigItem(
		keyName = "playerArrow",
		name = "Arrow to you",
		description = "When you are off the part of the map in view, an arrow at its edge points to where you are, with"
			+ " how far; click it to go back to you.",
		position = 6
	)
	default boolean playerArrow()
	{
		return true;
	}

	@ConfigItem(
		keyName = "wildernessLines",
		name = "Wilderness teleport limits",
		description = "When zoomed in, show red dashed lines where the Wilderness passes level 20 and level 30, the levels"
			+ " most teleports (and a few more) stop working above.",
		position = 7
	)
	default boolean wildernessLines()
	{
		return true;
	}

	/**
	 * "Multi-combat areas" at the top of the Filters list: when zoomed in, the areas where combat is multi-way are tinted
	 * with a red edge. Off until ticked; turned on and off there while playing, so not among the settings.
	 */
	@ConfigItem(
		keyName = MULTI_COMBAT,
		name = "",
		description = "",
		hidden = true
	)
	default boolean multiCombat()
	{
		return false;
	}

	@ConfigItem(
		keyName = FARMING_STATUS,
		name = "Farming patch status",
		description = "Put a dot on farming patch icons: green ready, yellow growing, red diseased or dead, gray empty."
			+ " Read from what RuneLite's Time Tracking plugin saved; click a patch for what is growing and when it is"
			+ " ready.",
		section = FARMING,
		position = 0
	)
	default boolean farmingStatus()
	{
		return true;
	}

	@ConfigItem(
		keyName = "farmingRing",
		name = "Ready ring",
		description = "A ring on farming patches with something ready to harvest, at any zoom: fading in and out,"
			+ " solid, or switching between two colors. Needs Farming patch status.",
		section = FARMING,
		position = 1
	)
	default ReadyRing farmingRing()
	{
		return ReadyRing.OFF;
	}

	@ConfigItem(
		keyName = "farmingColor",
		name = "Ring color",
		description = "The color of the ring on a farming patch that is ready.",
		section = FARMING,
		position = 2
	)
	default Color farmingColor()
	{
		return new Color(0xFF4FD8);
	}

	@ConfigItem(
		keyName = "farmingColor2",
		name = "Second color",
		description = "The other color, when the ring switches between two.",
		section = FARMING,
		position = 3
	)
	default Color farmingColor2()
	{
		return Color.WHITE;
	}

	@ConfigItem(
		keyName = "farmingIcon",
		name = "Icon when ready at any zoom",
		description = "Keep a ready patch's farming icon on the map however far out you zoom: point at it or click"
			+ " it as you would zoomed in.",
		section = FARMING,
		position = 4
	)
	default boolean farmingIcon()
	{
		return true;
	}

	@ConfigItem(
		keyName = PLUGIN_MARKERS,
		name = "Other plugins' markers",
		description = "Show the markers other plugins put on the world map, such as a clue scroll's spot or Quest"
			+ " Helper's next step. RuneLite's own World Map plugin's icons are left out (Advanced Map has its own).",
		position = 9
	)
	default boolean pluginMarkers()
	{
		return true;
	}

	@ConfigItem(
		keyName = SEARCH_SHOPS,
		name = "Search finds shops by name",
		description = "List shops in the search bar's results by their names (\"Varrock Swordshop\"). Off, a shop is"
			+ " still found through what it sells, and by clicking its icon.",
		position = 10
	)
	default boolean searchShops()
	{
		return false;
	}

	@ConfigItem(
		keyName = SHARE_MARKERS,
		name = "Share markers between accounts",
		description = "Show the markers you make on every account you play on this computer. Off: each account shows only"
			+ " the markers made on it.",
		position = 11
	)
	default boolean shareMarkers()
	{
		return true;
	}

	@ConfigItem(
		keyName = "yourPlaces",
		name = "Your house and boats",
		description = "Mark the portal of your player-owned house and the docks where your boats are moored.",
		position = 12
	)
	default boolean yourPlaces()
	{
		return true;
	}

	// The icon groups' switches, which the map's own Filters list turns on and off. Hidden: RuneLite's settings panel
	// skips a hidden item before it reads its name, description, section or position, so these have none; what
	// each group holds is said in the comment above it (and shown by the Filters list, from IconGroup).
	// Banks: Banks, the Grand Exchange and its pricing experts.
	@ConfigItem(keyName = "showBanks", name = "", description = "", hidden = true)
	default boolean showBanks()
	{
		return true;
	}

	// Quests: Where each quest starts.
	@ConfigItem(keyName = "showQuests", name = "", description = "", hidden = true)
	default boolean showQuests()
	{
		return true;
	}

	// Agility: Agility shortcuts and courses.
	@ConfigItem(keyName = "showAgility", name = "", description = "", hidden = true)
	default boolean showAgility()
	{
		return true;
	}

	// Teleports: Where spells, jewelry, scrolls and other items teleport you.
	@ConfigItem(keyName = "showTeleports", name = "", description = "", hidden = true)
	default boolean showTeleports()
	{
		return true;
	}

	// Transportation: Boats, carts, gliders, spirit trees and other ways to travel, and house portals.
	@ConfigItem(keyName = "showTransportation", name = "", description = "", hidden = true)
	default boolean showTransportation()
	{
		return true;
	}

	// Dungeons: Dungeon entrances.
	@ConfigItem(keyName = "showDungeons", name = "", description = "", hidden = true)
	default boolean showDungeons()
	{
		return true;
	}

	// Altars: Prayer altars.
	@ConfigItem(keyName = "showAltars", name = "", description = "", hidden = true)
	default boolean showAltars()
	{
		return true;
	}

	// Shops: Shops, traders and pubs.
	@ConfigItem(keyName = "showShops", name = "", description = "", hidden = true)
	default boolean showShops()
	{
		return true;
	}

	// Skilling spots: Mining sites, fishing spots, rare trees, hunter areas and other places to train a gathering skill.
	@ConfigItem(keyName = "showResources", name = "", description = "", hidden = true)
	default boolean showResources()
	{
		return true;
	}

	// Farming patches: Farming patches.
	@ConfigItem(keyName = "showFarming", name = "", description = "", hidden = true)
	default boolean showFarming()
	{
		return true;
	}

	// Crafting and cooking: Anvils, furnaces, cooking ranges, spinning wheels, water sources and other places to make things.
	@ConfigItem(keyName = "showCrafting", name = "", description = "", hidden = true)
	default boolean showCrafting()
	{
		return true;
	}

	// Minigames and raids: Minigames, raids and combat training.
	@ConfigItem(keyName = "showMinigames", name = "", description = "", hidden = true)
	default boolean showMinigames()
	{
		return true;
	}

	// Slayer masters: Slayer masters and task masters.
	@ConfigItem(keyName = "showSlayer", name = "", description = "", hidden = true)
	default boolean showSlayer()
	{
		return true;
	}

	// Sailing: Docks, salvaging spots, shipwrights and other Sailing places.
	@ConfigItem(keyName = "showSailing", name = "", description = "", hidden = true)
	default boolean showSailing()
	{
		return true;
	}

	// Services: Hairdressers, estate agents, Death's Office and other services.
	@ConfigItem(keyName = "showServices", name = "", description = "", hidden = true)
	default boolean showServices()
	{
		return true;
	}

	// Tutors and guides: Tutors and guides for new players.
	@ConfigItem(keyName = "showTutors", name = "", description = "", hidden = true)
	default boolean showTutors()
	{
		return true;
	}

	// Other icons: Any other icon on the game's map.
	@ConfigItem(keyName = "showOtherIcons", name = "", description = "", hidden = true)
	default boolean showOtherIcons()
	{
		return true;
	}

	@ConfigItem(
		keyName = "hideCompletedQuests",
		name = "Hide completed quests",
		description = "Leave out the start icons of quests you have finished.",
		section = ICONS,
		position = 17
	)
	default boolean hideCompletedQuests()
	{
		return true;
	}

	@ConfigItem(
		keyName = "markLocked",
		name = "Mark what you can't use yet",
		description = "Show agility shortcuts above your Agility level, teleport spells you can't cast yet, and banks"
			+ " you haven't built or unlocked yet, grayed out with a red mark. Quests you haven't started get a"
			+ " blue ! when you have all they need, an orange ! when you can start but not finish them, the red mark when not.",
		section = ICONS,
		position = 18
	)
	default boolean markLocked()
	{
		return true;
	}

	@Range(min = MapSettings.MIN_ICON_SCALE, max = MapSettings.MAX_ICON_SCALE)
	@Units(Units.PERCENT)
	@ConfigItem(
		keyName = "iconSize",
		name = "Icon size",
		description = "How big the icons on the map are, as a share of the game's own size.",
		section = ICONS,
		position = 19
	)
	default int iconSize()
	{
		return 100;
	}

	@Range(min = MapSettings.MIN_ICON_SCALE, max = MapSettings.MAX_ICON_SCALE)
	@Units(Units.PERCENT)
	@ConfigItem(
		keyName = "monsterSize",
		name = "Monster size",
		description = "How big monsters are on the map, apart from the other icons.",
		section = ICONS,
		position = 20
	)
	default int monsterSize()
	{
		return 100;
	}

	@Range(min = MapSettings.MIN_ICON_SCALE, max = MapSettings.MAX_ICON_SCALE)
	@Units(Units.PERCENT)
	@ConfigItem(
		keyName = "itemSize",
		name = "Ground item size",
		description = "How big items lying on the ground are on the map, apart from the other icons.",
		section = ICONS,
		position = 21
	)
	default int itemSize()
	{
		return 100;
	}

	@ConfigItem(
		keyName = "transportNames",
		name = "Transport names",
		description = "When zoomed in, show each fairy ring's code beside it, and the place of each spirit tree, hot air"
			+ " balloon, quetzal, gnome glider, mushtree and Lovakengj minecart.",
		section = ICONS,
		position = 22
	)
	default boolean transportNames()
	{
		return true;
	}

	@ConfigItem(
		keyName = "playerMarker",
		name = "Your marker",
		description = "How the map marks where you are, and the picture on the button that takes the map back to you.",
		section = ICONS,
		position = 23
	)
	default PlayerMarker playerMarker()
	{
		return PlayerMarker.CROSSHAIR;
	}

	@ConfigItem(
		keyName = "playerColor",
		name = "Your marker color",
		description = "The color of your marker, of the button that takes the map back to you and of the arrow to you.",
		section = ICONS,
		position = 24
	)
	default Color playerColor()
	{
		return new Color(0x5AA9FF);
	}

	@Range(min = MapSettings.MIN_ICON_SCALE, max = MapSettings.MAX_ICON_SCALE)
	@Units(Units.PERCENT)
	@ConfigItem(
		keyName = "playerSize",
		name = "Your marker size",
		description = "How big your marker is on the map, apart from the other icons.",
		section = ICONS,
		position = 25
	)
	default int playerSize()
	{
		return 100;
	}

	@ConfigItem(
		keyName = "placeNames",
		name = "Place names",
		description = "Show the names of kingdoms when zoomed far out, then towns and places as you zoom in.",
		position = 13
	)
	default boolean placeNames()
	{
		return true;
	}

	@ConfigItem(
		keyName = "floorNumbers",
		name = "Floor numbers",
		description = "How the floors above the ground are numbered: \"Ground, 2, 3, 4\" counts the ground floor as the"
			+ " first; \"Ground, 1, 2, 3\" counts the floor above it as the first, as in the UK and on the wiki.",
		position = 14
	)
	default FloorNumbers floorNumbers()
	{
		return FloorNumbers.GROUND_IS_FIRST;
	}

	@ConfigItem(
		keyName = "routing",
		name = "Route with",
		description = "The plugin that right-click \"Route here\" asks for a route: Shortest Path. \"Route"
			+ " here\" shows only while that plugin is installed and on. With None the menu has no route entries.",
		// right under the two keys (owner, 2026-11-29)
		position = 0
	)
	default RoutingPlugin routing()
	{
		return RoutingPlugin.SHORTEST_PATH;
	}

	/**
	 * The version an earlier version of the plugin last ran as, in the profile; read once and moved to the state file
	 * on this computer, where RuneLite's switching between profiles cannot reach it. Empty afterwards.
	 */
	@ConfigItem(
		keyName = LAST_VERSION,
		name = "",
		description = "",
		hidden = true
	)
	default String lastVersion()
	{
		return "";
	}

	/** Where the pop-out window was last, and its size: "x,y,width,height" on the desktop, or empty. */
	@ConfigItem(
		keyName = WINDOW_BOUNDS,
		name = "",
		description = "",
		hidden = true
	)
	default String windowBounds()
	{
		return "";
	}

	/** Where the map's box over the game was last, and its size: "x,y,width,height" on the game view, or empty. */
	@ConfigItem(
		keyName = GAME_BOUNDS,
		name = "",
		description = "",
		hidden = true
	)
	default String gameBounds()
	{
		return "";
	}

	/** The map's box over the game fills the whole game view. */
	@ConfigItem(
		keyName = GAME_MAXIMIZED,
		name = "",
		description = "",
		hidden = true
	)
	default boolean gameMaximized()
	{
		return false;
	}

	/** An earlier version's hidden icons in one setting; moved to one setting each ({@link #HIDDEN_PREFIX}). */
	@ConfigItem(
		keyName = HIDDEN_ICONS,
		name = "",
		description = "",
		hidden = true
	)
	default String hiddenIcons()
	{
		return "";
	}

	/** An earlier test version's markers, one a line; moved to their own files ({@link MarkerStore}) on start-up. */
	@ConfigItem(
		keyName = MARKERS,
		name = "",
		description = "",
		hidden = true
	)
	default String markers()
	{
		return "";
	}

	@ConfigItem(
		keyName = SEARCH_SKIPPED,
		name = "",
		description = "",
		hidden = true
	)
	default String searchSkipped()
	{
		return "";
	}

	@ConfigItem(
		keyName = HIDDEN_TYPES,
		name = "",
		description = "",
		hidden = true
	)
	default String hiddenTypes()
	{
		return "";
	}

	@ConfigItem(
		keyName = SHOW_HIDDEN,
		name = "",
		description = "",
		hidden = true
	)
	default boolean showHidden()
	{
		return false;
	}

	/**
	 * "Your Slayer task" at the top of the Filters list: every spawn of the task RuneLite's Slayer plugin keeps marked,
	 * with what is left of it. Off until ticked.
	 */
	@ConfigItem(
		keyName = SLAYER_SHOWN,
		name = "",
		description = "",
		hidden = true
	)
	default boolean slayerShown()
	{
		return false;
	}

	@ConfigItem(keyName = MONSTER_SPAWNS, name = "", description = "", hidden = true)
	default boolean monsterSpawns()
	{
		return true;
	}

	@ConfigItem(keyName = ITEM_SPAWNS, name = "", description = "", hidden = true)
	default boolean itemSpawns()
	{
		return true;
	}

	@ConfigItem(
		keyName = ICONS_OFF,
		name = "",
		description = "",
		hidden = true
	)
	default boolean iconsOff()
	{
		return false;
	}
}

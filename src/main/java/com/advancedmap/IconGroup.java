/*
 * SPDX-License-Identifier: BSD-2-Clause
 * Copyright (c) 2026, Brettgod1355 <github.com/Brettgod1355>
 * See LICENSE for redistribution conditions and disclaimer.
 */
package com.advancedmap;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;

/**
 * The groups of icon a player can turn on and off from the Filters list on the map, each a (hidden) setting. The game
 * sorts its map icons into categories (the names on its world map's Key, enum 1713 in the game cache); each category
 * belongs to one group here, and a category the game adds later falls under {@link #OTHER}. Teleports are Advanced
 * Map's own. Within a group, single categories can be turned off too ({@link MapSettings#getHiddenTypes()}).
 */
enum IconGroup
{
	BANKS("showBanks", "Banks", AdvancedMapConfig::showBanks),
	QUESTS("showQuests", "Quests", AdvancedMapConfig::showQuests),
	AGILITY("showAgility", "Agility", AdvancedMapConfig::showAgility),
	TELEPORTS("showTeleports", "Teleports", AdvancedMapConfig::showTeleports),
	TRANSPORTATION("showTransportation", "Transportation", AdvancedMapConfig::showTransportation),
	DUNGEONS("showDungeons", "Dungeons", AdvancedMapConfig::showDungeons),
	ALTARS("showAltars", "Altars", AdvancedMapConfig::showAltars),
	SHOPS("showShops", "Shops", AdvancedMapConfig::showShops),
	RESOURCES("showResources", "Skilling spots", AdvancedMapConfig::showResources),
	FARMING("showFarming", "Farming patches", AdvancedMapConfig::showFarming),
	CRAFTING("showCrafting", "Crafting and cooking", AdvancedMapConfig::showCrafting),
	MINIGAMES("showMinigames", "Minigames and raids", AdvancedMapConfig::showMinigames),
	SLAYER("showSlayer", "Slayer masters", AdvancedMapConfig::showSlayer),
	SAILING("showSailing", "Sailing", AdvancedMapConfig::showSailing),
	SERVICES("showServices", "Services", AdvancedMapConfig::showServices),
	TUTORS("showTutors", "Tutors and guides", AdvancedMapConfig::showTutors),
	OTHER("showOtherIcons", "Other icons", AdvancedMapConfig::showOtherIcons);

	/** The game's category for the arrows that jump to another map; left out, as the map has no such jumps. */
	static final int MAP_LINK = 1063;
	/** The game's Transportation icon, also given to boarding spots the game's map leaves without one. */
	static final int TRANSPORT = 1104;
	static final int BANK = 1055;
	/** The Slayer masters' icon, on the map's Slayer button too. */
	static final int SLAYER_MASTER = 1099;
	static final int QUEST = 1056;
	static final int DUNGEON = 1062;
	/** The game's "Minigame" icon, for a minigame its map leaves out (Tempoross); 1061 is its "Combat training". */
	static final int MINIGAME = 1087;
	/** The bank tutor's icon, which the game puts on a bank with a tutor instead of (or beside) a bank icon. */
	static final int BANK_TUTOR = 1251;
	static final int AGILITY_SHORTCUT = 1117;
	static final int AGILITY_SHORTCUT_ONE_WAY = 2505;

	private static final Map<Integer, IconGroup> BY_CATEGORY = new HashMap<>();

	static
	{
		// each group's categories, from icon-groups.tsv: the group's name, then the numbers. In a data file, so a
		// category the game adds costs no tokens. A name there that is no group here stops the class loading, as
		// a mistyped constant stopped the build; a test holds every group's count
		for (String[] row : DataFiles.rows("icon-groups.tsv"))
		{
			for (int i = 1; i < row.length; i++)
			{
				BY_CATEGORY.put(Integer.parseInt(row[i].trim()), valueOf(row[0]));
			}
		}
	}

	/** The setting that turns the group on and off; the Filters list on the map shows it as the group's row. */
	final String key;
	final String label;
	private final Predicate<AdvancedMapConfig> shown;

	IconGroup(String key, String label, Predicate<AdvancedMapConfig> shown)
	{
		this.key = key;
		this.label = label;
		this.shown = shown;
	}

	/** The group of one of the game's icon categories. */
	static IconGroup of(int category)
	{
		return BY_CATEGORY.getOrDefault(category, OTHER);
	}

	/**
	 * True if an icon of this category may stand for a way into a dungeon (or out of one) a few tiles away. Places used
	 * where they stand do not: a mining site by a trapdoor keeps its own details, and the trapdoor gets a link icon.
	 */
	static boolean mayBeEntrance(MapSpot spot)
	{
		// a teleport's mark is where it lands, never a way in: the Skull Sceptre's, by the Stronghold of Security's
		// hole, showed the Stronghold's preview instead of its own box (owner, 2026-11-07)
		return spot.getTeleport() == null && mayBeEntrance(spot.getCategory());
	}

	static boolean mayBeEntrance(int category)
	{
		switch (of(category))
		{
			case BANKS:
			case QUESTS:
			case SHOPS:
			case ALTARS:
			case RESOURCES:
			case FARMING:
			case CRAFTING:
			case SLAYER:
			case SERVICES:
			case TUTORS:
				return false;
			default:
				return true;
		}
	}

	boolean isShown(AdvancedMapConfig config)
	{
		return shown.test(config);
	}
}

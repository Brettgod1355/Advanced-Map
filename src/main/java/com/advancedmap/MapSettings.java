/*
 * SPDX-License-Identifier: BSD-2-Clause
 * Copyright (c) 2026, Brettgod1355 <github.com/Brettgod1355>
 * See LICENSE for redistribution conditions and disclaimer.
 */
package com.advancedmap;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Value;

/**
 * An unchanging copy of the settings the drawing reads, made again whenever one changes, so a frame reads one
 * consistent set without asking the config for each icon.
 */
@Value
@AllArgsConstructor(access = AccessLevel.PACKAGE)
class MapSettings
{
	/** Between hidden icons' keys in the saved setting. */
	static final String SEPARATOR = ";";

	Set<IconGroup> groups;
	Set<String> hidden;
	/** Kinds of icon turned off on their own in the Filters list ({@link #typeKey}). */
	Set<String> hiddenTypes;
	boolean hideCompletedQuests;
	boolean markLocked;
	boolean iconsOff;
	boolean showHidden;
	boolean placeNames;
	boolean wildernessLines;
	RoutingPlugin routing;
	FloorNumbers floorNumbers;
	/** How big icons are drawn, in percent of the game's own size. */
	int iconScale;
	/** Fairy ring codes and the places of spirit trees, balloons and other stops beside their icons. */
	boolean transportNames;
	/** The Slayer task's spawns are shown ("Your Slayer task" ticked at the top of the Filters list). */
	boolean slayerShown;
	/** Monsters' and ground items' spawns are drawn when zoomed in (the two rows at the top of Filters). */
	boolean monsterSpawns;
	boolean itemSpawns;
	/** How big monsters and ground items are drawn, in percent, apart from {@link #iconScale}. */
	int monsterScale;
	int itemScale;
	/** Your marker on the map and on the locate button: its look, color and size in percent. */
	PlayerMarker playerMarker;
	java.awt.Color playerColor;
	int playerScale;
	/** The zoom level shows beside the coordinates. */
	boolean showZoom;
	/** The ring on a farming patch that is ready: how it shows, its color, the color it switches with. */
	ReadyRing readyRing;
	java.awt.Color readyColor;
	java.awt.Color readyColor2;
	/** A ready patch's own icon is kept in view where icons are zoomed out of view. */
	boolean readyIcon;

	static final int MIN_ICON_SCALE = 50;
	static final int MAX_ICON_SCALE = 300;

	/**
	 * The settings, with routing only when the chosen routing plugin is installed and running, and the hidden
	 * icons' keys read from their own settings.
	 */
	static MapSettings of(AdvancedMapConfig config, boolean routingRunning, Set<String> hidden)
	{
		Set<IconGroup> groups = EnumSet.noneOf(IconGroup.class);
		for (IconGroup group : IconGroup.values())
		{
			if (group.isShown(config))
			{
				groups.add(group);
			}
		}
		return new MapSettings(Collections.unmodifiableSet(groups), Collections.unmodifiableSet(hidden),
			parseHidden(config.hiddenTypes()),
			config.hideCompletedQuests(), config.markLocked(), config.iconsOff(), config.showHidden(),
			config.placeNames(), config.wildernessLines(), routingRunning ? config.routing() : RoutingPlugin.NONE, config.floorNumbers(),
			scale(config.iconSize()), config.transportNames(),
			config.slayerShown(), config.monsterSpawns(), config.itemSpawns(), scale(config.monsterSize()),
			scale(config.itemSize()), config.playerMarker(), config.playerColor(), scale(config.playerSize()), config.showZoom(),
			config.farmingRing(), config.farmingColor(), config.farmingColor2(), config.farmingIcon());
	}

	private static int scale(int percent)
	{
		return Math.max(MIN_ICON_SCALE, Math.min(MAX_ICON_SCALE, percent));
	}

	boolean shows(IconGroup group)
	{
		return groups.contains(group);
	}

	/** True when a spot's group is on and its own kind is not turned off. */
	boolean shows(MapSpot spot)
	{
		return groups.contains(spot.getGroup()) && !hiddenTypes.contains(spot.getTypeKey());
	}

	/** The group a kind of icon ({@link #typeKey}) belongs to. */
	static IconGroup groupOf(String typeKey)
	{
		if (typeKey.startsWith("t"))
		{
			// a runecrafting altar is no teleport: it is listed with the altars
			return typeKey.equals("tALTAR") ? IconGroup.ALTARS : IconGroup.TELEPORTS;
		}
		try
		{
			return IconGroup.of(Integer.parseInt(typeKey.substring(1)));
		}
		catch (NumberFormatException e)
		{
			return IconGroup.OTHER;
		}
	}

	static String typeKey(int category)
	{
		return "c" + category;
	}

	static String typeKey(Teleport.Type type)
	{
		return "t" + type.name();
	}

	boolean isHidden(MapSpot spot)
	{
		return hidden.contains(spot.getKey());
	}

	static Set<String> parseHidden(String saved)
	{
		if (saved == null || saved.isEmpty())
		{
			return Collections.emptySet();
		}
		Set<String> keys = Arrays.stream(saved.split(SEPARATOR))
			.filter(key -> !key.isEmpty())
			.collect(Collectors.toCollection(LinkedHashSet::new));
		return Collections.unmodifiableSet(keys);
	}
}

/*
 * SPDX-License-Identifier: BSD-2-Clause
 * Copyright (c) 2026, Brettgod1355 <github.com/Brettgod1355>
 * See LICENSE for redistribution conditions and disclaimer.
 */
package com.advancedmap;

import com.advancedmap.cache.EntityOpsDefinition;
import com.advancedmap.cache.Location;
import com.advancedmap.cache.LocationsDefinition;
import com.advancedmap.cache.MapSource;
import com.advancedmap.cache.MapSprite;
import com.advancedmap.cache.ObjectDefinition;
import com.advancedmap.cache.OverlayDefinition;
import com.advancedmap.cache.Position;
import com.advancedmap.cache.Region;
import com.advancedmap.cache.UnderlayDefinition;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;
import net.runelite.api.Quest;
import net.runelite.api.Skill;
import net.runelite.api.coords.WorldPoint;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class FoundIconsTest
{
	/** The game's map area with the bank icon, as in the game's data. */
	private static final int BANK_AREA = 5;
	private static final int DUNGEON_AREA = 13;
	/** The game's two kinds a minigame's icon could be taken for: 1087 "Minigame", a star; 1061 "Combat training". */
	private static final int MINIGAME_AREA = 40;
	private static final int COMBAT_TRAINING_AREA = 11;
	private static final int BOOTH = 100;
	private static final int CHEST_SPACE = 400;
	private static final int BUILT_CHEST = 401;
	private static final int EVENT_CHEST = 500;
	private static final int BUSH = 501;
	/** Charred Island's bank chest space, as the game's data has it: varbit 18353, unbuilt at 0, built at 1. */
	private static final int CHARRED_ISLAND = 58627;
	private static final int CHARRED_ISLAND_VARBIT = 18353;
	private static final int CULINAROMANCER = 12308;

	private static final Map<Integer, ObjectDefinition> OBJECTS = new HashMap<>();

	static
	{
		object(BOOTH, "Bank booth", "Bank", "Collect");
		object(CHEST_SPACE, "Bank chest space", "Build", "Inspect");
		object(BUILT_CHEST, "Bank chest", "Bank", "Collect");
		object(BUSH, "Bush");
		object(EVENT_CHEST, "Bank chest", "Use", "Collect");
		switching(CHARRED_ISLAND, CHARRED_ISLAND_VARBIT, CHEST_SPACE, BUILT_CHEST, -1);
		switching(CULINAROMANCER, 1850, -1, -1, -1, BUILT_CHEST, BUILT_CHEST, BUILT_CHEST, -1);
		switching(600, 3984, BUSH, EVENT_CHEST, -1);
	}

	private static void object(int id, String name, String... ops)
	{
		ObjectDefinition object = new ObjectDefinition();
		object.setId(id);
		object.setName(name);
		EntityOpsDefinition definition = new EntityOpsDefinition();
		for (int i = 0; i < ops.length; i++)
		{
			definition.setOp(i, ops[i]);
		}
		object.setOps(definition);
		OBJECTS.put(id, object);
	}

	private static void switching(int id, int varbit, int... states)
	{
		object(id, "null");
		OBJECTS.get(id).setVarbitID(varbit);
		OBJECTS.get(id).setConfigChangeDest(states);
	}

	private static final MapSource SOURCE = new MapSource()
	{
		@Override
		public Region region(int regionX, int regionY)
		{
			return null;
		}

		@Override
		public UnderlayDefinition underlay(int id)
		{
			return null;
		}

		@Override
		public OverlayDefinition overlay(int id)
		{
			return null;
		}

		@Override
		public ObjectDefinition object(int id)
		{
			return OBJECTS.getOrDefault(id, new ObjectDefinition());
		}

		@Override
		public int textureColor(int textureId)
		{
			return 0;
		}

		@Override
		public MapSprite mapScene(int index)
		{
			return null;
		}

		@Override
		public MapSprite areaIcon(int areaId)
		{
			return null;
		}

		@Override
		public int categoryArea(int category)
		{
			return category == IconGroup.BANK ? BANK_AREA : category == IconGroup.DUNGEON ? DUNGEON_AREA
				: category == 1087 ? MINIGAME_AREA : category == 1061 ? COMBAT_TRAINING_AREA : -1;
		}
	};

	/** A region near Lumbridge with objects at local tiles: {id, x, y} each. */
	private static Region region(int[]... objects)
	{
		Region region = new Region(50 << 8 | 50);
		LocationsDefinition locations = new LocationsDefinition();
		List<Location> list = new ArrayList<>();
		for (int[] object : objects)
		{
			list.add(new Location(object[0], 10, 0, new Position(object[1], object[2], 0)));
		}
		locations.setLocations(list);
		region.loadLocations(locations);
		return region;
	}

	private static MapSpot bankIcon(int localX, int localY)
	{
		return MapSpot.icon(3200 + localX, 3200 + localY, 0, BANK_AREA, IconGroup.BANK);
	}

	@Test
	public void boothsWithNoBankIconOfTheGamesNearGetOneIcon()
	{
		List<MapSpot> found = FoundIcons.find(region(new int[]{BOOTH, 10, 10}, new int[]{BOOTH, 10, 13}), SOURCE,
			Collections.emptyList());
		assertEquals(1, found.size());
		assertEquals("Bank booth", found.get(0).getDetail());
		assertEquals(IconGroup.BANKS, found.get(0).getGroup());
		assertEquals(4, found.get(0).getCluster().height);
	}

	@Test
	public void boothsNearABankIconOfTheGamesGetNone()
	{
		MapSpot icon = bankIcon(20, 10);
		List<MapSpot> found = FoundIcons.find(region(new int[]{BOOTH, 10, 10}, new int[]{BOOTH, 13, 10}), SOURCE,
			Collections.singletonList(icon));
		assertEquals(Collections.singletonList(icon), found);
	}

	@Test
	public void aBankWithOnlyTheBankTutorsIconGetsNoOtherIcon()
	{
		// The Node: a bank chest and booth, and the game's bank tutor icon two tiles south (area 576)
		MapSpot tutor = MapSpot.icon(3225, 3223, 0, 576, IconGroup.BANK_TUTOR);
		List<MapSpot> found = FoundIcons.find(region(new int[]{BOOTH, 25, 25}, new int[]{BOOTH, 25, 26}), SOURCE,
			Collections.singletonList(tutor));
		assertEquals(Collections.singletonList(tutor), found);
	}

	@Test
	public void aBuildableChestMarksTheGamesIconOnIt()
	{
		MapSpot icon = bankIcon(31, 31);
		List<MapSpot> found = FoundIcons.find(region(new int[]{CHARRED_ISLAND, 30, 30}), SOURCE,
			Collections.singletonList(icon));
		assertEquals(1, found.size());
		assertEquals(icon.getKey(), found.get(0).getKey());
		assertEquals("Bank chest, Charred Island", found.get(0).getUnlockable().label);
		assertEquals(CHARRED_ISLAND_VARBIT, found.get(0).getUnlock().getVariable());
	}

	@Test
	public void theCulinaromancersChestGetsAnIconOfItsOwn()
	{
		List<MapSpot> found = FoundIcons.find(region(new int[]{CULINAROMANCER, 19, 23}), SOURCE,
			Collections.emptyList());
		assertEquals(1, found.size());
		assertEquals(BANK_AREA, found.get(0).getAreaId());
		assertEquals("Culinaromancer's Chest", found.get(0).getUnlockable().label);
		Unlock unlock = found.get(0).getUnlock();
		assertFalse(unlock.isOpen(0));
		assertTrue(unlock.isOpen(3));
		assertTrue(unlock.isOpen(5));
		assertFalse(unlock.isOpen(6));
		assertFalse(unlock.isOpen(-1));
	}

	@Test
	public void aMinigameTheGamesMapLeavesOutGetsTheGamesMinigameIcon()
	{
		new MapSearch().load();
		// Tempoross's boat, in a region with no icon of the game's
		List<MapSpot> found = FoundIcons.find(new Region((3137 >> 6) << 8 | 2840 >> 6), SOURCE, Collections.emptyList());
		assertEquals(1, found.size());
		assertEquals("Tempoross", found.get(0).getDetail());
		assertEquals("the star, not the training dummy", MINIGAME_AREA, found.get(0).getAreaId());
		assertEquals("of the kind the game calls Minigame, for Filters and the search", 1087,
			found.get(0).getCategory());
		assertEquals(IconGroup.MINIGAMES, found.get(0).getGroup());
	}

	@Test
	public void anUnbuiltChestIsGrayAndSaysWhatItNeeds()
	{
		MapSpot chest = FoundIcons.find(region(new int[]{CHARRED_ISLAND, 30, 30}), SOURCE,
			Collections.singletonList(bankIcon(30, 30))).get(0);
		MapSettings settings = new MapSettings(EnumSet.allOf(IconGroup.class), Collections.emptySet(),
			Collections.emptySet(), false, true, false, false, true, true, RoutingPlugin.SHORTEST_PATH,
			FloorNumbers.GROUND_IS_FIRST, 100, true, true, true, true, 100, 100, PlayerMarker.CROSSHAIR, java.awt.Color.BLUE, 100, false, ReadyRing.PULSE, java.awt.Color.MAGENTA, java.awt.Color.WHITE, true);
		Progress unbuilt = progress(true, 0);
		Progress built = progress(true, 1);
		assertEquals(MapIcons.Look.LOCKED, MapIcons.look(chest, settings, unbuilt));
		assertEquals(MapIcons.Look.NORMAL, MapIcons.look(chest, settings, built));
		assertEquals(MapIcons.Look.NORMAL, MapIcons.look(chest, settings, Progress.NONE));
		assertEquals("Bank chest, Charred Island", MapIcons.name(chest, unbuilt));

		List<String> lines = MapIcons.info(chest, unbuilt, false, FloorNumbers.GROUND_IS_FIRST).stream()
			.map(MapIcons.Line::getText).collect(Collectors.toList());
		assertTrue(lines.contains("You have not built it yet"));
		assertTrue(lines.contains("Needs 70 Construction (you have 50)"));
		assertTrue(lines.contains("Needs 60 Sailing (you have 50)"));
		assertTrue(lines.contains("  4 ironwood planks"));
		assertTrue(MapIcons.info(chest, built, false, FloorNumbers.GROUND_IS_FIRST).stream()
			.anyMatch(line -> line.getText().equals("You have built it") && line.getColor() == MapIcons.GOOD));
	}

	@Test
	public void aChestNotReadYetSaysNeitherBuiltNorNot()
	{
		// logged in, the chest's variable not read yet: its region's icons were found a moment ago
		MapSpot chest = FoundIcons.find(region(new int[]{CHARRED_ISLAND, 30, 30}), SOURCE,
			Collections.singletonList(bankIcon(30, 30))).get(0);
		Progress unread = new Progress(true, new int[Skill.values().length], new EnumMap<>(Quest.class),
			Collections.emptyMap(), Collections.emptyMap(), Collections.emptyMap());
		assertEquals(MapIcons.Look.NORMAL, MapIcons.look(chest, MapPainterTest.settings(RoutingPlugin.NONE), unread));
		List<String> texts = MapIcons.info(chest, unread, false, FloorNumbers.GROUND_IS_FIRST).stream()
			.map(MapIcons.Line::getText).collect(Collectors.toList());
		assertFalse("not known yet, so not said", texts.contains("You have not built it yet"));
		assertFalse(texts.contains("You have built it"));
		assertFalse(texts.contains("Log in to see whether you have built it"));
		assertTrue("what it needs is said as before", texts.contains("Needs 70 Construction (you have 0)"));
		assertTrue(texts.contains("  4 ironwood planks"));
	}

	@Test
	public void anEventChestShowsOnlyWhileItIsABank()
	{
		List<MapSpot> found = FoundIcons.find(region(new int[]{600, 20, 17}), SOURCE, Collections.emptyList());
		assertEquals(1, found.size());
		MapSpot chest = found.get(0);
		assertNull(chest.getUnlockable());
		MapSettings settings = new MapSettings(EnumSet.allOf(IconGroup.class), Collections.emptySet(),
			Collections.emptySet(), false, true, false, false, true, true, RoutingPlugin.SHORTEST_PATH,
			FloorNumbers.GROUND_IS_FIRST, 100, true, true, true, true, 100, 100, PlayerMarker.CROSSHAIR, java.awt.Color.BLUE, 100, false, ReadyRing.PULSE, java.awt.Color.MAGENTA, java.awt.Color.WHITE, true);
		Map<Integer, Integer> on = Collections.singletonMap(3984, 1);
		assertNull(MapIcons.look(chest, settings, Progress.NONE));
		assertEquals(MapIcons.Look.NORMAL, MapIcons.look(chest, settings, new Progress(true,
			new int[Skill.values().length], new EnumMap<>(Quest.class), Collections.emptyMap(), Collections.emptyMap(),
			on)));
	}

	@Test
	public void theSearchListsAnEventChestOnlyWhileItIsABank()
	{
		// the game's bank icon, an unbuilt chest space under another, and the event's chest: "Bank" in the search must
		// not lead to a tile where the map draws nothing
		List<MapSpot> found = FoundIcons.find(region(new int[]{600, 20, 17}, new int[]{CHARRED_ISLAND, 50, 50}), SOURCE,
			Arrays.asList(bankIcon(40, 40), bankIcon(50, 50)));
		WorldPoint chest = new WorldPoint(3220, 3217, 0);
		WorldPoint gameBank = new WorldPoint(3240, 3240, 0);
		WorldPoint unbuilt = new WorldPoint(3250, 3250, 0);
		// through the plugin's own list of search entries, which is made again when the player's progress changes
		AdvancedMapPlugin plugin = new AdvancedMapPlugin();
		plugin.icons = new MapIcons();
		plugin.icons.addRegion(50 << 8 | 50, found);
		plugin.progress = searching(true, 0);
		assertEquals("no bank now: only the game's bank and the unbuilt chest, which is drawn gray",
			Arrays.asList(gameBank, unbuilt), banks(plugin));
		plugin.progress = searching(false, 0);
		assertEquals("logged out it is not drawn, so not listed either", Arrays.asList(gameBank, unbuilt), banks(plugin));
		plugin.progress = searching(true, 1);
		assertTrue("a bank now", banks(plugin).contains(chest));
	}

	/** The places of the search's "Bank" entry. */
	private static List<WorldPoint> banks(AdvancedMapPlugin plugin)
	{
		return plugin.extraEntries().stream().filter(entry -> entry.getName().equals("Bank")).findFirst().get()
			.getPoints();
	}

	/** A player's progress with the game's name for the bank icon; the event's chest is a bank at 1. */
	private static Progress searching(boolean loggedIn, int eventChest)
	{
		Map<Integer, Integer> vars = new HashMap<>();
		if (loggedIn)
		{
			vars.put(CHARRED_ISLAND_VARBIT, 0);
			vars.put(3984, eventChest);
		}
		return new Progress(loggedIn, new int[Skill.values().length], new EnumMap<>(Quest.class), Collections.emptyMap(),
			Collections.singletonMap(IconGroup.BANK, "Bank"), vars);
	}

	/** The game's map area with the farming patch icon, and the one with the transport icon. */
	private static final int PATCH_AREA = 55;
	private static final int TRANSPORT_AREA = 58;

	/** Game data with one object in all: a farming patch, with the game's icon for one, on a tile. */
	private static MapSource patchAt(int x, int y)
	{
		ObjectDefinition patch = new ObjectDefinition();
		patch.setMapAreaId(PATCH_AREA);
		return new MapSource()
		{
			@Override
			public Region region(int regionX, int regionY)
			{
				if (regionX != x >> 6 || regionY != y >> 6)
				{
					return null;
				}
				Region region = new Region(regionX << 8 | regionY);
				LocationsDefinition locations = new LocationsDefinition();
				locations.setLocations(Collections.singletonList(new Location(1, 10, 0, new Position(x & 63, y & 63, 0))));
				region.loadLocations(locations);
				return region;
			}

			@Override
			public UnderlayDefinition underlay(int id)
			{
				return null;
			}

			@Override
			public OverlayDefinition overlay(int id)
			{
				return null;
			}

			@Override
			public ObjectDefinition object(int id)
			{
				return patch;
			}

			@Override
			public int textureColor(int textureId)
			{
				return 0;
			}

			@Override
			public MapSprite mapScene(int index)
			{
				return null;
			}

			@Override
			public MapSprite areaIcon(int areaId)
			{
				return null;
			}

			@Override
			public int areaCategory(int areaId)
			{
				return areaId == PATCH_AREA ? 1101 : -1;
			}

			@Override
			public int categoryArea(int category)
			{
				return category == IconGroup.TRANSPORT ? TRANSPORT_AREA : -1;
			}
		};
	}

	/** The tiles of the transport icons a scan puts in the region of such a patch. */
	private static List<WorldPoint> transportIconsBeside(int patchX, int patchY)
	{
		MapIcons icons = new MapIcons();
		ExecutorService unused = Executors.newSingleThreadExecutor();
		try
		{
			new RegionImages(patchAt(patchX, patchY), unused, icons).scanIcons(patchX >> 6 << 8 | patchY >> 6);
		}
		finally
		{
			unused.shutdownNow();
		}
		return icons.allSpots(Progress.NONE).stream()
			.filter(spot -> spot.getAreaId() == TRANSPORT_AREA && spot.getCategory() == IconGroup.TRANSPORT)
			.map(spot -> new WorldPoint(spot.getX(), spot.getY(), spot.getPlane())).collect(Collectors.toList());
	}

	@Test
	public void aFarmingPatchStandsForATransportsIconOnlyWhereItMayBeASpiritTree()
	{
		Transports.load();
		// Entrana's hot air balloon boards at 2806, 3356, and the game's map has no transport icon near: only the hops
		// patch's, 22 tiles south. Too far off to be a spirit tree, it stood for the balloon's icon and none was added
		assertTrue(transportIconsBeside(2813, 3334).contains(new WorldPoint(2806, 3356, 0)));
		// the Farming Guild's spirit tree, boarded at 1253, 3750, is the patch with its icon at 1255, 3753: no second
		assertFalse(transportIconsBeside(1255, 3753).contains(new WorldPoint(1253, 3750, 0)));
		// the Guild's minecart is 37 tiles from that patch, and gets its icon as before
		assertTrue(transportIconsBeside(1255, 3753).contains(new WorldPoint(1218, 3738, 0)));
	}

	@Test
	public void onlyAnIconThatMayBeTheTransportMarksItsBoardingSpot()
	{
		// a farming patch within the reach of a planted spirit tree, and no further
		assertTrue(RegionImages.marksTransport(1101, 2, 3));
		assertTrue(RegionImages.marksTransport(1101, -Transports.NAME_REACH, Transports.NAME_REACH));
		assertFalse(RegionImages.marksTransport(1101, Transports.NAME_REACH + 1, 0));
		assertFalse(RegionImages.marksTransport(1101, 2813 - 2806, 3334 - 3356));
		// the game's transport icon and a dock within 24 tiles
		assertTrue(RegionImages.marksTransport(IconGroup.TRANSPORT, -24, 12));
		assertFalse(RegionImages.marksTransport(IconGroup.TRANSPORT, 25, 0));
		assertFalse(RegionImages.marksTransport(IconGroup.TRANSPORT, 0, -25));
		assertTrue(RegionImages.marksTransport(2393, 20, -9));
		// a house portal, of the same group as a transport, never; nor another kind of icon on the spot itself
		assertFalse(RegionImages.marksTransport(1105, 3, 0));
		assertFalse(RegionImages.marksTransport(IconGroup.DUNGEON, 0, 0));
	}

	private static Progress progress(boolean loggedIn, int charredIsland)
	{
		int[] levels = new int[Skill.values().length];
		levels[Skill.CONSTRUCTION.ordinal()] = 50;
		levels[Skill.SAILING.ordinal()] = 50;
		return new Progress(loggedIn, levels, new EnumMap<>(Quest.class), Collections.emptyMap(),
			Collections.emptyMap(), Collections.singletonMap(CHARRED_ISLAND_VARBIT, charredIsland));
	}
}

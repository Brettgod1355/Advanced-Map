/*
 * SPDX-License-Identifier: BSD-2-Clause
 * Copyright (c) 2026, Brettgod1355 <github.com/Brettgod1355>
 * See LICENSE for redistribution conditions and disclaimer.
 */
package com.advancedmap;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import net.runelite.api.coords.WorldPoint;
import org.junit.BeforeClass;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class TransportsTest
{
	@BeforeClass
	public static void load()
	{
		Transports.load();
	}

	private static List<String> labels(List<Transports.Destination> destinations)
	{
		return destinations.stream().map(Transports.Destination::label).collect(Collectors.toList());
	}

	@Test
	public void theGrandExchangeSpiritTreeReachesTheOtherTreesButNotItself()
	{
		// the spirit tree by the Grand Exchange stands near 3185, 3508
		List<Transports.Destination> to = Transports.from(3185, 3508, 0);
		assertTrue("a network: many trees", to.size() >= 8);
		assertTrue(labels(to).stream().anyMatch(l -> l.contains("Tree Gnome Village")));
		assertFalse(to.stream().anyMatch(d -> Math.abs(d.getPoint().getX() - 3185) <= Transports.REACH
			&& Math.abs(d.getPoint().getY() - 3508) <= Transports.REACH));
	}

	@Test
	public void aFairyRingReachesTheOthersWithTheirCodes()
	{
		// the fairy ring south of Draynor Manor's swamp, code A I Q, at 2996, 3114
		List<Transports.Destination> to = Transports.from(2996, 3114, 0);
		assertTrue(to.size() > 40);
		assertTrue(labels(to).contains("ZANARIS"));
		assertTrue(labels(to).contains("DKR"));
		assertFalse(labels(to).contains("AIQ"));
	}

	@Test
	public void aCharterShipListsItsPorts()
	{
		// Aldarin's charter crew, 1455, 2968: Brimhaven, Catherby and more
		List<String> to = labels(Transports.from(1455, 2968, 0));
		assertTrue(to.contains("Brimhaven"));
		assertTrue(to.contains("Catherby"));
	}

	@Test
	public void aFarmingPatchShowsOnlySpiritTrees()
	{
		for (Transports.Destination d : Transports.from(3185, 3508, 0, Transports.SPIRIT_TREE))
		{
			assertEquals(Transports.SPIRIT_TREE, d.getKind());
		}
		assertTrue(Transports.from(3222, 3218, 0).isEmpty());
	}

	@Test
	public void aPatchOrHousePortalNearATransportIsNotThatTransport()
	{
		// the Gnome Stronghold's fruit tree patch, 11 tiles from its spirit tree, and two Farming Guild patches, 10 and
		// 12 tiles from the guild's
		assertTrue(Transports.from(MapSpot.icon(2473, 3445, 0, 0, 1101)).isEmpty());
		assertTrue(Transports.from(MapSpot.icon(1243, 3755, 0, 0, 1101)).isEmpty());
		assertTrue(Transports.from(MapSpot.icon(1265, 3745, 0, 0, 1101)).isEmpty());
		// the guild's spirit tree patch, 3 tiles from where its tree is boarded, is still one
		MapSpot guildTree = MapSpot.icon(1255, 3753, 0, 0, 1101);
		assertEquals(13, Transports.from(guildTree).size());
		assertEquals("Spirit tree: Farming Guild", Transports.stopTitle(guildTree));
		// Pollnivneach's house portal, 10 tiles from the magic carpet
		MapSpot portal = MapSpot.icon(3340, 3001, 0, 0, 1105);
		assertFalse(Transports.mayBeTransport(portal));
		assertTrue(Transports.from(portal).isEmpty());
		assertEquals("Shantay Pass", Transports.from(MapSpot.icon(3352, 3001, 0, 0, 1104)).get(0).getName());
	}

	@Test
	public void theGrandExchangeMinecartGoesToKeldagrimAlone()
	{
		// the trapdoor in the Grand Exchange, 3139, 3504; a fairy ring (DKR) and a canoe are within reach too
		List<Transports.Destination> to = Transports.from(3140, 3504, 0);
		assertEquals(1, to.size());
		assertEquals(new WorldPoint(2908, 10170, 0), to.get(0).getPoint());
		assertEquals("Keldagrim", to.get(0).label());
	}

	@Test
	public void theGrandExchangeMinecartOpensKeldagrimInsteadOfALine()
	{
		MapSpot cart = MapSpot.icon(3140, 3504, 0, 0, 1104);
		assertEquals(new WorldPoint(2908, 10170, 0), Transports.elsewhere(cart));
		// the spirit tree there has many places: lines, not a jump
		assertNull(Transports.elsewhere(MapSpot.icon(3184, 3510, 0, 0, 1104)));
	}

	@Test
	public void theKeldagrimCartsNameTheirPlacesAndFares()
	{
		// the station in Keldagrim, the game's icon a tile off it: a cart to each of three places
		List<Transports.Destination> to = Transports.from(MapSpot.icon(2909, 10170, 0, 0, 1104));
		assertEquals(Arrays.asList("Grand Exchange", "Dwarven Mine", "White Wolf Mountain"), labels(to));
		assertEquals("", to.get(0).fareText());
		assertEquals("150 gp", to.get(1).fareText());
		assertEquals("100 gp", to.get(2).fareText());
		assertTrue(to.get(2).getNeeds().contains("Fishing Contest"));
		// the two places underground are marked by their names, not the station's
		MapLayer layer = Transports.layer(new WorldPoint(2909, 10170, 0), to);
		assertEquals(Arrays.asList("Dwarven Mine", "White Wolf Mountain"),
			layer.getMarkers().stream().map(MapLayer.Marker::getLabel).collect(Collectors.toList()));
		// the way back costs the same
		assertEquals("150 gp", Transports.from(2996, 9836, 0).get(0).fareText());
		Transports.Destination back = Transports.from(2874, 9870, 0).get(0);
		assertEquals("Keldagrim", back.label());
		assertEquals("100 gp", back.fareText());
		assertTrue(back.getNeeds().contains("Fishing Contest"));
		// the Grand Exchange's cart is free
		assertEquals("", Transports.from(3140, 3504, 0).get(0).fareText());
	}

	@Test
	public void theSpiritTreeToPrifddinasLandsOnTheSurface()
	{
		// the Grand Exchange spirit tree reaches Prifddinas: its tree at 3274, 6123 in the city's copy, drawn in Tirannwn
		List<Transports.Destination> to = Transports.from(3185, 3508, 0);
		assertTrue(labels(to).contains("Prifddinas"));
		MapLayer layer = Transports.layer(new WorldPoint(3185, 3508, 0), to);
		assertTrue(layer.getMarkers().stream().anyMatch(m -> "Prifddinas".equals(m.getLabel())
			&& m.getPoint().equals(new WorldPoint(2250, 3371, 0))));
	}

	@Test
	public void placesOnTheOtherMapGetNoLine()
	{
		Transports.Destination keldagrim = new Transports.Destination(new WorldPoint(2908, 10170, 0), "Minecart",
			"Keldagrim");
		Transports.Destination falador = new Transports.Destination(new WorldPoint(2965, 3380, 0), "Minecart", "");
		MapLayer layer = Transports.layer(new WorldPoint(3140, 3504, 0), Arrays.asList(keldagrim, falador));
		assertEquals(1, layer.getLines().size());
		assertTrue(layer.getMarkers().stream().noneMatch(m -> "Keldagrim".equals(m.getLabel())));
	}

	@Test
	public void theHousesFairyRingDoesNotTakeTheHousesSpiritTreeNeeds()
	{
		// the house's fairy ring (DIQ) and spirit tree land on the same tile, 1858, 7051; the tree's row needs Tree
		// Gnome Village, the ring's trip does not
		Transports.Destination ring = Transports.from(2996, 3114, 0).stream()
			.filter(d -> d.getPoint().getX() == 1858 && d.getPoint().getY() == 7051).findFirst().orElse(null);
		assertNotNull(ring);
		assertFalse(ring.getNeeds().contains("Tree Gnome Village"));
		Transports.Destination tree = Transports.from(3185, 3508, 0).stream()
			.filter(d -> d.getPoint().getX() == 1858 && d.getPoint().getY() == 7051).findFirst().orElse(null);
		assertNotNull(tree);
		assertTrue(tree.getNeeds().contains("Tree Gnome Village"));
	}

	@Test
	public void theKeldagrimFerryCrossesTheRiverKelda()
	{
		// its south dock has no icon on the game's map; Advanced Map gives it one, and a click shows both crossings
		org.junit.Assert.assertTrue(Transports.boardingSpots().contains(new WorldPoint(2839, 10128, 0)));
		List<Transports.Destination> to = Transports.from(2839, 10128, 0);
		org.junit.Assert.assertTrue(to.stream().anyMatch(d -> d.getPoint().equals(new WorldPoint(2892, 10225, 0))));
		org.junit.Assert.assertTrue(to.stream().anyMatch(d -> d.getPoint().equals(new WorldPoint(2837, 10143, 0))));
	}

	@Test
	public void theLogRaftAboveBaxtorianFallsGoesOneWayToItsIsland() throws Exception
	{
		// owner, 2026-11-15: "add the log raft to the map"; seen in game 2510, 3494 to 2512, 3481, with no way back by raft
		List<Transports.Destination> to = Transports.from(MapSpot.icon(2509, 3493, 0, 1, 1104));
		assertEquals(1, to.size());
		assertEquals(new WorldPoint(2512, 3481, 0), to.get(0).getPoint());
		assertEquals("Log raft", to.get(0).label());
		// one way: the island has no place to board (its tile is 12 from the raft's, within an icon's reach of it,
		// so it is the places to board that are asked, not an icon that is not there)
		for (WorldPoint boarding : Transports.boardingSpots())
		{
			assertTrue(boarding.toString(), boarding.distanceTo2D(new WorldPoint(2512, 3481, 0)) > Transports.NAME_REACH);
		}
		// named for the raft with the falls' wiki page
		assertEquals("Log raft", NamedIcons.at(2509, 3493, 0).getName());
		// one icon, not two a tile apart (owner, 2026-11-15: "two log raft icons? delete the first one 2510 3494"):
		// a place to board gets its icon by itself where the game's map shows none near, so the raft has no row of
		// its own in added-icons.tsv, and it boards at the tile the icon is wanted on
		assertTrue(Transports.boardingSpots().contains(new WorldPoint(2509, 3493, 0)));
		assertFalse(Transports.boardingSpots().contains(new WorldPoint(2510, 3494, 0)));
		String added = new String(MapIcons.class.getResourceAsStream("added-icons.tsv").readAllBytes(),
			java.nio.charset.StandardCharsets.UTF_8);
		for (String row : added.split("\n"))
		{
			String[] cells = row.split("\t");
			if (row.startsWith("#") || cells.length < 4)
			{
				continue;
			}
			WorldPoint at = new WorldPoint(Integer.parseInt(cells[0].trim()), Integer.parseInt(cells[1].trim()),
				Integer.parseInt(cells[2].trim()));
			assertTrue("a second icon at the raft: " + row,
				at.distanceTo2D(new WorldPoint(2509, 3493, 0)) > Transports.NAME_REACH);
		}
	}

	@Test
	public void theBoatAtZulAndraGoesToZulrahsShrineAndNotBack()
	{
		// owner, 2026-11-29, with the two tiles off the map's menu: "have these be the transport location and have it
		// point to the 2nd one"
		WorldPoint dock = new WorldPoint(2213, 3057, 0);
		WorldPoint shrine = new WorldPoint(2268, 3068, 0);
		List<Transports.Destination> to = Transports.from(MapSpot.icon(dock.getX(), dock.getY(), 0, 1, 1104));
		assertEquals(1, to.size());
		assertEquals(shrine, to.get(0).getPoint());
		assertEquals("Zulrah's shrine", to.get(0).label());
		// the dock gets its icon as a place to board, named for the boat; the shrine is no place to board
		assertTrue(Transports.boardingSpots().contains(dock));
		assertEquals("Sacrificial boat", NamedIcons.at(dock.getX(), dock.getY(), 0).getName());
		for (WorldPoint boarding : Transports.boardingSpots())
		{
			assertTrue(boarding.toString(), boarding.distanceTo2D(shrine) > Transports.NAME_REACH);
		}
	}

	@Test
	public void theTunnelInTheIceDungeonLeadsToTheRoyalTitans()
	{
		// owner, 2026-11-29, with the tile off the map's menu: "royal titans entrance"; the two Titans and their
		// place's name are on the tiles he chose the same day
		WorldPoint tunnel = new WorldPoint(2949, 9574, 0);
		List<Transports.Destination> to = Transports.from(MapSpot.icon(tunnel.getX(), tunnel.getY(), 0, 1, 1104));
		assertEquals(1, to.size());
		assertEquals(new WorldPoint(2911, 9567, 0), to.get(0).getPoint());
		assertEquals("Royal Titans", to.get(0).label());
		assertTrue(Transports.boardingSpots().contains(tunnel));
		assertEquals("Royal Titans entrance", NamedIcons.at(tunnel.getX(), tunnel.getY(), 0).getName());
	}

	@Test
	public void elkoyLeadsThroughTheTreeGnomeVillageMazeBothWays() throws Exception
	{
		// owner, 2026-11-15: "a true transport that works both ways"; followed out and back in, twice each, for the
		// map watch: every trip out arrived at 2504, 3192 and every trip in at 2515, 3159, Elkoy a few tiles off
		WorldPoint outside = new WorldPoint(2504, 3192, 0);
		WorldPoint inside = new WorldPoint(2515, 3159, 0);
		List<Transports.Destination> in = Transports.from(MapSpot.icon(outside.getX(), outside.getY(), 0, 1, 1104));
		assertEquals(1, in.size());
		assertEquals(inside, in.get(0).getPoint());
		assertEquals("Tree Gnome Village", in.get(0).label());
		List<Transports.Destination> out = Transports.from(MapSpot.icon(inside.getX(), inside.getY(), 0, 1, 1104));
		assertEquals(1, out.size());
		assertEquals(outside, out.get(0).getPoint());
		assertEquals("Outside the maze", out.get(0).label());
		assertEquals("Elkoy", NamedIcons.at(outside.getX(), outside.getY(), 0).getName());
		assertEquals("Elkoy", NamedIcons.at(inside.getX(), inside.getY(), 0).getName());
		// a place to board gets its icon by itself unless a transport icon of the game's map is within 24 tiles.
		// Seen in game by the owner, neither end got one ("neither are showing"): the canoe station's icon is that
		// near the outside end and the spirit tree's that near the inside one. So both are added icons, one each
		String added = new String(MapIcons.class.getResourceAsStream("added-icons.tsv").readAllBytes(),
			java.nio.charset.StandardCharsets.UTF_8);
		for (String end : new String[]{"\n2504\t3192\t0\tTransportation\t", "\n2515\t3159\t0\tTransportation\t"})
		{
			assertEquals(end.trim(), 2, added.split(java.util.regex.Pattern.quote(end), -1).length);
		}
	}

	@Test
	public void theEdgevilleCanoeShowsOnlyCanoeTrips()
	{
		List<Transports.Destination> to = Transports.from(3131, 3509, 0);
		assertFalse(to.isEmpty());
		for (Transports.Destination d : to)
		{
			assertEquals("Canoe", d.getKind());
		}
	}

	@Test
	public void stopNamesLoseTheirMenuKeysAndCodeSpaces()
	{
		assertEquals("Tree Gnome Village", Transports.clean("1: Tree Gnome Village"));
		assertEquals("Verdant Valley", Transports.clean("2. Verdant Valley"));
		assertEquals("Meiyerditch", Transports.clean("1: Meiyerditch."));
		assertEquals("DKR", Transports.clean("D K R"));
		assertEquals("AIR, DLR, DJQ, AJS", Transports.clean("A I R - D L R - D J Q - A J S"));
		assertEquals("Port Piscarilius", Transports.clean("A: Port Piscarilius"));
	}

	@Test
	public void transportIconsAreNamedByTheirStop()
	{
		MapSpot ring = MapSpot.icon(3129, 3496, 0, 0, 1104);
		assertEquals("DKR", Transports.stopName(ring));
		assertEquals("Fairy ring DKR", Transports.stopTitle(ring));
		MapSpot balloon = MapSpot.icon(2921, 3301, 0, 0, 1104);
		assertEquals("Crafting Guild", Transports.stopName(balloon));
		assertEquals("Minecart to Keldagrim", Transports.iconName(MapSpot.icon(3140, 3504, 0, 0, 1104)));
		// a bank by a fairy ring is no stop
		assertNull(Transports.stopName(MapSpot.icon(3129, 3496, 0, 0, 1055)));
	}

	@Test
	public void aFarmingPatchIsNamedOnlyAsASpiritTree()
	{
		assertEquals("Spirit tree: Port Sarim", Transports.stopTitle(MapSpot.icon(3059, 3257, 0, 0, 1101)));
		assertNull(Transports.stopName(MapSpot.icon(3129, 3496, 0, 0, 1101)));
	}

	@Test
	public void theLayerHasALineAndANamedMarkPerDestination()
	{
		List<Transports.Destination> to = Transports.from(1455, 2968, 0);
		MapLayer layer = Transports.layer(new WorldPoint(1455, 2968, 0), to);
		assertEquals(to.size(), layer.getLines().size());
		assertEquals(to.size(), layer.getMarkers().size());
	}

	@Test
	public void faresAndNeedsComeWithTheTrip()
	{
		// Aldarin's charter crew: Brimhaven for 2,500 coins; the Sunset Coast needs Children of the Sun
		List<Transports.Destination> to = Transports.from(1455, 2968, 0);
		Transports.Destination brimhaven = to.stream().filter(d -> d.label().equals("Brimhaven")).findFirst().get();
		assertEquals("2,500 gp", brimhaven.fareText());
		assertTrue(to.stream().anyMatch(d -> d.getNeeds().contains("Children of the Sun")));
	}

	@Test
	public void theShiloCartCostsUnlessTheDiaryIsDone()
	{
		List<Transports.Destination> to = Transports.from(2780, 3214, 0);
		assertEquals(1, to.size());
		assertEquals("200 gp", to.get(0).fareText());
		assertTrue(to.get(0).getNeeds().contains("Karamja elite diary"));
		assertEquals("200 gp", Transports.from(2833, 2958, 0).get(0).fareText());
	}

	@Test
	public void grimstonesFairyRingIsDlp()
	{
		// the game's icon a tile off the ring
		MapSpot ring = MapSpot.icon(2924, 10455, 0, 0, 1104);
		assertEquals("DLP", Transports.stopName(ring));
		assertTrue(Transports.from(ring).size() > 50);
		assertTrue(Transports.network("Fairy ring").stream().anyMatch(d -> d.getName().equals("DLP")));
	}

	@Test
	public void eachGemstoneCrabCaveLeadsToTheCrabsOtherMines()
	{
		// the game's dungeon icons by the three mines, a tile or two off the caves
		MapSpot north = MapSpot.icon(1279, 3168, 0, 0, IconGroup.DUNGEON);
		assertTrue(Transports.mayBeTransport(north));
		assertEquals(Arrays.asList("East mine", "South mine"), labels(Transports.from(north)));
		assertEquals(Arrays.asList("North mine", "South mine"),
			labels(Transports.from(MapSpot.icon(1352, 3124, 0, 0, IconGroup.DUNGEON))));
		assertEquals(Arrays.asList("North mine", "East mine"),
			labels(Transports.from(MapSpot.icon(1247, 3036, 0, 0, IconGroup.DUNGEON))));
		// two places: lines are drawn, the map is not moved
		assertNull(Transports.elsewhere(north));
		assertEquals("Gemstone Crab cave", MapIcons.name(north, Progress.NONE));
		// the game's dungeon icon marks each cave: no transport icon of our own beside it
		assertTrue(Collections.disjoint(Transports.boardingSpots(), Arrays.asList(new WorldPoint(1278, 3167, 0),
			new WorldPoint(1350, 3123, 0), new WorldPoint(1245, 3035, 0))));
		// any other dungeon icon is no transport
		assertFalse(Transports.mayBeTransport(MapSpot.icon(3097, 9867, 0, 0, IconGroup.DUNGEON)));
	}

	@Test
	public void aPassageDrawsALineBetweenTwoDungeonIconsTheGameDoesNotLink()
	{
		// owner, 2026-12-01: two dungeon icons in the Underground Pass, five tiles apart through a wall, "link these
		// two together so it draws a transport line"
		MapSpot west = MapSpot.icon(2413, 9605, 0, 0, IconGroup.DUNGEON);
		MapSpot east = MapSpot.icon(2418, 9605, 0, 0, IconGroup.DUNGEON);
		assertTrue(Transports.mayBeTransport(west));
		assertTrue(Transports.mayBeTransport(east));
		// each to the other, though both stand within reach of each icon
		assertEquals(Collections.singletonList(new WorldPoint(2418, 9605, 0)), points(Transports.from(west)));
		assertEquals(Collections.singletonList(new WorldPoint(2413, 9605, 0)), points(Transports.from(east)));
		assertEquals("Passage", Transports.from(west).get(0).title());
		// a line is drawn: the map is not moved five tiles
		assertNull(Transports.elsewhere(west));
		assertEquals(1, Transports.layer(new WorldPoint(2413, 9605, 0), Transports.from(west)).getLines().size());
		// the game's dungeon icons mark both ends: no transport icon of our own, and no row in Nearest teleport
		assertTrue(Collections.disjoint(Transports.boardingSpots(), points(Transports.from(west))));
		assertTrue(Collections.disjoint(Transports.boardingSpots(), points(Transports.from(east))));
		assertTrue(Collections.disjoint(points(Transports.landings()), points(Transports.from(west))));
		// the Royal Titans' tunnel, a transport icon of our own, is still a place to board and to land
		assertTrue(Transports.boardingSpots().contains(new WorldPoint(2949, 9574, 0)));
		assertTrue(points(Transports.landings()).contains(new WorldPoint(2911, 9567, 0)));
	}

	private static List<WorldPoint> points(List<Transports.Destination> places)
	{
		List<WorldPoint> out = new java.util.ArrayList<>();
		for (Transports.Destination place : places)
		{
			out.add(place.getPoint());
		}
		return out;
	}

	@Test
	public void lumbridgesGroupIronmanPortalLeadsToTheNode()
	{
		MapSpot portal = MapSpot.icon(3217, 3235, 0, 0, 1104);
		assertEquals("Portal to The Node (group ironmen)", Transports.iconName(portal));
		List<Transports.Destination> to = Transports.from(portal);
		assertEquals(1, to.size());
		assertEquals("The Node (group ironmen)", to.get(0).getName());
		assertEquals(new WorldPoint(3106, 3028, 0), to.get(0).getPoint());
	}

	@Test
	public void theKingBlackDragonsLeverLeadsToItsLair()
	{
		List<Transports.Destination> to = Transports.from(3067, 10253, 0);
		assertEquals(1, to.size());
		assertEquals("King Black Dragon's lair", to.get(0).getName());
		assertEquals(new WorldPoint(2271, 4680, 0), to.get(0).getPoint());
		// and back, and the Deserted Keep's lever to either town
		assertEquals("Lava Maze Dungeon", Transports.from(2271, 4680, 0).get(0).getName());
		assertEquals(Arrays.asList("Ardougne", "Edgeville"), Transports.from(3153, 3923, 0).stream()
			.map(Transports.Destination::getName).collect(Collectors.toList()));
		assertTrue(Transports.boardingSpots().contains(new WorldPoint(3067, 10253, 0)));
		// a click goes to the lair, thousands of tiles off on the same map, and back; the Deserted Keep's levers, some
		// 1,200 tiles (across and up) from the towns, keep their lines
		assertEquals(new WorldPoint(2271, 4680, 0), Transports.elsewhere(MapSpot.icon(3067, 10253, 0, 0, 1104)));
		assertEquals(new WorldPoint(3067, 10254, 0), Transports.elsewhere(MapSpot.icon(2271, 4680, 0, 0, 1104)));
		assertNull(Transports.elsewhere(MapSpot.icon(2561, 3311, 0, 0, 1104)));
	}

	@Test
	public void aWildernessObeliskLeadsToTheOtherFive()
	{
		MapSpot level13 = MapSpot.teleport(Teleport.named("OBELISK_13"));
		assertTrue(Transports.mayBeTransport(level13));
		List<Transports.Destination> to = Transports.from(level13);
		assertEquals(Arrays.asList("Level 19", "Level 27", "Level 35", "Level 44", "Level 50"),
			to.stream().map(Transports.Destination::getName).collect(Collectors.toList()));
		assertEquals(new WorldPoint(3307, 3916, 0), to.get(4).getPoint());
		// its own name stays the teleport's, no stop label beside it
		assertNull(Transports.stopName(level13));
		// any other teleport is no transport
		assertFalse(Transports.mayBeTransport(MapSpot.teleport(Teleport.named("VARROCK"))));
		assertTrue(Transports.from(MapSpot.teleport(Teleport.named("VARROCK"))).isEmpty());
	}
}

/*
 * SPDX-License-Identifier: BSD-2-Clause
 * Copyright (c) 2026, Brettgod1355 <github.com/Brettgod1355>
 * See LICENSE for redistribution conditions and disclaimer.
 */
package com.advancedmap;

import com.advancedmap.cache.MapLinks;
import java.util.Collections;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class DungeonLinksTest
{
	@Test
	public void theEntrancesTheGameLeavesOutLeadIntoTheirDungeons()
	{
		Map<Integer, Integer> extra = DungeonLinks.withExtra(java.util.Collections.emptyMap());
		assertEquals(125, extra.size());
		// the same at Slepe, where the game's link names the floor above the ground
		assertTrue(MapIcons.removed(MapSpot.icon(3725, 3356, 1, 0, IconGroup.MAP_LINK)));
		assertEquals(MapLinks.pack(3726, 9756, 1), MapLinks.destinationNear(extra, 3725, 3356, 0,
			RegionImages.LINK_REACH));
		// the same at 2881, 5311, two floors up
		assertTrue(MapIcons.removed(MapSpot.icon(2881, 5311, 0, 0, IconGroup.MAP_LINK)));
		assertEquals(MapLinks.pack(2918, 3746, 0), MapLinks.destinationNear(extra, 2881, 5311, 2,
			RegionImages.LINK_REACH));
		// the same under Brimhaven, three floors up
		assertTrue(MapIcons.removed(MapSpot.icon(2805, 9590, 0, 0, IconGroup.MAP_LINK)));
		assertEquals(MapLinks.pack(2809, 3194, 0), MapLinks.destinationNear(extra, 2805, 9590, 3,
			RegionImages.LINK_REACH));
		// a way out whose game link names the ground floor is drawn on the floor the way back lands on (the sweep of 2026-12-01, owner: "Yes, fix the four"): north of Jatizso
		assertTrue(MapIcons.removed(MapSpot.icon(2394, 10297, 0, 0, IconGroup.MAP_LINK)));
		assertEquals(MapLinks.pack(2401, 3889, 0), MapLinks.destinationNear(extra, 2394, 10297, 1,
			RegionImages.LINK_REACH));
		// the Slayer Tower's basement is three floors up among the underground's tiles: its way out's icon is on that floor (owner, 2026-12-01: "this icon appears on the wrong underground floor")
		assertTrue(MapIcons.removed(MapSpot.icon(3412, 9931, 0, 0, IconGroup.MAP_LINK)));
		assertEquals(MapLinks.pack(3417, 3535, 0), MapLinks.destinationNear(extra, 3412, 9930, 3,
			RegionImages.LINK_REACH));
		// two link icons under Paterdomus moved off the dark beside the caves onto the ways out they stand for
		// (owner, 2026-12-01: "icon should move over", "this one too"): the game's own link tiles are left out,
		// and a link from each chosen tile leads where the game's did, so the map draws its link icon there
		assertTrue(MapIcons.removed(MapSpot.icon(3389, 9899, 0, 0, IconGroup.MAP_LINK)));
		assertTrue(MapIcons.removed(MapSpot.icon(3424, 9878, 0, 0, IconGroup.MAP_LINK)));
		assertEquals(MapLinks.pack(3405, 3506, 0), MapLinks.destinationNear(extra, 3405, 9907, 0,
			RegionImages.LINK_REACH));
		assertEquals(MapLinks.pack(3422, 3484, 0), MapLinks.destinationNear(extra, 3440, 9885, 0,
			RegionImages.LINK_REACH));
		// a second cave between the bottom level and the lower one, and back (owner, 2026-12-01: "link")
		assertEquals(MapLinks.pack(2113, 4729, 1), MapLinks.destinationNear(extra, 2305, 9915, 0,
			RegionImages.LINK_REACH));
		assertEquals(MapLinks.pack(2305, 9915, 0), MapLinks.destinationNear(extra, 2113, 4729, 1,
			RegionImages.LINK_REACH));
		assertEquals("the lower level", DungeonLinks.name(2305, 9915, 0));
		assertEquals("Down to the bottom level", DungeonLinks.name(2113, 4729, 1));
		// Tonali Cavern's two entrances, from the wiki
		int cavern = MapLinks.pack(1311, 9382, 0);
		assertEquals(cavern, MapLinks.destinationNear(extra, 1306, 3035, 0, RegionImages.LINK_REACH));
		assertEquals(cavern, MapLinks.destinationNear(extra, 1310, 3104, 0, RegionImages.LINK_REACH));
		// the Smoke Dungeon's well, from Shortest Path
		assertEquals(MapLinks.pack(3206, 9379, 0), MapLinks.destinationNear(extra, 3310, 2962, 0,
			RegionImages.LINK_REACH));
		// a way in from the surface leads underground (a way out, from a dungeon, may lead up to it)
		for (Map.Entry<Integer, Integer> link : extra.entrySet())
		{
			assertTrue(MapArea.of(MapLinks.y(link.getKey())) == MapArea.UNDERGROUND
				|| MapArea.of(MapLinks.y(link.getValue())) == MapArea.UNDERGROUND);
		}
	}

	/**
	 * Owner, 2026-12-06: "can you add links from the dungeon to the key master area and from the key master area to
	 * the bosses lair? Also add key master teleport", "and move cerb monster icon into his lair".
	 */
	@Test
	public void cerberussLairIsLinkedFromTheDoorToTheHubToTheArenaAndBack()
	{
		Map<Integer, Integer> extra = DungeonLinks.withExtra(java.util.Collections.emptyMap());
		// the game's dungeon icon at the Key Master's door leads into the hub, by its cave mouths, and they lead back
		int inHub = MapLinks.destinationNear(extra, 2874, 9847, 0, RegionImages.LINK_REACH);
		assertEquals(MapLinks.pack(2782, 9869, 0), inHub);
		assertTrue(Prifddinas.LAIR_DRAWN.contains(MapLinks.x(inHub), MapLinks.y(inHub)));
		assertEquals("Cerberus's Lair", DungeonLinks.name(2874, 9847, 0));
		assertEquals(MapLinks.pack(2874, 9847, 0), MapLinks.destinationNear(extra, 2782, 9868, 0, RegionImages.LINK_REACH));
		assertEquals("Taverley Dungeon", DungeonLinks.name(2782, 9868, 0));
		// the three winches, where the map draws them, each lead into the one arena that is drawn; its gate leads back
		for (int[] winch : new int[][]{{1291, 1254}, {1307, 1269}, {1328, 1254}})
		{
			net.runelite.api.coords.WorldPoint drawn = Prifddinas.toSurface(
				new net.runelite.api.coords.WorldPoint(winch[0], winch[1], 0));
			int inArena = MapLinks.destinationNear(extra, drawn.getX(), drawn.getY(), 0, RegionImages.LINK_REACH);
			assertEquals(MapLinks.pack(2775, 9931, 0), inArena);
			assertEquals(Prifddinas.ARENA, MapLinks.x(inArena) >> 6 << 8 | MapLinks.y(inArena) >> 6);
			assertEquals("Cerberus", DungeonLinks.name(drawn.getX(), drawn.getY(), 0));
		}
		// the arena's portcullis (23, 9 in its region), drawn, back to the hub
		net.runelite.api.coords.WorldPoint gate = Prifddinas.toSurface(
			new net.runelite.api.coords.WorldPoint(20 * 64 + 23, 20 * 64 + 9, 0));
		int back = MapLinks.destinationNear(extra, gate.getX(), gate.getY(), 0, RegionImages.LINK_REACH);
		assertTrue(Prifddinas.LAIR_DRAWN.contains(MapLinks.x(back), MapLinks.y(back)));
		assertEquals("Key Master", DungeonLinks.name(gate.getX(), gate.getY(), 0));
		// the Key Master teleport lands in the hub the map draws, beside the Key Master (1310, 1253)
		MapSpot teleport = MapSpot.teleport(Teleport.named("KEY_MASTER_SCROLL"));
		assertEquals(new net.runelite.api.coords.WorldPoint(2782, 9882, 0), teleport.point());
		assertTrue(Prifddinas.LAIR_DRAWN.contains(teleport.getX(), teleport.getY()));
	}

	/** Owner, 2026-12-06: "add just the portal links", the two trips the map watch found unlisted while he played. */
	@Test
	public void theWizardsTowersBasementAndTheTempleOfTheEyeLinkBothWaysByTheirPortal()
	{
		Map<Integer, Integer> extra = DungeonLinks.withExtra(java.util.Collections.emptyMap());
		// from the game's Transportation icon beside each portal, to where the owner arrived
		assertEquals(MapLinks.pack(3615, 9470, 0), MapLinks.destinationNear(extra, 3104, 9572, 0, RegionImages.LINK_REACH));
		assertEquals("Temple of the Eye", DungeonLinks.name(3104, 9572, 0));
		assertEquals(MapLinks.pack(3104, 9573, 0), MapLinks.destinationNear(extra, 3615, 9469, 0, RegionImages.LINK_REACH));
		assertEquals("Wizards' Tower", DungeonLinks.name(3615, 9469, 0));
		// the ladder up the tower, three tiles from the basement's portal, is out of the portal's link's reach and it
		// of the ladder's: an icon at either leads its own way
		assertEquals(-1, MapLinks.destinationNear(extra, 3103, 9576, 0, RegionImages.LINK_REACH));
	}

	/** Owner, 2026-12-13: "drakens medallion should be on u2, that shortcut icon should be in the circles spot". */
	@Test
	public void theSlepeCellarsWayUpIsAtItsLadderAndTheTeleportsToDungeonsAreOnTheirFloors()
	{
		Map<Integer, Integer> extra = DungeonLinks.withExtra(java.util.Collections.emptyMap());
		assertEquals(MapLinks.pack(3719, 3307, 0), MapLinks.destinationNear(extra, 3732, 9683, 0, RegionImages.LINK_REACH));
		assertTrue(MapIcons.removed(MapSpot.icon(3716, 9707, 0, 0, IconGroup.MAP_LINK)));
		assertFalse(MapIcons.removed(MapSpot.icon(3732, 9683, 0, 0, IconGroup.MAP_LINK)));
		// the Stronghold of Security's two with no ladder are left out, its ladders' stay
		assertTrue(MapIcons.removed(MapSpot.icon(1957, 4952, 0, 0, IconGroup.MAP_LINK)));
		assertTrue(MapIcons.removed(MapSpot.icon(1998, 4927, 0, 0, IconGroup.MAP_LINK)));
		assertFalse(MapIcons.removed(MapSpot.icon(1859, 5243, 0, 0, IconGroup.MAP_LINK)));
		assertFalse(MapIcons.removed(MapSpot.icon(1913, 5226, 0, 0, IconGroup.MAP_LINK)));
		// the Giants' Foundry's, at its door; and no way up is both moved and left out
		assertTrue(MapIcons.removed(MapSpot.icon(3454, 9577, 0, 0, IconGroup.MAP_LINK)));
		assertEquals(MapLinks.pack(3361, 3150, 0), MapLinks.destinationNear(extra, 3366, 11482, 0, RegionImages.LINK_REACH));
		for (int from : extra.keySet())
		{
			assertFalse(MapLinks.x(from) + ", " + MapLinks.y(from), MapIcons.removed(MapSpot.icon(MapLinks.x(from),
				MapLinks.y(from), MapLinks.plane(from), 0, IconGroup.MAP_LINK)));
		}
		assertEquals(2581, MapSpot.teleport(Teleport.named("WYRMSCRAIG_CAVERN")).getX());
		assertEquals(1, MapSpot.teleport(Teleport.named("DRAKANS_MEDALLION_SLEPE")).getPlane());
		assertEquals(2, MapSpot.teleport(Teleport.named("CORPOREAL_BEAST")).getPlane());
	}

	@Test
	public void theKalphiteLairAndTheQueensChamberLinkBothWays()
	{
		// the owner, 2026-11-07, in game: the lair's tunnel (floor 3) down to the chamber, and the rope back up; each
		// lands on the tile the player stood on after the climb (Black Box), the chamber's icon on its own landing
		Map<Integer, Integer> extra = DungeonLinks.withExtra(java.util.Collections.emptyMap());
		int lair = MapLinks.pack(3508, 9497, 2);
		int chamber = MapLinks.pack(3508, 9493, 0);
		assertEquals(chamber, MapLinks.destinationNear(extra, 3509, 9497, 2, RegionImages.LINK_REACH));
		assertEquals(lair, MapLinks.destinationNear(extra, 3508, 9493, 0, RegionImages.LINK_REACH));
		// on top of each other but a floor apart: each icon leads only its own way
		assertEquals(-1, MapLinks.destinationNear(extra, 3508, 9493, 1, RegionImages.LINK_REACH));
		// and the lair's way out, to its entrance in the desert, and in again to where the climb down lands
		int entrance = MapLinks.pack(3227, 3108, 0);
		int landing = MapLinks.pack(3483, 9510, 2);
		assertEquals(entrance, MapLinks.destinationNear(extra, 3483, 9510, 2, RegionImages.LINK_REACH));
		assertEquals(landing, MapLinks.destinationNear(extra, 3227, 3108, 0, RegionImages.LINK_REACH));
		// a rope into the lair and down to the Queen (OSRS Wiki), none for the ropes back up; the game's icon may sit
		// beside the listed tile
		// beside the listed tile; both are told by the Hard Desert Diary's "complete" varbit, which the progress reads
		int hardDiary = net.runelite.api.gameval.VarbitID.DESERT_DIARY_HARD_COMPLETE;
		assertEquals(new Shortcuts.Need("Needs a rope (a 2nd for the Queen's chamber), unless the Hard Desert Diary is"
			+ " done", hardDiary), DungeonLinks.needs(3226, 3108, 0));
		assertEquals(new Shortcuts.Need("Needs a rope, unless the Hard Desert Diary is done", hardDiary),
			DungeonLinks.needs(3509, 9497, 2));
		assertEquals(null, DungeonLinks.needs(3508, 9493, 0));
		assertEquals(null, DungeonLinks.needs(3483, 9510, 2));
		assertTrue(DungeonLinks.needVars().contains(hardDiary));

		// the Dwarven Mine's dungeon icon into the Motherlode Mine, where the owner came in, and back out
		assertEquals(MapLinks.pack(3728, 5692, 0), MapLinks.destinationNear(extra, 3060, 9764, 0,
			RegionImages.LINK_REACH));
		assertEquals(MapLinks.pack(3060, 9764, 0), MapLinks.destinationNear(extra, 3728, 5692, 0,
			RegionImages.LINK_REACH));
		assertEquals("Dwarven Mine", DungeonLinks.name(3728, 5692, 0));
		// and its second way in, from the Mining Guild, to the mine's west ladder, and back
		assertEquals(MapLinks.pack(3718, 5678, 0), MapLinks.destinationNear(extra, 3056, 9744, 0,
			RegionImages.LINK_REACH));
		assertEquals(MapLinks.pack(3056, 9744, 0), MapLinks.destinationNear(extra, 3718, 5678, 0,
			RegionImages.LINK_REACH));
		assertEquals("Mining Guild", DungeonLinks.name(3718, 5678, 0));
		// Keldagrim's ladder down into the Blast Furnace, and back up
		assertEquals(MapLinks.pack(1940, 4956, 0), MapLinks.destinationNear(extra, 2931, 10196, 0,
			RegionImages.LINK_REACH));
		assertEquals(MapLinks.pack(2931, 10196, 0), MapLinks.destinationNear(extra, 1940, 4956, 0,
			RegionImages.LINK_REACH));
		assertEquals("Blast Furnace", DungeonLinks.name(2931, 10196, 0));
		assertEquals("Keldagrim", DungeonLinks.name(1940, 4956, 0));
		// the Tree Gnome Village's dungeon icon and the room its ladder lands in, and back up (owner, 2026-11-15:
		// "link these two", 2533, 3155 and 2533, 9556; the map watch had the icon leading nowhere)
		assertEquals(MapLinks.pack(2533, 9556, 0), MapLinks.destinationNear(extra, 2533, 3155, 0,
			RegionImages.LINK_REACH));
		assertEquals(MapLinks.pack(2533, 3155, 0), MapLinks.destinationNear(extra, 2533, 9556, 0,
			RegionImages.LINK_REACH));
		assertEquals("Tree Gnome Village Dungeon", DungeonLinks.name(2533, 3155, 0));
		assertEquals("Tree Gnome Village", DungeonLinks.name(2533, 9556, 0));
		// the Underground Pass's entrance in West Ardougne and the dungeon icon inside, and back out (owner,
		// 2026-11-30: "link these two"; the icon inside led nowhere)
		assertEquals(MapLinks.pack(2497, 9716, 0), MapLinks.destinationNear(extra, 2434, 3315, 0,
			RegionImages.LINK_REACH));
		assertEquals(MapLinks.pack(2434, 3315, 0), MapLinks.destinationNear(extra, 2497, 9716, 0,
			RegionImages.LINK_REACH));
		assertEquals("West Ardougne", DungeonLinks.name(2497, 9716, 0));
		// a tunnel inside the pass, icon to icon and back (owner, 2026-12-01: "link these two")
		assertEquals(MapLinks.pack(2370, 9665, 0), MapLinks.destinationNear(extra, 2401, 9611, 0,
			RegionImages.LINK_REACH));
		assertEquals(MapLinks.pack(2401, 9611, 0), MapLinks.destinationNear(extra, 2370, 9665, 0,
			RegionImages.LINK_REACH));
		// the tunnel's other mouth leads to the same far end, which leads back to the first mouth only (owner,
		// 2026-12-01: "Yes, link it")
		assertEquals(MapLinks.pack(2370, 9665, 0), MapLinks.destinationNear(extra, 2376, 9611, 0,
			RegionImages.LINK_REACH));
		// the door to the pass's lower level, a floor up among the surface's tiles, and back
		assertEquals(MapLinks.pack(2174, 4725, 1), MapLinks.destinationNear(extra, 2369, 9719, 0,
			RegionImages.LINK_REACH));
		assertEquals(MapLinks.pack(2369, 9719, 0), MapLinks.destinationNear(extra, 2174, 4725, 1,
			RegionImages.LINK_REACH));
		// the cave down from that level to the pass's bottom one, and back up
		assertEquals(MapLinks.pack(2336, 9794, 0), MapLinks.destinationNear(extra, 2150, 4545, 1,
			RegionImages.LINK_REACH));
		assertEquals(MapLinks.pack(2150, 4545, 1), MapLinks.destinationNear(extra, 2336, 9794, 0,
			RegionImages.LINK_REACH));
		assertEquals("Down to the bottom level", DungeonLinks.name(2150, 4545, 1));
		assertEquals("the lower level", DungeonLinks.name(2336, 9794, 0));
		// the well in the pass's upper level, icon to icon and back (owner, 2026-12-01: "was this a jump?", "these
		// are all 2 way links")
		assertEquals(MapLinks.pack(2423, 9661, 0), MapLinks.destinationNear(extra, 2416, 9675, 0,
			RegionImages.LINK_REACH));
		assertEquals(MapLinks.pack(2416, 9675, 0), MapLinks.destinationNear(extra, 2423, 9661, 0,
			RegionImages.LINK_REACH));
	}

	@Test
	public void theLumbridgeCellarsIconIsOnItsTrapdoorAndStillLeadsDown() throws Exception
	{
		// owner, 2026-11-28: "can we move the lumbridge celler icon to this position marked instead of in the other
		// room above it" (3209, 3216). The game's icon two tiles north is left out, one of the same kind is added
		// on the trapdoor, and the game's link from the old tile is within an icon's reach of the new one
		assertTrue(MapIcons.removed(MapSpot.icon(3209, 3218, 0, 0, 0)));
		assertFalse(MapIcons.removed(MapSpot.icon(3209, 3216, 0, 0, 0)));
		assertTrue(new String(MapIcons.class.getResourceAsStream("added-icons.tsv").readAllBytes(),
			java.nio.charset.StandardCharsets.UTF_8).contains("\n3209\t3216\t0\tDungeon\t"));
		Map<Integer, Integer> games = Collections.singletonMap(MapLinks.pack(3209, 3218, 0),
			MapLinks.pack(3209, 9616, 0));
		assertEquals(MapLinks.pack(3209, 9616, 0), MapLinks.destinationNear(games, 3209, 3216, 0,
			RegionImages.LINK_REACH));
	}

	@Test
	public void theGamesOwnLinkWinsOverTheList()
	{
		int smokeyWell = MapLinks.pack(3310, 2962, 0);
		int elsewhere = MapLinks.pack(3000, 9000, 0);
		assertEquals(Integer.valueOf(elsewhere),
			DungeonLinks.withExtra(Collections.singletonMap(smokeyWell, elsewhere)).get(smokeyWell));
	}
}

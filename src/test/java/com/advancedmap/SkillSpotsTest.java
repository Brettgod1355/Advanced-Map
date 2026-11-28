/*
 * SPDX-License-Identifier: BSD-2-Clause
 * Copyright (c) 2026, Brettgod1355 <github.com/Brettgod1355>
 * See LICENSE for redistribution conditions and disclaimer.
 */
package com.advancedmap;

import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class SkillSpotsTest
{
	@Test
	public void aFishingSpotOrHunterIconSaysWhatIsCaughtThere()
	{
		new MapSearch().load();
		// a few tiles from the listed spot, as the game's icon may be
		MapSearch.SkillSpot fish = MapSearch.skillNear(true, 2467, 2709, 0);
		assertEquals(Arrays.asList("Lobster", "Swordfish", "Tuna"), fish.getWhat());
		MapSearch.SkillSpot hunter = MapSearch.skillNear(false, 1359, 2979, 0);
		assertEquals(Collections.singletonList("Copper longtail"), hunter.getWhat());
		assertEquals(9, hunter.getLevel());
		// the Pandemonium's crab trapping, which RuneLite's list leaves out: from the wiki's list
		MapSearch.SkillSpot crabs = MapSearch.skillNear(false, 3036, 2974, 0);
		assertEquals(Collections.singletonList("Red crab"), crabs.getWhat());
		assertEquals(21, crabs.getLevel());
		// a hunter area is not a fishing spot, and nothing is listed in the middle of Lumbridge
		assertNull(MapSearch.skillNear(true, 1357, 2977, 0));
		assertNull(MapSearch.skillNear(true, 3222, 3218, 0));
	}

	@Test
	public void aSpotRuneLitesMapDrawsElsewhereIsAtTheGamesOwnIcon()
	{
		new MapSearch().load();
		// RuneLite's list has these where the game's world map draws their dungeon, or a floor down; the map's icons
		// are on the game's own tiles: the lava eels of the Charred dungeon and the Wyrmscraig cavern, the fish shoal
		// under Fossil Island and the Gauntlet's lobby
		assertEquals(Collections.singletonList("Lava eel"), MapSearch.skillNear(true, 2725, 8845, 0).getWhat());
		assertEquals(Collections.singletonList("Lava eel"), MapSearch.skillNear(true, 2611, 8598, 0).getWhat());
		MapSearch.SkillSpot shoal = MapSearch.skillNear(false, 3744, 10295, 1);
		assertEquals(Collections.singletonList("Fish shoal"), shoal.getWhat());
		assertEquals(44, shoal.getLevel());
		assertEquals("The Gauntlet", MapSearch.minigameNear(3032, 6129));
		// nothing is left where RuneLite's map has them
		assertNull(MapSearch.skillNear(true, 2788, 8781, 0));
		assertNull(MapSearch.skillNear(true, 2802, 8598, 0));
		assertNull(MapSearch.minigameNear(3223, 12505));
	}

	@Test
	public void aMinigameIconIsNamedForItsMinigame() throws Exception
	{
		new MapSearch().load();
		// the game's map calls them all "Minigame"; RuneLite's list names the one beside it
		assertEquals("Castle Wars", MapSearch.minigameNear(2441, 3090));
		assertEquals("Barbarian Assault", MapSearch.minigameNear(2533, 3571));
		assertNull(MapSearch.minigameNear(3222, 3218));
		// Tempoross, which the game's map has no icon for, gets one of Advanced Map's at its boat
		assertEquals("Tempoross", MapSearch.minigameNear(3137, 2840));
		// the game's icon on the ground floor; RuneLite's list had the way in a floor up
		assertEquals("Hallowed Sepulchre", MapSearch.minigameNear(3654, 3386));
		assertEquals(1, MapSearch.minigameIcons().stream().filter(entry -> entry.getName().equals("Tempoross")).count());
		// and Wintertodt, at its doors
		assertEquals("Wintertodt", MapSearch.minigameNear(1630, 3963));
		assertEquals(1, MapSearch.minigameIcons().stream().filter(entry -> entry.getName().equals("Wintertodt")).count());
		// Pete Kayer's Challenges in the Ferox Enclave (owner, 2026-11-28: "can we add him to the map?"), on his tile
		assertEquals("Pete Kayer's Challenges", MapSearch.minigameNear(3139, 3630));
		// his icon is a row of added-icons.tsv, not one of those left out near a minigame icon of the game's: Last
		// Man Standing's and the Castle Wars portal's are within 8 tiles, and with "icon" none showed (owner, in game)
		assertEquals(0, MapSearch.minigameIcons().stream()
			.filter(entry -> entry.getName().equals("Pete Kayer's Challenges")).count());
		assertTrue(new String(MapIcons.class.getResourceAsStream("added-icons.tsv").readAllBytes(),
			java.nio.charset.StandardCharsets.UTF_8).contains("\n3139\t3630\t0\tMinigame\t"));
		// and the icons round him keep their own names
		assertEquals("Last Man Standing", MapSearch.minigameNear(3138, 3636));
		assertEquals("Castle Wars Portal", MapSearch.minigameNear(3140, 3626));
	}

	@Test
	public void aSkillingIconBesideADungeonsWayInKeepsItsOwnDetails()
	{
		// the game's mining site icon (a skilling spot) two tiles from a trapdoor showed the dungeon's preview
		assertFalse(IconGroup.mayBeEntrance(1058));
		assertFalse(IconGroup.mayBeEntrance(1055));
		// a dungeon's icon, a transport's
		assertTrue(IconGroup.mayBeEntrance(1062));
		assertTrue(IconGroup.mayBeEntrance(1104));
	}

	@Test
	public void aTeleportBesideADungeonsWayInKeepsItsOwnDetails()
	{
		// the Skull Sceptre lands two tiles from the Stronghold of Security's hole: pointing at it showed the
		// Stronghold's preview, never the teleport's box (owner, 2026-11-07)
		MapSpot sceptre = MapSpot.teleport(Teleport.named("STRONGHOLD_OF_SECURITY"));
		assertFalse(IconGroup.mayBeEntrance(sceptre));
	}
}

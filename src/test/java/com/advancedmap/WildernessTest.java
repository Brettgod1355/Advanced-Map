/*
 * SPDX-License-Identifier: BSD-2-Clause
 * Copyright (c) 2026, Brettgod1355 <github.com/Brettgod1355>
 * See LICENSE for redistribution conditions and disclaimer.
 */
package com.advancedmap;

import java.awt.Rectangle;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class WildernessTest
{
	/**
	 * Tiles from a recorded run through every level: x, y, and the level the game showed there. Each is the first
	 * tile the run reached at that level.
	 */
	private static final int[][] RUN = {
		{3100, 3527, 1}, {3100, 3535, 2}, {3102, 3591, 9}, {3102, 3599, 10}, {3059, 3664, 19}, {3061, 3673, 20},
		{3062, 3681, 21}, {3071, 3744, 29}, {3069, 3753, 30}, {3069, 3761, 31}, {3007, 3873, 45}, {2968, 3953, 55},
		{2974, 3961, 56}};

	/** The patch north-east of the surface Wilderness that is level 5 throughout. */
	private static final Rectangle FLAT_FIVE = new Rectangle(3328, 3968, 3520 - 3328, 4160 - 3968);
	/** A square inside {@link #FLAT_FIVE} that is not part of it. */
	private static final Rectangle FLAT_FIVE_HOLE = new Rectangle(3413, 4053, 22, 22);

	/**
	 * The Wilderness level the game would show on a tile, or 0 outside the areas it counts in. Whether the tile is in
	 * the Wilderness at all is the server's call (the level shows only there). The map draws only the level 20 and 30
	 * lines, from {@link Wilderness}'s rows; this is the whole rule they are checked against (in the plugin's own code
	 * until 2026-11-29, where nothing but these tests called it).
	 */
	private static int levelAt(int x, int y)
	{
		if (FLAT_FIVE.contains(x, y) && !FLAT_FIVE_HOLE.contains(x, y))
		{
			return 5;
		}
		if (x >= 2944 && x < 3392 && y >= 3520 && y < 4352)
		{
			return (y - 3520) / 8 + 1;
		}
		int regionX = x >> 6;
		int regionY = y >> 6;
		if (regionX == 47 && regionY == 158)
		{
			return (y - 9920) / 8 - 1;
		}
		if (regionY == 159 && (regionX == 51 || regionX == 53))
		{
			return 35;
		}
		if (regionX == 52 && regionY == 161)
		{
			return 40;
		}
		if (regionY == 180 && (regionX == 27 || regionX == 29))
		{
			return 21;
		}
		if (regionX == 25 && regionY == 180)
		{
			return 29;
		}
		if (regionX == 52 && regionY == 160)
		{
			return 33 + ((y & 63) - 6) * 7 / 50;
		}
		if (Wilderness.UNDERGROUND.contains(x, y))
		{
			return (y - 9920) / 8 + 1;
		}
		return 0;
	}

	@Test
	public void theLevelMatchesWhatTheGameShowedOnTheRun()
	{
		for (int[] tile : RUN)
		{
			assertEquals("at " + tile[0] + ", " + tile[1], tile[2], levelAt(tile[0], tile[1]));
		}
	}

	@Test
	public void outsideTheWildernessThereIsNoLevel()
	{
		// Lumbridge, and Edgeville just south of the ditch's row
		assertEquals(0, levelAt(3222, 3218));
		assertEquals(0, levelAt(3094, 3491));
		// west of the Wilderness, beside it
		assertEquals(0, levelAt(2943, 3700));
	}

	@Test
	public void theNorthEastPatchIsLevelFiveButNotItsHole()
	{
		assertEquals(5, levelAt(3340, 4000));
		assertEquals(0, levelAt(3420, 4060));
	}

	@Test
	public void underTheWildernessTheLevelCountsFromY9920()
	{
		// as the game's script reads; not yet checked in game
		assertEquals(1, levelAt(3100, 9920));
		assertEquals(11, levelAt(3100, 10000));
		// a region with a level of its own
		assertEquals(35, levelAt(51 * 64 + 10, 159 * 64 + 10));
		int[] counted = {52, 160};
		assertTrue(levelAt(counted[0] * 64, counted[1] * 64 + 63) <= 40);
	}

	@Test
	public void theTeleportLimitLinesSitWhereLevels21And31Begin()
	{
		assertEquals(3680, Wilderness.teleportLimitY(Wilderness.SURFACE, 20));
		assertEquals(3760, Wilderness.teleportLimitY(Wilderness.SURFACE, 30));
		for (MapArea area : MapArea.values())
		{
			java.awt.Rectangle counted = Wilderness.counted(area);
			// west of the regions with levels of their own
			int x = counted.x + 2;
			for (int limit : Wilderness.TELEPORT_LIMITS)
			{
				int y = Wilderness.teleportLimitY(counted, limit);
				assertEquals(area + " above the line", limit + 1, levelAt(x, y));
				assertEquals(area + " below the line", limit, levelAt(x, y - 1));
			}
		}
		// the run first showed level 21 at y 3681, one tile past the line
		assertEquals(21, levelAt(3062, 3681));
	}
}

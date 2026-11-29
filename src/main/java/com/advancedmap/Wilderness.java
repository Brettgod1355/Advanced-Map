/*
 * SPDX-License-Identifier: BSD-2-Clause
 * Copyright (c) 2026, Brettgod1355 <github.com/Brettgod1355>
 * See LICENSE for redistribution conditions and disclaimer.
 */
package com.advancedmap;

import java.awt.Rectangle;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Where the Wilderness levels are, as the game works them out for the level it shows on screen; the map draws only the
 * level 20 and 30 teleport limits from them. The rules were read
 * from the game's client script that sets that text (RuneLite's published cs2 scripts, {@code wilderness_level}, at
 * runelite/cs2-scripts {@code 1d418ff}) and written from scratch as WildernessTest's {@code levelAt}, which matches all
 * 471 ticks of a recorded run through levels 1 to 56; the map needs only the rows below. Where the Wilderness starts (the ditch) and the Ferox Enclave's
 * "Level: --" come from the game's server, not from these rules, so they are not drawn.
 */
final class Wilderness
{
	/** The surface area the level counts up in, one level every 8 tiles north of y 3520. Max ends exclusive. */
	static final Rectangle SURFACE = new Rectangle(2944, 3520, 3392 - 2944, 3968 - 3520);
	/** The underground area the level counts up in, one level every 8 tiles north of y 9920. */
	static final Rectangle UNDERGROUND = new Rectangle(2944, 9920, 3456 - 2944, 10880 - 9920);
	/**
	 * Dungeon regions whose level the game sets on its own rather than by the 8-tile count, as {region x, region y}.
	 * One of them (52, 160) counts 33 to 40 across the region (read as {@code scale(y % 64 - 6, 50, 7)}, that is
	 * times 7 over 50).
	 */
	static final List<int[]> OWN_LEVEL = Collections.unmodifiableList(Arrays.asList(
		new int[]{47, 158}, new int[]{51, 159}, new int[]{53, 159}, new int[]{52, 161},
		new int[]{27, 180}, new int[]{29, 180}, new int[]{25, 180}, new int[]{52, 160}));

	private Wilderness()
	{
	}

	/** The levels most teleports stop working above: 20, and 30 for the few that go further. */
	static final int[] TELEPORT_LIMITS = {20, 30};

	/**
	 * Underground, the teleport lines start east of this region column: the Wilderness God Wars Dungeon's (47, 158),
	 * which has a level of its own; nothing is drawn west of it (the icy area has no levels to mark).
	 */
	static final int UNDERGROUND_LINES_FROM_COLUMN = 48;

	/** The area a map's levels count in: {@link #SURFACE} or {@link #UNDERGROUND}. */
	static Rectangle counted(MapArea area)
	{
		return area == MapArea.SURFACE ? SURFACE : UNDERGROUND;
	}

	/** The first tile row of a level in an area's count; level 1 starts on the area's south edge. */
	static int levelStartY(Rectangle counted, int level)
	{
		return counted.y + 8 * (level - 1);
	}

	/** Where a teleport limit's line goes: the row where the next level begins. */
	static int teleportLimitY(Rectangle counted, int limit)
	{
		return levelStartY(counted, limit + 1);
	}
}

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

public class MiningSitesTest
{
	@Test
	public void theBundledListReadsAndFindsTheSiteNearAnIcon()
	{
		MiningSites.load();
		// the Varrock mine by the Wilderness ditch in the owner's screenshot: RuneLite's map says 2 Iron, 3 Coal
		// there; its icon is at 3105, 3569
		assertEquals(Arrays.asList("2 Iron", "3 Coal"), MiningSites.rocksNear(3105, 3569, 0));
		// Al Kharid's north mine, an entry RuneLite writes over two lines
		assertEquals(7, MiningSites.rocksNear(3298, 3312, 0).size());
		// nowhere near a mine
		assertEquals(Collections.emptyList(), MiningSites.rocksNear(3222, 3218, 0));
	}

	@Test
	public void citharedeAbbeyHasItsCoalAndAnUpperFloorsIconItsRocks()
	{
		MiningSites.load();
		assertEquals(Arrays.asList("3 Iron", "3 Coal"), MiningSites.rocksNear(3401, 3170, 0));
		// the game has these four mines, and so their icons, a floor up: Cam Torum, the Myths' Guild's basement, the
		// ogress settlement and the mine under Slepe
		assertEquals(5, MiningSites.rocksNear(1511, 9540, 1).size());
		assertEquals(Arrays.asList("4 Adamantite", "2 Runite"), MiningSites.rocksNear(1937, 9020, 1));
		assertEquals(3, MiningSites.rocksNear(1978, 9041, 1).size());
		assertEquals(Arrays.asList("6 Iron", "14 Coal"), MiningSites.rocksNear(3889, 9749, 1));
	}
}

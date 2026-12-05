/*
 * SPDX-License-Identifier: BSD-2-Clause
 * Copyright (c) 2026, Brettgod1355 <github.com/Brettgod1355>
 * See LICENSE for redistribution conditions and disclaimer.
 */
package com.advancedmap;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.runelite.api.Quest;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

public class UnlockableTest
{
	/**
	 * What a player builds or unlocks is read from unlockables.tsv, where it moved from an enum's constants as it was
	 * (2026-12-04, to save Plugin Hub tokens). Every row must read, and each object lead to its row.
	 */
	@Test
	public void everyRowOfTheFileReadsAndEachObjectLeadsToIt()
	{
		List<String[]> rows = DataFiles.rows("unlockables.tsv");
		assertEquals(13, rows.size());
		Set<Unlockable> all = new HashSet<>();
		int objects = 0;
		for (String[] row : rows)
		{
			assertEquals(row[0], 8, row.length);
			for (String object : row[7].split(","))
			{
				Unlockable unlockable = Unlockable.of(Integer.parseInt(object));
				assertNotNull(row[0], unlockable);
				assertEquals(row[0], unlockable.label);
				all.add(unlockable);
				objects++;
			}
		}
		assertEquals(13, all.size());
		assertEquals(14, objects);
		assertNull(Unlockable.of(1));

		// a chest the player builds: its levels, its quest, what it is built from
		Unlockable fossil = Unlockable.of(31427);
		assertEquals("Bank chest, Fossil Island", fossil.label);
		assertEquals(IconGroup.BANK, fossil.category);
		assertTrue(fossil.built);
		assertEquals(21, fossil.construction);
		assertEquals(0, fossil.sailing);
		assertEquals(Quest.BONE_VOYAGE, fossil.quest);
		assertEquals(Arrays.asList("2 oak planks", "5 bronze nails", "1 iron bar"), Arrays.asList(fossil.materials));
		assertEquals("Built by the player with a hammer and saw", fossil.note);
		Unlockable wyrmscraig = Unlockable.of(62390);
		assertEquals(48, wyrmscraig.construction);
		assertEquals(62, wyrmscraig.sailing);
		assertEquals(4, wyrmscraig.materials.length);
		// a Sailing island's chest with no quest, and one that is two objects
		Unlockable onyx = Unlockable.of(58631);
		assertNull(onyx.quest);
		assertEquals(70, onyx.construction);
		assertEquals(47, onyx.sailing);
		assertEquals("1 magic stone", onyx.materials[0]);
		assertSame(Unlockable.of(58629), Unlockable.of(58630));
		assertEquals("Bank chest, Deepfin Mine", Unlockable.of(58629).label);
		// a bank a quest opens, and a passage
		Unlockable chest = Unlockable.of(12308);
		assertEquals("Culinaromancer's Chest", chest.label);
		assertFalse(chest.built);
		assertEquals(0, chest.materials.length);
		assertEquals(Quest.RECIPE_FOR_DISASTER, chest.quest);
		assertEquals("Opens once you start Recipe for Disaster", chest.note);
		Unlockable hole = Unlockable.of(6898);
		assertEquals(IconGroup.DUNGEON, hole.category);
		assertEquals(Quest.THE_LOST_TRIBE, hole.quest);
	}
}

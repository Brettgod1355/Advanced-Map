/*
 * SPDX-License-Identifier: BSD-2-Clause
 * Copyright (c) 2026, Brettgod1355 <github.com/Brettgod1355>
 * See LICENSE for redistribution conditions and disclaimer.
 */
package com.advancedmap;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class IconGroupTest
{
	/**
	 * The groups' categories are read from icon-groups.tsv, where they moved from the enum's constants as they were
	 * (2026-12-04, to save Plugin Hub tokens). A file that was missing, or a row that did not read, would leave
	 * every icon under "Other icons" with no error: this holds how many each group has, and a few by number.
	 */
	@Test
	public void everyGroupHasItsCategoriesFromTheFile()
	{
		Map<IconGroup, Integer> counts = new EnumMap<>(IconGroup.class);
		Set<Integer> seen = new HashSet<>();
		for (String[] row : DataFiles.rows("icon-groups.tsv"))
		{
			IconGroup group = IconGroup.valueOf(row[0]);
			for (int i = 1; i < row.length; i++)
			{
				int category = Integer.parseInt(row[i].trim());
				assertTrue("category " + category + " is listed twice", seen.add(category));
				assertEquals(group, IconGroup.of(category));
				counts.merge(group, 1, Integer::sum);
			}
		}
		assertEquals(127, seen.size());
		int[] expected = {3, 1, 3, 0, 2, 2, 1, 43, 8, 1, 20, 6, 2, 8, 9, 18, 0};
		for (IconGroup group : IconGroup.values())
		{
			assertEquals(group.name(), expected[group.ordinal()], (int) counts.getOrDefault(group, 0));
		}
		// the ones the code names, and one of each of the bigger groups
		assertEquals(IconGroup.BANKS, IconGroup.of(IconGroup.BANK));
		assertEquals(IconGroup.QUESTS, IconGroup.of(IconGroup.QUEST));
		assertEquals(IconGroup.AGILITY, IconGroup.of(IconGroup.AGILITY_SHORTCUT));
		assertEquals(IconGroup.AGILITY, IconGroup.of(IconGroup.AGILITY_SHORTCUT_ONE_WAY));
		assertEquals(IconGroup.TRANSPORTATION, IconGroup.of(IconGroup.TRANSPORT));
		assertEquals(IconGroup.DUNGEONS, IconGroup.of(IconGroup.DUNGEON));
		assertEquals(IconGroup.DUNGEONS, IconGroup.of(IconGroup.MAP_LINK));
		assertEquals(IconGroup.MINIGAMES, IconGroup.of(IconGroup.MINIGAME));
		assertEquals(IconGroup.SLAYER, IconGroup.of(IconGroup.SLAYER_MASTER));
		assertEquals(IconGroup.TUTORS, IconGroup.of(IconGroup.BANK_TUTOR));
		assertEquals(IconGroup.ALTARS, IconGroup.of(1070));
		assertEquals(IconGroup.SHOPS, IconGroup.of(1790));
		assertEquals(IconGroup.RESOURCES, IconGroup.of(1085));
		assertEquals(IconGroup.FARMING, IconGroup.of(1101));
		assertEquals(IconGroup.CRAFTING, IconGroup.of(1643));
		assertEquals(IconGroup.SAILING, IconGroup.of(2394));
		assertEquals(IconGroup.SERVICES, IconGroup.of(1551));
		assertEquals(IconGroup.TUTORS, IconGroup.of(176));
		// a category the game adds later, and no category at all
		assertEquals(IconGroup.OTHER, IconGroup.of(9999));
		assertEquals(IconGroup.OTHER, IconGroup.of(-1));
	}
}

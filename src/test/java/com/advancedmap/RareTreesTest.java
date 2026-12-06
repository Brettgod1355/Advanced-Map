/*
 * SPDX-License-Identifier: BSD-2-Clause
 * Copyright (c) 2026, Brettgod1355 <github.com/Brettgod1355>
 * See LICENSE for redistribution conditions and disclaimer.
 */
package com.advancedmap;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.BeforeClass;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class RareTreesTest
{
	@BeforeClass
	public static void load()
	{
		RareTrees.load();
	}

	@Test
	public void theListIsComplete() throws IOException
	{
		// 183 tiles of 21 kinds in RuneLite's list at the pinned release, and the three trees at Lumbridge's new
		// rare trees icon from the OSRS Wiki (2026-12-06)
		try (InputStream in = RareTrees.class.getResourceAsStream("rare-trees.tsv"))
		{
			List<RareTrees.Tree> trees = RareTrees.parse(in);
			assertEquals(186, trees.size());
			assertEquals(21, trees.stream().map(RareTrees.Tree::getName).distinct().count());
		}
	}

	@Test
	public void aRareTreesIconSaysWhichTrees()
	{
		// the willow by Seers' Village bank, RuneLite's only listed willow
		List<RareTrees.Tree> trees = RareTrees.near(2711, 3509, 0);
		assertEquals(1, trees.size());
		assertEquals("Willow tree", trees.get(0).getName());
		assertEquals(30, trees.get(0).getLevel());
	}

	@Test
	public void aRareTreesIconInPrifddinasSaysWhichTree()
	{
		// the city's trees are listed where the game has them, in the city's copy; their icons are drawn on the surface
		int[][] icons = {{2206, 3349}, {2265, 3314}, {2282, 3280}, {2278, 3377}, {2286, 3371}};
		String[] trees = {"Magic tree", "Yew tree", "Yew tree", "Mahogany tree", "Teak tree"};
		int[] levels = {75, 60, 60, 50, 35};
		for (int i = 0; i < icons.length; i++)
		{
			// the tree is the box's name (owner, 2026-12-04: "it would say Maple trees at the top instead of rare
			// trees"), so the box does not say it again
			assertEquals(trees[i] + "s", treeName(icons[i][0], icons[i][1]));
			assertEquals(Collections.singletonList("Needs " + levels[i] + " Woodcutting"),
				treeLines(icons[i][0], icons[i][1]));
		}
		// the maple outside the walls is listed on the surface and in the copy: named once
		assertEquals("Maple trees", treeName(2210, 3427));
		assertEquals(Collections.singletonList("Needs 45 Woodcutting"), treeLines(2210, 3427));
		// an icon with no tree listed near keeps the game's name for its kind
		assertEquals(MapIcons.RARE_TREES, treeName(3000, 3000));
	}

	private static String treeName(int x, int y)
	{
		return MapIcons.name(MapSpot.icon(x, y, 0, 0, 1085), new Progress(false,
			new int[net.runelite.api.Skill.values().length], Collections.emptyMap(), Collections.emptyMap(),
			Collections.singletonMap(1085, MapIcons.RARE_TREES), Collections.emptyMap()));
	}

	/** What a rare trees icon's box says above its tile. */
	private static List<String> treeLines(int x, int y)
	{
		Progress names = new Progress(false, new int[net.runelite.api.Skill.values().length], Collections.emptyMap(),
			Collections.emptyMap(), Collections.singletonMap(1085, MapIcons.RARE_TREES), Collections.emptyMap());
		List<String> out = new ArrayList<>();
		for (MapIcons.Line line : MapIcons.info(MapSpot.icon(x, y, 0, 0, 1085), names, false,
			FloorNumbers.GROUND_IS_FIRST))
		{
			out.add(line.getText());
		}
		return out.subList(0, out.size() - 1);
	}

	@Test
	public void nothingFarAwayOrOnAnotherFloor()
	{
		assertTrue(RareTrees.near(2710 + RareTrees.REACH + 1, 3510, 0).isEmpty());
		assertTrue(RareTrees.near(2710, 3510, 1).isEmpty());
	}
}

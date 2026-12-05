/*
 * SPDX-License-Identifier: BSD-2-Clause
 * Copyright (c) 2026, Brettgod1355 <github.com/Brettgod1355>
 * See LICENSE for redistribution conditions and disclaimer.
 */
package com.advancedmap;

import com.advancedmap.cache.WorldMapElements;
import java.nio.ByteBuffer;
import java.util.List;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class MapLabelsTest
{
	@Test
	public void farOutOnlyKingdomsThenTownsThenPlaces()
	{
		assertTrue(MapLabels.shows(MapLabels.KINGDOM, 0.3));
		assertFalse(MapLabels.shows(MapLabels.TOWN, 0.3));
		assertFalse(MapLabels.shows(MapLabels.PLACE, 0.3));
		assertTrue(MapLabels.shows(MapLabels.TOWN, 1));
		assertFalse(MapLabels.shows(MapLabels.PLACE, 1));
		assertFalse(MapLabels.shows(MapLabels.KINGDOM, 4));
		assertTrue(MapLabels.shows(MapLabels.TOWN, 4));
		assertTrue(MapLabels.shows(MapLabels.PLACE, 4));
		// no icons while only kingdoms show
		assertTrue(MapIcons.ICON_ZOOM >= MapLabels.KINGDOM_ZOOM_MAX);
	}

	@Test
	public void elementsAreMovedBackToWhereTheyAreInTheWorld()
	{
		ByteBuffer data = ByteBuffer.allocate(64);
		// one square shown at (50, 50), drawn from (48, 150) on level 0
		data.putShort((short) 1);
		data.put((byte) 0).put((byte) 0).put((byte) 1);
		data.putShort((short) 48).putShort((short) 150).putShort((short) 50).putShort((short) 50);
		// no zones
		data.putShort((short) 0);
		// two elements: one in the moved square, one elsewhere
		data.putShort((short) 2);
		data.putShort((short) 7).putInt(50 * 64 + 10 << 14 | 50 * 64 + 20).put((byte) 0);
		data.putShort((short) 8).putInt(3100 << 14 | 3500).put((byte) 1);
		List<WorldMapElements.Element> elements = WorldMapElements.load(data.array());
		assertEquals(2, elements.size());
		assertEquals(new WorldMapElements.Element(7, 48 * 64 + 10, 150 * 64 + 20, 0), elements.get(0));
		assertEquals(new WorldMapElements.Element(8, 3100, 3500, 0), elements.get(1));
	}

	@Test
	public void aLabelTheListRenamesNearItsTileTakesTheNewNameAndOnlyThere()
	{
		// the owner, 2026-11-07: the game's "Lower level" over the Motherlode Mine reads "Motherlode Mine"
		MapLabels.Label lower = new MapLabels.Label(java.util.Arrays.asList("Lower", "level"), 3745, 5698,
			MapLabels.PLACE, java.awt.Color.YELLOW);
		MapLabels.Label renamed = MapLabels.renamed(lower);
		assertEquals(java.util.Collections.singletonList("Motherlode Mine"), renamed.getLines());
		assertEquals(lower.getX(), renamed.getX());
		assertEquals(lower.getColor(), renamed.getColor());
		// another "Lower level" elsewhere keeps the game's name, and so does another label by the mine
		MapLabels.Label elsewhere = new MapLabels.Label(java.util.Collections.singletonList("Lower level"), 2900, 9900,
			MapLabels.PLACE, java.awt.Color.YELLOW);
		assertEquals(elsewhere, MapLabels.renamed(elsewhere));
		MapLabels.Label other = new MapLabels.Label(java.util.Collections.singletonList("Upper level"), 3745, 5698,
			MapLabels.PLACE, java.awt.Color.YELLOW);
		assertEquals(other, MapLabels.renamed(other));
		// what the map, its search and its previews read
		MapLabels labels = new MapLabels();
		labels.set(java.util.Arrays.asList(lower, elsewhere));
		assertEquals("Motherlode Mine", String.join(" ", labels.all().get(0).getLines()));
	}

	@Test
	public void aRowWithNoGameTextAddsALabelOfItsOwnThatTheSearchFinds()
	{
		// the owner, 2026-11-10: the Evil Twin random event's rooms (1868, 5131 on the owner's screenshot) have no name
		MapLabels labels = new MapLabels();
		// before the game's own names are read there are none at all: the next opening then reads them again, where
		// the thirteen added ones alone were taken for the names read (deep scan, 2026-11-15)
		labels.set(java.util.Collections.emptyList());
		assertTrue(labels.all().isEmpty());
		MapLabels.Label town = new MapLabels.Label(java.util.Collections.singletonList("Lumbridge"), 3222, 3218,
			MapLabels.TOWN, java.awt.Color.WHITE);
		labels.set(java.util.Collections.singletonList(town));
		MapLabels.Label twin = labels.all().stream().filter(l -> l.getLines().equals(
			java.util.Collections.singletonList("Evil Twin"))).findFirst().orElse(null);
		assertEquals(new MapLabels.Label(java.util.Collections.singletonList("Evil Twin"), 1867, 5131, MapLabels.PLACE,
			MapLabels.PLACE_COLOR), twin);
		// all thirteen random event areas and the Royal Titans' place (owner, 2026-11-29: "add label here "Royal
		// Titans" try to have it centered in the dark area between the lava and ice"), after the game's labels,
		// and the Frost dragons' cave in the Grimstone Dungeon (owner, 2026-11-30: "add a label here "Frost
		// Dragons""), and the Revenant Caves' fourteen rooms (owner, 2026-12-04: "add labels to each room of the rev
		// caves to name the monster(s) in the room"), and none of them taken for a rename
		assertEquals(30, labels.all().size());
		// the monster's name alone (owner, 2026-12-04: "Monster name only")
		assertTrue(labels.all().contains(new MapLabels.Label(java.util.Arrays.asList("Cyclopes", "and demons"),
			3176, 10193, MapLabels.PLACE, MapLabels.PLACE_COLOR)));
		// two rooms of the caves hold the same revenants: both are named
		assertEquals(2, labels.all().stream().filter(l -> l.getLines().equals(
			java.util.Collections.singletonList("Orks"))).count());
		assertTrue(labels.all().contains(new MapLabels.Label(java.util.Arrays.asList("Royal", "Titans"), 2911, 9567,
			MapLabels.PLACE, MapLabels.PLACE_COLOR)));
		assertTrue(labels.all().contains(new MapLabels.Label(java.util.Collections.singletonList("Frost Dragons"),
			2894, 10461, MapLabels.PLACE, MapLabels.PLACE_COLOR)));
		// an added name is a place of its own, not what the places near it are called: the Blast Furnace's shops, 34
		// tiles from "Gravedigger", are not "near Gravedigger"
		assertTrue(MapLabels.isAdded(twin));
		assertEquals("1936, 4966", SearchSpots.name(new net.runelite.api.coords.WorldPoint(1936, 4966, 0), labels.all()));
		assertEquals(null, DungeonPreview.name(MapSpot.icon(3100, 3200, 0, 1, IconGroup.DUNGEON),
			new net.runelite.api.coords.WorldPoint(1930, 5005, 0), java.util.Collections.emptyList(), labels.all()));
		MapLabels.Label lower = new MapLabels.Label(java.util.Collections.singletonList("Lower level"), 3745, 5698,
			MapLabels.PLACE, java.awt.Color.YELLOW);
		labels.set(java.util.Collections.singletonList(lower));
		assertEquals(30, labels.all().size());
		assertEquals("Motherlode Mine", String.join(" ", labels.all().get(0).getLines()));
		// the search has it like any place name
		MapSearch search = new MapSearch();
		java.util.List<MapSearch.Entry> index = search.index(labels.all());
		assertEquals("Evil Twin", MapSearch.search(index, "evil twin", null).get(0).getName());
		assertTrue(MapSearch.search(index, "hobgoblins", null).stream().anyMatch(e -> e.getName().equals("Hobgoblins")));
	}
}

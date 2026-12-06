/*
 * SPDX-License-Identifier: BSD-2-Clause
 * Copyright (c) 2026, Brettgod1355 <github.com/Brettgod1355>
 * See LICENSE for redistribution conditions and disclaimer.
 */
package com.advancedmap;

import com.advancedmap.cache.Location;
import com.advancedmap.cache.LocationsDefinition;
import com.advancedmap.cache.MapLinks;
import com.advancedmap.cache.Position;
import com.advancedmap.cache.Region;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import net.runelite.api.coords.WorldPoint;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

public class PrifddinasTest
{
	@Test
	public void theCitysSpiritTreeIsInTirannwn()
	{
		assertEquals(new WorldPoint(2250, 3371, 0), Prifddinas.toSurface(new WorldPoint(3274, 6123, 0)));
		assertEquals(new WorldPoint(3274, 6123, 0), Prifddinas.toCity(new WorldPoint(2250, 3371, 0)));
	}

	@Test
	public void otherTilesStayWhereTheyAre()
	{
		WorldPoint lumbridge = new WorldPoint(3222, 3218, 0);
		assertSame(lumbridge, Prifddinas.toSurface(lumbridge));
		assertSame(lumbridge, Prifddinas.toCity(lumbridge));
		// Gwenith, outside the walls: players walk the surface there
		WorldPoint gwenith = new WorldPoint(2199, 3409, 0);
		assertSame(gwenith, Prifddinas.toCity(gwenith));
		assertNull(Prifddinas.toSurface(null));
	}

	@Test
	public void theCopyIsLeftOffTheUndergroundMapAndTheWallsTakeIt()
	{
		assertTrue(Prifddinas.isCopyRegion(49, 93));
		assertTrue(Prifddinas.isCopyRegion(52, 96));
		assertFalse(Prifddinas.isCopyRegion(53, 96));
		assertTrue(Prifddinas.takesCity(34, 51));
		assertTrue(Prifddinas.takesCity(36, 53));
		// Tirannwn Bight, west of the walls, stays the surface's own
		assertFalse(Prifddinas.takesCity(32, 52));
	}

	@Test
	public void onlyDifferingZonesInsideTheWallsAreTaken()
	{
		// surface region 36, 53 (Gorlah's corner) and its copy 52, 96: only its south-west zone is at the walls; the
		// copy has an object there (local 2, 2) and another outside the walls (local 30, 30)
		Region surface = region(36, 53);
		Region copy = region(52, 96, new int[]{100, 2, 2}, new int[]{200, 30, 30});
		Region merged = Prifddinas.merge(surface, copy);
		List<String> objects = new ArrayList<>();
		for (Location location : merged.getLocations())
		{
			objects.add(location.getId() + "@" + location.getPosition().getX() + "," + location.getPosition().getY());
		}
		assertEquals(Collections.singletonList("100@" + (36 * 64 + 2) + "," + (53 * 64 + 2)), objects);
		// the cached surface region is not changed
		assertTrue(surface.getLocations().isEmpty());
		// nothing differs: the surface region itself
		assertSame(surface, Prifddinas.merge(surface, region(52, 96)));
	}

	@Test
	public void mapLinksInTheCopyMoveToTheSurface()
	{
		int cityDoor = MapLinks.pack(3264, 6100, 0);
		int library = MapLinks.pack(2600, 6100, 0);
		Map<Integer, Integer> moved = Prifddinas.moveLinks(Collections.singletonMap(cityDoor, library));
		assertEquals(Integer.valueOf(library), moved.get(MapLinks.pack(2240, 3348, 0)));
	}

	/**
	 * Owner, 2026-12-06: "so cerb lair isn't on the map anywhere?", "put it beside taverley dungeon like the game
	 * does", and of the empty region east of the game's place for it, which holds the Elemental Workshop: "Yes, the
	 * empty region".
	 */
	@Test
	public void cerberussLairsHubIsDrawnWestOfTheKeyMastersDoor()
	{
		// the Key Master (1310, 1253) and the hub's corners, on the tiles they are drawn on, and back
		assertEquals(new WorldPoint(2782, 9885, 0), Prifddinas.toSurface(new WorldPoint(1310, 1253, 0)));
		assertEquals(new WorldPoint(2752, 9856, 0), Prifddinas.toSurface(new WorldPoint(1280, 1224, 0)));
		assertEquals(new WorldPoint(2815, 9911, 0), Prifddinas.toSurface(new WorldPoint(1343, 1279, 0)));
		assertEquals(new WorldPoint(1310, 1253, 0), Prifddinas.toCity(new WorldPoint(2782, 9885, 0)));
		// the row of tiles south of the hub in its region is not on the map: left as it is (the arenas have a
		// test of their own)
		WorldPoint south = new WorldPoint(1310, 1223, 0);
		assertSame(south, Prifddinas.toSurface(south));
		// the Elemental Workshop, where the game's own map has the hub, is not the hub's
		WorldPoint workshop = new WorldPoint(2710, 9890, 0);
		assertSame(workshop, Prifddinas.toCity(workshop));
		assertTrue(Prifddinas.takesLair(43, 154));
		assertFalse(Prifddinas.takesLair(42, 154));
		assertFalse(Prifddinas.takesLair(43, 153));
		// the tiles it is drawn on are the hub's own, 1472 east and 8632 north
		assertEquals(1472, Prifddinas.LAIR_DRAWN.x - Prifddinas.LAIR.x);
		assertEquals(8632, Prifddinas.LAIR_DRAWN.y - Prifddinas.LAIR.y);
		assertEquals(Prifddinas.LAIR.getSize(), Prifddinas.LAIR_DRAWN.getSize());
		assertEquals(20, Prifddinas.LAIR.x >> 6);
		assertEquals(19, Prifddinas.LAIR.y >> 6);

		// the region it is drawn in takes the hub's objects, a zone lower than they lie in the lair's own region;
		// what the region had there goes, what it has north of the hub (its top row of zones) stays
		Region shown = region(43, 154, new int[]{7, 5, 5}, new int[]{8, 5, 60});
		Region lair = region(20, 19, new int[]{100, 30, 29}, new int[]{200, 30, 4}, new int[]{300, 63, 63});
		Region merged = Prifddinas.withLair(shown, lair, 7);
		List<String> objects = new ArrayList<>();
		for (Location location : merged.getLocations())
		{
			objects.add(location.getId() + "@" + location.getPosition().getX() + "," + location.getPosition().getY());
		}
		Collections.sort(objects);
		assertEquals(java.util.Arrays.asList("100@" + (2752 + 30) + "," + (9856 + 21), "300@" + (2752 + 63) + "," + (9856 + 55),
			"8@" + (2752 + 5) + "," + (9856 + 60)), objects);
		assertEquals(2, shown.getLocations().size());
		assertSame(shown, Prifddinas.withLair(shown, null, 7));

		// the door's link into the hub lands where the hub is drawn
		int door = MapLinks.pack(2873, 9847, 0);
		Map<Integer, Integer> links = Prifddinas.moveLinks(Collections.singletonMap(door, MapLinks.pack(1310, 1237, 0)));
		assertEquals(Integer.valueOf(MapLinks.pack(2782, 9869, 0)), links.get(door));
	}

	/**
	 * Owner, 2026-12-06: "can we add the three arenas?", "would this allow it so the player location would be shown
	 * on the map?". The three are one room three times, so one is drawn, north of the hub.
	 */
	@Test
	public void oneOfCerberussArenasIsDrawnNorthOfTheHubAndStandsForAllThree()
	{
		// the same tile of the west, the north and the east arena is one tile of the drawn one
		WorldPoint drawn = new WorldPoint(2752 + 23, 9920 + 41, 0);
		assertEquals(drawn, Prifddinas.toSurface(new WorldPoint(19 * 64 + 23, 19 * 64 + 41, 0)));
		assertEquals(drawn, Prifddinas.toSurface(new WorldPoint(20 * 64 + 23, 20 * 64 + 41, 0)));
		assertEquals(drawn, Prifddinas.toSurface(new WorldPoint(21 * 64 + 23, 19 * 64 + 41, 0)));
		// and reads as the north arena's
		assertEquals(new WorldPoint(20 * 64 + 23, 20 * 64 + 41, 0), Prifddinas.toCity(drawn));
		// each arena's corners, the hub beside them untouched by the arenas' moves
		assertEquals(new WorldPoint(2752, 9920, 0), Prifddinas.toSurface(new WorldPoint(1216, 1216, 0)));
		assertEquals(new WorldPoint(2815, 9983, 0), Prifddinas.toSurface(new WorldPoint(1407, 1279, 0)));
		assertEquals(new WorldPoint(2782, 9885, 0), Prifddinas.toSurface(new WorldPoint(1310, 1253, 0)));
		// the hub's bottom row of zones is in no arena and stays off the map; so do the lair's empty corners
		WorldPoint south = new WorldPoint(1310, 1220, 0);
		assertSame(south, Prifddinas.toSurface(south));
		WorldPoint corner = new WorldPoint(1230, 1290, 0);
		assertSame(corner, Prifddinas.toSurface(corner));
		// the drawn arena lies straight north of the drawn hub, in region 43, 155
		assertEquals(43 << 8 | 155, Prifddinas.ARENA);
		assertEquals(Prifddinas.LAIR_DRAWN.x >> 6, Prifddinas.ARENA >> 8);
		assertEquals((Prifddinas.LAIR_DRAWN.y >> 6) + 1, Prifddinas.ARENA & 0xFF);
		assertFalse(Prifddinas.takesLair(43, 155));

		// the region is the whole arena, object for object at its own tiles
		Region arena = region(20, 20, new int[]{100, 23, 9}, new int[]{200, 0, 0}, new int[]{300, 63, 63});
		Region made = Prifddinas.withLair(new Region(Prifddinas.ARENA), arena, 8);
		assertEquals(Prifddinas.ARENA, made.getRegionID());
		List<String> objects = new ArrayList<>();
		for (Location location : made.getLocations())
		{
			objects.add(location.getId() + "@" + location.getPosition().getX() + "," + location.getPosition().getY());
		}
		Collections.sort(objects);
		assertEquals(java.util.Arrays.asList("100@" + (2752 + 23) + "," + (9920 + 9), "200@2752,9920", "300@2815,9983"),
			objects);
		// no arena read yet: an empty region, not none
		assertTrue(Prifddinas.withLair(new Region(Prifddinas.ARENA), null, 8).getLocations().isEmpty());
	}

	/** A region with objects at local tiles: {id, x, y} each. */
	private static Region region(int regionX, int regionY, int[]... objects)
	{
		Region region = new Region(regionX << 8 | regionY);
		LocationsDefinition locations = new LocationsDefinition();
		List<Location> list = new ArrayList<>();
		for (int[] object : objects)
		{
			list.add(new Location(object[0], 10, 0, new Position(object[1], object[2], 0)));
		}
		locations.setLocations(list);
		region.loadLocations(locations);
		return region;
	}
}

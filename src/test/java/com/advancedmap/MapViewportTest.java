/*
 * SPDX-License-Identifier: BSD-2-Clause
 * Copyright (c) 2026, Brettgod1355 <github.com/Brettgod1355>
 * See LICENSE for redistribution conditions and disclaimer.
 */
package com.advancedmap;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class MapViewportTest
{
	private static final double EPSILON = 1e-9;

	@Test
	public void downFromLumbridgeCastleLooksAtItsCellar()
	{
		MapViewport ground = MapArea.SURFACE.newViewport();
		ground.centerOn(3210, 3218);
		ground.setZoom(6);
		MapViewport under = MapArea.UNDERGROUND.newViewport();
		under.follow(ground, MapArea.UNDERGROUND_SHIFT);
		MapViewport.View view = under.view(800, 600);
		// the cellar under the castle, 3210, 9618
		assertEquals(400, view.screenX(3210.5), EPSILON);
		assertEquals(300, view.screenY(9618.5), EPSILON);
		assertEquals(6, view.zoom, EPSILON);
	}

	@Test
	public void onlyADungeonUnderTheGroundLeadsBackUp()
	{
		// Lumbridge Castle's cellar lies under the castle
		org.junit.Assert.assertTrue(MapArea.underTheGround(3210.5, 9618.5));
		// Zanaris (2400, 4440) is under nothing
		org.junit.Assert.assertFalse(MapArea.underTheGround(2400.5, 4440.5));
		// a surface tile is not underground at all
		org.junit.Assert.assertFalse(MapArea.underTheGround(3210.5, 3218.5));
	}

	@Test
	public void theCenteredTileIsInTheMiddleOfTheScreen()
	{
		MapViewport viewport = new MapViewport(0, 0, 1 << 14, 1 << 14);
		viewport.centerOn(3222, 3218);
		viewport.setZoom(4);
		MapViewport.View view = viewport.view(800, 600);
		assertEquals(400, view.screenX(3222.5), EPSILON);
		assertEquals(300, view.screenY(3218.5), EPSILON);
		// north is up: a tile further north is higher on screen
		assertEquals(300 - 4, view.screenY(3219.5), EPSILON);
		assertEquals(400 + 4, view.screenX(3223.5), EPSILON);
	}

	@Test
	public void screenAndWorldConvertBothWays()
	{
		MapViewport viewport = new MapViewport(0, 0, 1 << 14, 1 << 14);
		viewport.centerOn(1000, 2000);
		viewport.setZoom(2.5);
		MapViewport.View view = viewport.view(1024, 768);
		for (double x : new double[]{0, 13.25, 511, 1023})
		{
			assertEquals(x, view.screenX(view.worldX(x)), EPSILON);
			assertEquals(x, view.screenY(view.worldY(x)), EPSILON);
		}
	}

	@Test
	public void draggingMovesTheMapWithTheMouse()
	{
		MapViewport viewport = new MapViewport(0, 0, 1 << 14, 1 << 14);
		viewport.centerOn(3000, 3000);
		viewport.setZoom(2);
		MapViewport.View before = viewport.view(800, 600);
		double wx = before.worldX(100);
		double wy = before.worldY(100);
		viewport.drag(30, -20);
		MapViewport.View after = viewport.view(800, 600);
		// the world point that was under the mouse is still under it
		assertEquals(130, after.screenX(wx), EPSILON);
		assertEquals(80, after.screenY(wy), EPSILON);
	}

	@Test
	public void zoomKeepsThePointUnderTheMouseStill()
	{
		MapViewport viewport = new MapViewport(0, 0, 1 << 14, 1 << 14);
		viewport.centerOn(3200, 3200);
		viewport.setZoom(1);
		MapViewport.View before = viewport.view(800, 600);
		double wx = before.worldX(650);
		double wy = before.worldY(120);
		viewport.zoomAt(3, 650, 120, 800, 600);
		MapViewport.View after = viewport.view(800, 600);
		assertEquals(3, after.zoom, EPSILON);
		assertEquals(650, after.screenX(wx), EPSILON);
		assertEquals(120, after.screenY(wy), EPSILON);
	}

	@Test
	public void zoomStaysWithinItsLimits()
	{
		MapViewport viewport = new MapViewport(0, 0, 1 << 14, 1 << 14);
		viewport.setZoom(1000);
		assertEquals(MapViewport.MAX_ZOOM, viewport.view(1, 1).zoom, EPSILON);
		viewport.zoomAt(1e-6, 0, 0, 1, 1);
		assertEquals(MapViewport.MIN_ZOOM, viewport.view(1, 1).zoom, EPSILON);
	}

	@Test
	public void zoomIsNamedInWholeLevels()
	{
		// owner, 2026-11-11: whole levels, no fractions; 22 of them, the last one notch closer than before
		assertEquals(MapViewport.MIN_ZOOM, MapViewport.zoomOf(1), EPSILON);
		assertEquals(24, MapViewport.zoomOf(21), 1e-6);
		assertTrue(MapViewport.MAX_ZOOM > 24 && MapViewport.MAX_ZOOM < 31);
		for (int level = 1; level <= MapViewport.LEVELS; level++)
		{
			assertEquals(level, MapViewport.levelOf(MapViewport.zoomOf(level)));
		}
		// a setting out of range is kept within the levels there are
		assertEquals(MapViewport.zoomOf(1), MapViewport.zoomOf(-5), EPSILON);
		assertEquals(MapViewport.MAX_ZOOM, MapViewport.zoomOf(99), EPSILON);
		// the map opens at level 13, and monsters and ground items show from 16: further in than it opens
		assertEquals(13, MapViewport.levelOf(4));
		assertTrue(SpawnMarks.ZOOM > 4);
		// the defaults sit where the fixed values were, within a few percent
		assertEquals(1.25, MapViewport.zoomOf(8), 0.07);
		assertEquals(0.75, MapViewport.zoomOf(6), 0.04);
		assertEquals(2.5, MapViewport.zoomOf(11), 0.1);
	}

	@Test
	public void aSettingSwitchesWhereTheBarStartsSayingItsLevel()
	{
		// owner, 2026-11-11: scrolling in from far out, a notch reached 7.1 pixels a tile, which the bar calls
		// "Zoom 16"; monsters set to show from 16 stayed hidden there until "Zoom 17" (they switched at 16's own zoom)
		assertEquals(16, MapViewport.levelOf(MapViewport.MIN_ZOOM * Math.pow(MapInput.WHEEL_STEP, 15)));
		assertTrue(MapViewport.MIN_ZOOM * Math.pow(MapInput.WHEEL_STEP, 15) >= MapViewport.fromLevel(16));
		for (int level = 2; level <= MapViewport.LEVELS; level++)
		{
			double from = MapViewport.fromLevel(level);
			assertEquals(level, MapViewport.levelOf(from * 1.000001));
			assertEquals(level - 1, MapViewport.levelOf(from * 0.999999));
			assertTrue(from < MapViewport.zoomOf(level));
		}
		// level 1 is every zoom there is
		assertTrue(MapViewport.fromLevel(1) < MapViewport.MIN_ZOOM);
	}

	@Test
	public void monstersAndItemsNeverShowFurtherOutThanTheirFurthestLevel() throws Exception
	{
		// the stress test, 2026-11-15: set to 1, every paint of the map zoomed out drew every mark of the floor
		double[] before = {MapIcons.ICON_ZOOM, SpawnMarks.ZOOM, MapLabels.TOWN_ZOOM, MapLabels.PLACE_ZOOM,
			MapLabels.KINGDOM_ZOOM_MAX, MapPainter.WILDERNESS_ZOOM};
		try
		{
			for (int saved : new int[]{1, SpawnMarks.MIN_LEVEL - 1, SpawnMarks.MIN_LEVEL})
			{
				MapViewport.apply(new AdvancedMapConfig()
				{
					@Override
					public int zoomSpawns()
					{
						return saved;
					}
				});
				assertEquals(MapViewport.fromLevel(SpawnMarks.MIN_LEVEL), SpawnMarks.ZOOM, 0);
			}
			MapViewport.apply(new AdvancedMapConfig()
			{
			});
			assertEquals("the default, closer in, is as set", MapViewport.fromLevel(16), SpawnMarks.ZOOM, 0);
			// and the setting's own box goes no further out, nor starts there
			String config = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(
				"src/main/java/com/advancedmap/AdvancedMapConfig.java")), java.nio.charset.StandardCharsets.UTF_8);
			assertTrue(config.contains("@Range(min = SpawnMarks.MIN_LEVEL, max = MapViewport.LEVELS)"
				+ "\n\t@ConfigItem(keyName = \"zoomSpawns\""));
			assertTrue(SpawnMarks.MIN_LEVEL > 1 && SpawnMarks.MIN_LEVEL <= 16);
		}
		finally
		{
			MapIcons.ICON_ZOOM = before[0];
			SpawnMarks.ZOOM = before[1];
			MapLabels.TOWN_ZOOM = before[2];
			MapLabels.PLACE_ZOOM = before[3];
			MapLabels.KINGDOM_ZOOM_MAX = before[4];
			MapPainter.WILDERNESS_ZOOM = before[5];
		}
	}
}

/*
 * SPDX-License-Identifier: BSD-2-Clause
 * Copyright (c) 2026, Brettgod1355 <github.com/Brettgod1355>
 * See LICENSE for redistribution conditions and disclaimer.
 */
package com.advancedmap;

import com.advancedmap.cache.Location;
import com.advancedmap.cache.MapImageRenderer;
import com.advancedmap.cache.MapLoader;
import com.advancedmap.cache.MapSource;
import com.advancedmap.cache.MapSprite;
import com.advancedmap.cache.ObjectDefinition;
import com.advancedmap.cache.OverlayDefinition;
import com.advancedmap.cache.Position;
import com.advancedmap.cache.Region;
import com.advancedmap.cache.UnderlayDefinition;
import com.advancedmap.cache.UnderlayLoader;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.HashMap;
import java.util.Map;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

/**
 * The renderer on a made-up region. Its output on real game data was compared with RuneLite's own MapImageDumper
 * on a 5x5 region area around Lumbridge: equal apart from the inter-map link icons, which Advanced Map leaves out
 * for now. Since then a scenery picture cut by a region's left or top edge is drawn from the cut on, which
 * MapImageDumper does not do.
 */
public class MapImageRendererTest
{
	private static final int GRASS = 0x4C7A2B;

	/** A region whose surface is one underlay everywhere and whose upper planes are empty. */
	private static byte[] flatTerrain()
	{
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		for (int z = 0; z < Region.Z; z++)
		{
			for (int i = 0; i < Region.X * Region.Y; i++)
			{
				if (z == 0)
				{
					// attribute 82: underlay 1
					out.write(0);
					out.write(82);
				}
				out.write(0);
				out.write(0);
			}
		}
		return out.toByteArray();
	}

	private static final class FlatSource implements MapSource
	{
		final Region region = flat(new Region(50, 50));
		/** The flat regions around it that a test asked for, by region id. */
		final Map<Integer, Region> beside = new HashMap<>();
		/** The objects a test places, by id, and the picture of the map scenery. */
		final Map<Integer, ObjectDefinition> objects = new HashMap<>();
		MapSprite scenery;
		final UnderlayDefinition grass = new UnderlayLoader().load(0,
			new byte[]{1, (byte) (GRASS >> 16), (byte) (GRASS >> 8), (byte) GRASS, 0});

		private static Region flat(Region region)
		{
			region.loadTerrain(new MapLoader().load(region.getRegionX(), region.getRegionY(), flatTerrain()));
			return region;
		}

		Region beside(int regionX, int regionY)
		{
			return beside.computeIfAbsent(regionX << 8 | regionY, id -> flat(new Region(regionX, regionY)));
		}

		@Override
		public Region region(int regionX, int regionY)
		{
			return regionX == 50 && regionY == 50 ? region : beside.get(regionX << 8 | regionY);
		}

		@Override
		public UnderlayDefinition underlay(int id)
		{
			return grass;
		}

		@Override
		public OverlayDefinition overlay(int id)
		{
			throw new AssertionError("no overlays here");
		}

		@Override
		public ObjectDefinition object(int id)
		{
			ObjectDefinition object = objects.get(id);
			if (object == null)
			{
				throw new AssertionError("no object " + id + " here");
			}
			return object;
		}

		@Override
		public int textureColor(int textureId)
		{
			return 0;
		}

		@Override
		public MapSprite mapScene(int index)
		{
			return scenery;
		}

		@Override
		public MapSprite areaIcon(int areaId)
		{
			return null;
		}
	}

	@Test
	public void aFlatRegionIsOneGroundColorAtFourPixelsPerTile()
	{
		FlatSource source = new FlatSource();
		BufferedImage image = new MapImageRenderer(source).drawRegion(source.region, 0);
		assertEquals(64 * MapImageRenderer.MAP_SCALE, image.getWidth());
		assertEquals(64 * MapImageRenderer.MAP_SCALE, image.getHeight());
		int color = image.getRGB(0, 0);
		assertNotEquals("the ground is drawn", 0xFF000000, color);
		for (int y = 0; y < image.getHeight(); y += 7)
		{
			for (int x = 0; x < image.getWidth(); x += 7)
			{
				assertEquals(color, image.getRGB(x, y));
			}
		}
	}

	@Test
	public void aSceneryPictureCutByARegionsEdgeGoesOnInTheNextRegion()
	{
		// a tree on a region's corner tile: its picture, 8 by 8 and so two tiles wide, reaches into the regions east,
		// south and south-east of it. Every pixel of the picture says its own column and row
		FlatSource source = new FlatSource();
		int[] pixels = new int[64];
		for (int i = 0; i < 64; i++)
		{
			pixels[i] = (i % 8 + 1) << 16 | (i / 8 + 1) << 8 | 0x55;
		}
		source.scenery = new MapSprite(8, 8, pixels);
		ObjectDefinition tree = new ObjectDefinition();
		tree.setMapSceneID(0);
		source.objects.put(1, tree);
		place(source.region, 1, 10, 63, 0, 0);
		MapImageRenderer renderer = new MapImageRenderer(source);
		// the tree's picture starts at 252, 252 of its own region's picture and 4 pixels before the other three's:
		// each has its own part of it
		assertSceneryAt(renderer.drawRegion(source.region, 0), 252, 252, pixels);
		assertSceneryAt(renderer.drawRegion(source.beside(51, 50), 0), -4, 252, pixels);
		assertSceneryAt(renderer.drawRegion(source.beside(50, 49), 0), 252, -4, pixels);
		assertSceneryAt(renderer.drawRegion(source.beside(51, 49), 0), -4, -4, pixels);
	}

	/** Places an object of a type (0 a straight wall, 10 scenery) on a tile of a region's floor. */
	private static void place(Region region, int id, int type, int x, int y, int floor)
	{
		region.getLocations().add(new Location(id, type, 0,
			new Position(region.getBaseX() + x, region.getBaseY() + y, floor)));
	}

	/** What of an 8 by 8 picture placed at x, y falls inside a region's picture is that part of it. */
	private static void assertSceneryAt(BufferedImage image, int x, int y, int[] pixels)
	{
		for (int row = Math.max(0, -y); row < 8 && y + row < image.getHeight(); row++)
		{
			for (int column = Math.max(0, -x); column < 8 && x + column < image.getWidth(); column++)
			{
				assertEquals("the picture's column " + column + ", row " + row + " at " + (x + column) + ", " + (y + row),
					Integer.toHexString(0xFF000000 | pixels[row * 8 + column]),
					Integer.toHexString(image.getRGB(x + column, y + row)));
			}
		}
	}

	@Test
	public void shrinkingAveragesEachSquare()
	{
		BufferedImage image = new BufferedImage(4, 2, BufferedImage.TYPE_INT_RGB);
		image.setRGB(0, 0, 0x000000);
		image.setRGB(1, 0, 0xFFFFFF);
		image.setRGB(0, 1, 0x000000);
		image.setRGB(1, 1, 0xFFFFFF);
		for (int y = 0; y < 2; y++)
		{
			for (int x = 2; x < 4; x++)
			{
				image.setRGB(x, y, 0x204060);
			}
		}
		BufferedImage small = RegionImages.shrink(image, 2);
		assertEquals(2, small.getWidth());
		assertEquals(1, small.getHeight());
		assertEquals(0x7F7F7F, small.getRGB(0, 0) & 0xFFFFFF);
		assertEquals(0x204060, small.getRGB(1, 0) & 0xFFFFFF);
	}
}

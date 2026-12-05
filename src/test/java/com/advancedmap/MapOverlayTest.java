/*
 * SPDX-License-Identifier: BSD-2-Clause
 * Copyright (c) 2026, Brettgod1355 <github.com/Brettgod1355>
 * See LICENSE for redistribution conditions and disclaimer.
 */
package com.advancedmap;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import net.runelite.api.coords.WorldPoint;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class MapOverlayTest
{
	/** A plugin with the map open over the game, maximized, the pointer off it and nothing arriving. */
	private static final class OpenMap extends AdvancedMapPlugin
	{
		private final GameBox box = new GameBox(null, true);
		private final MapViewport viewport = new MapViewport(0, 0, 1 << 14, 1 << 14);
		private final MapSettings settings = MapPainterTest.settings(RoutingPlugin.NONE);
		/** How often the map was painted: each paint asks for the view once. */
		private int paints;

		@Override
		boolean isMapOpen()
		{
			return true;
		}

		@Override
		GameBox gameBox()
		{
			return box;
		}

		@Override
		java.awt.Point gameMouse()
		{
			return null;
		}

		@Override
		int touches()
		{
			return 0;
		}

		@Override
		int changes()
		{
			return 0;
		}

		@Override
		MapViewport viewport()
		{
			paints++;
			return viewport;
		}

		@Override
		MapArea area()
		{
			return MapArea.SURFACE;
		}

		@Override
		int plane()
		{
			return 0;
		}

		@Override
		WorldPoint playerLocation()
		{
			return null;
		}

		@Override
		MapSettings settings()
		{
			return settings;
		}

		@Override
		Progress progress()
		{
			return Progress.NONE;
		}

		@Override
		MapPainter.Selection selection()
		{
			return null;
		}

		@Override
		WorldPoint takePictureMark()
		{
			return null;
		}
	}

	/** One of the game's frames: what the overlay puts on a magenta view. */
	private static BufferedImage frame(MapOverlay overlay)
	{
		BufferedImage canvas = new BufferedImage(1100, 700, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = canvas.createGraphics();
		g.setColor(Color.MAGENTA);
		g.fillRect(0, 0, canvas.getWidth(), canvas.getHeight());
		overlay.render(g);
		g.dispose();
		return canvas;
	}

	private static int differing(BufferedImage a, BufferedImage b)
	{
		int count = 0;
		for (int y = 0; y < a.getHeight(); y++)
		{
			for (int x = 0; x < a.getWidth(); x++)
			{
				if (a.getRGB(x, y) != b.getRGB(x, y))
				{
					count++;
				}
			}
		}
		return count;
	}

	@Test
	public void aViewOfAnotherSizeIsPaintedAtOnce()
	{
		// the side panel opened or the client's window sized, the pointer off the map: the picture kept from the last
		// paint was copied at the new size until the clock's 250 ms came round, with a black strip where the view had
		// grown and the buttons at the right cut off where it had shrunk
		int[] size = {1000, 600};
		OpenMap plugin = new OpenMap();
		MapOverlay overlay = new MapOverlay(() -> size[0], () -> size[1], plugin,
			MapPainterTest.blankPainter(new MapIcons()));
		frame(overlay);
		for (int width : new int[]{1020, 900})
		{
			// inside the picture's 256 pixel step both times: no new picture forces the paint
			size[0] = width;
			long start = System.nanoTime();
			BufferedImage shown = frame(overlay);
			int paints = plugin.paints;
			BufferedImage still = frame(overlay);
			boolean inTime = System.nanoTime() - start < RedrawClock.SLOW_NANOS;
			BufferedImage fresh = frame(new MapOverlay(() -> size[0], () -> size[1], new OpenMap(),
				MapPainterTest.blankPainter(new MapIcons())));
			assertEquals("pixels unlike a map just painted at " + width + " wide", 0, differing(shown, fresh));
			assertEquals(0, differing(still, fresh));
			// and a view that keeps its size still waits for the clock (told only when this got here in time)
			if (inTime)
			{
				assertEquals("a frame of the same size paints nothing", paints, plugin.paints);
			}
		}
	}

	@Test
	public void thePictureGrowsInStepsAndNeverShrinks()
	{
		assertEquals(new Dimension(768, 512), MapOverlay.frameSize(null, 700, 500));
		BufferedImage frame = new BufferedImage(768, 512, BufferedImage.TYPE_INT_RGB);
		// the box dragged a pixel bigger or smaller, frame after frame: the picture there still fits
		assertNull(MapOverlay.frameSize(frame, 701, 500));
		assertNull(MapOverlay.frameSize(frame, 768, 512));
		assertNull(MapOverlay.frameSize(frame, 520, 320));
		// past the picture's edge: a step bigger in that direction only
		assertEquals(new Dimension(1024, 512), MapOverlay.frameSize(frame, 769, 500));
		assertEquals(new Dimension(768, 768), MapOverlay.frameSize(frame, 600, 513));
	}
}

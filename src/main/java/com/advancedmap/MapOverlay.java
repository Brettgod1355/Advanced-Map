/*
 * SPDX-License-Identifier: BSD-2-Clause
 * Copyright (c) 2026, Brettgod1355 <github.com/Brettgod1355>
 * See LICENSE for redistribution conditions and disclaimer.
 */
package com.advancedmap;

import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.function.IntSupplier;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

/**
 * The map over the game view, in its box ({@link GameBox}: moved and sized by its frame, or maximized over the whole
 * view), while it is open there rather than in its own window. The map is drawn into a picture that each of the
 * game's frames copies: drawn again when the view changes size or {@link RedrawClock} says (at once after input or an
 * arrival, a steady rate while the pointer moves, else a slow heartbeat)
 * (as the pop-out window is), not for every one of the game's hundreds of frames a second.
 */
class MapOverlay extends Overlay
{
	/** How often the map is drawn again while nothing is done to it: regions drawn meanwhile, the player moving. */
	private final RedrawClock clock = new RedrawClock();

	private final IntSupplier viewWidth;
	private final IntSupplier viewHeight;
	private final AdvancedMapPlugin plugin;
	private final MapPainter painter;
	private BufferedImage frame;
	/** Where the map was when the picture was last painted: a view of another size is painted at once. */
	private Rectangle painted;

	MapOverlay(IntSupplier viewWidth, IntSupplier viewHeight, AdvancedMapPlugin plugin, MapPainter painter)
	{
		// the plugin this overlay is: RuneLite opens the plugin's settings page for it (the menu's Settings entry)
		super(plugin);
		this.viewWidth = viewWidth;
		this.viewHeight = viewHeight;
		this.plugin = plugin;
		this.painter = painter;
		setPosition(OverlayPosition.DYNAMIC);
		// above everything the game draws, its mouse-over text too: the map takes the mouse while open, so the game's
		// text would stay stuck on whatever was under the cursor when the map opened ("Bank Grand Exchange booth")
		setLayer(OverlayLayer.ALWAYS_ON_TOP);
		setPriority(PRIORITY_HIGHEST);
		setMovable(false);
		setSnappable(false);
		setResizable(false);
	}

	/** The picture is kept in steps of this many pixels, so sizing the box does not make a new one every frame. */
	static final int FRAME_STEP = 256;

	/**
	 * The size to make the picture for a map of {@code width} x {@code height}, or null when the one there fits: the
	 * picture only grows, in steps, since the box is sized by dragging and a new picture every frame of that cost a
	 * few megabytes each.
	 */
	static Dimension frameSize(BufferedImage frame, int width, int height)
	{
		if (frame != null && frame.getWidth() >= width && frame.getHeight() >= height)
		{
			return null;
		}
		int w = Math.max(frame == null ? 0 : frame.getWidth(), (width + FRAME_STEP - 1) / FRAME_STEP * FRAME_STEP);
		int h = Math.max(frame == null ? 0 : frame.getHeight(), (height + FRAME_STEP - 1) / FRAME_STEP * FRAME_STEP);
		return new Dimension(w, h);
	}

	/**
	 * Lets the picture go now. Client thread. {@link #render} does the same when the map is closed, but RuneLite draws
	 * no overlay while the client is not logged in, so a map closed by logging out would otherwise hold its last
	 * picture (up to a few megabytes) until the next login.
	 */
	void forget()
	{
		frame = null;
	}

	@Override
	public Dimension render(Graphics2D g)
	{
		if (!plugin.isMapOpen())
		{
			// the picture is not kept while the map is closed
			frame = null;
			plugin.drawClueIcon(g);
			return null;
		}
		int width = viewWidth.getAsInt();
		int height = viewHeight.getAsInt();
		if (width <= 0 || height <= 0)
		{
			return null;
		}
		// the map in its box (the whole view when maximized); the game goes on around it
		GameBox box = plugin.gameBox();
		Rectangle map = box.map(width, height);
		// the mouse as the map's input last saw it: the game's own position stands still while the box has it
		java.awt.Point canvasMouse = plugin.gameMouse();
		java.awt.Point mouse = canvasMouse == null || !map.contains(canvasMouse) ? null
			: new java.awt.Point(canvasMouse.x - map.x, canvasMouse.y - map.y);
		long now = System.nanoTime();
		int touches = plugin.touches();
		int changes = plugin.changes();
		Dimension bigger = frameSize(frame, map.width, map.height);
		if (bigger != null || !map.equals(painted) || clock.due(touches, changes, mouse, now))
		{
			if (bigger != null)
			{
				frame = new BufferedImage(bigger.width, bigger.height, BufferedImage.TYPE_INT_RGB);
			}
			Graphics2D into = frame.createGraphics();
			try
			{
				// the same font and smoothing RuneLite gives its overlays
				into.setRenderingHints(g.getRenderingHints());
				into.setFont(g.getFont());
				// the map takes the picture's top left corner; the rest is never shown
				into.clipRect(0, 0, map.width, map.height);
				painter.paint(into, plugin.viewport().view(map.width, map.height), plugin.area(), plugin.plane(),
					plugin.playerLocation(), mouse, false, plugin.settings(), plugin.progress(), plugin.selection());
			}
			finally
			{
				into.dispose();
			}
			clock.painted(touches, changes, now);
			painted = map;
		}
		var mark = plugin.takePictureMark();
		if (mark != null)
		{
			plugin.copyPicture(painter.picture(g, plugin.viewport().view(map.width, map.height), plugin.area(),
				plugin.plane(), plugin.playerLocation(), false, plugin.settings(), plugin.progress(), mark));
		}
		g.drawImage(frame, map.x, map.y, map.x + map.width, map.y + map.height, 0, 0, map.width, map.height, null);
		box.draw(g, width, height);
		// no size claimed: RuneLite would make the whole view this overlay's, and Shift+right-click on the game beside
		// the box would offer to move it
		return null;
	}
}

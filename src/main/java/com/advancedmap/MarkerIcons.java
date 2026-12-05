/*
 * SPDX-License-Identifier: BSD-2-Clause
 * Copyright (c) 2026, Brettgod1355 <github.com/Brettgod1355>
 * See LICENSE for redistribution conditions and disclaimer.
 */
package com.advancedmap;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.Stroke;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;

/**
 * The pictures a player's own marker can have, drawn in code (no game or wiki artwork): each a shape filled with the
 * marker's color and outlined dark, so it stands out on any part of the map.
 */
final class MarkerIcons
{
	enum Design
	{
		PIN("Pin"),
		FLAG("Flag"),
		STAR("Star"),
		HEART("Heart"),
		SKULL("Skull"),
		DIAMOND("Diamond"),
		TARGET("Target"),
		HOUSE("House"),
		SWORDS("Swords"),
		CHEST("Chest"),
		QUESTION("Question"),
		EXCLAMATION("Alert"),
		BOAT("Boat");

		final String label;

		Design(String label)
		{
			this.label = label;
		}

		static Design of(int ordinal)
		{
			Design[] all = values();
			return ordinal >= 0 && ordinal < all.length ? all[ordinal] : PIN;
		}
	}

	/** The colors a marker can have; the first is the default. */
	static final Color[] COLORS = {
		new Color(0xE8423A), new Color(0xF28C28), new Color(0xF2D13A), new Color(0x4CC255), new Color(0x3CC8D8),
		new Color(0x3F7FE8), new Color(0x9B5CE6), new Color(0xEC6FB3), new Color(0xF2F2F2)
	};

	private static final Color OUTLINE = new Color(0x1A1A1A);
	private static final Color DARK = new Color(0, 0, 0, 150);

	private MarkerIcons()
	{
	}

	static Color color(int index)
	{
		return COLORS[index >= 0 && index < COLORS.length ? index : 0];
	}

	/** Draws a marker's picture in the square of side {@code size} at {@code x}, {@code y} (its top left). */
	static void draw(Graphics2D g, Design design, Color color, double x, double y, double size)
	{
		Object antialiasing = g.getRenderingHint(RenderingHints.KEY_ANTIALIASING);
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		Stroke stroke = g.getStroke();
		Font font = g.getFont();
		double s = size / 16.0;
		Shaped kept = shaped(design, size);
		g.translate(x, y);
		g.setColor(color);
		g.fill(kept.shape);
		g.setStroke(kept.outline);
		g.setColor(OUTLINE);
		g.draw(kept.shape);
		g.translate(-x, -y);
		details(g, design, x, y, s);
		g.setStroke(stroke);
		g.setFont(font);
		if (antialiasing != null)
		{
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, antialiasing);
		}
	}

	/** A design's outline and its stroke at one size, made once: fills and strokes are cheap, the unions are not. */
	private static final class Shaped
	{
		final Shape shape;
		final Stroke outline;

		Shaped(Shape shape, Stroke outline)
		{
			this.shape = shape;
			this.outline = outline;
		}
	}

	private static final java.util.Map<Long, Shaped> SHAPED = new java.util.concurrent.ConcurrentHashMap<>();

	/** A design's outline at the origin, at {@code size} pixels, kept: markers are drawn at a few sizes only. */
	private static Shaped shaped(Design design, double size)
	{
		long key = (long) design.ordinal() << 32 | Math.round(size * 100);
		return SHAPED.computeIfAbsent(key, k ->
		{
			double s = size / 16.0;
			return new Shaped(shape(design, s), new BasicStroke((float) Math.max(1, s * 1.2),
				BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		});
	}

	/** A design's outline on a 16-unit grid scaled by {@code s}, its corner at 0, 0. */
	private static Shape shape(Design design, double s)
	{
		switch (design)
		{
			case FLAG:
			{
				Area flag = new Area(new Rectangle2D.Double(3 * s, 1 * s, 1.6 * s, 14 * s));
				Path2D cloth = path(s, 4.6, 1.5, 14, 4.5, 4.6, 8.5);
				flag.add(new Area(cloth));
				return flag;
			}
			case STAR:
				return star(8 * s, 8.4 * s, 7.6 * s, 3.2 * s, 5);
			case HEART:
			{
				Area heart = new Area(new Ellipse2D.Double(1 * s, 2 * s, 7.4 * s, 7.4 * s));
				heart.add(new Area(new Ellipse2D.Double(7.6 * s, 2 * s, 7.4 * s, 7.4 * s)));
				Path2D tip = path(s, 1.4, 7.2, 8, 15, 14.6, 7.2);
				heart.add(new Area(tip));
				return heart;
			}
			case SKULL:
			{
				Area skull = new Area(new Ellipse2D.Double(2 * s, 1 * s, 12 * s, 11 * s));
				skull.add(new Area(new RoundRectangle2D.Double(4.5 * s, 9 * s, 7 * s, 6 * s, 2 * s, 2 * s)));
				return skull;
			}
			case DIAMOND:
			{
				Path2D gem = path(s, 4, 2, 12, 2, 15, 6, 8, 15, 1, 6);
				return gem;
			}
			case TARGET:
				return new Ellipse2D.Double(1 * s, 1 * s, 14 * s, 14 * s);
			case HOUSE:
			{
				Path2D house = path(s, 8, 1, 15, 7.5, 13, 7.5, 13, 15, 3, 15, 3, 7.5, 1, 7.5);
				return house;
			}
			case SWORDS:
			{
				Area swords = new Area(blade(s, false));
				swords.add(new Area(blade(s, true)));
				return swords;
			}
			case CHEST:
				return new RoundRectangle2D.Double(1 * s, 3.5 * s, 14 * s, 11 * s, 3 * s, 3 * s);
			case BOAT:
			{
				// a hull under a mast and its sail
				Path2D hull = path(s, 0.5, 10, 15.5, 10, 12.5, 15, 3.5, 15);
				Area boat = new Area(hull);
				boat.add(new Area(new Rectangle2D.Double(6.6 * s, 1 * s, 1.4 * s, 9 * s)));
				Path2D sail = path(s, 8, 1.5, 14, 8.5, 8, 8.5);
				boat.add(new Area(sail));
				return boat;
			}
			case QUESTION:
			case EXCLAMATION:
				return new Ellipse2D.Double(0.5 * s, 0.5 * s, 15 * s, 15 * s);
			default:
			{
				// a map pin: a round head over a point at the tile
				Area pin = new Area(new Ellipse2D.Double(2.5 * s, 0.5 * s, 11 * s, 11 * s));
				Path2D point = path(s, 3.2, 8, 8, 15.5, 12.8, 8);
				pin.add(new Area(point));
				return pin;
			}
		}
	}

	/** The marks drawn over a design's fill: a pin's hole, a skull's eyes, a target's rings, a chest's lid. */
	private static void details(Graphics2D g, Design design, double x, double y, double s)
	{
		switch (design)
		{
			case PIN:
				g.setColor(DARK);
				g.fill(new Ellipse2D.Double(x + 6 * s, y + 4 * s, 4 * s, 4 * s));
				break;
			case SKULL:
				g.setColor(OUTLINE);
				g.fill(new Ellipse2D.Double(x + 4.3 * s, y + 5 * s, 3 * s, 3.2 * s));
				g.fill(new Ellipse2D.Double(x + 8.7 * s, y + 5 * s, 3 * s, 3.2 * s));
				g.draw(new java.awt.geom.Line2D.Double(x + 7 * s, y + 12 * s, x + 7 * s, y + 15 * s));
				g.draw(new java.awt.geom.Line2D.Double(x + 9 * s, y + 12 * s, x + 9 * s, y + 15 * s));
				break;
			case TARGET:
				g.setColor(OUTLINE);
				g.draw(new Ellipse2D.Double(x + 4.5 * s, y + 4.5 * s, 7 * s, 7 * s));
				g.fill(new Ellipse2D.Double(x + 7 * s, y + 7 * s, 2 * s, 2 * s));
				break;
			case HOUSE:
				g.setColor(OUTLINE);
				g.fill(new Rectangle2D.Double(x + 6.5 * s, y + 10 * s, 3 * s, 5 * s));
				break;
			case CHEST:
				g.setColor(OUTLINE);
				g.draw(new java.awt.geom.Line2D.Double(x + 1 * s, y + 7.5 * s, x + 15 * s, y + 7.5 * s));
				g.fill(new Rectangle2D.Double(x + 7 * s, y + 6.5 * s, 2 * s, 3 * s));
				break;
			case QUESTION:
			case EXCLAMATION:
				g.setColor(OUTLINE);
				g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, (int) Math.round(12 * s)));
				FontMetrics metrics = g.getFontMetrics();
				String mark = design == Design.QUESTION ? "?" : "!";
				g.drawString(mark, (float) (x + 8 * s - metrics.stringWidth(mark) / 2.0),
					(float) (y + 8 * s + (metrics.getAscent() - metrics.getDescent()) / 2.0));
				break;
			default:
				break;
		}
	}

	/** A closed outline through corners given as x, y pairs on the 16-unit grid, scaled by {@code s}. */
	private static Path2D path(double s, double... corners)
	{
		Path2D path = new Path2D.Double();
		path.moveTo(corners[0] * s, corners[1] * s);
		for (int i = 2; i < corners.length; i += 2)
		{
			path.lineTo(corners[i] * s, corners[i + 1] * s);
		}
		path.closePath();
		return path;
	}

	private static Shape blade(double s, boolean mirrored)
	{
		GeneralPath blade = new GeneralPath();
		double[][] points = {{2, 1}, {4, 1}, {13, 10}, {14.5, 9}, {15, 11}, {12.5, 12.5}, {14, 14.5}, {12.5, 15}, {11,
			13}, {9, 15}, {7.5, 14}, {9, 12}, {1, 3}};
		for (int i = 0; i < points.length; i++)
		{
			double px = (mirrored ? 16 - points[i][0] : points[i][0]) * s;
			double py = points[i][1] * s;
			if (i == 0)
			{
				blade.moveTo(px, py);
			}
			else
			{
				blade.lineTo(px, py);
			}
		}
		blade.closePath();
		return blade;
	}

	private static Shape star(double cx, double cy, double outer, double inner, int points)
	{
		Path2D path = new Path2D.Double();
		for (int i = 0; i < points * 2; i++)
		{
			double r = i % 2 == 0 ? outer : inner;
			double angle = Math.PI * i / points - Math.PI / 2;
			double px = cx + Math.cos(angle) * r;
			double py = cy + Math.sin(angle) * r;
			if (i == 0)
			{
				path.moveTo(px, py);
			}
			else
			{
				path.lineTo(px, py);
			}
		}
		path.closePath();
		return path;
	}
}

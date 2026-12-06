/*
 * SPDX-License-Identifier: BSD-2-Clause
 * Copyright (c) 2026, Brettgod1355 <github.com/Brettgod1355>
 * See LICENSE for redistribution conditions and disclaimer.
 */
package com.advancedmap;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import lombok.Value;
import net.runelite.api.Quest;

/**
 * Where a boat can dock and the Sailing level (and quest) it needs, from {@code sailing-docks.tsv}. A dock is placed
 * at the game's map label of its name, and a docking or port icon takes the nearest one; a dock no label of its name
 * leads to has its docking icon's tile in the list and is placed there too.
 */
final class SailingDocks
{
	/** How far a docking icon may lie from its place's label: a label stands in the middle of a town or island. */
	static final int REACH = 250;

	@Value
	static class Dock
	{
		String name;
		int level;
		/** The quest it also needs, or null. */
		Quest quest;
		/** Whether part of that quest is enough: how far is not known. */
		boolean part;
		/** Another need, in words ("Raft or skiff only"); empty when none. */
		String note;
		/** Its docking icon's tile, for a dock the labels alone would not place right (Ardougne has none); else 0. */
		int x;
		int y;
	}

	@Value
	private static class Placed
	{
		Dock dock;
		int x;
		int y;
	}

	private static final List<Dock> DOCKS = DataFiles.read("sailing-docks.tsv", SailingDocks::parse, Collections.emptyList());
	private static volatile List<Placed> placed = Collections.emptyList();

	private SailingDocks()
	{
	}

	static List<Dock> all()
	{
		return DOCKS;
	}

	/** Places each dock at its tile and at the game's labels of its name; called again whenever the labels are read. */
	static void place(List<MapLabels.Label> labels)
	{
		List<Placed> out = new ArrayList<>();
		for (Dock dock : DOCKS)
		{
			// none while no label is read: its tile alone would give a dock to every icon within reach
			if (dock.x > 0 && !labels.isEmpty())
			{
				out.add(new Placed(dock, dock.x, dock.y));
			}
		}
		for (MapLabels.Label label : labels)
		{
			String text = String.join(" ", label.getLines()).trim().toLowerCase(Locale.ROOT);
			for (Dock dock : DOCKS)
			{
				if (dock.name.toLowerCase(Locale.ROOT).equals(text))
				{
					out.add(new Placed(dock, label.getX(), label.getY()));
				}
			}
		}
		placed = Collections.unmodifiableList(out);
	}

	/** The dock placed nearest a docking or port icon, within {@link #REACH} tiles; null when none is. */
	static Dock near(int x, int y)
	{
		Placed best = null;
		long bestDistance = (long) REACH * REACH + 1;
		for (Placed at : placed)
		{
			long dx = at.x - x;
			long dy = at.y - y;
			if (dx * dx + dy * dy < bestDistance)
			{
				best = at;
				bestDistance = dx * dx + dy * dy;
			}
		}
		return best == null ? null : best.dock;
	}

	static List<Dock> parse(InputStream in) throws IOException
	{
		List<Dock> out = new ArrayList<>();
		for (String[] f : DataFiles.rows(in))
		{
			boolean tile = f.length > 5;
			String quest = f.length > 2 ? f[2] : "";
			boolean part = quest.startsWith("Part of ");
			out.add(new Dock(f[0], Integer.parseInt(f[1]), quest(part ? quest.substring(8) : quest), part,
				f.length > 3 ? f[3] : "", tile ? Integer.parseInt(f[4]) : 0, tile ? Integer.parseInt(f[5]) : 0));
		}
		return Collections.unmodifiableList(out);
	}

	private static Quest quest(String name)
	{
		for (Quest quest : Quest.values())
		{
			if (quest.getName().equals(name))
			{
				return quest;
			}
		}
		return null;
	}
}

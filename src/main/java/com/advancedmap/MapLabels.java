/*
 * SPDX-License-Identifier: BSD-2-Clause
 * Copyright (c) 2026, Brettgod1355 <github.com/Brettgod1355>
 * See LICENSE for redistribution conditions and disclaimer.
 */
package com.advancedmap;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import lombok.Value;

/**
 * The place names of the game's own world map, from the kingdoms down to single buildings, in world coordinates.
 * Which show depends on the zoom: kingdoms (and seas) only when far out, then towns, then smaller places close in.
 */
final class MapLabels
{
	/** The game's three label sizes. */
	static final int PLACE = 0;
	static final int TOWN = 1;
	static final int KINGDOM = 2;

	/** Kingdoms show while zoomed further out than this (screen pixels per tile). */
	static volatile double KINGDOM_ZOOM_MAX = 1.25;
	/** Towns show from this zoom in. */
	static volatile double TOWN_ZOOM = 0.75;
	/** Smaller places show from this zoom in. */
	static volatile double PLACE_ZOOM = 2.5;

	@Value
	static class Label
	{
		/** One string per line. */
		List<String> lines;
		int x;
		int y;
		int size;
		Color color;
	}

	/** The colour of the game's place names, for the labels Advanced Map adds (set before they are read). */
	static final Color PLACE_COLOR = Color.WHITE;

	/** How far from a {@code label-names.tsv} row's tile the game's label may be. */
	static final int RENAME_REACH = 16;
	/**
	 * The game's labels Advanced Map names otherwise, from {@code label-names.tsv}: x, y, the game's text, the name
	 * instead ("Lower level" over the Motherlode Mine; owner, 2026-11-07). In a data file, so a rename costs no tokens.
	 */
	private static final List<Rename> RENAMES = new ArrayList<>();

	/** A row of the list, read once: where, the game's text, the lines instead. */
	@Value
	private static class Rename
	{
		int x;
		int y;
		String text;
		List<String> lines;
	}

	/**
	 * Labels Advanced Map adds where the game's map has none: a {@code label-names.tsv} row with no game text (the
	 * random event areas; owner, 2026-11-10). Drawn over the map like the game's, so they show while it builds and on
	 * maps built before them, and found by the search with the others.
	 */
	private static final List<Label> ADDED = new ArrayList<>();

	static
	{
		for (String[] row : DataFiles.rows("label-names.tsv"))
		{
			try
			{
				int x = Integer.parseInt(row[0].trim());
				int y = Integer.parseInt(row[1].trim());
				String text = row[2].trim();
				List<String> lines = Arrays.asList(row[3].trim().split("\\|"));
				if (text.isEmpty())
				{
					ADDED.add(new Label(lines, x, y, PLACE, PLACE_COLOR));
				}
				else
				{
					RENAMES.add(new Rename(x, y, text, lines));
				}
			}
			catch (RuntimeException e)
			{
				// a row that is neither renames and adds nothing: the others keep loading
			}
		}
	}

	private volatile List<Label> labels = Collections.emptyList();

	List<Label> all()
	{
		return labels;
	}

	void set(List<Label> loaded)
	{
		if (loaded.isEmpty())
		{
			// the game's names are not there yet: none of the map's own either, so the next opening reads them again
			// (with the added ones alone the map took the names for read, and showed no town all run)
			labels = Collections.emptyList();
			return;
		}
		List<Label> named = new ArrayList<>(loaded.size() + ADDED.size());
		for (Label label : loaded)
		{
			named.add(renamed(label));
		}
		named.addAll(ADDED);
		labels = Collections.unmodifiableList(named);
	}

	/** True for a label Advanced Map added: a place of its own, not what the places around it are called after. */
	static boolean isAdded(Label label)
	{
		return ADDED.contains(label);
	}

	/** A label as Advanced Map names it: the list's name for the game's text near its tile, "|" breaking lines. */
	static Label renamed(Label label)
	{
		String text = String.join(" ", label.getLines());
		for (Rename rename : RENAMES)
		{
			if (rename.text.equalsIgnoreCase(text) && Math.abs(rename.x - label.getX()) <= RENAME_REACH
				&& Math.abs(rename.y - label.getY()) <= RENAME_REACH)
			{
				return new Label(rename.lines, label.getX(), label.getY(), label.getSize(), label.getColor());
			}
		}
		return label;
	}

	/** True when labels of a size show at a zoom. */
	static boolean shows(int size, double zoom)
	{
		switch (size)
		{
			case KINGDOM:
				return zoom < KINGDOM_ZOOM_MAX;
			case TOWN:
				return zoom >= TOWN_ZOOM;
			default:
				return zoom >= PLACE_ZOOM;
		}
	}
}

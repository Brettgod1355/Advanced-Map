/*
 * SPDX-License-Identifier: BSD-2-Clause
 * Copyright (c) 2026, Brettgod1355 <github.com/Brettgod1355>
 * See LICENSE for redistribution conditions and disclaimer.
 */
package com.advancedmap;

import java.util.HashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import net.runelite.api.Quest;

/**
 * The banks and passages a player has to build or unlock, with what they need, by the object the game switches
 * ({@link Unlock}). Whether the player has unlocked one comes from the game; what it needs is in
 * {@code unlockables.tsv}, checked on the Old School RuneScape Wiki on 2026-10-26 ("Buildable bank chests",
 * "Lumbridge Castle", "Corsair Cove", "Ape Atoll bank"). The icon is gray with a red mark until the player has
 * unlocked it. In a data file, so another costs no tokens (it was an enum until 2026-12-04).
 */
@RequiredArgsConstructor
final class Unlockable
{
	private static final Map<Integer, Unlockable> BY_OBJECT = new HashMap<>();

	static
	{
		// name, icon category, Construction level, Sailing level, quest, materials, note, objects. A row that does
		// not read stops the class loading, as a mistyped constant stopped the build; a test holds every row
		for (String[] f : DataFiles.rows("unlockables.tsv"))
		{
			Unlockable unlockable = new Unlockable(f[0], Integer.parseInt(f[1]), !f[5].isEmpty(), Integer.parseInt(f[2]),
				Integer.parseInt(f[3]), f[4].isEmpty() ? null : Quest.valueOf(f[4]),
				f[5].isEmpty() ? new String[0] : f[5].split(";"), f[6]);
			for (String object : f[7].split(","))
			{
				BY_OBJECT.put(Integer.parseInt(object), unlockable);
			}
		}
	}

	final String label;
	/** The icon category: a bank, or a dungeon entrance. */
	final int category;
	/** True for a bank chest the player builds. */
	final boolean built;
	/** For a built one, the levels it needs; 0 for none. */
	final int construction;
	final int sailing;
	/** A quest it needs (built), or that unlocks it; null for none. */
	final Quest quest;
	/** For a built one, what it is built from, one item each. */
	final String[] materials;
	/** How it comes to be open: built with a hammer and saw, or by which quest. */
	final String note;

	/** The unlockable an object of the game's map is, or null. */
	static Unlockable of(int objectId)
	{
		return BY_OBJECT.get(objectId);
	}
}

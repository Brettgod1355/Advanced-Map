/*
 * SPDX-License-Identifier: BSD-2-Clause
 * Copyright (c) 2026, Brettgod1355 <github.com/Brettgod1355>
 * See LICENSE for redistribution conditions and disclaimer.
 */
package com.advancedmap;

import com.advancedmap.cache.ObjectDefinition;
import com.advancedmap.cache.ObjectLoader;
import java.nio.charset.StandardCharsets;
import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

public class ObjectLoaderTest
{
	@Test
	public void anOpcodeAddedByAGameUpdateEndsTheReadWithWhatWasReadSoFar()
	{
		// name (opcode 2), then an opcode this loader does not know followed by bytes it cannot make sense of: before,
		// each of those bytes was read as another opcode (one warning each) until the buffer ran out
		byte[] name = "Door".getBytes(StandardCharsets.UTF_8);
		byte[] data = new byte[name.length + 8];
		data[0] = 2;
		System.arraycopy(name, 0, data, 1, name.length);
		int at = name.length + 1;
		data[at] = 0;
		data[at + 1] = (byte) 200;
		data[at + 2] = 7;
		data[at + 3] = 7;
		data[at + 4] = 7;
		data[at + 5] = 7;
		data[at + 6] = 7;
		ObjectDefinition def = new ObjectLoader().load(12, data);
		assertEquals(12, def.getId());
		assertEquals("Door", def.getName());
	}

	private static ObjectDefinition load(int... bytes)
	{
		byte[] data = new byte[bytes.length];
		for (int i = 0; i < bytes.length; i++)
		{
			data[i] = (byte) bytes[i];
		}
		return new ObjectLoader().load(1, data);
	}

	/**
	 * An object that stands for others by a varbit or varp, in each form the game has used. The newer two (97 and 98,
	 * three-byte ids) were unknown to the loader: by November 2026 every one of the game's 4,884 such objects used
	 * them and none of their forms was read, which is what tells a built or unlocked bank from one that is not.
	 * Each record ends with a map icon (82), read only if what came before it was read in step.
	 */
	@Test
	public void anObjectThatStandsForOthersIsReadInEachFormTheGameHasUsed()
	{
		// 77: varbit 5629, no varp, three forms, 0xFFFF for none
		ObjectDefinition old = load(77, 0x15, 0xFD, 0xFF, 0xFF, 2, 0x75, 0xF7, 0xFF, 0xFF, 0x75, 0xF8, 82, 0, 9, 0);
		assertEquals(5629, old.getVarbitID());
		assertEquals(-1, old.getVarpID());
		assertArrayEquals(new int[]{30199, -1, 30200, -1}, old.getConfigChangeDest());
		assertEquals(9, old.getMapAreaId());
		// 92: varp 150, and the object for any value past the list (kept last)
		ObjectDefinition oldLast = load(92, 0xFF, 0xFF, 0, 150, 0x2C, 0xB9, 0, 0x2C, 0xBA, 82, 0, 9, 0);
		assertEquals(-1, oldLast.getVarbitID());
		assertEquals(150, oldLast.getVarpID());
		assertArrayEquals(new int[]{11450, 11449}, oldLast.getConfigChangeDest());
		assertEquals(9, oldLast.getMapAreaId());
		// 97: the same as 77 with three-byte ids, one of them past 65535, 0xFFFFFF for none
		ObjectDefinition wide = load(97, 0x15, 0xFD, 0xFF, 0xFF, 1, 1, 0, 5, 0xFF, 0xFF, 0xFF, 82, 0, 9, 0);
		assertEquals(5629, wide.getVarbitID());
		assertEquals(-1, wide.getVarpID());
		assertArrayEquals(new int[]{65541, -1, -1}, wide.getConfigChangeDest());
		assertEquals(9, wide.getMapAreaId());
		// 98: the same as 92 with three-byte ids
		ObjectDefinition wideLast = load(98, 0xFF, 0xFF, 0, 150, 1, 0, 6, 0, 1, 0, 5, 82, 0, 9, 0);
		assertEquals(150, wideLast.getVarpID());
		assertArrayEquals(new int[]{65541, 65542}, wideLast.getConfigChangeDest());
		assertEquals(9, wideLast.getMapAreaId());
	}

	/**
	 * What the map has no use for is read past, never kept (2026-11-29): the right number of bytes for each, or
	 * everything after it would be read out of step. Colors (40: two pairs), a sound (78), sounds (79: two), a
	 * sound's fades (93), a size (14), an animation (24) and a switch (62), then the map icon.
	 */
	@Test
	public void whatTheMapDoesNotUseIsReadPastInStep()
	{
		ObjectDefinition def = load(40, 2, 1, 2, 3, 4, 5, 6, 7, 8, 78, 1, 2, 3, 4, 79, 1, 2, 3, 4, 5, 6, 2, 9, 9, 9, 9,
			93, 1, 2, 3, 4, 5, 6, 14, 5, 24, 1, 2, 62, 15, 3, 82, 0, 9, 0);
		assertEquals(9, def.getMapAreaId());
		assertEquals(3, def.getSizeY());
	}

	@Test
	public void theOptionsNothingReadsAreReadPastInStep()
	{
		// a sub-option (100): index, id, text. An option a variable's value shows (101): index, varp, varbit, least
		// and most value, text. A sub-option of that kind (102): index, sub id, varp, varbit, least and most value,
		// text. Each is followed here by the map area, 9, which is read only if the bytes before it were counted right
		assertEquals(9, load(100, 1, 2, 'a', 'b', 0, 82, 0, 9, 0).getMapAreaId());
		assertEquals(9, load(101, 1, 0, 2, 0, 3, 0, 0, 0, 4, 0, 0, 0, 5, 'a', 0, 82, 0, 9, 0).getMapAreaId());
		assertEquals(9, load(102, 1, 0, 2, 0, 3, 0, 4, 0, 0, 0, 5, 0, 0, 0, 6, 'a', 0, 82, 0, 9, 0).getMapAreaId());
		// a plain option is still kept
		ObjectDefinition plain = load(30, 'O', 'p', 'e', 'n', 0, 100, 0, 1, 'x', 0, 82, 0, 9, 0);
		assertEquals("Open", plain.getOps().getOps().get(0).text);
		assertEquals(9, plain.getMapAreaId());
	}

	@Test
	public void anObjectsModelsSayWhetherItIsOrdinaryScenery()
	{
		// with no option to its name, an object counts as a wall or door (1) only when it has models and the first
		// is ordinary scenery (type 10) or they have no types; each form of the models is followed by the map
		// area, 9, which is read only if the models' bytes were counted right
		int[][] solid = {
			{1, 2, 0, 5, 10, 0, 6, 22, 82, 0, 9, 0},
			{5, 2, 0, 5, 0, 6, 82, 0, 9, 0},
			{6, 1, 0, 0, 0, 5, 10, 82, 0, 9, 0},
			{7, 2, 0, 0, 0, 5, 0, 0, 0, 6, 82, 0, 9, 0},
			// a later form replaces an earlier one
			{1, 1, 0, 5, 22, 5, 1, 0, 6, 82, 0, 9, 0}};
		for (int[] bytes : solid)
		{
			assertEquals(1, load(bytes).getWallOrDoor());
			assertEquals(9, load(bytes).getMapAreaId());
		}
		int[][] not = {
			{1, 1, 0, 5, 22, 82, 0, 9, 0},
			{6, 2, 0, 0, 0, 5, 22, 0, 0, 0, 6, 10, 82, 0, 9, 0},
			// no models at all, and a form with none leaves an earlier one standing
			{82, 0, 9, 0},
			{1, 0, 82, 0, 9, 0},
			{5, 1, 0, 5, 1, 1, 0, 6, 22, 82, 0, 9, 0}};
		for (int[] bytes : not)
		{
			assertEquals(0, load(bytes).getWallOrDoor());
			assertEquals(9, load(bytes).getMapAreaId());
		}
		assertEquals(1, load(5, 1, 0, 5, 1, 0, 82, 0, 9, 0).getWallOrDoor());
		// its category (61) and horizontal offset (70) are read past
		assertEquals(9, load(61, 1, 2, 70, 3, 4, 82, 0, 9, 0).getMapAreaId());
	}

	@Test
	public void aNamesSpecialCharactersAndAnObjectsParametersAreReadInStep()
	{
		// bytes 128 to 159 are the game's own characters: a euro sign, '?' where it has none (129), a Y with dots
		assertEquals("\u20ac?\u0178a", load(2, 0x80, 0x81, 0x9F, 'a', 0, 82, 0, 9, 0).getName());
		// parameters (249): three here, a string (kind 1), a long (2) and an int (any other), each after a three-byte
		// id; the map area after them is read only if they were counted right
		assertEquals(9, load(249, 3, 1, 0, 0, 1, 'x', 'y', 0, 2, 0, 0, 2, 1, 2, 3, 4, 5, 6, 7, 8, 0, 0, 0, 3, 1, 2, 3, 4,
			82, 0, 9, 0).getMapAreaId());
		assertEquals(9, load(249, 0, 82, 0, 9, 0).getMapAreaId());
	}
}

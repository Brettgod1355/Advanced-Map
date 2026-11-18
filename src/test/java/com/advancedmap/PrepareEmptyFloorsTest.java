/*
 * SPDX-License-Identifier: BSD-2-Clause
 * Copyright (c) 2026, Brettgod1355 <github.com/Brettgod1355>
 * See LICENSE for redistribution conditions and disclaimer.
 */
package com.advancedmap;

import java.awt.image.BufferedImage;
import java.util.Collections;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.runelite.client.util.Filepath;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Preparing a region's ground floor saves its empty upper floors too, so they are not read again floor by floor. */
public class PrepareEmptyFloorsTest
{
	@Rule
	public TemporaryFolder folder = new TemporaryFolder();

	@Test
	public void preparingTheGroundSavesTheEmptyFloorsAboveItAndTheirPassesReadNothing() throws Exception
	{
		// flat grass: ground only, nothing on the floors above
		RegionImagesCacheTest.Flat flat = new RegionImagesCacheTest.Flat();
		ExecutorService executor = Executors.newSingleThreadExecutor();
		try
		{
			RegionImages images = new RegionImages(flat, executor, new MapIcons());
			MapStore store = MapStore.open(Filepath.Unchecked.getRooted(folder.getRoot().toPath()));
			images.setStore(store);
			int id = 50 << 8 | 50;
			images.prepare(RegionImages.key(0, id));
			int readsForTheGround = flat.draws.get();
			assertTrue(store.has(RegionImages.key(0, id)));
			for (int up = 1; up < RegionImages.PLANES; up++)
			{
				assertTrue("floor " + up + " saved as empty with the ground", store.isEmpty(RegionImages.key(up, id),
					flat.hash));
				assertTrue(images.isAbsent(up, id));
			}
			assertEquals("the ground's pictures and three empty markers", 4, store.count());
			// the preparer's later passes find them saved and read nothing
			for (int up = 1; up < RegionImages.PLANES; up++)
			{
				images.prepare(RegionImages.key(up, id));
			}
			assertEquals(readsForTheGround, flat.draws.get());
		}
		finally
		{
			executor.shutdownNow();
		}
	}

	private static final int ID = 50 << 8 | 50;
	private static final int GROUND = RegionImages.key(0, ID);
	private static final int UPSTAIRS = RegionImages.key(1, ID);
	private static final long OLD = 0x1234;

	/** A region saved before a game update: its ground, and its first and second floors as empty. */
	private MapStore savedWithEmptyFloors() throws Exception
	{
		Filepath root = Filepath.Unchecked.getRooted(folder.getRoot().toPath());
		MapStore before = MapStore.open(root);
		BufferedImage old = new BufferedImage(256, 256, BufferedImage.TYPE_INT_ARGB);
		before.save(GROUND, OLD, old, RegionImages.shrink(RegionImages.shrink(old, 2), 2));
		before.saveEmpty(UPSTAIRS, OLD);
		before.saveEmpty(RegionImages.key(2, ID), OLD);
		// read from disk again, as after a restart
		return MapStore.open(root);
	}

	/** Waits until the render thread has run what it was given, and what that gave it in turn. */
	private static void settle(ExecutorService executor) throws Exception
	{
		for (int i = 0; i < 10; i++)
		{
			executor.submit(() ->
			{
			}).get();
		}
	}

	@Test
	public void aFloorSavedAsEmptyIsBuiltWithTheGroundOnceTheGameHasSomethingOnIt() throws Exception
	{
		// a game update put something on the first floor and left the tables alone, so the preparer does not list the
		// floor: its old marker kept calling it empty until that floor itself was looked at
		RegionImagesCacheTest.Flat flat = new RegionImagesCacheTest.Flat();
		flat.hash = OLD + 1;
		flat.upstairs = true;
		ExecutorService executor = Executors.newSingleThreadExecutor();
		try
		{
			RegionImages images = new RegionImages(flat, executor, new MapIcons());
			MapStore store = savedWithEmptyFloors();
			images.setStore(store);
			assertTrue("not listed by the preparer", store.isCurrent(UPSTAIRS, flat.tablesStamp()));
			assertFalse(images.hasFloor(1, ID));
			// the ground is looked at: shown from disk, checked against the game's data and drawn again
			images.request(0, Collections.singletonList(ID), RegionImages.Level.FULL);
			settle(executor);
			assertEquals("the ground is drawn again", flat.hash, (long) store.savedHash(GROUND));
			assertEquals("and the floor above it is built", flat.hash, (long) store.savedHash(UPSTAIRS));
			assertFalse(store.isEmpty(UPSTAIRS, flat.hash));
			assertTrue("the map knows the floor is there", images.hasFloor(1, ID));
			assertTrue("a floor still empty stays so", store.isEmpty(RegionImages.key(2, ID), flat.hash));
		}
		finally
		{
			executor.shutdownNow();
		}
	}

	/**
	 * A floor the map draws nothing on is no floor: over a cellar the floors above have ground, all of it drawn a floor
	 * lower, and each was saved as a see-through picture and counted. Floor Up from the Lumbridge cellar stepped through
	 * two such floors before the surface. A floor with one pixel drawn on it stays a floor.
	 */
	@Test
	public void aFloorTheMapDrawsNothingOnIsNoFloor() throws Exception
	{
		for (boolean lowered : new boolean[]{true, false})
		{
			RegionImagesCacheTest.Flat flat = new RegionImagesCacheTest.Flat();
			flat.upstairs = true;
			flat.lowered = lowered;
			ExecutorService executor = Executors.newSingleThreadExecutor();
			try
			{
				RegionImages images = new RegionImages(flat, executor, new MapIcons());
				MapStore store = MapStore.open(Filepath.Unchecked.getRooted(folder.newFolder().toPath()));
				images.setStore(store);
				for (int floor = 0; floor < RegionImages.PLANES; floor++)
				{
					images.prepare(RegionImages.key(floor, ID));
				}
				assertTrue(store.has(GROUND));
				assertEquals("drawn a floor lower: saved as empty", lowered, store.isEmpty(UPSTAIRS, flat.hash));
				assertEquals(lowered, images.isAbsent(1, ID));
				assertEquals("and no floor to step onto", !lowered, images.hasFloor(1, ID));
				assertTrue("built once either way", store.isCurrent(UPSTAIRS, flat.tablesStamp()));
				int draws = flat.draws.get();
				images.prepare(UPSTAIRS);
				assertEquals("not drawn again", draws, flat.draws.get());
			}
			finally
			{
				executor.shutdownNow();
			}
		}
	}

	/**
	 * An icon is on the floor its object is drawn on. An object on ground that is drawn a floor lower is drawn there
	 * too, but its icon stayed a floor up: three Agility shortcut icons were left on floors that are no floors.
	 */
	@Test
	public void anIconOnGroundDrawnAFloorLowerIsOnThatFloor()
	{
		RegionImagesCacheTest.Flat flat = new RegionImagesCacheTest.Flat();
		flat.upstairs = true;
		assertEquals(1, RegionImages.floorOf(flat.region(50, 50), 3205, 3210, 1));
		flat.lowered = true;
		assertEquals(0, RegionImages.floorOf(flat.region(51, 50), 3269, 3210, 1));
		assertEquals("the ground is the lowest", 0, RegionImages.floorOf(flat.region(51, 50), 3269, 3210, 0));
		assertEquals("a floor not flagged so keeps its own", 2, RegionImages.floorOf(flat.region(51, 50), 3269, 3210, 2));
	}

	@Test
	public void theBuildAfterATablesChangeBuildsSuchAFloorOnce() throws Exception
	{
		RegionImagesCacheTest.Flat flat = new RegionImagesCacheTest.Flat();
		flat.hash = 7L << 32 | 1;
		flat.upstairs = true;
		ExecutorService executor = Executors.newSingleThreadExecutor();
		try
		{
			RegionImages images = new RegionImages(flat, executor, new MapIcons());
			MapStore store = savedWithEmptyFloors();
			images.setStore(store);
			assertTrue(images.prepare(GROUND));
			settle(executor);
			assertEquals(flat.hash, (long) store.savedHash(UPSTAIRS));
			assertFalse(store.isEmpty(UPSTAIRS, flat.hash));
			assertTrue(store.isEmpty(RegionImages.key(2, ID), flat.hash));
			// the preparer's own pass over the floor finds it built and reads nothing
			int reads = flat.draws.get();
			assertTrue(images.prepare(UPSTAIRS));
			settle(executor);
			assertEquals(reads, flat.draws.get());
		}
		finally
		{
			executor.shutdownNow();
		}
	}
}

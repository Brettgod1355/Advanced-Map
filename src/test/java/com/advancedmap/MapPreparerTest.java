/*
 * SPDX-License-Identifier: BSD-2-Clause
 * Copyright (c) 2026, Brettgod1355 <github.com/Brettgod1355>
 * See LICENSE for redistribution conditions and disclaimer.
 */
package com.advancedmap;

import net.runelite.api.coords.WorldPoint;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class MapPreparerTest
{
	private static final WorldPoint LUMBRIDGE = new WorldPoint(3222, 3218, 0);

	private static long order(int plane, int worldX, int worldY, WorldPoint around)
	{
		return MapPreparer.order(RegionImages.key(plane, (worldX >> 6) << 8 | worldY >> 6), around);
	}

	@Test
	public void nearerRegionsComeFirst()
	{
		long lumbridge = order(0, 3222, 3218, LUMBRIDGE);
		long varrock = order(0, 3213, 3424, LUMBRIDGE);
		long ardougne = order(0, 2662, 3305, LUMBRIDGE);
		assertTrue(lumbridge < varrock && varrock < ardougne);
	}

	@Test
	public void theGroundOfThePlayersMapComesBeforeTheOtherMapAndTheFloors()
	{
		// even the far side of the surface before the nearest dungeon, and every ground before any floor
		long farSurface = order(0, 1300, 3600, LUMBRIDGE);
		long nearDungeon = order(0, 3222, 3218 + 6400, LUMBRIDGE);
		long nearFloor = order(1, 3222, 3218, LUMBRIDGE);
		assertTrue(farSurface < nearDungeon && nearDungeon < nearFloor);
	}

	@Test
	public void underTheSurfaceTheRegionsBelowThePlayerComeFirst()
	{
		// in Lumbridge, the swamp caves under it (about 3200, 9550) before Taverley Dungeon (about 2884, 9800)
		assertTrue(order(0, 3200, 9550, LUMBRIDGE) < order(0, 2884, 9800, LUMBRIDGE));
		// and in a dungeon, the dungeon's map first
		WorldPoint inDungeon = new WorldPoint(3096, 9867, 0);
		assertTrue(order(0, 3096, 9867, inDungeon) < order(0, 3096, 3467, inDungeon));
	}

	@org.junit.Rule
	public org.junit.rules.TemporaryFolder folder = new org.junit.rules.TemporaryFolder();

	@Test
	public void theCountLeavesOutFloorsSavedWithTheirGroundAndKeepsTheOneBeingBuilt() throws Exception
	{
		// two regions of flat ground, nothing above: each ground saves its three empty floors with it
		java.util.concurrent.ExecutorService executor = java.util.concurrent.Executors.newSingleThreadExecutor();
		try
		{
			RegionImagesCacheTest.Flat flat = new RegionImagesCacheTest.Flat();
			RegionImages images = new RegionImages(flat, executor, new MapIcons());
			MapStore store = MapStore.open(net.runelite.client.util.Filepath.Unchecked.getRooted(
				folder.getRoot().toPath()));
			images.setStore(store);
			MapPreparer preparer = new MapPreparer(images, flat, () -> true, () -> LUMBRIDGE);
			java.util.List<Integer> regions = java.util.Arrays.asList(50 << 8 | 50, 51 << 8 | 50);
			int first = preparer.next(store, regions);
			assertEquals(0, RegionImages.plane(first));
			assertEquals("eight floors, the one being built among them", 8, preparer.remaining());
			images.prepare(first);
			preparer.finished(first);
			// its ground and its three empty floors are saved; only the other region's four are left
			assertEquals(4, store.count());
			assertEquals(4, preparer.remaining());
			int last = preparer.next(store, regions);
			images.prepare(last);
			// built, but not yet finished (its data may be missing and it may go back): it still counts
			assertEquals(4, preparer.remaining());
			preparer.finished(last);
			assertEquals(0, preparer.remaining());
			assertEquals(8, store.count());
			assertEquals("nothing left to take", null, preparer.next(store, regions));
			// a floor put back for want of its data counts once, never twice, while it goes back
			preparer.restart();
			java.util.List<Integer> fresh = java.util.Collections.singletonList(52 << 8 | 50);
			int ground = preparer.next(store, fresh);
			assertEquals(4, preparer.remaining());
			preparer.requeue(ground, true);
			assertEquals(4, preparer.remaining());
			preparer.finished(ground);
			assertEquals(4, preparer.remaining());
		}
		finally
		{
			executor.shutdownNow();
		}
	}

	@Test
	public void aMissingMapLinkScriptStillLetsTheRegionsBeBuilt() throws Exception
	{
		// the link script missing (a game update removing it, say) once left every new region "not ready" for good
		// (the PR audit, 2026-11-07): the region is drawn and saved without its link icons
		java.util.concurrent.ExecutorService executor = java.util.concurrent.Executors.newSingleThreadExecutor();
		try
		{
			RegionImagesCacheTest.Flat flat = new RegionImagesCacheTest.Flat();
			flat.regionIds = java.util.Collections.singletonList(50 << 8 | 50);
			flat.linksMissing = true;
			RegionImages images = new RegionImages(flat, executor, new MapIcons());
			MapStore store = MapStore.open(net.runelite.client.util.Filepath.Unchecked.getRooted(
				folder.getRoot().toPath()));
			images.setStore(store);
			MapPreparer preparer = new MapPreparer(images, flat, () -> true, () -> LUMBRIDGE);
			assertTrue(preparer.stepOnce());
			assertTrue("the ground and its empty floors saved", store.count() > 0);
		}
		finally
		{
			executor.shutdownNow();
		}
	}

	@Test
	public void aFloorNotDownloadedYetIsPassedOverAtOnceAndOnlyARunOfThemRests() throws Exception
	{
		// a fresh install spent 266 of its 603 seconds resting a second after each floor not downloaded yet, while the
		// next in the list were there (2026-11-07): it now goes on to the next, and rests only after a run of them
		java.util.concurrent.ExecutorService executor = java.util.concurrent.Executors.newSingleThreadExecutor();
		try
		{
			RegionImagesCacheTest.Flat flat = new RegionImagesCacheTest.Flat();
			flat.regionIds = new java.util.ArrayList<>();
			for (int x = 40; x < 50; x++)
			{
				flat.regionIds.add(x << 8 | 50);
			}
			RegionImages images = new RegionImages(flat, executor, new MapIcons());
			MapStore store = MapStore.open(net.runelite.client.util.Filepath.Unchecked.getRooted(
				folder.getRoot().toPath()));
			images.setStore(store);
			MapPreparer preparer = new MapPreparer(images, flat, () -> true, () -> LUMBRIDGE);
			flat.notReady = true;
			assertFalse(preparer.stepOnce());
			flat.notReady = false;
			assertTrue("the next floor is drawn at once, with no rest", preparer.stepOnce());
			flat.notReady = true;
			for (int i = 0; i < MapPreparer.NOT_READY_RUN; i++)
			{
				assertFalse(preparer.stepOnce());
			}
			flat.notReady = false;
			assertFalse("after a run of them it rests, the download behind", preparer.stepOnce());
		}
		finally
		{
			executor.shutdownNow();
		}
	}

	@Test
	public void unreadableMapDataStopsTheBuildingWithTheListKept() throws Exception
	{
		// a game update changed a format the plugin reads: nothing can be built until the plugin is updated, so the
		// preparer stops with its list whole (the count says what is left), rather than run through it saving nothing
		java.util.concurrent.ExecutorService executor = java.util.concurrent.Executors.newSingleThreadExecutor();
		try
		{
			RegionImagesCacheTest.Flat flat = new RegionImagesCacheTest.Flat();
			flat.regionIds = java.util.Arrays.asList(50 << 8 | 50, 51 << 8 | 50);
			RegionImages images = new RegionImages(flat, executor, new MapIcons());
			MapStore store = MapStore.open(net.runelite.client.util.Filepath.Unchecked.getRooted(
				folder.getRoot().toPath()));
			images.setStore(store);
			MapPreparer preparer = new MapPreparer(images, flat, () -> true, () -> LUMBRIDGE);
			flat.failWith = new MapDataException(new RuntimeException("a changed format"));
			assertFalse(preparer.stepOnce());
			assertTrue(preparer.isHalted());
			assertEquals("eight floors listed, the failed one back among them", 8, preparer.remaining());
			assertEquals(0, store.count());
			assertFalse("resting: nothing is tried for a while", preparer.stepOnce());
			assertEquals(8, preparer.remaining());
			// "Build the map again" (or a plugin that reads the data again) starts afresh
			flat.failWith = null;
			preparer.restart();
			assertFalse(preparer.isHalted());
			assertTrue(preparer.stepOnce());
			assertEquals(4, store.count());
			// any other failure on a floor leaves that floor out and counts it, rather than try it forever
			flat.failWith = new IllegalStateException("one bad region");
			assertTrue(preparer.stepOnce());
			assertEquals(1, preparer.failed());
			assertEquals("the floor is out of the list, not back in it", 3, preparer.remaining());
		}
		finally
		{
			executor.shutdownNow();
		}
	}

	@Test
	public void aFloorThatCouldNotBeSavedIsCountedAsNotBuilt() throws Exception
	{
		// a full disk, or a folder that takes no more writes: a floor drawn but not saved is listed and drawn again every
		// start, so it is counted with those that could not be built, not passed off as part of a map that is ready
		java.util.concurrent.ExecutorService executor = java.util.concurrent.Executors.newSingleThreadExecutor();
		try
		{
			RegionImagesCacheTest.Flat flat = new RegionImagesCacheTest.Flat();
			flat.regionIds = java.util.Arrays.asList(50 << 8 | 50, 51 << 8 | 50);
			RegionImages images = new RegionImages(flat, executor, new MapIcons());
			net.runelite.client.util.Filepath root = net.runelite.client.util.Filepath.Unchecked.getRooted(
				folder.getRoot().toPath());
			MapStore store = MapStore.open(root);
			images.setStore(store);
			MapPreparer preparer = new MapPreparer(images, flat, () -> true, () -> LUMBRIDGE);
			assertTrue(preparer.stepOnce());
			assertEquals("the first region's ground and its three empty floors", 4, store.count());
			assertEquals(0, preparer.failed());
			// nothing can be written any more: the folder is gone
			root.joinSegment("map-v" + MapStore.VERSION).deleteRecursively();
			for (int i = 0; i < 20 && preparer.remaining() != 0; i++)
			{
				preparer.stepOnce();
			}
			assertEquals(0, preparer.remaining());
			assertEquals("the second region's four floors were drawn but not saved", 4, preparer.failed());
			assertEquals(4, store.count());
		}
		finally
		{
			executor.shutdownNow();
		}
	}

	@Test
	public void aRegionTheMapLeavesOutIsNotCountedAsNotBuilt() throws Exception
	{
		// Prifddinas's copy: the game lists the region, the map's source gives nothing for it, and nothing is saved
		java.util.concurrent.ExecutorService executor = java.util.concurrent.Executors.newSingleThreadExecutor();
		try
		{
			RegionImagesCacheTest.Flat flat = new RegionImagesCacheTest.Flat();
			flat.regionIds = java.util.Collections.singletonList(50 << 8 | 50);
			flat.nothing = true;
			RegionImages images = new RegionImages(flat, executor, new MapIcons());
			MapStore store = MapStore.open(net.runelite.client.util.Filepath.Unchecked.getRooted(
				folder.getRoot().toPath()));
			images.setStore(store);
			MapPreparer preparer = new MapPreparer(images, flat, () -> true, () -> LUMBRIDGE);
			for (int i = 0; i < 20 && preparer.remaining() != 0; i++)
			{
				preparer.stepOnce();
			}
			assertEquals(0, preparer.remaining());
			assertEquals(0, store.count());
			assertEquals("the game has nothing there: not a failure", 0, preparer.failed());
		}
		finally
		{
			executor.shutdownNow();
		}
	}

	@Test
	public void aChangeToTheTablesEveryRegionIsDrawnFromListsEverySavedFloorAgain() throws Exception
	{
		java.util.concurrent.ExecutorService executor = java.util.concurrent.Executors.newSingleThreadExecutor();
		try
		{
			RegionImagesCacheTest.Flat flat = new RegionImagesCacheTest.Flat();
			RegionImages images = new RegionImages(flat, executor, new MapIcons());
			MapStore store = MapStore.open(net.runelite.client.util.Filepath.Unchecked.getRooted(
				folder.getRoot().toPath()));
			images.setStore(store);
			java.util.List<Integer> regions = java.util.Arrays.asList(50 << 8 | 50, 51 << 8 | 50);
			MapPreparer first = new MapPreparer(images, flat, () -> true, () -> LUMBRIDGE);
			for (Integer key = first.next(store, regions); key != null; key = first.next(store, regions))
			{
				images.prepare(key);
				first.finished(key);
			}
			assertEquals(8, store.count());
			// a game update changed an overlay: every floor's hash has a new top half, so the next client start lists
			// them all again, and building a ground saves its empty floors above with the new one
			flat.hash = 1L << 32 | 1;
			// the next client start: a fresh picture cache over the same saved map, nothing checked yet this session
			RegionImages fresh = new RegionImages(flat, executor, new MapIcons());
			MapStore reopened = MapStore.open(net.runelite.client.util.Filepath.Unchecked.getRooted(
				folder.getRoot().toPath()));
			fresh.setStore(reopened);
			MapPreparer next = new MapPreparer(fresh, flat, () -> true, () -> LUMBRIDGE);
			int ground = next.next(reopened, regions);
			assertEquals("all eight stale", 8, next.remaining());
			int reads = flat.draws.get();
			fresh.prepare(ground);
			next.finished(ground);
			assertTrue("drawn again from the game's data, not read back from the saved picture", flat.draws.get() > reads);
			assertEquals("saved from the new tables", 1, reopened.savedHash(ground) >>> 32);
			assertEquals("that region's four are current again", 4, next.remaining());
			assertEquals("the same eight files, four of them new", 8, reopened.count());
			store = reopened;
			// a region whose own data changed but the tables did not is not listed: it is built again when looked at
			flat.hash = 1L << 32 | 2;
			MapPreparer later = new MapPreparer(fresh, flat, () -> true, () -> LUMBRIDGE);
			later.next(store, regions);
			assertEquals(4, later.remaining());
		}
		finally
		{
			executor.shutdownNow();
		}
	}
}

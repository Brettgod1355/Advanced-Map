/*
 * SPDX-License-Identifier: BSD-2-Clause
 * Copyright (c) 2026, Brettgod1355 <github.com/Brettgod1355>
 * See LICENSE for redistribution conditions and disclaimer.
 */
package com.advancedmap;

import com.advancedmap.cache.MapSource;
import com.advancedmap.cache.MapSprite;
import com.advancedmap.cache.ObjectDefinition;
import com.advancedmap.cache.OverlayDefinition;
import com.advancedmap.cache.Region;
import com.advancedmap.cache.UnderlayDefinition;
import java.awt.image.BufferedImage;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.AbstractExecutorService;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import net.runelite.client.util.Filepath;
import org.junit.After;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

/**
 * After a restart the saved map shows at once, before the game's data is read; a picture the data no longer matches
 * is drawn again once it has been checked.
 */
public class SavedMapFirstTest
{
	private static final int REGION = 50 << 8 | 50;
	private static final long SAVED = 0x1234L;

	@Rule
	public TemporaryFolder folder = new TemporaryFolder();

	private final ExecutorService executor = Executors.newSingleThreadExecutor();

	@After
	public void stop()
	{
		executor.shutdownNow();
	}

	/** Game data that is not there yet (the client still loading), or there with a fingerprint. */
	private static final class Source implements MapSource
	{
		final boolean ready;
		final long hash;
		/** One region per place: a new one for every tile the renderer asks about took a second of a redraw. */
		private final Map<Integer, Region> regions = new ConcurrentHashMap<>();
		/** How often the game's data was asked for a region: each is a wait for the client thread in the game. */
		final java.util.concurrent.atomic.AtomicInteger reads = new java.util.concurrent.atomic.AtomicInteger();
		/** False while the game's map links are not there to read yet, as in a client's first seconds. */
		volatile boolean links = true;

		Source(boolean ready, long hash)
		{
			this.ready = ready;
			this.hash = hash;
		}

		@Override
		public Region region(int regionX, int regionY)
		{
			if (!ready)
			{
				throw new CacheNotReadyException();
			}
			reads.incrementAndGet();
			return regions.computeIfAbsent(regionX << 8 | regionY, id -> new Region(regionX << 8 | regionY));
		}

		@Override
		public Map<Integer, Integer> mapLinks()
		{
			if (!links)
			{
				throw new CacheNotReadyException();
			}
			return Collections.emptyMap();
		}

		@Override
		public long regionHash(int regionX, int regionY)
		{
			return hash;
		}

		@Override
		public UnderlayDefinition underlay(int id)
		{
			throw new AssertionError("nothing is drawn here");
		}

		@Override
		public OverlayDefinition overlay(int id)
		{
			throw new AssertionError("nothing is drawn here");
		}

		@Override
		public ObjectDefinition object(int id)
		{
			throw new AssertionError("nothing is drawn here");
		}

		@Override
		public int textureColor(int textureId)
		{
			return 0;
		}

		@Override
		public MapSprite mapScene(int index)
		{
			return null;
		}

		@Override
		public MapSprite areaIcon(int areaId)
		{
			return null;
		}
	}

	/** Runs what the render threads are given only when told to, in the order it came. */
	private static final class Manual extends AbstractExecutorService
	{
		final Deque<Runnable> tasks = new ArrayDeque<>();

		@Override
		public void execute(Runnable task)
		{
			tasks.add(task);
		}

		void runOne()
		{
			tasks.remove().run();
		}

		void runAll()
		{
			while (!tasks.isEmpty())
			{
				runOne();
			}
		}

		@Override
		public void shutdown()
		{
		}

		@Override
		public List<Runnable> shutdownNow()
		{
			return Collections.emptyList();
		}

		@Override
		public boolean isShutdown()
		{
			return false;
		}

		@Override
		public boolean isTerminated()
		{
			return false;
		}

		@Override
		public boolean awaitTermination(long timeout, TimeUnit unit)
		{
			return true;
		}
	}

	private RegionImages images(Source source) throws Exception
	{
		MapStore store = MapStore.open(Filepath.Unchecked.getRooted(folder.getRoot().toPath()));
		BufferedImage full = new BufferedImage(256, 256, BufferedImage.TYPE_INT_ARGB);
		full.setRGB(5, 5, 0xFF336699);
		store.save(RegionImages.key(0, REGION), SAVED, full, RegionImages.shrink(RegionImages.shrink(full, 2), 2));
		RegionImages images = new RegionImages(source, executor, new MapIcons());
		// the plugin's tables are read, whatever test ran before this one: a region's icons count as found
		images.setTablesRead(() -> true);
		images.setStore(MapStore.open(Filepath.Unchecked.getRooted(folder.getRoot().toPath())));
		return images;
	}

	private static BufferedImage await(RegionImages images) throws Exception
	{
		for (int i = 0; i < 100; i++)
		{
			images.request(0, Collections.singletonList(REGION), RegionImages.Level.FULL);
			BufferedImage image = images.get(0, REGION, RegionImages.Level.FULL);
			if (image != null)
			{
				return image;
			}
			TimeUnit.MILLISECONDS.sleep(20);
		}
		return null;
	}

	@Test
	public void theSavedPictureShowsBeforeTheGameDataIsRead() throws Exception
	{
		// the client cannot answer yet: before, nothing showed until it could
		BufferedImage image = await(images(new Source(false, 0)));
		assertNotNull("the saved picture shows", image);
		assertEquals(0xFF336699, image.getRGB(5, 5));
	}

	/**
	 * A floor compared with the game's data once is read back from disk without asking for that data again. It was
	 * asked every time: a few milliseconds' wait for the client thread a floor, so the whole surface zoomed out right
	 * after the first build took 5.2 seconds for 1,341 pictures (owner's dev client, 2026-11-29), and 1.9 again for
	 * the 390 a look at the underground had pushed out of memory.
	 */
	@Test
	public void aFloorCheckedThisSessionIsReadBackWithoutAskingTheGameAgain() throws Exception
	{
		Source game = new Source(true, SAVED);
		RegionImages images = images(game);
		// shown from disk, then checked against the game's data behind it
		assertEquals(256, awaitFull(images).getWidth());
		for (int i = 0; i < 100 && game.reads.get() == 0; i++)
		{
			TimeUnit.MILLISECONDS.sleep(20);
		}
		executor.submit(() -> { }).get(10, TimeUnit.SECONDS);
		int reads = game.reads.get();
		assertTrue("the check read the game's data", reads > 0);
		// the map closes: the full-size picture is let go, and asked for again when it opens
		images.trim();
		BufferedImage again = awaitFull(images);
		assertEquals(0xFF336699, again.getRGB(5, 5));
		executor.submit(() -> { }).get(10, TimeUnit.SECONDS);
		assertEquals("read from disk alone", reads, game.reads.get());
	}

	@Test
	public void aFloorCheckedBeforeTheGamesLinksWereThereHasItsIconsFoundOnALaterDraw() throws Exception
	{
		// the CI audit, 2026-12-01: the shortcut above returned the saved picture before the draw that looks for a
		// region's icons again, so one checked in a client's first seconds kept missing its link icons all session
		Source game = new Source(true, SAVED);
		game.links = false;
		RegionImages images = images(game);
		assertEquals(256, awaitFull(images).getWidth());
		for (int i = 0; i < 100 && game.reads.get() == 0; i++)
		{
			TimeUnit.MILLISECONDS.sleep(20);
		}
		executor.submit(() -> { }).get(10, TimeUnit.SECONDS);
		assertFalse("no links yet: its icons are not all found", images.iconsFound(REGION));
		game.links = true;
		images.trim();
		for (int i = 0; i < 200 && !images.iconsFound(REGION); i++)
		{
			await(images);
			TimeUnit.MILLISECONDS.sleep(20);
		}
		assertTrue("found by the next draw", images.iconsFound(REGION));
	}

	/** The full-size picture itself, not a smaller one standing in for it. */
	private static BufferedImage awaitFull(RegionImages images) throws Exception
	{
		for (int i = 0; i < 200; i++)
		{
			BufferedImage image = await(images);
			if (image != null && image.getWidth() == 256)
			{
				return image;
			}
			TimeUnit.MILLISECONDS.sleep(20);
		}
		throw new AssertionError("no full-size picture");
	}

	@Test
	public void aPictureFromOlderGameDataIsDrawnAgainOnceChecked() throws Exception
	{
		RegionImages images = images(new Source(true, SAVED + 1));
		// the saved picture may already be gone by the time it is looked at (the check is quick here); the map keeps
		// asking, as the overlay does each frame, until the picture is the one drawn again
		BufferedImage now = await(images);
		for (int i = 0; i < 100 && (now == null || now.getRGB(5, 5) == 0xFF336699); i++)
		{
			TimeUnit.MILLISECONDS.sleep(20);
			now = await(images);
		}
		assertNotNull(now);
		assertNotEquals("drawn again from the game's data", 0xFF336699, now.getRGB(5, 5));
	}

	@Test
	public void aPictureTheBuildSavedAnewBeforeItsCheckIsSwappedForTheNewOne() throws Exception
	{
		int key = RegionImages.key(0, REGION);
		Filepath root = Filepath.Unchecked.getRooted(folder.getRoot().toPath());
		BufferedImage old = new BufferedImage(256, 256, BufferedImage.TYPE_INT_ARGB);
		old.setRGB(5, 5, 0xFF336699);
		BufferedImage oldSmall = RegionImages.shrink(RegionImages.shrink(old, 2), 2);
		MapStore.open(root).save(key, SAVED, old, oldSmall);
		// a game update changed the tables every region is drawn from: every saved floor is stale, and the background
		// build draws them all again while the map shows the old pictures and checks them one by one
		RegionImagesCacheTest.Flat game = new RegionImagesCacheTest.Flat();
		game.hash = 7L << 32 | 1;
		Manual render = new Manual();
		RegionImages images = new RegionImages(game, render, new MapIcons());
		MapStore store = MapStore.open(root);
		images.setStore(store);
		images.request(0, Collections.singletonList(REGION), RegionImages.Level.FULL);
		render.runOne();
		assertEquals("the saved picture shows", 0xFF336699, images.get(0, REGION, RegionImages.Level.FULL).getRGB(5, 5));
		assertFalse("a waiting check does not hold the build back", images.isBusy());
		// the build reaches the floor before its check does, and saves it from the game's data
		assertTrue(images.prepare(key));
		assertEquals(game.hash, (long) store.savedHash(key));
		render.runAll();
		assertNotEquals("the check swaps the old picture for the new one", 0xFF336699,
			images.get(0, REGION, RegionImages.Level.FULL).getRGB(5, 5));
		assertNotEquals("and the smallest", oldSmall.getRGB(1, 1),
			images.get(0, REGION, RegionImages.Level.SMALL).getRGB(1, 1));
	}

	/** A store that runs something once after the full picture saved from {@link #SAVED} is read, and once before any other read. */
	private static final class Paused extends MapStore
	{
		volatile Runnable afterOld;
		volatile Runnable beforeNew;

		Paused(Filepath folder)
		{
			super(folder);
		}

		@Override
		BufferedImage load(int key, long hash, Kind kind)
		{
			Runnable first = hash == SAVED ? null : beforeNew;
			if (first != null)
			{
				beforeNew = null;
				first.run();
			}
			BufferedImage image = super.load(key, hash, kind);
			Runnable then = hash == SAVED && kind == Kind.FULL ? afterOld : null;
			if (then != null)
			{
				afterOld = null;
				then.run();
			}
			return image;
		}
	}

	@Test
	public void aBiggerSizeReadWhileTheFloorIsCheckedIsNotTheOldPicture() throws Exception
	{
		int key = RegionImages.key(0, REGION);
		BufferedImage old = new BufferedImage(256, 256, BufferedImage.TYPE_INT_ARGB);
		old.setRGB(5, 5, 0xFF336699);
		Paused store = new Paused(Filepath.Unchecked.getRooted(folder.getRoot().toPath()));
		store.save(key, SAVED, old, RegionImages.shrink(RegionImages.shrink(old, 2), 2));
		RegionImagesCacheTest.Flat game = new RegionImagesCacheTest.Flat();
		game.hash = 7L << 32 | 1;
		Manual render = new Manual();
		RegionImages images = new RegionImages(game, render, new MapIcons());
		images.setStore(store);
		// a far view shows the saved small picture and queues the floor's check; the player zooms in before it ran
		images.request(0, Collections.singletonList(REGION), RegionImages.Level.SMALL);
		render.runOne();
		images.request(0, Collections.singletonList(REGION), RegionImages.Level.FULL);
		// one render thread has read the old full picture from disk and not yet put it in memory...
		CountDownLatch read = new CountDownLatch(1);
		CountDownLatch go = new CountDownLatch(1);
		store.afterOld = () ->
		{
			read.countDown();
			try
			{
				go.await(10, TimeUnit.SECONDS);
			}
			catch (InterruptedException e)
			{
				Thread.currentThread().interrupt();
			}
		};
		Thread bigger = new Thread(render.tasks.removeLast());
		bigger.start();
		assertTrue(read.await(10, TimeUnit.SECONDS));
		// ...when the other checks the floor, finds only the small picture in memory, and starts on that size
		store.beforeNew = () ->
		{
			go.countDown();
			try
			{
				bigger.join(10_000);
			}
			catch (InterruptedException e)
			{
				Thread.currentThread().interrupt();
			}
		};
		render.runAll();
		bigger.join(10_000);
		render.runAll();
		assertNotEquals("the full picture is the one from the game's data", 0xFF336699,
			images.get(0, REGION, RegionImages.Level.FULL).getRGB(5, 5));
		assertNotEquals("and the half-size one", RegionImages.shrink(old, 2).getRGB(2, 2),
			images.get(0, REGION, RegionImages.Level.HALF).getRGB(2, 2));
		assertNotEquals("and the smallest", RegionImages.shrink(RegionImages.shrink(old, 2), 2).getRGB(1, 1),
			images.get(0, REGION, RegionImages.Level.SMALL).getRGB(1, 1));
	}

	@Test
	public void aFloorSavedAsEmptyShowsOnceTheBuildFoundSomethingOnIt() throws Exception
	{
		int ground = RegionImages.key(0, REGION);
		int upstairs = RegionImages.key(1, REGION);
		Filepath root = Filepath.Unchecked.getRooted(folder.getRoot().toPath());
		MapStore before = MapStore.open(root);
		BufferedImage old = new BufferedImage(256, 256, BufferedImage.TYPE_INT_ARGB);
		before.save(ground, SAVED, old, RegionImages.shrink(RegionImages.shrink(old, 2), 2));
		before.saveEmpty(upstairs, SAVED);
		// a game update put something on the first floor
		RegionImagesCacheTest.Flat game = new RegionImagesCacheTest.Flat();
		game.hash = 7L << 32 | 1;
		game.upstairs = true;
		Manual render = new Manual();
		RegionImages images = new RegionImages(game, render, new MapIcons());
		images.setStore(MapStore.open(root));
		images.request(1, Collections.singletonList(REGION), RegionImages.Level.SMALL);
		// the first floor and the ground under it, both from disk; their checks wait
		render.runOne();
		render.runOne();
		assertTrue("shown as empty from the old marker", images.isAbsent(1, REGION));
		assertTrue(images.prepare(upstairs));
		render.runAll();
		assertFalse("no longer called empty", images.isAbsent(1, REGION));
		assertNotNull("its picture shows", images.get(1, REGION, RegionImages.Level.SMALL));
	}

	@Test
	public void aStalePictureStaysOnScreenUntilItsNewOneIsReady() throws Exception
	{
		RegionImages images = images(new Source(true, SAVED + 1));
		// asked for once, as when the map opens; never asked again
		images.request(0, Collections.singletonList(REGION), RegionImages.Level.FULL);
		boolean seen = false;
		BufferedImage now = null;
		for (int i = 0; i < 150; i++)
		{
			now = images.get(0, REGION, RegionImages.Level.FULL);
			if (now != null)
			{
				seen = true;
				if (now.getRGB(5, 5) != 0xFF336699)
				{
					break;
				}
			}
			else if (seen)
			{
				throw new AssertionError("the region went blank between the old picture and the new one");
			}
			TimeUnit.MILLISECONDS.sleep(10);
		}
		assertNotNull(now);
		assertNotEquals("swapped for the one drawn again", 0xFF336699, now.getRGB(5, 5));
	}

	@Test
	public void aFloorIsThereOnlyWhereItIsDrawnInTheTilesAskedAbout() throws Exception
	{
		// owner, 2026-11-28: Floor Up from the Lumbridge cellar showed a blank "U2", the caves beside it having a
		// floor above; "only if there is a floor above what is currently being viewed"
		MapStore store = MapStore.open(Filepath.Unchecked.getRooted(folder.getRoot().toPath()));
		BufferedImage full = new BufferedImage(256, 256, BufferedImage.TYPE_INT_ARGB);
		// one tile of the floor above: ten tiles east and twenty north of the region's south-west corner
		full.setRGB(10 * 4, (63 - 20) * 4, 0xFF336699);
		store.save(RegionImages.key(1, REGION), SAVED, full, RegionImages.shrink(RegionImages.shrink(full, 2), 2));
		store.saveEmpty(RegionImages.key(1, REGION + 1), SAVED);
		RegionImages images = new RegionImages(new Source(false, SAVED), executor, new MapIcons());
		images.setStore(MapStore.open(Filepath.Unchecked.getRooted(folder.getRoot().toPath())));
		int x = 50 * 64 + 10;
		int y = 50 * 64 + 20;
		assertTrue(images.hasFloor(1, REGION));
		// the tile itself, a view with it on an edge, and a far view over many regions
		assertTrue(images.drawnIn(1, x, y, x, y));
		assertTrue(images.drawnIn(1, x - 30, y - 30, x, y));
		assertTrue(images.drawnIn(1, x, y, x + 300, y + 300));
		assertTrue(images.drawnIn(1, x - 500, y - 500, x + 500, y + 500));
		// the same region with the tile just out of view, on each side
		assertFalse(images.drawnIn(1, x + 1, 50 * 64, 50 * 64 + 63, 50 * 64 + 63));
		assertFalse(images.drawnIn(1, 50 * 64, 50 * 64, x - 1, 50 * 64 + 63));
		assertFalse(images.drawnIn(1, 50 * 64, y + 1, 50 * 64 + 63, 50 * 64 + 63));
		assertFalse(images.drawnIn(1, 50 * 64, 50 * 64, 50 * 64 + 63, y - 1));
		// a floor saved as empty, regions nothing is known of, and a floor nothing is saved for
		assertFalse(images.drawnIn(1, 50 * 64, 51 * 64, 50 * 64 + 63, 51 * 64 + 63));
		assertFalse(images.drawnIn(1, 0, 0, 40 * 64, 40 * 64));
		assertFalse(images.drawnIn(2, x - 500, y - 500, x + 500, y + 500));
		// PR audit, 2026-11-28: a region wholly in view is known to have its floor without a look at the picture,
		// so a far view reads nothing on the click's thread. Shown with a floor saved with a blank small picture:
		// the whole region in view has it, a part of it is looked at and has nothing
		store.save(RegionImages.key(1, REGION + 256), SAVED, full,
			new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB));
		RegionImages again = new RegionImages(new Source(false, SAVED), executor, new MapIcons());
		again.setStore(MapStore.open(Filepath.Unchecked.getRooted(folder.getRoot().toPath())));
		assertTrue(again.drawnIn(1, 51 * 64, 50 * 64, 51 * 64 + 63, 50 * 64 + 63));
		assertTrue(again.drawnIn(1, 51 * 64 - 10, 50 * 64 - 10, 51 * 64 + 80, 50 * 64 + 80));
		assertFalse(again.drawnIn(1, 51 * 64, 50 * 64, 51 * 64 + 62, 50 * 64 + 63));
	}
}

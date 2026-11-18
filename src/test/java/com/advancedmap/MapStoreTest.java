/*
 * SPDX-License-Identifier: BSD-2-Clause
 * Copyright (c) 2026, Brettgod1355 <github.com/Brettgod1355>
 * See LICENSE for redistribution conditions and disclaimer.
 */
package com.advancedmap;

import java.awt.image.BufferedImage;
import java.util.concurrent.atomic.AtomicBoolean;
import net.runelite.client.util.Filepath;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class MapStoreTest
{
	@Rule
	public TemporaryFolder folder = new TemporaryFolder();

	private Filepath root() throws Exception
	{
		// the plugin gets its folder from getPluginDirectory(); a test makes one in a temporary folder
		return Filepath.Unchecked.getRooted(folder.getRoot().toPath());
	}

	private static BufferedImage picture(int argb, int size)
	{
		BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < size; y++)
		{
			for (int x = 0; x < size; x++)
			{
				image.setRGB(x, y, argb);
			}
		}
		return image;
	}

	@Test
	public void aSavedRegionIsReadBackAfterARestart() throws Exception
	{
		int key = RegionImages.key(1, 12850);
		MapStore store = MapStore.open(root());
		store.save(key, 0xABCDEF12345L, picture(0xFF336699, 256), picture(0x80336699, 64));
		MapStore again = MapStore.open(root());
		assertTrue(again.has(key));
		BufferedImage full = again.load(key, 0xABCDEF12345L, MapStore.Kind.FULL);
		assertNotNull(full);
		assertEquals(256, full.getWidth());
		assertEquals(0xFF336699, full.getRGB(10, 10));
		assertEquals(0x80336699, again.load(key, 0xABCDEF12345L, MapStore.Kind.SMALL).getRGB(3, 3));
	}

	@Test
	public void aRegionTheGameChangedIsNotRead() throws Exception
	{
		int key = RegionImages.key(0, 12850);
		MapStore store = MapStore.open(root());
		store.save(key, 1, picture(0xFF000000, 8), picture(0xFF000000, 2));
		assertNull(store.load(key, 2, MapStore.Kind.FULL));
		// saving the new drawing replaces the old files
		store.save(key, 2, picture(0xFFFFFFFF, 8), picture(0xFFFFFFFF, 2));
		assertEquals(2, folder.getRoot().toPath().resolve("map-v" + MapStore.VERSION).toFile().list().length);
	}

	@Test
	public void picturesOfPrifddinassCopyAreDeletedOnOpening() throws Exception
	{
		// region 50, 94: inside the city's copy, which is drawn into Tirannwn now and left off the underground map
		int copy = RegionImages.key(0, 50 << 8 | 94);
		int surface = RegionImages.key(0, 12850);
		MapStore store = MapStore.open(root());
		store.save(copy, 5, picture(0xFF000000, 8), picture(0xFF000000, 2));
		store.save(surface, 5, picture(0xFF000000, 8), picture(0xFF000000, 2));
		MapStore again = MapStore.open(root());
		assertFalse(again.has(copy));
		assertTrue(again.has(surface));
		assertEquals(2, folder.getRoot().toPath().resolve("map-v" + MapStore.VERSION).toFile().list().length);
	}

	@Test
	public void anEmptyFloorIsRemembered() throws Exception
	{
		int key = RegionImages.key(3, 12850);
		MapStore store = MapStore.open(root());
		store.saveEmpty(key, 7);
		MapStore again = MapStore.open(root());
		assertTrue(again.isEmpty(key, 7));
		assertFalse(again.isEmpty(key, 8));
		assertNull(again.load(key, 7, MapStore.Kind.FULL));
	}

	@Test
	public void clearingDeletesEverything() throws Exception
	{
		MapStore store = MapStore.open(root());
		store.save(RegionImages.key(0, 1), 1, picture(0xFF000000, 8), picture(0xFF000000, 2));
		store.saveEmpty(RegionImages.key(2, 1), 1);
		store.clear();
		assertEquals(0, store.count());
		assertEquals(0, folder.getRoot().toPath().resolve("map-v" + MapStore.VERSION).toFile().list().length);
	}

	@Test
	public void shrinkingKeepsSeeThroughPartsSeeThrough()
	{
		BufferedImage image = new BufferedImage(4, 2, BufferedImage.TYPE_INT_ARGB);
		// left half solid red, right half nothing
		image.setRGB(0, 0, 0xFFFF0000);
		image.setRGB(1, 0, 0xFFFF0000);
		image.setRGB(0, 1, 0xFFFF0000);
		image.setRGB(1, 1, 0xFFFF0000);
		BufferedImage small = RegionImages.shrink(image, 2);
		assertEquals(0xFFFF0000, small.getRGB(0, 0));
		assertEquals(0, small.getRGB(1, 0) >>> 24);
		// a square half see-through keeps its color, at half strength
		image.setRGB(2, 0, 0xFF00FF00);
		image.setRGB(3, 1, 0xFF00FF00);
		assertEquals(0x7F00FF00, RegionImages.shrink(image, 2).getRGB(1, 0));
	}

	@Test
	public void keysHoldTheFloorAndTheRegion()
	{
		int key = RegionImages.key(3, 12850);
		assertEquals(3, RegionImages.plane(key));
		assertEquals(12850, RegionImages.region(key));
	}

	@Test
	public void aFloorTwoClientsSavedFromDifferentGameDataKeepsOneSetOfFiles() throws Exception
	{
		int key = RegionImages.key(0, 12850);
		// both clients opened their store before either saved, so neither knew of the other's files
		MapStore first = MapStore.open(root());
		MapStore second = MapStore.open(root());
		first.save(key, 0x1111L, picture(0xFF336699, 256), picture(0x80336699, 64));
		second.save(key, 0x2222L, picture(0xFF996633, 256), picture(0x80996633, 64));
		assertEquals("both clients' pictures are on disk", 4, folder.getRoot().listFiles()[0].listFiles().length);
		MapStore again = MapStore.open(root());
		assertTrue(again.has(key));
		assertEquals("the next start keeps one of them", 2, folder.getRoot().listFiles()[0].listFiles().length);
		long kept = again.savedHash(key);
		assertNotNull(again.load(key, kept, MapStore.Kind.FULL));
		assertNotNull(again.load(key, kept, MapStore.Kind.SMALL));
	}

	@Test
	public void aFloorAnotherClientSavedMeanwhileIsFoundOnDisk() throws Exception
	{
		int key = RegionImages.key(0, 12850);
		MapStore other = MapStore.open(root());
		MapStore mine = MapStore.open(root());
		// the other client (another account, open at the same time) saves the floor after my store read the folder
		other.save(key, 0x1111L, picture(0xFF336699, 256), picture(0x80336699, 64));
		assertNotNull("read from disk, not drawn and saved again", mine.load(key, 0x1111L, MapStore.Kind.FULL));
		assertTrue(mine.has(key));
		assertNull("other game data: drawn afresh", mine.load(key, 0x2222L, MapStore.Kind.FULL));
		int emptyKey = RegionImages.key(2, 12850);
		other.saveEmpty(emptyKey, 0x1111L);
		assertTrue(mine.isEmpty(emptyKey, 0x1111L));
	}

	@Test
	public void theStoreOpensWhileAnotherClientSavesIntoTheFolder() throws Exception
	{
		MapStore other = MapStore.open(root());
		BufferedImage full = picture(0xFF336699, 16);
		BufferedImage small = picture(0xFF336699, 4);
		for (int region = 0; region < 1000; region++)
		{
			other.save(RegionImages.key(0, 4000 + region), 1, full, small);
		}
		// the other client (another account) builds the map again after a game update: each save deletes the floor's
		// old pictures and renames temporary files, which a listing of the folder may have found a moment before
		// (Linux and macOS; on Windows a listing does not look at a file twice)
		AtomicBoolean stop = new AtomicBoolean();
		Thread saving = new Thread(() ->
		{
			for (long hash = 2; !stop.get(); hash++)
			{
				for (int region = 0; region < 1000 && !stop.get(); region++)
				{
					other.save(RegionImages.key(0, 4000 + region), hash, full, small);
					try
					{
						// the pace of a build: without a pause a folder this small changes under every listing
						Thread.sleep(20);
					}
					catch (InterruptedException e)
					{
						return;
					}
				}
			}
		});
		saving.start();
		try
		{
			for (int i = 0; i < 100; i++)
			{
				assertTrue("the floors are read", MapStore.open(root()).count() > 900);
			}
		}
		finally
		{
			stop.set(true);
			saving.join();
		}
	}

	@Test
	public void anOlderFormatsFolderIsDeletedWhenTheStoreOpens() throws Exception
	{
		Filepath old = root().joinSegment("map-v" + (MapStore.VERSION - 1));
		old.createDirectories();
		old.joinSegment("0_12850_1_f.png").write(new byte[]{1, 2, 3});
		Filepath unrelated = root().joinSegment("markers");
		unrelated.createDirectories();
		MapStore.open(root());
		assertFalse("nothing reads the old format again", old.exists());
		assertTrue(unrelated.exists());
		assertTrue(root().joinSegment("map-v" + MapStore.VERSION).exists());
	}

	@Test
	public void aSavedPictureComesBackPackedLikeADrawnOne() throws Exception
	{
		int key = RegionImages.key(0, 12850);
		MapStore store = MapStore.open(root());
		BufferedImage full = picture(0x80336699, 256);
		full.setRGB(1, 2, 0x00000000);
		full.setRGB(3, 4, 0xFFFFFFFF);
		store.save(key, 0x1L, full, picture(0x80336699, 64));
		BufferedImage back = store.load(key, 0x1L, MapStore.Kind.FULL);
		assertEquals("the renderer's kind of picture, not the PNG reader's", BufferedImage.TYPE_INT_ARGB, back.getType());
		for (int y = 0; y < 256; y += 5)
		{
			for (int x = 0; x < 256; x += 7)
			{
				assertEquals(full.getRGB(x, y), back.getRGB(x, y));
			}
		}
		assertEquals(0x00000000, back.getRGB(1, 2));
		assertEquals(0xFFFFFFFF, back.getRGB(3, 4));
	}

	/**
	 * A file cut short on disk (a bad sector; a crash cannot leave one, the save renames a whole temporary file).
	 * Every damage the PNG reader was tried with throws an IOException; the RuntimeException the reader catches as
	 * well is kept as a guard no file has been found to reach.
	 */
	@Test
	public void aDamagedSavedPictureIsReadAsNothingAndSavedOverAgain() throws Exception
	{
		MapStore store = MapStore.open(root());
		int key = RegionImages.key(0, 12850);
		BufferedImage full = new BufferedImage(256, 256, BufferedImage.TYPE_INT_ARGB);
		full.setRGB(1, 1, 0xFF00FF00);
		store.save(key, 0xABCDL, full, RegionImages.shrink(full, 4));
		// nothing is read, and a new save replaces it
		Filepath file = root().joinSegment("map-v" + MapStore.VERSION).joinSegment(MapStore.name(0, 12850, 0xABCDL,
			MapStore.Kind.FULL));
		assertTrue(file.exists());
		byte[] bytes;
		try (java.io.InputStream in = file.openInputStream())
		{
			bytes = in.readAllBytes();
		}
		file.write(java.util.Arrays.copyOf(bytes, 40));
		MapStore again = MapStore.open(root());
		assertNull(again.load(key, 0xABCDL, MapStore.Kind.FULL));
		again.save(key, 0xABCDL, full, RegionImages.shrink(full, 4));
		assertEquals(0xFF00FF00, again.load(key, 0xABCDL, MapStore.Kind.FULL).getRGB(1, 1));
	}

	@Test
	public void aDamagedSmallPictureTakesTheFloorsFilesWithItSoTheFloorIsDrawnAgain() throws Exception
	{
		MapStore store = MapStore.open(root());
		int key = RegionImages.key(0, 12850);
		BufferedImage full = new BufferedImage(256, 256, BufferedImage.TYPE_INT_ARGB);
		store.save(key, 0xABCDL, full, RegionImages.shrink(full, 4));
		// only the small file is damaged: before, the big one served it (shrunk twice, every time) and the damaged
		// file stayed on disk for good
		Filepath small = root().joinSegment("map-v" + MapStore.VERSION).joinSegment(MapStore.name(0, 12850, 0xABCDL,
			MapStore.Kind.SMALL));
		small.write(new byte[40]);
		MapStore again = MapStore.open(root());
		assertNull(again.load(key, 0xABCDL, MapStore.Kind.SMALL));
		assertFalse("nothing of the floor is kept, so it is drawn and saved anew", again.has(key));
		assertNull(again.load(key, 0xABCDL, MapStore.Kind.FULL));
		assertFalse(small.exists());
	}
}

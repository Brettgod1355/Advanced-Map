/*
 * SPDX-License-Identifier: BSD-2-Clause
 * Copyright (c) 2026, Brettgod1355 <github.com/Brettgod1355>
 * See LICENSE for redistribution conditions and disclaimer.
 */
package com.advancedmap;

import com.advancedmap.cache.Location;
import com.advancedmap.cache.MapImageRenderer;
import com.advancedmap.cache.MapLinks;
import com.advancedmap.cache.MapSource;
import com.advancedmap.cache.Region;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.coords.WorldPoint;

/**
 * The drawn pictures of map regions, one per floor, made on background threads as the map needs them and kept at
 * three sizes: 4, 2 and 1 pixels per tile. The biggest are made first and shrunk for the others; the smallest are
 * kept in memory for a whole map, the bigger ones for the regions seen last, and closing the map lets the bigger ones
 * go. With a {@link MapStore}, pictures are
 * read from disk when the game data they were drawn from has not changed, and saved once drawn. The game's map icons
 * are left out of the pictures: each region's are handed to {@link MapIcons}, which draws them so they can be clicked.
 * <p>
 * A region's floor is a key: {@code plane << 16 | regionId}.
 */
@Slf4j
class RegionImages
{
	static final int PLANES = 4;

	enum Level
	{
		FULL(MapImageRenderer.MAP_SCALE, 128),
		HALF(2, 512),
		/** About 32 MB at most: enough for the whole of one map at the farthest zoom, with room to spare. */
		SMALL(1, 2048);

		final int pixelsPerTile;
		final int kept;

		Level(int pixelsPerTile, int kept)
		{
			this.pixelsPerTile = pixelsPerTile;
			this.kept = kept;
		}

		/** The smallest pictures that still look sharp at a zoom (screen pixels per tile). */
		static Level forZoom(double zoom)
		{
			if (zoom >= 3)
			{
				return FULL;
			}
			return zoom >= 1.25 ? HALF : SMALL;
		}
	}

	private final MapSource source;
	private final MapImageRenderer renderer;
	private final ExecutorService executor;
	private final MapIcons icons;
	private final Set<Integer> iconsFound = ConcurrentHashMap.newKeySet();
	/**
	 * Whether the bundled tables a region's icons come from have been read: they load in the background as the plugin
	 * starts, and a region scanned before then is scanned again (a test stands in its own answer).
	 */
	private volatile java.util.function.BooleanSupplier tablesRead = Transports::isLoaded;
	/** How far a link spot may be from an icon of the game's that stands for it. */
	static final int LINK_REACH = 2;
	/**
	 * How near a transport icon of the game's (or a Sailing dock's, which sits on the jetty rather than the boarding tile)
	 * must be to a place to board for that place to need none of its own.
	 */
	static final int TRANSPORT_REACH = 24;
	/** Floors whose saved picture has been checked against the game's data this session. */
	private final Set<Integer> checked = ConcurrentHashMap.newKeySet();
	/** Floors waiting to be checked. */
	private final Set<Integer> checking = ConcurrentHashMap.newKeySet();
	/** What the game's data of each floor read this session hashes to: the saved picture of that hash is the right one. */
	private final Map<Integer, Long> current = new ConcurrentHashMap<>();
	/**
	 * The hash each floor shown from disk was saved from, until it is checked: the store's may be another by then (the
	 * preparer built the floor again meanwhile), while the picture on screen is still the old one.
	 */
	private final Map<Integer, Long> shownFrom = new ConcurrentHashMap<>();
	/** True while a check is in the render threads' queue or running: one at a time ({@link #queueCheck}). */
	private final java.util.concurrent.atomic.AtomicBoolean checkQueued = new java.util.concurrent.atomic.AtomicBoolean();
	/** A saved floor with nothing on it, shown from disk. */
	private static final Drawn NOTHING = new Drawn(null, null);
	private final Map<Level, Map<Integer, BufferedImage>> images = new ConcurrentHashMap<>();
	private final Set<Integer> absent = ConcurrentHashMap.newKeySet();
	/** The regions the game has, on either map; null until listed. */
	private volatile Set<Integer> inGame;
	/** Floors a draw failed on while a smaller picture of them exists: that picture stays, and they are not asked again. */
	private final Set<Integer> failed = ConcurrentHashMap.newKeySet();
	/** Floors shown from disk whose check could not read the game's data yet: checked again, one a second, while shown. */
	private final Set<Integer> recheck = ConcurrentHashMap.newKeySet();
	private volatile long recheckedAt;
	/** How often a floor whose check found the cache not ready is checked again. */
	static final long RECHECK_NANOS = 1_000_000_000L;
	private final Set<Long> queued = ConcurrentHashMap.newKeySet();
	private volatile Set<Integer> wanted = Collections.emptySet();
	/** Asked for besides what is on screen: the regions a dungeon preview shows or looks through. */
	private volatile Set<Integer> wantedBesides = Collections.emptySet();
	private volatile MapStore store;

	RegionImages(MapSource source, ExecutorService executor, MapIcons icons)
	{
		this.source = source;
		this.renderer = new MapImageRenderer(source);
		this.executor = executor;
		this.icons = icons;
		for (Level level : Level.values())
		{
			images.put(level, Collections.synchronizedMap(
				new LinkedHashMap<Integer, BufferedImage>(64, 0.75f, true)
				{
					@Override
					protected boolean removeEldestEntry(Map.Entry<Integer, BufferedImage> eldest)
					{
						// never a floor that is on screen: the next paint would ask for it again, and with more floors
						// in view than are kept the drawing would never end
						return size() > level.kept && !wanted.contains(eldest.getKey())
							&& !wantedBesides.contains(eldest.getKey());
					}
				}));
		}
	}

	static int key(int plane, int regionId)
	{
		return plane << 16 | regionId;
	}

	static int plane(int key)
	{
		return key >>> 16;
	}

	static int region(int key)
	{
		return key & 0xFFFF;
	}

	/** From now on, read pictures from disk and save new ones there. */
	void setStore(MapStore store)
	{
		this.store = store;
	}

	MapStore store()
	{
		return store;
	}

	/** The picture of a region's floor at a level, or the nearest size there is, or null while none is made yet. */
	BufferedImage get(int plane, int regionId, Level level)
	{
		int key = key(plane, regionId);
		BufferedImage image = images.get(level).get(key);
		if (image != null)
		{
			return image;
		}
		for (Level other : Level.values())
		{
			image = images.get(other).get(key);
			if (image != null)
			{
				return image;
			}
		}
		return null;
	}

	/** True when the game has nothing for a region's floor (open sea beyond the map's edge, a floor never built). */
	boolean isAbsent(int plane, int regionId)
	{
		Set<Integer> known = inGame;
		return known != null && !known.contains(regionId) || absent.contains(key(plane, regionId))
			|| absent.contains(key(0, regionId));
	}

	/** True once the game's list of regions is known ({@link #setRegionsInGame}). */
	boolean knowsRegionsInGame()
	{
		return inGame != null;
	}

	/**
	 * The regions the game has, on either map. Any other is empty space (most of the underground map's area, between
	 * its dungeons): known so at once, where it took a wait for the client thread each to find the game had nothing
	 * there, seconds of them on a far view. An empty list (the client's map index not loaded yet) is not kept.
	 */
	void setRegionsInGame(Collection<Integer> regionIds)
	{
		if (!regionIds.isEmpty())
		{
			inGame = new HashSet<>(regionIds);
		}
	}

	/**
	 * True when a region's floor is known to have something on it: drawn, or saved with something on it. False while
	 * nothing is known yet, as for a floor known to be empty.
	 */
	boolean hasFloor(int plane, int regionId)
	{
		int key = key(plane, regionId);
		if (isAbsent(plane, regionId))
		{
			return false;
		}
		if (get(plane, regionId, Level.SMALL) != null)
		{
			return true;
		}
		MapStore saved = store;
		Long hash = saved == null ? null : saved.savedHash(key);
		return hash != null && !saved.isEmpty(key, hash);
	}

	/**
	 * True when a floor has something drawn on the tiles from (x0, y0) to (x1, y1), the part of the map in view:
	 * what Floor Up asks before it climbs. A region's picture is looked at where it is in memory, or read from disk
	 * at its smallest (a floor above is seldom in memory before it is shown); a floor known to have something whose
	 * picture cannot be read counts as having it here.
	 */
	boolean drawnIn(int plane, int x0, int y0, int x1, int y1)
	{
		// first the regions wholly in view, which need no look at their picture: a far view over many dungeons
		// reads nothing from disk, and only regions cut by the view's edge are ever read (PR audit, 2026-11-28:
		// the read is on the click's thread)
		for (int pass = 0; pass < 2; pass++)
		{
			for (int rx = x0 >> 6; rx <= x1 >> 6; rx++)
			{
				for (int ry = y0 >> 6; ry <= y1 >> 6; ry++)
				{
					int key = key(plane, rx << 8 | ry);
					boolean whole = rx << 6 >= x0 && (rx << 6) + 63 <= x1 && ry << 6 >= y0 && (ry << 6) + 63 <= y1;
					if (whole != (pass == 0) || !hasFloor(plane, rx << 8 | ry))
					{
						continue;
					}
					if (whole)
					{
						return true;
					}
					BufferedImage image = get(plane, rx << 8 | ry, Level.SMALL);
					MapStore saved = store;
					Long hash = saved == null ? null : saved.savedHash(key);
					if (image == null && hash != null)
					{
						image = saved.load(key, hash, MapStore.Kind.SMALL);
					}
					if (image == null)
					{
						return true;
					}
					// the picture's top row is the region's north edge
					int scale = image.getWidth() / 64;
					int west = Math.max(0, x0 - (rx << 6));
					int south = Math.max(0, y0 - (ry << 6));
					for (int px = west * scale; px < (Math.min(63, x1 - (rx << 6)) + 1) * scale; px++)
					{
						for (int py = (63 - Math.min(63, y1 - (ry << 6))) * scale; py < (64 - south) * scale; py++)
						{
							if (image.getRGB(px, py) >>> 24 != 0)
							{
								return true;
							}
						}
					}
				}
			}
		}
		return false;
	}

	/** True while pictures asked for are still being made. */
	boolean isBusy()
	{
		return !queued.isEmpty();
	}

	/**
	 * Asks for the pictures of the regions on screen, most important first: the floor shown, then each floor below it
	 * (drawn dimmed underneath). Regions asked for earlier but no longer on screen are skipped when their turn comes.
	 */
	void request(int plane, Collection<Integer> regionIds, Level level)
	{
		Set<Integer> keys = keys(plane, regionIds);
		wanted = keys;
		queue(plane, regionIds, level);
		retryCheck(keys);
	}

	/**
	 * Checks again one floor on screen whose check found the client's cache not ready: a floor shown from disk (or
	 * saved as empty) is otherwise never compared with the game's data again this session, since its picture stays
	 * in memory and nothing draws it anew. One a second, so a cache still downloading is not asked every paint.
	 */
	private void retryCheck(Set<Integer> onScreen)
	{
		if (recheck.isEmpty())
		{
			return;
		}
		long now = System.nanoTime();
		if (now - recheckedAt < RECHECK_NANOS)
		{
			return;
		}
		for (int key : onScreen)
		{
			if (recheck.remove(key))
			{
				recheckedAt = now;
				checkLater(key);
				return;
			}
		}
	}

	/**
	 * Asks for pictures of regions off the screen, as well as those on it: a dungeon preview's {@code shown} on a
	 * floor at a level, and the smallest of the floors it {@code looks} through (keys, {@link #key}). They replace the
	 * last ones asked for this way, never the screen's.
	 */
	void requestBesides(int plane, Collection<Integer> shown, Level level, Collection<Integer> looks)
	{
		Set<Integer> keys = keys(plane, shown);
		keys.addAll(looks);
		wantedBesides = keys;
		queue(plane, shown, level);
		for (int key : looks)
		{
			queue(key, Level.SMALL);
		}
	}

	/** No preview shows any more: the pictures only it wanted are not drawn after all (queued ones are skipped). */
	void clearBesides()
	{
		wantedBesides = Collections.emptySet();
	}

	private Set<Integer> keys(int plane, Collection<Integer> regionIds)
	{
		Set<Integer> keys = new HashSet<>();
		for (int id : regionIds)
		{
			if (isAbsent(0, id))
			{
				// nothing of the region exists: nothing of it is wanted
				continue;
			}
			for (int p = plane; p >= 0; p--)
			{
				keys.add(key(p, id));
			}
		}
		return keys;
	}

	private void queue(int plane, Collection<Integer> regionIds, Level level)
	{
		for (int id : regionIds)
		{
			for (int p = plane; p >= 0; p--)
			{
				if (!queue(key(p, id), level))
				{
					return;
				}
			}
		}
	}

	/** Asks for one floor's picture unless it is there or asked for. False when the plugin is stopping. */
	private boolean queue(int key, Level level)
	{
		if (dataFailed.get() || isAbsent(plane(key), region(key)) || failed.contains(key) || images.get(level).containsKey(key))
		{
			return true;
		}
		long job = (long) level.ordinal() << 32 | key;
		if (queued.add(job))
		{
			try
			{
				executor.execute(() -> make(key, level, job));
			}
			catch (RejectedExecutionException e)
			{
				// the plugin is stopping; a window may still repaint once before it closes
				queued.remove(job);
				return false;
			}
		}
		return true;
	}

	/** Lets the biggest pictures go when the map closes; the smaller ones stay, so it opens again at once. */
	void trim()
	{
		// the smallest (32 MB at most) stay for a quick reopening; the bigger two are read back from the store as needed
		images.get(Level.FULL).clear();
		images.get(Level.HALF).clear();
	}

	private void make(int key, Level level, long job)
	{
		try
		{
			if (!wanted.contains(key) && !wantedBesides.contains(key) || images.get(level).containsKey(key))
			{
				return;
			}
			Drawn drawn = draw(key, level);
			if (drawn == null)
			{
				return;
			}
			keep(key, level, drawn);
		}
		catch (CancellationException | CacheNotReadyException e)
		{
			// the plugin stopped, or the client is still downloading this part of the cache: asked again later
		}
		catch (MapDataException e)
		{
			// a format this plugin cannot read: nothing of the game is missing, nothing is drawn until it is updated
			warnOnce(e);
		}
		catch (RuntimeException e)
		{
			log.debug("could not draw region {} floor {}", region(key), plane(key), e);
			// "the game has nothing here" only when nothing of it was ever drawn: a picture there is stays on screen
			if (get(plane(key), region(key), Level.SMALL) == null)
			{
				absent.add(key);
			}
			else
			{
				failed.add(key);
			}
		}
		finally
		{
			queued.remove(job);
		}
	}

	/**
	 * Draws a region's floor ahead of time, for the disk only: nothing is kept in memory. Does nothing when it is
	 * saved already. Render threads.
	 */
	/**
	 * Draws and saves a floor of a region. Throws {@link CacheNotReadyException} when it must be tried again later, and
	 * {@link MapDataException} when the game's data cannot be read at all (a game update changed its format): nothing
	 * can be built until the plugin is updated, and the preparer stops rather than run through its list saving nothing.
	 * False when the floor could not be drawn for another reason, or could not be saved (logged): it is left out rather
	 * than tried forever.
	 */
	boolean prepare(int key)
	{
		MapStore saved = store;
		// saved from the current tables: a floor saved before a game update changed them is built again
		if (saved == null || saved.isCurrent(key, source.tablesStamp()))
		{
			return true;
		}
		try
		{
			// from the game's data, never the saved picture: a floor saved before a game update changed the tables
			// would otherwise be read back and only queued for a check, and counted as built meanwhile
			checked.add(key);
			drawChecked(key, Level.SMALL);
			// not saved (a full disk, say): it would be listed and drawn again every start, so it is not built. A
			// region the game gives nothing for is saved nowhere, and is done
			return saved.has(key) || absent.contains(key(0, region(key)));
		}
		catch (CancellationException e)
		{
			// the plugin is stopping
			return true;
		}
		catch (CacheNotReadyException e)
		{
			// the client has not downloaded this part of the cache yet: the preparer puts it back in its queue
			throw e;
		}
		catch (MapDataException e)
		{
			warnOnce(e);
			throw e;
		}
		catch (RuntimeException e)
		{
			log.warn("could not build region {} floor {}", region(key), plane(key), e);
			return false;
		}
	}

	/** A floor's pictures: the full one only when drawn or wanted, the smallest always. */
	private static final class Drawn
	{
		final BufferedImage full;
		final BufferedImage small;

		Drawn(BufferedImage full, BufferedImage small)
		{
			this.full = full;
			this.small = small;
		}
	}

	/**
	 * The pictures of a region's floor, from disk when they were saved from the same game data, else drawn (and
	 * saved). Null when the game has nothing there.
	 */
	private Drawn draw(int key, Level level)
	{
		MapStore saved = store;
		// compared with the game's data already this session (built by the preparer, or shown and checked): the picture
		// saved from that data is read back without asking the client thread for the data again. That wait, a few
		// milliseconds a floor, made a far view right after the first build take five seconds (owner, 2026-11-29)
		// only for a region whose icons are found: a draw is where they are looked for again, when the game's links
		// were not there yet the first time (the CI audit, 2026-12-01)
		Long known = current.get(key);
		if (saved != null && known != null && iconsFound.contains(region(key)))
		{
			Drawn again = loadSaved(saved, key, known, level);
			if (again != null)
			{
				return again;
			}
		}
		if (saved != null && !checked.contains(key))
		{
			// what was saved shows at once, without reading the game's data first; it is checked against that data
			// afterwards, and drawn again if a game update changed it
			Long savedHash = saved.savedHash(key);
			if (savedHash != null)
			{
				Drawn quick = saved.isEmpty(key, savedHash) ? NOTHING : loadSaved(saved, key, savedHash, level);
				// checked while it was read: the check drew what was in memory then, so this size is drawn from the data
				if (quick != null && !checked.contains(key))
				{
					// the first shown stays: another size loaded before the check may be from a newer save already
					shownFrom.putIfAbsent(key, savedHash);
					checkLater(key);
					if (quick == NOTHING)
					{
						absent.add(key);
						return null;
					}
					return quick;
				}
			}
		}
		checked.add(key);
		return drawChecked(key, level);
	}

	/** Puts a floor's pictures in memory, replacing what was there. */
	/** Counts the pictures that arrived, for the painters to know a paint is due. */
	private final java.util.concurrent.atomic.AtomicInteger changes = new java.util.concurrent.atomic.AtomicInteger();

	int changes()
	{
		return changes.get();
	}

	private void keep(int key, Level level, Drawn drawn)
	{
		if (drawn.full != null && level == Level.FULL)
		{
			images.get(Level.FULL).put(key, drawn.full);
		}
		if (drawn.full != null && level != Level.SMALL)
		{
			// a far view asks for the small pictures of the whole world: kept, as the class says, only at that size
			// (every floor on screen is held, so the half-size ones would pile up past their bound)
			images.get(Level.HALF).put(key, shrink(drawn.full, 2));
		}
		images.get(Level.SMALL).put(key, drawn.small);
		// counted once they are there: a paint between the count and the pictures would take them as shown
		changes.incrementAndGet();
	}

	private static Drawn loadSaved(MapStore saved, int key, long hash, Level level)
	{
		BufferedImage small = level == Level.SMALL ? saved.load(key, hash, MapStore.Kind.SMALL) : null;
		if (small != null)
		{
			return new Drawn(null, small);
		}
		BufferedImage full = saved.load(key, hash, MapStore.Kind.FULL);
		return full == null ? null : new Drawn(full, shrink(shrink(full, 2), 2));
	}

	/** True once the game's data could not be read: nothing is asked for again (every read would fail the same way). */
	private final java.util.concurrent.atomic.AtomicBoolean dataFailed = new java.util.concurrent.atomic.AtomicBoolean();

	/** Says once, where the player can find it, that the game's data cannot be read; every region would say it else. */
	private void warnOnce(MapDataException e)
	{
		// both render threads can fail at once: one of them says it
		if (dataFailed.compareAndSet(false, true))
		{
			log.warn("Advanced Map cannot read the game's map data (a game update may have changed it): the map stays"
				+ " blank until the plugin is updated", e);
		}
	}

	/** Checks a floor shown from disk against the game's data, once, behind the pictures waiting to be shown. */
	private void checkLater(int key)
	{
		if (checking.add(key))
		{
			queueCheck();
		}
	}

	/**
	 * Puts the next check in the render threads' queue, unless one is there already. One at a time: a check waits for
	 * the client thread (tens of milliseconds), and a far view loads hundreds of floors from disk at once, so their
	 * checks queued together held both threads for many seconds while the pictures asked for next waited behind them.
	 */
	private void queueCheck()
	{
		if (checking.isEmpty() || !checkQueued.compareAndSet(false, true))
		{
			return;
		}
		try
		{
			executor.execute(this::checkNext);
		}
		catch (RejectedExecutionException e)
		{
			// the plugin is stopping
			checkQueued.set(false);
		}
	}

	/** Checks one waiting floor, those on screen first, then queues the next behind the pictures asked for meanwhile. */
	private void checkNext()
	{
		try
		{
			Integer next = null;
			Set<Integer> screen = wanted;
			Set<Integer> besides = wantedBesides;
			for (int key : checking)
			{
				if (screen.contains(key) || besides.contains(key))
				{
					next = key;
					break;
				}
				if (next == null)
				{
					next = key;
				}
			}
			if (next != null)
			{
				check(next);
			}
		}
		finally
		{
			checkQueued.set(false);
			queueCheck();
		}
	}

	/**
	 * Reads a region's game data, finds its icons, and when the saved picture was drawn from older data, draws it
	 * again (and saves it), keeping the old one on screen until the new one is ready. Render threads.
	 */
	private void check(int key)
	{
		try
		{
			int id = region(key);
			Region region = source.region(id >> 8, id & 0xFF);
			if (region != null && !iconsFound.contains(id) && findIcons(region))
			{
				iconsFound.add(id);
			}
			long hash = region == null ? 0 : source.regionHash(id >> 8, id & 0xFF);
			current.put(key, hash);
			// what the picture on screen was saved from, not what the store holds now
			Long savedHash = shownFrom.remove(key);
			checked.add(key);
			// the cache answers now: the other floors waiting for it are checked without the one-a-second pace
			recheckedAt = 0;
			if (savedHash == null || savedHash != hash)
			{
				// drawn again from the game's data while the old picture stays on screen, then swapped in
				Level level = images.get(Level.FULL).containsKey(key) ? Level.FULL
					: images.get(Level.HALF).containsKey(key) ? Level.HALF : Level.SMALL;
				Drawn fresh = drawChecked(key, level);
				if (fresh == null)
				{
					for (Level each : Level.values())
					{
						images.get(each).remove(key);
					}
				}
				else
				{
					absent.remove(key);
					keep(key, level, fresh);
				}
			}
		}
		catch (CancellationException e)
		{
			// the plugin stopped
		}
		catch (CacheNotReadyException e)
		{
			// checked again while the floor is on screen (retryCheck)
			recheck.add(key);
		}
		catch (MapDataException e)
		{
			warnOnce(e);
		}
		catch (RuntimeException e)
		{
			log.debug("could not check region {} floor {}", region(key), plane(key), e);
		}
		finally
		{
			checking.remove(key);
		}
	}

	/** The pictures of a region's floor drawn or loaded after reading the game's data to see they match. */
	private Drawn drawChecked(int key, Level level)
	{
		int plane = plane(key);
		int id = region(key);
		Region region = source.region(id >> 8, id & 0xFF);
		if (region == null)
		{
			absent.add(key(0, id));
			return null;
		}
		if (!iconsFound.contains(id) && findIcons(region))
		{
			iconsFound.add(id);
		}
		long hash = source.regionHash(id >> 8, id & 0xFF);
		current.put(key, hash);
		MapStore saved = store;
		if (plane == 0 && saved != null)
		{
			markEmptyFloors(saved, id, region, hash);
		}
		if (saved != null && saved.isEmpty(key, hash))
		{
			absent.add(key);
			return null;
		}
		if (plane > 0 && !hasFloor(region, plane))
		{
			absent.add(key);
			if (saved != null)
			{
				saved.saveEmpty(key, hash);
			}
			return null;
		}
		if (saved != null)
		{
			BufferedImage small = level == Level.SMALL ? saved.load(key, hash, MapStore.Kind.SMALL) : null;
			if (small != null)
			{
				return new Drawn(null, small);
			}
			BufferedImage full = saved.load(key, hash, MapStore.Kind.FULL);
			if (full != null)
			{
				return new Drawn(full, shrink(shrink(full, 2), 2));
			}
		}
		BufferedImage full = renderer.drawRegion(region, plane);
		// nothing drawn: its ground is drawn a floor lower (over a cellar) or not at all, and none of its objects is one
		// the map shows. No floor to step onto, and no see-through picture to save
		if (plane > 0 && java.util.Arrays.stream(full.getRGB(0, 0, full.getWidth(), full.getHeight(), null, 0,
			full.getWidth())).allMatch(argb -> argb >>> 24 == 0))
		{
			absent.add(key);
			if (saved != null)
			{
				saved.saveEmpty(key, hash);
			}
			return null;
		}
		BufferedImage small = shrink(shrink(full, 2), 2);
		if (saved != null)
		{
			saved.save(key, hash, full, small);
		}
		return new Drawn(full, small);
	}

	/**
	 * Saves a region's floors above the ground that have nothing on them as empty, while the region's data is in hand
	 * from drawing its ground: half of all floors are such, and the preparer's later passes, floor by floor, found each
	 * by reading the region again after it had left memory, more than half of a first-time prepare's reads of the
	 * game's cache. A floor already saved from this game data is left as it is; one saved as empty from older data that
	 * has something on it now is checked, so it is drawn and saved.
	 */
	private void markEmptyFloors(MapStore saved, int id, Region region, long hash)
	{
		for (int up = 1; up < PLANES; up++)
		{
			int above = key(up, id);
			Long known = saved.savedHash(above);
			if ((known == null || known != hash) && !hasFloor(region, up))
			{
				saved.saveEmpty(above, hash);
				absent.add(above);
			}
			else if (known != null && known != hash && saved.isEmpty(above, known))
			{
				// empty before a game update put something on it: the preparer lists it only when the tables changed
				checkLater(above);
			}
		}
	}

	/** True when a region has ground or anything placed on a floor above the ground. */
	static boolean hasFloor(Region region, int plane)
	{
		for (int x = 0; x < Region.X; x++)
		{
			for (int y = 0; y < Region.Y; y++)
			{
				if (region.getUnderlayId(plane, x, y) > 0 || region.getOverlayId(plane, x, y) > 0)
				{
					return true;
				}
			}
		}
		for (Location location : region.getLocations())
		{
			if (location.getPosition().getZ() == plane)
			{
				return true;
			}
		}
		return false;
	}

	/**
	 * Finds a region's icons without drawing it, once: search lists every bank or anvil, also of regions not looked
	 * at yet. Low-priority thread.
	 */
	void scanIcons(int regionId)
	{
		if (iconsFound.contains(regionId))
		{
			return;
		}
		Region region = source.region(regionId >> 8, regionId & 0xFF);
		if (region == null || findIcons(region))
		{
			iconsFound.add(regionId);
		}
	}

	/** True once a region's icons were found with every table read, so they need not be found again. */
	boolean iconsFound(int regionId)
	{
		return iconsFound.contains(regionId);
	}

	void setTablesRead(java.util.function.BooleanSupplier read)
	{
		tablesRead = read;
	}

	/**
	 * Hands the icons a region's objects put on the game's map, on every floor, to {@link MapIcons}, with Advanced
	 * Map's own ({@link FoundIcons}). An icon is on the floor it is drawn on: an object over a bridge tile is stored a
	 * floor up but drawn a floor lower, as the map is.
	 */
	/** Finds a region's icons; false when the tables were not all read yet, so that it is done again later. */
	private boolean findIcons(Region region)
	{
		boolean complete = tablesRead.getAsBoolean();
		List<MapSpot> spots = new ArrayList<>();
		for (Location location : region.getLocations())
		{
			int areaId = source.object(location.getId()).getMapAreaId();
			if (areaId == -1)
			{
				continue;
			}
			int category = source.areaCategory(areaId);
			if (category == IconGroup.MAP_LINK)
			{
				continue;
			}
			icons.addSprite(areaId, source.areaIcon(areaId));
			int x = location.getPosition().getX();
			int y = location.getPosition().getY();
			spots.add(MapSpot.icon(x, y, floorOf(region, x, y, location.getPosition().getZ()), areaId, category));
		}
		List<MapSpot> all = new ArrayList<>(FoundIcons.find(region, source, spots));
		for (int i = spots.size(); i < all.size(); i++)
		{
			icons.addSprite(all.get(i).getAreaId(), source.areaIcon(all.get(i).getAreaId()));
		}
		boolean linked = addLinkIcons(region, all);
		addTransportIcons(region, all);
		YourPlaces.sawIcons(region.getRegionID(), all);
		icons.addRegion(region.getRegionID(), all);
		return complete && linked;
	}

	/**
	 * The game's map link icon on each link spot in a region that has no icon of its own within {@link #LINK_REACH}
	 * tiles: mostly the ways out of dungeons. A dungeon's entrance usually has its dungeon icon already.
	 */
	private boolean addLinkIcons(Region region, List<MapSpot> all)
	{
		Map<Integer, Integer> links;
		try
		{
			links = source.mapLinks();
		}
		catch (CacheNotReadyException e)
		{
			// the link script not there (still downloading, or gone after a game update): the region is drawn all the
			// same, without its link icons, and its icons are found again later
			return false;
		}
		int linkArea = source.categoryArea(IconGroup.MAP_LINK);
		if (linkArea < 0)
		{
			return true;
		}
		for (int from : links.keySet())
		{
			int x = MapLinks.x(from);
			int y = MapLinks.y(from);
			if ((x >> 6) != region.getRegionX() || (y >> 6) != region.getRegionY())
			{
				continue;
			}
			boolean marked = false;
			for (MapSpot spot : all)
			{
				marked |= spot.getPlane() == MapLinks.plane(from) && Math.abs(spot.getX() - x) <= LINK_REACH
					&& Math.abs(spot.getY() - y) <= LINK_REACH && IconGroup.mayBeEntrance(spot.getCategory());
			}
			if (!marked)
			{
				icons.addSprite(linkArea, source.areaIcon(linkArea));
				all.add(MapSpot.icon(x, y, MapLinks.plane(from), linkArea, IconGroup.MAP_LINK));
			}
		}
		return true;
	}

	/**
	 * A Transportation icon on each place to board a transport that the game's map shows none near (the Keldagrim
	 * ferry's jetties on the River Kelda): a click on it draws where it goes, as on any transport icon.
	 */
	private void addTransportIcons(Region region, List<MapSpot> all)
	{
		int transportArea = source.categoryArea(IconGroup.TRANSPORT);
		if (transportArea < 0)
		{
			return;
		}
		for (WorldPoint at : Transports.boardingSpots())
		{
			if ((at.getX() >> 6) != region.getRegionX() || (at.getY() >> 6) != region.getRegionY())
			{
				continue;
			}
			boolean marked = false;
			for (MapSpot spot : all)
			{
				marked |= spot.getPlane() == at.getPlane()
					&& marksTransport(spot.getCategory(), spot.getX() - at.getX(), spot.getY() - at.getY());
			}
			if (!marked && !transportIconBeside(region, at))
			{
				icons.addSprite(transportArea, source.areaIcon(transportArea));
				all.add(MapSpot.icon(at.getX(), at.getY(), at.getPlane(), transportArea, IconGroup.TRANSPORT));
			}
		}
	}

	/**
	 * True for an icon that already shows a place to board so many tiles off: the game's transport icon or a dock
	 * within {@link #TRANSPORT_REACH}, a farming patch only where it may be a planted spirit tree, within
	 * {@link Transports#NAME_REACH}. A house portal, or a patch further off, shows none.
	 */
	static boolean marksTransport(int category, int dx, int dy)
	{
		IconGroup group = IconGroup.of(category);
		int reach = group == IconGroup.FARMING ? Transports.NAME_REACH
			: category == IconGroup.TRANSPORT || group == IconGroup.SAILING ? TRANSPORT_REACH : -1;
		return Math.max(Math.abs(dx), Math.abs(dy)) <= reach;
	}

	/** True when a neighboring region's objects put such an icon within {@link #TRANSPORT_REACH} of a place to board. */
	private boolean transportIconBeside(Region own, WorldPoint at)
	{
		for (int rx = (at.getX() - TRANSPORT_REACH) >> 6; rx <= (at.getX() + TRANSPORT_REACH) >> 6; rx++)
		{
			for (int ry = (at.getY() - TRANSPORT_REACH) >> 6; ry <= (at.getY() + TRANSPORT_REACH) >> 6; ry++)
			{
				Region near = rx == own.getRegionX() && ry == own.getRegionY() ? null : source.region(rx, ry);
				if (near == null)
				{
					continue;
				}
				for (Location location : near.getLocations())
				{
					int areaId = source.object(location.getId()).getMapAreaId();
					int x = location.getPosition().getX();
					int y = location.getPosition().getY();
					if (areaId != -1 && marksTransport(source.areaCategory(areaId), x - at.getX(), y - at.getY())
						&& floorOf(near, x, y, location.getPosition().getZ()) == at.getPlane())
					{
						return true;
					}
				}
			}
		}
		return false;
	}

	/**
	 * The floor an object on a tile is drawn on: a floor lower over a bridge tile, and where its own ground is flagged
	 * to be drawn a floor lower, as the renderer draws it.
	 */
	static int floorOf(Region region, int x, int y, int z)
	{
		int localX = x - region.getBaseX();
		int localY = y - region.getBaseY();
		boolean lower = (region.getTileSetting(1, localX, localY) & 2) != 0
			|| (region.getTileSetting(z, localX, localY) & 8) != 0;
		return lower && z > 0 ? z - 1 : z;
	}

	/** Averages each square of {@code by} x {@code by} pixels into one, see-through parts included. */
	static BufferedImage shrink(BufferedImage image, int by)
	{
		int w = image.getWidth() / by;
		int h = image.getHeight() / by;
		int[] in = image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
		int[] out = new int[w * h];
		int n = by * by;
		for (int y = 0; y < h; y++)
		{
			for (int x = 0; x < w; x++)
			{
				int a = 0;
				int r = 0;
				int g = 0;
				int b = 0;
				for (int dy = 0; dy < by; dy++)
				{
					int row = (y * by + dy) * image.getWidth() + x * by;
					for (int dx = 0; dx < by; dx++)
					{
						int argb = in[row + dx];
						int alpha = argb >>> 24;
						a += alpha;
						r += (argb >> 16 & 0xFF) * alpha;
						g += (argb >> 8 & 0xFF) * alpha;
						b += (argb & 0xFF) * alpha;
					}
				}
				out[y * w + x] = a == 0 ? 0 : a / n << 24 | r / a << 16 | g / a << 8 | b / a;
			}
		}
		BufferedImage small = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		small.setRGB(0, 0, w, h, out, 0, w);
		return small;
	}
}

/*
 * SPDX-License-Identifier: BSD-2-Clause
 * Copyright (c) 2026, Brettgod1355 <github.com/Brettgod1355>
 * See LICENSE for redistribution conditions and disclaimer.
 */
package com.advancedmap;

import com.advancedmap.cache.MapSprite;
import java.awt.Color;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import lombok.Setter;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.game.AgilityShortcut;

/**
 * The icons on the map: the game's own (found as each region is drawn, no longer drawn into its picture) and the
 * teleports. Works out which are on screen with the player's settings, how each looks (usable, locked, done, hidden)
 * and what its info box says. Regions are added from the render threads; everything else may run on any thread.
 */
@Slf4j
final class MapIcons
{
	/** Icons show from this zoom (screen pixels per tile) in; further out there would be too many to read. */
	static volatile double ICON_ZOOM = 1.25;
	/**
	 * Zoomed in this far, each icon shows on its own floor only (Lumbridge Castle's bank on the floor it is on, not on
	 * the ground); further out, the ground shows every floor's icons, as the game's own map does. From Zoom 15 in
	 * (owner, 2026-11-29: at Zoom 12 it "hides to soon when zooming in and out of lummy castle"): Zoom 14 is 4.86
	 * pixels a tile and Zoom 15 is 6.1.
	 */
	static final double OWN_FLOOR_ZOOM = 6;
	/** Size of a teleport's mark, and the most a game icon is assumed to be, in pixels. */
	static final int TELEPORT_SIZE = 15;

	enum Look
	{
		NORMAL,
		/** An agility shortcut above the player's level, or a teleport spell they can't cast yet. */
		LOCKED,
		/** A quest not started: the player has what it needs, or not. */
		READY,
		NOT_READY,
		/** A quest the player has started. */
		STARTED,
		/** A quest the player has finished. */
		DONE,
		/** Hidden by the player, shown faded while "Show hidden icons" is on. */
		HIDDEN
	}

	/** An icon on screen: where it is drawn and how. */
	@Value
	static class Shown
	{
		MapSpot spot;
		Rectangle bounds;
		Look look;
	}

	/** One line of an info box. */
	@Value
	static class Line
	{
		String text;
		Color color;
	}

	static final Color GOOD = new Color(0x7FD36B);
	static final Color BAD = new Color(0xFF6B5B);
	/** A quest under way, or a recommended level not reached: worth knowing, stopping nobody. */
	static final Color PART = new Color(0xFFD75E);
	static final Color PLAIN = new Color(0xE8E2D0);
	static final Color QUIET = new Color(0xA8A090);

	private static final List<MapSpot> TELEPORTS;

	static
	{
		List<MapSpot> teleports = new ArrayList<>();
		for (Teleport teleport : Teleport.values())
		{
			teleports.add(MapSpot.teleport(teleport));
		}
		TELEPORTS = Collections.unmodifiableList(teleports);
	}

	private final Map<Integer, List<MapSpot>> byRegion = new ConcurrentHashMap<>();
	private final Map<Integer, BufferedImage> images = new ConcurrentHashMap<>();
	private final Map<Integer, BufferedImage> grayImages = new ConcurrentHashMap<>();
	/** The teleports' pictures grayed, by file. */
	private final Map<String, BufferedImage> grayTeleports = new ConcurrentHashMap<>();
	// setter: Hands over the game's item pictures already on a disc ({@link #onDisc}), by item id; null while one is loading. The plugin's, which reads them from the client.
	@Setter
	private volatile java.util.function.IntFunction<BufferedImage> itemPictures = id -> null;
	// setter: The map area whose icon is the game's minigame icon, once the game's tables are read.
	@Setter
	private volatile int minigameArea = -1;
	/** The variables of the unlocks found so far, for {@link Progress} to read. */
	private final Set<Integer> watchedVars = ConcurrentHashMap.newKeySet();

	/**
	 * The game's icons Advanced Map leaves out, from {@code removed-icons.tsv} (x, y, plane): a second copy of a place
	 * the game's map keeps on a map space of its own (the Gnome Restaurant's; owner, 2026-11-07).
	 */
	private static final Set<WorldPoint> REMOVED = removedTiles();

	/** The list's tiles, read once; a row that is no tile leaves nothing out. */
	private static Set<WorldPoint> removedTiles()
	{
		Set<WorldPoint> out = new java.util.HashSet<>();
		for (String[] row : DataFiles.rows("removed-icons.tsv"))
		{
			try
			{
				out.add(new WorldPoint(Integer.parseInt(row[0].trim()), Integer.parseInt(row[1].trim()),
					Integer.parseInt(row[2].trim())));
			}
			catch (RuntimeException e)
			{
				// skipped
			}
		}
		return out;
	}

	static boolean removed(MapSpot spot)
	{
		return REMOVED.contains(spot.point());
	}

	/** Keeps a drawn region's icons, but those the list leaves out. Render threads. */
	void addRegion(int regionId, List<MapSpot> spots)
	{
		List<MapSpot> kept = new ArrayList<>();
		for (MapSpot spot : spots)
		{
			if (removed(spot))
			{
				continue;
			}
			kept.add(spot);
			if (spot.getUnlock() != null)
			{
				watchedVars.add(spot.getUnlock().getVariable());
			}
		}
		byRegion.put(regionId, Collections.unmodifiableList(kept));
	}

	/** Every teleport's icon. */
	static List<MapSpot> teleports()
	{
		return TELEPORTS;
	}

	/** Every icon found so far, on every map and floor (not the teleports), and the added ones, made here if not yet. */
	List<MapSpot> allSpots(Progress progress)
	{
		List<MapSpot> out = new ArrayList<>();
		for (List<MapSpot> spots : byRegion.values())
		{
			out.addAll(spots);
		}
		out.addAll(added(progress));
		return out;
	}

	/**
	 * Icons Advanced Map adds where the game's map has none, from {@code added-icons.tsv}: x, y, plane, the kind as the
	 * game's map key names it ("Mining shop"), what it is (the Blast Furnace's shops; owner, 2026-11-14). In a data
	 * file, so another costs no tokens.
	 */
	private static final List<String[]> ADDED = DataFiles.rows("added-icons.tsv");
	/**
	 * What an icon's box says besides, by the name the box shows, from {@code icon-notes.tsv}: the name, then its lines
	 * with ";" between them. A minigame's description, what it needs and its rewards (owner, 2026-11-29), which
	 * every icon of that minigame then shows. In a data file, so another costs no tokens; a test keeps every row
	 * to its two fields.
	 */
	private static final List<String[]> NOTES = DataFiles.rows("icon-notes.tsv");
	/** The game's icon kinds and the map area of each one's picture, once read. */
	@Setter
	private volatile Map<Integer, Integer> kindAreas;
	/** The farming icons of the sites with something ready, as last read; null while farming status is off. */
	private volatile List<MapSpot> readyFarms;

	/**
	 * The farming sites' patches as just read (null with farming status off): the icons of the sites with
	 * something ready are picked out here, once a reading, not on every far-out paint.
	 */
	void setFarming(Map<Farming.Site, List<Farming.Reading>> farms)
	{
		List<MapSpot> ready = null;
		if (farms != null)
		{
			ready = new ArrayList<>();
			for (List<MapSpot> spots : byRegion.values())
			{
				for (MapSpot spot : spots)
				{
					if (spot.getGroup() == IconGroup.FARMING
						&& Farming.statusNear(spot.getX(), spot.getY(), farms) == Farming.Status.READY)
					{
						ready.add(spot);
					}
				}
			}
		}
		readyFarms = ready;
	}
	/** The added icons, made once the kinds' names are known; null until then. */
	private volatile List<MapSpot> added;

	/** The added icons, each with the game's picture of its kind; none until the kinds and their names are read. */
	private List<MapSpot> added(Progress progress)
	{
		List<MapSpot> made = added;
		Map<Integer, Integer> areas = kindAreas;
		// not before the kinds' names are read: by any one kind's name it would wait for ever on a kind with none
		if (made != null || areas == null || areas.isEmpty() || progress.getCategoryNames().isEmpty())
		{
			return made == null ? Collections.emptyList() : made;
		}
		List<MapSpot> out = new ArrayList<>();
		for (String[] row : ADDED)
		{
			try
			{
				Map.Entry<Integer, Integer> kind = areas.entrySet().stream()
					.filter(e -> row[3].trim().equalsIgnoreCase(progress.categoryName(e.getKey()))).findFirst()
					.orElse(null);
				if (kind == null)
				{
					log.debug("added-icons.tsv: no icon kind of the game's is named {}", row[3]);
					continue;
				}
				out.add(MapSpot.icon(Integer.parseInt(row[0].trim()), Integer.parseInt(row[1].trim()),
					Integer.parseInt(row[2].trim()), kind.getValue(), kind.getKey()));
			}
			catch (RuntimeException e)
			{
				// a row that is no icon adds nothing: the others still show
			}
		}
		added = out;
		return out;
	}

	/** The variables of the unlocks found so far. */
	Set<Integer> watchedVars()
	{
		return Collections.unmodifiableSet(watchedVars);
	}

	/** Keeps the picture of a map area's icon. Render threads. */
	void addSprite(int areaId, MapSprite sprite)
	{
		if (sprite != null && !images.containsKey(areaId))
		{
			images.put(areaId, toImage(sprite));
		}
	}

	/** The picture of a game icon, gray when {@code gray}; null while it is not known. */
	BufferedImage image(int areaId, boolean gray)
	{
		BufferedImage image = images.get(areaId);
		if (image == null || !gray)
		{
			return image;
		}
		return grayImages.computeIfAbsent(areaId, k -> grayed(image));
	}

	/**
	 * A teleport's picture, gray when {@code gray} (a locked spell or item): RuneLite's, the item's from the game, or the
	 * game's minigame icon; null when it has none, or while it is loading.
	 */
	BufferedImage teleportPicture(Teleport teleport, boolean gray)
	{
		BufferedImage picture = teleport.picture();
		if (picture == null && teleport.iconItem() >= 0)
		{
			picture = itemPictures.apply(teleport.iconItem());
		}
		else if (picture == null && Teleport.MINIGAME_ICON.equals(teleport.getIcon()) && minigameArea >= 0)
		{
			picture = images.get(minigameArea);
		}
		if (picture == null || !gray)
		{
			return picture;
		}
		BufferedImage shown = picture;
		return grayTeleports.computeIfAbsent(teleport.getIcon(), k -> grayed(shown));
	}

	/** RuneLite's teleport icon's size: an item's picture is put on a disc of it. */
	static final int DISC = 15;
	/** How big the item stands on the disc, at most. */
	private static final int DISC_ITEM = 10;

	/**
	 * An item's picture on a gray disc with a dark rim, as RuneLite's world map draws its teleport items: the
	 * picture's empty margin cut off and the item shrunk, evenly, to fit the middle.
	 */
	static BufferedImage onDisc(BufferedImage item)
	{
		BufferedImage disc = new BufferedImage(DISC, DISC, BufferedImage.TYPE_INT_ARGB);
		double r = DISC / 2.0;
		for (int y = 0; y < DISC; y++)
		{
			for (int x = 0; x < DISC; x++)
			{
				if (inDisc(x, y))
				{
					boolean rim = !inDisc(x - 1, y) || !inDisc(x + 1, y) || !inDisc(x, y - 1) || !inDisc(x, y + 1);
					disc.setRGB(x, y, rim ? 0xFF000001 : 0xFFBFBFBF);
				}
			}
		}
		int minX = item.getWidth();
		int minY = item.getHeight();
		int maxX = -1;
		int maxY = -1;
		for (int y = 0; y < item.getHeight(); y++)
		{
			for (int x = 0; x < item.getWidth(); x++)
			{
				if ((item.getRGB(x, y) >>> 24) != 0)
				{
					minX = Math.min(minX, x);
					minY = Math.min(minY, y);
					maxX = Math.max(maxX, x);
					maxY = Math.max(maxY, y);
				}
			}
		}
		if (maxX < 0)
		{
			return disc;
		}
		int w = maxX - minX + 1;
		int h = maxY - minY + 1;
		double scale = Math.min(1.0, (double) DISC_ITEM / Math.max(w, h));
		int sw = Math.max(1, (int) Math.round(w * scale));
		int sh = Math.max(1, (int) Math.round(h * scale));
		// averaged, not sampled: a 36 pixel picture shrunk to 10 keeps its shape
		java.awt.Image small = item.getSubimage(minX, minY, w, h).getScaledInstance(sw, sh, java.awt.Image.SCALE_AREA_AVERAGING);
		java.awt.Graphics2D g = disc.createGraphics();
		g.drawImage(small, (int) Math.round(r - sw / 2.0), (int) Math.round(r - sh / 2.0), null);
		g.dispose();
		return disc;
	}

	/** True for a pixel of the disc: within its circle, half a pixel past its edge. */
	private static boolean inDisc(int x, int y)
	{
		double dx = x - (DISC - 1) / 2.0;
		double dy = y - (DISC - 1) / 2.0;
		return x >= 0 && y >= 0 && x < DISC && y < DISC && dx * dx + dy * dy <= (DISC / 2.0) * (DISC / 2.0);
	}

	/**
	 * The icons to draw on a view of a floor, bottom first, with their looks: those of the groups turned on, minus
	 * hidden ones (shown faded instead while {@code showHidden}) and finished quests when the player hides them. A
	 * floor shows its own icons; the ground on the surface also the floors' above while zoomed out past
	 * {@link #OWN_FLOOR_ZOOM}. Not underground, where the ground can be empty under a whole dungeon, and the icons on
	 * it made that look like a missing map (the Underground Pass; issue 9, owner, 2026-12-13). None
	 * with icons turned off; zoomed out past {@link #ICON_ZOOM}, only the farming icons of the sites with something
	 * ready, when the settings keep those in view.
	 */
	List<Shown> visible(MapViewport.View view, MapArea area, int plane, MapSettings settings, Progress progress)
	{
		return visible(view, area, plane, settings, progress, settings.isReadyIcon());
	}

	/**
	 * As above, the ready farming icons kept in view far out only when {@code ready}: whatever the settings say
	 * for the places their rings go, never in a dungeon's small preview.
	 */
	List<Shown> visible(MapViewport.View view, MapArea area, int plane, MapSettings settings, Progress progress,
		boolean ready)
	{
		List<Shown> out = new ArrayList<>();
		boolean far = view.zoom < ICON_ZOOM;
		List<MapSpot> farms = readyFarms;
		if (settings.isIconsOff() || far && (farms == null || !ready))
		{
			return out;
		}
		boolean everyFloor = plane == 0 && area == MapArea.SURFACE && view.zoom < OWN_FLOOR_ZOOM;
		if (far)
		{
			for (MapSpot spot : farms)
			{
				if (everyFloor || spot.getPlane() == plane)
				{
					add(out, spot, view, area, settings, progress);
				}
			}
			return out;
		}
		// icons a little off screen can still reach into it; more so when drawn bigger
		int margin = TELEPORT_SIZE * MapSettings.MAX_ICON_SCALE / 100;
		int rx0 = (int) Math.floor(view.worldX(-margin) / 64);
		int rx1 = (int) Math.floor(view.worldX(view.width + margin) / 64);
		int ry0 = (int) Math.floor(view.worldY(view.height + margin) / 64);
		int ry1 = (int) Math.floor(view.worldY(-margin) / 64);
		for (int rx = rx0; rx <= rx1; rx++)
		{
			for (int ry = ry0; ry <= ry1; ry++)
			{
				List<MapSpot> spots = byRegion.get(rx << 8 | ry);
				if (spots != null)
				{
					for (MapSpot spot : spots)
					{
						if ((everyFloor || spot.getPlane() == plane) && !markedNearby(spot, rx, ry))
						{
							add(out, spot, view, area, settings, progress);
						}
					}
				}
			}
		}
		for (MapSpot spot : TELEPORTS)
		{
			if (everyFloor || spot.getPlane() == plane)
			{
				add(out, spot, view, area, settings, progress);
			}
		}
		for (MapSpot spot : added(progress))
		{
			if (everyFloor || spot.getPlane() == plane)
			{
				add(out, spot, view, area, settings, progress);
			}
		}
		return out;
	}

	private void add(List<Shown> out, MapSpot spot, MapViewport.View view, MapArea area, MapSettings settings,
		Progress progress)
	{
		if (!settings.shows(spot) || MapArea.of(spot.getY()) != area)
		{
			return;
		}
		Look look = look(spot, settings, progress);
		if (look == null)
		{
			return;
		}
		int width = TELEPORT_SIZE;
		int height = TELEPORT_SIZE;
		BufferedImage picture = spot.getTeleport() == null ? null : teleportPicture(spot.getTeleport(), false);
		if (picture != null)
		{
			width = picture.getWidth();
			height = picture.getHeight();
		}
		else if (spot.getTeleport() == null)
		{
			BufferedImage image = images.get(spot.getAreaId());
			if (image == null)
			{
				return;
			}
			width = image.getWidth();
			height = image.getHeight();
		}
		width = Math.max(1, Math.round(width * settings.getIconScale() / 100f));
		height = Math.max(1, Math.round(height * settings.getIconScale() / 100f));
		int cx = (int) Math.round(view.screenX(spot.getX() + 0.5));
		int cy = (int) Math.round(view.screenY(spot.getY() + 0.5));
		if (cx < -width || cy < -height || cx > view.width + width || cy > view.height + height)
		{
			return;
		}
		out.add(new Shown(spot, new Rectangle(cx - width / 2, cy - height / 2, width, height), look));
	}

	/**
	 * True for a bank Advanced Map found that a bank icon of the game's in a neighboring region turns out to stand
	 * for (the region's own icons were checked when it was found).
	 */
	private boolean markedNearby(MapSpot spot, int regionX, int regionY)
	{
		if (spot.getCluster() == null)
		{
			return false;
		}
		for (int rx = regionX - 1; rx <= regionX + 1; rx++)
		{
			for (int ry = regionY - 1; ry <= regionY + 1; ry++)
			{
				List<MapSpot> spots = rx == regionX && ry == regionY ? null : byRegion.get(rx << 8 | ry);
				if (spots != null && FoundIcons.nearGameBank(spots, spot.getCluster()))
				{
					return true;
				}
			}
		}
		return false;
	}

	/** How a spot looks, or null when it is not drawn at all. */
	static Look look(MapSpot spot, MapSettings settings, Progress progress)
	{
		if (settings.isHidden(spot))
		{
			return settings.isShowHidden() ? Look.HIDDEN : null;
		}
		Unlock unlock = spot.getUnlock();
		if (unlock != null)
		{
			int value = progress.value(unlock.getVariable());
			if (spot.getUnlockable() == null)
			{
				// a chest of a game event: a bank only on some days, and nothing to say about it on others
				return unlock.isOpen(value) ? Look.NORMAL : null;
			}
			// grayed only once the player's value is read (a few ticks after its region is first drawn)
			if (value >= 0 && !unlock.isOpen(value) && settings.isMarkLocked() && progress.isLoggedIn())
			{
				return Look.LOCKED;
			}
		}
		Progress.QuestInfo quest = quest(spot, progress);
		if (quest != null && quest.getState() == QuestState.FINISHED)
		{
			return settings.isHideCompletedQuests() ? null : Look.DONE;
		}
		if (quest != null && quest.getState() == QuestState.IN_PROGRESS)
		{
			return Look.STARTED;
		}
		if (quest != null && settings.isMarkLocked() && progress.isLoggedIn())
		{
			return quest.isReady() ? Look.READY : Look.NOT_READY;
		}
		if (settings.isMarkLocked() && progress.isLoggedIn() && isLocked(spot, progress))
		{
			return Look.LOCKED;
		}
		return Look.NORMAL;
	}

	/**
	 * The twenty teleports and transport stops nearest a tile, on that tile's own map, nearest first, as list rows:
	 * its name, how many tiles off in a straight line ("N direct"; "N tiles" is kept for a walk Shortest Path
	 * found, so that turning that plugin off changes the word with the number: owner, 2026-12-02), and in red what
	 * a spell the player cannot cast yet needs
	 * (owner, 2026-11-29: a right click option "Nearest teleport" with "how many tiles away they are", then "fairy
	 * rings, spirit trees and charter ships" too). The list shows the first ten; the rest are there for
	 * {@link #routed}, which may bring one of them up. A click on a row moves the map to where it lands. A teleport
	 * the player has hidden is left out.
	 */
	static List<SideList.Row> nearestTeleports(WorldPoint from, MapSettings settings, Progress progress)
	{
		List<SideList.Row> rows = new ArrayList<>();
		for (MapSpot spot : TELEPORTS)
		{
			if (look(spot, settings, progress) != null && spot.getTeleport().getType() != Teleport.Type.ALTAR)
			{
				Quest quest = requiredQuest(spot.getTeleport());
				WorldPoint to = spot.point();
				rows.add(new SideList.Row(name(spot, progress), to.distanceTo2D(from) + " direct",
					look(spot, settings, progress) != Look.LOCKED ? null : "Needs " + spot.getTeleport().getMagicLevel()
						+ " Magic" + (quest == null ? "" : "; " + quest.getName()),
					look(spot, settings, progress) != Look.LOCKED ? null : BAD, to, null));
			}
		}
		// and where a fairy ring, a spirit tree, a ship or any other transport lands (owner, 2026-11-29)
		for (Transports.Destination stop : Transports.landings())
		{
			rows.add(new SideList.Row(stop.title(), stop.getPoint().distanceTo2D(from) + " direct", null, null,
				stop.getPoint(), null));
		}
		rows.removeIf(row -> MapArea.of(row.getPoint().getY()) != MapArea.of(from.getY()));
		rows.sort(java.util.Comparator.comparingInt(row -> row.getPoint().distanceTo2D(from)));
		// a ship's port is listed once, though every other port sails to it
		return rows.stream().distinct().limit(20).collect(java.util.stream.Collectors.toList());
	}

	/**
	 * Shortest Path's answer to "the route from this row's landing to the spot" (owner, 2026-12-02: not a straight
	 * line, "since that doesn't account for barriers in the way"): when that route is walked the whole way
	 * ({@link #onFoot}), the row's note becomes its tiles, and the rows are sorted again, those walked first, the
	 * shortest first. A route that leaves the landing by another teleport is not that landing's distance (seen
	 * in game: Edgeville "23 tiles" from the Grand Exchange, which was a Ring of wealth and a short walk; the owner:
	 * "not showing the correct tiles"), so such a row keeps its straight line below the walked ones, as does one
	 * with no route found. No row is dropped: those were, for two days, and with a Grand Exchange teleport carried
	 * the list there fell to four (owner, 2026-12-04: "i think I don't want them to drop the ones its dropping and
	 * would rather them show", "everywhere"). The answer's id is the row itself, so the answer to an older list's
	 * question changes nothing. False when nothing changed.
	 */
	static boolean routed(List<SideList.Row> rows, Map<String, Object> answer)
	{
		Object path = answer.get("path");
		for (int i = 0; i < rows.size(); i++)
		{
			SideList.Row row = rows.get(i);
			if (row == answer.get("id"))
			{
				int tiles = path instanceof List ? onFoot((List<?>) path) : -1;
				log.debug("nearby teleports: {} | reached {} | {} | {} on foot", row.getText(),
					answer.get("reached"), answer.get("reason"), tiles);
				if (!Boolean.TRUE.equals(answer.get("reached")) || tiles < 0)
				{
					return false;
				}
				rows.set(i, new SideList.Row(row.getText(), tiles + " tiles", row.getSub(), row.getSubColor(),
					row.getPoint(), tiles));
				rows.sort(java.util.Comparator.comparingInt(each -> each.getTarget() instanceof Integer
					? (Integer) each.getTarget() : Integer.MAX_VALUE));
				return true;
			}
		}
		return false;
	}

	/**
	 * The Nearby teleports rows with each transport's landing moved onto that transport's icon, for the rings: a
	 * canoe lands a few tiles from its station and a fairy ring's icon stands beside the ring, so a ring round the
	 * landing sat off the icon or round nothing (owner, 2026-12-02: "the circles aren't always centered around the
	 * teleport properly and the canoe circle is completely off circling nothing"). The icon is the nearest one
	 * within {@link Transports#REACH} tiles that is a transport of the row's kind; a row with none, and a
	 * teleport's, whose icon is its landing, stays.
	 */
	List<SideList.Row> onIcons(List<SideList.Row> rows)
	{
		List<SideList.Row> out = new ArrayList<>();
		for (SideList.Row row : rows)
		{
			WorldPoint at = row.getPoint();
			WorldPoint best = at;
			int reach = Transports.REACH + 1;
			for (int region = 0; region < 9; region++)
			{
				for (MapSpot spot : byRegion.getOrDefault((at.getX() >> 6) + region / 3 - 1 << 8
					| (at.getY() >> 6) + region % 3 - 1, Collections.emptyList()))
				{
					WorldPoint icon = spot.point();
					if (icon.distanceTo(at) < reach && Transports.from(spot).stream()
						.anyMatch(to -> row.getText().startsWith(to.getKind())))
					{
						best = icon;
						reach = icon.distanceTo(at);
					}
				}
			}
			out.add(new SideList.Row(row.getText(), null, null, null, best, null));
		}
		return out;
	}

	/**
	 * The tiles of a route that is walked the whole way, its doors, stairs and shortcuts included (none of those
	 * moves the player more than twelve tiles); -1 for a route with a longer hop in it: a teleport, a boat, a
	 * fairy ring.
	 */
	static int onFoot(List<?> path)
	{
		int tiles = 0;
		for (int i = 1; i < path.size(); i++)
		{
			if (!(path.get(i - 1) instanceof WorldPoint) || !(path.get(i) instanceof WorldPoint))
			{
				return -1;
			}
			int hop = ((WorldPoint) path.get(i - 1)).distanceTo2D((WorldPoint) path.get(i));
			if (hop > 12)
			{
				return -1;
			}
			tiles += hop;
		}
		return tiles;
	}

	/** True for a shortcut above the player's Agility or a teleport spell they can't cast. Needs the player's levels. */
	static boolean isLocked(MapSpot spot, Progress progress)
	{
		if (spot.getShortcut() != null)
		{
			return progress.level(Skill.AGILITY) < spot.getShortcut().getLevel();
		}
		Teleport teleport = spot.getTeleport();
		if (teleport != null && teleport.getType().isSpell())
		{
			Quest quest = requiredQuest(teleport);
			return progress.level(Skill.MAGIC) < teleport.getMagicLevel()
				|| quest != null && progress.state(quest) != QuestState.FINISHED;
		}
		return false;
	}

	/** The quest a teleport spell or an altar needs, or null: the spellbook's quest, or its own from the list. */
	static Quest requiredQuest(Teleport teleport)
	{
		switch (teleport.getType())
		{
			case ANCIENT_MAGICKS:
				return Quest.DESERT_TREASURE_I;
			case LUNAR_MAGIC:
				return Quest.LUNAR_DIPLOMACY;
			default:
				return teleport.getQuest();
		}
	}

	/** The topmost icon under a screen point, or null. */
	static Shown at(List<Shown> shown, int x, int y)
	{
		for (int i = shown.size() - 1; i >= 0; i--)
		{
			if (shown.get(i).getBounds().contains(x, y))
			{
				return shown.get(i);
			}
		}
		return null;
	}

	/** An icon's name: the quest, the shortcut, the teleport, or the game's name for its kind. */
	static String name(MapSpot spot, Progress progress)
	{
		if (spot.getKey().startsWith("s"))
		{
			// a monster's or ground item's mark
			return spot.getDetail();
		}
		if (spot.getTeleport() != null)
		{
			return spot.getTeleport().title();
		}
		if (spot.getUnlockable() != null)
		{
			return spot.getUnlockable().label;
		}
		Progress.QuestInfo quest = spot.getCategory() == IconGroup.QUEST ? progress.getQuestsByIcon().get(spot.getAreaId())
			: null;
		if (quest != null)
		{
			return quest.getName();
		}
		if (spot.getShortcut() != null)
		{
			return spot.getShortcut().getDescription();
		}
		// which fairy ring, spirit tree or cart: the game's map calls them all "Transportation"
		String transport = Transports.stopTitle(spot);
		if (transport == null)
		{
			transport = Transports.iconName(spot);
		}
		if (transport != null)
		{
			return transport;
		}
		// one Advanced Map names itself: the game's map gives only its kind ("Furnace" for the Ancient Furnace)
		NamedIcons.Named named = spot.getTeleport() == null ? NamedIcons.at(spot.getX(), spot.getY(), spot.getPlane())
			: null;
		if (named != null)
		{
			return named.getName();
		}
		// which minigame: the game's map calls them all "Minigame"
		String minigame = spot.getCategory() == IconGroup.MINIGAME
			? MapSearch.minigameNear(spot.getX(), spot.getY()) : null;
		if (minigame != null)
		{
			return minigame;
		}
		String name = progress.categoryName(spot.getCategory());
		// which tree: the game's map calls them all "Rare trees" (owner, 2026-12-04: "it would say Maple trees at the
		// top instead of rare trees")
		List<RareTrees.Tree> trees = RARE_TREES.equalsIgnoreCase(name) ? trees(spot) : Collections.emptyList();
		if (trees.size() == 1)
		{
			return trees.get(0).getName() + "s";
		}
		return name != null ? name : "Map icon";
	}

	/** The trees a rare trees icon stands for, as RuneLite's own map says; Prifddinas's are listed at the city's tiles. */
	private static List<RareTrees.Tree> trees(MapSpot spot)
	{
		WorldPoint tile = Prifddinas.toCity(spot.point());
		return RareTrees.near(tile.getX(), tile.getY(), tile.getPlane());
	}

	/** The game's name for the mining site icons' category. */
	static final String MINING_SITE = "Mining site";
	/** The game's name for the rare trees icons' category. */
	static final String RARE_TREES = "Rare trees";
	/** The game's names for the fishing spot and hunter area icons' categories. */
	static final String FISHING_SPOT = "Fishing spot";
	static final String HUNTER = "Hunter training";

	/** The game's names for its Sailing icons where a boat docks. */
	static final String DOCKING_POINT = "Docking point";
	static final String PORT = "Port";

	/**
	 * A need's line: green once the player has it (a diary done), red until then, plain while logged out or when it is
	 * only told (owner, 2026-11-07: "have the diary step be red (not done) or green (completed)").
	 */
	static Line needLine(Shortcuts.Need need, Progress progress)
	{
		int has = need.getVarbit() < 0 || !progress.isLoggedIn() ? -1 : progress.value(need.getVarbit());
		return new Line(need.getText(), has < 0 ? PLAIN : has > 0 ? GOOD : BAD);
	}

	/** The lines of an icon's info box, after its name. */
	static List<Line> info(MapSpot spot, Progress progress, boolean hidden, FloorNumbers floors)
	{
		List<Line> lines = new ArrayList<>();
		Progress.QuestInfo quest = quest(spot, progress);
		if (quest != null)
		{
			questInfo(lines, quest);
		}
		else if (spot.getShortcut() != null)
		{
			AgilityShortcut shortcut = spot.getShortcut();
			lines.add(new Line(spot.getCategory() == IconGroup.AGILITY_SHORTCUT_ONE_WAY ? "Agility shortcut, one way"
				: "Agility shortcut", QUIET));
			levelLine(lines, Skill.AGILITY, shortcut.getLevel(), progress);
			if (Shortcuts.needs(shortcut) != null)
			{
				lines.add(needLine(Shortcuts.needs(shortcut), progress));
			}
		}
		else if (spot.getTeleport() != null)
		{
			teleportInfo(lines, spot.getTeleport(), progress);
		}
		else if (spot.getUnlockable() != null)
		{
			unlockInfo(lines, spot, progress);
		}
		else if (spot.getDetail() != null)
		{
			lines.add(new Line(spot.getDetail() + ", not on the game's own map", QUIET));
		}
		if (MINING_SITE.equals(progress.categoryName(spot.getCategory())))
		{
			// what RuneLite's own map shows here, which the game's map leaves out
			for (String rocks : MiningSites.rocksNear(spot.getX(), spot.getY(), spot.getPlane()))
			{
				lines.add(new Line(rocks, PLAIN));
			}
		}
		// the game's own tile, in Prifddinas the city's
		WorldPoint tile = Prifddinas.toCity(spot.point());
		if (RARE_TREES.equalsIgnoreCase(progress.categoryName(spot.getCategory())))
		{
			// which trees, as RuneLite's own map says; the game's map leaves it out too. One kind is the box's name
			// already.
			List<RareTrees.Tree> trees = trees(spot);
			for (RareTrees.Tree tree : trees)
			{
				if (trees.size() > 1)
				{
					lines.add(new Line(tree.getName(), PLAIN));
				}
				levelLine(lines, Skill.WOODCUTTING, tree.getLevel(), progress);
			}
		}
		String category = progress.categoryName(spot.getCategory());
		boolean fishing = FISHING_SPOT.equalsIgnoreCase(category);
		if (fishing || HUNTER.equalsIgnoreCase(category))
		{
			// what is caught there, from the list the search uses (RuneLite's own map shows it; the game's does not)
			MapSearch.SkillSpot near = MapSearch.skillNear(fishing, spot.getX(), spot.getY(), spot.getPlane());
			if (near != null)
			{
				for (String what : near.getWhat())
				{
					lines.add(new Line(what, PLAIN));
				}
				if (!fishing)
				{
					levelLine(lines, Skill.HUNTER, near.getLevel(), progress);
				}
			}
		}
		NamedIcons.Named named = spot.getTeleport() == null ? NamedIcons.at(spot.getX(), spot.getY(), spot.getPlane())
			: null;
		if (named != null)
		{
			// what a place Advanced Map names needs: an Agility course's level, the game's map gives only "Agility
			// training" (owner, 2026-11-08: "agility courses aren't showing the name of lvl req")
			for (NamedIcons.Need need : named.getNeeds())
			{
				if (!need.getLabel().isEmpty())
				{
					lines.add(new Line(need.getLabel(), PLAIN));
				}
				levelLine(lines, need.getSkill(), need.getLevel(), progress);
			}
		}
		if (DOCKING_POINT.equalsIgnoreCase(category) || PORT.equalsIgnoreCase(category))
		{
			// where a boat docks here and what that needs, which the game's map leaves out
			SailingDocks.Dock dock = SailingDocks.near(spot.getX(), spot.getY());
			if (dock != null)
			{
				lines.add(new Line(dock.getName(), PLAIN));
				levelLine(lines, Skill.SAILING, dock.getLevel(), progress);
				questLine(lines, dock.getQuest(), dock.isPart(), progress);
				if (!dock.getNote().isEmpty())
				{
					lines.add(new Line(dock.getNote(), PLAIN));
				}
			}
		}
		lines.add(new Line(tile.getPlane() > 0 ? tile.getX() + ", " + tile.getY() + ", " + floors.name(tile.getPlane())
			: tile.getX() + ", " + tile.getY(), QUIET));
		if (hidden)
		{
			// how to hide an icon or open its wiki page is on the help page, not under every icon (owner, 2026-11-11)
			lines.add(new Line("Hidden: right-click to unhide", QUIET));
		}
		return lines;
	}

	/**
	 * An icon's wiki page: the one {@code named-icons.tsv} gives it, else a wiki search for the name its box shows,
	 * which opens the page of that name when there is one (a quest, a teleport, "Bank") and lists the nearest ones
	 * otherwise (owner, 2026-11-08: a wiki link on every icon). A teleport by an item or object searches for that alone,
	 * as "Goblin village sphere: Goblin Village" is no page but "Goblin village sphere" is (owner, 2026-11-10).
	 */
	/**
	 * What the list on the right says of an icon, from icon-notes.tsv by the name its box shows: a minigame's
	 * description, what it needs and its rewards, each a row that wraps; a part from "#" on is a heading. Empty for an
	 * icon with no row there (owner, 2026-11-29: "more of an info box at the top right corner like how bosses are").
	 */
	static List<SideList.Row> notes(MapSpot spot, Progress progress)
	{
		List<SideList.Row> rows = new ArrayList<>();
		String name = name(spot, progress);
		Progress.QuestInfo quest = quest(spot, progress);
		if (quest != null)
		{
			questRows(rows, quest, progress);
		}
		if (quest == null || quest.getState() != QuestState.FINISHED)
		{
			noteRows(rows, name, quest != null, progress);
		}
		if (quest != null && quest.getState() != QuestState.FINISHED)
		{
			// the parts of a quest the game has as quests of their own, in its order (Recipe for Disaster's)
			String parts = name + " - ";
			progress.getQuestsByIcon().keySet().stream().filter(key -> key < 0).sorted(java.util.Comparator.reverseOrder())
				.map(progress.getQuestsByIcon()::get).filter(part -> part.getName().startsWith(parts)).forEach(part ->
				{
					rows.add(SideList.Row.heading(part.getName().substring(parts.length())));
					needRows(rows, null, part, parts, progress);
				});
		}
		Shops.Shop shop = rows.isEmpty() ? null : Shops.of(spot);
		if (shop != null)
		{
			// the keeper of a shop gives the quest: the box is the quest's, the shop one click on (owner, 2026-12-14)
			rows.add(new SideList.Row("Also here: " + shop.getName(), "", null, null, shop.getPoint(), shop));
		}
		return rows;
	}

	/** What {@code icon-notes.tsv} has under a name; a quest's levels and quests in the player's green or red. */
	private static void noteRows(List<SideList.Row> rows, String name, boolean quest, Progress progress)
	{
		for (String[] row : NOTES)
		{
			if (row[0].equals(name))
			{
				for (String note : row[1].split(";"))
				{
					List<Line> line = new ArrayList<>();
					boolean part = note.startsWith("Part of ");
					String what = note.replaceFirst("^(Part of|\\d+) ", "");
					if (quest && !part && !what.equals(note) && Progress.isLevel(what))
					{
						levelLine(line, what, Integer.parseInt(note.substring(0, note.indexOf(' '))), progress.have(what), progress);
					}
					else if (quest)
					{
						java.util.Arrays.stream(Quest.values()).filter(other -> other.getName().equals(what))
							.forEach(other -> questLine(line, other, part, progress));
					}
					addRows(rows, null, line);
					if (line.isEmpty())
					{
						rows.add(note.startsWith("#") ? SideList.Row.heading(note.substring(1))
							: new SideList.Row(note, null, null, null, null, null));
					}
				}
			}
		}
	}

	/** Under a heading, what a quest needs, green or red, but its own parts ({@code parts}); done or under way first. */
	private static void needRows(List<SideList.Row> rows, String heading, Progress.QuestInfo quest, String parts,
		Progress progress)
	{
		List<Line> needs = new ArrayList<>();
		if (heading == null && quest.getState() == QuestState.FINISHED)
		{
			needs.add(new Line("Completed", GOOD));
		}
		else
		{
			if (heading == null && quest.getState() == QuestState.IN_PROGRESS)
			{
				needs.add(new Line("In progress", PART));
			}
			quest.getLevels().forEach((need, level) -> levelLine(needs, need, level, progress.have(need), progress));
			quest.getQuests().stream().filter(other -> parts == null || other == null || !other.getName().startsWith(parts))
				.forEach(other -> questLine(needs, other, false, progress));
		}
		addRows(rows, heading, needs);
		if (heading == null && quest.getState() != QuestState.FINISHED)
		{
			noteRows(rows, quest.getName(), true, progress);
		}
	}

	static String wikiUrl(MapSpot spot, Progress progress)
	{
		// a monster or ground item by its own name, never the named icon it stands beside
		NamedIcons.Named named = spot.getTeleport() == null && !spot.getKey().startsWith("s")
			? NamedIcons.at(spot.getX(), spot.getY(), spot.getPlane()) : null;
		if (named != null)
		{
			return MonsterInfo.WIKI + named.getWikiPage();
		}
		Teleport teleport = spot.getTeleport();
		// without a note in brackets: "Canoe (No departure)" is the page "Canoe"
		String search = teleport != null && teleport.getItem() != null
			? teleport.getItem().replaceFirst(" \\([^)]*\\)$", "") : name(spot, progress);
		return "https://oldschool.runescape.wiki/?search="
			+ java.net.URLEncoder.encode(search, java.nio.charset.StandardCharsets.UTF_8);
	}

	/** Opens an icon's box on the right, with its Wiki button under it (owner, 2026-11-29), when it has one. */
	static void openNotes(SideList list, MapSpot spot, Progress progress)
	{
		List<SideList.Row> notes = notes(spot, progress);
		if (!notes.isEmpty())
		{
			list.open(name(spot, progress), notes, spot, null, new SideList.Row("Wiki", null, null, null, null,
				new MonsterInfo.WikiPage(wikiUrl(spot, progress))));
		}
	}

	/** A quest's box a click opened says what the player has now: made again when their levels and quests are read. */
	static void renewQuest(SideList list, Progress progress)
	{
		Object owner = list.owner();
		if (owner instanceof MapSpot && quest((MapSpot) owner, progress) != null)
		{
			openNotes(list, (MapSpot) owner, progress);
		}
	}

	private static void questInfo(List<Line> lines, Progress.QuestInfo quest)
	{
		if (quest.getState() == QuestState.FINISHED)
		{
			lines.add(new Line("Completed", GOOD));
		}
		else if (quest.getState() == QuestState.IN_PROGRESS)
		{
			lines.add(new Line("In progress", PART));
		}
		else if (quest.getState() == QuestState.NOT_STARTED)
		{
			lines.add(new Line("Not started", PLAIN));
		}
		StringBuilder about = new StringBuilder();
		if (quest.getDifficulty() >= 0 && quest.getDifficulty() < Progress.DIFFICULTY.length)
		{
			about.append(Progress.DIFFICULTY[quest.getDifficulty()]);
		}
		if (quest.getLength() >= 0 && quest.getLength() < Progress.LENGTH.length)
		{
			about.append(about.length() > 0 ? ", " : "").append(Progress.LENGTH[quest.getLength()].toLowerCase());
		}
		about.append(about.length() > 0 ? ", " : "").append(quest.isMembers() ? "members" : "free to play");
		lines.add(new Line(about.toString(), QUIET));
	}

	/** The quest an icon starts, or null. */
	static Progress.QuestInfo quest(MapSpot spot, Progress progress)
	{
		return spot.getCategory() == IconGroup.QUEST ? progress.getQuestsByIcon().get(spot.getAreaId()) : null;
	}

	/** A quest's box on the right: how it stands, then what it needs, green or red, until it is done. */
	private static void questRows(List<SideList.Row> rows, Progress.QuestInfo quest, Progress progress)
	{
		List<Line> about = new ArrayList<>();
		questInfo(about, quest);
		addRows(rows, null, about);
		if (quest.getState() != QuestState.FINISHED)
		{
			needRows(rows, "Needs", quest, null, progress);
			List<Line> better = new ArrayList<>();
			quest.getRecommended().forEach((need, level) -> levelLine(better, need, level, progress.have(need), progress));
			better.replaceAll(line -> line.getColor() == BAD ? new Line(line.getText(), PART) : line);
			addRows(rows, "Recommended", better);
		}
	}

	private static void addRows(List<SideList.Row> rows, String heading, List<Line> lines)
	{
		if (heading != null && !lines.isEmpty())
		{
			rows.add(SideList.Row.heading(heading));
		}
		lines.forEach(line -> rows.add(new SideList.Row(line.getText().replaceFirst("^Needs ", "").replaceFirst("^part", "Part"), null, null,
			line.getColor(), null, null)));
	}

	private static void teleportInfo(List<Line> lines, Teleport teleport, Progress progress)
	{
		lines.add(new Line(teleport.getType().label, QUIET));
		boolean altar = teleport.getType() == Teleport.Type.ALTAR;
		if (!altar && !teleport.getType().isSpell())
		{
			return;
		}
		levelLine(lines, altar ? Skill.RUNECRAFT : Skill.MAGIC, teleport.getMagicLevel(), progress);
		questLine(lines, requiredQuest(teleport), false, progress);
	}

	/**
	 * What something built or unlocked needs, and whether the player has it: built or not, and until it is, the levels,
	 * the quest and the materials of a bank chest; how a quest opens the others.
	 */
	private static void unlockInfo(List<Line> lines, MapSpot spot, Progress progress)
	{
		Unlockable unlockable = spot.getUnlockable();
		lines.add(new Line(unlockable.note, QUIET));
		int value = progress.value(spot.getUnlock().getVariable());
		if (!progress.isLoggedIn())
		{
			lines.add(new Line(unlockable.built ? "Log in to see whether you have built it"
				: "Log in to see whether it is open to you", QUIET));
		}
		else if (spot.getUnlock().isOpen(value))
		{
			lines.add(new Line(unlockable.built ? "You have built it" : "Open to you", GOOD));
			return;
		}
		else if (value >= 0)
		{
			// nothing is said before the player's value is read, as the icon is not grayed before it either
			lines.add(new Line(unlockable.built ? "You have not built it yet" : "Not open to you yet", BAD));
		}
		if (unlockable.construction > 0)
		{
			levelLine(lines, Skill.CONSTRUCTION, unlockable.construction, progress);
		}
		if (unlockable.sailing > 0)
		{
			levelLine(lines, Skill.SAILING, unlockable.sailing, progress);
		}
		if (unlockable.built)
		{
			questLine(lines, unlockable.quest, false, progress);
		}
		if (unlockable.materials.length > 0)
		{
			lines.add(new Line("Built from:", PLAIN));
			for (String material : unlockable.materials)
			{
				lines.add(new Line("  " + material, PLAIN));
			}
		}
	}

	/** "Needs 33 Agility (you have 20)", green when met, red when not, plain when logged out. */
	/** "Needs" and the quest's name, when there is one: green once it is done, red until then, plain logged out. */
	/** A quest that is needed; with {@code part}, one under way is told plainly: how far it must be is not known. */
	static void questLine(List<Line> lines, Quest quest, boolean part, Progress progress)
	{
		if (quest != null)
		{
			QuestState state = progress.isLoggedIn() ? progress.state(quest) : null;
			lines.add(new Line(part ? "Needs part of " + quest.getName() : "Needs " + quest.getName(),
				state == null || part && state == QuestState.IN_PROGRESS ? PLAIN
					: state == QuestState.FINISHED ? GOOD : BAD));
		}
	}

	private static void levelLine(List<Line> lines, Skill skill, int level, Progress progress)
	{
		levelLine(lines, skill.getName(), level, progress.level(skill), progress);
	}

	private static void levelLine(List<Line> lines, String what, int level, int have, Progress progress)
	{
		String needs = "Needs " + level + " " + what;
		lines.add(!progress.isLoggedIn() || have < 0 ? new Line(needs, PLAIN)
			: new Line(needs + " (you have " + have + ")", have >= level ? GOOD : BAD));
	}

	static BufferedImage toImage(MapSprite sprite)
	{
		BufferedImage image = new BufferedImage(sprite.getWidth(), sprite.getHeight(), BufferedImage.TYPE_INT_ARGB);
		int[] pixels = sprite.getPixels();
		for (int i = 0; i < pixels.length; i++)
		{
			if (pixels[i] != 0)
			{
				image.setRGB(i % sprite.getWidth(), i / sprite.getWidth(), 0xFF000000 | pixels[i]);
			}
		}
		return image;
	}

	/** A darker gray copy, for something the player can't use yet. */
	static BufferedImage grayed(BufferedImage image)
	{
		BufferedImage out = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < image.getHeight(); y++)
		{
			for (int x = 0; x < image.getWidth(); x++)
			{
				int argb = image.getRGB(x, y);
				int gray = ((argb >> 16 & 0xFF) * 30 + (argb >> 8 & 0xFF) * 59 + (argb & 0xFF) * 11) / 100 * 3 / 4;
				out.setRGB(x, y, argb & 0xFF000000 | gray << 16 | gray << 8 | gray);
			}
		}
		return out;
	}
}

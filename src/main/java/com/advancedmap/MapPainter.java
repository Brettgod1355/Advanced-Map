/*
 * SPDX-License-Identifier: BSD-2-Clause
 * Copyright (c) 2026, Brettgod1355 <github.com/Brettgod1355>
 * See LICENSE for redistribution conditions and disclaimer.
 */
package com.advancedmap;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Polygon;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.Stroke;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.function.IntPredicate;
import java.util.function.IntSupplier;
import lombok.Getter;
import lombok.Setter;
import lombok.Value;
import net.runelite.api.coords.WorldPoint;

/**
 * Draws the map: region pictures, the Wilderness levels, place names, icons, other plugins' layers, the player, an
 * icon's info box or menu, a bar with the tile under the mouse, and the buttons. The same drawing goes over the game
 * view and into the pop-out window. It touches no client state, so it runs on the client thread for the overlay and
 * on the Swing thread for the window.
 */
final class MapPainter
{
	enum Button
	{
		/** Opens the menu: the help, the settings, what's new, where to write, building the map again. */
		MENU,
		CLOSE,
		/** Over the game only: the map's box fills the game view, or goes back to its size. */
		MAXIMIZE,
		/**
		 * The floor's name between the two floor buttons, and the switch between the surface and the underground map
		 * (owner, 2026-11-12, issue #3: the "Show underground" button's job, in the room the three now share).
		 */
		AREA,
		MODE,
		/** Shows or hides every icon at once; place names stay. */
		ICONS,
		/** Opens the list that turns each group and kind of icon on or off. */
		FILTERS,
		/** Moves the map back to the player. */
		LOCATE,
		FLOOR_UP,
		FLOOR_DOWN
	}

	/**
	 * What a right click or a click opened: the info box of an icon, or the menu of an icon or of a tile with no icon
	 * ({@code spot} null), with where on the screen and which tile.
	 */
	@Value
	static class Selection
	{
		MapSpot spot;
		boolean menu;
		int x;
		int y;
		WorldPoint point;
	}

	enum Action
	{
		HIDE,
		UNHIDE,
		ROUTE,
		CLEAR_ROUTE,
		ADD_MARKER,
		EDIT_MARKER,
		REMOVE_MARKER,
		WIKI,
		REPORT,
		TELEPORTS
	}

	@Value
	static class MenuEntry
	{
		Action action;
		String text;
	}

	static final int BUTTON_HEIGHT = 28;
	/** The find-me button, as tall as the top row's buttons (owner, 2026-11-11: a little smaller than its 36). */
	static final int LOCATE_SIZE = BUTTON_HEIGHT;
	/** The size the locate button's marker was drawn for: smaller buttons draw it smaller. */
	private static final double MARKER_BUTTON = 36;
	/** The player's marker: the locate button's crosshair at this size (about 36 pixels across). */
	static final double PLAYER_MARKER_SCALE = 1.4;
	private static final float PLAYER_STROKE = 2.5f;
	private static final Color TIP = new Color(0x10, 0x18, 0x22, 235);
	private static final Color TIP_EDGE = new Color(0x5A5040);
	/** The names beside transport icons. */
	private static final Color STOP_NAME = Transports.LINE;
	static final int FLOOR_WIDTH = BUTTON_HEIGHT;
	/** The floor's name between its two buttons. */
	private static final int FLOOR_LABEL = 30;
	/** Down, the floor's name and up, a little apart, as one control on the top row. */
	private static final int FLOORS = FLOOR_WIDTH * 2 + FLOOR_LABEL + 4;
	private static final int GAP = 8;
	/** The Filters button's funnel and arrow alone, likewise. */
	private static final int FILTERS_COMPACT = 44;
	private static final int ICONS_WIDTH = 64;
	/** The Icons button's tick box alone, on a narrow map. */
	private static final int ICONS_COMPACT = BUTTON_HEIGHT;
	private static final int FILTERS_WIDTH = 86;
	private static final int MENU_ROW = 20;
	/** A menu entry's row, and the one under the mouse, which a click would choose (owner, 2026-11-09). */
	private static final Color MENU_ROW_FILL = new Color(255, 255, 255, 30);
	private static final Color MENU_ROW_LIT = new Color(255, 255, 255, 80);
	static final Color MENU_TEXT_LIT = new Color(0xFFD75C);
	private static final int PAD = 8;
	/** The most monsters a dungeon preview lists, its "and more" line included, when taller than its map. */
	private static final int MAX_PREVIEW_LINES = 20;
	/** The Wilderness teleport limits show from this zoom in, as icons do. */
	static volatile double WILDERNESS_ZOOM = 1.25;

	static final Color BACKGROUND = new Color(0x0B1520);
	private static final Color LOADING = new Color(0x13202D);
	/** Laid over the floors below the one shown: darker and duller, so the floor itself stands out. */
	private static final Color LOWER_FLOORS = new Color(0x0B, 0x15, 0x20, 165);
	private static final Color BAR = new Color(0, 0, 0, 170);
	private static final Color TEXT = new Color(0xE8E2D0);
	private static final Color PLAYER = new Color(0xFFFFFF);
	private static final Color OUTLINE = new Color(0, 0, 0, 200);
	private static final Color TELEPORT_LIMIT = new Color(0xE8, 0x2E, 0x22);
	private static final Stroke TELEPORT_LIMIT_STROKE = new BasicStroke(2, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER,
		10, new float[]{10, 6}, 0);
	private static final Stroke THICK = new BasicStroke(2);

	/** How long the mouse must rest on an icon before its info box shows, without a click. */
	static final long HOVER_NANOS = 300_000_000L;
	/** Further than this off the screen, a place name cannot reach onto it: half the widest name, with room. */
	private static final int LABEL_REACH = 400;
	private static final int NOTICE_WIDTH = 280;

	/** For measuring text outside a frame (where the menu's entry is, for a click). */
	private static final Graphics2D MEASURE = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB).createGraphics();

	private final RegionImages images;
	private final MapMessages messages;
	private final MapIcons icons;
	private final MapLabels labels;
	private final MapFilters filters;
	private final SideList sideList;
	/**
	 * The list a click on a shop or transport opens, shown in the side list's place while the mouse rests on it (a
	 * click keeps it open).
	 */
	/** The one line under a monster's name in the box pointing at it opens. */
	static final String MONSTER_HINT = "Click the icon for stats and drops";
	final SideList clickPreview = new SideList();
	/** What {@link #clickPreview} lists, a shop or a transport's spot; painter thread. */
	private Object previewed;
	/** The shop icon last hovered and the shop it sells for, found once per icon, not every paint; painter thread. */
	private MapSpot shopSpot;
	private Shops.Shop shopAt;
	/** What the list says of the icon under the mouse, looked up once per icon as its shop is. */
	private List<SideList.Row> notesAt;
	/** The player's levels and quests {@link #notesAt} was made with: a quest's box tells them, so it goes with them. */
	private Progress notesFor;
	private final MapSearch search;
	/** The map's menu, drawn while open; null in a painter without one (the harness). */
	@Setter
	private volatile MapMenu menu;
	private volatile MapPins pins = new MapPins();
	private volatile MarkerEditor editor = new MarkerEditor();
	private volatile boolean multiCombat;
	/** Ground items' pictures by item id, null while one loads. */
	@Setter
	private volatile java.util.function.IntFunction<BufferedImage> itemPictures = id -> null;
	/** The monster area last hovered and its spawns' dots, made once per area; painter thread. */
	private SpawnMarks.Mark spawnHovered;
	private MapLayer spawnDots;
	private String spawnLabel;
	/** Each farming site's patches as Time Tracking last saved them; null while farming status is off. */
	private volatile Map<Farming.Site, List<Farming.Reading>> farming;
	/** The pin a right-click menu is for, or null. */
	@Setter
	private volatile MapPins.Pin menuPin;
	// setter: Shows an icon's info box when the mouse rests on it, as well as on a click.
	@Setter
	private volatile boolean infoOnHover;
	/** An arrow at the edge points to the player when they are off the view. */
	@Getter
	@Setter
	private volatile boolean playerArrow;
	/** The map's box over the game fills the game view (the maximize button shows "restore"). */
	@Setter
	private volatile boolean gameMaximized;
	/** The map keeps itself on the player (the locate button lit). */
	@Setter
	private volatile boolean following;
	/** How many regions' floors the background preparing still has to draw; 0 when it is done or off. */
	private volatile IntSupplier toPrepare = () -> 0;
	private volatile java.util.function.BooleanSupplier rebuilding = () -> false;
	/** A dungeon preview lists its monsters the highest level first; else the lowest. */
	@Setter
	private volatile boolean highestFirst = true;
	/** Set while a mouse button is held on the map (dragging it): nothing shows on hover meanwhile. */
	@Setter
	private volatile boolean dragging;
	/** Where a click on an icon would move the map to the other map (a dungeon's entrance), or null. */
	@Setter
	private volatile Function<MapSpot, WorldPoint> links = spot -> null;
	/** Set while a frame draws a dungeon preview; without one, its pictures are no longer wanted. */
	private boolean previewShown;
	private final DungeonPreview preview;
	/** The icon or pin the mouse rests on (a {@link MapSpot} or a {@link MapPins.Pin}), since when, and where it is. */
	private Object hovered;
	private long hoveredSince;
	private Rectangle hoveredAt;

	MapPainter(RegionImages images, MapMessages messages, MapIcons icons, MapLabels labels, MapFilters filters,
		SideList sideList, MapSearch search)
	{
		this.search = search;
		this.images = images;
		this.messages = messages;
		this.icons = icons;
		this.labels = labels;
		this.filters = filters;
		this.sideList = sideList;
		this.preview = new DungeonPreview(images);
	}

	/** Reads monsters' pictures; until the plugin gives its own, at once (the tests). */
	private volatile java.util.concurrent.Executor executor = Runnable::run;

	/** Where a dungeon preview's looks run and monsters' pictures are read, off the client thread. */
	void setExecutor(java.util.concurrent.Executor executor)
	{
		this.executor = executor;
		preview.setExecutor(executor);
	}

	/** How many floors are left to build, and whether a map built before is being built again. */
	void setToPrepare(IntSupplier left, java.util.function.BooleanSupplier again)
	{
		toPrepare = left;
		rebuilding = again;
	}

	/** The game's map links, for the ways from one underground place to another a preview follows. */
	void setMapLinks(Map<Integer, Integer> links)
	{
		preview.setMapLinks(links);
	}

	/** The parts of the world each of the game's underground maps shows, which keep a preview to one dungeon. */
	void setDungeonMaps(List<List<com.advancedmap.cache.WorldMapElements.Piece>> maps)
	{
		preview.setMaps(maps);
	}

	void setPins(MapPins pins, MarkerEditor editor)
	{
		this.pins = pins;
		this.editor = editor;
	}

	void setMultiCombat(boolean on)
	{
		multiCombat = on;
		if (filters != null)
		{
			filters.setMultiCombat(on);
		}
	}

	/**
	 * Where the buttons sit: right to left along the top, close (over the game only; a window has its own), the map
	 * switch, and the button that moves the map between the game view and its own window; at the top left, the Icons
	 * switch and the Filters list's button; at the bottom right, the button that finds the player.
	 */
	/** How long the mouse rests on a button before its tip shows. */
	static final long TIP_NANOS = 400_000_000L;
	private volatile Button tipFor;
	private volatile long tipSince;

	/**
	 * What a map button does, said in a small tip beside it when the mouse rests on it: under the buttons along the top,
	 * left of those on the right side. Not while a mouse button is held.
	 */
	private void drawButtonTip(Graphics2D g, MapViewport.View view, MapArea area, int plane, boolean window, Point mouse,
		MapSettings settings)
	{
		// a button under the open menu or its page (a narrow map) is covered: no tip over the page
		Button button = mouse == null || dragging || onMenu(mouse, view, window) ? null
			: buttonAt(mouse.x, mouse.y, view.width, view.height, window);
		long now = System.nanoTime();
		if (button != tipFor)
		{
			tipFor = button;
			tipSince = now;
			return;
		}
		if (button == null || now - tipSince < TIP_NANOS)
		{
			return;
		}
		String text = tip(button, area, plane, window, settings, following, gameMaximized);
		Rectangle at = buttons(view, window).get(button);
		g.setFont(SideList.SMALL);
		FontMetrics metrics = g.getFontMetrics();
		int width = metrics.stringWidth(text) + 12;
		int height = metrics.getHeight() + 6;
		boolean top = at.y + at.height / 2 < view.height / 2;
		int x = top ? at.x + at.width / 2 - width / 2 : at.x - GAP - width;
		int y = top ? at.y + at.height + 6 : at.y + at.height / 2 - height / 2;
		x = Math.max(GAP / 2, Math.min(view.width - width - GAP / 2, x));
		g.setColor(TIP);
		g.fillRoundRect(x, y, width, height, 6, 6);
		g.setColor(TIP_EDGE);
		g.drawRoundRect(x, y, width - 1, height - 1, 6, 6);
		g.setColor(TEXT);
		g.drawString(text, x + 6, y + SideList.middle(metrics, height));
	}

	/** A button's tip, as it is now: the Icons button's says whether it shows or hides them, and so on. */
	static String tip(Button button, MapArea area, int plane, boolean window, MapSettings settings, boolean following,
		boolean maximized)
	{
		switch (button)
		{
			case MENU:
				return "Menu";
			case ICONS:
				return settings.isIconsOff() ? "Show the map's icons" : "Hide the map's icons";
			case FILTERS:
				return "Choose which icons show";
			case AREA:
				return "Show the " + area.other().label.toLowerCase(Locale.ROOT) + " map";
			case MODE:
				return window ? "Back over the game" : "Pop out into a window of its own";
			case MAXIMIZE:
				return maximized ? "Back to the smaller box" : "Fill the game view";
			case CLOSE:
				return "Close the map (Esc)";
			case LOCATE:
				return following ? "Following you; drag the map to stop" : "Back to you, and follow you";
			case FLOOR_UP:
				return "Up a floor";
			default:
				return area == MapArea.SURFACE && plane == 0 ? "Underground, below here" : "Down a floor";
		}
	}

	private static Map<Button, Rectangle> buttons(MapViewport.View view, boolean window)
	{
		return buttons(view.width, view.height, window);
	}

	static Map<Button, Rectangle> buttons(int width, int height, boolean window)
	{
		Map<Button, Rectangle> out = new EnumMap<>(Button.class);
		// a map too narrow for the search box between the top buttons at their full width gets the shorter ones, so the
		// box stays on the top row
		int squares = window ? 1 : 3;
		int full = GAP * 4 + BUTTON_HEIGHT + ICONS_WIDTH + FILTERS_WIDTH + squares * (BUTTON_HEIGHT + GAP) + FLOORS
			+ GAP * 2;
		boolean compact = width - full < MapSearch.MIN_WIDTH;
		int iconsWidth = compact ? ICONS_COMPACT : ICONS_WIDTH;
		int filters = compact ? FILTERS_COMPACT : FILTERS_WIDTH;
		out.put(Button.MENU, new Rectangle(GAP, GAP, BUTTON_HEIGHT, BUTTON_HEIGHT));
		out.put(Button.ICONS, new Rectangle(GAP * 2 + BUTTON_HEIGHT, GAP, iconsWidth, BUTTON_HEIGHT));
		out.put(Button.FILTERS, new Rectangle(GAP * 3 + BUTTON_HEIGHT + iconsWidth, GAP, filters, BUTTON_HEIGHT));
		out.put(Button.LOCATE, new Rectangle(width - GAP - LOCATE_SIZE, height - GAP - LOCATE_SIZE, LOCATE_SIZE,
			LOCATE_SIZE));
		int right = width - GAP;
		if (!window)
		{
			out.put(Button.CLOSE, new Rectangle(right - BUTTON_HEIGHT, GAP, BUTTON_HEIGHT, BUTTON_HEIGHT));
			right -= BUTTON_HEIGHT + GAP;
			out.put(Button.MAXIMIZE, new Rectangle(right - BUTTON_HEIGHT, GAP, BUTTON_HEIGHT, BUTTON_HEIGHT));
			right -= BUTTON_HEIGHT + GAP;
		}
		// pop out (or, in the window, back over the game) as a square icon beside the window's own buttons
		out.put(Button.MODE, new Rectangle(right - BUTTON_HEIGHT, GAP, BUTTON_HEIGHT, BUTTON_HEIGHT));
		right -= BUTTON_HEIGHT + GAP;
		// down, the floor's name (a press switches between the surface and the underground map), up
		out.put(Button.FLOOR_UP, new Rectangle(right - FLOOR_WIDTH, GAP, FLOOR_WIDTH, BUTTON_HEIGHT));
		out.put(Button.AREA, new Rectangle(right - FLOOR_WIDTH - 2 - FLOOR_LABEL, GAP, FLOOR_LABEL, BUTTON_HEIGHT));
		out.put(Button.FLOOR_DOWN, new Rectangle(right - FLOORS, GAP, FLOOR_WIDTH, BUTTON_HEIGHT));
		return out;
	}

	/** The button under a point, or null. */
	static Button buttonAt(int x, int y, int width, int height, boolean window)
	{
		for (Map.Entry<Button, Rectangle> button : buttons(width, height, window).entrySet())
		{
			if (button.getValue().contains(x, y))
			{
				return button.getKey();
			}
		}
		return null;
	}

	/**
	 * Draws one frame of a floor ({@code plane}, 0 for the ground). {@code player} is where the player stands (null when
	 * logged out), {@code mouse} where the pointer is (null when it is elsewhere), {@code selection} what a click
	 * opened (or null).
	 */
	/**
	 * The map as it is on screen, for a report: no menu, no box under the mouse, and the tile reported ({@code mark})
	 * ringed where this view has it, which is not where it was right-clicked once the view has moved under the open
	 * menu. Only what the map draws, so nothing of the game (chat, names) is in it. On the thread that paints the map,
	 * as the map's own paint is.
	 */
	BufferedImage picture(Graphics2D like, MapViewport.View view, MapArea area, int plane, WorldPoint player,
		boolean window, MapSettings settings, Progress progress, WorldPoint mark)
	{
		BufferedImage picture = new BufferedImage(Math.max(1, view.width), Math.max(1, view.height),
			BufferedImage.TYPE_INT_RGB);
		Graphics2D g = picture.createGraphics();
		try
		{
			g.setRenderingHints(like.getRenderingHints());
			g.setFont(like.getFont());
			paint(g, view, area, plane, player, null, window, settings, progress, null);
			if (mark != null)
			{
				// the ring is kept whole inside the picture: a tile the view has left is ringed at the edge toward it,
				// where another plugin's arrow to a spot off the screen is kept, and reported
				int x = (int) Math.round(Math.max(MARK, Math.min(view.width - MARK, view.screenX(mark.getX() + 0.5))))
					- MARK;
				int y = (int) Math.round(Math.max(MARK, Math.min(view.height - MARK, view.screenY(mark.getY() + 0.5))))
					- MARK;
				g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
				g.setStroke(new BasicStroke(5));
				g.setColor(new Color(0, 0, 0, 160));
				g.drawOval(x, y, MARK * 2, MARK * 2);
				g.setStroke(new BasicStroke(2.5f));
				g.setColor(new Color(255, 70, 70));
				g.drawOval(x, y, MARK * 2, MARK * 2);
			}
		}
		finally
		{
			g.dispose();
		}
		return picture;
	}

	/** How far the ring round a reported spot is from it. */
	private static final int MARK = 14;

	void paint(Graphics2D g, MapViewport.View view, MapArea area, int plane, WorldPoint player, Point mouse,
		boolean window, MapSettings settings, Progress progress, Selection selection)
	{
		g.setColor(BACKGROUND);
		g.fillRect(0, 0, view.width, view.height);
		Map<Button, Rectangle> buttons = buttons(view, window);
		boolean loading = drawRegions(g, view, area, plane, true);
		if (settings.isWildernessLines())
		{
			drawWilderness(g, view, area, id -> images.isAbsent(0, id));
		}
		if (multiCombat)
		{
			MultiCombat.draw(g, view);
		}
		List<MapIcons.Shown> shown = icons.visible(view, area, plane, settings, progress);
		Map<Farming.Site, List<Farming.Reading>> farms = farming;
		if (farms != null && settings.getReadyRing() != ReadyRing.OFF)
		{
			// before the place names: a ring crosses none of them. Far out with the icons not kept in view, round
			// where they would be: a hidden one's place, or another floor's, is ringed no more than zoomed in
			drawReady(g, view.zoom < MapIcons.ICON_ZOOM && !settings.isReadyIcon()
				? icons.visible(view, area, plane, settings, progress, true) : shown, farms, settings);
		}
		String bar = barText(view, mouse, loading, settings.isShowZoom());
		if (settings.isPlaceNames())
		{
			// no name under the buttons, the search box or the bar of text along the bottom (as wide as its text)
			List<Rectangle> taken = controls(view, window);
			if (!filters.isOpen() && !bar.isEmpty())
			{
				taken.add(barBounds(g, view, bar));
			}
			drawLabels(g, view, area, labels.all(), taken);
		}
		List<SpawnMarks.Shown> spawns = SpawnMarks.visible(view, area, plane, settings);
		SpawnMarks.draw(g, spawns, itemPictures, executor);
		drawIcons(g, shown, selection);
		if (farms != null)
		{
			drawFarming(g, shown, farms);
		}
		if (settings.isTransportNames() && view.zoom >= MapLabels.PLACE_ZOOM)
		{
			drawStopNames(g, shown);
		}

		Object antialiasing = g.getRenderingHint(RenderingHints.KEY_ANTIALIASING);
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		for (MapLayer layer : messages.layers())
		{
			// a search's dots on their own floor, as the icons are: the ground zoomed out shows every floor's. Another
			// plugin's layer has no floor
			drawLayer(g, view, area, layer, AdvancedMapPlugin.SEARCH_LAYER.equals(layer.getId())
				&& (plane > 0 || view.zoom >= MapIcons.OWN_FLOOR_ZOOM) ? plane : -1);
		}
		List<MapPins.Shown> pinsShown = pins.visible(view, area, plane, settings.getIconScale(), window);
		Object rested = rested(view, window, mouse, settings, selection, shown, pinsShown);
		if (rested instanceof MapSpot)
		{
			// a transport's lines to where it goes, where a click's are: under the buttons, the lists and the boxes
			MapSpot spot = (MapSpot) rested;
			drawLayer(g, view, area, Transports.layer(spot.point(),
				Transports.from(spot)), -1);
		}
		SpawnMarks.Shown spawn = spawnAt(view, window, mouse, settings, selection, shown, pinsShown, spawns);
		if (spawn != null)
		{
			// the dots of that area's spawns only, a monster's or a ground item's, as a click keeps a monster's
			if (spawn.getMark() != spawnHovered)
			{
				spawnHovered = spawn.getMark();
				spawnDots = SearchSpots.layer("spawns", spawnHovered.getTiles());
				spawnLabel = SpawnMarks.label(spawnHovered);
			}
			drawLayer(g, view, area, spawnDots, -1);
		}
		MapPins.draw(g, pinsShown, view.zoom, settings.getHidden());
		// see-through on a floor the player is not on: in full on an empty floor it read as a map gone missing around
		// them, and left out they would be nowhere on the ground while upstairs (issue 9; owner, 2026-12-13)
		java.awt.Composite solid = g.getComposite();
		if (player != null && player.getPlane() != plane)
		{
			g.setComposite(SpawnMarks.FADED);
		}
		drawPlayer(g, view, area, player, settings);
		g.setComposite(solid);
		drawPlayerArrow(g, view, area, player, playerArrow, settings.getPlayerColor(), window);
		MapPins.Pin pin = pins.selected();
		if (pin != null)
		{
			for (MapPins.Shown each : pinsShown)
			{
				if (each.getPin().equals(pin))
				{
					drawBox(g, view, each.getBounds(), pin.getName().isEmpty() ? "Marker" : pin.getName(),
						pinLines(pin, settings.getFloorNumbers()));
				}
			}
		}
		MapMenu shownMenu = menu;
		boolean menuOpen = shownMenu != null && shownMenu.isOpen();
		if (!filters.isOpen() && !menuOpen)
		{
			// the Filters list and the menu take the bar's room, so a small map shows more of them
			drawBar(g, view, bar);
		}
		int left = toPrepare.getAsInt();
		if (left > 0)
		{
			// only while the whole map is first drawn (a saved one loading is not that); under the lists and the
			// search, which cover it while open
			drawNotice(g, view, buttons, left, rebuilding.getAsBoolean());
		}
		// after the bar and the notice, which take no click: neither covers an entry a click on it would choose
		if (selection != null)
		{
			MapIcons.Shown selected = find(shown, selection.getSpot());
			if (selection.isMenu())
			{
				drawMenu(g, view, selection, settings, progress, menuPin, mouse);
			}
			else if (selected != null)
			{
				drawInfo(g, view, selected, settings, progress, farmingLines(selected.getSpot(), farms));
			}
		}
		drawButtons(g, view, area, plane, window, settings, player != null, following, gameMaximized, filters.isOpen(),
			menuOpen);
		if (filters.isOpen())
		{
			Rectangle button = buttons.get(Button.FILTERS);
			filters.draw(g, MapFilters.layout(button, view.height), filters.entries(progress), settings, icons, mouse);
		}
		// the marker box is drawn last but for the menu's page: nothing a hover draws (its box, its list) covers it
		boolean box = editor.isOpen();
		if (box && menuOpen)
		{
			editor.draw(g, MarkerEditor.layout(buttons), mouse);
		}
		else if (!box && sideList.isOpen())
		{
			sideList.draw(g, sideList.layout(buttons), mouse);
		}
		search.draw(g, search.layout(buttons, view.width), mouse);
		if (menuOpen)
		{
			// over everything else: its page covers most of the map, wrapped as this graphics draws its text
			shownMenu.measureWith(g);
			shownMenu.draw(g, shownMenu.layout(buttons, view.width, view.height),
				mouse);
		}
		previewShown = false;
		if (rested != null)
		{
			drawHovered(g, view, window, rested, settings, progress, shown, farms);
		}
		if (spawn != null)
		{
			SpawnMarks.Mark mark = spawn.getMark();
			// a monster's details fill the right of the map: pointing at it says only that a click opens them
			// (owner, 2026-12-04: "a very small info box at the top right")
			drawClickPreview(g, view, window, mark, () -> SpawnMarks.label(mark), () -> mark.isMonster()
				? Collections.singletonList(new SideList.Row(MONSTER_HINT, null, null, null, null, null))
				: SpawnMarks.rows(mark), false);
			drawTag(g, view, spawn.getBounds(), spawnLabel);
		}
		if (box && !menuOpen)
		{
			editor.draw(g, MarkerEditor.layout(buttons), mouse);
		}
		drawButtonTip(g, view, area, plane, window, mouse, settings);
		if (!previewShown)
		{
			images.clearBesides();
		}
		if (antialiasing != null)
		{
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, antialiasing);
		}
	}

	/**
	 * Draws the region pictures there are and, with {@code request}, asks for the rest (a dungeon preview asks for its
	 * own). On a floor above the ground, the floors below are drawn first and darkened, and the floor itself in full
	 * color on top, so it shows where it sits. True while some of the floor are still being drawn.
	 */
	private boolean drawRegions(Graphics2D g, MapViewport.View view, MapArea area, int plane, boolean request)
	{
		List<Integer> visible = regionsOn(view, area);
		// the middle of the screen first
		double cx = view.centerX / 64 - 0.5;
		double cy = view.centerY / 64 - 0.5;
		visible.sort(Comparator.comparingDouble(id ->
		{
			double dx = (id >> 8) - cx;
			double dy = (id & 0xFF) - cy;
			return dx * dx + dy * dy;
		}));

		RegionImages.Level level = RegionImages.Level.forZoom(view.zoom);
		if (request)
		{
			images.request(plane, visible, level);
		}

		Object interpolation = g.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, view.zoom > 4
			? RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR
			: RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		boolean loading = false;
		for (int p = 0; p <= plane; p++)
		{
			if (p == plane && plane > 0)
			{
				g.setColor(LOWER_FLOORS);
				g.fillRect(0, 0, view.width, view.height);
			}
			for (int id : visible)
			{
				if (images.isAbsent(p, id))
				{
					// open sea, a floor never built: most of a far zoom is this, and it has no picture to look up
					continue;
				}
				int baseX = (id >> 8) << 6;
				int baseY = (id & 0xFF) << 6;
				int x0 = (int) Math.floor(view.screenX(baseX));
				int x1 = (int) Math.floor(view.screenX(baseX + 64));
				int y0 = (int) Math.floor(view.screenY(baseY + 64));
				int y1 = (int) Math.floor(view.screenY(baseY));
				BufferedImage image = images.get(p, id, level);
				if (image != null)
				{
					g.drawImage(image, x0, y0, x1 - x0, y1 - y0, null);
				}
				else if (p == plane)
				{
					loading = true;
					if (p == 0)
					{
						g.setColor(LOADING);
						g.fillRect(x0, y0, x1 - x0, y1 - y0);
					}
				}
			}
		}
		if (interpolation != null)
		{
			g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, interpolation);
		}
		return loading;
	}

	/**
	 * Draws the two Wilderness teleport limits as red dashed lines, where level 21 and level 31 begin (teleports work up
	 * to level 20, the members' few up to 30), each with its name at its east end. Only when zoomed in; only across
	 * regions the game has (underground, the caves, not the empty space between them), and not across the dungeon
	 * regions that have a level of their own ({@link Wilderness}). {@code absent} says which region ids have no map.
	 */
	static void drawWilderness(Graphics2D g, MapViewport.View view, MapArea area, IntPredicate absent)
	{
		if (view.zoom < WILDERNESS_ZOOM)
		{
			return;
		}
		Shape clip = g.getClip();
		Stroke stroke = g.getStroke();
		g.setFont(SideList.SMALL);

		Rectangle counted = Wilderness.counted(area);
		Area own = new Area();
		for (int[] region : Wilderness.OWN_LEVEL)
		{
			own.add(new Area(screenRect(view, new Rectangle(region[0] << 6, region[1] << 6, 64, 64))));
		}
		int westColumn = area == MapArea.SURFACE ? counted.x >> 6 : Wilderness.UNDERGROUND_LINES_FROM_COLUMN;
		int firstColumn = Math.max(westColumn, (int) Math.floor(view.worldX(0) / 64));
		int lastColumn = Math.min((counted.x + counted.width - 1) >> 6, (int) Math.floor(view.worldX(view.width) / 64));
		double west = view.screenX(counted.x);
		for (int level : Wilderness.TELEPORT_LIMITS)
		{
			int worldY = Wilderness.teleportLimitY(counted, level);
			int row = worldY >> 6;
			Area along = new Area();
			int eastColumn = -1;
			for (int column = firstColumn; column <= lastColumn; column++)
			{
				if (!absent.test(column << 8 | row))
				{
					along.add(new Area(screenRect(view, new Rectangle(column << 6, row << 6, 64, 64))));
					eastColumn = column;
				}
			}
			if (eastColumn < 0)
			{
				continue;
			}
			along.subtract(own);
			g.setClip(clip);
			g.clip(along);
			int y = (int) Math.round(view.screenY(worldY));
			double east = view.screenX(Math.min(counted.x + counted.width, (eastColumn + 1) << 6));
			g.setStroke(TELEPORT_LIMIT_STROKE);
			g.setColor(OUTLINE);
			g.drawLine((int) west, y + 1, (int) east, y + 1);
			g.setColor(TELEPORT_LIMIT);
			g.drawLine((int) west, y, (int) east, y);
			drawLineLabel(g, "Level " + level + " teleport limit", view, west, east, y, TELEPORT_LIMIT, clip, own);
		}
		g.setStroke(stroke);
		g.setClip(clip);
	}

	/** A world rectangle (tiles, max ends exclusive) on the screen. */
	private static Rectangle screenRect(MapViewport.View view, Rectangle world)
	{
		int x0 = (int) Math.round(view.screenX(world.x));
		int x1 = (int) Math.round(view.screenX(world.x + world.width));
		int y0 = (int) Math.round(view.screenY(world.y + world.height));
		int y1 = (int) Math.round(view.screenY(world.y));
		return new Rectangle(x0, y0, x1 - x0, y1 - y0);
	}

	/**
	 * Text just above a line at screen row {@code y}, at its east end, kept on the screen while any of the line is. It
	 * is drawn whole, within the frame's {@code clip}, or not at all where it would cover {@code hidden}.
	 */
	private static void drawLineLabel(Graphics2D g, String text, MapViewport.View view, double west, double east,
		int y, Color color, Shape clip, Area hidden)
	{
		FontMetrics metrics = g.getFontMetrics();
		int width = metrics.stringWidth(text);
		double x = Math.max(west + 4, Math.min(east, view.width) - width - 4);
		int baseline = y - 3;
		if (hidden.intersects(x - 1, baseline - metrics.getAscent(), width + 2, metrics.getHeight()))
		{
			return;
		}
		Shape lines = g.getClip();
		g.setClip(clip);
		drawShadowed(g, text, (int) x, baseline, color);
		g.setClip(lines);
	}

	private static void drawShadowed(Graphics2D g, String text, int x, int y, Color color)
	{
		g.setColor(Color.BLACK);
		g.drawString(text, x + 1, y + 1);
		g.setColor(color);
		g.drawString(text, x, y);
	}

	/**
	 * Draws the place names that show at this zoom, kingdoms first, then towns, then smaller places, leaving out any
	 * that would cover one already drawn or a button.
	 */
	static void drawLabels(Graphics2D g, MapViewport.View view, MapArea area, List<MapLabels.Label> labels,
		Collection<Rectangle> buttons)
	{
		List<Rectangle> taken = new ArrayList<>(buttons);
		for (int size = MapLabels.KINGDOM; size >= MapLabels.PLACE; size--)
		{
			if (!MapLabels.shows(size, view.zoom))
			{
				continue;
			}
			g.setFont(labelFont(size));
			FontMetrics metrics = g.getFontMetrics();
			// the kingdoms' and seas' names that found their place taken: given another try once the rest are down
			List<MapLabels.Label> late = new ArrayList<>();
			for (int pass = 0; pass < 2; pass++)
			{
				for (MapLabels.Label label : pass == 0 ? labels : late)
				{
					if (label.getSize() != size || MapArea.of(label.getY()) != area)
					{
						continue;
					}
					int cx = (int) Math.round(view.screenX(label.getX() + 0.5));
					int cy = (int) Math.round(view.screenY(label.getY() + 0.5));
					if (cx < -LABEL_REACH || cx > view.width + LABEL_REACH || cy < -LABEL_REACH || cy > view.height + LABEL_REACH)
					{
						// far off the screen: not worth measuring (the whole map's names are measured otherwise)
						continue;
					}
					int width = 0;
					for (String line : label.getLines())
					{
						width = Math.max(width, metrics.stringWidth(line));
					}
					int height = metrics.getHeight() * label.getLines().size();
					Rectangle home = new Rectangle(cx - width / 2 - 2, cy - height / 2 - 2, width + 4, height + 4);
					if (pass == 1)
					{
						// with room to its sides where it lands: right beside another it reads as one name with it
						home.grow(8, 0);
					}
					Rectangle box = home;
					// a kingdom or a sea whose name would cover another's moves aside, up to 24 pixels, before it is left
					// out: far out, "Unquiet Ocean" went unnamed for 10 pixels of "The Great Conch", and a zoom level in
					// "Western Ocean" for 12 of "Tirannwn" (owner, 2026-11-30). Only once every name that fits where it
					// belongs is down, so that none of those loses its place to one that moved
					for (int i = 0; pass == 1 && i < 54 && overlaps(box, taken); i++)
					{
						int step = 4 + i / 9 * 4;
						box = new Rectangle(home.x + (i % 3 - 1) * step, home.y + (i / 3 % 3 - 1) * step, home.width,
							home.height);
					}
					if (!box.intersects(0, 0, view.width, view.height))
					{
						continue;
					}
					if (overlaps(box, taken))
					{
						if (pass == 0 && size == MapLabels.KINGDOM)
						{
							late.add(label);
						}
						continue;
					}
					taken.add(box);
					int y = box.y + 2 + metrics.getAscent();
					for (String line : label.getLines())
					{
						int x = box.x + box.width / 2 - metrics.stringWidth(line) / 2;
						g.setColor(Color.BLACK);
						g.drawString(line, x + 1, y + 1);
						g.drawString(line, x - 1, y + 1);
						g.drawString(line, x + 1, y - 1);
						g.drawString(line, x - 1, y - 1);
						g.setColor(label.getColor());
						g.drawString(line, x, y);
						y += metrics.getHeight();
					}
				}
			}
		}
	}

	private static java.awt.Font labelFont(int size)
	{
		switch (size)
		{
			case MapLabels.KINGDOM:
				return SideList.BOLD.deriveFont(24f);
			case MapLabels.TOWN:
				return SideList.BOLD;
			default:
				return SideList.SMALL;
		}
	}

	private static boolean overlaps(Rectangle box, List<Rectangle> taken)
	{
		for (Rectangle other : taken)
		{
			if (other.intersects(box))
			{
				return true;
			}
		}
		return false;
	}

	/** Draws the icons on screen, with a mark for each look and a ring round the one whose info box is open. */
	void drawIcons(Graphics2D g, List<MapIcons.Shown> shown, Selection selection)
	{
		java.awt.Composite composite = g.getComposite();
		for (MapIcons.Shown icon : shown)
		{
			Rectangle at = icon.getBounds();
			MapIcons.Look look = icon.getLook();
			if (look == MapIcons.Look.HIDDEN)
			{
				g.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, 0.4f));
			}
			Teleport teleport = icon.getSpot().getTeleport();
			boolean locked = look == MapIcons.Look.LOCKED;
			BufferedImage image = teleport != null ? icons.teleportPicture(teleport, locked)
				: icons.image(icon.getSpot().getAreaId(), locked);
			if (image != null)
			{
				drawPicture(g, image, at);
			}
			else if (teleport != null)
			{
				// a teleport without a picture of its own: Advanced Map's mark in the colors of its kind
				drawTeleportMark(g, at, teleport.getType(), locked);
			}
			g.setComposite(composite);
			drawBadge(g, at, look);
			if (selection != null && icon.getSpot().equals(selection.getSpot()))
			{
				Stroke stroke = g.getStroke();
				g.setStroke(THICK);
				g.setColor(PLAYER);
				g.drawOval(at.x - 3, at.y - 3, at.width + 5, at.height + 5);
				g.setStroke(stroke);
			}
		}
	}

	/**
	 * Draws the name of each network stop under its icon: a fairy ring's code, a spirit tree's or balloon's place. A
	 * name that would cover one already drawn is left out.
	 */
	static void drawStopNames(Graphics2D g, List<MapIcons.Shown> shown)
	{
		g.setFont(SideList.SMALL);
		FontMetrics metrics = g.getFontMetrics();
		List<Rectangle> taken = new ArrayList<>();
		for (MapIcons.Shown icon : shown)
		{
			String name = icon.getLook() == MapIcons.Look.HIDDEN ? null : Transports.stopName(icon.getSpot());
			if (name == null)
			{
				continue;
			}
			Rectangle at = icon.getBounds();
			int width = metrics.stringWidth(name);
			Rectangle box = new Rectangle(at.x + at.width / 2 - width / 2 - 1, at.y + at.height, width + 2,
				metrics.getHeight());
			if (overlaps(box, taken))
			{
				continue;
			}
			taken.add(box);
			drawShadowed(g, name, box.x + 1, box.y + metrics.getAscent(), STOP_NAME);
		}
	}

	/** An icon's picture in its box: as it is at its own size, else scaled. */
	private static void drawPicture(Graphics2D g, BufferedImage image, Rectangle at)
	{
		if (at.width == image.getWidth() && at.height == image.getHeight())
		{
			g.drawImage(image, at.x, at.y, null);
			return;
		}
		// whole multiples keep the game's pixel look; other sizes are smoothed
		Object interpolation = g.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, at.width % image.getWidth() == 0
			? RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR
			: RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		g.drawImage(image, at.x, at.y, at.width, at.height, null);
		if (interpolation != null)
		{
			g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, interpolation);
		}
	}

	/** Advanced Map's own teleport mark: a four-pointed spark on a disc in the colors of its spellbook or kind. */
	static void drawTeleportMark(Graphics2D g, Rectangle at, Teleport.Type type, boolean locked)
	{
		Object antialiasing = g.getRenderingHint(RenderingHints.KEY_ANTIALIASING);
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setColor(OUTLINE);
		g.fillOval(at.x - 1, at.y - 1, at.width + 2, at.height + 2);
		g.setColor(new Color(locked ? 0x6E6E6E : type.rgb));
		g.fillOval(at.x, at.y, at.width, at.height);
		double cx = at.getCenterX();
		double cy = at.getCenterY();
		double r = at.width * 0.36;
		double w = r * 0.32;
		Path2D spark = new Path2D.Double();
		spark.moveTo(cx, cy - r);
		spark.lineTo(cx + w, cy - w);
		spark.lineTo(cx + r, cy);
		spark.lineTo(cx + w, cy + w);
		spark.lineTo(cx, cy + r);
		spark.lineTo(cx - w, cy + w);
		spark.lineTo(cx - r, cy);
		spark.lineTo(cx - w, cy - w);
		spark.closePath();
		g.setColor(locked ? new Color(0xBDBDBD) : Color.WHITE);
		g.fill(spark);
		if (antialiasing != null)
		{
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, antialiasing);
		}
	}

	private static final Color LOCKED_BADGE = new Color(0xE0342A);
	private static final Color READY_BADGE = new Color(0x2F7BE0);
	private static final Color STARTABLE_BADGE = new Color(0xF07F1E);
	private static final Color DONE_BADGE = new Color(0x3FA34D);
	private static final Color STARTED_BADGE = new Color(0xF2C230);

	/**
	 * A small mark at an icon's lower right: red no-entry for locked or a quest not to be done yet, a green tick for
	 * done, yellow for started, a blue "!" for a quest the player has everything for, an orange one for a quest they can
	 * start but not finish.
	 */
	private static void drawBadge(Graphics2D g, Rectangle at, MapIcons.Look look)
	{
		if (look == MapIcons.Look.NORMAL || look == MapIcons.Look.HIDDEN)
		{
			return;
		}
		Object antialiasing = g.getRenderingHint(RenderingHints.KEY_ANTIALIASING);
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		int size = 9;
		int x = at.x + at.width - size + 2;
		int y = at.y + at.height - size + 2;
		g.setColor(OUTLINE);
		g.fillOval(x - 1, y - 1, size + 2, size + 2);
		Stroke stroke = g.getStroke();
		switch (look)
		{
			case LOCKED:
			case NOT_READY:
				g.setColor(LOCKED_BADGE);
				g.fillOval(x, y, size, size);
				g.setColor(Color.WHITE);
				g.fillRect(x + 2, y + size / 2 - 1, size - 4, 2);
				break;
			case READY:
			case STARTABLE:
				g.setColor(look == MapIcons.Look.READY ? READY_BADGE : STARTABLE_BADGE);
				g.fillOval(x, y, size, size);
				g.setColor(Color.WHITE);
				g.fillRect(x + size / 2 - 1, y + 1, 2, 4);
				g.fillRect(x + size / 2 - 1, y + 6, 2, 2);
				break;
			case DONE:
				g.setColor(DONE_BADGE);
				g.fillOval(x, y, size, size);
				g.setColor(Color.WHITE);
				g.setStroke(new BasicStroke(1.5f));
				g.drawPolyline(new int[]{x + 2, x + 4, x + 7}, new int[]{y + 5, y + 7, y + 2}, 3);
				break;
			default:
				g.setColor(STARTED_BADGE);
				g.fillOval(x, y, size, size);
				break;
		}
		g.setStroke(stroke);
		if (antialiasing != null)
		{
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, antialiasing);
		}
	}

	private static MapIcons.Shown find(List<MapIcons.Shown> shown, MapSpot spot)
	{
		for (MapIcons.Shown icon : shown)
		{
			if (icon.getSpot().equals(spot))
			{
				return icon;
			}
		}
		return null;
	}

	/**
	 * The icon or pin the mouse has rested on for {@link #HOVER_NANOS}, or null: also when a click already opened it,
	 * a menu is open, a mouse button is held, or the mouse is on a button or panel. Asked once a frame, before the
	 * map's lines are drawn, a hovered transport's among them.
	 */
	private Object rested(MapViewport.View view, boolean window, Point mouse, MapSettings settings,
		Selection selection, List<MapIcons.Shown> shown, List<MapPins.Shown> pinsShown)
	{
		Object target = null;
		if (infoOnHover && mouse != null && !dragging && (selection == null || !selection.isMenu())
			&& !onPanel(mouse, view, window, settings))
		{
			for (int i = pinsShown.size() - 1; i >= 0 && target == null; i--)
			{
				if (pinsShown.get(i).getBounds().contains(mouse))
				{
					target = pinsShown.get(i).getPin();
					hoveredAt = pinsShown.get(i).getBounds();
				}
			}
			MapIcons.Shown icon = target == null ? MapIcons.at(shown, mouse.x, mouse.y) : null;
			if (icon != null)
			{
				target = icon.getSpot();
				hoveredAt = icon.getBounds();
			}
		}
		long now = System.nanoTime();
		if (target == null || !target.equals(hovered))
		{
			hovered = target;
			hoveredSince = now;
			return null;
		}
		return now - hoveredSince < HOVER_NANOS || selection != null && target.equals(selection.getSpot())
			? null : target;
	}

	/**
	 * The info box of what the mouse {@link #rested} on; for a dungeon's entrance, the dungeon's preview. It goes when
	 * the mouse moves off; a click keeps it (as the selection).
	 */
	private void drawHovered(Graphics2D g, MapViewport.View view, boolean window, Object target, MapSettings settings,
		Progress progress, List<MapIcons.Shown> shown, Map<Farming.Site, List<Farming.Reading>> farms)
	{
		Rectangle at = hoveredAt;
		if (target instanceof MapPins.Pin)
		{
			MapPins.Pin pin = (MapPins.Pin) target;
			if (!pin.equals(pins.selected()))
			{
				drawBox(g, view, at, pin.getName().isEmpty() ? "Marker" : pin.getName(),
					pinLines(pin, settings.getFloorNumbers()));
			}
			return;
		}
		MapSpot spot = (MapSpot) target;
		// a transport's list of where it goes is drawn last, below
		List<Transports.Destination> destinations = Transports.from(spot);
		WorldPoint from = spot.point();
		WorldPoint to = links.apply(spot);
		if (to != null)
		{
			previewShown = true;
			drawPreview(g, view, at, spot, to, settings, progress);
			return;
		}
		for (MapIcons.Shown icon : shown)
		{
			if (icon.getSpot().equals(spot))
			{
				drawInfo(g, view, icon, settings, progress, farmingLines(spot, farms));
			}
		}
		if (!destinations.isEmpty())
		{
			drawClickPreview(g, view, window, spot, () -> MapIcons.name(spot, progress),
				() -> AdvancedMapPlugin.transportRows(from, destinations), false);
		}
		else
		{
			if (!spot.equals(shopSpot) || spot.getPlane() != shopSpot.getPlane() || progress != notesFor)
			{
				shopSpot = spot;
				notesFor = progress;
				previewed = null;
				shopAt = Shops.of(spot);
				notesAt = MapIcons.notes(spot, progress);
			}
			Shops.Shop shop = shopAt;
			List<SideList.Row> notes = notesAt;
			if (!notes.isEmpty())
			{
				// a minigame: what it is, needs and gives, with its Wiki button as a click keeps it
				drawClickPreview(g, view, window, spot, () -> MapIcons.name(spot, progress), () -> notes, true);
			}
			else if (shop != null)
			{
				drawClickPreview(g, view, window, shop, shop::getName, () -> SideList.shopRows(shop), false);
			}
		}
	}

	/**
	 * The list a click opens on the right (a shop's wares, a transport's places and fares), while the mouse rests on
	 * its icon (owner, 2026-11-07: "I wanted the hover to show the box at the top right"; "hovering on a transport or
	 * any icon needs to show the same details as a click"). Over another shop's or transport's list a click opened,
	 * as pointing at the next one does; never over this one's, nor over search results or the other lists, which it
	 * would hide, nor over the open Filters list, the menu's page or what the search lists under its box. Made once
	 * per icon.
	 */
	private void drawClickPreview(Graphics2D g, MapViewport.View view, boolean window, Object owner,
		java.util.function.Supplier<String> title, java.util.function.Supplier<List<SideList.Row>> rows, boolean wiki)
	{
		Object open = sideList.isOpen() ? sideList.owner() : null;
		// the marker box sits where this list would: the name being typed stays in view
		// a monster's small box would cover only the top of a list a click opened: its name at its icon is enough
		if (editor.isOpen() || open != null && (owner.equals(open)
			|| owner instanceof SpawnMarks.Mark && ((SpawnMarks.Mark) owner).isMonster()
			|| !(open instanceof Shops.Shop || open instanceof MapSpot || open instanceof SpawnMarks.Mark)))
		{
			return;
		}
		if (!owner.equals(previewed))
		{
			clickPreview.open(title.get(), rows.get(), owner, null,
				wiki ? new SideList.Row("Wiki", null, null, null, null, null) : null);
			previewed = owner;
		}
		Map<Button, Rectangle> buttons = buttons(view, window);
		SideList.Layout at = clickPreview.layout(buttons);
		Rectangle list = at.getPanel();
		// nor over the open Filters list, the open menu and its page, or what the search lists under its box: on a
		// narrow map they reach where this goes
		MapMenu shownMenu = menu;
		MapMenu.Layout page = shownMenu != null && shownMenu.isOpen()
			? shownMenu.layout(buttons, view.width, view.height) : null;
		if (filters.isOpen() && MapFilters.layout(buttons.get(Button.FILTERS), view.height).getPanel().intersects(list)
			|| page != null && (page.getMenu().intersects(list)
			|| page.getContent() != null && page.getContent().intersects(list))
			|| search.layout(buttons, view.width).getResults().intersects(list))
		{
			return;
		}
		clickPreview.draw(g, at, null);
	}

	/** True when a point is on one of the map's buttons, its open lists or boxes, or the search bar. */
	/** True when the mouse is on the open menu or its page. */
	private boolean onMenu(Point mouse, MapViewport.View view, boolean window)
	{
		MapMenu shownMenu = menu;
		if (shownMenu == null || !shownMenu.isOpen())
		{
			return false;
		}
		MapMenu.Layout open = shownMenu.layout(buttons(view, window), view.width, view.height);
		return open.getMenu().contains(mouse) || open.getContent() != null && open.getContent().contains(mouse);
	}

	/** The spawn mark the mouse is on, when no icon, pin, menu or panel is over it. */
	private SpawnMarks.Shown spawnAt(MapViewport.View view, boolean window, Point mouse, MapSettings settings,
		Selection selection, List<MapIcons.Shown> shown, List<MapPins.Shown> pinsShown, List<SpawnMarks.Shown> spawns)
	{
		if (spawns.isEmpty() || mouse == null || dragging || selection != null && selection.isMenu()
			|| MapIcons.at(shown, mouse.x, mouse.y) != null || onPanel(mouse, view, window, settings))
		{
			return null;
		}
		for (MapPins.Shown pin : pinsShown)
		{
			if (pin.getBounds().contains(mouse))
			{
				return null;
			}
		}
		return SpawnMarks.at(spawns, mouse.x, mouse.y);
	}

	/** A name in a small box over what it names, kept on the map. */
	private static void drawTag(Graphics2D g, MapViewport.View view, Rectangle over, String text)
	{
		g.setFont(SideList.SMALL);
		java.awt.FontMetrics metrics = g.getFontMetrics();
		int w = metrics.stringWidth(text) + 10;
		int h = metrics.getHeight() + 4;
		int x = Math.max(2, Math.min(view.width - w - 2, over.x + over.width / 2 - w / 2));
		int y = over.y - h - 3 < 2 ? over.y + over.height + 3 : over.y - h - 3;
		drawPanel(g, new Rectangle(x, y, w, h));
		drawShadowed(g, text, x + 5, y + 2 + metrics.getAscent(), TEXT);
	}

	private boolean onPanel(Point mouse, MapViewport.View view, boolean window, MapSettings settings)
	{
		if (buttonAt(mouse.x, mouse.y, view.width, view.height, window) != null)
		{
			return true;
		}
		Map<Button, Rectangle> buttons = buttons(view, window);
		if (filters.isOpen() && MapFilters.layout(buttons.get(Button.FILTERS), view.height).getPanel().contains(mouse))
		{
			return true;
		}
		if (onMenu(mouse, view, window))
		{
			return true;
		}
		if (editor.isOpen() ? MarkerEditor.layout(buttons).getPanel().contains(mouse)
			: sideList.isOpen() && sideList.layout(buttons).getPanel().contains(mouse))
		{
			return true;
		}
		MapSearch.Layout bar = search.layout(buttons, view.width);
		return bar.getBox().contains(mouse) || bar.getResults().contains(mouse);
	}

	/**
	 * A dungeon's preview beside its entrance: its name, a small map around where the entrance leads with that tile
	 * marked, and (for a way underground) the monsters inside; how to go in under it.
	 */
	private void drawPreview(Graphics2D g, MapViewport.View view, Rectangle at, MapSpot spot, WorldPoint to,
		MapSettings settings, Progress progress)
	{
		MapArea toArea = MapArea.of(to.getY());
		String name = DungeonPreview.name(spot, to, search.places(), labels.all());
		String title = name != null ? name : MapIcons.name(spot, progress);
		if (toArea == MapArea.SURFACE && MapArea.of(spot.getY()) != MapArea.SURFACE)
		{
			title = DungeonPreview.wayOutTitle(name, search.places());
		}
		boolean inside = toArea == MapArea.UNDERGROUND;
		DungeonPreview.Look look = inside ? preview.look(to, spot.point())
			: null;
		MapViewport.View small = DungeonPreview.framing(to, look == null ? null : look.getFirstFloor());
		images.requestBesides(to.getPlane(), regionsOn(small, toArea), RegionImages.Level.forZoom(small.zoom),
			inside ? DungeonPreview.regionsAround(look.getFloors()) : Collections.emptyList());

		java.awt.Font titleFont = SideList.BOLD;
		java.awt.Font font = SideList.SMALL;
		FontMetrics titleMetrics = g.getFontMetrics(titleFont);
		FontMetrics metrics = g.getFontMetrics(font);
		List<String> list = new ArrayList<>();
		if (inside)
		{
			int room = Math.max(DungeonPreview.MAP_HEIGHT, MAX_PREVIEW_LINES * metrics.getHeight())
				/ metrics.getHeight() - 1;
			if (!look.isComplete() && !look.getMonsters().isEmpty())
			{
				// floors still being drawn may hold more; the line goes once they are looked through
				room--;
			}
			List<DungeonPreview.Inside> monsters = DungeonPreview.sorted(look.getMonsters(), highestFirst);
			for (int i = 0; i < monsters.size() && list.size() < room; i++)
			{
				if (i == room - 1 && monsters.size() > room)
				{
					list.add("and " + (monsters.size() - i) + " more");
					break;
				}
				list.add(monsters.get(i).text());
			}
			if (list.isEmpty() && look.isComplete())
			{
				// nothing to fight there (the Motherlode Mine): no column, the small map alone (owner, 2026-11-07)
				inside = false;
			}
			else if (list.isEmpty())
			{
				list.add("Looking...");
			}
			else if (!look.isComplete())
			{
				list.add("Still looking...");
			}
		}
		String heading = "Monsters inside";
		int listWidth = 0;
		if (inside)
		{
			listWidth = titleMetrics.stringWidth(heading);
			for (String line : list)
			{
				listWidth = Math.max(listWidth, metrics.stringWidth(line));
			}
		}
		String hint = "Click to go there";
		// what going through needs (a rope into the Kalphite Lair), from dungeon-links.tsv, above the hint
		Shortcuts.Need need = DungeonLinks.needs(spot.getX(), spot.getY(), spot.getPlane());
		MapIcons.Line needs = need == null ? null : MapIcons.needLine(need, progress);
		int contentHeight = Math.max(DungeonPreview.MAP_HEIGHT,
			inside ? titleMetrics.getHeight() + metrics.getHeight() * list.size() : 0);
		int width = PAD * 2 + Math.max(Math.max(titleMetrics.stringWidth(title),
			needs == null ? 0 : metrics.stringWidth(needs.getText())),
			DungeonPreview.MAP_WIDTH + (inside ? PAD + listWidth : 0));
		int height = PAD * 2 + titleMetrics.getHeight() + 4 + contentHeight + 4
			+ metrics.getHeight() * (needs == null ? 1 : 2);
		int x = at.x + at.width + 8;
		if (x + width > view.width - GAP)
		{
			x = at.x - 8 - width;
		}
		x = Math.max(GAP, x);
		int y = Math.max(GAP + BUTTON_HEIGHT + GAP, Math.min(at.y - PAD, view.height - height - GAP));
		drawPanel(g, new Rectangle(x, y, width, height));

		int baseline = y + PAD + titleMetrics.getAscent();
		g.setFont(titleFont);
		g.setColor(TEXT);
		g.drawString(title, x + PAD, baseline);
		int mapX = x + PAD;
		int mapY = y + PAD + titleMetrics.getHeight() + 4;

		Graphics2D map = (Graphics2D) g.create(mapX, mapY, DungeonPreview.MAP_WIDTH, DungeonPreview.MAP_HEIGHT);
		try
		{
			map.setColor(BACKGROUND);
			map.fillRect(0, 0, small.width, small.height);
			drawRegions(map, small, toArea, to.getPlane(), false);
			drawIcons(map, icons.visible(small, toArea, to.getPlane(), settings, progress, false), null);
			double cx = small.screenX(to.getX() + 0.5);
			double cy = small.screenY(to.getY() + 0.5);
			map.setColor(OUTLINE);
			map.fill(new Ellipse2D.Double(cx - 6, cy - 6, 12, 12));
			map.setColor(PLAYER);
			map.fill(new Ellipse2D.Double(cx - 4, cy - 4, 8, 8));
		}
		finally
		{
			map.dispose();
		}
		g.setColor(TIP_EDGE);
		g.drawRect(mapX - 1, mapY - 1, DungeonPreview.MAP_WIDTH + 1, DungeonPreview.MAP_HEIGHT + 1);

		if (inside)
		{
			int listX = mapX + DungeonPreview.MAP_WIDTH + PAD;
			int line = mapY + titleMetrics.getAscent();
			g.setFont(titleFont);
			g.setColor(TEXT);
			g.drawString(heading, listX, line);
			line += titleMetrics.getDescent() + metrics.getAscent();
			g.setFont(font);
			g.setColor(MapIcons.PLAIN);
			for (String text : list)
			{
				g.drawString(text, listX, line);
				line += metrics.getHeight();
			}
		}
		g.setFont(font);
		if (needs != null)
		{
			g.setColor(needs.getColor());
			g.drawString(needs.getText(), x + PAD, y + height - PAD - metrics.getDescent() - metrics.getHeight());
		}
		g.setColor(MapIcons.QUIET);
		g.drawString(hint, x + PAD, y + height - PAD - metrics.getDescent());
	}

	/** The buttons' squares, which no place name may cross. */
	static List<Rectangle> spaceTaken(Map<Button, Rectangle> buttons)
	{
		return new ArrayList<>(buttons.values());
	}

	/** The ids of a map's regions a view shows. */
	private static List<Integer> regionsOn(MapViewport.View view, MapArea area)
	{
		List<Integer> ids = new ArrayList<>();
		int rx0 = Math.max(area.minRegionX, (int) Math.floor(view.worldX(0) / 64));
		int rx1 = Math.min(area.maxRegionX, (int) Math.floor(view.worldX(view.width) / 64));
		int ry0 = Math.max(area.minRegionY, (int) Math.floor(view.worldY(view.height) / 64));
		int ry1 = Math.min(area.maxRegionY, (int) Math.floor(view.worldY(0) / 64));
		for (int rx = rx0; rx <= rx1; rx++)
		{
			for (int ry = ry0; ry <= ry1; ry++)
			{
				ids.add(rx << 8 | ry);
			}
		}
		return ids;
	}

	/** The info box beside an icon: its name, then what the player needs to know about it. Never cut short. */
	private static void drawInfo(Graphics2D g, MapViewport.View view, MapIcons.Shown icon, MapSettings settings,
		Progress progress, List<MapIcons.Line> extra)
	{
		List<MapIcons.Line> lines = new ArrayList<>(MapIcons.info(icon.getSpot(), progress,
			settings.isHidden(icon.getSpot()), settings.getFloorNumbers()));
		lines.addAll(extra);
		drawBox(g, view, icon.getBounds(), MapIcons.name(icon.getSpot(), progress), lines);
	}

	/** An info box beside {@code at}: a title and lines, kept on the screen. */
	private static void drawBox(Graphics2D g, MapViewport.View view, Rectangle at, String title,
		List<MapIcons.Line> lines)
	{
		java.awt.Font titleFont = SideList.BOLD;
		java.awt.Font font = SideList.SMALL;
		FontMetrics titleMetrics = g.getFontMetrics(titleFont);
		FontMetrics metrics = g.getFontMetrics(font);
		int width = titleMetrics.stringWidth(title);
		for (MapIcons.Line line : lines)
		{
			width = Math.max(width, metrics.stringWidth(line.getText()));
		}
		width += PAD * 2;
		int height = PAD * 2 + titleMetrics.getHeight() + metrics.getHeight() * lines.size();
		int x = at.x + at.width + 8;
		if (x + width > view.width - GAP)
		{
			x = at.x - 8 - width;
		}
		x = Math.max(GAP, x);
		int y = Math.max(GAP + BUTTON_HEIGHT + GAP, Math.min(at.y - PAD, view.height - height - GAP));
		drawPanel(g, new Rectangle(x, y, width, height));
		int baseline = y + PAD + titleMetrics.getAscent();
		g.setFont(titleFont);
		g.setColor(TEXT);
		g.drawString(title, x + PAD, baseline);
		baseline += titleMetrics.getDescent() + metrics.getAscent();
		g.setFont(font);
		for (MapIcons.Line line : lines)
		{
			g.setColor(line.getColor());
			g.drawString(line.getText(), x + PAD, baseline);
			baseline += metrics.getHeight();
		}
	}

	/** The farming sites' patches, for the dots and rings here and for the icons, which keep a ready site's in view. */
	void setFarming(Map<Farming.Site, List<Farming.Reading>> farms)
	{
		farming = farms;
		icons.setFarming(farms);
	}

	/** How strong the pulsing ring is at this time, 130 to 255: half to full and back every second and a half. */
	static int pulse(long millis)
	{
		return (int) (130 + 125 * Math.abs(millis % 1500 / 750.0 - 1));
	}

	/** How the farming site an icon stands for is doing; null for another icon, a hidden one or a site not read. */
	private static Farming.Status farmStatus(MapIcons.Shown icon, Map<Farming.Site, List<Farming.Reading>> farms)
	{
		MapSpot spot = icon.getSpot();
		return spot.getGroup() != IconGroup.FARMING || icon.getLook() == MapIcons.Look.HIDDEN ? null
			: Farming.statusNear(spot.getX(), spot.getY(), farms);
	}

	/**
	 * A ring round each of these icons that is a farming site's with something ready, as the settings have it
	 * (fading in and out, solid, or two colors in turn). A map that sits still is painted four times a second,
	 * which the fading rides on.
	 */
	private static void drawReady(Graphics2D g, List<MapIcons.Shown> shown,
		Map<Farming.Site, List<Farming.Reading>> farms, MapSettings settings)
	{
		List<Rectangle> ready = new ArrayList<>();
		for (MapIcons.Shown icon : shown)
		{
			if (farmStatus(icon, farms) == Farming.Status.READY)
			{
				ready.add(icon.getBounds());
			}
		}
		if (ready.isEmpty())
		{
			return;
		}
		long now = System.currentTimeMillis();
		ReadyRing ring = settings.getReadyRing();
		Color color = ring == ReadyRing.TWO_COLORS && now % 1500 < 750 ? settings.getReadyColor2()
			: settings.getReadyColor();
		int alpha = ring == ReadyRing.PULSE ? pulse(now) : 255;
		Color under = new Color(0, 0, 0, alpha);
		Color over = new Color(color.getRed(), color.getGreen(), color.getBlue(), alpha);
		Object antialiasing = g.getRenderingHint(RenderingHints.KEY_ANTIALIASING);
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		Stroke stroke = g.getStroke();
		for (Rectangle at : ready)
		{
			// dark under the color, so it shows on grass as on a cave's floor
			g.setStroke(PlayerMarker.stroke(4f));
			g.setColor(under);
			g.drawOval(at.x - 4, at.y - 4, at.width + 8, at.height + 8);
			g.setStroke(THICK);
			g.setColor(over);
			g.drawOval(at.x - 4, at.y - 4, at.width + 8, at.height + 8);
		}
		g.setStroke(stroke);
		if (antialiasing != null)
		{
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, antialiasing);
		}
	}

	/** A dot on each farming patch icon with its site's state: ready, diseased or dead, growing, empty. */
	private static void drawFarming(Graphics2D g, List<MapIcons.Shown> shown, Map<Farming.Site, List<Farming.Reading>> farms)
	{
		for (MapIcons.Shown icon : shown)
		{
			Farming.Status status = farmStatus(icon, farms);
			if (status == null)
			{
				continue;
			}
			Rectangle at = icon.getBounds();
			int size = Math.max(7, at.width / 3);
			int x = at.x + at.width - size + 2;
			int y = at.y - 2;
			g.setColor(OUTLINE);
			g.fillOval(x - 1, y - 1, size + 2, size + 2);
			g.setColor(status.color);
			g.fillOval(x, y, size, size);
		}
	}

	/** A farming icon's info box lines: each patch of its site, what grows there and when it is ready. */
	static List<MapIcons.Line> farmingLines(MapSpot spot, Map<Farming.Site, List<Farming.Reading>> farms)
	{
		List<MapIcons.Line> lines = new ArrayList<>();
		if (farms == null || spot.getGroup() != IconGroup.FARMING)
		{
			return lines;
		}
		Farming.Site site = Farming.siteNear(spot.getX(), spot.getY());
		List<Farming.Reading> readings = site == null ? null : farms.get(site);
		if (readings == null || readings.isEmpty())
		{
			if (site != null)
			{
				lines.add(new MapIcons.Line("Not known yet: visit it with Time Tracking on", MapIcons.QUIET));
			}
			return lines;
		}
		long now = System.currentTimeMillis() / 1000;
		for (Farming.Reading reading : readings)
		{
			Farming.Patch patch = reading.getPatch();
			String where = patch.getName().isEmpty() ? kindName(patch.getKind()) : patch.getName() + " "
				+ kindName(patch.getKind()).toLowerCase(Locale.ROOT);
			String what = "Weeds".equals(reading.getProduce()) ? "empty" : reading.getProduce();
			String state = reading.getStatus() == Farming.Status.GROWING
				? "ready in " + Farming.timeLeft(reading.getDone() - now)
				: reading.getStatus().label.toLowerCase(Locale.ROOT);
			lines.add(new MapIcons.Line(where + ": " + what + (reading.getStatus() == Farming.Status.EMPTY ? ""
				: ", " + state), reading.getStatus().color));
		}
		return lines;
	}

	/** "HARDWOOD_TREE" as "Hardwood tree". */
	static String kindName(String kind)
	{
		String words = kind.toLowerCase(Locale.ROOT).replace('_', ' ');
		return words.isEmpty() ? words : Character.toUpperCase(words.charAt(0)) + words.substring(1);
	}

	/** A pin's info box lines: what another plugin says of it, or that it is the player's marker, and its tile. */
	static List<MapIcons.Line> pinLines(MapPins.Pin pin, FloorNumbers floors)
	{
		List<MapIcons.Line> lines = new ArrayList<>();
		if (pin.getDetail() != null && !pin.getDetail().isEmpty() && !pin.getDetail().equals(pin.getName()))
		{
			lines.add(new MapIcons.Line(pin.getDetail(), MapIcons.PLAIN));
		}
		WorldPoint at = Prifddinas.toCity(pin.getPoint());
		lines.add(new MapIcons.Line(at.getX() + ", " + at.getY() + (at.getPlane() > 0 ? ", " + floors.name(at.getPlane())
			: ""), MapIcons.QUIET));
		if (pin.getMarker() != null)
		{
			lines.add(new MapIcons.Line("Right-click to edit or remove", MapIcons.QUIET));
		}
		return lines;
	}

	/**
	 * The right-click menu's entries: hide or unhide for an icon, route entries when a routing plugin is chosen, and
	 * Add marker here.
	 */
	static List<MenuEntry> menuEntries(Selection selection, MapSettings settings)
	{
		return menuEntries(selection, settings, null);
	}

	/** As above, for a menu opened on a pin when {@code pin} is set: a marker's Edit and Remove. */
	static List<MenuEntry> menuEntries(Selection selection, MapSettings settings, MapPins.Pin pin)
	{
		List<MenuEntry> entries = new ArrayList<>();
		MapSpot spot = selection.getSpot();
		if (pin != null && pin.getMarker() != null)
		{
			entries.add(new MenuEntry(Action.EDIT_MARKER, "Edit marker"));
			entries.add(new MenuEntry(Action.REMOVE_MARKER, "Remove marker"));
		}
		else if (spot != null)
		{
			entries.add(settings.isHidden(spot) ? new MenuEntry(Action.UNHIDE, "Unhide this icon")
				: new MenuEntry(Action.HIDE, "Hide this icon"));
			entries.add(new MenuEntry(Action.WIKI, "Open its wiki page"));
		}
		else if (pin != null)
		{
			// another plugin's marker, or the house's or a boat's pin, hidden as an icon is (owner, 2026-11-30)
			entries.add(settings.getHidden().contains(pin.getKey()) ? new MenuEntry(Action.UNHIDE, "Unhide this icon")
				: new MenuEntry(Action.HIDE, "Hide this icon"));
		}

		RoutingPlugin routing = settings.getRouting();
		if (routing != null && routing != RoutingPlugin.NONE)
		{
			entries.add(new MenuEntry(Action.ROUTE, "Route here (" + routing.getLabel() + ")"));
			entries.add(new MenuEntry(Action.CLEAR_ROUTE, "Clear route"));
		}
		// not on the player's own marker, which has its own entries; on another plugin's pin (a Sailing charting spot)
		// and the house and boat pins, as on any other spot
		if (pin == null || pin.getMarker() == null)
		{
			entries.add(new MenuEntry(Action.TELEPORTS, "Nearby teleports"));
			entries.add(new MenuEntry(Action.ADD_MARKER, "Add marker here"));
			entries.add(new MenuEntry(Action.REPORT, "Report a problem here"));
		}
		return entries;
	}

	/**
	 * A right-clicked spot as a report says it: what is there (an icon's name), the game's own tile and
	 * floor, and the place it is near ("Bank at 3208, 3220, Floor 3, near Lumbridge").
	 */
	static String spotText(Selection selection, Progress progress, FloorNumbers floors, String place)
	{
		MapSpot spot = selection.getSpot();
		WorldPoint point = Prifddinas.toCity(spot != null ? spot.point()
			: selection.getPoint());
		return (spot != null ? MapIcons.name(spot, progress) + " at " : "") + point.getX() + ", " + point.getY() + ", "
			+ floors.name(point.getPlane()) + (place == null ? "" : ", near " + place);
	}

	/** The menu's name row: the icon's name, or the tile with no icon. */
	static String menuTitle(Selection selection, Progress progress, FloorNumbers floors, MapPins.Pin pin)
	{
		if (pin != null)
		{
			return pin.getName().isEmpty() ? "Marker" : pin.getName();
		}
		return menuTitle(selection, progress, floors);
	}

	static String menuTitle(Selection selection, Progress progress, FloorNumbers floors)
	{
		if (selection.getSpot() != null)
		{
			return MapIcons.name(selection.getSpot(), progress);
		}
		// the game's own tile, in Prifddinas the city's
		WorldPoint point = Prifddinas.toCity(selection.getPoint());
		return point.getX() + ", " + point.getY() + (point.getPlane() > 0 ? ", " + floors.name(point.getPlane())
			: "");
	}

	/** Where the right-click menu sits: its name row, then its entries, kept on the screen. */
	static Rectangle menuBounds(Selection selection, String title, List<MenuEntry> entries, int width, int height)
	{
		FontMetrics metrics = MEASURE.getFontMetrics(SideList.SMALL);
		int menuWidth = metrics.stringWidth(title);
		for (MenuEntry entry : entries)
		{
			menuWidth = Math.max(menuWidth, metrics.stringWidth(entry.getText()));
		}
		menuWidth += PAD * 2;
		int menuHeight = MENU_ROW * (1 + entries.size());
		int x = Math.max(0, Math.min(selection.getX(), width - menuWidth));
		int y = Math.max(0, Math.min(selection.getY(), height - menuHeight));
		return new Rectangle(x, y, menuWidth, menuHeight);
	}

	/** The row of the menu's entry {@code index} (0 is the first entry, under the name row). */
	static Rectangle menuEntryBounds(Rectangle menu, int index)
	{
		return new Rectangle(menu.x, menu.y + MENU_ROW * (index + 1), menu.width, MENU_ROW);
	}

	private static void drawMenu(Graphics2D g, MapViewport.View view, Selection selection, MapSettings settings,
		Progress progress, MapPins.Pin pin, Point mouse)
	{
		String title = menuTitle(selection, progress, settings.getFloorNumbers(), pin);
		List<MenuEntry> entries = menuEntries(selection, settings, pin);
		Rectangle menu = menuBounds(selection, title, entries, view.width, view.height);
		drawPanel(g, menu);
		g.setFont(SideList.SMALL);
		FontMetrics metrics = g.getFontMetrics();
		int baseline = SideList.middle(metrics, MENU_ROW);
		g.setColor(MapIcons.QUIET);
		g.drawString(title, menu.x + PAD, menu.y + baseline);
		for (int i = 0; i < entries.size(); i++)
		{
			Rectangle row = menuEntryBounds(menu, i);
			boolean lit = mouse != null && row.contains(mouse);
			g.setColor(lit ? MENU_ROW_LIT : MENU_ROW_FILL);
			g.fillRect(row.x + 2, row.y, row.width - 4, row.height - 2);
			g.setColor(lit ? MENU_TEXT_LIT : TEXT);
			g.drawString(entries.get(i).getText(), row.x + PAD, row.y + baseline);
		}
	}

	private static void drawPanel(Graphics2D g, Rectangle box)
	{
		g.setColor(TIP);
		g.fillRoundRect(box.x, box.y, box.width, box.height, 8, 8);
		g.setColor(TIP_EDGE);
		g.drawRoundRect(box.x, box.y, box.width - 1, box.height - 1, 8, 8);
	}

	/**
	 * A layer's lines and marks, those on the map shown only: the view reaches past a map's edge, where the other
	 * map's tiles would fall in the dark beside it. Its marks on {@code floor} only, or on every floor for -1.
	 */
	private static void drawLayer(Graphics2D g, MapViewport.View view, MapArea area, MapLayer layer, int floor)
	{
		Stroke stroke = g.getStroke();
		for (MapLayer.Line line : layer.getLines())
		{
			Path2D path = new Path2D.Double();
			boolean first = true;
			for (WorldPoint at : line.getPoints())
			{
				// another plugin's tiles in Prifddinas, on the surface where the map draws the city
				WorldPoint point = Prifddinas.toSurface(at);
				if (MapArea.of(point.getY()) != area)
				{
					// a stretch on the other map: the line is broken there, none runs across to it
					first = true;
					continue;
				}
				double sx = view.screenX(point.getX() + 0.5);
				double sy = view.screenY(point.getY() + 0.5);
				if (first)
				{
					path.moveTo(sx, sy);
					first = false;
				}
				else
				{
					path.lineTo(sx, sy);
				}
			}
			float width = line.getWidth();
			float[] dash = line.isDashed() ? new float[]{width * 3, width * 2} : null;
			g.setStroke(new BasicStroke(width + 2, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 10, dash, 0));
			g.setColor(OUTLINE);
			g.draw(path);
			g.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 10, dash, 0));
			g.setColor(line.getColor());
			g.draw(path);
		}
		g.setStroke(stroke);

		for (MapLayer.Marker marker : layer.getMarkers())
		{
			WorldPoint point = Prifddinas.toSurface(marker.getPoint());
			double sx = view.screenX(point.getX() + 0.5);
			double sy = view.screenY(point.getY() + 0.5);
			if (MapArea.of(point.getY()) != area || sx < -50 || sy < -50 || sx > view.width + 50
				|| sy > view.height + 50 || floor >= 0 && point.getPlane() != floor)
			{
				continue;
			}
			drawMarker(g, marker, sx, sy);
		}
	}

	private static void drawMarker(Graphics2D g, MapLayer.Marker marker, double sx, double sy)
	{
		double r = marker.getSize() / 2.0;
		java.awt.Shape shape;
		switch (marker.getShape())
		{
			case SQUARE:
				shape = new Rectangle((int) Math.round(sx - r), (int) Math.round(sy - r), marker.getSize(), marker.getSize());
				break;
			case DIAMOND:
				shape = new Polygon(
					new int[]{(int) Math.round(sx), (int) Math.round(sx + r), (int) Math.round(sx), (int) Math.round(sx - r)},
					new int[]{(int) Math.round(sy - r), (int) Math.round(sy), (int) Math.round(sy + r), (int) Math.round(sy)},
					4);
				break;
			default:
				shape = new Ellipse2D.Double(sx - r, sy - r, marker.getSize(), marker.getSize());
				break;
		}
		g.setColor(marker.getColor());
		g.fill(shape);
		Stroke stroke = g.getStroke();
		g.setStroke(new BasicStroke(1.5f));
		g.setColor(OUTLINE);
		g.draw(shape);
		g.setStroke(stroke);
		if (marker.getLabel() != null && !marker.getLabel().isEmpty())
		{
			g.setFont(SideList.SMALL);
			int tx = (int) Math.round(sx + r + 4);
			int ty = (int) Math.round(sy + g.getFontMetrics().getAscent() / 2.0 - 1);
			g.setColor(Color.BLACK);
			g.drawString(marker.getLabel(), tx + 1, ty + 1);
			g.setColor(TEXT);
			g.drawString(marker.getLabel(), tx, ty);
		}
	}

	/** How far in from the view's edges the arrow to the player stays: clear of the buttons along the top, the bar. */
	private static final int ARROW_SIDE = 26;
	private static final int ARROW_TOP = GAP + BUTTON_HEIGHT + 22;
	private static final int ARROW_BOTTOM = 40;
	private static final int ARROW_SIZE = 13;
	/** How much of the view's bottom the bar of text takes, at most. */
	static final int BAR_ROOM = 25;

	/**
	 * Where the arrow to the player is drawn (a box around its tip, which a click takes to them), or null: not on,
	 * the player not known, on the other map, in view, or no room for it clear of the map's controls.
	 */
	static Rectangle playerArrow(MapViewport.View view, MapArea area, WorldPoint player, boolean on, boolean window)
	{
		if (!on || player == null || MapArea.of(player.getY()) != area)
		{
			return null;
		}
		double px = view.screenX(player.getX() + 0.5);
		double py = view.screenY(player.getY() + 0.5);
		double left = ARROW_SIDE;
		double right = view.width - ARROW_SIDE;
		double top = ARROW_TOP;
		double bottom = view.height - ARROW_BOTTOM;
		if (px >= 0 && py >= 0 && px <= view.width && py <= view.height || right <= left || bottom <= top)
		{
			return null;
		}
		// from the middle of the view toward the player, to where that line leaves the inner box
		double cx = (left + right) / 2;
		double cy = (top + bottom) / 2;
		double dx = px - cx;
		double dy = py - cy;
		double t = Math.min(dx == 0 ? Double.MAX_VALUE : (dx > 0 ? right - cx : left - cx) / dx,
			dy == 0 ? Double.MAX_VALUE : (dy > 0 ? bottom - cy : top - cy) / dy);
		int x = (int) Math.round(cx + dx * t);
		int y = (int) Math.round(cy + dy * t);
		Rectangle at = new Rectangle(x - ARROW_SIZE - 2, y - ARROW_SIZE - 2, ARROW_SIZE * 2 + 4, ARROW_SIZE * 2 + 4);
		return clear(at, view.height, controls(view, window)) ? at : null;
	}

	/** The map's own controls along its top and bottom: the buttons and the search box. */
	static List<Rectangle> controls(MapViewport.View view, boolean window)
	{
		Map<Button, Rectangle> buttons = buttons(view, window);
		List<Rectangle> taken = spaceTaken(buttons);
		taken.add(MapSearch.layout(buttons, view.width, 0).getBox());
		return taken;
	}

	/**
	 * Moves what is kept at the view's edge (another plugin's icon, the arrow to the player) off the map's own
	 * {@link #controls}, so it is seen and a click finds it: up from the bar and the locate button, down from under
	 * the top row and from a search box under that (a narrow map). False when the view is too small to hold it clear
	 * of them all (under some 160 pixels high): it is then not shown, rather than under or over one of them.
	 */
	static boolean clear(Rectangle at, int height, List<Rectangle> controls)
	{
		// a tall picture (a clue's arrow is 39 high) kept 16 in from the top reaches past it: on the map from the top
		at.y = Math.max(0, Math.min(at.y, height - BAR_ROOM - at.height));
		for (Rectangle each : controls)
		{
			if (each.intersects(at))
			{
				at.y = each.y < height / 2 ? each.y + each.height + 2 : each.y - at.height - 2;
			}
		}
		for (Rectangle each : controls)
		{
			if (each.intersects(at))
			{
				return false;
			}
		}
		return at.y >= 0 && at.y + at.height <= height - BAR_ROOM;
	}

	/** The arrow at the edge pointing to the player when they are off the view, with how many tiles away. */
	private static void drawPlayerArrow(Graphics2D g, MapViewport.View view, MapArea area, WorldPoint player,
		boolean on, Color color, boolean window)
	{
		Rectangle at = playerArrow(view, area, player, on, window);
		if (at == null)
		{
			return;
		}
		double tipX = at.getCenterX();
		double tipY = at.getCenterY();
		double angle = Math.atan2(view.screenY(player.getY() + 0.5) - tipY, view.screenX(player.getX() + 0.5) - tipX);
		Path2D arrow = new Path2D.Double();
		arrow.moveTo(ARROW_SIZE, 0);
		arrow.lineTo(-ARROW_SIZE * 0.7, ARROW_SIZE * 0.75);
		arrow.lineTo(-ARROW_SIZE * 0.35, 0);
		arrow.lineTo(-ARROW_SIZE * 0.7, -ARROW_SIZE * 0.75);
		arrow.closePath();
		Shape shape = java.awt.geom.AffineTransform.getRotateInstance(angle, 0, 0).createTransformedShape(arrow);
		shape = java.awt.geom.AffineTransform.getTranslateInstance(tipX, tipY).createTransformedShape(shape);
		Stroke stroke = g.getStroke();
		g.setStroke(PlayerMarker.stroke(3f));
		g.setColor(OUTLINE);
		g.draw(shape);
		g.setStroke(stroke);
		g.setColor(color);
		g.fill(shape);
		int tiles = (int) Math.max(Math.abs(player.getX() - view.centerX), Math.abs(player.getY() - view.centerY));
		String text = tiles + " tiles";
		g.setFont(SideList.SMALL);
		FontMetrics metrics = g.getFontMetrics();
		// the distance on the arrow's inner side, toward the middle of the view
		int tx = (int) Math.round(tipX - Math.cos(angle) * (ARROW_SIZE + 12) - metrics.stringWidth(text) / 2.0);
		int ty = (int) Math.round(tipY - Math.sin(angle) * (ARROW_SIZE + 10) + metrics.getAscent() / 2.0);
		drawShadowed(g, text, tx, ty, TEXT);
	}

	private static void drawPlayer(Graphics2D g, MapViewport.View view, MapArea area, WorldPoint point,
		MapSettings settings)
	{
		if (point == null || MapArea.of(point.getY()) != area)
		{
			return;
		}
		double sx = view.screenX(point.getX() + 0.5);
		double sy = view.screenY(point.getY() + 0.5);
		// antialiased already: paint() calls this inside the stretch where it has switched that on
		// the locate button's picture, bigger (and as big as set), with a dark edge so it reads on any ground
		double scale = PLAYER_MARKER_SCALE * settings.getPlayerScale() / 100;
		settings.getPlayerMarker().draw(g, sx, sy, scale, OUTLINE, PLAYER_STROKE + 2.5f);
		settings.getPlayerMarker().draw(g, sx, sy, scale, settings.getPlayerColor(), PLAYER_STROKE);
	}

	/** What the bar along the bottom says: the tile under the mouse, and whether places on screen are still loading. */
	static String barText(MapViewport.View view, Point mouse, boolean loading, boolean showZoom)
	{
		// the tile under the mouse, and whether places on screen are still loading; how to use the map is in the
		// help page, not along the bottom (owner, 2026-11-11)
		StringBuilder text = new StringBuilder();
		if (mouse != null && mouse.x >= 0 && mouse.y >= 0)
		{
			// the game's own tile, in Prifddinas the city's, as the menu and the info boxes give it
			WorldPoint at = Prifddinas.toCity(new WorldPoint((int) Math.floor(view.worldX(mouse.x)),
				(int) Math.floor(view.worldY(mouse.y)), 0));
			text.append(at.getX()).append(", ").append(at.getY());
		}
		if (showZoom)
		{
			text.append(text.length() > 0 ? "    " : "").append("Zoom ").append(MapViewport.levelOf(view.zoom));
		}
		if (loading)
		{
			text.append(text.length() > 0 ? "    " : "").append("Loading the map...");
		}
		return text.toString();
	}

	/**
	 * What the notice says under its count while the map is first built: one line, as a glance takes it (owner,
	 * 2026-11-07: "This might be too much text for people who don't read"); the Welcome page says the rest.
	 */
	static final List<String> NOTICE = java.util.Collections.singletonList("This is a one-time build: afterwards the"
		+ " map opens almost instantly.");

	/**
	 * What it says instead while a map built before is built again: a game update, or a plugin update that draws the
	 * map differently, left its saved pictures out of date. They stay on the map until each is drawn again (owner,
	 * 2026-11-18: "rebuilding the map in the background due to a game/plugin update").
	 */
	static final List<String> REBUILD_NOTICE = java.util.Collections.singletonList("In the background, after a game or"
		+ " plugin update.");

	/** The notice's title, with how many regions' floors are still to build. */
	static String noticeTitle(int left, boolean again)
	{
		return String.format(Locale.ROOT, again ? "Rebuilding the map... %,d to go" : "Building the map... %,d to go",
			left);
	}

	/** The notice's lines as last wrapped, with the width they were wrapped to: wrapped again only when that changes. */
	private static volatile Map.Entry<Integer, List<String>> noticeWrapped;

	private static List<String> noticeLines(int width, java.awt.Font font, boolean again)
	{
		Map.Entry<Integer, List<String>> last = noticeWrapped;
		// the rebuild's lines are kept under the width's negative
		width = again ? -width : width;
		if (last != null && last.getKey() == width)
		{
			return last.getValue();
		}
		List<String> lines = new java.util.ArrayList<>();
		for (String paragraph : again ? REBUILD_NOTICE : NOTICE)
		{
			// a little short of the edge: the frame's text can come out a few pixels wider than measured
			lines.addAll(SideList.wrap(paragraph, Math.abs(width) - PAD * 3, font));
		}
		noticeWrapped = new java.util.AbstractMap.SimpleImmutableEntry<>(width, lines);
		return lines;
	}

	/** A box at the top left, under the buttons, saying the map is being built and why. */
	private static void drawNotice(Graphics2D g, MapViewport.View view, Map<Button, Rectangle> buttons, int left,
		boolean again)
	{
		String title = noticeTitle(left, again);
		java.awt.Font titleFont = SideList.BOLD;
		java.awt.Font font = SideList.SMALL;
		FontMetrics titleMetrics = g.getFontMetrics(titleFont);
		FontMetrics metrics = g.getFontMetrics(font);
		int width = Math.min(NOTICE_WIDTH, view.width - GAP * 2);
		List<String> lines = noticeLines(width, font, again);
		Rectangle icons = buttons.get(Button.ICONS);
		int height = PAD * 2 + titleMetrics.getHeight() + metrics.getHeight() * lines.size() + PAD / 2;
		Rectangle box = new Rectangle(icons.x, icons.y + icons.height + GAP, width, height);
		drawPanel(g, box);
		int baseline = box.y + PAD + titleMetrics.getAscent();
		g.setFont(titleFont);
		g.setColor(TEXT);
		g.drawString(title, box.x + PAD, baseline);
		baseline += titleMetrics.getDescent() + PAD / 2 + metrics.getAscent();
		g.setFont(font);
		for (String line : lines)
		{
			g.drawString(line, box.x + PAD, baseline);
			baseline += metrics.getHeight();
		}
	}

	private static void drawBar(Graphics2D g, MapViewport.View view, String text)
	{
		if (text.isEmpty())
		{
			// the mouse off the map and nothing loading: no empty bar
			return;
		}
		g.setFont(SideList.SMALL);
		FontMetrics metrics = g.getFontMetrics();
		Rectangle bar = barBounds(g, view, text);
		g.setColor(BAR);
		g.fillRect(bar.x, bar.y, bar.width, bar.height);
		g.setColor(TEXT);
		g.drawString(text, 8, view.height - 4 - metrics.getDescent());
	}

	/** Where the bar of {@code text} is drawn along the bottom: its text's width and a little more. */
	static Rectangle barBounds(Graphics2D g, MapViewport.View view, String text)
	{
		FontMetrics metrics = g.getFontMetrics(SideList.SMALL);
		int barHeight = metrics.getHeight() + 8;
		return new Rectangle(0, view.height - barHeight, metrics.stringWidth(text) + 16, barHeight);
	}

	private static void drawButtons(Graphics2D g, MapViewport.View view, MapArea area, int plane, boolean window,
		MapSettings settings, boolean located, boolean following, boolean maximized, boolean filtersOpen,
		boolean menuOpen)
	{
		Map<Button, Rectangle> buttons = buttons(view, window);
		for (Map.Entry<Button, Rectangle> entry : buttons.entrySet())
		{
			Rectangle button = entry.getValue();
			g.setColor(BAR);
			if (entry.getKey() == Button.LOCATE)
			{
				drawLocate(g, button, located, following, settings);
				continue;
			}
			if (entry.getKey() == Button.FLOOR_UP || entry.getKey() == Button.FLOOR_DOWN)
			{
				boolean up = entry.getKey() == Button.FLOOR_UP;
				// down from the ground leads underground
				boolean enabled = up ? plane < RegionImages.PLANES - 1 : plane > 0 || area == MapArea.SURFACE;
				drawFloorButton(g, button, up, enabled);
				continue;
			}
			fill(g, button);
			switch (entry.getKey())
			{
				case CLOSE:
					drawCross(g, button);
					break;
				case MAXIMIZE:
					drawMaximize(g, button, maximized);
					break;
				case AREA:
					// the floor's short name: "G", "2" and so on; on the underground map "U", then "U2" for a floor
					// above a dungeon's lowest. Its tip says what a press does
					FloorNumbers floors = settings.getFloorNumbers();
					drawLabel(g, button, area == MapArea.UNDERGROUND ? plane == 0 ? "U" : "U" + floors.shortName(plane)
						: floors.shortName(plane));
					break;
				case MENU:
					drawMenuButton(g, button, menuOpen);
					break;
				case ICONS:
					drawSwitch(g, button, "Icons", !settings.isIconsOff());
					break;
				case FILTERS:
					drawFiltersButton(g, button, filtersOpen, settings.getGroups().size() < IconGroup.values().length
						|| !settings.getHiddenTypes().isEmpty());
					break;
				default:
					drawPopIcon(g, button, !window);
					break;
			}
		}
	}

	/** The Slayer button: the game's Slayer master icon, lit while the task's spawns show, faded while hidden. */
	/** A button's rounded background, in the colour set. */
	private static void fill(Graphics2D g, Rectangle button)
	{
		g.fillRoundRect(button.x, button.y, button.width, button.height, 8, 8);
	}

	/** An arrow button that moves up or down a floor, dimmed when there is no floor that way. */
	private static void drawFloorButton(Graphics2D g, Rectangle button, boolean up, boolean enabled)
	{
		g.setColor(BAR);
		fill(g, button);
		// antialiased already: paint() calls this inside the stretch where it has switched that on
		int cx = button.x + button.width / 2;
		int cy = button.y + button.height / 2;
		int half = 7;
		int tip = up ? cy - 5 : cy + 5;
		int base = up ? cy + 4 : cy - 4;
		g.setColor(enabled ? TEXT : new Color(0x5A5A5A));
		g.fill(new Polygon(new int[]{cx - half, cx + half, cx}, new int[]{base, base, tip}, 3));
	}

	/**
	 * The Filters button: a funnel, its name and an arrow; lit while its list is open, with a dot while some icons are
	 * filtered out.
	 */
	private static void drawFiltersButton(Graphics2D g, Rectangle button, boolean open, boolean filtering)
	{
		if (open)
		{
			g.setColor(new Color(255, 255, 255, 40));
			fill(g, button);
		}
		// antialiased already: paint() calls this inside the stretch where it has switched that on
		int x = button.x + PAD;
		int y = button.y + (button.height - 12) / 2;
		g.setColor(TEXT);
		g.fill(new Polygon(new int[]{x, x + 12, x + 7, x + 7, x + 5, x + 5}, new int[]{y, y, y + 6, y + 12, y + 10, y + 6},
			6));
		if (filtering)
		{
			g.setColor(new Color(0xF29A30));
			g.fillOval(x + 9, y - 3, 6, 6);
		}
		int arrowX = button.x + button.width - PAD - 7;
		int arrowY = button.y + button.height / 2 - 2;
		g.setColor(TEXT);
		g.fill(new Polygon(new int[]{arrowX, arrowX + 7, arrowX + 3}, open ? new int[]{arrowY + 4, arrowY + 4, arrowY}
			: new int[]{arrowY, arrowY, arrowY + 4}, 3));
		if (button.width < FILTERS_WIDTH)
		{
			// the funnel alone on a narrow map; its tip says what it is
			return;
		}
		g.setFont(SideList.SMALL);
		FontMetrics metrics = g.getFontMetrics();
		g.drawString("Filters", x + 18, button.y + SideList.middle(metrics, button.height));
	}

	/** A button that is on or off: a box, ticked when on, before its name. */
	private static void drawSwitch(Graphics2D g, Rectangle button, String text, boolean on)
	{
		int box = 12;
		// the tick box alone, in the middle, on a narrow map; its tip says what it is
		boolean boxOnly = button.width < ICONS_WIDTH;
		int bx = boxOnly ? button.x + (button.width - box) / 2 : button.x + PAD;
		int by = button.y + (button.height - box) / 2;
		g.setColor(on ? new Color(0x3FA34D) : new Color(0x2A333D));
		g.fillRect(bx, by, box, box);
		g.setColor(TEXT);
		g.drawRect(bx, by, box, box);
		if (on)
		{
			Stroke stroke = g.getStroke();
			g.setStroke(THICK);
			g.drawPolyline(new int[]{bx + 3, bx + 5, bx + 10}, new int[]{by + 6, by + 9, by + 3}, 3);
			g.setStroke(stroke);
		}
		if (boxOnly)
		{
			return;
		}
		g.setFont(SideList.SMALL);
		FontMetrics metrics = g.getFontMetrics();
		g.drawString(text, bx + box + 6, button.y + SideList.middle(metrics, button.height));
	}

	/** The find-me button: a round button with a location mark, dimmed while there is no player to find. */
	/** The button that finds the player: lit (a blue disc, a white crosshair) while the map follows them. */
	private static void drawLocate(Graphics2D g, Rectangle button, boolean located, boolean following,
		MapSettings settings)
	{
		// antialiased already: paint() calls this inside the stretch where it has switched that on
		Color color = settings.getPlayerColor();
		g.setColor(following && located ? color : BAR);
		g.fillOval(button.x, button.y, button.width, button.height);
		PlayerMarker marker = settings.getPlayerMarker();
		// as big as the button allows; a pin's point is on its spot, so the button's middle holds the whole pin
		double scale = button.width / MARKER_BUTTON;
		marker.draw(g, button.getCenterX(), button.getCenterY() + (marker == PlayerMarker.PIN ? 8 * scale : 0), scale,
			following && located ? PLAYER : located ? color : new Color(0x707070), 2);
	}

	/** Three lines, lit while the menu is open. */
	private static void drawMenuButton(Graphics2D g, Rectangle button, boolean open)
	{
		if (open)
		{
			g.setColor(new Color(255, 255, 255, 40));
			fill(g, button);
		}
		g.setColor(TEXT);
		int x = button.x + (button.width - 14) / 2;
		int y = button.y + (button.height - 10) / 2;
		for (int i = 0; i < 3; i++)
		{
			g.fillRect(x, y + i * 4, 14, 2);
		}
	}

	private static void drawLabel(Graphics2D g, Rectangle button, String text)
	{
		g.setFont(SideList.SMALL);
		FontMetrics metrics = g.getFontMetrics();
		g.setColor(TEXT);
		g.drawString(text, button.x + (button.width - metrics.stringWidth(text)) / 2,
			button.y + SideList.middle(metrics, button.height));
	}

	/** The maximize button's square, or, while maximized, two overlapping squares to go back, as windows show. */
	private static void drawMaximize(Graphics2D g, Rectangle button, boolean maximized)
	{
		Stroke stroke = g.getStroke();
		g.setStroke(THICK);
		g.setColor(TEXT);
		int inset = 8;
		int size = button.width - inset * 2;
		if (maximized)
		{
			int small = size - 4;
			g.drawRect(button.x + inset + 4, button.y + inset, small, small);
			g.setColor(BAR);
			g.fillRect(button.x + inset, button.y + inset + 4, small, small);
			g.setColor(TEXT);
			g.drawRect(button.x + inset, button.y + inset + 4, small, small);
		}
		else
		{
			g.drawRect(button.x + inset, button.y + inset, size, size);
		}
		g.setStroke(stroke);
	}

	/**
	 * The pop out button's icon: a window with an arrow leaving it up and right ({@code out}), or, in the pop-out
	 * window, coming into it down and left (back over the game).
	 */
	private static void drawPopIcon(Graphics2D g, Rectangle button, boolean out)
	{
		Stroke stroke = g.getStroke();
		// antialiased already: paint() calls this inside the stretch where it has switched that on
		g.setStroke(PlayerMarker.stroke(2f));
		g.setColor(TEXT);
		int x = button.x + 7;
		int y = button.y + 9;
		int size = button.width - 16;
		// the window, open at its top right corner where the arrow passes
		g.drawLine(x, y, x + size / 2, y);
		g.drawLine(x, y, x, y + size);
		g.drawLine(x, y + size, x + size, y + size);
		g.drawLine(x + size, y + size, x + size, y + size / 2);
		int tipX = out ? button.x + button.width - 6 : x + size / 2 + 1;
		int tipY = out ? button.y + 6 : y + size / 2 - 1;
		int tailX = out ? x + size / 2 + 1 : button.x + button.width - 6;
		int tailY = out ? y + size / 2 - 1 : button.y + 6;
		g.drawLine(tailX, tailY, tipX, tipY);
		// the arrow's head, at its tip: along the box's edges
		int head = 5;
		int dx = out ? -1 : 1;
		int dy = out ? 1 : -1;
		g.drawLine(tipX, tipY, tipX + dx * head, tipY);
		g.drawLine(tipX, tipY, tipX, tipY + dy * head);
		g.setStroke(stroke);
	}

	private static void drawCross(Graphics2D g, Rectangle button)
	{
		Stroke stroke = g.getStroke();
		g.setStroke(PlayerMarker.stroke(2.5f));
		g.setColor(TEXT);
		int inset = 9;
		g.drawLine(button.x + inset, button.y + inset, button.x + button.width - inset, button.y + button.height - inset);
		g.drawLine(button.x + button.width - inset, button.y + inset, button.x + inset, button.y + button.height - inset);
		g.setStroke(stroke);
	}
}

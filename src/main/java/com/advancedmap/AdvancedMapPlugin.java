/*
 * SPDX-License-Identifier: BSD-2-Clause
 * Copyright (c) 2026, Brettgod1355 <github.com/Brettgod1355>
 * See LICENSE for redistribution conditions and disclaimer.
 */
package com.advancedmap;

import com.advancedmap.cache.MapLinks;
import com.google.inject.Provides;
import java.awt.Rectangle;
import java.awt.event.KeyEvent;
import java.io.IOException;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Menu;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.Player;
import net.runelite.api.WorldEntity;
import net.runelite.api.WorldType;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.BeforeRender;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.MenuOpened;
import net.runelite.api.events.PostMenuSort;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.PluginChanged;
import net.runelite.client.events.PluginMessage;
import net.runelite.client.events.RuneScapeProfileChanged;
import net.runelite.client.game.ItemManager;
import net.runelite.client.input.KeyManager;
import net.runelite.client.input.MouseManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.ui.JagexColors;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.ui.overlay.worldmap.WorldMapPoint;
import net.runelite.client.ui.overlay.worldmap.WorldMapPointManager;
import net.runelite.client.util.ColorUtil;
import net.runelite.client.util.HotkeyListener;
import net.runelite.client.events.OverlayMenuClicked;
import net.runelite.client.ui.overlay.OverlayMenuEntry;
import net.runelite.client.util.LinkBrowser;

@Slf4j
@PluginDescriptor(
	name = "Advanced Map",
	internalName = "advanced-map",
	description = "A resizable world map, full screen or in its own window, drawn from the game's own map data",
	tags = {"map", "world map", "worldmap", "full screen", "fullscreen", "zoom", "atlas"}
)
public class AdvancedMapPlugin extends Plugin
{
	/** The community and the code, where the menu's pages and a problem's report lead. */
	static final String DISCORD_URL = "https://discord.gg/c85DK83jWx";
	static final String GITHUB_URL = "https://github.com/Brettgod1355/Advanced-Map";
	/** Where the map opens when there is no player to center on (the login screen). */
	static final WorldPoint LUMBRIDGE = new WorldPoint(3222, 3218, 0);
	/** Where the underground map opens when the player is not underground (Edgeville Dungeon). */
	static final WorldPoint EDGEVILLE_DUNGEON = new WorldPoint(3096, 9867, 0);
	/** Two render threads: a fixed count, as the Plugin Hub asks. */
	private static final int RENDER_THREADS = 2;
	/** How often the player's levels and quests are read again while the map is open, in game ticks (3 s). */
	private static final int PROGRESS_TICKS = 5;
	/** How often, while the map is open, Shortest Path is asked what route it is showing (3 ticks, about 2 s). */
	private static final int ROUTE_TICKS = 3;
	/** How far the mouse may move between press and release for it to count as a click, in pixels. */
	static final int CLICK_SLOP = 4;
	/** The layer marking a searched monster's spawns, or a place's spots when it has several. */
	static final String SEARCH_LAYER = "advancedmap:search";
	/** A search result is shown at least this close (pixels per tile). */
	static final double SEARCH_ZOOM = 4;
	static final long EXTRAS_MILLIS = 1000;
	static final long FARMING_MILLIS = 10_000;
	/** The package of RuneLite's World Map plugin, whose world map markers are the game's icons again. */
	static final String CORE_WORLD_MAP = "net.runelite.client.plugins.worldmap.";

	@Inject
	private Client client;

	@Inject
	private ClientThread clientThread;

	@Inject
	private OverlayManager overlayManager;

	@Inject
	private MouseManager mouseManager;

	@Inject
	private KeyManager keyManager;

	@Inject
	private net.runelite.client.ui.ClientUI clientUI;

	@Inject
	private EventBus eventBus;

	@Inject
	private AdvancedMapConfig config;

	@Inject
	private ConfigManager configManager;

	@Inject
	private PluginManager pluginManager;

	@Inject
	private ItemManager itemManager;

	@Inject
	private WorldMapPointManager worldMapPointManager;
	/** One view per map, each remembering where it was left. */
	private final Map<MapArea, MapViewport> viewports = new EnumMap<>(MapArea.class);
	private volatile MapArea area = MapArea.SURFACE;
	/** The mouse's side buttons, as Java numbers them: back and forward. */
	static final int BACK_BUTTON = 4;
	static final int FORWARD_BUTTON = 5;
	private final JumpHistory jumps = new JumpHistory();
	private ExecutorService executor;
	/** The markers' file work, one task after another, so a read never runs ahead of a save made before it. */
	private ExecutorService markerFiles;
	private CacheReader reader;
	// these three are open to the package for the development client's map check (in the test folder)
	ClientMapSource source;
	MapIcons icons;
	MapLabels labels;
	private final MapFilters filters = new MapFilters();
	private final SideList sideList = new SideList();
	private final MapSearch search = new MapSearch();
	private final MapPins pins = new MapPins();
	private final MarkerEditor editor = new MarkerEditor();
	private final MapMenu menu = new MapMenu(this::savedMapStatus, this::buildState);
	/** Whether the Welcome page opened by itself since the plugin started. */
	private volatile boolean welcomedThisRun;
	/** Whether the whole map has been seen built ({@link StateFile#MAP_BUILT}). */
	private volatile boolean mapBuilt;
	/** The player chose "Build the map again" this run: the saved map was deleted. */
	private volatile boolean deleted;
	/** What is remembered about this computer: versions, the Welcome, the map built. Set in startUp. */
	private volatile StateFile state = new StateFile(null);
	private final java.util.concurrent.atomic.AtomicInteger touches = new java.util.concurrent.atomic.AtomicInteger();
	private volatile MarkerStore markerStore;
	/** When the pins, farming patches and Slayer task were last read, in milliseconds. Client thread, reset elsewhere. */
	private volatile long extrasRead;
	private volatile long farmingRead;
	/** The Slayer task drawn now ("Goblins:24"), or null. */
	private volatile String slayerShown;
	/** The search's extra entries and what they were built from. */
	private List<MapSearch.Entry> extraEntries = Collections.emptyList();
	/** The game's own world maps by name (Zanaris, Keldagrim), for the search; read with the place names. */
	private volatile Map<String, WorldPoint> gameMaps = Collections.emptyMap();
	private Object extraKey;
	/** The pin a right-click menu is open on, or null. */
	private volatile MapPins.Pin menuPin;
	private volatile boolean labelsLoading;
	private volatile boolean regionsListing;
	// open to the package for the development client's map watch
	RegionImages images;
	private MapPreparer preparer;
	private MapMessages messages;
	private ShortestPathRoute shortestPathRoute;
	private MapPainter painter;
	private MapOverlay overlay;
	private MapInput input;
	private HotkeyListener hotkey;
	private HotkeyListener targetKey;
	/** Open over the game view. */
	private volatile boolean mapOpen;
	/** Open in its own window; the window itself is touched on the Swing thread only. */
	private volatile boolean windowOpen;
	/** The orb's two settings, read once and again on a change: the menu is sorted every frame. */
	private volatile boolean orbLeftClick;
	private volatile boolean orbMenu;
	/** Between startUp and shutDown: a task queued for the client thread before a stop finds nothing to work on. */
	private volatile boolean started;
	/** The saved map could not be opened this run: the Welcome page says so instead of "not ready". */
	private volatile boolean storeFailed;
	private MapWindow window;
	/** Where the player stands, kept by the client thread for the window to draw. */
	private volatile WorldPoint player;
	/** Stretched Mode's enlargement, for the pop-out window to match. */
	private volatile double windowScale = 1;
	private static final double MAX_WINDOW_SCALE = 4;
	/** Where the player was last seen, map open or not, for the background drawing to start near them. */
	private volatile WorldPoint lastSeen;
	volatile MapSettings settings;
	volatile Progress progress = Progress.NONE;
	private volatile MapPainter.Selection selection;
	/** The map's box over the game: where it is, its size, maximized or not. */
	private volatile GameBox gameBox = new GameBox("", false);
	/** The map keeps itself on the player as they move: the locate button's doing, until the map is moved. */
	private volatile boolean following;
	/** The map was moved off the player since the locate button last put it on them: it opens where it was left. */
	private volatile boolean moved;
	/** The floor shown: 0 for the ground, up to 3. */
	private volatile int plane;
	private int ticks;

	@Provides
	AdvancedMapConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(AdvancedMapConfig.class);
	}

	@Override
	protected void startUp()
	{
		executor = Executors.newFixedThreadPool(RENDER_THREADS, task ->
		{
			Thread thread = new Thread(task, "Advanced Map renderer");
			thread.setDaemon(true);
			return thread;
		});
		newViews();
		mapOpen = false;
		windowOpen = false;
		// what was read and drawn before the plugin was last stopped is gone with it: read and drawn again
		slayerShown = null;
		extrasRead = 0;
		farmingRead = 0;
		forgetWhatWasShown();
		// RuneLite starts a plugin on the Swing thread: the bundled tables (845 KB, a quarter second) are read off it;
		// everything reads them through fields that are empty until then, so a map opened at once shows them a moment late
		SpawnMarks.started();
		executor.execute(this::loadTables);
		gameState = GameState.UNKNOWN;
		clientThread.invokeLater(() ->
		{
			gameState = client.getGameState();
		});
		reader = new CacheReader(GameCache.of(client, () -> gameState));
		shortestPathRoute = new ShortestPathRoute();
		source = new ClientMapSource(reader);
		icons = new MapIcons();
		itemDiscs.clear();
		itemPictures.clear();
		itemDiscsAsked.clear();
		icons.setItemPictures(this::itemDisc);
		labels = new MapLabels();
		labelsLoading = false;
		regionsListing = false;
		moveHiddenIcons();
		// GPS was a choice of "Route with" until 1.4: a saved one is no value of the setting any more, and RuneLite
		// would log that, with its stack, at every read of the settings (the CI audit, 2026-12-01)
		if ("GPS".equals(configManager.getConfiguration(AdvancedMapConfig.GROUP, "routing")))
		{
			configManager.unsetConfiguration(AdvancedMapConfig.GROUP, "routing");
		}
		settings = readSettings();
		orbLeftClick = config.orbLeftClick();
		orbMenu = config.orbMenu();
		search.setSkipped(MapSearch.Scope.parse(config.searchSkipped()));
		progress = Progress.NONE;
		selection = null;
		plane = 0;
		images = new RegionImages(source, executor, icons);
		// RuneLite keeps the plugin object between a stop and a start: last run's failure and Sailing icons are not this
		// run's (a preparer step still finishing at the stop may have put some back after it forgot them)
		storeFailed = false;
		linksRead = false;
		// nor is last run's "Build the map again": kept, a later rebuild after a game or plugin update read "Building
		// the map" and counted its floors twice (PR audit, 2026-11-28)
		deleted = false;
		YourPlaces.start();
		executor.execute(this::openStore);
		markerFiles = Executors.newSingleThreadExecutor(task ->
		{
			Thread thread = new Thread(task, "Advanced Map markers");
			thread.setDaemon(true);
			return thread;
		});
		markerFiles.execute(this::openMarkers);
		lastSeen = null;
		preparer = new MapPreparer(images, source, () -> true,
			() -> lastSeen != null ? lastSeen : LUMBRIDGE);
		preparer.start();
		messages = new MapMessages(this::openMap);
		painter = new MapPainter(images, messages, icons, labels, filters, sideList, search);
		painter.setMenu(menu);
		painter.setPins(pins, editor);
		painter.setExecutor(executor);
		// a new painter does not follow: neither does the map, until the locate button is pressed again
		following = false;
		moved = false;
		painter.setMultiCombat(config.multiCombat());
		painter.setItemPictures(this::itemPicture);
		painter.setInfoOnHover(config.infoOnHover());
		painter.setHighestFirst(config.monsterOrder() == MonsterOrder.HIGHEST_FIRST);
		painter.setPlayerArrow(config.playerArrow());
		// a map built before and now built again: not when the player had it deleted, which is a first build once more
		painter.setToPrepare(this::leftToPrepare, () -> mapBuilt && !deleted);
		painter.setLinks(this::leadsTo);
		overlay = new MapOverlay(client::getCanvasWidth, client::getCanvasHeight, this, painter);
		readBox();
		input = new MapInput(this, client::getCanvasWidth, client::getCanvasHeight,
			at -> client.isStretchedEnabled() ? MapInput.unstretched(at, client.getStretchedDimensions(),
				client.getRealDimensions()) : at);
		hotkey = new HotkeyListener(() -> config.toggleKey())
		{
			@Override
			public void hotkeyPressed()
			{
				toggleMap();
			}
		};
		targetKey = new HotkeyListener(() -> config.targetKey())
		{
			@Override
			public void hotkeyPressed()
			{
				targetDown = System.currentTimeMillis();
				clientThread.invokeLater(() ->
				{
					List<MapPins.Pin> spots = targets();
					if (!spots.isEmpty())
					{
						show(spots.get(nextTarget(spots, isOpen(), shown, lookingAt())));
					}
				});
			}

			@Override
			public void hotkeyReleased()
			{
				targetDown = 0;
			}

			@Override
			public void focusLost()
			{
				// the game lost the keyboard, often to the map's own window the key just opened: the key is still
				// down there, and its repeats in the window are not a second press. Counted from now, and only for
				// a key this let go of: where the keyboard went is not told, and a key let go in another program
				// is never heard of again
				long was = targetDown;
				super.focusLost();
				if (targetDown != was)
				{
					targetDown = System.currentTimeMillis();
				}
			}
		};
		overlayManager.add(overlay);
		hearMouseFirst();
		keyManager.registerKeyListener(input);
		keyManager.registerKeyListener(hotkey);
		keyManager.registerKeyListener(targetKey);
		welcomedThisRun = false;
		StateFile remembered;
		try
		{
			remembered = new StateFile(getPluginDirectory(), markerFiles);
		}
		catch (IOException e)
		{
			log.warn("Advanced Map cannot reach its data folder; what it remembers about this computer is kept for this"
				+ " run only", e);
			remembered = new StateFile(null);
		}
		state = remembered;
		String lastVersion = remembered.get(StateFile.LAST_VERSION);
		if (lastVersion.isEmpty() && !config.lastVersion().isEmpty())
		{
			// an earlier version kept it in the profile: moved here once, so this start counts as the update it is
			lastVersion = config.lastVersion();
			remembered.set(StateFile.LAST_VERSION, lastVersion);
			configManager.unsetConfiguration(AdvancedMapConfig.GROUP, AdvancedMapConfig.LAST_VERSION);
		}
		WhatsNew.Start start = WhatsNew.start(lastVersion);
		if (start.isUpdated())
		{
			// an update: the player has had the map before, so no Welcome, and their map counts as built (a game
			// update's few new regions never open the Welcome page); What's new opens with the map next time
			remembered.set(StateFile.WELCOMED, true);
			remembered.set(StateFile.MAP_BUILT, true);
			if (start.isNews())
			{
				remembered.set(StateFile.WHATS_NEW_FOR, WhatsNew.VERSION);
			}
		}
		if (!WhatsNew.VERSION.equals(lastVersion))
		{
			// the version is noted at once: a client closed before the map was next opened does not take its next start
			// for an update again (What's new waits in the file meanwhile)
			remembered.set(StateFile.LAST_VERSION, WhatsNew.VERSION);
		}
		mapBuilt = remembered.is(StateFile.MAP_BUILT);
		started = true;
	}

	/**
	 * Closes the side list, drops the selected marker and empties the search: RuneLite keeps the plugin object between
	 * a stop and a start, and these live in it, while the lines and marks they belonged to went with the stop.
	 */
	void forgetWhatWasShown()
	{
		sideList.close();
		pins.select(null);
		search.clear();
	}

	/** Reads every bundled table; the search's last, so that its index is built again with what the others read. */
	private void loadTables()
	{
		MiningSites.load();
		RareTrees.load();
		Transports.load();
		Shops.load();
		Spawns.load();
		// before the marks show: a mark pointed at the moment it appears has its monster's details
		MonsterInfo.load();
		SpawnMarks.load();
		MultiCombat.load();
		Farming.load();
		SlayerTask.load();
		DungeonPreview.load();
		// their pictures too: the first paint read all of them (the stress test, 2026-11-15)
		Teleport.values().forEach(Teleport::picture);
		search.load();
	}

	@Override
	protected void shutDown()
	{
		started = false;
		forgetClue();
		boolean wasOpen = mapOpen || windowOpen;
		mapOpen = false;
		windowOpen = false;
		// RuneLite stops a plugin on the Swing thread: the window goes at once, so no click on it can reach the plugin
		// after what follows is gone (a later start would otherwise find the map open from such a click)
		Runnable closeWindow = () ->
		{
			MapWindow open = window;
			window = null;
			if (open != null)
			{
				open.dispose();
			}
		};
		if (SwingUtilities.isEventDispatchThread())
		{
			closeWindow.run();
		}
		else
		{
			SwingUtilities.invokeLater(closeWindow);
		}
		giveKeysBack();
		if (wasOpen)
		{
			// other plugins following the map's state learn it closed
			clientThread.invokeLater(() -> postState(false));
		}
		// startUp may have stopped part way (it threw): undo only what it got to
		if (preparer != null)
		{
			preparer.stop();
		}
		if (hotkey != null)
		{
			keyManager.unregisterKeyListener(hotkey);
			keyManager.unregisterKeyListener(targetKey);
		}
		if (input != null)
		{
			keyManager.unregisterKeyListener(input);
			mouseManager.unregisterMouseWheelListener(input);
			mouseManager.unregisterMouseListener(input);
		}
		if (overlay != null)
		{
			overlayManager.remove(overlay);
		}
		if (reader != null)
		{
			reader.close();
		}
		if (executor != null)
		{
			executor.shutdownNow();
		}
		if (markerFiles != null)
		{
			// saves already asked for still finish
			markerFiles.shutdown();
		}
		markerFiles = null;
		if (messages != null)
		{
			messages.clear();
		}
		executor = null;
		reader = null;
		source = null;
		icons = null;
		labels = null;
		YourPlaces.forget();
		SpawnMarks.forget();
		yourPlaces = Collections.emptyList();
		// RuneLite keeps the plugin object while it is off: let go of pictures and other plugins' pins
		itemDiscs.clear();
		itemPictures.clear();
		itemDiscsAsked.clear();
		pins.setOthers(Collections.emptyList());
		images = null;
		preparer = null;
		messages = null;
		painter = null;
		overlay = null;
		input = null;
		hotkey = null;
		targetKey = null;
		shown = null;
	}

	@Subscribe
	public void onBeforeRender(BeforeRender event)
	{
		// one read of each field: the plugin may be stopping on the Swing thread while this frame runs
		CacheReader reads = reader;
		if (reads != null)
		{
			reads.service();
		}
		if (mapOpen || windowOpen)
		{
			WorldPoint before = player;
			player = Prifddinas.toSurface(currentPlayerLocation());
			if (!java.util.Objects.equals(before, player))
			{
				// the marker, and the view when following: a paint is due
				touched();
			}
			follow();
		}
		if (windowOpen)
		{
			windowScale = stretchedScale();
		}
		long now = System.currentTimeMillis();
		if ((mapOpen || windowOpen) && now - extrasRead >= EXTRAS_MILLIS)
		{
			extrasRead = now;
			readExtras(now);
		}
	}

	/** The house and boat pins last read: kept through a scene load, which drops none of them. */
	private volatile List<MapPins.Pin> yourPlaces = Collections.emptyList();

	/**
	 * The logged-in account's house and boat pins: read again while logged in, the last ones kept while a scene loads
	 * (a region's edge, a teleport, often while sailing), none while out of the game. Client thread.
	 */
	private List<MapPins.Pin> yourPlaces()
	{
		GameState state = client.getGameState();
		if (state == GameState.LOGGED_IN)
		{
			try
			{
				// the names read once: the plugin may be stopping on the Swing thread meanwhile
				yourPlaces = YourPlaces.read(client, labelsNow(), progress.getCategoryNames());
			}
			catch (RuntimeException e)
			{
				// the game's own varbit table missing (seen on a fresh cache at the login screen, 2026-11-07): the last
				// pins kept, asked again a second later, never an error out of the frame
				log.debug("could not read the house and boats", e);
			}
		}
		else if (state != GameState.LOADING && state != GameState.HOPPING)
		{
			// out of the game; a scene load or a world hop keeps the account and its pins
			yourPlaces = Collections.emptyList();
		}
		return yourPlaces;
	}

	/**
	 * Other plugins' world map markers as pins, read afresh; none with the setting off. With {@code spots}, only
	 * those a plugin sends the player to ({@link #isSpot}). Client thread.
	 */
	private List<MapPins.Pin> pluginPins(boolean spots)
	{
		List<MapPins.Pin> out = new ArrayList<>();
		if (config.pluginMarkers())
		{
			// RuneLite lists the markers only to plugins of its own; a check that keeps every marker reads them all
			worldMapPointManager.removeIf(point ->
			{
				// asked before a pin is made: the Sailing plugin alone has hundreds of markers
				if (!spots || isSpot(point.isJumpOnClick(), point.getClass().getName()))
				{
					MapPins.Pin pin = pinOf(point);
					if (pin != null)
					{
						out.add(pin);
					}
				}
				return false;
			});
		}
		return out;
	}

	/**
	 * Reads what other plugins and RuneLite keep that the map shows: other plugins' world map markers, the farming
	 * patches Time Tracking saved (every {@link #FARMING_MILLIS}), the Slayer task. Client thread.
	 */
	private void readExtras(long now)
	{
		List<MapPins.Pin> others = pluginPins(false);
		if (config.yourPlaces())
		{
			others.addAll(yourPlaces());
		}
		MapSettings current = settings;
		if (!current.isShowHidden() && !current.getHidden().isEmpty())
		{
			// one hidden with a right-click is gone until "Show hidden icons" brings it back to be unhidden
			others.removeIf(pin -> current.getHidden().contains(pin.getKey()));
		}
		pins.setOthers(others);
		String account = account();
		pins.setFilter(config.shareMarkers(), account);
		if (sideList.owner() == MARKERS_LIST && sideList.isOpen() && !java.util.Objects.equals(account, markersFor))
		{
			if (account == null && !config.shareMarkers())
			{
				// logged out with the window open and markers kept apart: no account's markers are "yours" now
				sideList.close();
			}
			else
			{
				// another account logged in with the window open: its markers, not the last one's
				showMarkers();
			}
		}
		MapPainter drawing = painter;
		if (drawing != null && now - farmingRead >= FARMING_MILLIS)
		{
			farmingRead = now;
			drawing.setFarming(config.farmingStatus() ? readFarming(now / 1000) : null);
		}
		showSlayerTask();
		// other plugins' markers, the farming dots, the Slayer marks: read again, so a paint is due
		touched();
	}

	/**
	 * Another plugin's world map marker as a pin; null for RuneLite's World Map plugin's (Advanced Map has those icons
	 * itself) and for a marker with no picture.
	 */
	static MapPins.Pin pinOf(WorldMapPoint point)
	{
		if (point.getImage() == null || point.getWorldPoint() == null
			|| point.getClass().getName().startsWith(CORE_WORLD_MAP))
		{
			return null;
		}
		String name = point.getName() != null ? point.getName() : point.getTooltip() != null ? point.getTooltip() : "";
		// a jump on click with no target set (the Clue Scroll plugin's, Quest Helper's) goes to the marker's own tile,
		// as on RuneLite's world map
		WorldPoint jump = point.getTarget() != null ? point.getTarget() : point.getWorldPoint();
		return new MapPins.Pin(point.getWorldPoint(), point.getImage(), null, name, point.getTooltip(),
			point.isJumpOnClick() ? jump : null, point.isSnapToEdge(), point.getImagePoint());
	}

	/** Each farming site's patches as Time Tracking saved them for this account. */
	private Map<Farming.Site, List<Farming.Reading>> readFarming(long now)
	{
		Map<Farming.Site, List<Farming.Reading>> out = new java.util.HashMap<>();
		java.util.function.Function<String, String> saved = key ->
			configManager.getRSProfileConfiguration(Farming.GROUP, key);
		// a Leagues world, as Time Tracking tells one: crops grow five times as fast there
		java.util.Set<WorldType> world = client.getWorldType();
		boolean leagues = world.contains(WorldType.SEASONAL) && !world.contains(WorldType.DEADMAN);
		for (Farming.Site site : Farming.sites())
		{
			out.put(site, Farming.readings(site, saved, now, leagues));
		}
		return out;
	}

	/**
	 * Names the Slayer task RuneLite's Slayer plugin has saved at the top of the Filters list, and marks its spawns
	 * while "Your Slayer task" is ticked there.
	 */
	private void showSlayerTask()
	{
		MapMessages layers = messages;
		if (layers == null)
		{
			return;
		}
		String task = configManager.getRSProfileConfiguration(SlayerTask.GROUP, SlayerTask.TASK_NAME);
		String amount = task == null ? null : configManager.getRSProfileConfiguration(SlayerTask.GROUP,
			SlayerTask.AMOUNT);
		boolean assigned = task != null && !task.isEmpty() && amount != null && !"0".equals(amount);
		filters.setSlayerTask(assigned ? task + " (" + amount + " left)" : null);
		boolean active = assigned && config.slayerShown();
		// the place names narrow a Konar task to its area: drawn again once they have loaded
		String key = active ? task + ":" + amount + ":" + !labelsNow().isEmpty() : null;
		if (java.util.Objects.equals(key, slayerShown))
		{
			return;
		}
		slayerShown = key;
		if (!active)
		{
			layers.remove(SlayerTask.LAYER);
			return;
		}
		List<WorldPoint> spawns = SlayerTask.spawns(task);
		if (spawns.isEmpty())
		{
			layers.remove(SlayerTask.LAYER);
			return;
		}
		String location = configManager.getRSProfileConfiguration(SlayerTask.GROUP, SlayerTask.LOCATION);
		List<SearchSpots.Area> areas = SearchSpots.areas(spawns, player != null ? player : LUMBRIDGE, labelsNow());
		if (location != null && !location.isEmpty())
		{
			// a Konar task names its place: only areas named for it, when any are
			List<SearchSpots.Area> there = new ArrayList<>(areas);
			there.removeIf(area -> !area.getName().toLowerCase(java.util.Locale.ROOT)
				.contains(location.toLowerCase(java.util.Locale.ROOT)));
			if (!there.isEmpty())
			{
				areas = there;
			}
		}
		layers.put(SlayerTask.layer(areas, spawns, task + " (" + amount + " left)"));
	}

	/** The world map orb, in each of the game's minimap layouts. */
	private static final Set<Integer> ORB = new HashSet<>(Arrays.asList(
		InterfaceID.Orbs.ORB_WORLDMAP, InterfaceID.Orbs.WORLDMAP,
		InterfaceID.OrbsNomap.ORB_WORLDMAP, InterfaceID.OrbsNomap.WORLDMAP,
		InterfaceID.OrbsOsm.ORB_WORLDMAP, InterfaceID.OrbsOsm.WORLDMAP,
		InterfaceID.OrbsOsmNomap.ORB_WORLDMAP, InterfaceID.OrbsOsmNomap.WORLDMAP));
	private static final String ORB_OPTION = "Open";
	private static final String ORB_TARGET = ColorUtil.wrapWithColorTag("Advanced Map", JagexColors.MENU_TARGET);

	/**
	 * Adds "Open Advanced Map" to the world map orb's menu, once the game has sorted it: second, right under the
	 * game's left-click option (the menu's top entry is always the left click), or at the top when it is to be the
	 * left click. The game's own entries stay as they are. It only opens
	 * this plugin's map; nothing is sent to the game. After the other plugins: one that also puts its own entry on top
	 * of the orb's menu would otherwise take the left click from it while this one's setting asks for it; theirs stays
	 * in the menu, right under it.
	 */
	@Subscribe(priority = -1)
	public void onPostMenuSort(PostMenuSort event)
	{
		boolean left = orbLeftClick;
		if (reader == null || !left && !orbMenu || client.isMenuOpen())
		{
			return;
		}
		Menu menu = client.getMenu();
		MenuEntry[] entries = menu.getMenuEntries();
		boolean orb = false;
		for (int i = 0; i < entries.length; i++)
		{
			if (ORB_TARGET.equals(entries[i].getTarget()))
			{
				if (left && i != entries.length - 1)
				{
					menu.setMenuEntries(toTop(entries, i));
				}
				return;
			}
			orb |= ORB.contains(entries[i].getParam1());
		}
		if (!orb)
		{
			return;
		}
		menu.createMenuEntry(left ? -1 : -2)
			.setOption(ORB_OPTION)
			.setTarget(ORB_TARGET)
			.setType(MenuAction.RUNELITE)
			.onClick(entry -> openMap(null, null));
	}

	/**
	 * A right click on the world map orb while another plugin points somewhere ({@link #targets}): "Open Advanced
	 * Map: Clue Scroll" and the like, right over "Cancel". Added as the menu opens, not while the mouse rests
	 * there: a menu of two or more shows the game's "more options" text. Not on the minimap, where it was meant
	 * to be as well: the game opens no menu there, with RuneLite's minimap zoom on (its right click resets the
	 * zoom) or off, so the entries never showed (owner, in game, 2026-11-28).
	 */
	@Subscribe
	public void onMenuOpened(MenuOpened event)
	{
		boolean orb = false;
		// the clue's own menu too, wherever the clue is: it lists the clue's spot only (owner, 2026-11-28)
		boolean clue = false;
		for (MenuEntry entry : event.getMenuEntries())
		{
			orb |= ORB.contains(entry.getParam1());
			clue |= entry.getTarget().contains("Clue scroll");
		}
		if (reader == null || !orb && !clue)
		{
			return;
		}
		// one line a name: a clue with several spots lists its nearest
		Set<String> names = new HashSet<>();
		for (MapPins.Pin spot : targets())
		{
			if (!spot.getName().isEmpty() && (orb || spot.getName().startsWith("Clue")) && names.add(spot.getName()))
			{
				client.getMenu().createMenuEntry(1)
					.setOption("Open Advanced Map:")
					.setTarget(ColorUtil.wrapWithColorTag(spot.getName(), JagexColors.MENU_TARGET))
					.setType(MenuAction.RUNELITE)
					.onClick(entry -> show(spot));
			}
		}
	}

	/**
	 * The game's state as its last change gave it, for the threads that are not the client's: a press on the Swing
	 * thread, the cache's readers on the render threads (PR audit, 2026-11-28). Unknown until the client thread
	 * has said after a start.
	 */
	private volatile GameState gameState = GameState.UNKNOWN;

	/** The clue's window that is open, by its interface: 0 with none. Set on the client thread, read by a press. */
	volatile int clueWindow;
	/** Where the open clue's spot is, once the Clue Scroll plugin has said; asked each tick the window is open. */
	private MapPins.Pin clueSpot;
	/**
	 * True once a tick has passed with the clue's window open: the Clue Scroll plugin reads a clue on the tick its
	 * window opens, before this plugin's turn or after it, so the spot asked for on that tick could still be the
	 * last clue's.
	 */
	private boolean clueRead;
	/** The world map orb's globe, the game's own picture. */
	private BufferedImage clueIcon;
	/** No globe: never changed. */
	private static final Rectangle NO_CLUE = new Rectangle();
	/**
	 * Where the globe is drawn on the clue's window, {@link #NO_CLUE} while it is not: a new rectangle each frame,
	 * never one changed in place, since a press reads it on the Swing thread.
	 */
	private volatile Rectangle clueButton = NO_CLUE;
	/** Over the globe while the mouse is on it, and what it says then (owner, 2026-11-28). */
	private static final java.awt.Color CLUE_LIT = new java.awt.Color(255, 255, 255, 80);
	private static final net.runelite.client.ui.overlay.tooltip.Tooltip CLUE_TIP =
		new net.runelite.client.ui.overlay.tooltip.Tooltip("Open in Advanced Map");
	@Inject
	private net.runelite.client.ui.overlay.tooltip.TooltipManager tooltipManager;

	/**
	 * True for a clue's own window, by its interface's number: the scroll of text (InterfaceID.TRAIL_CLUETEXT, 203)
	 * or one of the 32 maps: TRAIL_CLUE_EASY_MAP006 to TRAIL_MAP17 (337 to 362, but for 345), TRAIL_MAP20 to
	 * TRAIL_MAP22 (314 to 318, but for 315), TRAIL_MAP19, 18 and 24 (86, 87, 102). In numbers for the Plugin Hub's
	 * token count (33 names are some 300 tokens); the test names every one, so a renumbering fails it.
	 */
	static boolean isClue(int group)
	{
		return group == 203 || group >= 337 && group <= 362 && group != 345
			|| group >= 314 && group <= 318 && group != 315 || group == 86 || group == 87 || group == 102;
	}

	@Subscribe
	public void onWidgetLoaded(net.runelite.api.events.WidgetLoaded event)
	{
		if (isClue(event.getGroupId()))
		{
			forgetClue();
			clueWindow = event.getGroupId();
		}
	}

	@Subscribe
	public void onWidgetClosed(net.runelite.api.events.WidgetClosed event)
	{
		if (event.getGroupId() == clueWindow)
		{
			forgetClue();
		}
	}

	/**
	 * No clue's window is open any more: it closed, another opened in its place, or it went with a logout, a hop or
	 * the plugin stopping, none of which says a window closed. Without this the globe's place took a click on the
	 * login screen, where nothing is drawn to move it (stress scan, 2026-11-28).
	 */
	private void forgetClue()
	{
		clueWindow = 0;
		clueSpot = null;
		clueRead = false;
		clueButton = NO_CLUE;
	}

	/**
	 * The globe in the bottom right corner of an open clue whose spot is known: a click opens the map there
	 * (owner, 2026-11-28: "add a map icon when you open a clue", then "at like the bottom right corner"). Drawn
	 * by the map's overlay while the map is closed, since a text clue's window has no layer a game icon could be
	 * added to. Every clue's window is laid out on the same 512 by 334 with its close button at 401, 17 and the
	 * parchment's face down to about 396, 296 (read from the game's interfaces, all 33); the window's corner is
	 * where its first part is drawn less that part's own place in it. Client thread.
	 */
	void drawClueIcon(java.awt.Graphics2D g)
	{
		clueButton = NO_CLUE;
		// not over the game's own open menu: an entry lying on the globe is the game's to take
		net.runelite.api.widgets.Widget window = clueWindow == 0 || client.isMenuOpen() ? null
			: client.getWidget(clueWindow, 0);
		if (window == null || clueSpot == null)
		{
			return;
		}
		if (clueIcon == null)
		{
			net.runelite.api.SpritePixels[] globe = client.getSprites(client.getIndexSprites(),
				net.runelite.api.gameval.SpriteID.WorldmapIcon.PLANET, 0);
			if (globe == null)
			{
				return;
			}
			clueIcon = globe[0].toBufferedImage();
		}
		Rectangle at = window.getBounds();
		Rectangle button = new Rectangle(at.x - window.getRelativeX() + 396 - clueIcon.getWidth(),
			at.y - window.getRelativeY() + 296 - clueIcon.getHeight(), clueIcon.getWidth(), clueIcon.getHeight());
		clueButton = button;
		g.drawImage(clueIcon, button.x, button.y, null);
		net.runelite.api.Point mouse = client.getMouseCanvasPosition();
		if (button.contains(mouse.getX(), mouse.getY()))
		{
			g.setColor(CLUE_LIT);
			g.fillOval(button.x, button.y, button.width, button.height);
			tooltipManager.add(CLUE_TIP);
		}
	}

	/** A left press on the clue's globe: true when it was on it, and the map opens on the clue's spot. */
	boolean pressClueIcon(java.awt.Point at)
	{
		if (clueWindow == 0 || !clueButton.contains(at) || gameState != GameState.LOGGED_IN)
		{
			return false;
		}
		clientThread.invokeLater(() ->
		{
			if (clueSpot != null)
			{
				show(clueSpot);
			}
		});
		return true;
	}

	/**
	 * Where other plugins point the player now (a clue scroll's spot, Quest Helper's next step): their world map
	 * markers a click jumps to, read afresh (the map may be closed), the nearest first. None with "other plugins'
	 * markers" off. Client thread.
	 */
	private List<MapPins.Pin> targets()
	{
		List<MapPins.Pin> out = pluginPins(true);
		WorldPoint here = lastSeen;
		if (here != null)
		{
			out.sort(java.util.Comparator.comparingInt(pin -> apart(spot(pin), here)));
		}
		return out;
	}

	/**
	 * How far apart two tiles are for "the nearest": a dungeon is 6400 tiles north of the ground over it in the
	 * game's coordinates, and counts as under it, not as that far away.
	 */
	static int apart(WorldPoint a, WorldPoint b)
	{
		return Math.max(Math.abs(a.getX() - b.getX()),
			Math.abs(a.getY() % MapArea.UNDERGROUND_SHIFT - b.getY() % MapArea.UNDERGROUND_SHIFT));
	}

	/**
	 * True for a marker a plugin sends the player to: one a click jumps to. A party member's jumps too (RuneLite's
	 * Party plugin) and is no such place.
	 */
	static boolean isSpot(boolean jumps, String markerClass)
	{
		return jumps && !markerClass.startsWith("net.runelite.client.plugins.party.");
	}

	/**
	 * When the clue and quest key was last seen down (its press, a repeat in the map's window, the game losing the
	 * keyboard with it down), 0 once let go. Swing thread.
	 */
	private long targetDown;
	/** Longer than any system waits between a held key's repeats; a release that went to another program is past. */
	private static final long HELD_MILLIS = 3000;

	/** Whether a key last seen down at {@code downAt} (0: let go) still counts as down at {@code now}. */
	static boolean stillDown(long downAt, long now)
	{
		return now - downAt < HELD_MILLIS;
	}

	/**
	 * A key of the map's own window, which RuneLite's key listeners do not hear, for the clue and quest key; null
	 * when the window loses the keyboard (a key held then is not owed a release). A press while the key is still
	 * down from the game (it opened this window, and repeats here) is not a new one. Nothing once the plugin stopped.
	 */
	void windowKey(KeyEvent e)
	{
		HotkeyListener key = targetKey;
		if (key == null)
		{
			return;
		}
		long now = System.currentTimeMillis();
		if (e == null)
		{
			targetDown = 0;
			key.focusLost();
		}
		else if (e.getID() != KeyEvent.KEY_PRESSED)
		{
			if (config.targetKey().matches(e))
			{
				targetDown = 0;
			}
			key.keyReleased(e);
		}
		else if (stillDown(targetDown, now))
		{
			targetDown = now;
		}
		else
		{
			key.keyPressed(e);
		}
	}

	/** The spot the menu or the key showed last: it tells two spots on one tile apart. Client thread. */
	private MapPins.Pin shown;

	/**
	 * Shows a spot from the menu or the key: the map opened on it, or an open one moved to it with a step back to
	 * where it was (as a click on the icon leaves one).
	 */
	private void show(MapPins.Pin spot)
	{
		shown = spot;
		if (!isOpen())
		{
			openMap(spot(spot), null);
			return;
		}
		goTo(spot(spot));
		touched();
		if (windowOpen)
		{
			// a minimized window comes back
			SwingUtilities.invokeLater(this::showWindow);
		}
	}

	private static WorldPoint spot(MapPins.Pin pin)
	{
		return Prifddinas.toSurface(pin.getJump());
	}

	/**
	 * Which spot the key shows: the first (the nearest), or with the map open on a spot the one after it. The spot
	 * the map is on is told by where it looks, so a click on an icon, the locate button or a drag count; of several
	 * on that tile it is the one named as the spot shown {@code last}, so each is a step of the round.
	 */
	static int nextTarget(List<MapPins.Pin> spots, boolean open, MapPins.Pin last, JumpHistory.Place looking)
	{
		int on = -1;
		for (int i = 0; open && i < spots.size(); i++)
		{
			MapPins.Pin spot = spots.get(i);
			WorldPoint at = spot(spot);
			if (at.getX() == (int) looking.centerX && at.getY() == (int) looking.centerY
				&& at.getPlane() == looking.plane
				&& (on < 0 || last != null && spot.getName().equals(last.getName())))
			{
				on = i;
			}
		}
		return on < 0 ? 0 : (on + 1) % spots.size();
	}

	/** A menu with one entry moved to the top (the last one, which a left click takes); the others keep their order. */
	static <T> T[] toTop(T[] entries, int index)
	{
		T[] moved = Arrays.copyOf(entries, entries.length);
		System.arraycopy(entries, index + 1, moved, index, entries.length - index - 1);
		moved[entries.length - 1] = entries[index];
		return moved;
	}

	/**
	 * A plugin was turned on or off: "Route here" follows whether the chosen routing plugin is running, and the map
	 * goes back to the front of the mouse's line ahead of one that put itself there (Stretched Mode does).
	 */
	@Subscribe
	public void onPluginChanged(PluginChanged event)
	{
		if (reader != null)
		{
			settings = readSettings();
		}
		if (started && event.isLoaded() && input != null)
		{
			hearMouseFirst();
		}
	}

	/**
	 * The map first in the mouse's line: RuneLite stops at the first listener that keeps a click, and a plugin ahead of
	 * the map took clicks on it where its own clickable area lay under the map (issue #3: the floor-down button over the
	 * game's tabs). Clicks outside the box go on untouched. Ahead of Stretched Mode too, so the map turns the window's
	 * position into the game's itself ({@link MapInput#unstretched}) and passes the event on as it came.
	 */
	private void hearMouseFirst()
	{
		mouseManager.unregisterMouseListener(input);
		mouseManager.unregisterMouseWheelListener(input);
		mouseManager.registerMouseListener(0, input);
		mouseManager.registerMouseWheelListener(0, input);
	}

	private MapSettings readSettings()
	{
		MapViewport.apply(config);
		return MapSettings.of(config, routingRunning(config.routing()), readHiddenIcons());
	}

	/**
	 * Whether a routing plugin is installed and running, found by name in RuneLite's own plugin list (read only;
	 * nothing of the other plugin is touched). Without it "Route here" would send a message nobody answers.
	 */
	private boolean routingRunning(RoutingPlugin routing)
	{
		if (routing == null || routing.getPluginName() == null)
		{
			return false;
		}
		for (Plugin plugin : pluginManager.getPlugins())
		{
			if (plugin != null && routing.getPluginName().equals(plugin.getName()))
			{
				return pluginManager.isPluginActive(plugin);
			}
		}
		return false;
	}

	/**
	 * Leaving the game (logout, a disconnect, a world hop) closes the map over the game view: RuneLite stops drawing
	 * overlays there, and an invisible map would still take every click on the login screen. The window stays.
	 */
	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		GameState state = event.getGameState();
		gameState = state;
		if (state == GameState.LOGIN_SCREEN || state == GameState.HOPPING)
		{
			forgetClue();
		}
		if (mapOpen && (state == GameState.LOGIN_SCREEN || state == GameState.HOPPING
			|| state == GameState.CONNECTION_LOST))
		{
			closeMap();
			// nothing is drawn until the next login, so the overlay cannot let its picture go itself
			MapOverlay drawn = overlay;
			if (drawn != null)
			{
				drawn.forget();
			}
		}
		if ((mapOpen || windowOpen) && state == GameState.LOGGED_IN)
		{
			// a load just ended, or a login or hop: the account's levels and quests are read on the next tick, when the
			// game has them (after a login they arrive a tick after this event), not at the refresh up to 3 s later
			progressDue = true;
		}
		if (windowOpen && state == GameState.LOGIN_SCREEN)
		{
			// the window stays open, and no game tick comes on the login screen to read the account again: read now, so
			// it stops showing the last account's quests, levels and locks (client thread). A hop keeps the account, so
			// it keeps them through the hop as through a scene load, read again on the tick after it
			readProgress();
		}
		MapInput keys = input;
		if (keys != null && state == GameState.LOGIN_SCREEN)
		{
			// the login screen gets no key events through this listener, the releases of keys held into it included;
			// the keys' owner is the Swing thread's
			SwingUtilities.invokeLater(keys::forgetKeys);
		}
	}

	/**
	 * Another account's profile is in place: its farming patches and Slayer task read on the next frame, not up to
	 * 10 s later with the last account's. Keyed on the profile, not on LOGGED_IN, which also follows every scene load.
	 */
	@Subscribe
	public void onRuneScapeProfileChanged(RuneScapeProfileChanged event)
	{
		yourPlaces = Collections.emptyList();
		extrasRead = 0;
		farmingRead = 0;
		slayerShown = slayerShown == null ? null : "";
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		WorldPoint here = currentPlayerLocation();
		if (here != null)
		{
			lastSeen = Prifddinas.toSurface(here);
		}
		if (clueWindow != 0)
		{
			clueSpot = !clueRead ? null
				: targets().stream().filter(pin -> pin.getName().startsWith("Clue")).findFirst().orElse(null);
			clueRead = true;
		}
		boolean due = progressDue;
		progressDue = false;
		if ((mapOpen || windowOpen) && (++ticks % PROGRESS_TICKS == 0 || due))
		{
			readProgress();
		}
		MapMessages layers = messages;
		if ((mapOpen || windowOpen) && ticks % ROUTE_TICKS == 0 && layers != null)
		{
			askForRoute(layers);
		}
		noteMapBuilt();
	}

	/** Remembers, once, that the whole map has been built: the Welcome page then no longer opens by itself. */
	private void noteMapBuilt()
	{
		MapPreparer currentPreparer = preparer;
		RegionImages current = images;
		if (mapBuilt || currentPreparer == null || current == null || current.store() == null
			|| currentPreparer.remaining() != 0 || currentPreparer.isHalted() || current.store().count() == 0)
		{
			// never "built" on an empty store, or while the game's data cannot be read
			return;
		}
		mapBuilt = true;
		state.set(StateFile.MAP_BUILT, true);
	}

	/**
	 * As the map opens: What's new once after an update, or the Welcome page the first time, and once a run while the
	 * map is still first being built (see {@link MapMenu#popUp(boolean, boolean, boolean, boolean, int)}).
	 */
	private void popUp()
	{
		StateFile remembered = state;
		boolean whatsNew = WhatsNew.VERSION.equals(remembered.get(StateFile.WHATS_NEW_FOR));
		MapMenu.Page page = MapMenu.popUp(whatsNew, remembered.is(StateFile.WELCOMED), welcomedThisRun, mapBuilt,
			leftToPrepare());
		if (page == null)
		{
			return;
		}
		if (whatsNew)
		{
			remembered.unset(StateFile.WHATS_NEW_FOR);
		}
		if (page == MapMenu.Page.WELCOME)
		{
			welcomedThisRun = true;
			if (!remembered.is(StateFile.WELCOMED))
			{
				remembered.set(StateFile.WELCOMED, true);
			}
		}
		filters.setOpen(false);
		search.setFocused(false);
		menu.popUp(page);
	}

	/** A login, a hop or the end of a scene load asks for the levels and quests on the next game tick. */
	private volatile boolean progressDue;

	/** Reads the player's levels and quests again, keeping the last copy if the game cannot answer now. */
	private void readProgress()
	{
		GameState state = client.getGameState();
		if (state == GameState.LOADING || state == GameState.HOPPING)
		{
			// the game reads as logged out while a scene loads or a hop is under way: the last levels and quests are kept,
			// read again on the tick after (progressDue), not shown as an empty account meanwhile
			return;
		}
		try
		{
			MapIcons current = icons;
			// the unlocks' variables, and the diaries the lists' needs are told by
			Set<Integer> vars = new HashSet<>(current == null ? Collections.emptySet() : current.watchedVars());
			vars.addAll(Shortcuts.needVars());
			vars.addAll(DungeonLinks.needVars());
			progress = Progress.read(client, vars);
			touched();
		}
		catch (RuntimeException e)
		{
			log.debug("could not read quests and levels", e);
		}
	}

	@Subscribe
	public void onPluginMessage(PluginMessage event)
	{
		MapMessages layers = messages;
		ShortestPathRoute route = shortestPathRoute;
		if (layers == null || route == null)
		{
			return;
		}
		if (MapMessages.NAMESPACE.equals(event.getNamespace()))
		{
			layers.handle(event.getName(), event.getData());
		}
		else if (ShortestPathRoute.NAMESPACE.equals(event.getNamespace()))
		{
			if (!client.isClientThread())
			{
				// another plugin may post to Shortest Path from the Swing thread (Quest Helper does as a step shuts down),
				// and the player's place is read from the client: done there instead (seen 2026-11-03, Black Box)
				clientThread.invokeLater(() -> onPluginMessage(event));
				return;
			}
			Map<String, Object> data = event.getData();
			// Shortest Path's route from one of the Nearby teleports list's landings, while that list is the one open
			if ("result".equals(event.getName()) && data != null && sideList.owner() == near
				&& MapIcons.routed(near, data))
			{
				listNear();
				return;
			}
			Map<String, Object> query = route.onMessage(event.getName(), data, currentPlayerLocation(), layers);
			if (query != null)
			{
				clientThread.invokeLater(() -> eventBus.post(new PluginMessage(ShortestPathRoute.NAMESPACE, "query",
					query)));
			}
		}
	}

	/**
	 * Asks Shortest Path what route it is showing, so the map can draw it, while the map is open and Shortest Path
	 * is the routing plugin that is on. Client thread.
	 */
	private void askForRoute(MapMessages layers)
	{
		ShortestPathRoute route = shortestPathRoute;
		if (settings.getRouting() != RoutingPlugin.SHORTEST_PATH)
		{
			if (route != null)
			{
				route.clear(layers);
			}
			return;
		}
		eventBus.post(new PluginMessage(ShortestPathRoute.NAMESPACE, "getTarget", ShortestPathRoute.getTarget()));
	}

	/** Another RuneLite profile: its own markers and hidden icons, so the lists made for the last one go. */
	@Subscribe
	public void onProfileChanged(net.runelite.client.events.ProfileChanged event)
	{
		closeMenuLists();
		// and its own box: the last profile's stayed, and the next drag saved it into this one (the stress test,
		// 2026-11-15). The settings that changed have been said one by one before this
		readBox();
	}

	/** The box over the game as the settings have it: its place, size and whether it fills the view. */
	private void readBox()
	{
		gameBox = new GameBox(config.gameBounds(), config.gameMaximized());
		painter.setGameMaximized(gameBox.isMaximized());
	}

	/** The hotkey that opens and closes the map, as it is set now. */
	net.runelite.client.config.Keybind toggleKey()
	{
		return config.toggleKey();
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (!AdvancedMapConfig.GROUP.equals(event.getGroup())
			|| AdvancedMapConfig.GAME_BOUNDS.equals(event.getKey())
			|| AdvancedMapConfig.GAME_MAXIMIZED.equals(event.getKey())
			|| AdvancedMapConfig.WINDOW_BOUNDS.equals(event.getKey()))
		{
			// the box's or the window's own place and size, saved as it is moved: nothing else to read again
			return;
		}
		settings = readSettings();
		orbLeftClick = config.orbLeftClick();
		orbMenu = config.orbMenu();
		search.setSkipped(MapSearch.Scope.parse(config.searchSkipped()));
		if (sideList.owner() == HIDDEN_LIST && sideList.isOpen() && event.getKey() != null
			&& event.getKey().startsWith(AdvancedMapConfig.HIDDEN_PREFIX))
		{
			// an icon hidden or shown again, here or by another client: only that changes the list
			showHiddenIcons();
		}
		if (sideList.owner() == MARKERS_LIST && sideList.isOpen() && AdvancedMapConfig.SHARE_MARKERS.equals(event.getKey()))
		{
			// shared between accounts or kept apart: which markers are "yours" changed, so the filter first, then the list
			pins.setFilter(config.shareMarkers(), account());
			showMarkers();
		}
		MapPainter drawing = painter;
		if (drawing != null)
		{
			drawing.setMultiCombat(config.multiCombat());
			drawing.setInfoOnHover(config.infoOnHover());
			drawing.setHighestFirst(config.monsterOrder() == MonsterOrder.HIGHEST_FIRST);
			drawing.setPlayerArrow(config.playerArrow());
			farmingRead = 0;
			slayerShown = slayerShown == null ? null : "";
		}
	}

	/** True while the map is open over the game view (not in its own window). */
	boolean isMapOpen()
	{
		return mapOpen;
	}

	/**
	 * True while the map over the game takes the mouse and keys: open there, and the game logged in. RuneLite draws no
	 * overlay on the login screen or while loading, so an open map must not take the clicks of what the player sees
	 * instead (the login screen's fields, until it is drawn again after logging in).
	 */
	boolean mapTakesInput()
	{
		// logged in, not merely in the game: during a scene load the box stays open but is not drawn, and must not take
		// clicks the player cannot see land (the PR audit, 2026-11-07)
		return mapOpen && client.getGameState() == GameState.LOGGED_IN;
	}

	/**
	 * Logged in, or loading a scene (a region's edge, a teleport, often while sailing): the box over the game stays the
	 * map's. So it is through a world hop, a lost connection and a login under way: the hotkey pressed in one opened
	 * the map in its own window, where every later opening then went (the stress test, 2026-11-15). Only the
	 * login screen and the like count as out of the game.
	 */
	static boolean inGame(GameState state)
	{
		return state == GameState.LOGGED_IN || state == GameState.LOADING || state == GameState.HOPPING
			|| state == GameState.CONNECTION_LOST || state == GameState.LOGGING_IN;
	}

	/** True while the game's own right-click menu is open. */
	boolean gameMenuOpen()
	{
		return client.isMenuOpen();
	}

	GameBox gameBox()
	{
		return gameBox;
	}

	/** Saves where the map's box over the game was moved or sized to ("x,y,width,height"). */
	void saveGameBox(String bounds)
	{
		configManager.setConfiguration(AdvancedMapConfig.GROUP, AdvancedMapConfig.GAME_BOUNDS, bounds);
	}

	/** The maximize button: the box fills the game view, or goes back to its own place and size. */
	private void toggleMaximized()
	{
		GameBox box = gameBox;
		box.setMaximized(!box.isMaximized());
		painter.setGameMaximized(box.isMaximized());
		selection = null;
		configManager.setConfiguration(AdvancedMapConfig.GROUP, AdvancedMapConfig.GAME_MAXIMIZED, box.isMaximized());
	}

	/**
	 * A press on the map over the game: the keyboard comes with it. The map keeps the press from the game, and Java
	 * gives a component the keyboard on a click only when the press is not kept. So after a click in RuneLite's side
	 * panel (its settings, this plugin's own tab) the keys stayed there, and nothing could be typed into a marker's
	 * name or the search until a click on the game beside the map. Swing thread.
	 */
	void takeKeys()
	{
		java.awt.Canvas canvas = client.getCanvas();
		if (canvas != null && !canvas.isFocusOwner())
		{
			// RuneLite's own way to give the game the keyboard, the one a Hub reviewer accepted (plugin-hub#17431)
			clientUI.requestFocus();
		}
	}

	/** A press in the game outside the map's box: the search bar and the Filters list stop taking the keys. */
	void clickedOutside()
	{
		giveKeysBack();
	}

	/**
	 * The keys go back to the game: the search bar, the Filters list and the marker box are closed or let go of, and
	 * an info box or menu closes. Called for a click in the game beside the map and whenever the map closes, so a list
	 * left open never takes the keys from the first frame of the next open.
	 */
	void giveKeysBack()
	{
		menu.setOpen(false);
		search.setFocused(false);
		filters.setOpen(false);
		editor.close();
		selection = null;
	}

	MapSearch search()
	{
		return search;
	}

	SideList sideList()
	{
		return sideList;
	}

	MapPins pins()
	{
		return pins;
	}

	MarkerEditor editor()
	{
		return editor;
	}

	MapFilters filters()
	{
		return filters;
	}

	/** A mouse button is held on the map (dragging it), or let go: no info box shows on hover meanwhile. */
	void setDragging(boolean on)
	{
		MapPainter drawing = painter;
		if (drawing != null)
		{
			drawing.setDragging(on);
		}
	}

	/** Counts the mouse and key events on the map over the game, for {@link MapOverlay} to draw again at once. */
	/** Counts the pictures and layers that arrived, for the painters to know a paint is due ({@link RedrawClock}). */
	int changes()
	{
		RegionImages current = images;
		MapMessages layers = messages;
		return (current == null ? 0 : current.changes()) + (layers == null ? 0 : layers.changes());
	}

	void touched()
	{
		touches.incrementAndGet();
	}

	/** How many mouse and key events there have been: a change means the map over the game is drawn again. */
	int touches()
	{
		return touches.get();
	}

	/**
	 * How much Stretched Mode enlarges the game view (1 when it is off), so the pop-out window can draw at the same
	 * size as the map over the game. Client thread.
	 */
	private double stretchedScale()
	{
		if (!client.isStretchedEnabled())
		{
			return 1;
		}
		java.awt.Dimension real = client.getRealDimensions();
		java.awt.Dimension stretched = client.getStretchedDimensions();
		if (real == null || stretched == null || real.width <= 0)
		{
			return 1;
		}
		return Math.max(1, Math.min(MAX_WINDOW_SCALE, stretched.width / (double) real.width));
	}

	/** The scale the pop-out window draws at, from Stretched Mode. */
	double windowScale()
	{
		return windowScale;
	}

	/** Where the player stands, or null when logged out. */
	WorldPoint playerLocation()
	{
		return player;
	}

	/** Opens the saved map in the plugin's data folder. Render thread. */
	private void openStore()
	{
		RegionImages current = images;
		if (current == null || current.store() != null)
		{
			return;
		}
		try
		{
			current.setStore(MapStore.open(getPluginDirectory()));
		}
		catch (IOException | RuntimeException e)
		{
			log.warn("Advanced Map could not open its saved map; it will be drawn each time", e);
			storeFailed = true;
		}
	}

	/**
	 * Opens the markers' folder, moves an earlier test version's markers (one setting) into it, and reads them. Off the
	 * client thread.
	 */
	private void openMarkers()
	{
		try
		{
			MarkerStore store = MarkerStore.open(getPluginDirectory());
			String old = config.markers();
			if (old != null && !old.isEmpty())
			{
				boolean allSaved = true;
				for (MapPins.Marker marker : MapPins.parseOld(old))
				{
					allSaved &= store.save(marker);
				}
				// the old list stays until every marker has its own file, so none is lost when a save fails
				if (allSaved)
				{
					configManager.unsetConfiguration(AdvancedMapConfig.GROUP, AdvancedMapConfig.MARKERS);
				}
			}
			markerStore = store;
			pins.setMarkers(store.read());
		}
		catch (IOException | RuntimeException e)
		{
			log.warn("Advanced Map could not open its markers", e);
		}
	}

	/** Reads the markers again, with those another client (another account) added or changed. Off the client thread. */
	private void reloadMarkers()
	{
		MarkerStore store = markerStore;
		if (store != null)
		{
			pins.setMarkers(store.read());
		}
	}

	/** Moves an earlier version's hidden icons (one setting holding them all) to a setting each. */
	private void moveHiddenIcons()
	{
		Set<String> old = MapSettings.parseHidden(config.hiddenIcons());
		if (old.isEmpty())
		{
			return;
		}
		for (String key : old)
		{
			configManager.setConfiguration(AdvancedMapConfig.GROUP, AdvancedMapConfig.HIDDEN_PREFIX + key, true);
		}
		configManager.unsetConfiguration(AdvancedMapConfig.GROUP, AdvancedMapConfig.HIDDEN_ICONS);
	}

	/**
	 * The hidden icons' keys, each its own setting: two clients open at once (two accounts) hiding icons never undo each
	 * other's.
	 */
	private Set<String> readHiddenIcons()
	{
		Set<String> out = new java.util.LinkedHashSet<>();
		String prefix = AdvancedMapConfig.HIDDEN_PREFIX;
		for (String key : configManager.getConfigurationKeys(AdvancedMapConfig.GROUP + "." + prefix))
		{
			// the whole key, "advancedmap.hidden.<icon>"; an icon's key has no dot
			int at = key.lastIndexOf(prefix);
			if (at >= 0)
			{
				out.add(key.substring(at + prefix.length()));
			}
		}
		return out;
	}

	/** The account logged in (RuneLite's profile key for it), or null. */
	private String account()
	{
		return configManager.getRSProfileKey();
	}

	/** Deletes the saved map, so every region is drawn again. */
	void clearSavedMap()
	{
		RegionImages current = images;
		MapPreparer currentPreparer = preparer;
		MapStore store = current == null ? null : current.store();
		if (store == null)
		{
			return;
		}
		// the store seen here, not the one there when the task runs: the plugin may be restarted meanwhile
		executor.execute(() ->
		{
			// said in the log: a whole map gone is otherwise a mystery when its owner did not see it go
			log.debug("deleting the saved map ({} regions and floors) on \"Build the map again\"", store.count());
			deleted = true;
			store.clear();
			currentPreparer.restart();
		});
	}

	/** How many regions' floors the background preparing still has to draw: 0 when done, or unable to save. */
	private int leftToPrepare()
	{
		RegionImages current = images;
		MapPreparer currentPreparer = preparer;
		if (current == null || current.store() == null || currentPreparer == null || currentPreparer.isHalted())
		{
			// halted: the notice would count floors that cannot be built now; the Welcome page says why
			return 0;
		}
		return Math.max(0, currentPreparer.remaining());
	}

	/** For the menu's Welcome page: how far the building of the map is. */
	MapMenu.Build buildState()
	{
		RegionImages current = images;
		MapStore store = current == null ? null : current.store();
		MapPreparer currentPreparer = preparer;
		return new MapMenu.Build(store == null ? -1 : store.count(),
			currentPreparer == null ? -1 : currentPreparer.remaining(), store == null && storeFailed,
			currentPreparer != null && currentPreparer.isHalted(), currentPreparer == null ? 0 : currentPreparer.failed(),
			mapBuilt && !deleted);
	}

	/** For the "Build the map again" page: how much of the map is saved on this computer. */
	String savedMapStatus()
	{
		RegionImages current = images;
		MapStore store = current == null ? null : current.store();
		if (store == null)
		{
			return storeFailed ? "The saved map could not be opened (the client's log says why): the map is drawn as you"
				+ " look around and nothing is saved until a client restart puts it right." : "Not ready yet.";
		}
		MapPreparer currentPreparer = preparer;
		int remaining = currentPreparer == null ? -1 : currentPreparer.remaining();
		String count = store.count() + " regions and floors saved on this computer, for every character and profile.";
		if (currentPreparer != null && currentPreparer.isHalted())
		{
			return count + " Building stopped: the game's map data could not be read (a game update may have changed"
				+ " it); a plugin update is needed.";
		}
		if (remaining < 0)
		{
			return count;
		}
		int failed = currentPreparer.failed();
		return remaining == 0 ? count + (failed == 0 ? " The whole map is ready." : " The whole map is ready but " + failed
			+ " could not be built (the client's log says why).") : count + " Building the rest: " + remaining + " to go.";
	}

	/** True while the map is open, over the game or in its window. */
	boolean isOpen()
	{
		return mapOpen || windowOpen;
	}

	/** Where the mouse is on the game view as the map's input last saw it, or null when it is off the view. */
	java.awt.Point gameMouse()
	{
		MapInput in = input;
		return in == null ? null : in.mouse();
	}

	MapSettings settings()
	{
		return settings;
	}

	int plane()
	{
		return plane;
	}

	Progress progress()
	{
		return progress;
	}

	MapPainter.Selection selection()
	{
		return selection;
	}

	/** The tile a report is about, until the next paint takes the map's picture for the report. */
	private final java.util.concurrent.atomic.AtomicReference<WorldPoint> pictureMark =
		new java.util.concurrent.atomic.AtomicReference<>();

	/** For the painting thread: the tile to ring in a picture for a report, once; null when none is wanted. */
	WorldPoint takePictureMark()
	{
		return pictureMark.getAndSet(null);
	}

	/** Puts the map's picture on the clipboard, off the painting thread, for the report to paste. */
	void copyPicture(java.awt.image.BufferedImage picture)
	{
		ExecutorService current = executor;
		if (current == null)
		{
			return;
		}
		current.execute(() -> copy(java.awt.Toolkit.getDefaultToolkit().getSystemClipboard(), picture));
	}

	/** A clipboard another program has open at that moment (Windows) refuses: the report goes without its picture. */
	static void copy(java.awt.datatransfer.Clipboard clipboard, BufferedImage picture)
	{
		try
		{
			clipboard.setContents(new MapPicture(picture), null);
		}
		catch (IllegalStateException e)
		{
			log.warn("Advanced Map could not copy the map's picture: the clipboard is in use", e);
		}
	}

	/** Does what a map button does. {@code window} when pressed in the pop-out window. */
	void pressButton(MapPainter.Button button, boolean window, int width, int height)
	{
		if (button == MapPainter.Button.AREA || button == MapPainter.Button.FLOOR_UP
			|| button == MapPainter.Button.FLOOR_DOWN)
		{
			// the player looks somewhere else: the map stops following them
			setFollowing(false);
		}
		switch (button)
		{
			case CLOSE:
				closeMap();
				break;
			case MAXIMIZE:
				toggleMaximized();
				break;
			case AREA:
				switchArea();
				break;
			case MODE:
				if (window)
				{
					dock();
				}
				else
				{
					popOut();
				}
				break;
			case ICONS:
				setSwitch(AdvancedMapConfig.ICONS_OFF, !settings.isIconsOff());
				selection = null;
				break;
			case FILTERS:
				filters.setOpen(!filters.isOpen());
				selection = null;
				break;
			case MENU:
				if (editor.isOpen())
				{
					// a marker half made is not thrown away for the menu
					break;
				}
				menu.setOpen(!menu.isOpen());
				if (menu.isOpen())
				{
					filters.setOpen(false);
					search.setFocused(false);
					selection = null;
					showTransport(null);
				}
				break;
			case FLOOR_UP:
				MapViewport.View under = viewports.get(MapArea.UNDERGROUND).view(width, height);
				if (area == MapArea.UNDERGROUND && MapArea.underTheGround(under.centerX, under.centerY)
					&& !floorAbove(under))
				{
					// up with no floor above in view: out to the ground above it, as down from the ground leads in
					viewports.get(MapArea.SURFACE).follow(viewports.get(MapArea.UNDERGROUND), -MapArea.UNDERGROUND_SHIFT);
					area = MapArea.SURFACE;
					plane = 0;
				}
				else
				{
					plane = Math.min(RegionImages.PLANES - 1, plane + 1);
				}
				selection = null;
				break;
			case FLOOR_DOWN:
				if (area == MapArea.SURFACE && plane == 0)
				{
					// below the ground: the underground map where it lies under this spot (a castle's cellar)
					viewports.get(MapArea.UNDERGROUND).follow(viewports.get(MapArea.SURFACE), MapArea.UNDERGROUND_SHIFT);
					area = MapArea.UNDERGROUND;
					// into the dungeon on its lowest floor, where its entrance usually leads; up climbs its other floors
					plane = 0;
				}
				else
				{
					plane = Math.max(0, plane - 1);
				}
				selection = null;
				break;
			default:
				locate();
				break;
		}
	}

	/**
	 * A left press while the right-click menu is open: on an entry it does what the entry says. The menu closes either
	 * way. True when the press was on the menu, so it does not start a drag.
	 */
	boolean pressMenu(int x, int y, int width, int height)
	{
		MapPainter.Selection open = selection;
		if (open == null || !open.isMenu())
		{
			return false;
		}
		selection = null;
		MapPins.Pin pin = menuPin;
		setMenuPin(null);
		List<MapPainter.MenuEntry> entries = MapPainter.menuEntries(open, settings, pin);
		java.awt.Rectangle menu = MapPainter.menuBounds(open, MapPainter.menuTitle(open, progress,
			settings.getFloorNumbers(), pin), entries, width, height);
		for (int i = 0; i < entries.size(); i++)
		{
			if (MapPainter.menuEntryBounds(menu, i).contains(x, y))
			{
				act(entries.get(i).getAction(), open, pin);
			}
		}
		return menu.contains(x, y);
	}

	private void act(MapPainter.Action action, MapPainter.Selection on, MapPins.Pin pin)
	{
		switch (action)
		{
			case ADD_MARKER:
				search.setFocused(false);
				filters.setOpen(false);
				editor.create(on.getPoint());
				break;
			case EDIT_MARKER:
				search.setFocused(false);
				filters.setOpen(false);
				editor.edit(pin.getMarker());
				break;
			case REMOVE_MARKER:
				saveMarkers(pin.getMarker(), null);
				pins.select(null);
				break;
			case HIDE:
			case UNHIDE:
				// an icon's own key, or the pin's when it is another plugin's marker
				setHidden(on.getSpot() != null ? on.getSpot().getKey() : pin.getKey(), action == MapPainter.Action.HIDE);
				break;
			case ROUTE:
				route(on.getPoint());
				break;
			case REPORT:
				WorldPoint at = on.getSpot() != null ? new WorldPoint(on.getSpot().getX(), on.getSpot().getY(),
					on.getSpot().getPlane()) : on.getPoint();
				// "near" only a place that is near: with none within reach, or before the names have loaded, the tile alone
				String spotText = MapPainter.spotText(on, progress, settings.getFloorNumbers(),
					SearchSpots.placeName(at, labelsNow()));
				// a picture of the map with that tile ringed, taken by the next paint (the menu is gone by then) and
				// put on the clipboard: the issue says to paste it
				pictureMark.set(at);
				touched();
				LinkBrowser.browse(reportUrl(spotText));
				break;
			case TELEPORTS:
				clientThread.invokeLater(() -> nearby(on.getPoint()));
				break;
			case WIKI:
				if (on.getSpot() != null)
				{
					LinkBrowser.browse(MapIcons.wikiUrl(on.getSpot(), progress));
				}
				break;
			default:
				clearRoute();
				break;
		}
	}

	/** The Nearby teleports list's rows, of which it shows the first ten; also that list's owner. Client thread. */
	private List<SideList.Row> near = Collections.emptyList();
	/** The spot those rows are near: where the list was asked for. */
	private WorldPoint nearSpot;

	/**
	 * Lists the teleports and transports that land nearest a spot, nearest first in a straight line ("Nearby", not
	 * "Nearest", for that: owner, 2026-12-01), and asks Shortest Path, when it is the routing plugin, for its route
	 * from each of them to the spot: every answer sorts the list again ({@link MapIcons#routed}). Without Shortest
	 * Path nothing answers, and the straight lines stay. Client thread.
	 */
	private void nearby(WorldPoint spot)
	{
		near = new ArrayList<>(MapIcons.nearestTeleports(spot, settings, progress));
		nearSpot = spot;
		listNear();
		if (settings.getRouting() == RoutingPlugin.SHORTEST_PATH)
		{
			// a copy: an answer sorts the rows
			for (SideList.Row row : new ArrayList<>(near))
			{
				eventBus.post(new PluginMessage(ShortestPathRoute.NAMESPACE, "query", Map.of("id", row,
					"start", Prifddinas.toCity(row.getPoint()), "target", Prifddinas.toCity(spot))));
			}
		}
	}

	/**
	 * The first ten of {@link #near} in the list, and a ring round each one's landing, all at once (owner,
	 * 2026-12-02: "these circles around each one instead of the small dot and have them all show at once"). The
	 * rings go when the list is closed, as a search's dots do.
	 */
	private void listNear()
	{
		List<SideList.Row> rows = new ArrayList<>(near.subList(0, Math.min(10, near.size())));
		sideList.open("Nearby teleports", rows, near);
		MapMessages layers = messages;
		if (layers != null)
		{
			layers.put(MapSearch.rings(SEARCH_LAYER, icons.onIcons(rows), nearSpot));
		}
	}

	/** Asks the chosen routing plugin for a route from the player to a tile. */
	private void route(WorldPoint target)
	{
		String namespace = settings.getRouting().getNamespace();
		if (namespace != null)
		{
			clientThread.invokeLater(() ->
			{
				eventBus.post(new PluginMessage(namespace, "path", Collections.<String, Object>singletonMap("target",
					Prifddinas.toCity(target))));
				// Shortest Path's new route, drawn here as soon as it says what it is showing
				clientThread.invokeLater(() ->
				{
					MapMessages layers = messages;
					if (layers != null)
					{
						askForRoute(layers);
					}
				});
			});
		}
	}

	private void clearRoute()
	{
		String namespace = settings.getRouting().getNamespace();
		if (namespace != null)
		{
			clientThread.invokeLater(() ->
			{
				eventBus.post(new PluginMessage(namespace, "clear"));
				// off this map now, not when Shortest Path is next asked what it shows (up to three game ticks later)
				ShortestPathRoute route = shortestPathRoute;
				MapMessages layers = messages;
				if (route != null && layers != null)
				{
					route.clear(layers);
				}
			});
		}
	}

	/** A left click (pressed and released in place): opens the info box of the icon under it, or closes it. */
	void leftClick(int x, int y, int width, int height)
	{
		MapPainter drawing = painter;
		Rectangle arrow = MapPainter.playerArrow(viewport().view(width, height), area, player, drawing != null
			&& drawing.isPlayerArrow(), windowOpen);
		if (arrow != null && arrow.contains(x, y))
		{
			locate();
			return;
		}
		MapPins.Pin pin = pinAt(x, y, width, height);
		pins.select(pin);
		if (pin != null)
		{
			selection = null;
			if (pin.getJump() != null)
			{
				goTo(Prifddinas.toSurface(pin.getJump()));
			}
			return;
		}
		MapIcons.Shown icon = iconAt(x, y, width, height);
		showTransport(null);
		SpawnMarks.Shown spawn = icon == null ? SpawnMarks.at(SpawnMarks.visible(viewport().view(width, height), area,
			plane, settings), x, y) : null;
		if (spawn != null)
		{
			selection = null;
			showSpawns(spawn.getMark());
			return;
		}
		// a dungeon's entrance or exit (a spot in the game's map links) or a transport that goes to one place on the
		// other map: the map moves to where it leads, on that map and floor, as the game's own map does, and that
		// spot is ringed as a search result is (owner, 2026-11-30: "a circle around the entrance that its linked to
		// where you would end up at", "use this ring")
		WorldPoint leads = icon == null ? null : leadsTo(icon.getSpot());
		if (leads != null)
		{
			// not centered there: the spot it leads to is put where the icon clicked was on the screen, so the view
			// does not slide and the mouse is on the way back (owner, 2026-11-30: "instead of centering when you
			// click to open a dungeon, can it keep the same perspective?")
			JumpHistory.Place was = lookingAt();
			goTo(leads);
			viewports.get(area).restore(leads.getX() + was.centerX - icon.getSpot().getX(),
				leads.getY() + was.centerY - icon.getSpot().getY(), was.zoom);
			messages.put(MapSearch.ring(TILE_LAYER, leads, null));
			selection = null;
			return;
		}
		selection = icon == null ? null : new MapPainter.Selection(icon.getSpot(), false, x, y, null);
		if (icon != null && Transports.mayBeTransport(icon.getSpot()))
		{
			showTransport(icon.getSpot());
		}
		else if (icon != null)
		{
			Shops.Shop shop = Shops.of(icon.getSpot());
			List<SideList.Row> notes = MapIcons.notes(icon.getSpot(), progress);
			if (shop != null)
			{
				showShop(shop);
			}
			else if (!notes.isEmpty())
			{
				// a minigame's box on the right, as a boss's is, with its Wiki button under it (owner, 2026-11-29)
				sideList.open(MapIcons.name(icon.getSpot(), progress), notes, icon.getSpot(), null, new SideList.Row("Wiki",
					null, null, null, null, new MonsterInfo.WikiPage(MapIcons.wikiUrl(icon.getSpot(), progress))));
			}
		}
	}

	/**
	 * A monster's icon clicked: the dots of that area's spawns stay, and its details open on the right (stats, Slayer,
	 * drops, its Wiki page), as a search for it shows them.
	 */
	private void showSpawns(SpawnMarks.Mark mark)
	{
		MapMessages layers = messages;
		if (layers != null)
		{
			layers.put(SearchSpots.layer(SEARCH_LAYER, mark.getTiles()));
		}
		back = null;
		// a monster's "All spots" and "Wiki" kept under its list (owner, 2026-11-10)
		sideList.open(SpawnMarks.label(mark), SpawnMarks.rows(mark), mark,
			mark.isMonster() ? new SideList.Row("All spots", null, null, null, null, mark) : null,
			mark.isMonster() ? wikiButton(mark.getName()) : null);
	}

	/** What the list's Back button reopens: the monster's area a click opened before its All spots; null for none. */
	private Runnable back;
	/** When a button under the list was last pressed. */
	private long footerPressed;
	/** The Back button's target. */
	private static final Object BACK = new Object();

	private static SideList.Row wikiButton(String monster)
	{
		return new SideList.Row("Wiki", null, null, null, null, new MonsterInfo.WikiPage(MonsterInfo.wikiUrl(monster)));
	}

	/** A monster's every spawn, as a search for it lists them, from its area's list; Back returns to that. */
	private void showAllSpots(SpawnMarks.Mark mark)
	{
		for (Spawns.Creature creature : Spawns.all())
		{
			if (creature.isMonster() && creature.getName().equals(mark.getName()))
			{
				showSpots(MapSearch.entry(creature), player != null ? player : center());
				// Back: that area's list again, and the map on it again after a look at the others
				back = () ->
				{
					showSpawns(mark);
					goTo(mark.getPoint());
				};
				// the list again, now with its Back button
				SideList.Row wiki = wikiButton(mark.getName());
				sideList.open(sideList.title(), sideList.rows(), sideList.owner(),
					new SideList.Row("Back", null, null, null, null, BACK), wiki);
				return;
			}
		}
	}

	/** Lists what a shop sells and for how much, and any other shops beside it, which a click opens in turn. */
	private void showShop(Shops.Shop shop)
	{
		sideList.open(shop.getName(), SideList.shopRows(shop), shop);
	}

	/**
	 * Draws lines from a transport icon to every place it goes, each marked with its name, and lists the places when
	 * there are several; null takes them away. They stay until another click or Escape.
	 */
	private void showTransport(MapSpot spot)
	{
		MapMessages layers = messages;
		if (layers == null)
		{
			return;
		}
		if (spot == null)
		{
			layers.remove(Transports.LAYER);
			layers.remove(SEARCH_LAYER);
			sideList.close();
			return;
		}
		List<Transports.Destination> destinations = Transports.from(spot);
		WorldPoint from = new WorldPoint(spot.getX(), spot.getY(), spot.getPlane());
		if (!destinations.isEmpty())
		{
			layers.put(Transports.layer(from, destinations));
			sideList.open(MapIcons.name(spot, progress), transportRows(from, destinations), spot);
		}
	}

	/** A transport's places as list rows: the place, its fare (or the other map it is on), what the trip needs. */
	static List<SideList.Row> transportRows(WorldPoint from, List<Transports.Destination> destinations)
	{
		List<SideList.Row> rows = new ArrayList<>();
		for (Transports.Destination to : destinations)
		{
			String note = MapArea.of(to.getPoint().getY()) != MapArea.of(from.getY())
				? MapArea.of(to.getPoint().getY()).label : to.fareText();
			rows.add(new SideList.Row(to.label(), note, to.getNeeds().isEmpty() ? null : to.getNeeds(), null,
				to.getPoint(), null));
		}
		return rows;
	}

	/** Where a dungeon's entrance or exit (a spot in the game's map links) leads, or null when the icon is no link. */
	WorldPoint linkDestination(MapSpot spot)
	{
		ClientMapSource links = source;
		if (links == null || !IconGroup.mayBeEntrance(spot))
		{
			return null;
		}
		int to = MapLinks.destinationNear(links.knownMapLinks(), spot.getX(), spot.getY(), spot.getPlane(),
			RegionImages.LINK_REACH);
		for (int floor = 0; to < 0 && floor < RegionImages.PLANES; floor++)
		{
			// a few of the game's links name the entrance a floor up from its icon (Slepe's trapdoor)
			to = MapLinks.destinationNear(links.knownMapLinks(), spot.getX(), spot.getY(), floor, 0);
		}
		return to < 0 ? null : new WorldPoint(MapLinks.x(to), MapLinks.y(to), MapLinks.plane(to));
	}

	/**
	 * Where a click on an icon would move the map to the other map (a dungeon's entrance, a transport down or up), or
	 * null: what the dungeon preview shows.
	 */
	WorldPoint leadsTo(MapSpot spot)
	{
		WorldPoint to = linkDestination(spot);
		return to != null ? to : Transports.elsewhere(spot);
	}

	/**
	 * True when a floor above the one shown has something drawn in the part of the map in view: Floor Up climbs to
	 * it, and leaves for the ground above when there is none. What is in view and nothing else (owner, 2026-11-28:
	 * "only if there is a floor above what is currently being viewed"): the region in the middle alone missed a
	 * dungeon off to one side, and its neighbours as well sent Floor Up from the Lumbridge cellar to a blank "U2",
	 * the Lumbridge Swamp Caves beside it having a floor above (owner, in game).
	 */
	private boolean floorAbove(MapViewport.View view)
	{
		RegionImages known = images;
		for (int floor = plane + 1; floor < RegionImages.PLANES && known != null; floor++)
		{
			if (known.drawnIn(floor, (int) Math.floor(view.worldX(0)), (int) Math.floor(view.worldY(view.height)),
				(int) Math.floor(view.worldX(view.width)), (int) Math.floor(view.worldY(0))))
			{
				return true;
			}
		}
		return false;
	}

	/** Both maps' views as at the start: the surface at Lumbridge, underground at Edgeville's dungeon; no jumps back. */
	void newViews()
	{
		jumps.clear();
		viewports.put(MapArea.SURFACE, MapArea.SURFACE.newViewport());
		viewports.put(MapArea.UNDERGROUND, MapArea.UNDERGROUND.newViewport());
		viewports.get(MapArea.SURFACE).centerOn(LUMBRIDGE.getX(), LUMBRIDGE.getY());
		viewports.get(MapArea.UNDERGROUND).centerOn(EDGEVILLE_DUNGEON.getX(), EDGEVILLE_DUNGEON.getY());
		area = MapArea.SURFACE;
	}

	/**
	 * Moves the map to a tile: onto its map and floor, centered there, as close as the map was (a dungeon's way in
	 * keeps the zoom, not the other map's own from its last visit; owner, 2026-11-07). The mouse's back button returns.
	 */
	void goTo(WorldPoint to)
	{
		goTo(to, 0);
	}

	/** As {@link #goTo(WorldPoint)}, zoomed in to at least {@code minZoom} (a search result: {@link #SEARCH_ZOOM}). */
	void goTo(WorldPoint to, double minZoom)
	{
		JumpHistory.Place from = lookingAt();
		double zoom = Math.max(from.zoom, minZoom);
		// a jump that changes nothing (the same search result again, as close) is none: Back would seem to do nothing
		if (from.area != MapArea.of(to.getY()) || from.plane != to.getPlane() || (int) from.centerX != to.getX()
			|| (int) from.centerY != to.getY() || zoom != from.zoom)
		{
			jumps.jumped(from);
		}
		setFollowing(false);
		area = MapArea.of(to.getY());
		plane = to.getPlane();
		MapViewport there = viewports.get(area);
		there.setZoom(zoom);
		there.centerOn(to.getX(), to.getY());
	}

	/** Where the map looks now, for the jump history. */
	private JumpHistory.Place lookingAt()
	{
		MapArea now = area;
		MapViewport.View view = viewports.get(now).view(1, 1);
		return new JumpHistory.Place(now, plane, view.centerX, view.centerY, view.zoom);
	}

	/**
	 * The mouse's back (4) and forward (5) buttons return to where the map was before a jump (a dungeon's way in, a
	 * search, a pin) and on again, as a browser's (owner, 2026-11-07). True when the button is one of them.
	 */
	boolean historyButton(int button)
	{
		if (button != BACK_BUTTON && button != FORWARD_BUTTON)
		{
			return false;
		}
		if (viewports.get(area) == null)
		{
			// not started: nowhere to go
			return true;
		}
		JumpHistory.Place to = button == BACK_BUTTON ? jumps.back(lookingAt()) : jumps.forward(lookingAt());
		if (to != null)
		{
			setFollowing(false);
			area = to.area;
			plane = to.plane;
			viewports.get(to.area).restore(to.centerX, to.centerY, to.zoom);
			touched();
		}
		return true;
	}

	/**
	 * A right click: opens the menu of the icon under it, or of the tile when a routing plugin is chosen (to route
	 * there), or closes any.
	 */
	void rightClick(int x, int y, int width, int height)
	{
		Map<MapPainter.Button, java.awt.Rectangle> buttons = MapPainter.buttons(width, height, windowOpen);
		MapSearch.Layout bar = search.layout(buttons, width);
		if (MapPainter.buttonAt(x, y, width, height, windowOpen) != null || menu.isOpen()
			&& menu.hitAt(x, y, menu.layout(buttons, width, height)).getPart() != MapMenu.Part.OUTSIDE
			|| filters.isOpen()
			&& MapFilters.layout(buttons.get(MapPainter.Button.FILTERS), height).getPanel().contains(x, y)
			|| (editor.isOpen() ? MarkerEditor.layout(buttons).getPanel().contains(x, y)
			: sideList.isOpen() && sideList.layout(buttons).getPanel().contains(x, y))
			|| bar.getBox().contains(x, y) || bar.getResults().contains(x, y))
		{
			// a button, the menu or its page, a list, the search or the marker box is over the map there: no tile
			// or icon menu opens underneath it (the lists and boxes: the stress test, 2026-11-15)
			return;
		}
		pins.select(null);
		MapPins.Pin pin = pinAt(x, y, width, height);
		setMenuPin(pin);
		if (pin != null)
		{
			// the tile the pin is drawn on, in Prifddinas the surface's: a marker added here is saved there
			selection = new MapPainter.Selection(null, true, x, y, Prifddinas.toSurface(pin.getPoint()));
			return;
		}
		MapIcons.Shown icon = iconAt(x, y, width, height);
		if (icon != null)
		{
			MapSpot spot = icon.getSpot();
			selection = new MapPainter.Selection(spot, true, x, y, new WorldPoint(spot.getX(), spot.getY(),
				spot.getPlane()));
			return;
		}
		MapViewport.View view = viewport().view(width, height);
		SpawnMarks.Shown spawn = SpawnMarks.at(SpawnMarks.visible(view, area, plane, settings), x, y);
		if (spawn != null)
		{
			// a monster's or ground item's menu: Hide, its wiki page (owner, 2026-11-09)
			selection = new MapPainter.Selection(MapSpot.spawn(spawn.getMark()), true, x, y, spawn.getMark().getPoint());
			return;
		}
		// a tile's menu: Add marker here, and the route entries when a routing plugin is chosen
		selection = new MapPainter.Selection(null, true, x, y, new WorldPoint((int) Math.floor(view.worldX(x)),
			(int) Math.floor(view.worldY(y)), plane));
	}

	/** Escape: leaves the search bar, closes the Filters list, an info box or a menu first, then the map. */
	void escape()
	{
		if (editor.isOpen())
		{
			editor.close();
		}
		else if (search.isScopesOpen())
		{
			search.setScopesOpen(false);
		}
		else if (search.isFocused())
		{
			search.setFocused(false);
		}
		else if (menu.page() != null && !menu.popped())
		{
			menu.setPage(null);
		}
		else if (menu.isOpen())
		{
			menu.setOpen(false);
		}
		else if (pins.selected() != null)
		{
			pins.select(null);
		}
		else if (filters.isOpen())
		{
			filters.setOpen(false);
		}
		else if (selection != null || sideList.isOpen())
		{
			selection = null;
			showTransport(null);
		}
		else
		{
			closeMap();
		}
	}

	/** True while the list on the right is open, so Escape closes it before the map. */
	boolean sideListOpen()
	{
		return sideList.isOpen() || editor.isOpen() || pins.selected() != null || menu.isOpen();
	}

	/** True while the Filters list is open, so keys go to its search box. */
	boolean filtersOpen()
	{
		MapFilters current = filters;
		return current != null && current.isOpen();
	}

	/**
	 * A left press while the Filters list is open: a box turns its group or kind on or off, "All on" and "All off" do
	 * so for everything. A press elsewhere closes the list (the Filters button itself toggles it). True when the press
	 * was on the list, so it does nothing else.
	 */
	boolean pressPanels(int x, int y, int width, int height, boolean window)
	{
		// while the marker box is open it is drawn over the side list and takes the keys: neither the list nor the
		// search box under it takes a press
		return pressEditor(x, y, width, height, window) || !editor.isOpen() && (pressMenu(x, y, width, height, window)
			|| pressSearch(x, y, width, height, window) || pressSideList(x, y, width, height, window))
			|| pressFilters(x, y, width, height, window);
	}

	/**
	 * A left press on the menu or its page: an entry opens its page (Settings opens RuneLite's settings page), the
	 * links and the page's buttons do their thing, a press elsewhere closes the menu. True when on the menu or page.
	 */
	private boolean pressMenu(int x, int y, int width, int height, boolean window)
	{
		if (!menu.isOpen())
		{
			return false;
		}
		Map<MapPainter.Button, java.awt.Rectangle> buttons = MapPainter.buttons(width, height, window);
		MapMenu.Hit hit = menu.hitAt(x, y, menu.layout(buttons, width, height));
		switch (hit.getPart())
		{
			case OUTSIDE:
				if (!buttons.get(MapPainter.Button.MENU).contains(x, y))
				{
					menu.setOpen(false);
				}
				return false;
			case ENTRY:
				if (hit.getPage() == MapMenu.Page.SETTINGS)
				{
					menu.setOpen(false);
					openSettings();
				}
				else if (!hit.getPage().isPage())
				{
					menu.setOpen(false);
					selection = null;
					showTransport(null);
					if (hit.getPage() == MapMenu.Page.MARKERS)
					{
						showMarkers();
					}
					else
					{
						showHiddenIcons();
					}
				}
				else
				{
					menu.setPage(hit.getPage());
				}
				return true;
			case GITHUB:
				LinkBrowser.browse(GITHUB_URL);
				return true;
			case DISCORD:
				LinkBrowser.browse(DISCORD_URL);
				return true;
			case BUTTON1:
			case BUTTON2:
				pressMenuButton(hit.getPart() == MapMenu.Part.BUTTON1);
				return true;
			case CLOSE:
				closePage();
				return true;
			default:
				return true;
		}
	}

	/** Closes the menu's page, as Escape does: one that popped up by itself takes the menu with it. */
	private void closePage()
	{
		if (menu.popped())
		{
			menu.setOpen(false);
		}
		else
		{
			menu.setPage(null);
		}
	}

	/** A page's first or second button. */
	private void pressMenuButton(boolean first)
	{
		MapMenu.Page page = menu.page();
		if (page == null)
		{
			return;
		}
		switch (page)
		{
			case WELCOME:
				if (first)
				{
					menu.setPage(MapMenu.Page.HELP);
				}
				else
				{
					closePage();
				}
				break;
			case WHATS_NEW:
				LinkBrowser.browse(GITHUB_URL + "/releases");
				break;
			case IMPROVE:
				LinkBrowser.browse(first ? DISCORD_URL : GITHUB_URL + "/issues");
				break;
			case REDRAW:
				if (first)
				{
					clearSavedMap();
				}
				menu.setPage(null);
				break;
			default:
				break;
		}
	}

	/**
	 * Opens RuneLite's settings page for this plugin: the event RuneLite's own "Configure" entry on an overlay's menu
	 * sends, which RuneLite's configuration plugin answers by opening the page of the overlay's plugin.
	 */
	void openSettings()
	{
		EventBus bus = eventBus;
		MapOverlay current = overlay;
		if (bus != null && current != null && clientThread != null)
		{
			// on the client thread, where RuneLite posts it: its other listeners expect that thread
			clientThread.invokeLater(() -> bus.post(new OverlayMenuClicked(new OverlayMenuEntry(
				MenuAction.RUNELITE_OVERLAY_CONFIG, "Configure", "Advanced Map"), current)));
		}
	}

	MapMenu menu()
	{
		return menu;
	}

	/** A left press on the marker box: a picture or color is chosen, Save, Remove or Cancel. True when on the box. */
	private boolean pressEditor(int x, int y, int width, int height, boolean window)
	{
		if (!editor.isOpen())
		{
			return false;
		}
		MarkerEditor.Hit hit = editor.hitAt(x, y, MarkerEditor.layout(MapPainter.buttons(width, height, window)));
		switch (hit.getPart())
		{
			case OUTSIDE:
				return false;
			case DESIGN:
			case COLOR:
				editor.choose(hit);
				break;
			case SAVE:
				finishMarker();
				break;
			case REMOVE:
				saveMarkers(editor.editing(), null);
				editor.close();
				break;
			case CANCEL:
				editor.close();
				break;
			default:
				break;
		}
		return true;
	}

	/** Saves the marker in the box (in place of the one changed) and closes it. */
	private void finishMarker()
	{
		saveMarkers(editor.editing(), editor.result(account()));
		editor.close();
	}

	/**
	 * Replaces a marker ({@code old} null to add one) with another ({@code fresh} null to remove it), at once on the map
	 * and then on disk.
	 */
	private void saveMarkers(MapPins.Marker old, MapPins.Marker fresh)
	{
		pins.replace(old, fresh);
		if (sideList.isOpen() && sideList.owner() == MARKERS_LIST)
		{
			showMarkers();
		}
		ExecutorService files = markerFiles;
		if (files != null)
		{
			files.execute(() ->
			{
				// the store is read here, after its opening (queued first) has run
				MarkerStore store = markerStore;
				if (store == null)
				{
					return;
				}
				if (fresh != null)
				{
					store.save(fresh);
				}
				else if (old != null)
				{
					store.remove(old);
				}
				// a reading queued before this one may have read the folder without the change and put that list on
				// the map since; readings queued after this one find it on disk
				pins.replace(old, fresh);
			});
		}
	}

	private void setMenuPin(MapPins.Pin pin)
	{
		menuPin = pin;
		MapPainter drawing = painter;
		if (drawing != null)
		{
			drawing.setMenuPin(pin);
		}
	}

	private MapPins.Pin pinAt(int x, int y, int width, int height)
	{
		MapViewport.View view = viewport().view(width, height);
		return MapPins.at(pins.visible(view, area, plane, settings.getIconScale(), windowOpen), x, y);
	}

	/**
	 * A left press on the search bar takes the keys (and closes the Filters list), its x empties it, a result is
	 * chosen; a press anywhere else leaves the bar. True when the press was on the bar or its results.
	 */
	private boolean pressSearch(int x, int y, int width, int height, boolean window)
	{
		MapSearch.Layout layout = search.layout(MapPainter.buttons(width, height, window), width);
		MapSearch.Hit hit = search.hitAt(x, y, layout);
		switch (hit.getPart())
		{
			case BOX:
				search.setFocused(true);
				search.setScopesOpen(false);
				filters.setOpen(false);
				selection = null;
				return true;
			case SCOPES:
				// the "Search in" list; the bar keeps the keys, so typing shows the results again
				search.setScopesOpen(!search.isScopesOpen());
				search.setFocused(true);
				filters.setOpen(false);
				selection = null;
				return true;
			case SCOPE:
				setSearchScope(hit.getIndex());
				return true;
			case CLEAR:
				search.clear();
				search.setFocused(true);
				return true;
			case RESULT:
				choose(search.results().get(hit.getIndex()));
				return true;
			default:
				search.setFocused(false);
				return false;
		}
	}

	/**
	 * A row of the "Search in" list: 0 "Search everything", else a kind of result turned off or on; saved, and the
	 * query searched again.
	 */
	private void setSearchScope(int row)
	{
		java.util.Set<MapSearch.Scope> off = java.util.EnumSet.noneOf(MapSearch.Scope.class);
		if (row > 0)
		{
			off.addAll(search.skipped());
			MapSearch.Scope scope = MapSearch.Scope.values()[row - 1];
			if (!off.remove(scope))
			{
				off.add(scope);
			}
		}
		search.setSkipped(off);
		search.searchAgain(searchIndex(), here());
		configManager.setConfiguration(AdvancedMapConfig.GROUP, AdvancedMapConfig.SEARCH_SKIPPED,
			MapSearch.Scope.save(off));
	}

	/** Everything the search bar finds, built again once the place names are read. */
	private List<MapSearch.Entry> searchIndex()
	{
		List<MapSearch.Entry> all = search.index(labelsNow(), extraEntries());
		boolean shops = config.searchShops();
		if (shops && search.skipped().isEmpty())
		{
			return all;
		}
		// shops only through what they sell (an item's sellers) and their icons, unless the setting says otherwise;
		// nothing of what the "Search in" list leaves out
		List<MapSearch.Entry> out = new ArrayList<>(all.size());
		for (MapSearch.Entry entry : all)
		{
			if ((shops || entry.getKind() != MapSearch.Kind.SHOP) && search.looksIn(entry))
			{
				out.add(entry);
			}
		}
		return out;
	}

	/** Where search measures "nearest" from: the player, or the middle of the map while logged out. */
	private WorldPoint here()
	{
		return player != null ? player : center();
	}

	/**
	 * The search entries that change while the plugin runs: the player's markers, and each kind of map icon found so
	 * far ("Bank", "Anvil": every one of them, to list the nearest). Built again when either changes.
	 */
	List<MapSearch.Entry> extraEntries()
	{
		MapIcons known = icons;
		List<MapPins.Marker> markers = pins.shown();
		List<MapSpot> spots = known == null ? Collections.emptyList() : known.allSpots(progress);
		Map<String, WorldPoint> maps = gameMaps;
		Object key = Arrays.asList(markers, spots.size(), progress, maps);
		if (key.equals(extraKey))
		{
			return extraEntries;
		}
		List<MapSearch.Entry> out = new ArrayList<>();
		for (MapPins.Marker marker : markers)
		{
			out.add(new MapSearch.Entry(MapSearch.Kind.MARKER, marker.getName().isEmpty() ? "Marker"
				: marker.getName(), MapSearch.Kind.MARKER.label, Collections.singletonList(marker.getPoint()),
				Collections.emptyList(), null));
		}
		// the game's own maps by name: Zanaris has no place name of its own on any map; a name that is one already is
		// found that way
		java.util.Set<String> placeNames = new java.util.HashSet<>();
		for (MapLabels.Label label : labelsNow())
		{
			placeNames.add(MapSearch.normalize(String.join(" ", label.getLines())));
		}
		maps.forEach((name, at) ->
		{
			if (!placeNames.contains(MapSearch.normalize(name)))
			{
				out.add(new MapSearch.Entry(MapSearch.Kind.PLACE, name, "Place",
					Collections.singletonList(at), Collections.emptyList(), null));
			}
		});
		// the runecrafting altars by name
		for (Teleport altar : Teleport.values())
		{
			if (altar.getType() == Teleport.Type.ALTAR)
			{
				out.add(new MapSearch.Entry(MapSearch.Kind.ICON, altar.title(), altar.getType().label,
					Collections.singletonList(altar.getLocation()), Collections.emptyList(), null));
			}
		}
		// where each kind of map icon is: not the teleports, the links to other maps, or a chest of a game event that
		// is no bank now, which the map does not draw either (MapIcons.look)
		Map<Integer, List<WorldPoint>> byCategory = new java.util.TreeMap<>();
		for (MapSpot spot : spots)
		{
			Unlock unlock = spot.getUnlock();
			boolean closed = unlock != null && spot.getUnlockable() == null
				&& !unlock.isOpen(progress.value(unlock.getVariable()));
			if (!closed && spot.getTeleport() == null && spot.getCategory() >= 0
				&& spot.getCategory() != IconGroup.MAP_LINK)
			{
				byCategory.computeIfAbsent(spot.getCategory(), k -> new ArrayList<>())
					.add(new WorldPoint(spot.getX(), spot.getY(), spot.getPlane()));
			}
		}
		byCategory.forEach((category, points) ->
		{
			String name = progress.categoryName(category);
			if (name != null)
			{
				out.add(new MapSearch.Entry(MapSearch.Kind.ICON, name, points.size() == 1 ? "Map icon"
					: points.size() + " on the map", points, Collections.emptyList(), null));
			}
		});
		extraEntries = Collections.unmodifiableList(out);
		extraKey = key;
		return extraEntries;
	}

	/**
	 * Shows a search result: moves the map to the nearest of its places (to the player, or the map's middle) and, for
	 * a shop, lists its stock; for an item, its sellers, nearest first; for a monster or NPC, marks every spawn and
	 * lists them by area, nearest first.
	 */
	private void choose(MapSearch.Entry entry)
	{
		if (entry == null || entry.getPoints().isEmpty())
		{
			return;
		}
		search.setFocused(false);
		selection = null;
		showTransport(null);
		WorldPoint from = player != null ? player : center();
		WorldPoint nearest = nearest(entry.getPoints(), from);
		switch (entry.getKind())
		{
			case SHOP:
				showShop(entry.getShops().get(0));
				break;
			case ITEM:
				sideList.open(entry.getName(), sellerRows(entry, from), entry);
				break;
			case FAIRY_RING:
			{
				List<Transports.Destination> to = Transports.from(nearest.getX(), nearest.getY(), nearest.getPlane(),
					"Fairy ring");
				if (!to.isEmpty())
				{
					messages.put(Transports.layer(nearest, to));
					sideList.open(entry.getName(), transportRows(nearest, to), entry);
				}
				break;
			}
			case ICON:
				MapIcons current = icons;
				sideList.open("Nearest: " + entry.getName(), nearestRows(entry.getPoints(), from, entry.getName(),
					current == null ? Collections.emptyList() : current.allSpots(progress), progress, labelsNow()), entry);
				break;
			case MONSTER:
			case NPC:
			case GROUND_ITEM:
			case FISHING:
			case HUNTER:
				back = null;
				nearest = showSpots(entry, from);
				break;
			default:
				if (entry.getPoints().size() > 1)
				{
					messages.put(SearchSpots.layer(SEARCH_LAYER, entry.getPoints()));
				}
				break;
		}
		goTo(nearest, SEARCH_ZOOM);
		// a ring round where the result took the map, put down after the jump (which takes any old one away) and kept
		// until the map is moved or closed; named for a place only, as a monster's spawns have dots of their own
		// (owner, 2026-11-14)
		messages.put(MapSearch.ring(TILE_LAYER, nearest,
			MapSearch.groupOf(entry) == MapSearch.Group.PLACES ? entry.getName() : null));
	}

	/** The ring round where the last search result took the map. */
	static final String TILE_LAYER = "advancedmap:ring";

	/**
	 * A monster's, NPC's or other spawn's areas, nearest first, with every spawn marked: a monster's details, then
	 * where it is (to click through), then its drops, with the Wiki button kept under them. The nearest spawn.
	 */
	private WorldPoint showSpots(MapSearch.Entry entry, WorldPoint from)
	{
		List<SearchSpots.Area> areas = SearchSpots.areas(entry.getPoints(), from, labelsNow(),
			entry.getCreature() != null ? entry.getCreature().getFloors() : Collections.emptyMap());
		messages.put(SearchSpots.layer(SEARCH_LAYER, entry.getPoints()));
		List<SideList.Row> rows = new ArrayList<>();
		boolean isMonster = entry.getKind() == MapSearch.Kind.MONSTER;
		MonsterInfo.Monster monster = isMonster ? MonsterInfo.of(entry.getName()) : null;
		if (monster != null)
		{
			// what the monster is like first, then where it is
			rows.addAll(MonsterInfo.rows(monster));
			rows.add(SideList.Row.heading("Locations (nearest first)"));
		}
		rows.addAll(SearchSpots.rows(areas, entry.getKind() == MapSearch.Kind.FISHING
			|| entry.getKind() == MapSearch.Kind.GROUND_ITEM ? "spot"
			: entry.getKind() == MapSearch.Kind.HUNTER ? "area" : "spawn"));
		if (isMonster)
		{
			rows.addAll(MonsterInfo.drops(entry.getName()));
		}
		sideList.open(entry.getName() + (isMonster ? " (" + entry.getNote().toLowerCase(java.util.Locale.ROOT) + ")"
			: ""), rows, entry, null, isMonster ? wikiButton(entry.getName()) : null);
		return areas.get(0).getPoint();
	}

	/** Every place of a kind of map icon, nearest first: named by the game's nearest place name, with how far. */
	static List<SideList.Row> nearestRows(List<WorldPoint> points, WorldPoint from, String kind, List<MapSpot> all,
		Progress progress, List<MapLabels.Label> labels)
	{
		List<WorldPoint> sorted = new ArrayList<>(points);
		sorted.sort(java.util.Comparator.comparingInt(point -> SearchSpots.distance(point, from)));
		// each called as its box calls it (a minigame, a shortcut, a named icon), else by the nearest place's name
		// (Guardians of the Rift read "Queen's Chamber", the Tears of Guthix "Giant frogs"; owner, 2026-11-07)
		Map<WorldPoint, MapSpot> spots = new java.util.HashMap<>();
		for (MapSpot spot : all)
		{
			if (kind.equals(progress.categoryName(spot.getCategory())))
			{
				spots.put(new WorldPoint(spot.getX(), spot.getY(), spot.getPlane()), spot);
			}
		}
		List<SideList.Row> rows = new ArrayList<>();
		for (WorldPoint point : sorted)
		{
			int tiles = SearchSpots.distance(point, from);
			MapSpot spot = spots.get(point);
			String own = spot == null ? null : MapIcons.name(spot, progress);
			rows.add(new SideList.Row(own != null && !own.equals(kind) ? own : SearchSpots.name(point, labels),
				tiles >= 1000 ? "far" : tiles + " tiles", null, null, point, null));
		}
		return rows;
	}

	/** An item's sellers, nearest first: the shop, the price there; a click opens the shop's stock. */
	private static List<SideList.Row> sellerRows(MapSearch.Entry item, WorldPoint from)
	{
		List<Shops.Shop> shops = new ArrayList<>(item.getShops());
		shops.sort(java.util.Comparator.comparingInt(shop -> SearchSpots.distance(shop.getPoint(), from)));
		List<SideList.Row> rows = new ArrayList<>();
		for (Shops.Shop shop : shops)
		{
			String price = "";
			for (Shops.Item sold : shop.getItems())
			{
				if (sold.getName().equals(item.getName()))
				{
					price = sold.priceText();
					break;
				}
			}
			rows.add(new SideList.Row(shop.getName(), price, null, null, shop.getPoint(), shop));
		}
		return rows;
	}

	private static WorldPoint nearest(List<WorldPoint> points, WorldPoint from)
	{
		WorldPoint best = points.get(0);
		for (WorldPoint point : points)
		{
			if (SearchSpots.distance(point, from) < SearchSpots.distance(best, from))
			{
				best = point;
			}
		}
		return best;
	}

	/** A new GitHub issue on the map, its title and the spot filled in; the player writes what is wrong. */
	static String reportUrl(String spotText)
	{
		try
		{
			String enc = java.nio.charset.StandardCharsets.UTF_8.name();
			return GITHUB_URL + "/issues/new?title=" + java.net.URLEncoder.encode("Map: " + spotText,
				enc) + "&body=" + java.net.URLEncoder.encode("Where: " + spotText + "\nAdvanced Map " + WhatsNew.VERSION
				+ "\n\nWhat is wrong or missing:\n\n\nA picture of the map is on your clipboard: paste it here"
				+ " (Ctrl+V).\n", enc);
		}
		catch (java.io.UnsupportedEncodingException e)
		{
			throw new IllegalStateException(e);
		}
	}

	/** The side list of the menu's "Your markers", and of its "Hidden icons"; a hidden icon's rows too. */
	static final Object MARKERS_LIST = new Object();
	static final Object HIDDEN_LIST = new Object();
	/** The account "Your markers" was listed for. */
	private volatile String markersFor;

	/**
	 * Closes "Your markers" and "Hidden icons" as the map closes: they were made for the account, the markers and the
	 * settings of then, which a logout, another account or another client may change before the map opens again.
	 */
	void closeMenuLists()
	{
		Object owner = sideList.owner();
		if (owner == MARKERS_LIST || owner == HIDDEN_LIST)
		{
			sideList.close();
		}
	}

	/** A row that only informs: no place, nothing to open. */
	private static SideList.Row note(String text)
	{
		return new SideList.Row(text, null, null, null, null, null);
	}

	/** How far a place is, as the lists say it. */
	private static String tilesAway(WorldPoint point, WorldPoint from)
	{
		int tiles = SearchSpots.distance(point, from);
		return tiles >= 1000 ? "far" : tiles + " tiles";
	}

	/** The menu's "Your markers": every marker that shows, nearest first, where it is; a click goes there. */
	void showMarkers()
	{
		WorldPoint from = player != null ? player : center();
		List<MapPins.Marker> markers = pins.shown();
		markersFor = pins.filterAccount();
		sideList.open("Your markers (" + markers.size() + "), nearest first", markerRows(markers, from, labelsNow()),
			MARKERS_LIST);
	}

	/** The rows of "Your markers": each marker, nearest {@code from} first, how far and where; none, how to add one. */
	static List<SideList.Row> markerRows(List<MapPins.Marker> shown, WorldPoint from, List<MapLabels.Label> labels)
	{
		List<MapPins.Marker> markers = new ArrayList<>(shown);
		markers.sort(java.util.Comparator.comparingInt(marker -> SearchSpots.distance(marker.getPoint(), from)));
		List<SideList.Row> rows = new ArrayList<>();
		if (markers.isEmpty())
		{
			rows.add(note("None yet. Right-click anywhere on the map and choose \"Add marker here\"."));
		}
		for (MapPins.Marker marker : markers)
		{
			rows.add(new SideList.Row(marker.getName().isEmpty() ? "Marker" : marker.getName(),
				tilesAway(marker.getPoint(), from), SearchSpots.name(marker.getPoint(), labels), null,
				marker.getPoint(), null));
		}
		return rows;
	}

	/**
	 * The menu's "Hidden icons": every icon hidden with a right-click, nearest first; a click goes there and shows the
	 * hidden icons, faded, so it can be unhidden. Icons not found yet this run (found as the map shows or scans their
	 * places) are only counted.
	 */
	void showHiddenIcons()
	{
		Set<String> hidden = settings.getHidden();
		WorldPoint from = player != null ? player : center();
		List<MapSpot> candidates = new ArrayList<>(icons.allSpots(progress));
		candidates.addAll(MapIcons.teleports());
		candidates.addAll(SpawnMarks.spots());
		sideList.open("Hidden icons (" + hidden.size() + "), nearest first", hiddenRows(hidden, candidates, from,
			labelsNow(), progress), HIDDEN_LIST);
	}

	/**
	 * The rows of "Hidden icons": a line on what a click does, then each hidden icon found among {@code candidates},
	 * nearest {@code from} first, and how many hidden icons are not found yet (their places' icons not loaded).
	 */
	static List<SideList.Row> hiddenRows(Set<String> hidden, List<MapSpot> candidates, WorldPoint from,
		List<MapLabels.Label> labels, Progress progress)
	{
		java.util.Map<String, MapSpot> found = new java.util.LinkedHashMap<>();
		for (MapSpot spot : candidates)
		{
			if (hidden.contains(spot.getKey()))
			{
				found.putIfAbsent(spot.getKey(), spot);
			}
		}
		List<SideList.Row> rows = new ArrayList<>();
		for (MapSpot spot : found.values())
		{
			rows.add(hiddenRow(MapIcons.name(spot, progress), point(spot), from, labels, HIDDEN_LIST));
		}
		for (String key : hidden)
		{
			// another plugin's hidden marker ("p...") is no icon to find: its key holds its name and its tile (owner,
			// 2026-12-01: "on the list it shows as 1 but doesn't show a location for it"), listed where the map draws it
			int at = key.lastIndexOf('@');
			WorldPoint tile = key.startsWith("p")
				? Prifddinas.toSurface(MapSearch.tile(key.substring(at + 1).replace(',', ' '))) : null;
			if (tile != null)
			{
				// a click on its row unhides it: it may have moved or gone, and then has no menu to unhide it from
				// (the CI audit, 2026-12-01)
				rows.add(hiddenRow(key.substring(1, at), tile, from, labels, key));
			}
		}
		rows.sort(java.util.Comparator.comparingInt(row -> SearchSpots.distance(row.getPoint(), from)));
		int notFound = hidden.size() - rows.size();
		rows.add(0, note(hidden.isEmpty() ? "None. Right-click an icon and choose Hide to hide it."
			: "Click one to go there: it shows faded (unless Icons is off or its kind is unticked in Filters)."
				+ " Right-click it and choose Unhide. A click on another plugin's marker unhides it."));
		if (notFound > 0)
		{
			rows.add(note(notFound + " more not found yet: they are listed as the map finds their places' icons."));
		}
		return rows;
	}

	private static SideList.Row hiddenRow(String name, WorldPoint at, WorldPoint from, List<MapLabels.Label> labels,
		Object target)
	{
		return new SideList.Row(name, tilesAway(at, from), SearchSpots.name(at, labels), null, at, target);
	}

	private static WorldPoint point(MapSpot spot)
	{
		return new WorldPoint(spot.getX(), spot.getY(), spot.getPlane());
	}

	/** The tile at the middle of the map as it is shown now. */
	private WorldPoint center()
	{
		MapViewport.View view = viewport().view(2, 2);
		return new WorldPoint((int) view.worldX(1), (int) view.worldY(1), plane);
	}

	private List<MapLabels.Label> labelsNow()
	{
		MapLabels names = labels;
		return names == null ? Collections.emptyList() : names.all();
	}

	/** True while a search box has the keys: the search bar's, or the open Filters list's. */
	boolean typing()
	{
		return editor.isOpen() || search.isFocused() || filtersOpen();
	}

	/** A key typed while {@link #typing}: into the search bar, else the Filters list's search box. */
	void type(char c)
	{
		Caret.typed();
		if (Character.isISOControl(c))
		{
			return;
		}
		if (editor.isOpen())
		{
			editor.type(c);
		}
		else if (search.isFocused())
		{
			search.type(c, searchIndex(), here());
		}
		else
		{
			typeFilters(c);
		}
	}

	/** A key pressed while {@link #typing}: Backspace, and in the search bar Up, Down and Enter to pick a result. */
	void typingKey(int keyCode)
	{
		Caret.typed();
		if (editor.isOpen())
		{
			if (keyCode == KeyEvent.VK_BACK_SPACE)
			{
				editor.backspace();
			}
			else if (keyCode == KeyEvent.VK_ENTER)
			{
				finishMarker();
			}
			return;
		}
		if (!search.isFocused())
		{
			if (keyCode == KeyEvent.VK_BACK_SPACE)
			{
				backspaceFilters();
			}
			return;
		}
		switch (keyCode)
		{
			case KeyEvent.VK_BACK_SPACE:
				search.backspace(searchIndex(), here());
				break;
			case KeyEvent.VK_UP:
				search.move(-1);
				break;
			case KeyEvent.VK_DOWN:
				search.move(1);
				break;
			case KeyEvent.VK_ENTER:
				choose(search.chosen());
				break;
			default:
				break;
		}
	}

	/**
	 * A left press while a transport's places are listed: a place moves the map there, the close box closes the list
	 * and the lines. True when the press was on the list.
	 */
	private boolean pressSideList(int x, int y, int width, int height, boolean window)
	{
		if (!sideList.isOpen())
		{
			return false;
		}
		SideList.Layout layout = sideList.layout(MapPainter.buttons(width, height, window));
		SideList.Hit hit = sideList.hitAt(x, y, layout);
		if (hit.getIndex() == SideList.Hit.OUTSIDE)
		{
			return false;
		}
		if (hit.getIndex() == SideList.Hit.CLOSE)
		{
			selection = null;
			showTransport(null);
		}
		else if (hit.getIndex() >= 0 || hit.getIndex() == SideList.Hit.FOOTER)
		{
			if (hit.getIndex() == SideList.Hit.FOOTER)
			{
				// a double press on "All spots" is not a press on the "Back" that takes its place
				long now = System.nanoTime();
				if (now - footerPressed < 500_000_000L)
				{
					return true;
				}
				footerPressed = now;
			}
			SideList.Row row = hit.getRow();
			if (row.getPoint() != null)
			{
				selection = null;
				// a hidden icon is to be unhidden: close enough in for it to be drawn, a monster or ground item too
				goTo(row.getPoint(), row.getTarget() == HIDDEN_LIST || row.getTarget() instanceof String
					? Math.max(SpawnMarks.ZOOM, MapIcons.ICON_ZOOM) : 0);
			}
			if (row.getTarget() instanceof Shops.Shop)
			{
				showShop((Shops.Shop) row.getTarget());
			}

			else if (row.getTarget() instanceof SpawnMarks.Mark)
			{
				showAllSpots((SpawnMarks.Mark) row.getTarget());
			}
			else if (row.getTarget() == BACK && back != null)
			{
				back.run();
			}
			else if (row.getTarget() instanceof MonsterInfo.WikiPage)
			{
				LinkBrowser.browse(((MonsterInfo.WikiPage) row.getTarget()).getUrl());
			}
			else if (row.getTarget() instanceof String)
			{
				// another plugin's hidden marker, by its key
				setHidden((String) row.getTarget(), false);
			}
			else if (row.getTarget() == HIDDEN_LIST)
			{
				// to unhide it, it must show: hidden icons shown (and close enough in, above)
				if (!settings.isShowHidden())
				{
					setSwitch(AdvancedMapConfig.SHOW_HIDDEN, true);
				}
			}
		}
		return true;
	}

	private boolean pressFilters(int x, int y, int width, int height, boolean window)
	{
		MapFilters list = filters;
		if (list == null || !list.isOpen())
		{
			return false;
		}
		java.awt.Rectangle button = MapPainter.buttons(width, height, window).get(MapPainter.Button.FILTERS);
		List<MapFilters.Entry> entries = list.entries(progress);
		MapFilters.Hit hit = list.hitAt(x, y, MapFilters.layout(button, height), entries);
		switch (hit.getPart())
		{
			case OUTSIDE:
				if (!button.contains(x, y))
				{
					list.setOpen(false);
				}
				return false;
			case ALL_ON:
				for (IconGroup group : IconGroup.values())
				{
					configManager.setConfiguration(AdvancedMapConfig.GROUP, group.key, true);
				}
				configManager.setConfiguration(AdvancedMapConfig.GROUP, AdvancedMapConfig.HIDDEN_TYPES, "");
				break;
			case ALL_OFF:
				for (IconGroup group : IconGroup.values())
				{
					configManager.setConfiguration(AdvancedMapConfig.GROUP, group.key, false);
				}
				break;
			case MULTI_COMBAT:
				// the painter follows the setting's change, as it did from the settings panel
				configManager.setConfiguration(AdvancedMapConfig.GROUP, AdvancedMapConfig.MULTI_COMBAT,
					!config.multiCombat());
				break;
			case SHOW_HIDDEN:
				configManager.setConfiguration(AdvancedMapConfig.GROUP, AdvancedMapConfig.SHOW_HIDDEN,
					!settings.isShowHidden());
				break;
			case MONSTERS:
				setSwitch(AdvancedMapConfig.MONSTER_SPAWNS, !settings.isMonsterSpawns());
				break;
			case ITEMS:
				setSwitch(AdvancedMapConfig.ITEM_SPAWNS, !settings.isItemSpawns());
				break;
			case SLAYER:
				setSwitch(AdvancedMapConfig.SLAYER_SHOWN, !settings.isSlayerShown());
				clientThread.invokeLater(this::showSlayerTask);
				break;
			case ENTRY:
				toggle(hit.getEntry());
				break;
			default:
				break;
		}
		settings = readSettings();
		return true;
	}

	/**
	 * Turns a group or kind on or off. A group turned on shows all its kinds again; a kind turned on while its group is
	 * off turns the group on with only that kind.
	 */
	private void toggle(MapFilters.Entry entry)
	{
		IconGroup group = entry.getGroup();
		java.util.Set<String> hidden = new java.util.LinkedHashSet<>(settings.getHiddenTypes());
		if (entry.isGroup())
		{
			boolean on = !settings.shows(group);
			if (on)
			{
				hidden.removeIf(key -> MapSettings.groupOf(key) == group);
			}
			configManager.setConfiguration(AdvancedMapConfig.GROUP, group.key, on);
		}
		else if (!settings.shows(group))
		{
			hidden.addAll(filters.keysOf(group));
			hidden.remove(entry.getKey());
			configManager.setConfiguration(AdvancedMapConfig.GROUP, group.key, true);
		}
		else if (!hidden.remove(entry.getKey()))
		{
			hidden.add(entry.getKey());
		}
		configManager.setConfiguration(AdvancedMapConfig.GROUP, AdvancedMapConfig.HIDDEN_TYPES,
			String.join(MapSettings.SEPARATOR, hidden));
	}

	/** The mouse wheel over the Filters list or a transport's places scrolls it. True when it did. */
	boolean wheelPanels(int x, int y, double notches, int width, int height, boolean window)
	{
		if (menu.isOpen())
		{
			MapMenu.Layout open = menu.layout(MapPainter.buttons(width, height, window), width, height);
			if (open.getContent() != null && open.getContent().contains(x, y))
			{
				menu.scroll(notches, open);
				return true;
			}
			if (open.getMenu().contains(x, y))
			{
				return true;
			}
		}
		if (editor.isOpen()
			&& MarkerEditor.layout(MapPainter.buttons(width, height, window)).getPanel().contains(x, y))
		{
			// the marker box does not scroll, and the map under it does not zoom
			return true;
		}
		if (search.isScopesOpen()
			&& search.layout(MapPainter.buttons(width, height, window), width).getResults().contains(x, y))
		{
			// the "Search in" list does not scroll, and the map under it does not zoom
			return true;
		}
		if (!search.results().isEmpty())
		{
			// the search's results scroll under the mouse
			MapSearch.Layout found = search.layout(MapPainter.buttons(width, height, window), width);
			if (found.getResults().contains(x, y))
			{
				search.scroll(notches);
				return true;
			}
		}
		if (sideList.isOpen() && !editor.isOpen())
		{
			SideList.Layout places = sideList.layout(MapPainter.buttons(width, height, window));
			if (places.getPanel().contains(x, y))
			{
				sideList.scroll(notches, places);
				return true;
			}
		}
		MapFilters list = filters;
		java.awt.Rectangle button = MapPainter.buttons(width, height, window).get(MapPainter.Button.FILTERS);
		MapFilters.Layout layout = MapFilters.layout(button, height);
		if (list != null && list.isOpen() && layout.getPanel().contains(x, y))
		{
			list.scroll(notches, layout, list.entries(progress).size());
			return true;
		}
		// the wheel is the map's: it zooms, and the ring goes as it does on a drag (owner, 2026-11-30: "Remove on
		// zoom")
		unring();
		return false;
	}

	/** A key typed while the Filters list is open: into its search box. */
	private void typeFilters(char c)
	{
		MapFilters list = filters;
		if (list != null && !Character.isISOControl(c))
		{
			list.type(c);
		}
	}

	private void backspaceFilters()
	{
		MapFilters list = filters;
		if (list != null)
		{
			list.backspace();
		}
	}

	private MapIcons.Shown iconAt(int x, int y, int width, int height)
	{
		MapIcons current = icons;
		if (current == null)
		{
			// the plugin is stopping; the window may still pass on a click
			return null;
		}
		List<MapIcons.Shown> shown = current.visible(viewport().view(width, height), area, plane, settings, progress);
		return MapIcons.at(shown, x, y);
	}

	/**
	 * Moves the map back to the player, on whichever map they are, and keeps it on them as they move ({@link #follow})
	 * until the map is dragged or sent somewhere else.
	 */
	void locate()
	{
		if (player == null)
		{
			return;
		}
		setFollowing(true);
		follow();
	}

	/** While following: the map on the player, on their map and floor. Each frame; also on the locate button. */
	private void follow()
	{
		WorldPoint at = player;
		if (!following || at == null)
		{
			return;
		}
		area = MapArea.of(at.getY());
		plane = at.getPlane();
		viewports.get(area).centerOn(at.getX(), at.getY());
	}

	/** A searched or linked tile's ring stays only until the map is moved, zoomed or closed. */
	private void unring()
	{
		MapMessages layers = messages;
		if (layers != null)
		{
			layers.remove(TILE_LAYER);
		}
	}

	/** Starts or stops the map following the player; dragging the map or going somewhere stops it. */
	void setFollowing(boolean on)
	{
		following = on;
		// stopped by a drag or a jump: the map was moved off the player, and opens there again
		moved = !on;
		unring();
		MapPainter drawing = painter;
		if (drawing != null)
		{
			drawing.setFollowing(on);
		}
	}

	private void setHidden(String icon, boolean hide)
	{
		String key = AdvancedMapConfig.HIDDEN_PREFIX + icon;
		if (hide)
		{
			configManager.setConfiguration(AdvancedMapConfig.GROUP, key, true);
		}
		else
		{
			configManager.unsetConfiguration(AdvancedMapConfig.GROUP, key);
		}
		// the settings are read again, and the Hidden icons list made again, by onConfigChanged for the change
	}

	private void setSwitch(String key, boolean on)
	{
		configManager.setConfiguration(AdvancedMapConfig.GROUP, key, on);
		settings = readSettings();
	}

	/** Which map is shown: the surface or underground. */
	MapArea area()
	{
		return area;
	}

	/** The view of the map that is shown. */
	MapViewport viewport()
	{
		return viewports.get(area);
	}

	/** Switches between the surface and underground maps; each keeps its own place and zoom. */
	void switchArea()
	{
		area = area.other();
	}

	void toggleMap()
	{
		if (windowOpen)
		{
			SwingUtilities.invokeLater(() ->
			{
				if (window != null && window.isMinimized())
				{
					showWindow();
				}
				else
				{
					closeMap();
				}
			});
			return;
		}
		if (mapOpen)
		{
			closeMap();
		}
		else
		{
			openMap(null, null);
		}
	}

	/**
	 * Where an opening looks: a place to show, else the player. But a map that was moved off the player (dragged, sent
	 * to a search result, another floor) opens where it was left, until the locate button takes it back to them
	 * (owner, 2026-11-12, issue #3: "retain its last known position upon closing"). Not with "Open where you left it"
	 * off ({@code whereLeft}): then every opening without a place to show is on the player (owner, 2026-11-15).
	 */
	void lookAt(WorldPoint at, boolean whereLeft)
	{
		if (at != null)
		{
			// a place to show (another plugin's, a search's): following the player would move straight off it
			setFollowing(false);
		}
		else if (moved && whereLeft)
		{
			return;
		}
		WorldPoint center = at != null ? at : player != null ? player : LUMBRIDGE;
		area = MapArea.of(center.getY());
		plane = center.getPlane();
		viewports.get(area).centerOn(center.getX(), center.getY());
	}

	/** Opens the map on a point, or on the player when {@code at} is null; at a zoom, or the last one. */
	void openMap(WorldPoint at, Double zoom)
	{
		// markers another client (another account) added, changed or removed since
		ExecutorService files = markerFiles;
		if (files != null && !isOpen())
		{
			files.execute(this::reloadMarkers);
		}
		clientThread.invokeLater(() ->
		{
			if (!started || reader == null)
			{
				// stopped since the key or the orb asked: what the map needs is gone
				return;
			}
			player = Prifddinas.toSurface(currentPlayerLocation());
			readProgress();
			// and again on the next tick: a map opened in the tick right after a login read the account before its
			// levels and quests had come
			progressDue = true;
			listRegions();
			loadLabels();
			lookAt(at, config.openWhereLeft());
			MapViewport viewport = viewports.get(area);
			if (zoom != null)
			{
				viewport.setZoom(zoom);
			}
			boolean wasOpen = mapOpen || windowOpen;
			boolean inWindow = opensInWindow(windowOpen, config.popOut(), inGame(client.getGameState()));
			showIn(inWindow);
			if (inWindow)
			{
				SwingUtilities.invokeLater(this::showWindow);
			}
			if (!wasOpen)
			{
				postState(true);
				popUp();
			}
		});
	}

	/**
	 * Whether the map opens (or is shown again) in its window rather than over the game: when it is already in its
	 * window (opened on the login screen, say, and asked for again after logging in: never both at once, since the
	 * two paint with one painter and would both take the keys), when the setting says so, and on the login screen,
	 * where RuneLite draws no overlay.
	 */
	static boolean opensInWindow(boolean windowOpen, boolean popOut, boolean loggedIn)
	{
		return windowOpen || popOut || !loggedIn;
	}

	/**
	 * Shows the map in its window or in the box over the game, never both: a box open when the window is asked for
	 * (the pop-out setting turned on meanwhile, then the orb or another plugin's message) closes as the window opens,
	 * as it does for the pop-out button.
	 */
	void showIn(boolean window)
	{
		mapOpen = !window;
		windowOpen = window;
	}

	boolean isWindowOpen()
	{
		return windowOpen;
	}

	/**
	 * Lists the regions the game has, once, so the map knows empty space at once; the preparer lists them too, but only
	 * from ten seconds after launch.
	 */
	private void listRegions()
	{
		RegionImages current = images;
		ClientMapSource from = source;
		if (regionsListing || current == null || current.knowsRegionsInGame())
		{
			return;
		}
		regionsListing = true;
		executor.execute(() ->
		{
			try
			{
				current.setRegionsInGame(from.regionIds());
			}
			catch (RuntimeException e)
			{
				log.debug("could not list the game's regions", e);
			}
			finally
			{
				regionsListing = false;
			}
		});
	}

	/** The game's item pictures on a disc, for the teleports whose icon is an item's: by item id, once loaded. */
	private final Map<Integer, BufferedImage> itemDiscs = new ConcurrentHashMap<>();
	private final Set<Integer> itemDiscsAsked = ConcurrentHashMap.newKeySet();

	/** An item's picture on a disc, or null while the client loads it (asked once; drawn on a later paint). */
	private BufferedImage itemDisc(int itemId)
	{
		BufferedImage disc = itemDiscs.get(itemId);
		if (disc == null && itemDiscsAsked.add(itemId))
		{
			net.runelite.client.util.AsyncBufferedImage item = itemManager.getImage(itemId);
			item.onLoaded(() ->
			{
				// a picture that arrives after the plugin stopped is not kept
				if (started)
				{
					itemDiscs.put(itemId, MapIcons.onDisc(item));
				}
			});
		}
		return disc;
	}

	/** The game's item pictures cut to the item, for ground items' spawns: by item id, once loaded. */
	private final Map<Integer, BufferedImage> itemPictures = new ConcurrentHashMap<>();

	/** An item's picture for its spawns, or null while the client loads it (asked once, as {@link #itemDisc}). */
	private BufferedImage itemPicture(int itemId)
	{
		BufferedImage picture = itemPictures.get(itemId);
		if (picture == null && itemDiscsAsked.add(~itemId))
		{
			net.runelite.client.util.AsyncBufferedImage item = itemManager.getImage(itemId);
			item.onLoaded(() ->
			{
				if (started)
				{
					itemPictures.put(itemId, SpawnMarks.trim(item));
				}
			});
		}
		return picture;
	}

	/** Reads the place names in the background, once; again next time if the client had no world map data yet. */
	/** Whether this run has the map links: until then each opening asks for them again. */
	private volatile boolean linksRead;

	private void loadLabels()
	{
		if (labelsLoading || !labels.all().isEmpty() && filters.hasCategories() && linksRead)
		{
			return;
		}
		labelsLoading = true;
		ClientMapSource from = source;
		MapLabels into = labels;
		MapFilters list = filters;
		MapIcons pictures = icons;
		executor.execute(() ->
		{
			try
			{
				Map<Integer, Integer> categories = from.categoryIcons();
				categories.values().forEach(areaId -> pictures.addSprite(areaId, from.areaIcon(areaId)));
				// the minigame teleports' icon
				pictures.setMinigameArea(categories.getOrDefault(IconGroup.MINIGAME, -1));
				// the icons added where the game's map has none take their kinds' pictures from these
				pictures.setKindAreas(categories);
				list.setCategoryIcons(categories);
				// all read before any is kept: a part still downloading throws, and the next opening reads it all again
				var names = from.labels();
				var maps = from.gameMaps();
				var pieces = from.mapPieces();
				into.set(names);
				SailingDocks.place(into.all());
				gameMaps = maps;
				MapPainter drawing = painter;
				if (drawing != null)
				{
					drawing.setDungeonMaps(pieces);
				}
				// the links apart: a link script still downloading, or gone after a game update, must not cost the
				// names; they are read again at a later opening
				try
				{
					var links = from.mapLinks();
					if (drawing != null)
					{
						drawing.setMapLinks(links);
					}
					linksRead = true;
				}
				catch (CacheNotReadyException e)
				{
					log.debug("the map links are not there yet");
				}
			}
			catch (RuntimeException e)
			{
				log.debug("could not read the place names", e);
			}
			finally
			{
				labelsLoading = false;
			}
		});
	}

	/** Closes the map, over the game or in its window. */
	void closeMap()
	{
		if (windowOpen)
		{
			SwingUtilities.invokeLater(() ->
			{
				if (window != null)
				{
					window.dispose();
				}
			});
			return;
		}
		if (!mapOpen)
		{
			return;
		}
		mapOpen = false;
		closed();
	}

	/** Moves the map from over the game into its own window, and keeps it there next time (the setting). */
	void popOut()
	{
		configManager.setConfiguration(AdvancedMapConfig.GROUP, "popOut", true);
		// closed over the game first: the overlay and the window paint with one painter, never both at once. A
		// paint of the overlay already under way on the client thread ends before the client thread runs this, and
		// the window's first paint comes after that
		mapOpen = false;
		windowOpen = true;
		clientThread.invokeLater(() -> SwingUtilities.invokeLater(this::showWindow));
	}

	/** Moves the map from its window back over the game, and keeps it there next time. Swing thread. */
	void dock()
	{
		configManager.setConfiguration(AdvancedMapConfig.GROUP, "popOut", false);
		if (!inGame(gameState))
		{
			// on the login screen nothing is drawn over the game: the window stays, and the next opening in the game
			// is over it. Docked there, the map was open and unseen until the login (the stress test, 2026-11-15)
			return;
		}
		MapWindow open = window;
		window = null;
		windowOpen = false;
		mapOpen = true;
		if (open != null)
		{
			open.dispose();
		}
	}

	/** Swing thread. */
	private void showWindow()
	{
		if (!windowOpen || painter == null)
		{
			return;
		}
		if (window != null && window.isMinimized())
		{
			// the Plugin Hub allows no window manipulation, so a minimized window is not brought back up: it closes
			// and a new one opens in its place, where it was
			MapWindow minimized = window;
			window = null;
			minimized.dispose();
		}
		if (window == null)
		{
			window = new MapWindow(this, painter, this::windowClosed, config.windowBounds(),
				bounds -> configManager.setConfiguration(AdvancedMapConfig.GROUP, AdvancedMapConfig.WINDOW_BOUNDS, bounds));
		}
		window.setVisible(true);
	}

	/** The player closed the window (or the map was closed). Swing thread. */
	private void windowClosed(MapWindow closedWindow)
	{
		if (closedWindow != window)
		{
			// moved back over the game, or replaced
			return;
		}
		window = null;
		windowOpen = false;
		closed();
	}

	private void closed()
	{
		closeMenuLists();
		giveKeysBack();
		unring();
		// a window closed with the button down never sees the release: hover boxes and tips would stay off
		setDragging(false);
		RegionImages current = images;
		if (current != null)
		{
			current.trim();
		}
		clientThread.invokeLater(() -> postState(false));
	}

	/**
	 * Where the player is in the world. Aboard a boat the player stands in the boat's own small world (its deck, which
	 * the map would show as a few planks in open sea): the spot is moved through the boat to where it sails.
	 */
	WorldPoint currentPlayerLocation()
	{
		Player local = client.getLocalPlayer();
		LocalPoint at = local == null ? null : local.getLocalLocation();
		if (at == null)
		{
			return null;
		}
		WorldView view = local.getWorldView();
		if (view != null && !view.isTopLevel())
		{
			WorldView top = client.getTopLevelWorldView();
			WorldEntity boat = top == null ? null : top.worldEntities().byIndex(view.getId());
			at = boat == null ? null : boat.transformToMainWorld(at);
			if (at == null)
			{
				return null;
			}
		}
		return WorldPoint.fromLocalInstance(client, at);
	}

	private void postState(boolean open)
	{
		eventBus.post(new PluginMessage(MapMessages.NAMESPACE, "state", Collections.<String, Object>singletonMap("open", open)));
	}
}

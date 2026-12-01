/*
 * SPDX-License-Identifier: BSD-2-Clause
 * Copyright (c) 2026, Brettgod1355 <github.com/Brettgod1355>
 * See LICENSE for redistribution conditions and disclaimer.
 */
package com.advancedmap;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.runelite.api.coords.WorldPoint;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** The plugin's own state between opens and closes, on an instance with nothing injected. */
public class PluginStateTest
{
	@Test
	public void closingGivesTheKeysBackWhateverWasOpen()
	{
		AdvancedMapPlugin plugin = new AdvancedMapPlugin();
		plugin.filters().setOpen(true);
		assertTrue("the Filters list takes the keys", plugin.typing());
		plugin.giveKeysBack();
		assertFalse("closed with the map: keys to the game on the next open", plugin.typing());
		assertFalse(plugin.filters().isOpen());

		plugin.search().setFocused(true);
		plugin.editor().create(new WorldPoint(3222, 3218, 0));
		assertTrue(plugin.typing());
		plugin.giveKeysBack();
		assertFalse(plugin.typing());
		assertFalse(plugin.editor().isOpen());
		assertFalse(plugin.search().isFocused());
	}

	@Test
	public void aMapAlreadyInItsWindowIsShownThereAgainNeverOverTheGameAsWell()
	{
		// opened on the login screen (so in the window), then asked for again after logging in by the orb or another
		// plugin: the window stays the one map; two maps painted by one painter from two threads is what AM-26 rules out
		assertTrue(AdvancedMapPlugin.opensInWindow(true, false, true));
		assertTrue(AdvancedMapPlugin.opensInWindow(false, true, true));
		assertTrue("no overlay is drawn on the login screen", AdvancedMapPlugin.opensInWindow(false, false, false));
		assertFalse(AdvancedMapPlugin.opensInWindow(false, false, true));
		// and the other way: the box open, "Pop out" ticked meanwhile, the orb clicked: the window replaces the box
		AdvancedMapPlugin plugin = new AdvancedMapPlugin();
		plugin.showIn(false);
		assertTrue(plugin.isMapOpen());
		assertFalse(plugin.isWindowOpen());
		plugin.showIn(true);
		assertFalse("never both at once", plugin.isMapOpen());
		assertTrue(plugin.isWindowOpen());
	}

	@Test
	public void followingIsOnlyEverSetThroughSetFollowingSoThePainterAgrees() throws IOException
	{
		// the painter draws the locate button lit from its own copy of the flag: a bare write to the plugin's left the
		// button lit after another plugin opened the map on a point
		String source = new String(Files.readAllBytes(Paths.get("src", "main", "java", "com", "advancedmap",
			"AdvancedMapPlugin.java")), StandardCharsets.UTF_8);
		Matcher writes = Pattern.compile("\\bfollowing = ").matcher(source);
		int count = 0;
		while (writes.find())
		{
			count++;
		}
		assertEquals("one in startUp, before the painter exists, and the one in setFollowing", 2, count);
	}

	@Test
	public void clearRouteTakesTheMapsOwnCopyOfTheRouteOffAtOnce() throws IOException
	{
		// "Clear route" only told Shortest Path: the line stayed on the map until Shortest Path was next asked what it
		// shows, up to three game ticks later. The entry needs the injected event bus, so the source is read
		String source = new String(Files.readAllBytes(Paths.get("src", "main", "java", "com", "advancedmap",
			"AdvancedMapPlugin.java")), StandardCharsets.UTF_8);
		int from = source.indexOf("private void clearRoute()");
		String method = source.substring(from, source.indexOf("\n\t}\n", from));
		assertTrue(method, method.contains("route.clear(layers)"));
	}

	@Test
	public void aStartForgetsTheListSelectionAndSearchOfBeforeTheStop()
	{
		// RuneLite keeps the plugin object: a fairy ring's list, a selected marker and a typed search survived a stop,
		// while the lines and marks they went with did not
		AdvancedMapPlugin plugin = new AdvancedMapPlugin();
		plugin.sideList().open("Fairy ring", java.util.Collections.singletonList(
			new SideList.Row("AIQ", null, null, null, new WorldPoint(2996, 3114, 0), null)), "ring");
		plugin.pins().select(new MapPins.Pin(new WorldPoint(3222, 3218, 0), null, null, "Home", "Your marker", null,
			false, null));
		plugin.search().type('v', java.util.Collections.emptyList(), null);
		assertTrue(plugin.sideListOpen());
		assertEquals("v", plugin.search().query());
		plugin.forgetWhatWasShown();
		assertFalse(plugin.sideListOpen());
		assertEquals("", plugin.search().query());
		assertTrue(plugin.pins().selected() == null);
	}

	@Test
	public void theLinesInTheSearchBoxOpenTheSearchInListAndEscapeClosesItFirst()
	{
		AdvancedMapPlugin plugin = new AdvancedMapPlugin();
		java.awt.Rectangle lines = plugin.search().layout(MapPainter.buttons(1200, 800, false), 1200).getScopes();
		assertTrue(plugin.pressPanels(lines.x + 4, lines.y + 4, 1200, 800, false));
		assertTrue(plugin.search().isScopesOpen());
		assertTrue("the bar keeps the keys while the list is open", plugin.typing());
		plugin.escape();
		assertFalse("Escape closes the list first", plugin.search().isScopesOpen());
		assertTrue(plugin.search().isFocused());
		plugin.escape();
		assertFalse(plugin.search().isFocused());
		// the wheel over the open list neither scrolls it nor zooms the map under it
		plugin.pressPanels(lines.x + 4, lines.y + 4, 1200, 800, false);
		java.awt.Rectangle list = plugin.search().layout(MapPainter.buttons(1200, 800, false), 1200).getResults();
		assertTrue(plugin.wheelPanels(list.x + 10, list.y + 10, 1, 1200, 800, false));
		plugin.escape();
		// a click on the lines again closes it
		plugin.pressPanels(lines.x + 4, lines.y + 4, 1200, 800, false);
		plugin.pressPanels(lines.x + 4, lines.y + 4, 1200, 800, false);
		assertFalse(plugin.search().isScopesOpen());
	}

	@Test
	public void theWheelOverTheMarkerBoxIsNotTheMapsUnderIt()
	{
		// a press on the box was the box's already; the wheel over it zoomed the map hidden under it
		for (boolean window : new boolean[]{false, true})
		{
			AdvancedMapPlugin plugin = new AdvancedMapPlugin();
			java.awt.Rectangle box = MarkerEditor.layout(MapPainter.buttons(1200, 800, window)).getPanel();
			assertFalse("closed: the map's", plugin.wheelPanels(box.x + 20, box.y + 40, 1, 1200, 800, window));
			plugin.editor().create(new WorldPoint(3222, 3218, 0));
			assertTrue("open: the box's", plugin.wheelPanels(box.x + 20, box.y + 40, 1, 1200, 800, window));
			assertFalse("beside it: the map's", plugin.wheelPanels(box.x - 30, box.y + 40, 1, 1200, 800, window));
			// "Your markers" open behind the box is not drawn while the box is: below the box the map still zooms
			java.util.List<SideList.Row> rows = new java.util.ArrayList<>();
			for (int i = 0; i < 60; i++)
			{
				rows.add(new SideList.Row("Row " + i, null, null, null, new WorldPoint(3000 + i, 3000, 0), null));
			}
			plugin.sideList().open("Your markers", rows, AdvancedMapPlugin.MARKERS_LIST);
			assertTrue(plugin.wheelPanels(box.x + 20, box.y + 40, 1, 1200, 800, window));
			assertFalse(plugin.wheelPanels(box.x + 20, box.y + box.height + 30, 1, 1200, 800, window));
			plugin.editor().close();
			assertTrue("the list's again", plugin.wheelPanels(box.x + 20, box.y + box.height + 30, 1, 1200, 800, window));
		}
	}

	@Test
	public void theMenuOpensFromItsButtonAndEscapeClosesItsPageThenTheMenu()
	{
		AdvancedMapPlugin plugin = new AdvancedMapPlugin();
		plugin.search().setFocused(true);
		plugin.pressButton(MapPainter.Button.MENU, false, 1, 1);
		assertTrue(plugin.menu().isOpen());
		assertFalse("the search gives the keys up for the menu", plugin.search().isFocused());
		assertTrue("Escape goes to the map while it is open", plugin.sideListOpen());
		java.util.Map<MapPainter.Button, java.awt.Rectangle> buttons = MapPainter.buttons(1200, 800, false);
		MapMenu.Layout closed = MapMenu.layout(buttons, 1200, 800, null);
		java.awt.Rectangle panel = closed.getMenu();
		// "Build the map again" opens its page; Cancel closes the page and keeps the menu
		assertTrue(plugin.pressPanels(panel.x + 20, panel.y + 8 + MapMenu.Page.REDRAW.ordinal() * MapMenu.ROW + 5,
			1200, 800, false));
		assertEquals(MapMenu.Page.REDRAW, plugin.menu().page());
		MapMenu.Layout open = plugin.menu().layout(buttons, 1200, 800);
		assertTrue(plugin.pressPanels(open.getButton2().x + 3, open.getButton2().y + 3, 1200, 800, false));
		assertNull(plugin.menu().page());
		assertTrue(plugin.menu().isOpen());
		// a press on the page is the page's; the wheel over it is too
		plugin.menu().setPage(MapMenu.Page.HELP);
		assertTrue(plugin.pressPanels(open.getContent().x + 50, open.getContent().y + 100, 1200, 800, false));
		assertTrue(plugin.wheelPanels(open.getContent().x + 50, open.getContent().y + 100, 1, 1200, 800, false));
		// the X in the page's corner closes the page and keeps the menu, as Escape does (owner, 2026-12-01: "a little
		// X at the top right of each of the menu options to close")
		java.awt.Rectangle x = MapMenu.close(plugin.menu().layout(buttons, 1200, 800).getContent());
		assertEquals(MapMenu.Part.CLOSE, plugin.menu().hitAt(x.x + 8, x.y + 8, plugin.menu().layout(buttons, 1200, 800))
			.getPart());
		assertTrue(plugin.pressPanels(x.x + 8, x.y + 8, 1200, 800, false));
		assertNull("the X closes the page", plugin.menu().page());
		assertTrue(plugin.menu().isOpen());
		// a page that popped up by itself takes the menu with it
		plugin.menu().popUp(MapMenu.Page.WHATS_NEW);
		x = MapMenu.close(plugin.menu().layout(buttons, 1200, 800).getContent());
		assertTrue(plugin.pressPanels(x.x + 8, x.y + 8, 1200, 800, false));
		assertFalse(plugin.menu().isOpen());
		plugin.pressButton(MapPainter.Button.MENU, false, 1, 1);
		plugin.menu().setPage(MapMenu.Page.HELP);
		plugin.escape();
		assertNull("Escape closes the page first", plugin.menu().page());
		assertTrue(plugin.menu().isOpen());
		plugin.escape();
		assertFalse("then the menu", plugin.menu().isOpen());
		// a press on the map beside the menu closes it and goes on to the map
		plugin.pressButton(MapPainter.Button.MENU, false, 1, 1);
		assertFalse(plugin.pressPanels(1000, 700, 1200, 800, false));
		assertFalse(plugin.menu().isOpen());
		// closing the map closes the menu
		plugin.pressButton(MapPainter.Button.MENU, false, 1, 1);
		plugin.giveKeysBack();
		assertFalse(plugin.menu().isOpen());
		// a page that opened by itself goes with one Escape, menu and all
		plugin.menu().popUp(MapMenu.Page.WHATS_NEW);
		plugin.escape();
		assertFalse(plugin.menu().isOpen());
	}

	@Test
	public void theMenusListsCloseWithTheMapAndOtherListsStay()
	{
		AdvancedMapPlugin plugin = new AdvancedMapPlugin();
		java.util.List<SideList.Row> rows = java.util.Collections.singletonList(
			new SideList.Row("Bank stash", "12 tiles", null, null, null, null));
		for (Object list : new Object[]{AdvancedMapPlugin.MARKERS_LIST, AdvancedMapPlugin.HIDDEN_LIST})
		{
			plugin.sideList().open("Your markers", rows, list);
			plugin.closeMenuLists();
			assertFalse("made for the account and settings of then", plugin.sideList().isOpen());
		}
		// a shop's stock or a search's results stay, as before
		Object shop = new Object();
		plugin.sideList().open("General store", rows, shop);
		plugin.closeMenuLists();
		assertTrue(plugin.sideList().isOpen());
	}

	@Test
	public void aRightPressOnTheMenuOrItsPageOpensNoMenuUnderneath()
	{
		AdvancedMapPlugin plugin = new AdvancedMapPlugin();
		plugin.pressButton(MapPainter.Button.MENU, false, 1, 1);
		plugin.menu().setPage(MapMenu.Page.HELP);
		java.util.Map<MapPainter.Button, java.awt.Rectangle> buttons = MapPainter.buttons(1200, 800, false);
		MapMenu.Layout open = plugin.menu().layout(buttons, 1200, 800);
		java.awt.Rectangle page = open.getContent();
		plugin.rightClick(page.x + 50, page.y + 100, 1200, 800);
		assertNull("the page is the menu's: no tile menu beneath it", plugin.selection());
		plugin.rightClick(open.getMenu().x + 20, open.getMenu().y + 20, 1200, 800);
		assertNull(plugin.selection());
		assertTrue("and the menu stays as it was", plugin.menu().isOpen() && plugin.menu().page() == MapMenu.Page.HELP);
		// so does a button: the right press on it is not a press on the map under it
		java.awt.Rectangle lines = buttons.get(MapPainter.Button.MENU);
		plugin.rightClick(lines.x + 4, lines.y + 4, 1200, 800);
		assertNull(plugin.selection());
	}

	@Test
	public void aRightPressOnAListTheSearchOrTheFiltersOpensNoMenuUnderneath()
	{
		// the stress test, 2026-11-15: a right-click on a shop's list opened the menu of the tile hidden under it
		AdvancedMapPlugin plugin = new AdvancedMapPlugin();
		java.util.Map<MapPainter.Button, java.awt.Rectangle> buttons = MapPainter.buttons(1200, 800, false);
		plugin.sideList().open("General store", java.util.Collections.singletonList(
			new SideList.Row("Pot", "1 gp", null, null, null, null)), new Object());
		java.awt.Rectangle list = plugin.sideList().layout(buttons).getPanel();
		plugin.rightClick(list.x + 10, list.y + 10, 1200, 800);
		assertNull("the list is over the map there", plugin.selection());
		plugin.sideList().close();
		plugin.filters().setOpen(true);
		java.awt.Rectangle kinds = MapFilters.layout(buttons.get(MapPainter.Button.FILTERS), 800).getPanel();
		plugin.rightClick(kinds.x + 10, kinds.y + 10, 1200, 800);
		assertNull(plugin.selection());
		plugin.filters().setOpen(false);
		java.awt.Rectangle box = plugin.search().layout(buttons, 1200).getBox();
		plugin.rightClick(box.x + 5, box.y + 5, 1200, 800);
		assertNull("the search box", plugin.selection());
	}

	@Test
	public void aHopAReconnectAndALoginCountAsInTheGame()
	{
		// the stress test, 2026-11-15: the hotkey pressed during a world hop opened the map in its own window (and
		// every later opening went there); docked on the login screen, the map was open with nothing drawn
		for (net.runelite.api.GameState state : new net.runelite.api.GameState[]{
			net.runelite.api.GameState.LOGGED_IN, net.runelite.api.GameState.LOADING,
			net.runelite.api.GameState.HOPPING, net.runelite.api.GameState.CONNECTION_LOST,
			net.runelite.api.GameState.LOGGING_IN})
		{
			assertTrue(state.name(), AdvancedMapPlugin.inGame(state));
			assertFalse(state.name(), AdvancedMapPlugin.opensInWindow(false, false, AdvancedMapPlugin.inGame(state)));
		}
		for (net.runelite.api.GameState state : new net.runelite.api.GameState[]{
			net.runelite.api.GameState.LOGIN_SCREEN, net.runelite.api.GameState.LOGIN_SCREEN_AUTHENTICATOR,
			net.runelite.api.GameState.STARTING})
		{
			assertFalse(state.name(), AdvancedMapPlugin.inGame(state));
		}
	}

	@Test
	public void theStartReadsWhatThePaintUsedToAndAProfileBringsItsOwnBox() throws Exception
	{
		// wiring the stress test of 2026-11-15 asked for, which needs a client to run: read from the source
		String source = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(
			"src/main/java/com/advancedmap/AdvancedMapPlugin.java")), java.nio.charset.StandardCharsets.UTF_8)
			.replace("\r", "");
		String tables = source.substring(source.indexOf("private void loadTables()"));
		assertTrue("the teleports' pictures are read with the tables, off the paint",
			tables.substring(0, tables.indexOf("\n\t}\n")).contains("Teleport.values().forEach(Teleport::picture);"));
		String profile = source.substring(source.indexOf("public void onProfileChanged("));
		assertTrue("another profile's box is read", profile.substring(0, profile.indexOf("\n\t}\n")).contains("readBox();"));
		// the clue and quest entries are offered where the game opens a menu, the world map orb: on the minimap it
		// opens none, so they never showed there (owner, in game, 2026-11-28)
		String opened = source.substring(source.indexOf("public void onMenuOpened("));
		opened = opened.substring(0, opened.indexOf("\n\t}\n"));
		assertTrue(opened.contains("if (reader == null || !orb && !clue)") && !source.contains("onMinimap"));
		// "Build the map again" is this run's: RuneLite keeps the plugin object between a stop and a start, and a
		// later rebuild read "Building the map" with its floors counted twice (PR audit, 2026-11-28)
		String start = source.substring(source.indexOf("protected void startUp()"));
		assertTrue("a start forgets last run's deleted map",
			start.substring(0, start.indexOf("\n\t}\n")).contains("deleted = false;"));
		String dock = source.substring(source.indexOf("\tvoid dock()"));
		assertTrue("docking keeps the window on the login screen",
			dock.substring(0, dock.indexOf("\n\t}\n")).contains("if (!inGame(gameState))"));
	}

	@Test
	public void everyCluesWindowIsOneAndItsNeighboursAreNot()
	{
		// owner, 2026-11-28: a globe on the open clue that opens the map on its spot, "so it covers all clue
		// scrolls": the scroll of text and each of the 32 maps the game has an interface for
		int[] clues = {
			net.runelite.api.gameval.InterfaceID.TRAIL_CLUETEXT, net.runelite.api.gameval.InterfaceID.TRAIL_MAP01,
			net.runelite.api.gameval.InterfaceID.TRAIL_MAP02, net.runelite.api.gameval.InterfaceID.TRAIL_MAP03,
			net.runelite.api.gameval.InterfaceID.TRAIL_MAP04, net.runelite.api.gameval.InterfaceID.TRAIL_MAP05,
			net.runelite.api.gameval.InterfaceID.TRAIL_MAP06, net.runelite.api.gameval.InterfaceID.TRAIL_MAP07,
			net.runelite.api.gameval.InterfaceID.TRAIL_MAP08, net.runelite.api.gameval.InterfaceID.TRAIL_MAP09,
			net.runelite.api.gameval.InterfaceID.TRAIL_MAP10, net.runelite.api.gameval.InterfaceID.TRAIL_MAP11,
			net.runelite.api.gameval.InterfaceID.TRAIL_MAP12, net.runelite.api.gameval.InterfaceID.TRAIL_MAP13,
			net.runelite.api.gameval.InterfaceID.TRAIL_MAP14, net.runelite.api.gameval.InterfaceID.TRAIL_MAP15,
			net.runelite.api.gameval.InterfaceID.TRAIL_MAP16, net.runelite.api.gameval.InterfaceID.TRAIL_MAP17,
			net.runelite.api.gameval.InterfaceID.TRAIL_MAP18, net.runelite.api.gameval.InterfaceID.TRAIL_MAP19,
			net.runelite.api.gameval.InterfaceID.TRAIL_MAP20, net.runelite.api.gameval.InterfaceID.TRAIL_MAP21,
			net.runelite.api.gameval.InterfaceID.TRAIL_MAP22, net.runelite.api.gameval.InterfaceID.TRAIL_MAP23,
			net.runelite.api.gameval.InterfaceID.TRAIL_MAP24,
			net.runelite.api.gameval.InterfaceID.TRAIL_CLUE_EASY_MAP006,
			net.runelite.api.gameval.InterfaceID.TRAIL_CLUE_HARD_MAP006,
			net.runelite.api.gameval.InterfaceID.TRAIL_CLUE_HARD_MAP007,
			net.runelite.api.gameval.InterfaceID.TRAIL_CLUE_MEDIUM_MAP008,
			net.runelite.api.gameval.InterfaceID.TRAIL_CLUE_MEDIUM_MAP009,
			net.runelite.api.gameval.InterfaceID.TRAIL_CLUE_MEDIUM_MAP010,
			net.runelite.api.gameval.InterfaceID.TRAIL_CLUE_MEDIUM_MAP011,
			net.runelite.api.gameval.InterfaceID.TRAIL_CLUE_MEDIUM_MAP012};
		assertEquals(33, clues.length);
		for (int clue : clues)
		{
			assertTrue("interface " + clue, AdvancedMapPlugin.isClue(clue));
		}
		// the two strangers inside the maps' runs of numbers, the runs' neighbours, and the clue things that are no
		// clue's window
		for (int other : new int[]{0, net.runelite.api.gameval.InterfaceID.SAILING_INTRO_HUD,
			net.runelite.api.gameval.InterfaceID.SOULBANE_ANGERBAR,
			net.runelite.api.gameval.InterfaceID.TRAIL_REWARDSCREEN,
			net.runelite.api.gameval.InterfaceID.TRAIL_SLIDEPUZZLE, net.runelite.api.gameval.InterfaceID.TRAIL_SEXTANT,
			net.runelite.api.gameval.InterfaceID.TRAIL_CLUE_EASY_MAP006 - 1,
			net.runelite.api.gameval.InterfaceID.TRAIL_MAP17 + 1, net.runelite.api.gameval.InterfaceID.TRAIL_MAP20 - 1,
			net.runelite.api.gameval.InterfaceID.TRAIL_MAP22 + 1, 85, 88, 101, 103, 202, 204})
		{
			assertFalse("interface " + other, AdvancedMapPlugin.isClue(other));
		}
		// with no clue open there is no globe to press: the click is the game's
		assertFalse(new AdvancedMapPlugin().pressClueIcon(new java.awt.Point(10, 10)));
	}

	@Test
	public void aClueOpenAtALogoutOrAHopIsForgotten() throws Exception
	{
		// stress scan, 2026-11-28: a logout or a hop with a clue open says no window closed, so the globe's place
		// stayed and took a click on the login screen, opening the map's window on the old clue's spot
		for (net.runelite.api.GameState state : net.runelite.api.GameState.values())
		{
			AdvancedMapPlugin plugin = new AdvancedMapPlugin();
			net.runelite.api.events.WidgetLoaded opened = new net.runelite.api.events.WidgetLoaded();
			opened.setGroupId(net.runelite.api.gameval.InterfaceID.TRAIL_CLUETEXT);
			plugin.onWidgetLoaded(opened);
			assertEquals(net.runelite.api.gameval.InterfaceID.TRAIL_CLUETEXT, plugin.clueWindow);
			net.runelite.api.events.GameStateChanged changed = new net.runelite.api.events.GameStateChanged();
			changed.setGameState(state);
			plugin.onGameStateChanged(changed);
			boolean gone = state == net.runelite.api.GameState.LOGIN_SCREEN || state == net.runelite.api.GameState.HOPPING;
			// a scene load (a teleport with the clue open) keeps it, as does a lost connection that comes back
			assertEquals(state.name(), gone ? 0 : net.runelite.api.gameval.InterfaceID.TRAIL_CLUETEXT, plugin.clueWindow);
		}
		// another window closing is not the clue's; the clue's own is
		AdvancedMapPlugin plugin = new AdvancedMapPlugin();
		net.runelite.api.events.WidgetLoaded opened = new net.runelite.api.events.WidgetLoaded();
		opened.setGroupId(net.runelite.api.gameval.InterfaceID.TRAIL_MAP01);
		plugin.onWidgetLoaded(opened);
		net.runelite.api.events.WidgetClosed closed = new net.runelite.api.events.WidgetClosed(
			net.runelite.api.gameval.InterfaceID.TRAIL_CLUETEXT, 0, true);
		plugin.onWidgetClosed(closed);
		assertEquals(net.runelite.api.gameval.InterfaceID.TRAIL_MAP01, plugin.clueWindow);
		plugin.onWidgetClosed(new net.runelite.api.events.WidgetClosed(
			net.runelite.api.gameval.InterfaceID.TRAIL_MAP01, 0, true));
		assertEquals(0, plugin.clueWindow);
		// with a window known but no globe drawn yet (no frame since), a press is the game's
		plugin.onWidgetLoaded(opened);
		assertFalse(plugin.pressClueIcon(new java.awt.Point(10, 10)));
		// the globe is not drawn over the game's open menu, a press on it counts in the game only, and the spot is
		// asked for from the tick after the window opened (the Clue Scroll plugin reads the clue on the first)
		String source = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(
			"src/main/java/com/advancedmap/AdvancedMapPlugin.java")), java.nio.charset.StandardCharsets.UTF_8);
		assertTrue(source.contains("clueWindow == 0 || client.isMenuOpen() ? null"));
		assertTrue(source.contains("|| gameState != GameState.LOGGED_IN)"));
		// and the game's state is the plugin's own copy wherever the thread is not the client's (PR audit)
		assertTrue(source.contains("GameCache.of(client, () -> gameState)"));
		assertTrue(source.contains("clueSpot = !clueRead ? null"));
	}
}

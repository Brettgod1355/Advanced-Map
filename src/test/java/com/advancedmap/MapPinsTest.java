/*
 * SPDX-License-Identifier: BSD-2-Clause
 * Copyright (c) 2026, Brettgod1355 <github.com/Brettgod1355>
 * See LICENSE for redistribution conditions and disclaimer.
 */
package com.advancedmap;

import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.ui.overlay.worldmap.WorldMapPoint;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

public class MapPinsTest
{
	private static final MapPins.Marker HOME = new MapPins.Marker("18f-1", new WorldPoint(3222, 3218, 0),
		MarkerIcons.Design.HOUSE, 3, "Home base", "rsprofile.abc");

	@Test
	public void aMarkersFileReadsBack()
	{
		MapPins.Marker unnamed = new MapPins.Marker("18f-2", new WorldPoint(2440, 3090, 1), MarkerIcons.Design.SKULL, 0,
			"", "");
		assertEquals(HOME, MapPins.fromLine("18f-1", MapPins.line(HOME)));
		assertEquals(unnamed, MapPins.fromLine("18f-2", MapPins.line(unnamed)));
		assertNull(MapPins.fromLine("x", "3222 3218"));
		assertEquals("a b", MapPins.cleanName("a\nb"));
	}

	@Test
	public void anEarlierVersionsMarkersMoveWithNewIds()
	{
		List<MapPins.Marker> old = MapPins.parseOld("3222 3218 0 7 3 Home base\nx y\n2440 3090 1 4 0");
		assertEquals(2, old.size());
		assertEquals("Home base", old.get(0).getName());
		assertEquals(MarkerIcons.Design.HOUSE, old.get(0).getDesign());
		assertEquals("", old.get(0).getAccount());
		assertFalse(old.get(0).getId().equals(old.get(1).getId()));
	}

	@Test
	public void unsharedMarkersShowOnlyOnTheirAccount()
	{
		MapPins pins = new MapPins();
		MapPins.Marker other = new MapPins.Marker("18f-3", new WorldPoint(3000, 3000, 0), MarkerIcons.Design.PIN, 0,
			"Alt's", "rsprofile.alt");
		MapPins.Marker old = new MapPins.Marker("18f-4", new WorldPoint(3001, 3000, 0), MarkerIcons.Design.PIN, 0,
			"Before", "");
		pins.setMarkers(Arrays.asList(HOME, other, old));
		assertEquals(3, pins.shown().size());
		pins.setFilter(false, "rsprofile.abc");
		assertEquals(Arrays.asList(HOME, old), pins.shown());
		// logged out: no account to go by, so all
		pins.setFilter(false, null);
		assertEquals(3, pins.shown().size());
	}

	@Test
	public void aMarkersTipStandsOnItsTileAndAClickFindsIt()
	{
		MapPins pins = new MapPins();
		pins.setMarkers(Collections.singletonList(HOME));
		MapViewport.View view = new MapViewport.View(3222.5, 3218.5, 4, 800, 600);
		List<MapPins.Shown> shown = pins.visible(view, MapArea.SURFACE, 0, 100, false);
		assertEquals(1, shown.size());
		Rectangle at = shown.get(0).getBounds();
		assertEquals(300, at.y + at.height);
		assertEquals(HOME, MapPins.at(shown, at.x + 2, at.y + 2).getMarker());
		assertNull(MapPins.at(shown, 10, 10));
		// another floor: not shown when zoomed in
		assertTrue(pins.visible(view, MapArea.SURFACE, 1, 100, false).isEmpty());
	}

	@Test
	public void anotherPluginsHiddenPinIsDrawnFadedAndItsOthersWhole()
	{
		// owner, 2026-12-01: a Sailing charting spot he had hidden "does not gray out" with hidden icons shown
		BufferedImage picture = new BufferedImage(8, 8, BufferedImage.TYPE_INT_ARGB);
		java.awt.Graphics2D fill = picture.createGraphics();
		fill.setColor(java.awt.Color.WHITE);
		fill.fillRect(0, 0, 8, 8);
		fill.dispose();
		MapPins.Pin hidden = new MapPins.Pin(new WorldPoint(3222, 3218, 0), picture, null, "Charting spot", "", null,
			false, null);
		MapPins.Pin other = new MapPins.Pin(new WorldPoint(3230, 3218, 0), picture, null, "Charting spot", "", null,
			false, null);
		BufferedImage map = new BufferedImage(40, 10, BufferedImage.TYPE_INT_ARGB);
		java.awt.Graphics2D g = map.createGraphics();
		MapPins.draw(g, Arrays.asList(new MapPins.Shown(hidden, new Rectangle(0, 0, 8, 8), false),
			new MapPins.Shown(other, new Rectangle(20, 0, 8, 8), false)), 8, Collections.singleton(hidden.getKey()));
		g.dispose();
		int faded = map.getRGB(4, 4) >>> 24;
		assertTrue("faded: " + faded, faded > 60 && faded < 120);
		assertEquals("the one beside it, of the same name on another tile, is whole", 0xFF, map.getRGB(24, 4) >>> 24);
	}

	@Test
	public void anotherPluginsPlacesGoWithTheIconsWhenZoomedFarOut()
	{
		// the Sailing plugin marks hundreds of charting spots: zoomed out to the whole world they would cover it
		MapPins pins = new MapPins();
		BufferedImage picture = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
		MapPins.Pin chart = new MapPins.Pin(new WorldPoint(3222, 3218, 0), picture, null, "Charting spot", "", null, false, null);
		MapPins.Pin clue = new MapPins.Pin(new WorldPoint(3222, 3218, 0), picture, null, "Clue", "", null, true, null);
		pins.setOthers(Arrays.asList(chart, clue));
		MapViewport.View far = new MapViewport.View(3222.5, 3218.5, MapIcons.ICON_ZOOM / 2, 800, 600);
		List<MapPins.Shown> shown = pins.visible(far, MapArea.SURFACE, 0, 100, false);
		assertEquals(1, shown.size());
		assertSame(clue, shown.get(0).getPin());
		MapViewport.View near = new MapViewport.View(3222.5, 3218.5, MapIcons.ICON_ZOOM, 800, 600);
		assertEquals(2, pins.visible(near, MapArea.SURFACE, 0, 100, false).size());
	}

	@Test
	public void anotherPluginsPinKeepsToTheEdgeWhenAsked()
	{
		MapPins pins = new MapPins();
		BufferedImage arrow = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
		MapPins.Pin clue = new MapPins.Pin(new WorldPoint(3300, 3218, 0), arrow, null, "Clue", "Dig here", null, true, null);
		MapPins.Pin other = new MapPins.Pin(new WorldPoint(3300, 3218, 0), arrow, null, "Far", "", null, false, null);
		pins.setOthers(Arrays.asList(clue, other));
		MapViewport.View view = new MapViewport.View(3222.5, 3218.5, 4, 200, 200);
		List<MapPins.Shown> shown = pins.visible(view, MapArea.SURFACE, 0, 100, false);
		assertEquals(1, shown.size());
		assertSame(clue, shown.get(0).getPin());
		assertTrue(shown.get(0).isAtEdge());
		assertTrue(shown.get(0).getBounds().x + shown.get(0).getBounds().width <= 200);
	}

	@Test
	public void twoPinsKeptAtOneSpotOfTheEdgeStandSideBySide()
	{
		// owner, in game, 2026-11-28, a clue's and Quest Helper's spots both off the bottom left corner: "quest helper
		// and clue scroll hide behind one another on the map"
		BufferedImage picture = new BufferedImage(26, 26, BufferedImage.TYPE_INT_ARGB);
		MapViewport.View view = new MapViewport.View(3222.5, 3218.5, 4, 800, 600);
		for (int[] far : new int[][]{{-400, -400}, {400, -400}, {-400, 400}, {400, 400}, {-400, 0}, {400, 0}})
		{
			MapPins pins = new MapPins();
			WorldPoint clue = new WorldPoint(3222 + far[0], 3218 + far[1], 0);
			WorldPoint quest = new WorldPoint(3222 + far[0] * 2, 3218 + far[1] * 2, 0);
			pins.setOthers(Arrays.asList(new MapPins.Pin(clue, picture, null, "Clue Scroll", "", clue, true, null),
				new MapPins.Pin(quest, picture, null, "Quest Helper", "", quest, true, null),
				new MapPins.Pin(quest, picture, null, "A third", "", quest, true, null)));
			List<MapPins.Shown> shown = pins.visible(view, MapArea.SURFACE, 0, 100, false);
			assertEquals(3, shown.size());
			for (int a = 0; a < 3; a++)
			{
				Rectangle at = shown.get(a).getBounds();
				assertTrue("on the map: " + at, at.x >= 0 && at.x + at.width <= 800);
				for (int b = a + 1; b < 3; b++)
				{
					assertFalse(shown.get(a).getPin().getName() + " " + at + " under " + shown.get(b).getBounds(),
						at.intersects(shown.get(b).getBounds()));
				}
			}
		}
	}

	@Test
	public void aPinKeptAtTheEdgeStopsShortOfTheMapsButtons()
	{
		// the owner, 2026-11-17: a clue's or Quest Helper's icon at the very edge "could be hidden underneath of the
		// map's UI"; it is to stop "right below or above or next to the UI element without going under it or over it"
		BufferedImage picture = new BufferedImage(26, 26, BufferedImage.TYPE_INT_ARGB);
		MapPins pins = new MapPins();
		MapViewport.View view = new MapViewport.View(3222.5, 3218.5, 4, 800, 600);
		for (boolean window : new boolean[]{false, true})
		{
			List<Rectangle> controls = MapPainter.spaceTaken(MapPainter.buttons(800, 600, window));
			controls.add(MapSearch.layout(MapPainter.buttons(800, 600, window), 800, 0).getBox());
			// all round the view, far off: every spot of the edge the icon can be kept at
			for (int angle = 0; angle < 360; angle++)
			{
				WorldPoint far = new WorldPoint(3222 + (int) (Math.cos(Math.toRadians(angle)) * 300),
					3218 + (int) (Math.sin(Math.toRadians(angle)) * 300), 0);
				pins.setOthers(Collections.singletonList(new MapPins.Pin(far, picture, null, "Clue", "", far, true, null)));
				MapPins.Shown shown = pins.visible(view, MapArea.SURFACE, 0, 100, window).get(0);
				Rectangle at = shown.getBounds();
				assertTrue(shown.isAtEdge());
				for (Rectangle control : controls)
				{
					assertFalse(angle + " " + at + " on " + control, control.intersects(at));
				}
				assertTrue(angle + " " + at, at.y + at.height <= 600 - MapPainter.BAR_ROOM && at.y >= 0 && at.x >= 0
					&& at.x + at.width <= 800);
			}
		}
		// straight above: right under the top row, not further in
		WorldPoint north = new WorldPoint(3222, 3800, 0);
		pins.setOthers(Collections.singletonList(new MapPins.Pin(north, picture, null, "Clue", "", north, true, null)));
		assertEquals(MapPainter.buttons(800, 600, false).get(MapPainter.Button.MENU).y + MapPainter.BUTTON_HEIGHT + 2,
			pins.visible(view, MapArea.SURFACE, 0, 100, false).get(0).getBounds().y);
		// a pin in view under a button is where its tile is: only one kept at the edge is moved
		WorldPoint inView = new WorldPoint((int) view.worldX(400), (int) view.worldY(20), 0);
		pins.setOthers(Collections.singletonList(new MapPins.Pin(inView, picture, null, "Clue", "", inView, true, null)));
		MapPins.Shown under = pins.visible(view, MapArea.SURFACE, 0, 100, false).get(0);
		assertFalse(under.isAtEdge());
		assertTrue(under.getBounds().y < 36);
	}

	private static JumpHistory.Place looking(WorldPoint at)
	{
		return new JumpHistory.Place(MapArea.of(at.getY()), at.getPlane(), at.getX() + 0.5, at.getY() + 0.5, 4);
	}

	@Test
	public void theKeyGoesRoundTheSpotsOtherPluginsPointTo()
	{
		// the owner, 2026-11-17: one key shows the clue's and Quest Helper's spots, "the nearest one and then
		// clicking again it would go to the other one"
		BufferedImage picture = new BufferedImage(10, 10, BufferedImage.TYPE_INT_ARGB);
		WorldPoint near = new WorldPoint(3200, 3200, 0);
		WorldPoint further = new WorldPoint(3300, 3200, 0);
		WorldPoint far = new WorldPoint(3000, 3500, 0);
		// nearest first, as the plugin sorts them; a clue with two spots, and Quest Helper's step
		List<MapPins.Pin> spots = Arrays.asList(
			new MapPins.Pin(near, picture, null, "Clue Scroll", "", near, true, null),
			new MapPins.Pin(further, picture, null, "Quest Helper", "", further, true, null),
			new MapPins.Pin(far, picture, null, "Clue Scroll", "", far, true, null));
		// the map closed, or open somewhere else (a drag, the locate button): the nearest
		assertEquals(0, AdvancedMapPlugin.nextTarget(spots, false, spots.get(0), looking(near)));
		assertEquals(0, AdvancedMapPlugin.nextTarget(spots, true, spots.get(0), looking(new WorldPoint(3100, 3100, 0))));
		// open on one of them: the one after it, and round to the first again
		assertEquals(1, AdvancedMapPlugin.nextTarget(spots, true, spots.get(0), looking(near)));
		assertEquals(2, AdvancedMapPlugin.nextTarget(spots, true, spots.get(1), looking(further)));
		assertEquals(0, AdvancedMapPlugin.nextTarget(spots, true, spots.get(2), looking(far)));
		// taken there by a click on its icon, not by the key (nothing shown last, or another spot): the one after it
		assertEquals(1, AdvancedMapPlugin.nextTarget(spots, true, null, looking(near)));
		assertEquals(2, AdvancedMapPlugin.nextTarget(spots, true, spots.get(0), looking(further)));
		// one spot: it again
		assertEquals(0, AdvancedMapPlugin.nextTarget(spots.subList(0, 1), true, spots.get(0), looking(near)));
		// the same tile on another floor is another place
		assertEquals(0, AdvancedMapPlugin.nextTarget(spots, true, spots.get(0), looking(new WorldPoint(3200, 3200, 1))));
		// two plugins' spots on one tile and floor, and a third: the round reaches all three
		List<MapPins.Pin> stacked = Arrays.asList(spots.get(0),
			new MapPins.Pin(near, picture, null, "Quest Helper", "", near, true, null), spots.get(2));
		assertEquals(1, AdvancedMapPlugin.nextTarget(stacked, true, stacked.get(0), looking(near)));
		assertEquals(2, AdvancedMapPlugin.nextTarget(stacked, true, stacked.get(1), looking(near)));
		assertEquals(0, AdvancedMapPlugin.nextTarget(stacked, true, stacked.get(2), looking(far)));
		// two of one name on one tile (a marker added twice): the round goes on past them, it does not stop there
		List<MapPins.Pin> twins = Arrays.asList(spots.get(0), spots.get(0), spots.get(1));
		assertEquals(2, AdvancedMapPlugin.nextTarget(twins, true, twins.get(0), looking(near)));
		assertEquals(0, AdvancedMapPlugin.nextTarget(twins, true, twins.get(2), looking(further)));

		// a party member's marker jumps on a click too (RuneLite's Party plugin): not a spot a plugin sends you to
		assertTrue(AdvancedMapPlugin.isSpot(true, "net.runelite.client.plugins.cluescrolls.ClueScrollWorldMapPoint"));
		assertTrue(AdvancedMapPlugin.isSpot(true, "com.questhelper.tools.QuestHelperWorldMapPoint"));
		assertFalse(AdvancedMapPlugin.isSpot(true, "net.runelite.client.plugins.party.PartyWorldMapPoint"));
		assertFalse(AdvancedMapPlugin.isSpot(false, "x.Y"));

		// the nearest: the sewers under Varrock before Falador, though a dungeon is 6400 tiles north in coordinates
		WorldPoint varrock = new WorldPoint(3213, 3424, 0);
		WorldPoint sewers = new WorldPoint(3237, 9858, 0);
		WorldPoint falador = new WorldPoint(2965, 3380, 0);
		assertTrue(AdvancedMapPlugin.apart(sewers, varrock) < AdvancedMapPlugin.apart(falador, varrock));
		assertEquals(248, AdvancedMapPlugin.apart(falador, varrock));
		assertEquals(0, AdvancedMapPlugin.apart(varrock, varrock));
	}

	@Test
	public void aKeyLastSeenDownLongAgoIsNoLongerDown()
	{
		// the key held as the game loses the keyboard to another program is let go there, and its release is never
		// heard: the next press in the map's window was dropped as a repeat of that old one
		long now = 1_000_000L;
		// never pressed, or let go
		assertFalse(AdvancedMapPlugin.stillDown(0, now));
		// held: a repeat at the slowest rate a system offers is not a new press
		assertTrue(AdvancedMapPlugin.stillDown(now - 1800, now));
		// not seen down for three seconds: it was let go somewhere else
		assertFalse(AdvancedMapPlugin.stillDown(now - 3000, now));
	}

	private static Rectangle centered(WorldPoint spot, BufferedImage picture, MapViewport.View view)
	{
		MapPins pins = new MapPins();
		pins.setOthers(Collections.singletonList(AdvancedMapPlugin.pinOf(new WorldMapPoint(spot, picture))));
		return pins.visible(view, MapArea.SURFACE, 0, 100, false).get(0).getBounds();
	}

	@Test
	public void aClickOnTheCluesOrQuestHelpersIconTakesTheMapToItsSpot()
	{
		// issue #5, 2026-11-17: "I tried clicking on the clue scroll icon but it didn't take me to it's location". The
		// Clue Scroll plugin's marker and Quest Helper's ask for a jump on click and set no target for it: RuneLite's
		// own world map then goes to the marker's tile. The map took the missing target for "no jump".
		BufferedImage picture = new BufferedImage(26, 26, BufferedImage.TYPE_INT_ARGB);
		WorldPoint spot = new WorldPoint(2900, 3500, 0);
		for (String name : new String[]{"Clue Scroll", "Quest Helper"})
		{
			// as those two plugins set their marker up
			WorldMapPoint point = new WorldMapPoint(spot, picture);
			point.setSnapToEdge(true);
			point.setJumpOnClick(true);
			point.setName(name);
			MapPins.Pin pin = AdvancedMapPlugin.pinOf(point);
			assertEquals(name, pin.getName());
			assertEquals(spot, pin.getJump());
			assertTrue(pin.isSnap());

			AdvancedMapPlugin plugin = new AdvancedMapPlugin();
			plugin.newViews();
			plugin.settings = MapPainterTest.settings(RoutingPlugin.NONE);
			plugin.pins().setOthers(Collections.singletonList(pin));
			for (boolean atEdge : new boolean[]{true, false})
			{
				if (!atEdge)
				{
					// the spot in view, off the middle: a click on the icon where it stands
					plugin.goTo(new WorldPoint(spot.getX() - 20, spot.getY() - 10, 0));
				}
				MapViewport.View view = plugin.viewport().view(800, 600);
				assertTrue((int) view.centerX != spot.getX());
				MapPins.Shown shown = plugin.pins().visible(view, plugin.area(), 0, 100, false).get(0);
				assertEquals(atEdge, shown.isAtEdge());
				Rectangle at = shown.getBounds();
				plugin.leftClick((int) at.getCenterX(), (int) at.getCenterY(), 800, 600);
				MapViewport.View after = plugin.viewport().view(800, 600);
				assertEquals(name, spot.getX(), (int) after.centerX);
				assertEquals(name, spot.getY(), (int) after.centerY);
			}
		}
		// the clue's arrow stands with its tip on the spot (its image point, the bottom middle), as on RuneLite's map,
		// not with its middle on it; kept at the edge it is centered there as before
		WorldMapPoint arrow = new WorldMapPoint(spot, new BufferedImage(32, 39, BufferedImage.TYPE_INT_ARGB));
		arrow.setSnapToEdge(true);
		arrow.setJumpOnClick(true);
		arrow.setImagePoint(new net.runelite.api.Point(16, 39));
		MapPins tip = new MapPins();
		tip.setOthers(Collections.singletonList(AdvancedMapPlugin.pinOf(arrow)));
		MapViewport.View around = new MapViewport.View(spot.getX() + 0.5, spot.getY() + 0.5, 4, 800, 600);
		Rectangle onSpot = tip.visible(around, MapArea.SURFACE, 0, 100, false).get(0).getBounds();
		assertEquals(new Rectangle(400 - 16, 300 - 39, 32, 39), onSpot);
		MapViewport.View away = new MapViewport.View(spot.getX() + 400.5, spot.getY() + 0.5, 4, 800, 600);
		MapPins.Shown atEdge = tip.visible(away, MapArea.SURFACE, 0, 100, false).get(0);
		assertTrue(atEdge.isAtEdge());
		assertEquals(300, (int) atEdge.getBounds().getCenterY());
		// a picture with no image point is centered on its tile
		assertEquals(new Rectangle(400 - 13, 300 - 13, 26, 26), centered(spot, picture, around));

		// a marker that asks for no jump has none
		assertNull(AdvancedMapPlugin.pinOf(new WorldMapPoint(spot, picture)).getJump());
	}

	@Test
	public void anIconKeptAtTheEdgeShowsFromOtherFloorsAndTheOtherMapAndAClickGoesThere()
	{
		// the owner, 2026-11-17: "show the icon at the edge for other floors too and just jump to the proper floor
		// when clicked"
		BufferedImage picture = new BufferedImage(26, 26, BufferedImage.TYPE_INT_ARGB);
		WorldPoint upstairs = new WorldPoint(2900, 3500, 2);
		WorldPoint underground = new WorldPoint(3097, 9868, 0);
		for (WorldPoint spot : new WorldPoint[]{upstairs, underground})
		{
			WorldMapPoint point = new WorldMapPoint(spot, picture);
			point.setSnapToEdge(true);
			point.setJumpOnClick(true);
			point.setName("Clue Scroll");
			AdvancedMapPlugin plugin = new AdvancedMapPlugin();
			plugin.newViews();
			plugin.settings = MapPainterTest.settings(RoutingPlugin.NONE);
			plugin.pins().setOthers(Collections.singletonList(AdvancedMapPlugin.pinOf(point)));
			// the ground floor of the surface, zoomed in to where floors are apart
			plugin.viewport().setZoom(8);
			assertEquals(MapArea.SURFACE, plugin.area());
			assertEquals(0, plugin.plane());
			MapViewport.View view = plugin.viewport().view(800, 600);
			assertTrue(view.zoom >= MapIcons.OWN_FLOOR_ZOOM);
			List<MapPins.Shown> shown = plugin.pins().visible(view, plugin.area(), plugin.plane(), 100, false);
			assertEquals(spot.toString(), 1, shown.size());
			assertTrue(shown.get(0).isAtEdge());
			Rectangle at = shown.get(0).getBounds();
			assertTrue(new Rectangle(0, 36, 800, 600 - 36 - MapPainter.BAR_ROOM).contains(at));
			plugin.leftClick((int) at.getCenterX(), (int) at.getCenterY(), 800, 600);
			assertEquals(MapArea.of(spot.getY()), plugin.area());
			assertEquals(spot.getPlane(), plugin.plane());
			MapViewport.View after = plugin.viewport().view(800, 600);
			assertEquals(spot.getX(), (int) after.centerX);
			assertEquals(spot.getY(), (int) after.centerY);
		}
		// its tile in view, on a floor above the one looked at: where the tile is, and a click changes the floor
		WorldMapPoint above = new WorldMapPoint(upstairs, picture);
		above.setSnapToEdge(true);
		above.setJumpOnClick(true);
		AdvancedMapPlugin near = new AdvancedMapPlugin();
		near.newViews();
		near.settings = MapPainterTest.settings(RoutingPlugin.NONE);
		near.pins().setOthers(Collections.singletonList(AdvancedMapPlugin.pinOf(above)));
		near.viewport().setZoom(8);
		near.goTo(new WorldPoint(upstairs.getX() - 20, upstairs.getY() - 10, 0));
		MapPins.Shown inView = near.pins().visible(near.viewport().view(800, 600), near.area(), 0, 100, false).get(0);
		assertFalse(inView.isAtEdge());
		near.leftClick((int) inView.getBounds().getCenterX(), (int) inView.getBounds().getCenterY(), 800, 600);
		assertEquals(2, near.plane());

		// zoomed out as far as it goes the surface's view reaches past its north edge, where an underground spot
		// (Zanaris) would stand in the dark: at the top edge instead, under the buttons
		WorldPoint zanaris = new WorldPoint(2412, 4434, 0);
		assertEquals(MapArea.UNDERGROUND, MapArea.of(zanaris.getY()));
		MapViewport.View wide = new MapViewport.View(2412.5, 3420.5, MapViewport.MIN_ZOOM, 800, 600);
		assertTrue(wide.screenY(zanaris.getY()) > 0);
		MapPins far = new MapPins();
		far.setOthers(Collections.singletonList(new MapPins.Pin(zanaris, picture, null, "Clue", "", zanaris, true, null)));
		MapPins.Shown top = far.visible(wide, MapArea.SURFACE, 0, 100, false).get(0);
		assertTrue(top.isAtEdge());
		assertEquals(38, top.getBounds().y);
		// and from the underground map a surface spot is at the bottom edge
		far.setOthers(Collections.singletonList(new MapPins.Pin(upstairs, picture, null, "Clue", "", upstairs, true, null)));
		MapPins.Shown bottom = far.visible(new MapViewport.View(2900.5, 9800.5, 4, 800, 600), MapArea.UNDERGROUND, 0,
			100, false).get(0);
		assertEquals(600 - MapPainter.BAR_ROOM, bottom.getBounds().y + bottom.getBounds().height);

		// one kept at the edge that a click does not jump to stays on its own floor and map: nothing would take
		// the player there
		far.setOthers(Collections.singletonList(new MapPins.Pin(upstairs, picture, null, "Far", "", null, true, null)));
		assertTrue(far.visible(new MapViewport.View(3222.5, 3218.5, 8, 800, 600), MapArea.SURFACE, 0, 100, false)
			.isEmpty());

		// a pin that is not kept at the edge stays on its own floor and map
		MapPins pins = new MapPins();
		pins.setOthers(Arrays.asList(new MapPins.Pin(upstairs, picture, null, "Far", "", null, false, null),
			new MapPins.Pin(underground, picture, null, "Far", "", null, false, null)));
		assertTrue(pins.visible(new MapViewport.View(2900.5, 3500.5, 8, 800, 600), MapArea.SURFACE, 0, 100, false)
			.isEmpty());
	}

	@Test
	public void onAMapTooSmallToHoldItClearAnEdgeIconIsNotShown()
	{
		// the owner, 2026-11-17: "Can we fix the very small map overlap?" A view some 100 pixels high (a small window
		// under Stretched Mode) has no room between the top row, the search box under it, the locate button and the
		// bar: the icon and the arrow to the player are left out there, never drawn under or over a control
		MapPins pins = new MapPins();
		int shown = 0;
		int hidden = 0;
		// a small square stand-in, and the Clue Scroll plugin's arrow as it is (32 by 39): taller than twice the 16
		// pixels an edge icon is kept in, so its top is past the map's until it is moved
		for (BufferedImage picture : new BufferedImage[]{new BufferedImage(26, 26, BufferedImage.TYPE_INT_ARGB),
			new BufferedImage(32, 39, BufferedImage.TYPE_INT_ARGB)})
		for (boolean window : new boolean[]{false, true})
		{
			for (int width : new int[]{100, 120, 160, 200, 260, 320, 420, 800, 1280})
			{
				for (int height : new int[]{60, 80, 100, 120, 140, 160, 200, 300, 600, 800})
				{
					MapViewport.View view = new MapViewport.View(3222.5, 3218.5, 4, width, height);
					List<Rectangle> controls = MapPainter.controls(view, window);
					for (int angle = 0; angle < 360; angle++)
					{
						WorldPoint far = new WorldPoint(3222 + (int) (Math.cos(Math.toRadians(angle)) * 400),
							3218 + (int) (Math.sin(Math.toRadians(angle)) * 400), 0);
						pins.setOthers(Collections.singletonList(new MapPins.Pin(far, picture, null, "Clue", "", far,
							true, null)));
						List<Rectangle> drawn = new java.util.ArrayList<>();
						for (MapPins.Shown each : pins.visible(view, MapArea.SURFACE, 0, 100, window))
						{
							drawn.add(each.getBounds());
						}
						Rectangle arrow = MapPainter.playerArrow(view, MapArea.SURFACE, far, true, window);
						if (arrow != null)
						{
							drawn.add(arrow);
						}
						for (Rectangle at : drawn)
						{
							String where = width + "x" + height + " " + angle + " " + at;
							for (Rectangle control : controls)
							{
								assertFalse(where + " on " + control, control.intersects(at));
							}
							assertTrue(where, at.y >= 0 && at.y + at.height <= height - MapPainter.BAR_ROOM);
						}
						shown += drawn.size();
						hidden += 2 - drawn.size();
						// from 160 high there is always room, for the tall picture too: both are shown
						assertTrue(width + "x" + height + " " + angle, height < 160 || drawn.size() == 2);
					}
				}
			}
		}
		assertTrue(shown > 0 && hidden > 0);
	}

	@Test
	public void anotherPluginsWorldMapPointBecomesAPin()
	{
		BufferedImage image = new BufferedImage(10, 10, BufferedImage.TYPE_INT_ARGB);
		WorldMapPoint point = new WorldMapPoint(new WorldPoint(3000, 3000, 0), image);
		point.setName("Clue scroll");
		point.setJumpOnClick(true);
		point.setTarget(new WorldPoint(3001, 3001, 0));
		MapPins.Pin pin = AdvancedMapPlugin.pinOf(point);
		assertEquals("Clue scroll", pin.getName());
		assertEquals(new WorldPoint(3001, 3001, 0), pin.getJump());
		assertNull(AdvancedMapPlugin.pinOf(new WorldMapPoint(new WorldPoint(3000, 3000, 0), null)));
	}

	@Test
	public void aMarkerAddedOnAPinInPrifddinasIsSavedWhereTheMapDrawsIt() throws Exception
	{
		AdvancedMapPlugin plugin = new AdvancedMapPlugin();
		plugin.newViews();
		plugin.settings = MapPainterTest.settings(RoutingPlugin.NONE);
		// a house in the city: its portal is a tile of the city's copy, far off in the underground map's numbers, and
		// its pin is drawn in the city on the surface
		MapPins.Pin pin = new MapPins.Pin(YourPlaces.HOUSES.get(9).getPortal(), new BufferedImage(20, 20,
			BufferedImage.TYPE_INT_ARGB), null, "Your house", "House portal, Prifddinas", null, false, null);
		assertEquals(new WorldPoint(3239, 6076, 0), pin.getPoint());
		WorldPoint drawn = new WorldPoint(2215, 3324, 0);
		plugin.pins().setOthers(Collections.singletonList(pin));
		plugin.goTo(drawn, 4);
		Rectangle at = plugin.pins().visible(plugin.viewport().view(800, 600), plugin.area(), plugin.plane(), 100,
			false).get(0).getBounds();
		plugin.rightClick((int) at.getCenterX(), (int) at.getCenterY(), 800, 600);
		MapPainter.Selection open = plugin.selection();
		assertEquals("the menu's tile is where the pin is drawn", drawn, open.getPoint());
		List<MapPainter.MenuEntry> entries = MapPainter.menuEntries(open, plugin.settings, pin);
		// a pin that is not the player's own marker can be hidden as an icon can (owner, 2026-11-30, of the Sailing
		// plugin's charting spots: "can we have a right click option to hide icons from others plugins'?", "Hide just
		// this one for now"): by its name and tile, since another plugin's marker has no id of its own
		assertEquals(MapPainter.Action.HIDE, entries.get(0).getAction());
		assertEquals("Hide this icon", entries.get(0).getText());
		assertEquals("pYour house@3239,6076,0", pin.getKey());
		List<MapPainter.MenuEntry> hidden = MapPainter.menuEntries(open, MapIconsTest.settings(
			Collections.singleton(pin.getKey()), true, false, false), pin);
		assertEquals(MapPainter.Action.UNHIDE, hidden.get(0).getAction());
		// another at the same tile, or the same name elsewhere, is another pin
		assertNotEquals(pin.getKey(), new MapPins.Pin(pin.getPoint(), pin.getImage(), null, "Your boat", "", null, false,
			null).getKey());
		assertNotEquals(pin.getKey(), new MapPins.Pin(drawn, pin.getImage(), null, "Your house", "", null, false,
			null).getKey());
		// the player's own marker keeps its own entries: it is removed, not hidden
		MapPins.Pin own = new MapPins.Pin(drawn, null, new MapPins.Marker("m1", drawn, MarkerIcons.Design.values()[0], 0, "Mine", ""), "Mine",
			"Your marker", null, false, null);
		for (MapPainter.MenuEntry entry : MapPainter.menuEntries(open, plugin.settings, own))
		{
			assertNotEquals(MapPainter.Action.HIDE, entry.getAction());
		}
		// hidden ones leave the map when the markers are next read, unless hidden icons are shown; and are no icon
		// the Hidden icons list waits to find: each has a row made from its key, where the map draws it
		String source = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(
			"src/main/java/com/advancedmap/AdvancedMapPlugin.java")), java.nio.charset.StandardCharsets.UTF_8);
		assertTrue(source.contains("others.removeIf(pin -> current.getHidden().contains(pin.getKey()));"));
		List<SideList.Row> rows = AdvancedMapPlugin.hiddenRows(Collections.singleton(pin.getKey()),
			Collections.emptyList(), drawn, Collections.emptyList(), Progress.NONE);
		assertEquals("the note and the house's row, none counted as not found yet", 2, rows.size());
		assertEquals("Your house", rows.get(1).getText());
		assertEquals("in the city on the surface, not in its copy", drawn, rows.get(1).getPoint());
		assertEquals(MapPainter.Action.ADD_MARKER, entries.get(2).getAction());
		Rectangle add = MapPainter.menuEntryBounds(MapPainter.menuBounds(open, "Your house", entries, 800, 600), 2);
		plugin.pressMenu(add.x + 5, add.y + 5, 800, 600);
		assertEquals("so its row and search result stay on the surface", drawn, plugin.editor().result("").getPoint());
		assertEquals("a report still names the city's own tile", "3239, 6076, Ground floor",
			MapPainter.spotText(open, plugin.progress(), plugin.settings.getFloorNumbers(), null));
	}

	@Test
	public void theMarkerBoxChoosesAndSaves()
	{
		MarkerEditor editor = new MarkerEditor();
		editor.create(new WorldPoint(3000, 3000, 0));
		for (char c : "Spot".toCharArray())
		{
			editor.type(c);
		}
		editor.backspace();
		MarkerEditor.Layout layout = MarkerEditor.layout(MapPainter.buttons(1200, 800, false));
		Rectangle star = layout.getDesigns().get(MarkerIcons.Design.STAR.ordinal());
		MarkerEditor.Hit hit = editor.hitAt(star.x + 3, star.y + 3, layout);
		assertEquals(MarkerEditor.Part.DESIGN, hit.getPart());
		editor.choose(hit);
		Rectangle blue = layout.getColors().get(5);
		editor.choose(editor.hitAt(blue.x + 3, blue.y + 3, layout));
		MapPins.Marker made = editor.result("rsprofile.abc");
		assertEquals(new MapPins.Marker(made.getId(), new WorldPoint(3000, 3000, 0), MarkerIcons.Design.STAR, 5, "Spo",
			"rsprofile.abc"), made);
		// a changed marker keeps its id and account
		editor.edit(HOME);
		assertEquals(HOME, editor.result("rsprofile.other"));
		editor.close();
		editor.create(new WorldPoint(3000, 3000, 0));
		// a new marker has no Remove
		Rectangle remove = layout.getRemove();
		assertEquals(MarkerEditor.Part.PANEL, editor.hitAt(remove.x + 3, remove.y + 3, layout).getPart());
		Rectangle panel = layout.getPanel();
		for (Rectangle button : MapPainter.buttons(1200, 800, false).values())
		{
			assertFalse(button.intersects(panel));
		}
		assertEquals(MarkerEditor.Part.OUTSIDE, editor.hitAt(5, 400, layout).getPart());
	}

	@Test
	public void aMarkerChangeSurvivesAReadingThatMissedIt()
	{
		MapPins pins = new MapPins();
		MapPins.Marker spot = new MapPins.Marker("18f-9", new WorldPoint(3000, 3000, 0), MarkerIcons.Design.PIN, 0,
			"Spot", "");
		MapPins.Marker renamed = new MapPins.Marker("18f-9", new WorldPoint(3000, 3000, 0), MarkerIcons.Design.PIN, 0,
			"Spot 2", "");
		pins.setMarkers(Collections.singletonList(HOME));

		// added on the client thread; a reading of the folder from before its save then lands; the save puts it back
		pins.replace(null, spot);
		assertEquals(Arrays.asList(HOME, spot), pins.markers());
		pins.setMarkers(Collections.singletonList(HOME));
		pins.replace(null, spot);
		pins.replace(null, spot);
		assertEquals("done twice is done once", Arrays.asList(HOME, spot), pins.markers());

		// changed in place, by id
		pins.replace(spot, renamed);
		pins.setMarkers(Arrays.asList(HOME, spot));
		pins.replace(spot, renamed);
		assertEquals(Arrays.asList(HOME, renamed), pins.markers());

		// removed: a reading from before the removal does not bring it back once the removal is done again
		pins.replace(renamed, null);
		pins.setMarkers(Arrays.asList(HOME, renamed));
		pins.replace(renamed, null);
		pins.replace(renamed, null);
		assertEquals(Collections.singletonList(HOME), pins.markers());
	}
}

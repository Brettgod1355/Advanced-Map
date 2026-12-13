/*
 * SPDX-License-Identifier: BSD-2-Clause
 * Copyright (c) 2026, Brettgod1355 <github.com/Brettgod1355>
 * See LICENSE for redistribution conditions and disclaimer.
 */
package com.advancedmap;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.ui.FontManager;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class MapPainterTest
{
	@Test
	public void overTheGameThereIsACloseButtonAndInAWindowThereIsNot()
	{
		assertTrue(MapPainter.buttons(1200, 800, false).containsKey(MapPainter.Button.CLOSE));
		assertFalse(MapPainter.buttons(1200, 800, true).containsKey(MapPainter.Button.CLOSE));
		assertEquals(10, MapPainter.buttons(1200, 800, false).size());
		// maximize, over the game only
		assertTrue(MapPainter.buttons(1200, 800, false).containsKey(MapPainter.Button.MAXIMIZE));
		assertFalse(MapPainter.buttons(1200, 800, true).containsKey(MapPainter.Button.MAXIMIZE));
		assertEquals(8, MapPainter.buttons(1200, 800, true).size());
	}

	@Test
	public void buttonsSitInsideTheViewAndDoNotOverlap()
	{
		for (boolean window : new boolean[]{false, true})
		{
			Map<MapPainter.Button, Rectangle> buttons = MapPainter.buttons(800, 500, window);
			for (Rectangle a : buttons.values())
			{
				assertTrue(a.x >= 0 && a.x + a.width <= 800 && a.y >= 0 && a.y + a.height <= 500);
				for (Rectangle b : buttons.values())
				{
					assertTrue(a == b || !a.intersects(b));
				}
			}
		}
	}

	@Test
	public void theFindMeButtonIsInTheBottomRightCorner()
	{
		Rectangle locate = MapPainter.buttons(1000, 700, false).get(MapPainter.Button.LOCATE);
		assertTrue(locate.x > 900 && locate.y > 600);
		assertEquals(MapPainter.Button.LOCATE, MapPainter.buttonAt(985, 685 - 10, 1000, 700, false));
	}

	@Test
	public void aClickFindsItsButton()
	{
		for (Map.Entry<MapPainter.Button, Rectangle> button : MapPainter.buttons(800, 600, false).entrySet())
		{
			Rectangle r = button.getValue();
			MapPainter.Button found = MapPainter.buttonAt(r.x + r.width / 2, r.y + r.height / 2, 800, 600, false);
			assertEquals(button.getKey(), found);
		}
		assertNull(MapPainter.buttonAt(400, 300, 800, 600, false));
		// the pop out button is a square beside the window's own buttons
		Rectangle mode = MapPainter.buttons(800, 600, false).get(MapPainter.Button.MODE);
		assertEquals(mode.width, mode.height);
		assertTrue(mode.x < MapPainter.buttons(800, 600, false).get(MapPainter.Button.MAXIMIZE).x);
	}

	@Test
	public void theFloorButtonsAndTheFloorsNameAreOnTheTopRow()
	{
		// owner, 2026-11-12 (issue #3): down, the floor's name, up, where "Show underground" was; a press on the name
		// switches between the surface and the underground map, as that button did
		for (int width : new int[]{GameBox.MIN_WIDTH, 1000})
		{
			for (boolean window : new boolean[]{false, true})
			{
				Map<MapPainter.Button, Rectangle> buttons = MapPainter.buttons(width, 700, window);
				Rectangle up = buttons.get(MapPainter.Button.FLOOR_UP);
				Rectangle name = buttons.get(MapPainter.Button.AREA);
				Rectangle down = buttons.get(MapPainter.Button.FLOOR_DOWN);
				Rectangle mode = buttons.get(MapPainter.Button.MODE);
				assertEquals(mode.y, up.y);
				assertEquals(mode.y, name.y);
				assertEquals(mode.y, down.y);
				assertTrue(down.x + down.width <= name.x && name.x + name.width <= up.x && up.x + up.width < mode.x);
				// the search box keeps its room on the smallest map, left of them
				Rectangle box = MapSearch.layout(buttons, width, 0).getBox();
				assertEquals(mode.y, box.y);
				assertTrue(box.width >= MapSearch.MIN_WIDTH && box.x + box.width < down.x);
				// only the button that finds the player is left at the bottom right, a top-row button's size (owner,
				// 2026-11-11: smaller than its 36)
				Rectangle locate = buttons.get(MapPainter.Button.LOCATE);
				assertEquals(MapPainter.BUTTON_HEIGHT, locate.width);
				for (Map.Entry<MapPainter.Button, Rectangle> button : buttons.entrySet())
				{
					assertTrue(button.getKey() == MapPainter.Button.LOCATE || button.getValue().y < locate.y - 100);
				}
			}
		}
		MapSettings settings = settings(RoutingPlugin.SHORTEST_PATH);
		assertEquals("Show the surface map", MapPainter.tip(MapPainter.Button.AREA, MapArea.UNDERGROUND, 0, false,
			settings, false, false));
	}

	@Test
	public void theMenuStaysOnScreenWithOneRowPerEntry()
	{
		MapSpot varrock = MapSpot.teleport(Teleport.named("VARROCK"));
		MapPainter.Selection near = new MapPainter.Selection(varrock, true, 790, 590, Teleport.named("VARROCK").getLocation());
		List<MapPainter.MenuEntry> entries = MapPainter.menuEntries(near, settings(RoutingPlugin.SHORTEST_PATH));
		assertEquals(7, entries.size());
		assertEquals(MapPainter.Action.HIDE, entries.get(0).getAction());
		// every icon opens its wiki page, a teleport too (owner, 2026-11-08)
		assertEquals(MapPainter.Action.WIKI, entries.get(1).getAction());
		assertEquals("Route here (Shortest Path)", entries.get(2).getText());
		assertEquals(MapPainter.Action.TELEPORTS, entries.get(4).getAction());
		assertEquals(MapPainter.Action.ADD_MARKER, entries.get(5).getAction());
		Rectangle menu = MapPainter.menuBounds(near, "Varrock Teleport", entries, 800, 600);
		assertTrue(menu.x + menu.width <= 800 && menu.y + menu.height <= 600);
		for (int i = 0; i < entries.size(); i++)
		{
			Rectangle row = MapPainter.menuEntryBounds(menu, i);
			assertTrue(menu.contains(row));
			assertTrue(row.y > menu.y);
		}
	}

	@Test
	public void theAncientFurnaceIsNamedAndLinksItsWikiPage()
	{
		// the game's furnace icon at Grimstone, which its map calls only "Furnace"
		NamedIcons.Named named = NamedIcons.at(2929, 10461, 0);
		assertEquals("Ancient Furnace", named.getName());
		assertEquals("Ancient_Furnace", named.getWikiPage());
		// and the Ferox Enclave Dungeon's minigame icon, the portal to Soul Wars (owner, 2026-11-07)
		assertEquals("Soul Wars Portal", NamedIcons.at(3157, 10027, 0).getName());
		assertEquals("Guardians of the Rift", NamedIcons.at(3615, 9483, 0).getName());
		assertEquals("Hallowed Sepulchre", NamedIcons.at(2400, 5982, 0).getName());
		assertEquals("Gnome Ball", NamedIcons.at(1934, 5536, 0).getName());
		assertEquals("Mahogany Homes", NamedIcons.at(3945, 4943, 0).getName());
		// its icon is on the floor its ground is drawn on, a floor lower than the game has it
		assertEquals("Penguin Agility Course", NamedIcons.at(2639, 4041, 0).getName());
		assertEquals("Soul Wars", NamedIcons.at(2018, 5927, 0).getName());
		assertEquals("Rat Pits", NamedIcons.at(3971, 4872, 0).getName());
		assertEquals("Gnome Restaurant", NamedIcons.at(1989, 5550, 1).getName());
		assertEquals("Games Zone", NamedIcons.at(3847, 4945, 0).getName());
		assertEquals("Games_Zone", NamedIcons.at(3847, 4945, 0).getWikiPage());
		// a salvaging spot says what is salvaged there and the Sailing level (owner, 2026-12-05)
		NamedIcons.Named salvage = NamedIcons.at(2273, 4129, 0);
		assertEquals("Fremennik salvage", salvage.getName());
		assertEquals("Fremennik_shipwreck", salvage.getWikiPage());
		assertEquals(net.runelite.api.Skill.SAILING, salvage.getNeeds().get(0).getSkill());
		assertEquals(80, salvage.getNeeds().get(0).getLevel());
		assertEquals("Plundered salvage", NamedIcons.at(2194, 3843, 0).getName());
		// each Barracuda Trial has its name, its page and its level (owner, 2026-12-05), and a list on the right
		NamedIcons.Named glide = NamedIcons.at(2253, 3459, 0);
		assertEquals("The Gwenith Glide", glide.getName());
		assertEquals("The_Gwenith_Glide", glide.getWikiPage());
		assertEquals(72, glide.getNeeds().get(0).getLevel());
		assertEquals("The Tempor Tantrum", NamedIcons.at(3034, 2929, 0).getName());
		assertEquals(30, NamedIcons.at(3034, 2929, 0).getNeeds().get(0).getLevel());
		assertEquals("The Jubbly Jive", NamedIcons.at(2439, 3030, 0).getName());
		assertEquals(55, NamedIcons.at(2439, 3030, 0).getNeeds().get(0).getLevel());
		List<String> glideNotes = new java.util.ArrayList<>();
		MapIcons.notes(MapSpot.icon(2253, 3459, 0, 1049, 2387), Progress.NONE).forEach(r -> glideNotes.add(r.getText()));
		assertTrue(glideNotes.toString(), glideNotes.contains("Needs Regicide"));
		assertTrue(glideNotes.contains("Swordfish: Serrated key"));
		assertEquals(9, glideNotes.size());
		assertEquals(8, MapIcons.notes(MapSpot.icon(3034, 2929, 0, 1049, 2387), Progress.NONE).size());
		assertEquals(MonsterInfo.WIKI + "The_Jubbly_Jive",
			MapIcons.wikiUrl(MapSpot.icon(2439, 3030, 0, 1049, 2387), Progress.NONE));
		assertEquals(31, NamedIcons.all().stream().filter(n -> n.getName().endsWith(" salvage")
			&& n.getNeeds().size() == 1 && n.getNeeds().get(0).getSkill() == net.runelite.api.Skill.SAILING).count());
		MapSpot furnace = MapSpot.icon(2929, 10461, 0, 0, 1059);
		MapPainter.Selection on = new MapPainter.Selection(furnace, true, 100, 100, new WorldPoint(2929, 10461, 0));
		List<MapPainter.MenuEntry> entries = MapPainter.menuEntries(on, settings(RoutingPlugin.NONE));
		assertEquals(MapPainter.Action.HIDE, entries.get(0).getAction());
		assertEquals(MapPainter.Action.WIKI, entries.get(1).getAction());
		assertEquals("Open its wiki page", entries.get(1).getText());
		assertEquals(MonsterInfo.WIKI + "Ancient_Furnace", MapIcons.wikiUrl(furnace, Progress.NONE));
		// every other icon has it too (owner, 2026-11-08): a wiki search for the name its box shows, which opens the
		// page of that name when there is one
		MapSpot elsewhere = MapSpot.icon(3222, 3218, 0, 0, 1059);
		assertTrue(MapPainter.menuEntries(new MapPainter.Selection(elsewhere, true, 100, 100, new WorldPoint(3222, 3218, 0)),
			settings(RoutingPlugin.NONE)).stream().anyMatch(e -> e.getAction() == MapPainter.Action.WIKI));
		Progress kinds = new Progress(false, new int[net.runelite.api.Skill.values().length], Collections.emptyMap(),
			Collections.emptyMap(), Collections.singletonMap(1059, "Furnace"), Collections.emptyMap());
		assertTrue(MapIcons.wikiUrl(elsewhere, kinds).endsWith(".wiki/?search=Furnace"));
		// a name with spaces, an apostrophe and an ampersand is encoded
		Progress odd = new Progress(false, new int[net.runelite.api.Skill.values().length], Collections.emptyMap(),
			Collections.emptyMap(), Collections.singletonMap(1059, "Farmer's shed & more"), Collections.emptyMap());
		assertTrue(MapIcons.wikiUrl(elsewhere, odd).endsWith(".wiki/?search=Farmer%27s+shed+%26+more"));
		// a teleport by an item searches for the item alone, not "item: destination" (owner, 2026-11-10); a spell keeps
		// its title, which is its page
		MapSpot sphere = MapSpot.teleport(Teleport.named("GOBLIN_VILLAGE_SPHERE"));
		assertEquals("Goblin village sphere: Goblin Village", MapIcons.name(sphere, Progress.NONE));
		assertTrue(MapIcons.wikiUrl(sphere, Progress.NONE).endsWith(".wiki/?search=Goblin+village+sphere"));
		assertTrue(MapIcons.wikiUrl(MapSpot.teleport(Teleport.named("VARROCK")), Progress.NONE)
			.endsWith(".wiki/?search=Varrock+Teleport"));
		assertTrue(MapIcons.wikiUrl(MapSpot.teleport(Teleport.named("RING_OF_THE_ELEMENTS_AIR")), Progress.NONE)
			.endsWith(".wiki/?search=Ring+of+the+elements"));
		// a note in brackets is left out: the page is "Canoe"
		assertTrue(MapIcons.wikiUrl(MapSpot.teleport(Teleport.named("CANOE_WILDERNESS")), Progress.NONE)
			.endsWith(".wiki/?search=Canoe"));
	}

	/** The text of an icon's info box lines, logged out. */
	private static List<String> infoText(MapSpot spot)
	{
		List<String> out = new java.util.ArrayList<>();
		for (MapIcons.Line line : MapIcons.info(spot, Progress.NONE, false, FloorNumbers.GROUND_IS_FIRST))
		{
			out.add(line.getText());
		}
		return out;
	}

	@Test
	public void agilityCoursesAreNamedWithTheLevelTheyNeed()
	{
		// owner, 2026-11-08: "agility courses aren't showing the name of lvl req" (Prifddinas's, which the map draws in
		// Tirannwn; the game's map calls each course only "Agility training")
		MapSpot prifddinas = MapSpot.icon(2230, 3357, 0, 0, 1098);
		assertEquals("Prifddinas Agility Course", MapIcons.name(prifddinas, Progress.NONE));
		assertTrue(infoText(prifddinas).contains("Needs 75 Agility"));
		assertEquals("Prifddinas_Agility_Course", NamedIcons.at(2230, 3357, 0).getWikiPage());

		MapSpot draynor = MapSpot.icon(3104, 3279, 0, 0, 1098);
		assertEquals("Draynor Village Rooftop Course", MapIcons.name(draynor, Progress.NONE));
		assertTrue(infoText(draynor).contains("Needs 1 Agility"));
		assertTrue(infoText(MapSpot.icon(2674, 3298, 0, 0, 1098)).contains("Needs 90 Agility"));

		// a course with two routes: each part's name over its level
		List<String> shayzien = infoText(MapSpot.icon(1552, 3632, 0, 0, 1098));
		int basic = shayzien.indexOf("Basic course");
		assertTrue(basic >= 0);
		assertEquals("Needs 1 Agility", shayzien.get(basic + 1));
		int advanced = shayzien.indexOf("Advanced course");
		assertEquals("Needs 45 Agility", shayzien.get(advanced + 1));

		// the arena needs no level to go in: named, with no level line
		MapSpot arena = MapSpot.icon(2807, 3193, 0, 0, 1098);
		assertEquals("Brimhaven Agility Arena", MapIcons.name(arena, Progress.NONE));
		assertTrue(infoText(arena).stream().noneMatch(text -> text.startsWith("Needs")));

		// the game's Dungeon icons 2 tiles from the Werewolf course's and the arena's keep their own name, with no
		// level line (deep scan, 2026-11-08: with a reach of 2 they took the course's)
		MapSpot trapdoor = MapSpot.icon(3543, 3461, 0, 0, 1062);
		assertNull(NamedIcons.at(3543, 3461, 0));
		assertTrue(infoText(trapdoor).stream().noneMatch(text -> text.startsWith("Needs")));
		assertNull(NamedIcons.at(2809, 3194, 0));
		assertEquals("Werewolf Agility Course", NamedIcons.at(3543, 3463, 0).getName());
	}

	@Test
	public void aNamedIconsNeedsColumnReadsAWholeLevelOrOnePerPart()
	{
		assertEquals(Collections.singletonList(new NamedIcons.Need("", net.runelite.api.Skill.AGILITY, 75)),
			NamedIcons.needs("Agility 75"));
		List<NamedIcons.Need> parts = NamedIcons.needs("Basic course: Agility 50;Advanced course: Agility 62");
		assertEquals(2, parts.size());
		assertEquals(new NamedIcons.Need("Advanced course", net.runelite.api.Skill.AGILITY, 62), parts.get(1));
		assertTrue(NamedIcons.needs("").isEmpty());
	}

	@Test
	public void aMistypedNamedIconRowSkipsOnlyItself() throws java.io.IOException
	{
		// deep scan, 2026-11-08: one bad cell used to empty the whole table, every named icon with it
		String rows = "Good Course\t1\t2\t0\tGood_Course\tAgility 10\n"
			+ "Level First\t3\t4\t0\tLevel_First\t75 Agility\n"
			+ "Double Space\t5\t6\t0\tDouble_Space\tAgility  75\n"
			+ "No Level\t7\t8\t0\tNo_Level\tAgility\n"
			+ "Bad Tile\tx\t9\t0\tBad_Tile\n"
			+ "Also Good\t10\t11\t0\tAlso_Good\n";
		List<NamedIcons.Named> read = NamedIcons.parse(new java.io.ByteArrayInputStream(
			rows.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
		assertEquals(2, read.size());
		assertEquals("Good Course", read.get(0).getName());
		assertEquals("Also Good", read.get(1).getName());
	}

	@Test
	public void theMenuEntryUnderTheMouseIsLit()
	{
		// owner, 2026-11-09: in a right-click menu, show the entry a left click would choose
		MapPainter painter = blankPainter(new MapIcons());
		MapSpot spot = MapSpot.icon(3222, 3218, 0, 0, 1059);
		MapPainter.Selection menu = new MapPainter.Selection(spot, true, 200, 150, new WorldPoint(3222, 3218, 0));
		MapSettings settings = settings(RoutingPlugin.NONE);
		Rectangle bounds = MapPainter.menuBounds(menu, MapPainter.menuTitle(menu, Progress.NONE,
			settings.getFloorNumbers(), null), MapPainter.menuEntries(menu, settings, null), 800, 600);
		Rectangle second = MapPainter.menuEntryBounds(bounds, 1);
		Rectangle first = MapPainter.menuEntryBounds(bounds, 0);
		BufferedImage image = new BufferedImage(800, 600, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = image.createGraphics();
		painter.paint(g, new MapViewport.View(3222, 3218, 4, 800, 600), MapArea.SURFACE, 0, null,
			new java.awt.Point(second.x + second.width - 6, second.y + 4), true, settings, Progress.NONE, menu);
		g.dispose();
		// the same spot of each row's background: brighter in the row under the mouse
		int lit = image.getRGB(second.x + second.width - 4, second.y + 2) & 0xFF;
		int plain = image.getRGB(first.x + first.width - 4, first.y + 2) & 0xFF;
		assertTrue(lit + " vs " + plain, lit > plain + 20);
	}

	private static BufferedImage paintMenu(MapPainter painter, java.awt.Point mouse, MapPainter.Selection menu)
	{
		BufferedImage image = new BufferedImage(800, 600, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = image.createGraphics();
		painter.paint(g, new MapViewport.View(3222, 3218, 4, 800, 600), MapArea.SURFACE, 0, null, mouse, true,
			settings(RoutingPlugin.NONE), Progress.NONE, menu);
		g.dispose();
		return image;
	}

	/** How many of the pixels of the menu's text in {@code alone} are not text in {@code with}, inside {@code where}. */
	private static int textLost(BufferedImage alone, BufferedImage with, Rectangle where)
	{
		int text = 0;
		int lost = 0;
		for (int y = where.y; y < where.y + where.height; y++)
		{
			for (int x = where.x; x < where.x + where.width; x++)
			{
				if ((alone.getRGB(x, y) >> 16 & 0xFF) > 200)
				{
					text++;
					lost += (with.getRGB(x, y) >> 16 & 0xFF) > 200 ? 0 : 1;
				}
			}
		}
		assertTrue("the menu's text is drawn: " + text, text > 50);
		return lost;
	}

	@Test
	public void theBarAndTheBuildingNoticeAreDrawnUnderTheRightClickMenu()
	{
		// neither takes a click, so an entry one of them covered was still chosen by a click on it, unread
		MapPainter painter = blankPainter(new MapIcons());
		MapSettings settings = settings(RoutingPlugin.NONE);
		// a tile's menu opened in the bottom left corner is pushed up to fit: its last entry is on the bar's strip
		MapPainter.Selection corner = new MapPainter.Selection(null, true, 30, 585, new WorldPoint(3134, 3145, 0));
		List<MapPainter.MenuEntry> entries = MapPainter.menuEntries(corner, settings, null);
		Rectangle last = MapPainter.menuEntryBounds(MapPainter.menuBounds(corner, MapPainter.menuTitle(corner,
			Progress.NONE, settings.getFloorNumbers(), null), entries, 800, 600), entries.size() - 1);
		assertEquals("the last entry reaches the bottom edge", 600, last.y + last.height);
		// the pointer on the map beside the menu: the bar shows its tile
		assertEquals("the bar's text over \"Report a problem here\"", 0, textLost(paintMenu(painter, null, corner),
			paintMenu(painter, new java.awt.Point(400, 300), corner), last));

		// a menu opened on the notice shown while the whole map is first built
		MapPainter.Selection top = new MapPainter.Selection(null, true, 100, 60, new WorldPoint(3134, 3145, 0));
		Rectangle menu = MapPainter.menuBounds(top, MapPainter.menuTitle(top, Progress.NONE,
			settings.getFloorNumbers(), null), MapPainter.menuEntries(top, settings, null), 800, 600);
		BufferedImage alone = paintMenu(painter, null, top);
		painter.setToPrepare(() -> 1234, () -> false);
		assertEquals("the notice over the menu", 0, textLost(alone, paintMenu(painter, null, top), menu));
	}

	@Test
	public void aTileWithNoIconRoutesAndTakesAMarker()
	{
		MapPainter.Selection tile = new MapPainter.Selection(null, true, 10, 10, new WorldPoint(3222, 3218, 1));
		List<MapPainter.MenuEntry> entries = MapPainter.menuEntries(tile, settings(RoutingPlugin.SHORTEST_PATH));
		assertEquals(5, entries.size());
		assertEquals(MapPainter.Action.ROUTE, entries.get(0).getAction());
		// after the route's two: the teleports nearest this tile (owner, 2026-11-29)
		assertEquals(MapPainter.Action.TELEPORTS, entries.get(2).getAction());
		assertEquals("Route here (Shortest Path)", entries.get(0).getText());
		// GPS is no choice since 1.4 (owner, 2026-11-29: "it doesn't currently work for route with"): it gives no
		// plugin its path, so the map could not draw its route. A setting saved as GPS reads as the default
		assertEquals(2, RoutingPlugin.values().length);
		assertEquals("3222, 3218, Floor 2", MapPainter.menuTitle(tile, Progress.NONE, FloorNumbers.GROUND_IS_FIRST));
		assertEquals("3222, 3218, Floor 1", MapPainter.menuTitle(tile, Progress.NONE,
			FloorNumbers.FIRST_ABOVE_GROUND));
		List<MapPainter.MenuEntry> plain = MapPainter.menuEntries(tile, settings(RoutingPlugin.NONE));
		assertEquals(3, plain.size());
		assertEquals("Nearby teleports", plain.get(0).getText());
		assertEquals("Add marker here", plain.get(1).getText());
		assertEquals("Report a problem here", plain.get(2).getText());
	}

	@Test
	public void theBarGivesTheGamesTileInPrifddinas()
	{
		java.awt.Point middle = new java.awt.Point(400, 300);
		// inside the walls the city's own tile, 1024 east and 2752 north of where the map draws it: the tile the
		// right-click menu's name row, an icon's box and a report give for the same spot
		String bar = MapPainter.barText(new MapViewport.View(2239.5, 3313.5, 4, 800, 600), middle, false, false);
		assertEquals("3263, 6065", bar);
		assertEquals(bar, MapPainter.menuTitle(new MapPainter.Selection(null, true, 400, 300,
			new WorldPoint(2239, 3313, 0)), Progress.NONE, FloorNumbers.GROUND_IS_FIRST));
		// outside the walls the tile as it is
		assertEquals("2170, 3313", MapPainter.barText(new MapViewport.View(2170.5, 3313.5, 4, 800, 600), middle, false,
			false));
		// and the text keeps its form, with the zoom after it
		assertEquals("3222, 3218    Zoom " + MapViewport.levelOf(4), MapPainter.barText(
			new MapViewport.View(3222.5, 3218.5, 4, 800, 600), middle, false, true));
	}

	@Test
	public void aReportSaysWhatIsThereAndWhere()
	{
		MapPainter.Selection tile = new MapPainter.Selection(null, true, 10, 10, new WorldPoint(3222, 3218, 1));
		assertEquals("3222, 3218, Floor 2, near Lumbridge", MapPainter.spotText(tile, Progress.NONE,
			FloorNumbers.GROUND_IS_FIRST, "Lumbridge"));
		MapSpot furnace = MapSpot.icon(2929, 10461, 0, 0, 1059);
		MapPainter.Selection on = new MapPainter.Selection(furnace, true, 100, 100, new WorldPoint(2930, 10460, 0));
		assertEquals("Ancient Furnace at 2929, 10461, Ground floor", MapPainter.spotText(on, Progress.NONE,
			FloorNumbers.GROUND_IS_FIRST, null));
		// no place name within reach (or none loaded yet): the tile alone, never "near" its own coordinates
		assertNull(SearchSpots.placeName(new WorldPoint(3100, 3900, 0), java.util.Collections.emptyList()));
		assertEquals("3100, 3900, Ground floor", MapPainter.spotText(new MapPainter.Selection(null, true, 10, 10,
			new WorldPoint(3100, 3900, 0)), Progress.NONE, FloorNumbers.GROUND_IS_FIRST,
			SearchSpots.placeName(new WorldPoint(3100, 3900, 0), java.util.Collections.emptyList())));
		String url = AdvancedMapPlugin.reportUrl("3222, 3218, Floor 2, near Lumbridge");
		assertTrue(url, url.startsWith(AdvancedMapPlugin.GITHUB_URL + "/issues/new?title=Map%3A+3222%2C+3218%2C+Floor+2"));
		assertTrue(url, url.contains("&body=Where%3A+3222") && url.contains("Advanced+Map+" + WhatsNew.VERSION));
		// a marker's own menu has none: it is the player's
		MapPins.Pin pin = new MapPins.Pin(new WorldPoint(3222, 3218, 0), null, new MapPins.Marker("m", new WorldPoint(
			3222, 3218, 0), MarkerIcons.Design.values()[0], 0, "", ""), "", "", null, false, null);
		assertTrue(MapPainter.menuEntries(tile, settings(RoutingPlugin.NONE), pin).stream()
			.noneMatch(e -> e.getAction() == MapPainter.Action.REPORT));
		// another plugin's pin (Sailing's charting spot) is a spot like any other: the owner found it offered only the
		// route (2026-11-07)
		MapPins.Pin other = new MapPins.Pin(new WorldPoint(3222, 3218, 0), new BufferedImage(8, 8,
			BufferedImage.TYPE_INT_ARGB), null, "Charting spot", "Current duck", null, false, null);
		List<MapPainter.MenuEntry> onOther = MapPainter.menuEntries(tile, settings(RoutingPlugin.SHORTEST_PATH), other);
		assertTrue(onOther.stream().anyMatch(e -> e.getAction() == MapPainter.Action.REPORT));
		assertTrue(onOther.stream().anyMatch(e -> e.getAction() == MapPainter.Action.ADD_MARKER));
	}

	@Test
	public void aBusyClipboardLeavesTheReportWithoutItsPictureAndThrowsNothing() throws Exception
	{
		BufferedImage picture = new BufferedImage(8, 8, BufferedImage.TYPE_INT_ARGB);
		java.awt.datatransfer.Clipboard free = new java.awt.datatransfer.Clipboard("free");
		AdvancedMapPlugin.copy(free, picture);
		assertEquals(picture, free.getContents(null).getTransferData(java.awt.datatransfer.DataFlavor.imageFlavor));
		// Windows refuses while another program has the clipboard open: thrown on, it ended the render thread and
		// RuneLite logged an uncaught exception
		java.awt.datatransfer.Clipboard busy = new java.awt.datatransfer.Clipboard("busy")
		{
			@Override
			public synchronized void setContents(java.awt.datatransfer.Transferable contents,
				java.awt.datatransfer.ClipboardOwner owner)
			{
				throw new IllegalStateException("cannot open system clipboard");
			}
		};
		AdvancedMapPlugin.copy(busy, picture);
	}

	@Test
	public void aRightClickedTileDrawsWithIconsOnScreen()
	{
		// a tile's selection has no icon; drawing the icons beside it once threw on every frame
		MapPainter painter = new MapPainter(null, null, new MapIcons(), null, null, new SideList(), new MapSearch());
		MapPainter.Selection tile = new MapPainter.Selection(null, true, 10, 10, new WorldPoint(3222, 3218, 0));
		List<MapIcons.Shown> shown = Collections.singletonList(new MapIcons.Shown(MapSpot.teleport(Teleport.named("VARROCK")),
			new Rectangle(100, 100, 12, 12), MapIcons.Look.NORMAL));
		BufferedImage image = new BufferedImage(200, 200, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = image.createGraphics();
		painter.drawIcons(g, shown, tile);
		g.dispose();
	}

	/** Game data with nothing in it. */
	static final class NoSource implements com.advancedmap.cache.MapSource
	{
		@Override
		public com.advancedmap.cache.Region region(int regionX, int regionY)
		{
			return null;
		}

		@Override
		public long regionHash(int regionX, int regionY)
		{
			return 0;
		}

		@Override
		public com.advancedmap.cache.UnderlayDefinition underlay(int id)
		{
			return null;
		}

		@Override
		public com.advancedmap.cache.OverlayDefinition overlay(int id)
		{
			return null;
		}

		@Override
		public com.advancedmap.cache.ObjectDefinition object(int id)
		{
			return null;
		}

		@Override
		public int textureColor(int textureId)
		{
			return 0;
		}

		@Override
		public com.advancedmap.cache.MapSprite mapScene(int index)
		{
			return null;
		}

		@Override
		public com.advancedmap.cache.MapSprite areaIcon(int areaId)
		{
			return null;
		}
	}

	/** A painter over a world with no regions drawn, its pictures made on the calling thread. */
	static MapPainter blankPainter(MapIcons icons)
	{
		return blankPainter(icons, new MapMessages((at, zoom) ->
		{
		}), new MapFilters());
	}

	/** As above, with the layers and the Filters list a test puts or opens itself. */
	static MapPainter blankPainter(MapIcons icons, MapMessages messages, MapFilters filters)
	{
		return blankPainter(icons, messages, filters, new MapSearch());
	}

	/** As above, with the search a test types in itself. */
	static MapPainter blankPainter(MapIcons icons, MapMessages messages, MapFilters filters, MapSearch search)
	{
		com.advancedmap.cache.MapSource none = new NoSource();
		java.util.concurrent.ExecutorService direct = new java.util.concurrent.AbstractExecutorService()
		{
			@Override
			public void execute(Runnable command)
			{
				command.run();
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
			public boolean awaitTermination(long timeout, java.util.concurrent.TimeUnit unit)
			{
				return true;
			}
		};
		return new MapPainter(new RegionImages(none, direct, icons), messages, icons, new MapLabels(), filters,
			new SideList(), search);
	}

	/** Paints a frame with the mouse at a point, twice, the hover delay apart, and returns the second. */
	private static BufferedImage restOn(MapPainter painter, MapViewport.View view, java.awt.Point mouse)
		throws InterruptedException
	{
		BufferedImage image = new BufferedImage(view.width, view.height, BufferedImage.TYPE_INT_RGB);
		for (int i = 0; i < 2; i++)
		{
			Graphics2D g = image.createGraphics();
			painter.paint(g, view, MapArea.SURFACE, 0, null, mouse, true, settings(RoutingPlugin.NONE), Progress.NONE,
				null);
			g.dispose();
			if (i == 0)
			{
				Thread.sleep(MapPainter.HOVER_NANOS / 1_000_000 + 50);
			}
		}
		return image;
	}

	private static int differences(BufferedImage a, BufferedImage b, Rectangle where)
	{
		int count = 0;
		for (int y = where.y; y < where.y + where.height; y++)
		{
			for (int x = where.x; x < where.x + where.width; x++)
			{
				count += a.getRGB(x, y) != b.getRGB(x, y) ? 1 : 0;
			}
		}
		return count;
	}

	@Test
	public void restingOnAnIconShowsItsBoxUnlessOffOrDragging() throws InterruptedException
	{
		MapIcons icons = new MapIcons();
		MapViewport.View view = new MapViewport.View(Teleport.named("VARROCK").getLocation().getX(),
			Teleport.named("VARROCK").getLocation().getY(), 4, 500, 400);
		MapIcons.Shown varrock = null;
		for (MapIcons.Shown shown : icons.visible(view, MapArea.SURFACE, 0, settings(RoutingPlugin.NONE), Progress.NONE))
		{
			if (shown.getSpot().getTeleport() == Teleport.named("VARROCK"))
			{
				varrock = shown;
			}
		}
		java.awt.Point on = new java.awt.Point((int) varrock.getBounds().getCenterX(),
			(int) varrock.getBounds().getCenterY());
		// right of the icon, where its box goes, above the bar along the bottom
		Rectangle beside = new Rectangle(on.x + 12, 50, 120, 250);

		MapPainter off = blankPainter(icons);
		BufferedImage plain = restOn(off, view, on);

		MapPainter hover = blankPainter(icons);
		hover.setInfoOnHover(true);
		assertTrue(differences(plain, restOn(hover, view, on), beside) > 500);

		MapPainter dragging = blankPainter(icons);
		dragging.setInfoOnHover(true);
		dragging.setDragging(true);
		assertEquals(0, differences(plain, restOn(dragging, view, on), beside));

		// the mouse on a button: no box, though an icon may be under it
		MapPainter onButton = blankPainter(icons);
		onButton.setInfoOnHover(true);
		Rectangle locate = MapPainter.buttons(500, 400, true).get(MapPainter.Button.LOCATE);
		BufferedImage away = restOn(off, view, new java.awt.Point(locate.x + 4, locate.y + 4));
		assertEquals(0, differences(away, restOn(onButton, view, new java.awt.Point(locate.x + 4, locate.y + 4)),
			new Rectangle(0, 50, 500, 250)));
	}

	/**
	 * The marker box sits at the top right, where a hover's list is drawn too: while the box is open nothing is drawn
	 * over it. A player adding a marker has the pointer on the map, and in 1.2, with a monster or ground item under
	 * it nearly everywhere when zoomed in, that list covered the box and the name being typed (Discord, 2026-11-17).
	 */
	@Test
	public void aHoversListIsNotDrawnOverTheOpenMarkerBox() throws InterruptedException
	{
		Transports.load();
		MapIcons icons = new MapIcons();
		icons.addSprite(0, com.advancedmap.cache.MapSprite.of(15, 15, 0, 0, 1, 1, new int[]{0xFFFFFF}));
		MapSpot carpet = MapSpot.icon(3312, 3107, 0, 0, 1104);
		icons.addRegion(3312 >> 6 << 8 | 3107 >> 6, Collections.singletonList(carpet));
		MapViewport.View view = new MapViewport.View(3312 + 60, 3107, 4, 800, 600);
		java.awt.Point on = new java.awt.Point((int) Math.round(view.screenX(3312.5)),
			(int) Math.round(view.screenY(3107.5)));
		java.awt.Point away = new java.awt.Point(on.x, on.y + 200);
		MarkerEditor editor = new MarkerEditor();
		editor.create(new WorldPoint(3300, 3100, 0));
		editor.type('B');
		Rectangle box = MarkerEditor.layout(MapPainter.buttons(800, 600, true)).getPanel();

		MapPainter painter = blankPainter(icons);
		painter.setInfoOnHover(true);
		painter.setPins(new MapPins(), editor);
		// the transport's list and its lines both reach into the box's corner of the map
		// the transport's list and its lines both reach into the box's corner of the map. What is left to differ: the
		// name's cursor as it blinks, and a line's end faintly through the box's fill, as the map shows through it
		BufferedImage elsewhere = restOn(painter, view, away);
		BufferedImage resting = restOn(painter, view, on);
		int plain = 0;
		for (int y = box.y; y < box.y + box.height; y++)
		{
			for (int x = box.x; x < box.x + box.width; x++)
			{
				int a = elsewhere.getRGB(x, y);
				int b = resting.getRGB(x, y);
				plain += Math.abs((a >> 16 & 255) - (b >> 16 & 255)) > 24 || Math.abs((a >> 8 & 255) - (b >> 8 & 255)) > 24
					|| Math.abs((a & 255) - (b & 255)) > 24 ? 1 : 0;
			}
		}
		assertTrue("the marker box is drawn over what a hover draws: " + plain, plain <= 12);
	}

	/**
	 * Nor over the open menu and its page, the open Filters list or what the search lists under its box. On a narrow
	 * map all of them reach the top right corner, and a hover's list covered the page being read (What's new, popped up
	 * after an update), the Filters' switches and search box, or the notes at the end of the first results. On a map
	 * wide enough the list is still drawn, beside them.
	 */
	@Test
	public void aHoversListIsNotDrawnOverTheOpenMenuPageOrTheFiltersList() throws InterruptedException
	{
		Transports.load();
		// {the map's width, 0 with What's new open, 1 with the Filters list, 2 with search results, 3 with the menu
		// and no page (its list reaches the corner only in a window under 456 wide), 1 when the list has room beside it}
		for (int[] each : new int[][]{{765, 0, 0}, {1125, 0, 0}, {1126, 0, 1}, {508, 1, 0}, {653, 1, 0}, {654, 1, 1},
			{508, 2, 0}, {834, 2, 0}, {835, 2, 1}, {455, 3, 0}, {456, 3, 1}})
		{
			int width = each[0];
			MapIcons icons = new MapIcons();
			icons.addSprite(0, com.advancedmap.cache.MapSprite.of(15, 15, 0, 0, 1, 1, new int[]{0xFFFFFF}));
			MapSpot carpet = MapSpot.icon(3312, 3107, 0, 0, 1104);
			icons.addRegion(3312 >> 6 << 8 | 3107 >> 6, Collections.singletonList(carpet));
			// the carpet at the left edge: under the menu, left of its page and of the Filters list
			MapViewport.View view = new MapViewport.View(3312.5 + (width / 2.0 - 40) / 4, 3107.5 + 25, 4, width, 600);
			java.awt.Point on = new java.awt.Point((int) Math.round(view.screenX(3312.5)),
				(int) Math.round(view.screenY(3107.5)));
			MapFilters filters = new MapFilters();
			MapSearch search = new MapSearch();
			MapPainter painter = blankPainter(icons, new MapMessages((at, zoom) ->
			{
			}), filters, search);
			painter.setInfoOnHover(true);
			if (each[1] == 1)
			{
				filters.setOpen(true);
			}
			else if (each[1] == 2)
			{
				search.setFocused(true);
				search.type('c', Collections.singletonList(new MapSearch.Entry(MapSearch.Kind.PLACE, "Cow field", "Place",
					Collections.singletonList(new WorldPoint(3200, 3200, 0)), Collections.emptyList(), null)), null);
				assertEquals(1, search.results().size());
			}
			else
			{
				MapMenu menu = new MapMenu(() -> "saved", () -> new MapMenu.Build(1, 0, false, false, 0, false));
				if (each[1] == 3)
				{
					menu.setOpen(true);
				}
				else
				{
					menu.popUp(MapMenu.Page.WHATS_NEW);
				}
				painter.setMenu(menu);
			}
			// where the list goes: its title and first rows, well above the carpet's own box and lines
			Rectangle list = new Rectangle(width - 248, 42, 240, 90);
			int drawn = differences(restOn(painter, view, new java.awt.Point(on.x, on.y + 100)),
				restOn(painter, view, on), list);
			String where = width + " wide, " + new String[]{"What's new", "Filters", "search results", "the menu alone"}[each[1]]
				+ " open: " + drawn;
			if (each[2] == 1)
			{
				assertTrue(where, drawn > 500);
			}
			else
			{
				assertEquals(where, 0, drawn);
			}
		}
	}

	/** How many pixels of an area differ plainly (by more than 24 on a channel), all of them or the lines' yellow only. */
	private static int plainDifferences(BufferedImage a, BufferedImage b, Rectangle where, boolean linesOnly)
	{
		int count = 0;
		for (int y = where.y; y < where.y + where.height; y++)
		{
			for (int x = where.x; x < where.x + where.width; x++)
			{
				Color before = new Color(a.getRGB(x, y));
				Color after = new Color(b.getRGB(x, y));
				boolean differs = Math.abs(before.getRed() - after.getRed()) > 24
					|| Math.abs(before.getGreen() - after.getGreen()) > 24
					|| Math.abs(before.getBlue() - after.getBlue()) > 24;
				boolean line = after.getRed() > 200 && after.getGreen() > 150 && after.getBlue() < 120;
				count += differs && (line || !linesOnly) ? 1 : 0;
			}
		}
		return count;
	}

	/**
	 * A hovered transport's dashed lines are drawn where a click's are, with the map's other lines: they were drawn
	 * last, across the top row's buttons and the search box every time, and through the text of an open list or page.
	 */
	@Test
	public void aHoveredTransportsLinesGoUnderTheButtonsAndTheOpenMenu() throws InterruptedException
	{
		Transports.load();
		MapIcons icons = new MapIcons();
		// the Wilderness obelisk furthest south (level 13, at 3156, 3620): its lines fan out north to the other five
		MapSpot obelisk = null;
		for (MapIcons.Shown shown : icons.visible(new MapViewport.View(3156, 3660, 4, 800, 600), MapArea.SURFACE, 0,
			settings(RoutingPlugin.NONE), Progress.NONE))
		{
			if (obelisk == null && shown.getSpot().getTeleport() != null && !Transports.from(shown.getSpot()).isEmpty())
			{
				obelisk = shown.getSpot();
			}
		}
		Map<MapPainter.Button, Rectangle> buttons = MapPainter.buttons(800, 600, true);

		// the menu open, the obelisk below its list: no line crosses the list
		MapViewport.View left = new MapViewport.View(obelisk.getX() + 75, 3660, 4, 800, 600);
		java.awt.Point on = new java.awt.Point((int) Math.round(left.screenX(obelisk.getX() + 0.5)),
			(int) Math.round(left.screenY(obelisk.getY() + 0.5)));
		MapMenu menu = new MapMenu(() -> "", () -> new MapMenu.Build(1, 0, false, false, 0, false));
		menu.setOpen(true);
		MapPainter withMenu = blankPainter(icons);
		withMenu.setInfoOnHover(true);
		withMenu.setMenu(menu);
		Rectangle list = menu.layout(buttons, 800, 600).getMenu();
		assertTrue("the obelisk is under the menu's list", on.y > list.y + list.height && on.x < list.x + list.width);
		BufferedImage away = restOn(withMenu, left, new java.awt.Point(on.x + 150, on.y + 100));
		assertEquals("the menu's list is as it was", 0, plainDifferences(away, restOn(withMenu, left, on), list, false));

		// the menu closed, the obelisk in the middle: the lines pass under the top row. A button's fill lets the map
		// show through, a click's line too, so only a line in its own color counts as drawn over it
		MapViewport.View middle = new MapViewport.View(obelisk.getX(), 3660, 4, 800, 600);
		on = new java.awt.Point((int) Math.round(middle.screenX(obelisk.getX() + 0.5)),
			(int) Math.round(middle.screenY(obelisk.getY() + 0.5)));
		MapPainter painter = blankPainter(icons);
		painter.setInfoOnHover(true);
		away = restOn(painter, middle, new java.awt.Point(on.x + 150, on.y + 100));
		BufferedImage resting = restOn(painter, middle, on);
		assertTrue("the lines are drawn", plainDifferences(away, resting, new Rectangle(0, 60, 800, 300), true) > 100);
		assertEquals("none over the Icons button", 0,
			plainDifferences(away, resting, buttons.get(MapPainter.Button.ICONS), true));
		assertEquals("none over the search box", 0,
			plainDifferences(away, resting, MapSearch.layout(buttons, 800, 0).getBox(), true));
	}

	@Test
	public void theArrowToThePlayerStopsShortOfTheMapsButtons()
	{
		// the owner, 2026-11-17: the player's indicator too is not to go under a UI element of the map
		for (int width : new int[]{800, 300})
		{
			// 300 wide: the search box has moved under the top row
			MapViewport.View view = new MapViewport.View(3222.5, 3218.5, 4, width, 600);
			for (boolean window : new boolean[]{false, true})
			{
				List<Rectangle> controls = MapPainter.spaceTaken(MapPainter.buttons(width, 600, window));
				controls.add(MapSearch.layout(MapPainter.buttons(width, 600, window), width, 0).getBox());
				for (int angle = 0; angle < 360; angle++)
				{
					WorldPoint far = new WorldPoint(3222 + (int) (Math.cos(Math.toRadians(angle)) * 300),
						3218 + (int) (Math.sin(Math.toRadians(angle)) * 300), 0);
					Rectangle at = MapPainter.playerArrow(view, MapArea.SURFACE, far, true, window);
					for (Rectangle control : controls)
					{
						assertFalse(width + " " + angle + " " + at + " on " + control, control.intersects(at));
					}
					assertTrue(at.y + at.height <= 600 - MapPainter.BAR_ROOM);
				}
			}
		}
		// the bar of text along the bottom is no taller than the room left for it
		BufferedImage image = new BufferedImage(10, 10, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = image.createGraphics();
		assertTrue(MapPainter.barBounds(g, new MapViewport.View(3222.5, 3218.5, 4, 800, 600), "x").height
			<= MapPainter.BAR_ROOM);
		g.dispose();
	}

	@Test
	public void restingOnATransportShowsTheListAClickOpensAtTheTopRight() throws InterruptedException
	{
		// the owner, 2026-11-07: "i want to see that box at the top right on hover, not just the lines"
		Transports.load();
		MapIcons icons = new MapIcons();
		icons.addSprite(0, com.advancedmap.cache.MapSprite.of(15, 15, 0, 0, 1, 1, new int[]{0xFFFFFF}));
		// the magic carpet by the Shantay Pass: to Bedabin Camp, Pollnivneach and Uzer
		MapSpot carpet = MapSpot.icon(3312, 3107, 0, 0, 1104);
		assertFalse(Transports.from(carpet).isEmpty());
		icons.addRegion(3312 >> 6 << 8 | 3107 >> 6, Collections.singletonList(carpet));
		// the carpet well left of the middle, so its own box stays clear of the list's corner
		MapViewport.View view = new MapViewport.View(3312 + 60, 3107, 4, 800, 600);
		java.awt.Point on = new java.awt.Point((int) Math.round(view.screenX(3312.5)),
			(int) Math.round(view.screenY(3107.5)));
		Rectangle corner = new Rectangle(560, 60, 230, 120);

		MapPainter off = blankPainter(icons);
		MapPainter hover = blankPainter(icons);
		hover.setInfoOnHover(true);
		assertTrue(differences(restOn(off, view, on), restOn(hover, view, on), corner) > 500);
	}

	/** Owner, 2026-12-13, issue 9: "should it be showing the player icon on every floor?", "Yes, fade it". */
	@Test
	public void thePlayersMarkerIsSeeThroughOnAFloorTheyAreNotOn()
	{
		// open sea: no teleport's or icon's own blue beside it
		WorldPoint upstairs = new WorldPoint(3500, 2500, 1);
		int own = bluest(upstairs, 1);
		int ground = bluest(upstairs, 0);
		int none = bluest(null, 0);
		assertEquals("its own floor: the color as set", 255, own);
		assertTrue("another floor: there, but fainter: " + ground + ", without them " + none, ground > none + 40 && ground < own - 80);
	}

	/** The bluest pixel around the middle of a map drawn on a floor, the player's marker being blue there. */
	private static int bluest(WorldPoint player, int plane)
	{
		BufferedImage image = new BufferedImage(800, 600, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = image.createGraphics();
		blankPainter(new MapIcons()).paint(g,
			new MapViewport.View(3500.5, 2500.5, 4, 800, 600), MapArea.SURFACE, plane, player, null, true,
			settings(RoutingPlugin.NONE), Progress.NONE, null);
		g.dispose();
		int most = 0;
		for (int x = 385; x < 416; x++)
		{
			for (int y = 285; y < 316; y++)
			{
				Color at = new Color(image.getRGB(x, y));
				most = at.getRed() < 60 && at.getGreen() < 60 ? Math.max(most, at.getBlue()) : most;
			}
		}
		return most;
	}

	@Test
	public void theArrowToThePlayerSitsAtTheEdgeTowardThemOnlyWhenTheyAreOutOfView()
	{
		MapViewport.View view = new MapViewport.View(3222, 3218, 4, 800, 600);
		// in view: no arrow
		assertNull(MapPainter.playerArrow(view, MapArea.SURFACE, new WorldPoint(3230, 3220, 0), true, false));
		// far east: on the right edge, about level with the middle
		Rectangle east = MapPainter.playerArrow(view, MapArea.SURFACE, new WorldPoint(3500, 3218, 0), true, false);
		assertTrue(east.getCenterX() > 750 && east.getCenterX() < 800);
		assertTrue(Math.abs(east.getCenterY() - 300) < 30);
		// far north-west: the top-left corner, below the buttons along the top
		Rectangle northWest = MapPainter.playerArrow(view, MapArea.SURFACE, new WorldPoint(2900, 3600, 0), true, false);
		assertTrue(northWest.getCenterX() < 400 && northWest.getCenterY() >= MapPainter.BUTTON_HEIGHT + 8);
		// off, on the other map, or not logged in: none
		assertNull(MapPainter.playerArrow(view, MapArea.SURFACE, new WorldPoint(3500, 3218, 0), false, false));
		assertNull(MapPainter.playerArrow(view, MapArea.SURFACE, new WorldPoint(3500, 9800, 0), true, false));
		assertNull(MapPainter.playerArrow(view, MapArea.SURFACE, null, true, false));
	}

	/** What a layer changes in a frame of a map: how many pixels, and the first and the last row with one. */
	private static int[] drawnBy(MapLayer layer, MapViewport.View view, MapArea area)
	{
		return drawnBy(layer, view, area, 0);
	}

	private static int[] drawnBy(MapLayer layer, MapViewport.View view, MapArea area, int plane)
	{
		MapMessages messages = new MapMessages((at, zoom) ->
		{
		});
		MapPainter painter = blankPainter(new MapIcons(), messages, new MapFilters());
		BufferedImage[] frames = new BufferedImage[2];
		for (int i = 0; i < 2; i++)
		{
			frames[i] = new BufferedImage(view.width, view.height, BufferedImage.TYPE_INT_RGB);
			Graphics2D g = frames[i].createGraphics();
			painter.paint(g, view, area, plane, null, null, true, settings(RoutingPlugin.NONE), Progress.NONE, null);
			g.dispose();
			messages.put(layer);
		}
		int[] drawn = {0, -1, -1};
		for (int y = 0; y < view.height; y++)
		{
			for (int x = 0; x < view.width; x++)
			{
				if (frames[0].getRGB(x, y) != frames[1].getRGB(x, y))
				{
					drawn[0]++;
					drawn[1] = drawn[1] < 0 ? y : drawn[1];
					drawn[2] = y;
				}
			}
		}
		return drawn;
	}

	/**
	 * A route, a search's dots, a Slayer task's marks and another plugin's lines are kept to the map their tiles are
	 * on, as icons, markers and the player are. Zoomed far out, or at a map's edge, the view reaches past the map, and
	 * the other map's were drawn in the dark beside it, where their coordinates fall.
	 */
	@Test
	public void aLayerIsDrawnOnlyOnTheMapItsTilesAreOn()
	{
		// a route on the surface north of Varrock, and the underground map zoomed all the way out at its south edge:
		// the view reaches 1,400 tiles past the edge, to where the route's tiles would be
		List<WorldPoint> path = new java.util.ArrayList<>();
		for (int i = 0; i <= 47; i++)
		{
			path.add(new WorldPoint(3212 - i, 3424 + i, 0));
		}
		MapViewport under = MapArea.UNDERGROUND.newViewport();
		under.setZoom(MapViewport.MIN_ZOOM);
		under.centerOn(3200, 4224);
		assertEquals(0, drawnBy(ShortestPathRoute.layer(path), under.view(900, 700), MapArea.UNDERGROUND)[0]);

		// a search's dots in Zanaris, and the surface zoomed all the way out as it opens: none above its north edge
		MapViewport surface = MapArea.SURFACE.newViewport();
		surface.setZoom(MapViewport.MIN_ZOOM);
		MapLayer dots = SearchSpots.layer("advancedmap:search", java.util.Arrays.asList(new WorldPoint(2412, 4434, 0),
			new WorldPoint(2420, 4440, 0)));
		assertEquals(0, drawnBy(dots, surface.view(900, 700), MapArea.SURFACE)[0]);

		// another plugin's line from the surface to a dungeon: no line running off the top of the map
		MapViewport.View varrock = new MapViewport.View(3200.5, 3400.5, 2, 900, 700);
		MapLayer across = new MapLayer("other:across", 0, Collections.singletonList(new MapLayer.Line(
			java.util.Arrays.asList(new WorldPoint(3200, 3400, 0), new WorldPoint(3200, 9800, 0)), Color.RED, 3, false)),
			Collections.emptyList());
		assertEquals(0, drawnBy(across, varrock, MapArea.SURFACE)[0]);

		// a line that leaves for the other map and comes back: its two stretches here, and nothing between or beyond
		MapLayer back = new MapLayer("other:back", 0, Collections.singletonList(new MapLayer.Line(java.util.Arrays.asList(
			new WorldPoint(3150, 3400, 0), new WorldPoint(3200, 3400, 0), new WorldPoint(3200, 9800, 0),
			new WorldPoint(3250, 3400, 0), new WorldPoint(3300, 3400, 0)), Color.RED, 3, false)),
			Collections.emptyList());
		int[] stretches = drawnBy(back, varrock, MapArea.SURFACE);
		assertTrue("the stretches on this map are drawn: " + stretches[0], stretches[0] > 300 && stretches[0] < 1200);
		assertTrue("and only they: rows " + stretches[1] + " to " + stretches[2],
			stretches[1] >= 346 && stretches[2] <= 354);

		// on its own map the route is drawn as before, and so is a tile of Prifddinas, which is on the surface
		assertTrue(drawnBy(ShortestPathRoute.layer(path), new MapViewport.View(3200.5, 3440.5, 2, 900, 700),
			MapArea.SURFACE)[0] > 500);
		MapLayer city = SearchSpots.layer("advancedmap:search", Collections.singletonList(new WorldPoint(3263, 6065, 0)));
		assertTrue(drawnBy(city, new MapViewport.View(2239.5, 3313.5, 2, 900, 700), MapArea.SURFACE)[0] > 20);
	}

	/**
	 * A search's dots are on their own floor, as the map's icons are: the spectres upstairs in the Slayer Tower were
	 * dotted on the ground floor too, among the crawling hands (owner, 2026-11-18: per floor). The ground zoomed out
	 * shows every floor's, as it shows every floor's icons; another plugin's layer has no floor and is on each.
	 */
	@Test
	public void aSearchsDotsAreOnTheirOwnFloor()
	{
		WorldPoint upstairs = new WorldPoint(3428, 3543, 1);
		MapLayer dots = SearchSpots.layer(AdvancedMapPlugin.SEARCH_LAYER, Collections.singletonList(upstairs));
		MapViewport.View near = new MapViewport.View(3423.5, 3542.5, 8, 800, 600);
		assertEquals(0, drawnBy(dots, near, MapArea.SURFACE, 0)[0]);
		assertTrue(drawnBy(dots, near, MapArea.SURFACE, 1)[0] > 20);
		assertEquals(0, drawnBy(dots, near, MapArea.SURFACE, 2)[0]);
		MapViewport.View far = new MapViewport.View(3423.5, 3542.5, 2, 800, 600);
		assertTrue(drawnBy(dots, far, MapArea.SURFACE, 0)[0] > 20);
		assertTrue(drawnBy(dots, far, MapArea.SURFACE, 1)[0] > 20);
		assertEquals(0, drawnBy(dots, far, MapArea.SURFACE, 2)[0]);
		MapLayer other = SearchSpots.layer("otherplugin:dots", Collections.singletonList(upstairs));
		assertTrue(drawnBy(other, near, MapArea.SURFACE, 0)[0] > 20);
		assertTrue(drawnBy(other, near, MapArea.SURFACE, 3)[0] > 20);
	}

	static MapSettings settings(RoutingPlugin routing)
	{
		return settings(routing, ReadyRing.PULSE);
	}

	/** As above, with the ring on ready farming patches shown this way. */
	static MapSettings settings(RoutingPlugin routing, ReadyRing ring)
	{
		return settings(routing, ring, true);
	}

	/** As above, with a ready patch's icon kept in view far out or not. */
	static MapSettings settings(RoutingPlugin routing, ReadyRing ring, boolean readyIcon)
	{
		return new MapSettings(EnumSet.allOf(IconGroup.class), Collections.emptySet(), Collections.emptySet(), false,
			true, false, false, true, true, routing, FloorNumbers.GROUND_IS_FIRST, 100, true, true, true, true, 100, 100, PlayerMarker.CROSSHAIR, java.awt.Color.BLUE, 100, false, ring, java.awt.Color.MAGENTA, java.awt.Color.WHITE, readyIcon);
	}

	@Test
	public void theTeleportLimitIsARedDashedLineOnlyWhenZoomedIn()
	{
		// the level 20 limit across the middle of a 400 x 300 view, 4 px a tile
		MapViewport.View view = new MapViewport.View(3100, 3680, 4, 400, 300);
		BufferedImage image = draw(view);
		int lineRow = (int) Math.round(view.screenY(Wilderness.teleportLimitY(Wilderness.SURFACE, 20)));
		int red = 0;
		int gaps = 0;
		for (int x = 0; x < 300; x++)
		{
			if (isReddish(image.getRGB(x, lineRow)))
			{
				red++;
			}
			else
			{
				gaps++;
			}
		}
		assertTrue("a red line", red > 100);
		assertTrue("with gaps: dashed", gaps > 50);
		// no line where an ordinary level starts
		int levelRow = (int) Math.round(view.screenY(Wilderness.levelStartY(Wilderness.SURFACE, 19)));
		assertEquals(Color.BLACK.getRGB(), image.getRGB(200, levelRow));

		// zoomed out, nothing
		MapViewport.View far = new MapViewport.View(3100, 3680, MapPainter.WILDERNESS_ZOOM / 2, 400, 300);
		BufferedImage farImage = draw(far);
		for (int y = 0; y < 300; y++)
		{
			for (int x = 0; x < 400; x++)
			{
				assertEquals(Color.BLACK.getRGB(), farImage.getRGB(x, y));
			}
		}
	}

	private static BufferedImage draw(MapViewport.View view)
	{
		BufferedImage image = new BufferedImage(view.width, view.height, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = image.createGraphics();
		MapPainter.drawWilderness(g, view, MapArea.SURFACE, id -> false);
		g.dispose();
		return image;
	}

	@Test
	public void theWildernessIsNotDrawnFarFromIt()
	{
		MapViewport.View view = new MapViewport.View(3222, 3218, 4, 400, 300);
		BufferedImage image = new BufferedImage(400, 300, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = image.createGraphics();
		MapPainter.drawWilderness(g, view, MapArea.SURFACE, id -> false);
		g.dispose();
		for (int y = 0; y < 300; y++)
		{
			for (int x = 0; x < 400; x++)
			{
				assertEquals(Color.BLACK.getRGB(), image.getRGB(x, y));
			}
		}
	}

	private static boolean isReddish(int rgb)
	{
		Color c = new Color(rgb);
		return c.getRed() > 60 && c.getRed() > 2 * c.getGreen();
	}

	@Test
	public void inTheCavesTheLineCrossesOnlyRegionsTheGameHas()
	{
		// the Revenant Caves' level 20 limit (y 10080), the caves in region column 49 only
		MapViewport.View view = new MapViewport.View(3170, 10080, 2, 600, 200);
		int caves = 49;
		BufferedImage image = new BufferedImage(600, 200, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = image.createGraphics();
		MapPainter.drawWilderness(g, view, MapArea.UNDERGROUND, id -> (id >> 8) != caves);
		g.dispose();
		int row = (int) Math.round(view.screenY(Wilderness.teleportLimitY(Wilderness.UNDERGROUND, 20)));
		int inside = (int) Math.round(view.screenX(caves * 64 + 20));
		int outside = (int) Math.round(view.screenX(caves * 64 - 40));
		boolean red = false;
		for (int x = inside; x < inside + 20; x++)
		{
			red |= isReddish(image.getRGB(x, row));
		}
		assertTrue("a line across the caves", red);
		assertEquals("none over empty space", Color.BLACK.getRGB(), image.getRGB(outside, row));
	}

	@Test
	public void noCaveLineWestOfTheWildernessGodWarsDungeon()
	{
		// the level 30 line's row runs through the God Wars Dungeon (47, 158); every region there has a map here
		MapViewport.View view = new MapViewport.View(3008, 10160, 2, 600, 200);
		BufferedImage image = new BufferedImage(600, 200, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = image.createGraphics();
		MapPainter.drawWilderness(g, view, MapArea.UNDERGROUND, id -> false);
		g.dispose();
		int row = (int) Math.round(view.screenY(Wilderness.teleportLimitY(Wilderness.UNDERGROUND, 30)));
		for (int x = 0; x < (int) view.screenX(48 * 64); x++)
		{
			assertFalse("no line at x " + x, isReddish(image.getRGB(x, row)));
		}
		boolean east = false;
		for (int x = (int) view.screenX(48 * 64) + 2; x < 600; x++)
		{
			east |= isReddish(image.getRGB(x, row));
		}
		assertTrue("the line still runs east of it", east);
	}
	@Test
	public void everyButtonSaysWhatItDoes()
	{
		MapSettings settings = settings(RoutingPlugin.NONE);
		for (MapPainter.Button button : MapPainter.Button.values())
		{
			String tip = MapPainter.tip(button, MapArea.SURFACE, 0, false, settings, false, false);
			assertTrue(button + " has a tip", tip != null && !tip.isEmpty());
		}
		assertEquals("Show the underground map", MapPainter.tip(MapPainter.Button.AREA, MapArea.SURFACE, 0, false,
			settings, false, false));
		assertEquals("Back over the game", MapPainter.tip(MapPainter.Button.MODE, MapArea.SURFACE, 0, true, settings,
			false, false));
		assertEquals("Underground, below here", MapPainter.tip(MapPainter.Button.FLOOR_DOWN, MapArea.SURFACE, 0, false,
			settings, false, false));
		assertEquals("Down a floor", MapPainter.tip(MapPainter.Button.FLOOR_DOWN, MapArea.SURFACE, 1, false, settings,
			false, false));
	}

	@Test
	public void theBuildingNoticeCountsWhatIsLeftToBuild()
	{
		assertEquals("Building the map... 1,234 to go", MapPainter.noticeTitle(1234, false));
		// a map built before and built again (a game or plugin update left its pictures out of date) says so
		assertEquals("Rebuilding the map... 1,234 to go", MapPainter.noticeTitle(1234, true));
		assertTrue(MapPainter.NOTICE.get(0).startsWith("This is a one-time build"));
		assertEquals("In the background, after a game or plugin update.", MapPainter.REBUILD_NOTICE.get(0));
	}

	@Test
	public void aRebuildsNoticeIsNotTheFirstBuilds()
	{
		MapPainter painter = blankPainter(new MapIcons(), new MapMessages((at, zoom) ->
		{
		}), new MapFilters());
		MapViewport.View view = new MapViewport.View(3200.5, 3200.5, 2, 800, 600);
		BufferedImage[] frames = new BufferedImage[3];
		for (int i = 0; i < 3; i++)
		{
			boolean again = i == 2;
			if (i > 0)
			{
				painter.setToPrepare(() -> 1234, () -> again);
			}
			frames[i] = new BufferedImage(800, 600, BufferedImage.TYPE_INT_RGB);
			Graphics2D g = frames[i].createGraphics();
			painter.paint(g, view, MapArea.SURFACE, 0, null, null, true, settings(RoutingPlugin.NONE), Progress.NONE, null);
			g.dispose();
		}
		int first = 0;
		int rebuild = 0;
		for (int y = 0; y < 600; y++)
		{
			for (int x = 0; x < 800; x++)
			{
				first += frames[0].getRGB(x, y) != frames[1].getRGB(x, y) ? 1 : 0;
				rebuild += frames[1].getRGB(x, y) != frames[2].getRGB(x, y) ? 1 : 0;
			}
		}
		assertTrue("a notice while building", first > 500);
		assertTrue("and another text while building again: " + rebuild, rebuild > 100);
	}

	/** How many pixels of a picture are exactly one color: a label's own, its outline being black. */
	private static int pixels(BufferedImage image, Color color)
	{
		int count = 0;
		for (int y = 0; y < image.getHeight(); y++)
		{
			for (int x = 0; x < image.getWidth(); x++)
			{
				count += image.getRGB(x, y) == color.getRGB() ? 1 : 0;
			}
		}
		return count;
	}

	private static BufferedImage labelled(MapViewport.View view, MapLabels.Label... labels)
	{
		BufferedImage image = new BufferedImage(view.width, view.height, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = image.createGraphics();
		MapPainter.drawLabels(g, view, MapArea.SURFACE, java.util.Arrays.asList(labels), java.util.Collections.emptyList());
		g.dispose();
		return image;
	}

	/**
	 * Owner, 2026-11-30, with pictures of the whole surface: "unquiet ocean not visible at zoom 1", "western ocean not
	 * visible at zoom 2". Each was left out for a dozen pixels of the name beside it (The Great Conch's, Tirannwn's,
	 * at the game's own tiles for them). A kingdom's or a sea's name now moves aside first.
	 */
	@Test
	public void aKingdomsOrSeasNameMovesAsideBeforeItIsLeftOut()
	{
		Color land = new Color(0xFF981F);
		Color sea = new Color(0x00FFFF);
		MapLabels.Label tirannwn = new MapLabels.Label(java.util.Collections.singletonList("Tirannwn"), 2240, 3264,
			MapLabels.KINGDOM, land);
		MapLabels.Label ocean = new MapLabels.Label(java.util.Arrays.asList("Western", "Ocean"), 1996, 3331,
			MapLabels.KINGDOM, sea);
		MapViewport.View zoom2 = new MapViewport.View(2100, 3300, MapViewport.zoomOf(2), 900, 600);
		BufferedImage both = labelled(zoom2, tirannwn, ocean);
		assertTrue("the land's name", pixels(both, land) > 100);
		assertTrue("and the sea's beside it", pixels(both, sea) > 100);
		// moved, not drawn across the other: as many pixels of each as when it is alone
		assertEquals(pixels(labelled(zoom2, tirannwn), land), pixels(both, land));
		assertEquals(pixels(labelled(zoom2, ocean), sea), pixels(both, sea));
		// with no room within reach it is still left out: two names on one tile
		MapLabels.Label onIt = new MapLabels.Label(java.util.Arrays.asList("Western", "Ocean"), 2240, 3264,
			MapLabels.KINGDOM, sea);
		assertEquals(0, pixels(labelled(zoom2, tirannwn, onIt), sea));
		// a town's name stays on its town: beside a name already there it is left out, as before
		MapViewport.View close = new MapViewport.View(3222, 3218, 2, 500, 400);
		MapLabels.Label lumbridge = new MapLabels.Label(java.util.Collections.singletonList("Lumbridge"), 3222, 3218,
			MapLabels.TOWN, land);
		MapLabels.Label castle = new MapLabels.Label(java.util.Collections.singletonList("Castle"), 3230, 3218,
			MapLabels.TOWN, sea);
		assertEquals(0, pixels(labelled(close, lumbridge, castle), sea));
		assertTrue(pixels(labelled(close, castle), sea) > 20);
	}

	@Test
	public void noPlaceNameIsDrawnUnderTheBottomBarOrASpaceAlreadyTaken()
	{
		MapViewport.View view = new MapViewport.View(3222, 3218, 2, 500, 400);
		BufferedImage image = new BufferedImage(500, 400, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = image.createGraphics();
		g.setFont(FontManager.getRunescapeSmallFont());
		Rectangle bar = MapPainter.barBounds(g, view, "Drag to move, scroll to zoom, Esc to close");
		assertEquals(0, bar.x);
		assertTrue("as wide as its text, not the view", bar.width > 100 && bar.width < 400);
		assertEquals(400, bar.y + bar.height);
		// one name in the middle of the view, one on the bar's text along the bottom
		java.util.List<MapLabels.Label> labels = java.util.Arrays.asList(
			new MapLabels.Label(java.util.Collections.singletonList("Lumbridge"), 3222, 3218, MapLabels.TOWN, Color.WHITE),
			new MapLabels.Label(java.util.Collections.singletonList("Swamp"), (int) view.worldX(bar.width / 2),
				(int) view.worldY(bar.y + bar.height / 2), MapLabels.TOWN, Color.WHITE));
		MapPainter.drawLabels(g, view, MapArea.SURFACE, labels, java.util.Collections.singletonList(bar));
		g.dispose();
		boolean middle = false;
		boolean onBar = false;
		for (int y = 0; y < 400; y++)
		{
			for (int x = 0; x < 500; x++)
			{
				if (image.getRGB(x, y) != 0xFF000000)
				{
					if (y >= bar.y)
					{
						onBar = true;
					}
					else
					{
						middle = true;
					}
				}
			}
		}
		assertTrue("the name in the open is drawn", middle);
		assertFalse("the name under the bar's strip is not", onBar);
	}

	@Test
	public void theSearchBoxStartsRightAfterFiltersWithNoButtonBetween()
	{
		// the Slayer task moved into the Filters list: its button's square on the top row is the search box's again
		Map<MapPainter.Button, Rectangle> buttons = MapPainter.buttons(1280, 800, false);
		assertEquals(buttons.size(), MapPainter.spaceTaken(buttons).size());
		Rectangle filters = buttons.get(MapPainter.Button.FILTERS);
		Rectangle box = MapSearch.layout(MapPainter.buttons(560, 400, false), 560, 0).getBox();
		Rectangle small = MapPainter.buttons(560, 400, false).get(MapPainter.Button.FILTERS);
		assertEquals(small.y, box.y);
		assertTrue(box.x - (small.x + small.width) < MapPainter.BUTTON_HEIGHT);
		assertTrue(filters.x + filters.width < MapSearch.layout(buttons, 1280, 0).getBox().x);
	}

	@Test
	public void aPaintWithTheMenuOpenDrawsItsPageAndLeavesOutTheBar() throws InterruptedException
	{
		MapIcons icons = new MapIcons();
		MapPainter plain = blankPainter(icons);
		MapPainter withMenu = blankPainter(icons);
		MapMenu menu = new MapMenu(() -> "saved", () -> new MapMenu.Build(1, 0, false, false, 0, false));
		menu.setOpen(true);
		menu.setPage(MapMenu.Page.HELP);
		withMenu.setMenu(menu);
		MapViewport.View view = new MapViewport.View(3222, 3218, 4, 800, 400);
		// the pointer rests on the locate button, under the page that runs to the map's bottom on a map this short
		Rectangle up = MapPainter.buttons(800, 400, true).get(MapPainter.Button.LOCATE);
		java.awt.Point onButton = new java.awt.Point(up.x + 2, up.y + 2);
		BufferedImage without = restOn(plain, view, onButton);
		BufferedImage with = restOn(withMenu, view, onButton);
		MapMenu.Layout layout = menu.layout(MapPainter.buttons(800, 400, true), 800, 400);
		Rectangle page = layout.getContent();
		assertTrue("the page covers the button", page.contains(onButton));
		assertTrue("the page is drawn", differences(with, without, page) > 0);
		// the bar along the bottom is left out while the menu is open: the map shows there instead
		Rectangle barLeft = new Rectangle(0, view.height - 18, Math.max(8, page.x - 2), 14);
		assertTrue("the bar is gone", differences(with, without, barLeft) > 0);
		// and the painter is none the worse for it: with the menu closed and the pointer off the map (no tip timers
		// to differ by), it paints what the plain one paints
		menu.setOpen(false);
		assertEquals(0, differences(restOn(withMenu, view, null), restOn(plain, view, null),
			new Rectangle(0, 0, view.width, view.height)));
	}

	private static boolean isRing(BufferedImage picture, int x, int y)
	{
		java.awt.Color at = new java.awt.Color(picture.getRGB(x, y));
		return at.getRed() > 200 && at.getGreen() < 120 && at.getBlue() < 120;
	}

	@Test
	public void aReportsRingIsOnTheTileWhereverTheViewHasIt()
	{
		// a tile right-clicked at 600, 300, and the view moved under the open menu before "Report a problem here" was
		// chosen (the map following a runner four tiles east, the wheel turned): the ring stayed at 600, 300, round
		// another tile than the one the report names
		MapPainter painter = blankPainter(new MapIcons());
		Graphics2D like = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB).createGraphics();
		WorldPoint tile = new WorldPoint(3272, 3218, 0);
		BufferedImage moved = painter.picture(like, new MapViewport.View(3276.5, 3218.5, 8, 1200, 600), MapArea.SURFACE,
			0, null, false, settings(RoutingPlugin.NONE), Progress.NONE, tile);
		assertTrue("round the tile, now at 568, 300", isRing(moved, 568 + 14, 300));
		assertFalse("not where it was right-clicked", isRing(moved, 600 + 14, 300));
		// the view has left the tile behind: the ring is whole, at the edge toward it, where a pin kept at the edge
		// is drawn (another plugin's arrow to a spot off the screen is reported there)
		BufferedImage left = painter.picture(like, new MapViewport.View(3400.5, 3218.5, 8, 1200, 600), MapArea.SURFACE,
			0, null, false, settings(RoutingPlugin.NONE), Progress.NONE, tile);
		like.dispose();
		assertTrue("its right side", isRing(left, 28, 300));
		assertTrue("its top", isRing(left, 14, 286));
		assertTrue("its bottom", isRing(left, 14, 314));
	}

	@Test
	public void aReportsPictureIsTheMapWithTheSpotRingedAndNothingUnderTheMouse()
	{
		// what a report puts on the clipboard: the view's size, a red ring round the tile reported
		MapPainter painter = blankPainter(new MapIcons());
		MapViewport.View view = new MapViewport.View(3222, 3218, 4, 400, 300);
		Graphics2D like = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB).createGraphics();
		BufferedImage picture = painter.picture(like, view, MapArea.SURFACE, 0, null, false, settings(RoutingPlugin.NONE),
			Progress.NONE, new WorldPoint(3221, 3218, 0));
		like.dispose();
		assertEquals(400, picture.getWidth());
		assertEquals(300, picture.getHeight());
		// the ring's right-hand side, 14 pixels out from the tile's middle at 198, 148: red
		java.awt.Color ring = new java.awt.Color(picture.getRGB(212, 148));
		assertTrue(ring.toString(), ring.getRed() > 200 && ring.getGreen() < 120 && ring.getBlue() < 120);
		// and the spot itself is left as the map has it
		java.awt.Color spot = new java.awt.Color(picture.getRGB(198, 148));
		assertTrue(spot.toString(), !(spot.getRed() > 200 && spot.getGreen() < 120));
	}

	@Test
	public void aFarmingSiteWithSomethingReadyGetsARingAtAnyZoom()
	{
		// owner, 2026-12-05: "making a farming patch that is ready highlight or flash on the map at any zoom level";
		// "slow pulse with a setting to turn off"; then a color of the player's choosing, "solid / pulses and maybe
		// switch between two colors", and the "farming icon when ready at all zoom inside the circle"
		assertEquals(255, MapPainter.pulse(0));
		// never fainter than half: at a third the ring was all but gone on the owner's screenshot
		assertEquals(130, MapPainter.pulse(750));
		assertEquals(255, MapPainter.pulse(1_500_000));
		for (long millis = 0; millis < 3000; millis += 37)
		{
			int alpha = MapPainter.pulse(millis);
			assertTrue(millis + ": " + alpha, alpha >= 130 && alpha <= 255);
		}
		Farming.load();
		Farming.Site site = Farming.sites().stream().filter(s -> MapArea.of(s.getPoint().getY()) == MapArea.SURFACE)
			.findFirst().get();
		WorldPoint at = site.getPoint();
		// zoomed out past the icons, the site in the middle of the view; its farming icon and a bank beside it
		MapViewport.View far = new MapViewport.View(at.getX() + 0.5, at.getY() + 0.5, 1, 800, 600);
		MapIcons icons = new MapIcons();
		icons.addSprite(9100, com.advancedmap.cache.MapSprite.of(15, 15, 0, 0, 15, 15, filled(15 * 15, 0x00FF00)));
		icons.addRegion(at.getX() >> 6 << 8 | at.getY() >> 6, java.util.Arrays.asList(
			MapSpot.icon(at.getX(), at.getY(), 0, 9100, 1101), MapSpot.icon(at.getX() + 3, at.getY(), 0, 9100, 1055)));
		MapPainter painter = blankPainter(icons);
		painter.setFarming(Collections.singletonMap(site, Collections.singletonList(
			new Farming.Reading(site.getPatches().get(0), "Potato", Farming.Status.READY, 0))));
		// the ready patch's own icon stays in view, and only it: found under the mouse, so its box opens as zoomed in
		// (owner, 2026-12-05: "show the green circle at any level on the farming patch icon", "hover over it to see
		// details at any zoom level")
		List<MapIcons.Shown> shown = icons.visible(far, MapArea.SURFACE, 0, settings(RoutingPlugin.NONE), Progress.NONE);
		assertEquals(1, shown.size());
		assertEquals(IconGroup.FARMING, shown.get(0).getSpot().getGroup());
		Rectangle icon = shown.get(0).getBounds();
		int middleX = (int) icon.getCenterX();
		int middleY = (int) icon.getCenterY();
		assertEquals(shown.get(0), MapIcons.at(shown, middleX, middleY));
		// the ring's left edge, four pixels out from the icon: the settings' color (magenta) over the map's dark blue
		int edge = icon.x - 4;
		java.awt.Color pulsing = new java.awt.Color(farView(painter, far, ReadyRing.PULSE).getRGB(edge, middleY));
		assertTrue(pulsing.toString(), pulsing.getRed() > pulsing.getGreen() + 60 && pulsing.getBlue() > pulsing.getGreen() + 60);
		// solid: the color at its full strength, with the icon inside and the ready dot on its corner
		BufferedImage solid = farView(painter, far, ReadyRing.SOLID);
		java.awt.Color ring = new java.awt.Color(solid.getRGB(edge, middleY));
		assertTrue(ring.toString(), ring.getRed() > 200 && ring.getBlue() > 200 && ring.getGreen() < 80);
		assertEquals(new java.awt.Color(0x00FF00), new java.awt.Color(solid.getRGB(icon.x + 3, icon.y + icon.height - 3)));
		int dot = Math.max(7, icon.width / 3);
		assertEquals(Farming.Status.READY.color, new java.awt.Color(solid.getRGB(icon.x + icon.width - dot + 2 + dot / 2,
			icon.y - 2 + dot / 2)));
		// two colors in turn: magenta or white, whichever half of the moment this is
		java.awt.Color two = new java.awt.Color(farView(painter, far, ReadyRing.TWO_COLORS).getRGB(edge, middleY));
		assertTrue(two.toString(), two.getRed() > 200 && two.getBlue() > 200);
		// the ring off: no ring, the icon still there (owner, 2026-12-05: "with ready ring off, icon when ready at
		// any zoom should work")
		BufferedImage alone = farView(painter, far, ReadyRing.OFF);
		java.awt.Color off = new java.awt.Color(alone.getRGB(edge, middleY));
		assertTrue(off.toString(), off.getRed() < 60);
		assertEquals(new java.awt.Color(0x00FF00), new java.awt.Color(alone.getRGB(icon.x + 3, icon.y + icon.height - 3)));
		// the icon setting off: no icon far out (nothing to point at or click), and the ring alone, round where the
		// icon would be
		MapSettings ringOnly = settings(RoutingPlugin.NONE, ReadyRing.SOLID, false);
		assertTrue(icons.visible(far, MapArea.SURFACE, 0, ringOnly, Progress.NONE).isEmpty());
		BufferedImage bare = paintFar(painter, far, ringOnly);
		java.awt.Color lone = new java.awt.Color(bare.getRGB(edge, middleY));
		assertTrue(lone.toString(), lone.getRed() > 200 && lone.getBlue() > 200 && lone.getGreen() < 80);
		assertEquals(off, new java.awt.Color(bare.getRGB(icon.x + 3, icon.y + icon.height - 3)));
		// nor a ring on another floor, where the patch's icon does not show either (the audit, 2026-12-05: the ring
		// alone was drawn from the readings, whatever the floor and though the icon was hidden)
		BufferedImage upstairs = new BufferedImage(800, 600, BufferedImage.TYPE_INT_RGB);
		Graphics2D up = upstairs.createGraphics();
		painter.paint(up, far, MapArea.SURFACE, 1, null, null, true, ringOnly, Progress.NONE, null);
		up.dispose();
		assertEquals(off, new java.awt.Color(upstairs.getRGB(edge, middleY)));
		// zoomed in, the ring is round the icon as it is far out
		MapViewport.View near = new MapViewport.View(at.getX() + 0.5, at.getY() + 0.5, 4, 800, 600);
		Rectangle close = icons.visible(near, MapArea.SURFACE, 0, settings(RoutingPlugin.NONE), Progress.NONE).stream()
			.filter(s -> s.getSpot().getGroup() == IconGroup.FARMING).findFirst().get().getBounds();
		java.awt.Color nearRing = new java.awt.Color(farView(painter, near, ReadyRing.SOLID).getRGB(close.x - 4,
			(int) close.getCenterY()));
		assertTrue(nearRing.toString(), nearRing.getRed() > 200 && nearRing.getBlue() > 200 && nearRing.getGreen() < 80);
		// still growing: no ring and no icon
		painter.setFarming(Collections.singletonMap(site, Collections.singletonList(
			new Farming.Reading(site.getPatches().get(0), "Potato", Farming.Status.GROWING, 99))));
		assertTrue(icons.visible(far, MapArea.SURFACE, 0, settings(RoutingPlugin.NONE), Progress.NONE).isEmpty());
		BufferedImage growing = farView(painter, far, ReadyRing.SOLID);
		assertEquals(off, new java.awt.Color(growing.getRGB(edge, middleY)));
		assertEquals(off, new java.awt.Color(growing.getRGB(middleX, middleY)));
		// zoomed in, every icon shows as it did: the bank beside the patch too
		assertTrue(icons.visible(new MapViewport.View(at.getX() + 0.5, at.getY() + 0.5, 4, 800, 600), MapArea.SURFACE, 0,
			settings(RoutingPlugin.NONE), Progress.NONE).stream().anyMatch(s -> s.getSpot().getGroup() == IconGroup.BANKS));
	}

	private static int[] filled(int length, int rgb)
	{
		int[] pixels = new int[length];
		java.util.Arrays.fill(pixels, rgb);
		return pixels;
	}

	private static BufferedImage farView(MapPainter painter, MapViewport.View view, ReadyRing ring)
	{
		return paintFar(painter, view, settings(RoutingPlugin.NONE, ring));
	}

	private static BufferedImage paintFar(MapPainter painter, MapViewport.View view, MapSettings settings)
	{
		BufferedImage image = new BufferedImage(800, 600, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = image.createGraphics();
		painter.paint(g, view, MapArea.SURFACE, 0, null, null, true, settings, Progress.NONE, null);
		g.dispose();
		return image;
	}
}

/*
 * SPDX-License-Identifier: BSD-2-Clause
 * Copyright (c) 2026, Brettgod1355 <github.com/Brettgod1355>
 * See LICENSE for redistribution conditions and disclaimer.
 */
package com.advancedmap;

import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.Map;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class MapMenuTest
{
	private static final MapMenu.Page[] PAGES = {MapMenu.Page.WELCOME, MapMenu.Page.HELP, MapMenu.Page.WHATS_NEW,
		MapMenu.Page.IMPROVE, MapMenu.Page.REDRAW};

	private static MapMenu.Build built()
	{
		return new MapMenu.Build(11716, 0, false, false, 0, false);
	}

	@Test
	public void aButtonUnderTheMouseIsLit()
	{
		// owner, 2026-11-09: hovering a button should show it is the one a click presses
		MapMenu menu = new MapMenu(() -> "", MapMenuTest::built);
		menu.setOpen(true);
		MapMenu.Layout layout = menu.layout(MapPainter.buttons(1280, 800, false), 1280, 800);
		java.awt.Rectangle github = layout.getGithub();
		java.awt.Rectangle discord = layout.getDiscord();
		java.awt.image.BufferedImage image = new java.awt.image.BufferedImage(1280, 800,
			java.awt.image.BufferedImage.TYPE_INT_RGB);
		java.awt.Graphics2D g = image.createGraphics();
		menu.draw(g, layout, new java.awt.Point(github.x + 4, github.y + 4));
		g.dispose();
		// a corner of each button's fill, clear of its text
		int lit = image.getRGB(github.x + 4, github.y + github.height / 2) & 0xFF;
		int plain = image.getRGB(discord.x + 4, discord.y + discord.height / 2) & 0xFF;
		assertTrue(lit + " vs " + plain, lit > plain + 15);
	}

	@Test
	public void theMenuAndItsPageFitTheMapDownToTheSmallestBox()
	{
		for (int[] size : new int[][]{{1280, 800}, {GameBox.MIN_WIDTH, GameBox.MIN_HEIGHT}})
		{
			Rectangle view = new Rectangle(0, 0, size[0], size[1]);
			Map<MapPainter.Button, Rectangle> buttons = MapPainter.buttons(size[0], size[1], false);
			Rectangle button = buttons.get(MapPainter.Button.MENU);
			assertEquals("first on the top row", MapPainter.buttons(size[0], size[1], false).values().stream()
				.mapToInt(r -> r.x).min().getAsInt(), button.x);
			MapMenu.Layout closed = MapMenu.layout(buttons, size[0], size[1], null);
			assertTrue(view.contains(closed.getMenu()));
			assertTrue(closed.getMenu().y > button.y + button.height);
			assertNull(closed.getContent());
			assertTrue(closed.getMenu().contains(closed.getGithub()) && closed.getMenu().contains(closed.getDiscord()));
			for (MapMenu.Page page : PAGES)
			{
				MapMenu.Layout open = MapMenu.layout(buttons, size[0], size[1], page);
				Rectangle content = open.getContent();
				assertTrue(page + " at " + size[0], view.contains(content));
				assertTrue(content.width >= 160);
				assertTrue("beside the menu on a wide map", size[0] < 600 || content.x > open.getMenu().x
					+ open.getMenu().width);
				if (open.getButton1() != null)
				{
					assertTrue(content.contains(open.getButton1()));
				}
				if (open.getButton2() != null)
				{
					assertTrue(content.contains(open.getButton2()));
				}
			}
			for (MapMenu.Page list : new MapMenu.Page[]{MapMenu.Page.SETTINGS, MapMenu.Page.MARKERS, MapMenu.Page.HIDDEN})
			{
				assertNull(list + " is no page: it opens RuneLite's settings or the list on the right",
					MapMenu.layout(buttons, size[0], size[1], list).getContent());
			}
		}
	}

	@Test
	public void aClickFindsTheEntryLinkOrButtonUnderIt()
	{
		MapMenu menu = new MapMenu(() -> "saved", MapMenuTest::built);
		Map<MapPainter.Button, Rectangle> buttons = MapPainter.buttons(1280, 800, false);
		MapMenu.Layout closed = MapMenu.layout(buttons, 1280, 800, null);
		Rectangle panel = closed.getMenu();
		for (MapMenu.Page page : MapMenu.Page.values())
		{
			MapMenu.Hit hit = menu.hitAt(panel.x + 20, panel.y + 8 + page.ordinal() * MapMenu.ROW + 5, closed);
			assertEquals(MapMenu.Part.ENTRY, hit.getPart());
			assertEquals(page, hit.getPage());
		}
		// between the last entry and the links
		assertEquals(MapMenu.Part.MENU, menu.hitAt(panel.x + 20, panel.y + 8 + MapMenu.Page.values().length
			* MapMenu.ROW + 3, closed).getPart());
		assertEquals(MapMenu.Part.GITHUB, menu.hitAt(closed.getGithub().x + 3, closed.getGithub().y + 3, closed).getPart());
		assertEquals(MapMenu.Part.DISCORD, menu.hitAt(closed.getDiscord().x + 3, closed.getDiscord().y + 3, closed)
			.getPart());
		assertEquals(MapMenu.Part.OUTSIDE, menu.hitAt(1000, 500, closed).getPart());

		menu.setPage(MapMenu.Page.REDRAW);
		MapMenu.Layout open = MapMenu.layout(buttons, 1280, 800, MapMenu.Page.REDRAW);
		Rectangle page = open.getContent();
		assertEquals(MapMenu.Part.CONTENT, menu.hitAt(page.x + 50, page.y + 50, open).getPart());
		assertEquals(MapMenu.Part.BUTTON1, menu.hitAt(open.getButton1().x + 3, open.getButton1().y + 3, open).getPart());
		assertEquals(MapMenu.Part.BUTTON2, menu.hitAt(open.getButton2().x + 3, open.getButton2().y + 3, open).getPart());
		// the page is drawn over the map, so a press there is the page's, not the map's
		assertEquals(MapMenu.Page.REDRAW, menu.hitAt(page.x + 50, page.y + 50, open).getPage());
	}

	@Test
	public void theHelpPageScrollsAndClosingTheMenuClosesItsPage()
	{
		MapMenu menu = new MapMenu(() -> "saved", MapMenuTest::built);
		menu.setOpen(true);
		menu.setPage(MapMenu.Page.HELP);
		// a short map: the help does not fit, and the wheel scrolls it, no further than its end
		Map<MapPainter.Button, Rectangle> buttons = MapPainter.buttons(800, 400, false);
		MapMenu.Layout layout = MapMenu.layout(buttons, 800, 400, MapMenu.Page.HELP);
		BufferedImage image = new BufferedImage(800, 400, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = image.createGraphics();
		menu.draw(g, layout, null);
		menu.scroll(-1, layout);
		menu.draw(g, layout, null);
		menu.scroll(1, layout);
		menu.scroll(1000, layout);
		menu.draw(g, layout, null);
		g.dispose();
		assertTrue(menu.isOpen());
		assertEquals(MapMenu.Page.HELP, menu.page());
		menu.setOpen(false);
		assertNull("closing the menu closes its page", menu.page());
	}

	@Test
	public void aPageIsAsWideAndAsTallAsItsTextNeeds()
	{
		// a wide map: no page runs to the map's right edge; the short pages end under their buttons
		Map<MapPainter.Button, Rectangle> buttons = MapPainter.buttons(1920, 1080, false);
		MapMenu menu = new MapMenu(() -> "11,716 regions and floors saved on this computer.", MapMenuTest::built);
		menu.setOpen(true);
		for (MapMenu.Page page : PAGES)
		{
			menu.setPage(page);
			MapMenu.Layout fitted = menu.layout(buttons, 1920, 1080);
			Rectangle content = fitted.getContent();
			assertTrue(page + " no wider than its text column", content.width <= 640 + 8 * 2 + 6);
			assertTrue(page + " leaves the map's right side free", content.x + content.width < 1920 - 500);
			if (page == MapMenu.Page.HELP)
			{
				assertTrue("the help is long, but ends on the map", content.height > 600
					&& content.y + content.height <= 1080);
			}
			else if (page == MapMenu.Page.WHATS_NEW)
			{
				// every version's notes (owner, 2026-11-08): it grows, ends on the map, its buttons at its foot
				assertTrue("what's new ends on the map", content.y + content.height <= 1080);
				assertEquals(content.y + content.height - 8 - 24, fitted.getButton1().y);
			}
			else if (page == MapMenu.Page.WELCOME)
			{
				assertTrue("the welcome ends on the map, under its buttons", content.y + content.height <= 1080
					&& fitted.getButton2().y == content.y + content.height - 8 - 24);
			}
			else
			{
				assertTrue(page + " is short", content.height < 260);
				assertTrue(content.contains(fitted.getButton1()));
				// the buttons right under the text, at the page's foot
				assertEquals(content.y + content.height - 8 - 24, fitted.getButton1().y);
			}
		}
		// the same layout is what the plugin hit-tests and the painter draws: one method for both
		menu.setPage(MapMenu.Page.REDRAW);
		MapMenu.Layout fitted = menu.layout(buttons, 1920, 1080);
		Rectangle cancel = fitted.getButton2();
		assertEquals(MapMenu.Part.BUTTON2, menu.hitAt(cancel.x + 3, cancel.y + 3, fitted).getPart());
		// a narrow map: the page still fits beside or over the menu
		Map<MapPainter.Button, Rectangle> small = MapPainter.buttons(GameBox.MIN_WIDTH, GameBox.MIN_HEIGHT, false);
		MapMenu.Layout tight = menu.layout(small, GameBox.MIN_WIDTH, GameBox.MIN_HEIGHT);
		assertTrue(new Rectangle(0, 0, GameBox.MIN_WIDTH, GameBox.MIN_HEIGHT).contains(tight.getContent()));
	}

	@Test
	public void onAShortMapTheHelpIsAsTallAsTheMenuAndScrolls()
	{
		Map<MapPainter.Button, Rectangle> buttons = MapPainter.buttons(800, 400, false);
		MapMenu menu = new MapMenu(() -> "saved", MapMenuTest::built);
		menu.setOpen(true);
		menu.setPage(MapMenu.Page.HELP);
		MapMenu.Layout fitted = menu.layout(buttons, 800, 400);
		// down to the map's bottom edge, a padding above it
		assertEquals(400 - 8, fitted.getContent().y + fitted.getContent().height);
		// and the list itself only as tall as its entries and links
		assertEquals(MapMenu.ROW * MapMenu.Page.values().length + 24 + 8 * 3, fitted.getMenu().height);
	}

	@Test
	public void theWelcomeShowsEachStageOfTheBuilding()
	{
		// not counted yet, building (with its bar), built: each draws, its title on top
		MapMenu.Build[] stages = {new MapMenu.Build(-1, -1, false, false, 0, false), new MapMenu.Build(-1, -1, true, false, 0, false), new MapMenu.Build(4000, 7716, false, true, 0, false),
			new MapMenu.Build(120, -1, false, false, 0, false),
			new MapMenu.Build(4000, 7716, false, false, 0, false), new MapMenu.Build(11716, 0, false, false, 0, false), new MapMenu.Build(11714, 0, false, false, 2, false)};
		Map<MapPainter.Button, Rectangle> buttons = MapPainter.buttons(1280, 800, false);
		for (MapMenu.Build stage : stages)
		{
			MapMenu menu = new MapMenu(() -> "saved", () -> stage);
			menu.popUp(MapMenu.Page.WELCOME);
			assertTrue(menu.isOpen() && menu.popped());
			MapMenu.Layout layout = menu.layout(buttons, 1280, 800);
			BufferedImage image = new BufferedImage(1280, 800, BufferedImage.TYPE_INT_ARGB);
			Graphics2D g = image.createGraphics();
			menu.draw(g, layout, null);
			g.dispose();
			assertTrue(new Rectangle(0, 0, 1280, 800).contains(layout.getContent()));
			// chosen from the menu, it is an ordinary page again
			menu.setPage(MapMenu.Page.WELCOME);
			assertTrue(!menu.popped());
		}
	}

	/**
	 * While a saved map is built again (a game update, or a plugin update that draws it differently), its old floors
	 * are still saved: the Welcome page counted them as built on top of what is left, "4,000 built of 8,000" at the
	 * start, under the first build's heading.
	 */
	@Test
	public void theWelcomeCountsARebuildByWhatIsDoneOfTheSavedMap()
	{
		MapMenu.Column column = new MapMenu.Column(600, new java.awt.font.FontRenderContext(null, false, false));
		java.util.List<MapMenu.Line> again = new java.util.ArrayList<>();
		MapMenu.status(again, new MapMenu.Build(4000, 3000, false, false, 0, true), column);
		String text = again.stream().map(MapMenu.Line::getText).collect(java.util.stream.Collectors.joining(" "));
		assertTrue(text, text.startsWith("Rebuilding the map: 3,000 to go"));
		assertTrue(text, text.contains("1,000 regions and floors built again of 4,000"));
		assertEquals(0.25, again.get(1).getBar(), 0.001);
		// more left than saved, as when new regions came with the update: never under nothing
		java.util.List<MapMenu.Line> more = new java.util.ArrayList<>();
		MapMenu.status(more, new MapMenu.Build(4000, 4100, false, false, 0, true), column);
		assertEquals(0, more.get(1).getBar(), 0.001);
		// a first build is as it was
		java.util.List<MapMenu.Line> first = new java.util.ArrayList<>();
		MapMenu.status(first, new MapMenu.Build(4000, 3000, false, false, 0, false), column);
		text = first.stream().map(MapMenu.Line::getText).collect(java.util.stream.Collectors.joining(" "));
		assertTrue(text, text.startsWith("Building the map: 3,000 to go"));
		assertTrue(text, text.contains("4,000 regions and floors built of 7,000"));
	}

	@Test
	public void whatsNewOpensOnceAfterAnUpdateAndTheWelcomeForNewPlayersAndWhileTheMapIsFirstBuilt()
	{
		// what's new, after an update, comes first
		assertEquals(MapMenu.Page.WHATS_NEW, MapMenu.popUp(true, true, false, true, 0));
		assertEquals(MapMenu.Page.WHATS_NEW, MapMenu.popUp(true, false, false, false, 500));
		// the very first opening welcomes, built or not
		assertEquals(MapMenu.Page.WELCOME, MapMenu.popUp(false, false, false, true, 0));
		assertEquals(MapMenu.Page.WELCOME, MapMenu.popUp(false, false, true, false, -1));
		// later, once a run while the map is still first being built
		assertEquals(MapMenu.Page.WELCOME, MapMenu.popUp(false, true, false, false, 500));
		assertNull("not twice a run", MapMenu.popUp(false, true, true, false, 500));
		assertNull("not before the preparer has counted", MapMenu.popUp(false, true, false, false, -1));
		assertNull("not once it is built", MapMenu.popUp(false, true, false, false, 0));
		assertNull("not for a game update's few new regions", MapMenu.popUp(false, true, false, true, 12));
	}

	@Test
	public void aPaintDrawsThePageItsLayoutWasMadeForWhateverInputDoesMeanwhile()
	{
		// over the game, Escape or a click (input thread) can change the page while a paint (client thread) is
		// between laying it out and drawing it: the paint and the click go by the layout's page
		Map<MapPainter.Button, Rectangle> buttons = MapPainter.buttons(1280, 800, false);
		MapMenu menu = new MapMenu(() -> "saved", MapMenuTest::built);
		menu.setOpen(true);
		menu.setPage(MapMenu.Page.HELP);
		MapMenu.Layout help = menu.layout(buttons, 1280, 800);
		assertEquals(MapMenu.Page.HELP, help.getPage());
		menu.setPage(null);
		Graphics2D g = new BufferedImage(1280, 800, BufferedImage.TYPE_INT_ARGB).createGraphics();
		menu.draw(g, help, null);
		// Welcome chosen meanwhile: the help's layout, which has no buttons, is still drawn as the help
		menu.setPage(MapMenu.Page.WELCOME);
		menu.draw(g, help, null);
		g.dispose();
		Rectangle page = help.getContent();
		assertEquals(MapMenu.Page.HELP, menu.hitAt(page.x + 50, page.y + 50, help).getPage());
	}

	@Test
	public void aPageIsWrappedOnceAndAgainOnlyWhenWhatItSaysChanges()
	{
		Map<MapPainter.Button, Rectangle> buttons = MapPainter.buttons(1280, 800, false);
		int[] left = {500};
		MapMenu menu = new MapMenu(() -> "saved", () -> new MapMenu.Build(1000, left[0], false, false, 0, false));
		menu.setOpen(true);
		menu.setPage(MapMenu.Page.HELP);
		Graphics2D g = new BufferedImage(1280, 800, BufferedImage.TYPE_INT_ARGB).createGraphics();
		for (int paint = 0; paint < 5; paint++)
		{
			// a paint lays out (twice: the drawing, and the check under the mouse) and draws
			menu.layout(buttons, 1280, 800);
			menu.draw(g, menu.layout(buttons, 1280, 800), null);
		}
		assertEquals("the help wrapped once for five paints", 1, menu.wraps);
		menu.layout(MapPainter.buttons(700, 800, false), 700, 800);
		assertEquals("a narrower page wraps it again", 2, menu.wraps);
		menu.setPage(MapMenu.Page.WELCOME);
		menu.layout(buttons, 1280, 800);
		menu.layout(buttons, 1280, 800);
		assertEquals(3, menu.wraps);
		left[0] = 499;
		menu.layout(buttons, 1280, 800);
		assertEquals("the build's progress changed", 4, menu.wraps);
		g.dispose();
	}

	@Test
	public void aPageScrollsToTheEndOfItsTextAndNoFurther()
	{
		Map<MapPainter.Button, Rectangle> buttons = MapPainter.buttons(800, 400, false);
		MapMenu menu = new MapMenu(() -> "saved", MapMenuTest::built);
		menu.setOpen(true);
		menu.setPage(MapMenu.Page.HELP);
		Graphics2D g = new BufferedImage(800, 400, BufferedImage.TYPE_INT_ARGB).createGraphics();
		MapMenu.Layout layout = menu.layout(buttons, 800, 400);
		menu.draw(g, layout, null);
		menu.scroll(1000, layout);
		// the text's height less the room between the title (8 + 26 + 4) and the page's foot (8): the last line
		// ends at the bottom of that room, with nothing blank under it
		int room = layout.getContent().height - (8 + 26 + 4) - 8;
		assertEquals(MapMenu.height(layout.getLines()) - room, menu.scrolled());
		// a taller map shows more of the text: the next turn of the wheel takes the scroll back to the new end
		MapMenu.Layout taller = menu.layout(MapPainter.buttons(800, 700, false), 800, 700);
		menu.draw(g, taller, null);
		menu.scroll(0, taller);
		int tallerRoom = taller.getContent().height - (8 + 26 + 4) - 8;
		assertEquals(Math.max(0, MapMenu.height(taller.getLines()) - tallerRoom), menu.scrolled());
		g.dispose();
	}

	@Test
	public void aPageScrollsByItsOwnTextBeforeItIsFirstDrawn()
	{
		// the wheel right after a page is chosen, before a paint: the help scrolls, though a short page was drawn last
		Map<MapPainter.Button, Rectangle> buttons = MapPainter.buttons(800, 400, false);
		MapMenu menu = new MapMenu(() -> "saved", MapMenuTest::built);
		menu.setOpen(true);
		menu.setPage(MapMenu.Page.REDRAW);
		Graphics2D g = new BufferedImage(800, 400, BufferedImage.TYPE_INT_ARGB).createGraphics();
		menu.draw(g, menu.layout(buttons, 800, 400), null);
		g.dispose();
		menu.setPage(MapMenu.Page.HELP);
		menu.scroll(1, menu.layout(buttons, 800, 400));
		assertTrue(menu.scrolled() > 0);
	}

	@Test
	public void onAScreenWindowsScalesEveryLineStaysInsideThePage()
	{
		// the owner's screen, scaled 1.75: there the RuneScape fonts draw some 4% wider than unscaled, and the help
		// wrapped unscaled ran a word past the page's right edge on nearly every line (2026-11-07)
		Map<MapPainter.Button, Rectangle> buttons = MapPainter.buttons(1280, 800, false);
		Graphics2D g = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB).createGraphics();
		g.scale(1.75, 1.75);
		g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
		for (MapMenu.Page page : PAGES)
		{
			MapMenu menu = new MapMenu(() -> "saved", MapMenuTest::built);
			menu.setOpen(true);
			menu.setPage(page);
			menu.measureWith(g);
			MapMenu.Layout layout = menu.layout(buttons, 1280, 800);
			int room = MapMenu.textWidth(layout.getContent().width);
			for (MapMenu.Line line : layout.getLines())
			{
				java.awt.Font font = line.isHeading() ? net.runelite.client.ui.FontManager.getRunescapeBoldFont()
					: net.runelite.client.ui.FontManager.getRunescapeSmallFont();
				int drawn = g.getFontMetrics(font).stringWidth(line.getText());
				assertTrue(page + ": \"" + line.getText() + "\" draws " + drawn + " wide in " + room, drawn <= room);
			}
		}
		g.dispose();
	}

	@Test
	public void whatsNewListsEachChangeOnItsOwnLineAndHelpTellsOfTheReport()
	{
		// the owner, 2026-11-07: each change "its own bullet point ... not jammed up into a paragraph", and "right
		// click a spot or icon on the map and hit report to get a pre filled github issue"
		MapMenu menu = new MapMenu(() -> "", MapMenuTest::built);
		menu.setOpen(true);
		menu.setPage(MapMenu.Page.WHATS_NEW);
		java.util.List<String> lines = new java.util.ArrayList<>();
		for (MapMenu.Line line : menu.layout(MapPainter.buttons(1280, 800, false), 1280, 800).getLines())
		{
			lines.add(line.getText());
		}
		for (String change : WhatsNew.CHANGES)
		{
			// one that starts with "> " is set in under the change above it, its own dash and all (owner,
			// 2026-12-05: "i wanted it as an indent to refer to the bullet point above")
			String shown = change.startsWith("> ") ? "- " + change.substring(2) : "- " + change;
			assertTrue(change, change.startsWith("> ")
				? lines.stream().anyMatch(l -> l.startsWith("  ") && l.trim().equals(shown)) : lines.contains(shown));
		}
		// the version being run's own list is the page's first (1.6.1)
		assertEquals(java.util.Arrays.asList("Recipe for Disaster's box has a section for each part of the quest",
			"> What each part needs is green or red, like other quests",
			"Levels you only need to finish a quest, not to start it, are listed apart",
			"> The blue ! on a quest now means you can start it, even if you can't finish it yet",
			"Added 35 more Grain spots",
			"Fixed the holiday event icon in Varrock showing a shop"), WhatsNew.CHANGES);
		// 1.6's list is on the page under it
		for (String change : java.util.Arrays.asList("Quest icons have a blue ! when you have everything the quest needs, a red mark when you don't",
			"Quests have a box at the top right listing everything they need, with a Wiki button",
			"Fixed the wrong levels on some quests",
			"Fixed some quests and minigames showing a shop instead of their own box",
			"Fixed shops showing 10,000,000,000 gp for items they only buy"))
		{
			assertTrue(change, lines.contains("- " + change));
		}
		// 1.5.1's list is on the page under it
		for (String change : java.util.Arrays.asList("Your own marker is dim on floors you are not on",
			"Fixed icons from other floors showing on the lowest underground floor",
			"Fixed 45 dungeon exit icons that were missing or in the wrong place",
			"Fixed the Corporeal Beast, Slepe and Wyrmscraig Cavern teleports being in the wrong place",
			"Fixed the True Blood Altar being in the wrong place"))
		{
			assertTrue(change, lines.contains("- " + change));
		}
		// 1.5's list is on the page under it, as the owner wrote it (2026-12-06)
		for (String change : java.util.Arrays.asList("Salvaging spots are named for their salvage, with the Sailing level",
			"Barracuda Trials are named, with their Sailing level, rewards and a Wiki button",
			"The Graveyard's dock on the map is named properly",
			"Docks say everything they need: quests, part of a quest, \"Raft or skiff only\"",
			"New ground items, moved monster spots and Lumbridge's new rare trees, from the wiki as of 12/6/26",
			"Added Cerberus's Lair"))
		{
			assertTrue(change, lines.contains("- " + change));
		}
		// 1.4's list is still on the page under it, its indented line set in
		int farming = lines.indexOf("- Farming patches that are ready keep their icon in view at any zoom");
		assertTrue(lines.toString(), farming >= 0 && lines.get(farming + 1).trim().equals("- Settings to turn off or add a ring around them")
			&& lines.get(farming + 1).startsWith("  "));
		menu.setPage(MapMenu.Page.IMPROVE);
		StringBuilder improve = new StringBuilder();
		for (MapMenu.Line line : menu.layout(MapPainter.buttons(1280, 800, false), 1280, 800).getLines())
		{
			improve.append(line.getText()).append(' ');
		}
		assertTrue(improve.toString(), improve.toString().contains("choose Report a problem here"));
	}

	@Test
	public void noTwoPagesOfTheMenusTextShareAName() throws Exception
	{
		// 2026-12-04: the build status's page "BUILDING" replaced the Help page's of that name, read later in the file
		java.util.List<String> names = new java.util.ArrayList<>();
		try (java.io.InputStream in = MapHelp.class.getResourceAsStream("menu-pages.txt"))
		{
			for (String line : DataFiles.lines(in, "# "))
			{
				if (line.startsWith("= "))
				{
					names.add(line.substring(2));
				}
			}
		}
		assertEquals(names.toString(), new java.util.HashSet<>(names).size(), names.size());
		// the Help page's second half is still what it was
		assertEquals("Once, then almost instant", MapHelp.page("BUILDING").get(0)[1]);
		assertEquals("Building the map: %2$,d to go", MapHelp.page("STATUS_BUILDING").get(0)[1]);
	}
}

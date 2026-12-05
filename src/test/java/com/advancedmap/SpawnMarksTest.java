/*
 * SPDX-License-Identifier: BSD-2-Clause
 * Copyright (c) 2026, Brettgod1355 <github.com/Brettgod1355>
 * See LICENSE for redistribution conditions and disclaimer.
 */
package com.advancedmap;

import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.runelite.api.coords.WorldPoint;
import org.junit.BeforeClass;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class SpawnMarksTest
{
	@BeforeClass
	public static void load()
	{
		Spawns.load();
		SpawnMarks.load();
	}

	private static MapSettings settings(boolean monsters, boolean items)
	{
		return sized(100, 100, 100, monsters, items);
	}

	private static MapSettings sized(int icons, int monsterSize, int itemSize, boolean monsters, boolean items)
	{
		return new MapSettings(EnumSet.allOf(IconGroup.class), Collections.emptySet(), Collections.emptySet(), false,
			true, false, false, true, true, RoutingPlugin.SHORTEST_PATH, FloorNumbers.GROUND_IS_FIRST, icons, true, true,
			monsters, items, monsterSize, itemSize, PlayerMarker.CROSSHAIR, java.awt.Color.BLUE, 100, false, ReadyRing.PULSE, java.awt.Color.MAGENTA, java.awt.Color.WHITE, true);
	}

	/** The size of the first monster's or item's mark shown round Lumbridge. */
	private static int shownSize(MapSettings settings, boolean monster)
	{
		return SpawnMarks.visible(lumbridge(8), MapArea.SURFACE, 0, settings).stream()
			.filter(s -> s.getMark().isMonster() == monster).findFirst().get().getBounds().width;
	}

	@Test
	public void aMarkCanBeHiddenWithARightClickAndShownFadedAgain()
	{
		// owner, 2026-11-09: monsters and ground items "need to be able to be right clicked hide this icon"
		SpawnMarks.Shown first = SpawnMarks.visible(lumbridge(8), MapArea.SURFACE, 0, settings(true, true)).get(0);
		SpawnMarks.Mark mark = first.getMark();
		assertFalse(first.isHidden());
		MapSpot spot = MapSpot.spawn(mark);
		assertEquals(mark.getKey(), spot.getKey());
		assertTrue(spot.getKey().startsWith("s" + mark.getName() + "@"));
		assertEquals(mark.getName(), MapIcons.name(spot, Progress.NONE));
		assertTrue(MapIcons.wikiUrl(spot, Progress.NONE).endsWith("search="
			+ mark.getName().replace(' ', '+')));
		List<MapPainter.MenuEntry> menu = MapPainter.menuEntries(new MapPainter.Selection(spot, true, 10, 10,
			mark.getPoint()), settings(true, true));
		assertEquals(MapPainter.Action.HIDE, menu.get(0).getAction());
		assertTrue(menu.stream().anyMatch(e -> e.getAction() == MapPainter.Action.WIKI));
		// hidden: gone from the map, and its menu offers Unhide
		MapSettings hiding = hiddenSettings(Collections.singleton(spot.getKey()), false);
		assertTrue(hiding.isHidden(spot));
		assertTrue(SpawnMarks.visible(lumbridge(8), MapArea.SURFACE, 0, hiding).stream()
			.noneMatch(s -> s.getMark().equals(mark)));
		assertEquals(MapPainter.Action.UNHIDE, MapPainter.menuEntries(new MapPainter.Selection(spot, true, 10, 10,
			mark.getPoint()), hiding).get(0).getAction());
		// "Show hidden icons": back, faded, so it can be unhidden
		SpawnMarks.Shown faded = SpawnMarks.visible(lumbridge(8), MapArea.SURFACE, 0,
			hiddenSettings(Collections.singleton(spot.getKey()), true)).stream().filter(s -> s.getMark().equals(mark))
			.findFirst().get();
		assertTrue(faded.isHidden());
		// and the Hidden icons list finds it by name
		assertTrue(SpawnMarks.spots().stream().anyMatch(s -> s.getKey().equals(spot.getKey())));
	}

	private static MapSettings hiddenSettings(java.util.Set<String> hidden, boolean showHidden)
	{
		return new MapSettings(EnumSet.allOf(IconGroup.class), hidden, Collections.emptySet(), false, true, false,
			showHidden, true, true, RoutingPlugin.SHORTEST_PATH, FloorNumbers.GROUND_IS_FIRST, 100, true, true, true,
			true, 100, 100, PlayerMarker.CROSSHAIR, java.awt.Color.BLUE, 100, false, ReadyRing.PULSE, java.awt.Color.MAGENTA, java.awt.Color.WHITE, true);
	}

	@Test
	public void aHoverAndAClickShowTheSameList()
	{
		// owner, 2026-11-09: "hovering to always show the same stuff on the screen as clicking"; a click keeps it
		MonsterInfo.load();
		WorldPoint a = new WorldPoint(3200, 3200, 0);
		WorldPoint b = new WorldPoint(3203, 3201, 0);
		List<SpawnMarks.Mark> marks = new java.util.ArrayList<>();
		SpawnMarks.build(Arrays.asList(new Spawns.Creature("Goblin", true, "2", Arrays.asList(a, b)),
			new Spawns.Creature("Egg", false, true, "", Arrays.asList(a, b), Collections.emptyMap())),
			Collections.emptyMap()).values().forEach(marks::addAll);
		SpawnMarks.Mark goblin = marks.stream().filter(SpawnMarks.Mark::isMonster).findFirst().get();
		SpawnMarks.Mark egg = marks.stream().filter(m -> !m.isMonster()).findFirst().get();
		List<SideList.Row> monster = SpawnMarks.rows(goblin);
		assertTrue(monster.size() > 1);
		// how many spawns the mark stands for, then the goblin's every drop under it
		List<String> texts = new java.util.ArrayList<>();
		monster.forEach(row -> texts.add(row.getText()));
		assertTrue(texts.indexOf("2 spawns here") < texts.indexOf("Always"));
		assertTrue(texts.contains("Bones"));
		// a drop only a quest gives is not a goblin's drop (owner, 2026-11-30, of the Black dragon's "Always: Dragon
		// token": "part of a quest and only one time. Please go through and remove one time quest drops"): the
		// skull is Rag and Bone Man I's
		assertFalse(texts.contains("Goblin skull"));
		List<String> dragon = new java.util.ArrayList<>();
		MonsterInfo.drops("Black dragon").forEach(row -> dragon.add(row.getText()));
		assertTrue(dragon.toString(), dragon.contains("Dragon bones") && !dragon.contains("Dragon token"));
		// what anyone gets on any kill stays, quest item or not
		List<String> queen = new java.util.ArrayList<>();
		MonsterInfo.drops("Ice Queen").forEach(row -> queen.add(row.getText()));
		assertTrue(queen.toString(), queen.contains("Ice gloves"));
		assertEquals("2 spots here", SpawnMarks.rows(egg).get(0).getText());
	}

	@Test
	public void monsterAndGroundItemSizesAreTheirOwnSettings()
	{
		// owner, 2026-11-09: 16 px at 100%, the game's icons' size, each scaled on its own; Icon size leaves them be
		assertEquals(16, shownSize(settings(true, true), true));
		assertEquals(16, shownSize(settings(true, true), false));
		assertEquals(32, shownSize(sized(100, 200, 100, true, true), true));
		assertEquals(16, shownSize(sized(100, 200, 100, true, true), false));
		assertEquals(8, shownSize(sized(100, 100, 50, true, true), false));
		assertEquals(16, shownSize(sized(300, 100, 100, true, true), true));
	}

	private static MapViewport.View lumbridge(double zoom)
	{
		return new MapViewport.View(3222, 3218, zoom, 800, 600);
	}

	@Test
	public void aMonsterHasOneMarkForEachAreaItLivesIn()
	{
		WorldPoint a = new WorldPoint(3200, 3200, 0);
		WorldPoint b = new WorldPoint(3205, 3203, 0);
		WorldPoint far = new WorldPoint(3300, 3300, 0);
		Spawns.Creature goblin = new Spawns.Creature("Goblin", true, "2", Arrays.asList(a, b, far));
		Map<Integer, List<SpawnMarks.Mark>> index = SpawnMarks.build(Collections.singletonList(goblin),
			Collections.emptyMap());
		List<SpawnMarks.Mark> marks = new java.util.ArrayList<>();
		index.values().forEach(marks::addAll);
		assertEquals(2, marks.size());
		for (SpawnMarks.Mark mark : marks)
		{
			assertTrue(mark.isMonster());
			// the dots a hover shows are that area's spawns only
			assertEquals(mark.getTiles().contains(far) ? 1 : 2, mark.getTiles().size());
			assertTrue(mark.getTiles().contains(mark.getPoint()));
		}
		assertEquals("Goblin (level 2)", SpawnMarks.label(marks.get(0)));
	}

	@Test
	public void anItemHasOneMarkForEachAreaItLiesInWithItsGameId()
	{
		Spawns.Creature knife = new Spawns.Creature("Knife", false, true, "", Arrays.asList(
			new WorldPoint(3200, 3200, 0), new WorldPoint(3400, 3400, 1)), Collections.emptyMap());
		Map<String, Integer> ids = new HashMap<>();
		ids.put("Knife", 946);
		Map<Integer, List<SpawnMarks.Mark>> index = SpawnMarks.build(Collections.singletonList(knife), ids);
		assertEquals(2, index.size());
		SpawnMarks.Mark upstairs = index.get(1 << 16 | new WorldPoint(3400, 3400, 1).getRegionID()).get(0);
		assertFalse(upstairs.isMonster());
		assertEquals(946, upstairs.getItemId());
		assertEquals("Knife", SpawnMarks.label(upstairs));
		// owner, 2026-11-09: the eggs round a chicken pen are one mark, its hover showing every tile, as a monster's
		Spawns.Creature egg = new Spawns.Creature("Egg", false, true, "", Arrays.asList(new WorldPoint(3229, 3299, 0),
			new WorldPoint(3226, 3295, 0), new WorldPoint(3233, 3293, 0), new WorldPoint(3500, 3500, 0)),
			Collections.emptyMap());
		List<SpawnMarks.Mark> eggs = new java.util.ArrayList<>();
		SpawnMarks.build(Collections.singletonList(egg), ids).values().forEach(eggs::addAll);
		assertEquals(2, eggs.size());
		SpawnMarks.Mark pen = eggs.stream().filter(m -> m.getTiles().size() == 3).findFirst().get();
		assertTrue(pen.getTiles().contains(pen.getPoint()));
		assertEquals("Egg (3 spots)", SpawnMarks.label(pen));
		assertEquals("Egg", SpawnMarks.label(eggs.stream().filter(m -> m.getTiles().size() == 1).findFirst().get()));
	}

	@Test
	public void showsOnlyZoomedInAndAsTheFiltersSay()
	{
		List<SpawnMarks.Shown> both = SpawnMarks.visible(lumbridge(8), MapArea.SURFACE, 0, settings(true, true));
		assertTrue(both.stream().anyMatch(s -> s.getMark().isMonster()));
		assertTrue(both.stream().anyMatch(s -> !s.getMark().isMonster()));
		// items under monsters: monsters are drawn last, and found first under the mouse
		int lastItem = -1;
		int firstMonster = Integer.MAX_VALUE;
		for (int i = 0; i < both.size(); i++)
		{
			if (both.get(i).getMark().isMonster())
			{
				firstMonster = Math.min(firstMonster, i);
			}
			else
			{
				lastItem = i;
			}
		}
		assertTrue(lastItem < firstMonster);
		for (SpawnMarks.Shown shown : both)
		{
			assertEquals(0, shown.getMark().getPoint().getPlane());
			SpawnMarks.Shown found = SpawnMarks.at(both, shown.getBounds().x + 1, shown.getBounds().y + 1);
			assertTrue(found != null);
		}
		assertTrue(both.stream().noneMatch(s -> s.getMark().getName().contains("Deadman")));
		assertTrue(SpawnMarks.visible(lumbridge(SpawnMarks.ZOOM - 0.5), MapArea.SURFACE, 0, settings(true, true))
			.isEmpty());
		assertTrue(SpawnMarks.visible(lumbridge(8), MapArea.SURFACE, 0, settings(false, true)).stream()
			.noneMatch(s -> s.getMark().isMonster()));
		assertTrue(SpawnMarks.visible(lumbridge(8), MapArea.SURFACE, 0, settings(true, false)).stream()
			.allMatch(s -> s.getMark().isMonster()));
		assertTrue(SpawnMarks.visible(lumbridge(8), MapArea.SURFACE, 0, settings(false, false)).isEmpty());
	}

	@Test
	public void everyGroundItemHasAGameItemId()
	{
		Set<String> named = new HashSet<>();
		for (String[] row : DataFiles.rows("item-ids.tsv"))
		{
			assertEquals(2, row.length);
			assertTrue(Integer.parseInt(row[1]) >= 0);
			named.add(row[0]);
		}
		int items = 0;
		int missing = 0;
		for (Spawns.Creature creature : Spawns.all())
		{
			if (creature.isItem())
			{
				items++;
				missing += named.contains(creature.getName()) ? 0 : 1;
			}
		}
		assertTrue(items > 300);
		// one the game has under no such name ("Bug lantern") is drawn as a dot
		assertTrue("missing " + missing, missing <= 2);
	}

	@Test
	public void aMonstersPictureIsReadOffThePaintAndLetGoWhenThePluginStops()
	{
		// the PR audit, 2026-11-15: read inside the paint on the client thread, kept by index, never let go
		SpawnMarks.forget();
		SpawnMarks.started();
		try
		{
			List<Runnable> asked = new java.util.ArrayList<>();
			assertNull("not read by the paint that first wants it", SpawnMarks.picture("Goblin", asked::add));
			assertNull(SpawnMarks.picture("Goblin", asked::add));
			assertEquals("asked for once", 1, asked.size());
			asked.get(0).run();
			BufferedImage goblin = SpawnMarks.picture("Goblin", asked::add);
			assertEquals("packed, which draws fast", BufferedImage.TYPE_INT_ARGB, goblin.getType());
			assertTrue(goblin.getWidth() > 8 && goblin == SpawnMarks.picture("Goblin", asked::add));
			assertEquals(1, asked.size());
			// a reader that is shutting down takes nothing: asked again the next time
			java.util.concurrent.Executor stopped = task ->
			{
				throw new java.util.concurrent.RejectedExecutionException();
			};
			assertNull(SpawnMarks.picture("Cow", stopped));
			assertTrue(SpawnMarks.picture("Cow", Runnable::run) != null);
			// stopped: nothing is kept, the marks neither. The PR audit again: turned off a moment after being turned
			// on, the tables' read and a picture's are still running and finish after the stop
			assertNull(SpawnMarks.picture("Chicken", asked::add));
			SpawnMarks.forget();
			assertTrue(SpawnMarks.spots().isEmpty());
			SpawnMarks.load();
			asked.get(1).run();
			assertTrue("the marks read after the stop are dropped", SpawnMarks.spots().isEmpty());
			// turned on again: nothing was kept, so both pictures are asked for again, and what is read now is kept
			SpawnMarks.started();
			assertNull("read after the stop: dropped", SpawnMarks.picture("Chicken", asked::add));
			assertNull("read before it: let go", SpawnMarks.picture("Goblin", asked::add));
			assertEquals(4, asked.size());
			SpawnMarks.load();
			asked.get(2).run();
			assertFalse(SpawnMarks.spots().isEmpty());
			assertTrue(SpawnMarks.picture("Chicken", asked::add) != null);
		}
		finally
		{
			// as the class began, for the tests after this one
			SpawnMarks.forget();
			SpawnMarks.started();
			SpawnMarks.load();
		}
		assertFalse(SpawnMarks.spots().isEmpty());
	}

	@Test
	public void aMonsterWithoutAPictureHasNone()
	{
		assertNull(SpawnMarks.picture("No such monster at all", Runnable::run));
		assertEquals("Monster_ what_", SpawnMarks.fileName("Monster: what?"));
	}

	@Test
	public void anItemPictureIsCutToTheItem()
	{
		BufferedImage item = new BufferedImage(36, 32, BufferedImage.TYPE_INT_ARGB);
		item.setRGB(10, 5, 0xFFFFFFFF);
		item.setRGB(20, 25, 0xFFFFFFFF);
		BufferedImage cut = SpawnMarks.trim(item);
		assertEquals(11, cut.getWidth());
		assertEquals(21, cut.getHeight());
	}

	@Test
	public void marksOnTwoFloorsOfOneTileAreHiddenApart()
	{
		// "Mouse" at 2267, 5516 is on the ground and upstairs: hiding one must not hide the other
		SpawnMarks.Mark ground = new SpawnMarks.Mark("Mouse", "", Integer.MIN_VALUE, new WorldPoint(2267, 5516, 0),
			Collections.emptyList());
		SpawnMarks.Mark upstairs = new SpawnMarks.Mark("Mouse", "", Integer.MIN_VALUE, new WorldPoint(2267, 5516, 1),
			Collections.emptyList());
		assertEquals("sMouse@2267,5516", ground.getKey());
		assertFalse(ground.getKey().equals(upstairs.getKey()));
		Set<String> keys = new HashSet<>();
		for (MapSpot spot : SpawnMarks.spots())
		{
			assertTrue(spot.getKey(), keys.add(spot.getKey()));
		}
	}

	@Test
	public void aMarkBesideANamedIconOpensItsOwnWikiPage()
	{
		// the Iron mace lies one tile from the Ardougne Rooftop Course's icon
		NamedIcons.all();
		SpawnMarks.Mark mace = new SpawnMarks.Mark("Iron mace", "", 1420, new WorldPoint(2675, 3299, 0),
			Collections.emptyList());
		assertTrue(MapIcons.wikiUrl(MapSpot.spawn(mace), null).endsWith("search=Iron+mace"));
	}

	@Test
	public void aPictureCanBeMovedOffTheSpawnInItsAreasMiddle() throws java.io.IOException
	{
		// owner, 2026-11-30: the Frost dragon's picture, from the Grimstone Dungeon's west cave to the tile he chose
		// in its east one. picture-tiles.tsv names the spawn the picture would be on, so spawns that change and
		// move that middle fail here instead of putting the picture back unseen
		List<SpawnMarks.Mark> dragons = new java.util.ArrayList<>();
		try (java.io.InputStream in = Spawns.class.getResourceAsStream("spawns.tsv"))
		{
			for (List<SpawnMarks.Mark> marks : SpawnMarks.build(Spawns.parse(in), Collections.emptyMap()).values())
			{
				for (SpawnMarks.Mark mark : marks)
				{
					if (mark.getName().equals("Frost dragon"))
					{
						dragons.add(mark);
					}
				}
			}
		}
		assertEquals(1, dragons.size());
		assertEquals(new WorldPoint(2899, 10465, 0), dragons.get(0).getPoint());
		assertEquals("its spawns are as they were", 20, dragons.get(0).getTiles().size());
	}

	@Test
	public void aPictureIsDrawnOnAPaleDiscRingedForWhatItIs()
	{
		// owner, 2026-11-28: monsters and ground items "can kinda blend into the map": bare pictures, nothing behind
		BufferedImage item = new BufferedImage(8, 8, BufferedImage.TYPE_INT_ARGB);
		item.setRGB(4, 4, 0xFF123456);
		WorldPoint at = new WorldPoint(3200, 3200, 0);
		List<WorldPoint> tiles = java.util.Collections.singletonList(at);
		int[] rings = new int[2];
		for (int kind = 0; kind < 2; kind++)
		{
			SpawnMarks.Mark mark = new SpawnMarks.Mark(kind == 0 ? "Goblin" : "Hammer", kind == 0 ? "2" : "",
				kind == 0 ? Integer.MIN_VALUE : 2347, at, tiles);
			BufferedImage map = new BufferedImage(60, 60, BufferedImage.TYPE_INT_ARGB);
			java.awt.Graphics2D g = map.createGraphics();
			SpawnMarks.draw(g, java.util.Collections.singletonList(new SpawnMarks.Shown(mark,
				new java.awt.Rectangle(20, 20, 16, 16), false)), id -> item, Runnable::run);
			g.dispose();
			// just above the picture's box, inside the disc: the disc's pale fill; well outside it: nothing
			int above = map.getRGB(28, 18);
			assertEquals("drawn over all of it", 0xFF, above >>> 24);
			assertTrue("pale", (above >> 16 & 0xFF) > 200 && (above >> 8 & 0xFF) > 200 && (above & 0xFF) > 170);
			assertEquals(0, map.getRGB(28, 12) >>> 24);
			// the ring, at the disc's left edge: red for a monster, black for an item
			rings[kind] = map.getRGB(17, 28);
			assertEquals(0xFF, rings[kind] >>> 24);
		}
		assertTrue("a monster's ring is red", (rings[0] >> 16 & 0xFF) > 150 && (rings[0] & 0xFF) < 100);
		assertTrue("an item's is black", (rings[1] >> 16 & 0xFF) < 60 && (rings[1] & 0xFF) < 60);
	}

	@Test
	public void pointingAtAMonsterOpensASmallBoxThatSaysAClickOpensTheRest()
	{
		// owner, 2026-12-04: a hovered monster's box "does take up quite a bit of space"; "on hover it opens a very
		// small info box at the top right and just says what it currently says in the 1st row but the 2nd row says
		// click monster icon to expand"
		MapSettings settings = settings(true, true);
		SpawnMarks.Shown monster = SpawnMarks.visible(lumbridge(8), MapArea.SURFACE, 0, settings).stream()
			.filter(s -> s.getMark().isMonster() && s.getBounds().x < 300 && s.getBounds().y > 150).findFirst().get();
		SpawnMarks.Shown item = SpawnMarks.visible(lumbridge(8), MapArea.SURFACE, 0, settings).stream()
			.filter(s -> !s.getMark().isMonster() && s.getBounds().x < 300 && s.getBounds().y > 150).findFirst().get();
		MapPainter painter = MapPainterTest.blankPainter(new MapIcons());
		SideList box = painter.clickPreview;
		paintAt(painter, monster, settings);
		assertEquals(SpawnMarks.label(monster.getMark()), box.title());
		assertEquals(1, box.rows().size());
		assertEquals(MapPainter.MONSTER_HINT, box.rows().get(0).getText());
		// the box is two lines tall, not the height of the map
		assertTrue(box.layout(MapPainter.buttons(800, 600, true)).getPanel().height < 80);
		// a click's list has it all, as before
		assertTrue(SpawnMarks.rows(monster.getMark()).size() > 1);
		// an item's box was small already and says what it said
		paintAt(painter, item, settings);
		assertEquals(SpawnMarks.rows(item.getMark()).get(0).getText(), box.rows().get(0).getText());
	}

	private static void paintAt(MapPainter painter, SpawnMarks.Shown at, MapSettings settings)
	{
		BufferedImage image = new BufferedImage(800, 600, BufferedImage.TYPE_INT_RGB);
		java.awt.Graphics2D g = image.createGraphics();
		painter.paint(g, lumbridge(8), MapArea.SURFACE, 0, null, new java.awt.Point((int) at.getBounds().getCenterX(),
			(int) at.getBounds().getCenterY()), true, settings, Progress.NONE, null);
		g.dispose();
	}
}

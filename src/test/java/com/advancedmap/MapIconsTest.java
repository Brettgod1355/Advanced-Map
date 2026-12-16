/*
 * SPDX-License-Identifier: BSD-2-Clause
 * Copyright (c) 2026, Brettgod1355 <github.com/Brettgod1355>
 * See LICENSE for redistribution conditions and disclaimer.
 */
package com.advancedmap;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import net.runelite.client.game.AgilityShortcut;
import net.runelite.api.coords.WorldPoint;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class MapIconsTest
{
	private static final int QUEST_ICON = 715;

	static MapSettings settings(Set<String> hidden, boolean hideCompleted, boolean showHidden, boolean iconsOff)
	{
		return new MapSettings(EnumSet.allOf(IconGroup.class), hidden, Collections.emptySet(), hideCompleted, true,
			iconsOff, showHidden, true, true, RoutingPlugin.SHORTEST_PATH, FloorNumbers.GROUND_IS_FIRST, 100, true, true, true, true, 100, 100, PlayerMarker.CROSSHAIR, java.awt.Color.BLUE, 100, false, ReadyRing.PULSE, java.awt.Color.MAGENTA, java.awt.Color.WHITE, true);
	}

	private static Progress progress(int agility, int magic, QuestState cooksAssistant)
	{
		int[] levels = new int[Skill.values().length];
		levels[Skill.AGILITY.ordinal()] = agility;
		levels[Skill.MAGIC.ordinal()] = magic;
		Map<Quest, QuestState> states = new EnumMap<>(Quest.class);
		for (Quest quest : Quest.values())
		{
			states.put(quest, QuestState.NOT_STARTED);
		}
		Map<Integer, Progress.QuestInfo> quests = new HashMap<>();
		quests.put(QUEST_ICON, new Progress.QuestInfo("Cook's Assistant", cooksAssistant, 0, 0, false,
			Collections.emptyMap(), Collections.emptyList(), Collections.emptyMap(), Collections.emptyMap(), true));
		return new Progress(true, levels, states, quests, Collections.singletonMap(IconGroup.QUEST, "Quest"),
			Collections.emptyMap());
	}

	@Test
	public void shortestPathsRouteFromALandingTakesTheStraightLinesPlaceAndSortsTheList() throws Exception
	{
		// owner, 2026-12-02: "the number of tiles the character would actually have to walk/run instead of going by
		// a straight line since that doesn't account for barriers in the way"
		List<SideList.Row> rows = new java.util.ArrayList<>(MapIcons.nearestTeleports(new WorldPoint(3222, 3218, 0),
			settings(Collections.emptySet(), false, false, false), Progress.NONE));
		SideList.Row first = rows.get(0);
		SideList.Row second = rows.get(1);
		SideList.Row twelfth = rows.get(11);
		// a straight line says "direct", with Shortest Path or without; "tiles" is a walk it found (owner,
		// 2026-12-02: "I like N tiles and N direct to separate if shortest path was used", then "turning shortest
		// path plugin off changes the numbers but not the wording")
		for (SideList.Row row : rows)
		{
			assertTrue(row.getNote(), row.getNote().matches("\\d+ direct"));
		}
		// the twelfth in a straight line is 40 by route: it leads the list, which shows its first ten
		assertTrue(MapIcons.routed(rows, answer(twelfth, true, 40)));
		assertEquals(twelfth.getText(), rows.get(0).getText());
		assertEquals("40 tiles", rows.get(0).getNote());
		assertEquals(twelfth.getPoint(), rows.get(0).getPoint());
		assertSame(first, rows.get(1));
		// the rest keep their straight lines and their order until they are answered
		assertSame(first, rows.get(1));
		assertSame(second, rows.get(2));
		// the nearest in a straight line is behind a wall: 95 by route, after the 40
		assertTrue(MapIcons.routed(rows, answer(first, true, 95)));
		assertEquals("40 tiles", rows.get(0).getNote());
		assertEquals(first.getText(), rows.get(1).getText());
		assertEquals("95 tiles", rows.get(1).getNote());
		assertSame(second, rows.get(2));
		// a door, a flight of stairs and a shortcut are still on foot: their tiles count, a floor does not
		assertEquals(9, MapIcons.onFoot(java.util.Arrays.asList(new WorldPoint(3200, 3200, 0),
			new WorldPoint(3202, 3200, 0), new WorldPoint(3202, 3200, 1), new WorldPoint(3202, 3207, 1))));
		assertEquals(0, MapIcons.onFoot(Collections.emptyList()));
		// no route found from a landing: its row stays as it was, after those with one
		assertFalse(MapIcons.routed(rows, answer(second, false, 7)));
		assertSame(second, rows.get(2));
		// an answer without a path, and one to an older list's question (a row like one here, not one of these)
		java.util.Map<String, Object> none = answer(second, true, 0);
		none.remove("path");
		assertFalse(MapIcons.routed(rows, none));
		SideList.Row older = new SideList.Row(second.getText(), second.getNote(), second.getSub(),
			second.getSubColor(), second.getPoint(), second.getTarget());
		assertEquals(second, older);
		assertFalse(MapIcons.routed(rows, answer(older, true, 3)));
		assertSame(second, rows.get(2));
		assertEquals(20, rows.size());
		// seen in game, 2026-12-02 (the owner: "not showing the correct tiles"): Shortest Path's route from a far
		// landing was a teleport the player carries and a short walk, so Edgeville read "23 tiles" from the Grand
		// Exchange. That is not Edgeville's distance: its row keeps its straight line. For two days such a row was
		// dropped, and one with no way to the spot at all; with a Grand Exchange teleport carried the list there
		// fell to four rows (owner, 2026-12-04: "i think I don't want them to drop the ones its dropping and would
		// rather them show", then "everywhere"): no answer takes a row away
		java.util.Map<String, Object> ported = answer(second, true, 8);
		((List<WorldPoint>) ported.get("path")).add(0, new WorldPoint(3087, 3496, 0));
		assertEquals(-1, MapIcons.onFoot((List<?>) ported.get("path")));
		assertFalse(MapIcons.routed(rows, ported));
		java.util.Map<String, Object> noWay = answer(second, false, 0);
		noWay.put("reason", "SEARCH_EXHAUSTED");
		assertFalse(MapIcons.routed(rows, noWay));
		assertSame(second, rows.get(2));
		assertTrue(second.getNote().endsWith(" direct"));
		assertEquals(20, rows.size());
		// the plugin asks only while Shortest Path is the routing plugin, and listens only while this list is open
		String plugin = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(
			"src/main/java/com/advancedmap/AdvancedMapPlugin.java")), java.nio.charset.StandardCharsets.UTF_8);
		assertTrue(plugin.contains("sideList.owner() == near"));
	}

	/** Shortest Path's answer for a row: a route of so many tiles, walked in a line. Its cost is not read. */
	private static java.util.Map<String, Object> answer(SideList.Row row, boolean reached, int tiles)
	{
		List<WorldPoint> path = new java.util.ArrayList<>();
		for (int i = 0; i <= tiles; i++)
		{
			path.add(new WorldPoint(3200 + i, 3200, 0));
		}
		java.util.Map<String, Object> answer = new java.util.HashMap<>();
		answer.put("id", row);
		answer.put("reached", reached);
		answer.put("path", path);
		answer.put("cost", 3);
		return answer;
	}

	@Test
	public void theNearestTeleportsAreListedNearestFirstWithHowFarTheyAre() throws Exception
	{
		// owner, 2026-11-29: a right click option "Nearest teleport" with "a list of nearby teleports and how many
		// tiles away they are and clicking on them on the list would show where they are"
		MapSettings shown = settings(Collections.emptySet(), false, false, false);
		WorldPoint castle = new WorldPoint(3222, 3218, 0);
		List<SideList.Row> rows = MapIcons.nearestTeleports(castle, shown, Progress.NONE);
		// twenty: the list shows ten, and Shortest Path's routes may bring one of the others up
		assertEquals(20, rows.size());
		// the Lumbridge spell lands on this very tile; a click on its row takes the map there
		assertEquals("Lumbridge Teleport", rows.get(0).getText());
		assertEquals("0 direct", rows.get(0).getNote());
		assertEquals(castle, rows.get(0).getPoint());
		int last = 0;
		for (SideList.Row row : rows)
		{
			int tiles = Integer.parseInt(row.getNote().replace(" direct", ""));
			assertTrue(row.getText(), tiles >= last);
			last = tiles;
			// on the map the tile is on: none from under the ground
			assertEquals(row.getText(), MapArea.SURFACE, MapArea.of(row.getPoint().getY()));
			// logged out, nothing is known of what the player can cast
			assertNull(row.getText(), row.getSub());
		}
		// a spell the player cannot cast yet says what it needs, in red; one they can says nothing
		SideList.Row low = MapIcons.nearestTeleports(castle, shown, progress(1, 1, QuestState.NOT_STARTED)).get(0);
		assertEquals("Needs 31 Magic", low.getSub());
		assertEquals(MapIcons.BAD, low.getSubColor());
		assertNull(MapIcons.nearestTeleports(castle, shown, progress(1, 99, QuestState.NOT_STARTED)).get(0).getSub());
		// one the player has hidden is left out
		MapSpot lumbridge = MapIcons.teleports().stream().filter(spot -> spot.getX() == 3222 && spot.getY() == 3218)
			.findFirst().get();
		assertNotEquals("Lumbridge Teleport", MapIcons.nearestTeleports(castle,
			settings(Collections.singleton(lumbridge.getKey()), false, false, false), Progress.NONE).get(0).getText());
		// and where a transport lands (owner, 2026-11-29: "fairy rings, spirit trees and charter ships"), named as
		// its icon's box names it
		Transports.load();
		SideList.Row ring = MapIcons.nearestTeleports(new WorldPoint(2996, 3114, 0), shown, Progress.NONE).get(0);
		assertEquals("Fairy ring AIQ", ring.getText());
		assertEquals("0 direct", ring.getNote());
		assertEquals("Spirit tree: Tree Gnome Village", MapIcons.nearestTeleports(new WorldPoint(2542, 3170, 0), shown,
			Progress.NONE).get(0).getText());
		// a charter port once, though every other port sails to it
		List<SideList.Row> port = MapIcons.nearestTeleports(new WorldPoint(3038, 3192, 0), shown, Progress.NONE);
		assertEquals(20, port.size());
		assertEquals(1, port.stream().filter(row -> row.getText().equals("Charter ship: Port Sarim")).count());
		// a landing the list has no name for is its kind alone: by the Tithe Farm three rows read "Boat:" (the owner's
		// recording for the README, 2026-11-30)
		for (SideList.Row row : MapIcons.nearestTeleports(new WorldPoint(1792, 3511, 0), shown, Progress.NONE))
		{
			assertFalse(row.getText(), row.getText().endsWith(":") || row.getText().endsWith(": "));
		}
		assertEquals("Boat", new Transports.Destination(new WorldPoint(1, 1, 0), "Boat", "").title());
		assertEquals(port.size(), new java.util.HashSet<>(port).size());
		// every landing listed is ringed on the map at once (owner, 2026-12-02: "these circles around each one
		// instead of the small dot and have them all show at once"): one ring a row, as a search result's, no dots
		MapLayer rings = MapSearch.rings("rings", port.subList(0, 10), new WorldPoint(3000, 3300, 0));
		assertEquals(10, rings.getLines().size());
		// and the spot the list was asked for is marked, a diamond in the rings' color (owner, 2026-12-04: "some
		// sort of symbol where we right click and choose" Nearby teleports)
		assertEquals(1, rings.getMarkers().size());
		assertEquals(new WorldPoint(3000, 3300, 0), rings.getMarkers().get(0).getPoint());
		assertEquals(MapLayer.Shape.DIAMOND, rings.getMarkers().get(0).getShape());
		assertEquals(rings.getLines().get(0).getColor(), rings.getMarkers().get(0).getColor());
		assertEquals(MapSearch.ring("one", port.get(3).getPoint(), null).getLines().get(0).getPoints(),
			rings.getLines().get(3).getPoints());
		String plugin = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(
			"src/main/java/com/advancedmap/AdvancedMapPlugin.java")), java.nio.charset.StandardCharsets.UTF_8);
		assertTrue(plugin.contains("layers.put(MapSearch.rings(SEARCH_LAYER, icons.onIcons(rows), nearSpot));"));
		// a ring sits on the icon its landing belongs to (owner, 2026-12-02: "the circles aren't always centered
		// around the teleport properly and the canoe circle is completely off circling nothing"): the Edgeville canoe
		// lands at 3128, 3503, seven tiles from its station; fairy ring DKR's icon stands a tile off the ring; a
		// teleport's icon is its landing, though a transport's icon is near
		Transports.load();
		MapIcons icons = new MapIcons();
		icons.addRegion(48 << 8 | 54, java.util.Arrays.asList(MapSpot.icon(3131, 3509, 0, 0, IconGroup.TRANSPORT),
			MapSpot.icon(3128, 3497, 0, 0, IconGroup.TRANSPORT)));
		List<SideList.Row> onIcons = icons.onIcons(java.util.Arrays.asList(
			new SideList.Row("Canoe: Edgeville", "41 tiles", null, null, new WorldPoint(3128, 3503, 0), 41),
			new SideList.Row("Fairy ring DKR", "46 tiles", null, null, new WorldPoint(3129, 3496, 0), 46),
			new SideList.Row("Varrock GE Teleport", "9 direct", null, null, new WorldPoint(3130, 3500, 0), null),
			new SideList.Row("Canoe: Lumbridge", "300 direct", null, null, new WorldPoint(3240, 3242, 0), null)));
		assertEquals(new WorldPoint(3131, 3509, 0), onIcons.get(0).getPoint());
		assertEquals(new WorldPoint(3128, 3497, 0), onIcons.get(1).getPoint());
		assertEquals(new WorldPoint(3130, 3500, 0), onIcons.get(2).getPoint());
		// no icon found yet where it lands (that region is not drawn): the ring stays on the landing
		assertEquals(new WorldPoint(3240, 3242, 0), onIcons.get(3).getPoint());
		// under the ground, only the teleports and transports that land there
		for (SideList.Row row : MapIcons.nearestTeleports(new WorldPoint(3222, 9618, 0), shown, Progress.NONE))
		{
			assertEquals(row.getText(), MapArea.UNDERGROUND, MapArea.of(row.getPoint().getY()));
		}
	}

	@Test
	public void aHiddenIconIsLeftOutUnlessHiddenIconsAreShown()
	{
		MapSpot bank = MapSpot.icon(3208, 3220, 0, 0, 1055);
		Set<String> hidden = Collections.singleton(bank.getKey());
		assertNull(MapIcons.look(bank, settings(hidden, false, false, false), Progress.NONE));
		assertEquals(MapIcons.Look.HIDDEN, MapIcons.look(bank, settings(hidden, false, true, false), Progress.NONE));
		assertEquals(MapIcons.Look.NORMAL, MapIcons.look(bank, settings(Collections.emptySet(), false, false, false),
			Progress.NONE));
	}

	@Test
	public void hidingOneIconLeavesTheSameKindElsewhere()
	{
		MapSpot here = MapSpot.icon(3208, 3220, 0, 0, 1055);
		MapSpot there = MapSpot.icon(3092, 3243, 0, 0, 1055);
		// each hidden icon is its own setting, keyed by the icon: one bank hidden, not the other
		MapSettings hidden = settings(Collections.singleton(here.getKey()), false, false, false);
		assertTrue(hidden.isHidden(here));
		assertFalse(hidden.isHidden(there));
		// the key has no dot, so "hidden.<key>" reads back whole from the settings' names
		assertFalse(here.getKey().contains("."));
		// an earlier version's one setting reads as before, for the move to a setting each
		assertEquals(2, MapSettings.parseHidden(here.getKey() + MapSettings.SEPARATOR + there.getKey()).size());
	}

	@Test
	public void finishedQuestsAreMarkedOrLeftOut()
	{
		MapSpot quest = MapSpot.icon(3208, 3214, 0, QUEST_ICON, IconGroup.QUEST);
		Progress done = progress(1, 1, QuestState.FINISHED);
		assertEquals(MapIcons.Look.DONE, MapIcons.look(quest, settings(Collections.emptySet(), false, false, false), done));
		assertNull(MapIcons.look(quest, settings(Collections.emptySet(), true, false, false), done));
		assertEquals(MapIcons.Look.STARTED, MapIcons.look(quest, settings(Collections.emptySet(), true, false, false),
			progress(1, 1, QuestState.IN_PROGRESS)));
		assertEquals("Cook's Assistant", MapIcons.name(quest, done));
	}

	private static List<SideList.Row> questBox(QuestState state, boolean loggedIn)
	{
		Map<String, Integer> needs = new java.util.LinkedHashMap<>();
		needs.put("Magic", 33);
		needs.put("Agility", 20);
		needs.put(Progress.QUEST_POINTS, 32);
		needs.put(Progress.COMBAT, 85);
		Progress.QuestInfo info = new Progress.QuestInfo("Some quest", state, 0, 0, false, needs,
			Arrays.asList(Quest.COOKS_ASSISTANT, Quest.PRIEST_IN_PERIL), Collections.singletonMap("Farming", 49),
			Collections.singletonMap("Ranged", 40), false);
		Progress levels = progress(25, 10, QuestState.NOT_STARTED);
		Map<Quest, QuestState> states = new EnumMap<>(levels.getQuestStates());
		states.put(Quest.COOKS_ASSISTANT, QuestState.FINISHED);
		return MapIcons.notes(MapSpot.icon(3208, 3214, 0, QUEST_ICON, IconGroup.QUEST), new Progress(loggedIn,
			levels.getLevels(), states, Collections.singletonMap(QUEST_ICON, info), Collections.emptyMap(),
			Collections.singletonMap(Progress.POINTS_VAR, 32)));
	}

	private static String text(List<SideList.Row> lines)
	{
		return lines.stream().map(SideList.Row::getText).collect(java.util.stream.Collectors.joining("|"));
	}

	@Test
	public void aQuestSaysTheLevelsPointsAndQuestsItNeedsUntilItIsDone()
	{
		// asked for in the Discord, 2026-12-14: the needs on a quest's hover did not line up with the wiki's
		List<SideList.Row> lines = questBox(QuestState.NOT_STARTED, true);
		assertEquals("Not started|Novice, very short, free to play|Needs|33 Magic (you have 10)"
			+ "|20 Agility (you have 25)|32 quest points (you have 32)|85 combat"
			+ "|Cook's Assistant|Priest in Peril|To finish|49 Farming (you have 0)|Recommended|40 Ranged (you have 0)", text(lines));
		assertEquals(MapIcons.BAD, lines.get(3).getSubColor());
		assertEquals(MapIcons.GOOD, lines.get(4).getSubColor());
		assertEquals(MapIcons.GOOD, lines.get(5).getSubColor());
		assertEquals(MapIcons.GOOD, lines.get(7).getSubColor());
		assertEquals(MapIcons.BAD, lines.get(8).getSubColor());
		assertEquals("Completed|Novice, very short, free to play",
			text(questBox(QuestState.FINISHED, true)));
		assertTrue(text(questBox(null, false)).contains("|33 Magic|20 Agility|32 quest points|"));
	}

	/** A column of (skill, level) pairs as the game gives it: part 0 is every pair's skill, part 1 every pair's level. */
	private static Map<String, Integer> pairs(int combat, Integer... pairs)
	{
		return Progress.levels(combat, part -> java.util.stream.IntStream.range(0, pairs.length)
			.filter(i -> i % 2 == part).mapToObj(i -> pairs[i]).toArray());
	}

	@Test
	public void aQuestOfSeveralSkillsHasEachSkillsOwnLevel()
	{
		// Family Crest as the game's table has it. Read pair by pair it said 14 Magic and 12 Smithing (through 1.5.1)
		Map<String, Integer> crest = pairs(3, 6, 59, 14, 40, 13, 40, 12, 40);
		assertEquals("{Magic=59, Mining=40, Smithing=40, Crafting=40}", crest.toString());
		// an odd number of skills, one skill, none; combat 3 is the table's "none"
		assertEquals("{combat=50, Mining=50, Defence=30, Smithing=40}", pairs(50, 14, 50, 1, 30, 13, 40).toString());
		assertEquals("{Agility=25}", pairs(3, 16, 25).toString());
		assertEquals("{}", pairs(3).toString());
		assertEquals("{combat=85}", pairs(85).toString());
	}

	private static Progress needing(int magic)
	{
		Progress player = progress(1, magic, QuestState.NOT_STARTED);
		return new Progress(true, player.getLevels(), player.getQuestStates(), Collections.singletonMap(QUEST_ICON,
			new Progress.QuestInfo("Some quest", QuestState.NOT_STARTED, 0, 0, false, Collections.singletonMap("Magic", 33),
				Collections.emptyList(), Collections.emptyMap(), Collections.emptyMap(), magic >= 33)), Collections.emptyMap(), Collections.emptyMap());
	}

	@Test
	public void aQuestsBoxSaysTheLevelsThePlayerHasNow() throws Exception
	{
		// found by the pull request's audit, 2026-12-14: a box made once kept the levels from before a level-up, and
		// the last account's after a switch
		MapSpot quest = MapSpot.icon(3250, 3290, 0, QUEST_ICON, IconGroup.QUEST);
		// opened by a click
		SideList list = new SideList();
		MapIcons.openNotes(list, quest, needing(10));
		assertTrue(text(list.rows()).contains("33 Magic (you have 10)"));
		MapIcons.renewQuest(list, needing(40));
		assertTrue(text(list.rows()).contains("33 Magic (you have 40)"));
		// a closed one stays closed
		list.close();
		MapIcons.renewQuest(list, needing(40));
		assertFalse(list.isOpen());
		// and pointed at, the mouse still on the icon; the first paint before the account was read
		MapIcons icons = new MapIcons();
		icons.addSprite(QUEST_ICON, com.advancedmap.cache.MapSprite.of(15, 15, 0, 0, 1, 1, new int[]{0xFFFFFF}));
		icons.addRegion(3250 >> 6 << 8 | 3290 >> 6, Collections.singletonList(quest));
		MapPainter painter = MapPainterTest.blankPainter(icons);
		painter.setInfoOnHover(true);
		MapViewport.View view = new MapViewport.View(3250, 3290, 8, 800, 600);
		MapSettings shown = settings(Collections.emptySet(), false, false, false);
		java.awt.Rectangle at = icons.visible(view, MapArea.SURFACE, 0, shown, needing(10)).stream()
			.filter(icon -> icon.getSpot().equals(quest)).findFirst().get().getBounds();
		java.awt.image.BufferedImage image = new java.awt.image.BufferedImage(800, 600, 1);
		Progress[] reads = {Progress.NONE, Progress.NONE, needing(10), needing(40)};
		String[] said = new String[reads.length];
		for (int i = 0; i < reads.length; i++)
		{
			java.awt.Graphics2D g = image.createGraphics();
			painter.paint(g, view, MapArea.SURFACE, 0, null, new java.awt.Point((int) at.getCenterX(), (int) at.getCenterY()),
				true, shown, reads[i], null);
			g.dispose();
			said[i] = text(painter.clickPreview.rows());
			Thread.sleep(i == 0 ? MapPainter.HOVER_NANOS / 1_000_000 + 50 : 0);
		}
		assertEquals("", said[1]);
		assertTrue(said[2], said[2].contains("33 Magic (you have 10)"));
		assertTrue(said[3], said[3].contains("33 Magic (you have 40)"));
	}

	@Test
	public void aQuestGivenByAShopkeeperShowsTheQuestAndTheShopUnderIt() throws Exception
	{
		// owner, 2026-12-14, with a picture: Jungle Potion's icon stands on Trufitus's tile and showed only his shop,
		// its prices 10,000,000,000 gp, the wiki's way to say an item is not sold
		Shops.load();
		MapSpot quest = MapSpot.icon(2810, 3086, 0, QUEST_ICON, IconGroup.QUEST);
		Shops.Shop trufitus = Shops.of(quest);
		assertEquals("Trufitus", trufitus.getName());
		List<SideList.Row> rows = MapIcons.notes(quest, needing(10));
		assertTrue(text(rows), text(rows).startsWith("Not started|"));
		SideList.Row last = rows.get(rows.size() - 1);
		assertEquals("Trufitus", last.getText());
		assertEquals("Also here", rows.get(rows.size() - 2).getText());
		assertEquals(trufitus, last.getTarget());
		// pointed at, the same
		MapIcons icons = new MapIcons();
		icons.addSprite(QUEST_ICON, com.advancedmap.cache.MapSprite.of(15, 15, 0, 0, 1, 1, new int[]{0xFFFFFF}));
		icons.addRegion(2810 >> 6 << 8 | 3086 >> 6, Collections.singletonList(quest));
		MapPainter painter = MapPainterTest.blankPainter(icons);
		painter.setInfoOnHover(true);
		MapViewport.View view = new MapViewport.View(2810, 3086, 8, 800, 600);
		java.awt.image.BufferedImage image = new java.awt.image.BufferedImage(800, 600, 1);
		java.awt.Point on = new java.awt.Point((int) view.screenX(2810.5), (int) view.screenY(3086.5));
		for (int i = 0; i < 2; i++)
		{
			java.awt.Graphics2D g = image.createGraphics();
			painter.paint(g, view, MapArea.SURFACE, 0, null, on, true, settings(Collections.emptySet(), false, false, false),
				needing(10), null);
			g.dispose();
			Thread.sleep(i == 0 ? MapPainter.HOVER_NANOS / 1_000_000 + 50 : 0);
		}
		assertEquals("Some quest", painter.clickPreview.title());
		// an icon with no box of its own still stands for the shop, and no price is the wiki's placeholder
		assertTrue(MapIcons.notes(MapSpot.icon(2810, 3086, 0, 0, 99999), Progress.NONE).isEmpty());
		assertEquals("Buys only", trufitus.getItems().get(0).priceText());
		for (Shops.Shop shop : Shops.all())
		{
			for (Shops.Item item : shop.getItems())
			{
				assertFalse(shop.getName() + ": " + item.getName(), item.priceText().contains("10,000,000,000"));
			}
		}
	}

	@Test
	public void aHolidayEventsIconIsNotTheShopBesideIt()
	{
		// owner, 2026-12-16, with a picture: the Christmas event's icon in Varrock showed Nevet's Events Reward Shop
		Shops.load();
		MapSpot event = MapSpot.icon(3209, 3435, 0, 1, 1119);
		assertEquals("Events Reward Shop", Shops.of(event).getName());
		Progress names = new Progress(false, new int[Skill.values().length], Collections.emptyMap(), Collections.emptyMap(),
			Collections.singletonMap(1119, "Holiday event"), Collections.emptyMap());
		assertEquals("A holiday event is on here, for a limited time|Also here|Events Reward Shop",
			text(MapIcons.notes(event, names)));
		assertTrue(MapIcons.wikiUrl(event, names).endsWith("search=Holiday+event"));
	}

	@Test
	public void aQuestNotStartedIsMarkedForWhetherThePlayerHasAllItNeeds()
	{
		MapSpot quest = MapSpot.icon(3208, 3214, 0, QUEST_ICON, IconGroup.QUEST);
		MapSettings shown = settings(Collections.emptySet(), false, false, false);
		Progress able = progress(1, 1, QuestState.NOT_STARTED);
		assertEquals(MapIcons.Look.READY, MapIcons.look(quest, shown, able));
		Progress.QuestInfo info = able.getQuestsByIcon().get(QUEST_ICON);
		Progress unable = new Progress(true, able.getLevels(), able.getQuestStates(), Collections.singletonMap(QUEST_ICON,
			new Progress.QuestInfo(info.getName(), info.getState(), 0, 0, false, info.getLevels(), info.getQuests(), Collections.emptyMap(), Collections.emptyMap(), false)),
			Collections.emptyMap(), Collections.emptyMap());
		assertEquals(MapIcons.Look.NOT_READY, MapIcons.look(quest, shown, unable));
		// what decides it: every level and every quest done, and nothing while logged out
		Map<String, Integer> needs = Collections.singletonMap("Agility", 20);
		List<Quest> first = Collections.singletonList(Quest.COOKS_ASSISTANT);
		assertTrue(progress(20, 1, QuestState.NOT_STARTED).hasAll(needs, Collections.emptyList()));
		assertFalse(progress(19, 1, QuestState.NOT_STARTED).hasAll(needs, Collections.emptyList()));
		assertFalse(progress(20, 1, QuestState.NOT_STARTED).hasAll(needs, first));
		assertFalse(Progress.NONE.hasAll(Collections.emptyMap(), Collections.emptyList()));
	}

	@Test
	public void recipeForDisasterSaysWhatEachOfItsPartsNeedsGreenOrRed()
	{
		// owner, 2026-12-14: "can we make it so the requirements to finish are red/green", "subsections for each part"
		Progress player = progress(50, 60, QuestState.NOT_STARTED);
		Map<Quest, QuestState> states = new EnumMap<>(player.getQuestStates());
		states.put(Quest.COOKS_ASSISTANT, QuestState.FINISHED);
		for (QuestState state : new QuestState[]{QuestState.IN_PROGRESS, QuestState.FINISHED})
		{
			Map<Integer, Progress.QuestInfo> quests = new HashMap<>();
			quests.put(QUEST_ICON, part("Recipe for Disaster", state, "Cooking", 10, Quest.COOKS_ASSISTANT));
			quests.put(-2310, part("Recipe for Disaster - Pirate Pete", QuestState.IN_PROGRESS, "Cooking", 31,
				null));
			quests.put(-2307, part("Recipe for Disaster - Another Cook's Quest", QuestState.FINISHED, "Cooking", 10,
				Quest.COOKS_ASSISTANT));
			quests.put(-2314, part("Recipe for Disaster - Sir Amik Varze", QuestState.NOT_STARTED, "Agility", 48,
				Quest.COOKS_ASSISTANT));
			List<SideList.Row> rows = MapIcons.notes(MapSpot.icon(3208, 3214, 0, QUEST_ICON, IconGroup.QUEST),
				new Progress(true, player.getLevels(), states, quests, Collections.emptyMap(), Collections.emptyMap()));
			String box = text(rows);
			assertEquals(box, state == QuestState.IN_PROGRESS,
				box.contains("|Needs|10 Cooking (you have 0)|Cook's Assistant|To finish|59 Magic (you have 60)|Another"));
			// in the game's order, whatever the map's; done ones only say so, and no part names another
			assertEquals(box, state == QuestState.IN_PROGRESS, box.endsWith("|Another Cook's Quest|Completed|Pirate Pete"
				+ "|In progress|31 Cooking (you have 0)|Sir Amik Varze|48 Agility (you have 50)|Cook's Assistant"
				+ "|Part of Legends' Quest"));
			assertEquals(state == QuestState.IN_PROGRESS, rows.stream().anyMatch(SideList.Row::isHeading));
			for (SideList.Row row : rows)
			{
				if (row.getText().startsWith("59 Magic") || row.getText().startsWith("48 Agility"))
				{
					assertEquals(row.getText(), MapIcons.GOOD, row.getSubColor());
				}
				else if (row.getText().startsWith("31 Cooking") || row.getText().startsWith("Part of"))
				{
					assertEquals(row.getText(), MapIcons.BAD, row.getSubColor());
				}
			}
		}
	}

	private static Progress.QuestInfo part(String name, QuestState state, String need, int level, Quest first)
	{
		return new Progress.QuestInfo(name, state, 0, 0, true, Collections.singletonMap(need, level),
			Collections.singletonList(first), name.equals("Recipe for Disaster") ? Collections.singletonMap("Magic", 59)
				: Collections.emptyMap(), Collections.emptyMap(), false);
	}

	@Test
	public void whereTheGameAndTheWikiDifferAQuestsNeedsAreTheWikis()
	{
		Map<String, Integer> needs = new HashMap<>();
		needs.put("Crafting", 40);
		needs.put("Woodcutting", 40);
		needs.put("Fletching", 25);
		needs.put(Progress.QUEST_POINTS, -1);
		Progress.correct("The Fremennik Trials", needs, new java.util.ArrayList<>());
		assertEquals(Collections.emptyMap(), needs);
		List<Quest> first = new java.util.ArrayList<>(Arrays.asList(Quest.RAG_AND_BONE_MAN_I, Quest.HORROR_FROM_THE_DEEP));
		Progress.correct("Rag and Bone Man II", needs, first);
		assertEquals(Collections.singletonList(Quest.RAG_AND_BONE_MAN_I), first);
		// every row names a quest, and a skill, the quest points or another quest
		Set<String> known = new java.util.HashSet<>(Arrays.asList(Progress.QUEST_POINTS, Progress.COMBAT));
		for (Skill skill : Skill.values())
		{
			known.add(skill.getName());
		}
		Set<String> quests = new java.util.HashSet<>();
		for (Quest quest : Quest.values())
		{
			known.add(quest.name());
			quests.add(quest.getName());
		}
		for (String[] row : DataFiles.rows("quest-needs.tsv"))
		{
			assertEquals(row[0], 3, row.length);
			// "*" after the name: what is recommended; "+": what only finishing it needs
			assertTrue(row[0], quests.contains(row[0].replaceFirst("[*+]$", "")));
			assertTrue(row[1], known.contains(row[1]));
		}
	}

	@Test
	public void aShortcutAboveTheAgilityLevelIsLocked()
	{
		AgilityShortcut shortcut = null;
		for (AgilityShortcut candidate : AgilityShortcut.values())
		{
			if (candidate.getWorldMapLocation() != null && candidate.getLevel() > 30)
			{
				shortcut = candidate;
				break;
			}
		}
		assertNotNull(shortcut);
		MapSpot spot = MapSpot.icon(shortcut.getWorldMapLocation().getX(), shortcut.getWorldMapLocation().getY(), 0, 0,
			IconGroup.AGILITY_SHORTCUT);
		assertNotNull(spot.getShortcut());
		MapSettings shown = settings(Collections.emptySet(), false, false, false);
		assertEquals(MapIcons.Look.LOCKED, MapIcons.look(spot, shown, progress(spot.getShortcut().getLevel() - 1, 1,
			QuestState.NOT_STARTED)));
		assertEquals(MapIcons.Look.NORMAL, MapIcons.look(spot, shown, progress(spot.getShortcut().getLevel(), 1,
			QuestState.NOT_STARTED)));
		assertEquals(MapIcons.Look.NORMAL, MapIcons.look(spot, shown, Progress.NONE));
	}

	@Test
	public void eachFishingSpotOfTheColonySaysMonkfish() throws Exception
	{
		// owner, 2026-11-30, of the icons at 2329, 3701 and 2348, 3702, whose boxes said only "Fishing spot":
		// "these are both monkfish fishing spots". RuneLite's list has the colony once, at 2308, 3700
		new MapSearch().load();
		for (int[] tile : new int[][]{{2308, 3700}, {2329, 3701}, {2348, 3702}})
		{
			MapSearch.SkillSpot spot = MapSearch.skillNear(true, tile[0], tile[1], 0);
			assertNotNull(tile[0] + ", " + tile[1], spot);
			assertEquals(Collections.singletonList("Monkfish"), spot.getWhat());
		}
	}

	@Test
	public void aMinigamesBoxSaysWhatItIsAndWhatItGives() throws Exception
	{
		// owner, 2026-11-29: "have what the rewards of the minigames are listed in the info box and maybe a short
		// description"; by the name the box shows, so every icon of a minigame says the same
		new MapSearch().load();
		MapSpot assault = MapSpot.icon(2531, 3569, 0, 0, IconGroup.MINIGAME);
		assertEquals("Barbarian Assault", MapIcons.name(assault, Progress.NONE));
		// in the list on the right, as a boss's details are, not in the box beside the icon (owner, 2026-11-29: "I was
		// hoping the info for minigames would be more of an info box at the top right corner like how bosses are")
		List<SideList.Row> rows = MapIcons.notes(assault, Progress.NONE);
		assertEquals(4, rows.size());
		assertEquals("A team of five fights ten waves of Penance", rows.get(0).getText());
		assertEquals("Needs nothing, though higher combat helps", rows.get(1).getText());
		assertEquals("Rewards", rows.get(2).getText());
		assertTrue(rows.get(2).isHeading());
		assertFalse(rows.get(3).isHeading());
		assertTrue(rows.get(3).getText(), rows.get(3).getText().startsWith("Fighter torso, Penance gloves and skirt")
			&& rows.get(3).getText().endsWith("Granite body, Pet penance queen"));
		// a long row wraps to the list's width, and no row moves the map or opens anything
		assertTrue(rows.get(3).textLines().size() > 1);
		for (SideList.Row row : rows)
		{
			assertNull(row.getPoint());
		}
		// the box beside the icon keeps its name and tile only
		assertEquals(1, MapIcons.info(assault, Progress.NONE, false, FloorNumbers.GROUND_IS_FIRST).size());
		// an icon with no row has no list
		assertTrue(MapIcons.notes(MapSpot.icon(3222, 3218, 0, 0, IconGroup.MINIGAME), Progress.NONE).isEmpty());
		// the click that keeps the list gives it the Wiki button a boss's has (owner: "has a wiki button at the
		// bottom of it"), and pointing at the icon shows it the same
		String plugin = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(
			"src/main/java/com/advancedmap/AdvancedMapPlugin.java")), java.nio.charset.StandardCharsets.UTF_8);
		assertTrue(plugin.contains("MapIcons.openNotes(sideList, icon.getSpot(), progress);"));
		String painter = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(
			"src/main/java/com/advancedmap/MapPainter.java")), java.nio.charset.StandardCharsets.UTF_8);
		assertTrue(painter.contains("() -> MapIcons.name(spot, progress), () -> notes, true);"));
		// the table itself: a name and its rows in every row (the list reads both without asking), and every name
		// one the map gives a minigame, or a quest's
		java.util.Set<String> minigames = new java.util.HashSet<>();
		for (String[] place : DataFiles.rows("places.tsv"))
		{
			minigames.add(place[1]);
		}
		minigames.add("Holiday event");
		// or a quest's, which adds to what the game's own table says it needs
		for (Quest quest : Quest.values())
		{
			minigames.add(quest.getName());
		}
		List<String[]> notes = DataFiles.rows("icon-notes.tsv");
		assertFalse(notes.isEmpty());
		for (String[] row : notes)
		{
			assertEquals(String.join("|", row), 2, row.length);
			assertTrue(row[0], minigames.contains(row[0]));
			for (String line : row[1].split(";"))
			{
				assertTrue(row[0] + ": " + line, !line.trim().isEmpty() && !line.equals("#"));
			}
		}
	}

	@Test
	public void theKalphiteLairsCreviceIsFoundWhereTheMapDrawsItAndNeedsTheEliteDiary()
	{
		// RuneLite places it where the game's own world map draws the lair (3214, 9508); Advanced Map draws the lair on
		// its own tiles, and the owner saw the icon at 3503, 9508, Floor 3 (2026-11-07)
		MapSpot crevice = MapSpot.icon(3503, 9508, 2, 0, IconGroup.AGILITY_SHORTCUT);
		assertEquals(net.runelite.client.game.AgilityShortcut.KALPHITE_WALL, crevice.getShortcut());
		List<String> lines = new java.util.ArrayList<>();
		for (MapIcons.Line line : MapIcons.info(crevice, Progress.NONE, false, FloorNumbers.GROUND_IS_FIRST))
		{
			lines.add(line.getText());
		}
		assertTrue(lines.toString(), lines.contains("Needs the Elite Desert Diary"));

		// green once the diary is done, red until, plain while logged out (owner: "red (not done) or green")
		int elite = net.runelite.api.gameval.VarbitID.DESERT_DIARY_ELITE_COMPLETE;
		assertTrue(Shortcuts.needVars().contains(elite));
		Shortcuts.Need need = Shortcuts.needs(crevice.getShortcut());
		assertEquals(MapIcons.GOOD, MapIcons.needLine(need, diary(elite, 1)).getColor());
		assertEquals(MapIcons.BAD, MapIcons.needLine(need, diary(elite, 0)).getColor());
		assertEquals(MapIcons.PLAIN, MapIcons.needLine(need, Progress.NONE).getColor());
	}

	@Test
	public void theOtherShortcutsThatNeedADiarySayWhich()
	{
		// the wiki's Shortcuts page, 2026-11-07: every shortcut whose use needs a diary (both ends where RuneLite has two)
		Map<String, Integer> diaries = new HashMap<>();
		diaries.put("Needs the Easy Falador Diary", net.runelite.api.gameval.VarbitID.FALADOR_DIARY_EASY_COMPLETE);
		diaries.put("Needs the Medium Wilderness Diary",
			net.runelite.api.gameval.VarbitID.WILDERNESS_DIARY_MEDIUM_COMPLETE);
		diaries.put("Needs the Medium Falador Diary", net.runelite.api.gameval.VarbitID.FALADOR_DIARY_MEDIUM_COMPLETE);
		diaries.put("Needs the Hard Falador Diary", net.runelite.api.gameval.VarbitID.FALADOR_DIARY_HARD_COMPLETE);
		Map<net.runelite.client.game.AgilityShortcut, String> wanted = new HashMap<>();
		wanted.put(net.runelite.client.game.AgilityShortcut.GOBLIN_VILLAGE_WALL, "Needs the Easy Falador Diary");
		wanted.put(net.runelite.client.game.AgilityShortcut.DEEP_WILDERNESS_DUNGEON_CREVICE_NORTH,
			"Needs the Medium Wilderness Diary");
		wanted.put(net.runelite.client.game.AgilityShortcut.DEEP_WILDERNESS_DUNGEON_CREVICE_SOUTH,
			"Needs the Medium Wilderness Diary");
		wanted.put(net.runelite.client.game.AgilityShortcut.MOTHERLODE_MINE_WALL_EAST, "Needs the Medium Falador Diary");
		wanted.put(net.runelite.client.game.AgilityShortcut.MOTHERLODE_MINE_WALL_WEST, "Needs the Medium Falador Diary");
		wanted.put(net.runelite.client.game.AgilityShortcut.HEROES_GUILD_TUNNEL_EAST, "Needs the Hard Falador Diary");
		wanted.put(net.runelite.client.game.AgilityShortcut.HEROES_GUILD_TUNNEL_WEST, "Needs the Hard Falador Diary");
		for (Map.Entry<net.runelite.client.game.AgilityShortcut, String> each : wanted.entrySet())
		{
			Shortcuts.Need need = Shortcuts.needs(each.getKey());
			assertEquals(each.getKey().name(), new Shortcuts.Need(each.getValue(), diaries.get(each.getValue())), need);
		}
		assertTrue(Shortcuts.needVars().containsAll(diaries.values()));
		// the Motherlode Mine's wall is where the map draws the mine (the owner's hover, 2026-11-07), 641 tiles east
		// and 4,032 south of RuneLite's world-map place, as the Kalphite crevice is
		assertEquals(net.runelite.client.game.AgilityShortcut.MOTHERLODE_MINE_WALL_EAST,
			MapSpot.icon(3765, 5671, 0, 0, IconGroup.AGILITY_SHORTCUT).getShortcut());
		assertEquals(net.runelite.client.game.AgilityShortcut.MOTHERLODE_MINE_WALL_WEST,
			MapSpot.icon(3759, 5670, 0, 0, IconGroup.AGILITY_SHORTCUT).getShortcut());
	}

	private static Progress diary(int varbit, int value)
	{
		return new Progress(true, new int[Skill.values().length], new EnumMap<>(Quest.class), Collections.emptyMap(),
			Collections.emptyMap(), Collections.singletonMap(varbit, value));
	}

	@Test
	public void theNearestIconsListNamesEachAsItsBoxDoes()
	{
		// "minigames" and "agility shortcut" searched: each row as its box calls it, not the nearest place's name
		// (Gnome Ball read "Lower level"; owner, 2026-11-07)
		List<MapSpot> all = java.util.Arrays.asList(MapSpot.icon(1934, 5536, 0, 0, 7001),
			MapSpot.icon(3503, 9508, 2, 0, IconGroup.AGILITY_SHORTCUT));
		Map<Integer, String> names = new HashMap<>();
		names.put(7001, "Minigame");
		names.put(IconGroup.AGILITY_SHORTCUT, "Agility shortcut");
		Progress progress = new Progress(false, new int[Skill.values().length], new EnumMap<>(Quest.class),
			Collections.emptyMap(), names, Collections.emptyMap());
		net.runelite.api.coords.WorldPoint from = new net.runelite.api.coords.WorldPoint(3222, 3218, 0);
		List<MapLabels.Label> lowerLevel = Collections.singletonList(new MapLabels.Label(
			Collections.singletonList("Lower level"), 1940, 5540, MapLabels.PLACE, java.awt.Color.YELLOW));
		assertEquals("Gnome Ball", AdvancedMapPlugin.nearestRows(Collections.singletonList(
			new net.runelite.api.coords.WorldPoint(1934, 5536, 0)), from, "Minigame", all, progress, lowerLevel)
			.get(0).getText());
		assertEquals("Crevice", AdvancedMapPlugin.nearestRows(Collections.singletonList(
			new net.runelite.api.coords.WorldPoint(3503, 9508, 2)), from, "Agility shortcut", all, progress, lowerLevel)
			.get(0).getText());
		// an icon with nothing of its own is called by the nearest place
		assertEquals("Lower level", AdvancedMapPlugin.nearestRows(Collections.singletonList(
			new net.runelite.api.coords.WorldPoint(1941, 5541, 0)), from, "Minigame", all, progress, lowerLevel)
			.get(0).getText());
	}

	@Test
	public void onlyAMinigameIconIsNamedAfterTheMinigameNearIt()
	{
		new MapSearch().load();
		// the game's names of the two kinds (1087 the star, 1061 the training dummy): Burthorpe's dummies stand four
		// tiles from the way into the Rogues' Den
		Map<Integer, String> names = new HashMap<>();
		names.put(1087, "Minigame");
		names.put(1061, "Combat training");
		Progress progress = new Progress(false, new int[Skill.values().length], new EnumMap<>(Quest.class),
			Collections.emptyMap(), names, Collections.emptyMap());
		assertEquals("Rogues' Den", MapIcons.name(MapSpot.icon(2905, 3537, 0, 40, 1087), progress));
		assertEquals("Combat training", MapIcons.name(MapSpot.icon(2901, 3533, 0, 11, 1061), progress));
	}

	@Test
	public void aDuplicateIconTheListLeavesOutIsNeverKept()
	{
		// the Gnome Restaurant's minigame icon twice, the second on a copy of the Gnome Stronghold (owner, 2026-11-07)
		MapIcons icons = new MapIcons();
		MapSpot copy = MapSpot.icon(2309, 5422, 1, 0, 1);
		MapSpot kept = MapSpot.icon(1989, 5550, 1, 0, 1);
		assertTrue(MapIcons.removed(copy));
		assertFalse(MapIcons.removed(kept));
		assertFalse("another floor of the tile is another icon", MapIcons.removed(MapSpot.icon(2309, 5422, 0, 0, 1)));
		icons.addRegion(1, java.util.Arrays.asList(copy, kept));
		assertEquals(Collections.singletonList(kept), icons.allSpots(Progress.NONE));
	}

	@Test
	public void aShortcutIconFarFromAnyKnownShortcutHasNoLevel()
	{
		assertNull(MapSpot.nearestShortcut(10, 10));
	}

	@Test
	public void teleportSpellsNeedTheirLevelAndQuest() throws Exception
	{
		MapSettings shown = settings(Collections.emptySet(), false, false, false);
		MapSpot varrock = MapSpot.teleport(Teleport.named("VARROCK"));
		assertEquals(MapIcons.Look.NORMAL, MapIcons.look(varrock, shown, progress(1, 25, QuestState.NOT_STARTED)));
		assertEquals(MapIcons.Look.LOCKED, MapIcons.look(varrock, shown, progress(1, 24, QuestState.NOT_STARTED)));
		// Ancient Magicks need Desert Treasure I, not started here
		assertEquals(MapIcons.Look.LOCKED, MapIcons.look(MapSpot.teleport(Teleport.named("PADDEWWA")), shown,
			progress(1, 99, QuestState.NOT_STARTED)));
		assertEquals(Quest.PLAGUE_CITY, MapIcons.requiredQuest(Teleport.named("ARDOUGNE")));
		assertEquals(Quest.WATCHTOWER, MapIcons.requiredQuest(Teleport.named("WATCHTOWER_YANILLE")));
		assertEquals(Quest.EADGARS_RUSE, MapIcons.requiredQuest(Teleport.named("TROLLHEIM")));
		assertEquals(Quest.RECIPE_FOR_DISASTER__KING_AWOWOGEI, MapIcons.requiredQuest(Teleport.named("APE_ATOLL")));
		assertEquals(Quest.CLIENT_OF_KOUREND, MapIcons.requiredQuest(Teleport.named("KOUREND")));
		assertEquals(Quest.TWILIGHTS_PROMISE, MapIcons.requiredQuest(Teleport.named("CIVITAS_ILLA_FORTIS")));
		assertNull(MapIcons.requiredQuest(Teleport.named("LUMBRIDGE")));
		// a runecrafting altar's box: what it is, its Runecraft level, its quest; never grayed, and no teleport
		MapSpot cosmic = MapSpot.teleport(Teleport.named("COSMIC_ALTAR"));
		assertEquals("Cosmic Altar", MapIcons.name(cosmic, progress(1, 1, QuestState.NOT_STARTED)));
		List<String> box = new java.util.ArrayList<>();
		for (MapIcons.Line line : MapIcons.info(cosmic, progress(1, 1, QuestState.NOT_STARTED), false,
			FloorNumbers.GROUND_IS_FIRST))
		{
			box.add(line.getText());
		}
		assertEquals(java.util.Arrays.asList("Runecrafting altar", "Needs 27 Runecraft (you have 0)",
			"Needs Lost City", "2408, 4377"), box);
		assertEquals(MapIcons.Look.NORMAL, MapIcons.look(cosmic, shown, progress(1, 1, QuestState.NOT_STARTED)));
		for (SideList.Row row : MapIcons.nearestTeleports(new WorldPoint(2985, 3293, 0), shown, Progress.NONE))
		{
			assertFalse(row.getText(), row.getText().endsWith(" Altar") && !row.getText().contains(":"));
		}
		String plugin = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(
			"src/main/java/com/advancedmap/AdvancedMapPlugin.java")), java.nio.charset.StandardCharsets.UTF_8);
		// and the search finds each by its name
		assertTrue(plugin.contains("out.add(new MapSearch.Entry(MapSearch.Kind.ICON, altar.title(), altar.getType().label,"));
		// a teleport by item is never marked: whether the player has the item is not known
		assertEquals(MapIcons.Look.NORMAL, MapIcons.look(MapSpot.teleport(Teleport.named("BARBARIAN_ASSAULT")), shown,
			progress(1, 1, QuestState.NOT_STARTED)));
	}

	@Test
	public void theInfoBoxSaysWhatIsMissing()
	{
		List<MapIcons.Line> lines = MapIcons.info(MapSpot.teleport(Teleport.named("VARROCK")), progress(1, 20, QuestState.NOT_STARTED),
			false, FloorNumbers.GROUND_IS_FIRST);
		assertTrue(lines.stream().anyMatch(line -> line.getText().equals("Needs 25 Magic (you have 20)")
			&& line.getColor().equals(MapIcons.BAD)));
		assertEquals("Varrock Teleport", Teleport.named("VARROCK").title());
		assertEquals("Games Necklace: Barbarian Assault", Teleport.named("BARBARIAN_ASSAULT").title());
		// the game's own spelling of its names, as the wiki page of Kharedst's memoirs writes it
		assertEquals("Kharedst's Memoirs: Jewellery of Jubilation (Lovakengj)", Teleport.named("KHAREDSTS_MEMOIRS_LOVAKENGJ").title());
	}

	@Test
	public void noIconsWhenZoomedOutOrTurnedOff()
	{
		MapIcons icons = new MapIcons();
		MapSettings on = settings(Collections.emptySet(), false, false, false);
		MapViewport.View near = new MapViewport.View(3213, 3424, 4, 800, 600);
		assertFalse(icons.visible(near, MapArea.SURFACE, 0, on, Progress.NONE).isEmpty());
		MapViewport.View far = new MapViewport.View(3213, 3424, MapIcons.ICON_ZOOM / 2, 800, 600);
		assertTrue(icons.visible(far, MapArea.SURFACE, 0, on, Progress.NONE).isEmpty());
		assertTrue(icons.visible(near, MapArea.SURFACE, 0, settings(Collections.emptySet(), false, false, true),
			Progress.NONE).isEmpty());
	}

	@Test
	public void aClickFindsTheIconUnderIt()
	{
		MapIcons icons = new MapIcons();
		MapViewport.View view = new MapViewport.View(3213.5, 3424.5, 4, 800, 600);
		List<MapIcons.Shown> shown = icons.visible(view, MapArea.SURFACE, 0, settings(Collections.emptySet(), false, false,
			false), Progress.NONE);
		MapIcons.Shown varrock = MapIcons.at(shown, 400, 300);
		assertNotNull(varrock);
		assertEquals(Teleport.named("VARROCK"), varrock.getSpot().getTeleport());
		assertNull(MapIcons.at(shown, 5, 5));
	}

	@Test
	public void everyCategoryBelongsToAGroup()
	{
		assertEquals(IconGroup.BANKS, IconGroup.of(1055));
		assertEquals(IconGroup.QUESTS, IconGroup.of(IconGroup.QUEST));
		assertEquals(IconGroup.AGILITY, IconGroup.of(IconGroup.AGILITY_SHORTCUT));
		assertEquals(IconGroup.OTHER, IconGroup.of(99999));
	}

	@Test
	public void zoomedOutTheGroundShowsEveryFloorsIconsAndZoomedInEachFloorOnlyItsOwn()
	{
		MapIcons icons = new MapIcons();
		icons.addSprite(0, com.advancedmap.cache.MapSprite.of(15, 15, 0, 0, 1, 1, new int[]{0xFFFFFF}));
		// Lumbridge Castle's bank is on its top floor
		MapSpot bank = MapSpot.icon(3208, 3220, 2, 0, 1055);
		icons.addRegion(3208 >> 6 << 8 | 3220 >> 6, Collections.singletonList(bank));
		MapSettings on = settings(Collections.emptySet(), false, false, false);
		MapViewport.View out = new MapViewport.View(3208, 3220, MapIcons.OWN_FLOOR_ZOOM - 0.5, 800, 600);
		assertTrue(has(icons.visible(out, MapArea.SURFACE, 0, on, Progress.NONE), bank));
		assertTrue(has(icons.visible(out, MapArea.SURFACE, 2, on, Progress.NONE), bank));
		assertFalse(has(icons.visible(out, MapArea.SURFACE, 1, on, Progress.NONE), bank));
		// underground each floor shows its own at any zoom: the door of the Underground Pass's lower level, one floor up
		// over an empty ground floor, stood on nothing there (issue 9; owner, 2026-12-13)
		MapSpot door = MapSpot.icon(2174, 4725, 1, 0, IconGroup.DUNGEON);
		icons.addRegion(2174 >> 6 << 8 | 4725 >> 6, Collections.singletonList(door));
		MapViewport.View pass = new MapViewport.View(2174, 4725, MapIcons.OWN_FLOOR_ZOOM - 0.5, 800, 600);
		assertFalse(has(icons.visible(pass, MapArea.UNDERGROUND, 0, on, Progress.NONE), door));
		assertTrue(has(icons.visible(pass, MapArea.UNDERGROUND, 1, on, Progress.NONE), door));
		MapViewport.View in = new MapViewport.View(3208, 3220, MapIcons.OWN_FLOOR_ZOOM, 800, 600);
		assertFalse(has(icons.visible(in, MapArea.SURFACE, 0, on, Progress.NONE), bank));
		assertTrue(has(icons.visible(in, MapArea.SURFACE, 2, on, Progress.NONE), bank));
		assertFalse(has(icons.visible(in, MapArea.SURFACE, 1, on, Progress.NONE), bank));
		// the floors come apart at Zoom 15 (owner, 2026-11-29: "move the cutoff to level 15"; at Zoom 12 the bank was
		// gone from the ground while the whole castle was 90 pixels wide)
		MapViewport.View zoom14 = new MapViewport.View(3208, 3220, MapViewport.zoomOf(14), 800, 600);
		assertTrue(has(icons.visible(zoom14, MapArea.SURFACE, 0, on, Progress.NONE), bank));
		MapViewport.View zoom15 = new MapViewport.View(3208, 3220, MapViewport.zoomOf(15), 800, 600);
		assertFalse(has(icons.visible(zoom15, MapArea.SURFACE, 0, on, Progress.NONE), bank));
		assertTrue(has(icons.visible(zoom15, MapArea.SURFACE, 2, on, Progress.NONE), bank));
	}

	@Test
	public void floorsAreNumberedFromTheGroundOrFromTheFloorAboveIt()
	{
		assertEquals("Ground floor", FloorNumbers.GROUND_IS_FIRST.name(0));
		assertEquals("Floor 2", FloorNumbers.GROUND_IS_FIRST.name(1));
		assertEquals("Floor 4", FloorNumbers.GROUND_IS_FIRST.name(3));
		assertEquals("Ground floor", FloorNumbers.FIRST_ABOVE_GROUND.name(0));
		assertEquals("Floor 1", FloorNumbers.FIRST_ABOVE_GROUND.name(1));
		// the floor buttons' short names
		assertEquals("G", FloorNumbers.GROUND_IS_FIRST.shortName(0));
		assertEquals("2", FloorNumbers.GROUND_IS_FIRST.shortName(1));
		assertEquals("1", FloorNumbers.FIRST_ABOVE_GROUND.shortName(1));
	}

	private static boolean has(List<MapIcons.Shown> shown, MapSpot spot)
	{
		return shown.stream().anyMatch(icon -> icon.getSpot().equals(spot));
	}

	@Test
	public void aTeleportWithoutItsOwnPictureShowsItsItemOnceThatArrivesAndAGrayedCopyIsKept()
	{
		Teleport item = null;
		Teleport minigame = null;
		for (Teleport teleport : Teleport.values())
		{
			if (teleport.picture() == null && teleport.iconItem() >= 0 && item == null)
			{
				item = teleport;
			}
			if (teleport.picture() == null && Teleport.MINIGAME_ICON.equals(teleport.getIcon()) && minigame == null)
			{
				minigame = teleport;
			}
		}
		assertNotNull("a teleport drawn with its item's picture", item);
		assertNotNull("a teleport drawn with the game's minigame icon", minigame);
		MapIcons icons = new MapIcons();
		assertNull("nothing until the item's picture is loaded", icons.teleportPicture(item, false));
		assertNull("nothing until the minigame icon is found", icons.teleportPicture(minigame, false));
		java.awt.image.BufferedImage disc = new java.awt.image.BufferedImage(15, 15,
			java.awt.image.BufferedImage.TYPE_INT_ARGB);
		int wanted = item.iconItem();
		icons.setItemPictures(id -> id == wanted ? disc : null);
		assertSame(disc, icons.teleportPicture(item, false));
		java.awt.image.BufferedImage gray = icons.teleportPicture(item, true);
		assertNotNull(gray);
		assertNotSame("grayed, not the item's own picture", disc, gray);
		assertSame("the grayed copy is kept, not made again each paint", gray, icons.teleportPicture(item, true));
	}

	@Test
	public void aRowOfTheAddedIconsListIsDrawnWithThePictureOfItsKind()
	{
		// owner, 2026-11-14: the Blast Furnace's ore seller and armour store, which the game's map does not mark
		Map<Integer, String> names = new java.util.HashMap<>();
		names.put(1049, "General store");
		names.put(1052, "Mining shop");
		names.put(1053, "Platebody shop");
		Progress kinds = new Progress(true, new int[Skill.values().length], new EnumMap<>(Quest.class),
			Collections.emptyMap(), names, Collections.emptyMap());
		// a kind with no name comes first: the others' icons must not wait on its name (deep scan, 2026-11-15)
		Map<Integer, Integer> areas = new java.util.LinkedHashMap<>();
		areas.put(1, 9000);
		areas.put(1049, 9001);
		areas.put(1052, 9002);
		areas.put(1053, 9003);
		MapIcons icons = new MapIcons();
		MapSettings on = settings(Collections.emptySet(), false, false, false);
		MapViewport.View furnace = new MapViewport.View(1937, 4966, 4, 800, 600);
		// nothing before the game's kinds are read, nor while their names are not known
		assertTrue(icons.visible(furnace, MapArea.UNDERGROUND, 0, on, kinds).isEmpty());
		icons.setKindAreas(areas);
		// the game's pictures of the kinds, read just before (as the plugin does)
		icons.addSprite(9002, com.advancedmap.cache.MapSprite.of(15, 15, 0, 0, 1, 1, new int[]{0xFFFFFF}));
		icons.addSprite(9003, com.advancedmap.cache.MapSprite.of(15, 15, 0, 0, 1, 1, new int[]{0xFFFFFF}));
		assertTrue(icons.visible(furnace, MapArea.UNDERGROUND, 0, on, Progress.NONE).isEmpty());
		List<MapIcons.Shown> shown = icons.visible(furnace, MapArea.UNDERGROUND, 0, on, kinds);
		assertEquals(2, shown.size());
		MapSpot ore = shown.stream().map(MapIcons.Shown::getSpot).filter(s -> s.getX() == 1936).findFirst().get();
		assertEquals(9002, ore.getAreaId());
		assertEquals(1052, ore.getCategory());
		assertEquals(IconGroup.SHOPS, ore.getGroup());
		// and the map's other lists see them too (the map check, the search's icons)
		assertEquals(2, icons.allSpots(kinds).size());
	}

	@Test
	public void theAddedIconsAreListedBeforeTheMapHasDrawnThem()
	{
		// deep scan, 2026-11-15: a search before the first drawing with icons missed them (owner: "add these")
		Progress kinds = new Progress(true, new int[Skill.values().length], new EnumMap<>(Quest.class),
			Collections.emptyMap(), Collections.singletonMap(1052, "Mining shop"), Collections.emptyMap());
		MapIcons icons = new MapIcons();
		assertTrue(icons.allSpots(kinds).isEmpty());
		icons.setKindAreas(Collections.singletonMap(1052, 9002));
		assertTrue("not before the kinds' names are read", icons.allSpots(Progress.NONE).isEmpty());
		List<MapSpot> spots = icons.allSpots(kinds);
		assertEquals(1, spots.size());
		assertEquals(1936, spots.get(0).getX());
		assertEquals(9002, spots.get(0).getAreaId());
	}
}

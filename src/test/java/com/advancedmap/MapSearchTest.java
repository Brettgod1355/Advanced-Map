/*
 * SPDX-License-Identifier: BSD-2-Clause
 * Copyright (c) 2026, Brettgod1355 <github.com/Brettgod1355>
 * See LICENSE for redistribution conditions and disclaimer.
 */
package com.advancedmap;

import java.awt.Color;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.ui.FontManager;
import org.junit.BeforeClass;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class MapSearchTest
{
	private static final MapSearch SEARCH = new MapSearch();
	private static List<MapSearch.Entry> index;

	@BeforeClass
	public static void load()
	{
		Shops.load();
		Spawns.load();
		Transports.load();
		SEARCH.load();
		index = SEARCH.index(Collections.singletonList(new MapLabels.Label(Collections.singletonList("Lumbridge"),
			3239, 3234, 2, Color.WHITE)));
	}

	private static List<String> names(String query)
	{
		return MapSearch.search(index, query, null).stream().map(MapSearch.Entry::getName).collect(Collectors.toList());
	}

	@Test
	public void agilityCoursesAreFoundByNameWithTheirLevel()
	{
		// owner, 2026-11-08: each course by its own name, not only the game's "Agility training" icons
		assertEquals("Prifddinas Agility Course", names("prifddinas agility").get(0));
		assertEquals("Seers' Village Rooftop Course", names("seers rooftop").get(0));
		assertEquals("Ardougne Rooftop Course", names("ardougne rooftop").get(0));
		MapSearch.Entry prif = MapSearch.search(index, "prifddinas agility course", null).get(0);
		assertEquals(MapSearch.Kind.AGILITY, prif.getKind());
		assertEquals("Lvl 75 Agility", prif.getNote());
		assertEquals("Lvl 1/45 Agility", MapSearch.search(index, "shayzien agility course", null).get(0).getNote());
		// "rooftop" finds all nine rooftop courses first
		List<String> rooftops = names("rooftop");
		assertTrue(rooftops.subList(0, 9).stream().allMatch(name -> name.endsWith("Rooftop Course")));
		// the Werewolf course is listed once: it is an entrance already
		assertEquals(1, index.stream().filter(e -> e.getName().equals("Werewolf Agility Course")).count());
	}

	@Test
	public void shortcutsFindTheDragonScimitar()
	{
		assertEquals("Dragon scimitar", names("dragon sim").get(0));
		assertEquals("Dragon scimitar", names("d scim").get(0));
		assertTrue(names("dscim").contains("Dragon scimitar"));
	}

	@Test
	public void aNameOfNoLatinLettersNeverMatchesAndBreaksNothing()
	{
		// a marker named in Cyrillic ("Home" in Russian here) or only symbols normalizes to nothing; scoring it threw
		// for every query
		String home = "\u0414\u043e\u043c\u043e\u0439";
		assertEquals("", MapSearch.normalize(home));
		assertEquals(0, MapSearch.score("bank", MapSearch.normalize(home)));
		assertEquals(0, MapSearch.score("bank", MapSearch.normalize("\u2605")));
		assertEquals(0, MapSearch.score("ab", ""));
	}

	@Test
	public void oneLetterWrongStillFindsAPlace()
	{
		// "zenaris" for Zanaris: one letter changed
		assertTrue(MapSearch.score("zenaris", "zanaris") > 0);
		assertTrue(MapSearch.oneEdit("zenaris", "zanaris"));
		// one left out, one added
		assertTrue(MapSearch.oneEdit("zanris", "zanaris"));
		assertTrue(MapSearch.oneEdit("zanariss", "zanaris"));
		// two wrong is too far, and short words are not guessed at
		assertFalse(MapSearch.oneEdit("zenarus", "zanaris"));
		assertEquals(0, MapSearch.score("bonk", "bank"));
		// the exact name still beats a near one
		assertTrue(MapSearch.score("zanaris", "zanaris") > MapSearch.score("zenaris", "zanaris"));
	}

	@Test
	public void theDragonScimitarIsSoldAtDagasSmithy()
	{
		MapSearch.Entry scimitar = MapSearch.search(index, "dragon scimitar", null).get(0);
		assertEquals(MapSearch.Kind.ITEM, scimitar.getKind());
		assertTrue(scimitar.getShops().stream().anyMatch(shop -> shop.getName().startsWith("Daga's")));
	}

	@Test
	public void placesShopsAndMonstersAreFound()
	{
		assertEquals(MapSearch.Kind.PLACE, MapSearch.search(index, "lumbridge", null).get(0).getKind());
		assertTrue(MapSearch.search(index, "lumbridge general", null).stream()
			.anyMatch(e -> e.getKind() == MapSearch.Kind.SHOP && e.getName().equals("Lumbridge General Store")));
		// places come first ("Goblin Cave"), then the monsters, the best named first
		MapSearch.Entry goblin = MapSearch.search(index, "goblin", null).stream()
			.filter(e -> e.getKind() == MapSearch.Kind.MONSTER).findFirst().orElse(null);
		assertEquals("Goblin", goblin.getName());
		assertEquals(MapSearch.Kind.MONSTER, goblin.getKind());
		assertTrue(goblin.getPoints().size() > 50);
		assertTrue(names("edgeville dungeon").contains("Edgeville Dungeon"));
	}

	@Test
	public void scoresRankWholeThenStartThenWords()
	{
		int whole = MapSearch.score("rune", "rune");
		int start = MapSearch.score("rune", "rune platebody");
		int word = MapSearch.score("rune", "chaos rune");
		int initials = MapSearch.score("kbd", "king black dragon");
		int letters = MapSearch.score("rne", "rune");
		assertTrue(whole > start);
		assertTrue(start > word);
		assertTrue(word > initials);
		assertTrue(initials > letters);
		assertTrue(letters > 0);
		assertEquals(0, MapSearch.score("xyz", "rune"));
		// letters in order, but strewn over a long name, are no match
		assertEquals(0, MapSearch.score("zanaris", "lizard man realm of memories"));
		// a word's start but its last letter: singular for plural
		assertTrue(MapSearch.score("anchovy", "anchovies") > 0);
		assertEquals(0, MapSearch.score("kbd", "blackbird red"));
	}

	@Test
	public void namesAreComparedWithoutCaseOrMarks()
	{
		assertEquals("dagas scimitar smithy", MapSearch.normalize("Daga's Scimitar  Smithy"));
		assertEquals("", MapSearch.normalize("  ' "));
		assertTrue(MapSearch.search(index, "  ", null).isEmpty());
	}

	@Test
	public void typingPicksAndEnterChoosesTheLitResult()
	{
		MapSearch search = new MapSearch();
		search.setFocused(true);
		for (char c : "rune".toCharArray())
		{
			search.type(c, index, null);
		}
		// several groups match "rune": all of them listed, at most MAX_RESULTS a group
		assertTrue(search.results().size() > MapSearch.Group.values().length);
		assertTrue(search.results().size() <= MapSearch.MAX_RESULTS * MapSearch.Group.values().length);
		search.move(1);
		assertEquals(search.results().get(1), search.chosen());
		search.move(-5);
		assertEquals(search.results().get(0), search.chosen());
		search.setFocused(false);
		assertNull(search.chosen());
		search.clear();
		assertTrue(search.query().isEmpty());
	}

	@Test
	public void theBoxSitsBetweenTheButtonsAndItsResultsUnderIt()
	{
		Map<MapPainter.Button, Rectangle> buttons = MapPainter.buttons(1200, 800, false);
		MapSearch.Layout layout = MapSearch.layout(buttons, 1200, 3);
		for (Rectangle button : buttons.values())
		{
			assertFalse(button.intersects(layout.getBox()));
		}
		assertEquals(3 * MapSearch.ROW + 4, layout.getResults().height);
		MapSearch search = new MapSearch();
		Rectangle box = layout.getBox();
		assertEquals(MapSearch.Part.BOX, search.hitAt(box.x + 4, box.y + 4, layout).getPart());
		assertEquals(MapSearch.Part.OUTSIDE, search.hitAt(600, 600, layout).getPart());
		// a window too narrow for it between the buttons: under the left ones
		Map<MapPainter.Button, Rectangle> narrow = MapPainter.buttons(400, 300, true);
		Rectangle small = MapSearch.layout(narrow, 400, 0).getBox();
		for (Rectangle button : narrow.values())
		{
			assertFalse(button.intersects(small));
		}
		assertTrue(small.x + small.width <= 400);
	}

	@Test
	public void theWikisMinigamesNameTheMinigameIconsNearThem()
	{
		// the wiki's minigame pages' map spots (2026-11-07): a minigame icon within reach takes the name
		assertEquals("Barrows", MapSearch.minigameNear(3565, 3289));
		// in Prifddinas, which the map (icons and all) draws on the surface
		WorldPoint zalcano = Prifddinas.toSurface(new WorldPoint(3281, 6060, 0));
		assertEquals("Zalcano", MapSearch.minigameNear(zalcano.getX(), zalcano.getY()));
		assertEquals("Moons of Peril", MapSearch.minigameNear(1439, 9670));
		assertEquals("Giants' Foundry", MapSearch.minigameNear(3361, 3152));
		assertEquals("TzHaar Fight Pit", MapSearch.minigameNear(2400, 5150));
		assertEquals("Shayzien Combat Ring", MapSearch.minigameNear(1544, 3624));
		assertNull("nothing far from every minigame", MapSearch.minigameNear(3222, 3218));
	}

	@Test
	public void theTearsOfGuthixOpensOnTheCavesFloor() throws IOException
	{
		// RuneLite's list says floor 0; the cave is on floor 2, U3 (owner, 2026-11-07: search should show U3)
		try (java.io.InputStream in = MapSearch.class.getResourceAsStream("places.tsv"))
		{
			for (MapSearch.Entry place : MapSearch.parsePlaces(in, new java.util.ArrayList<>()))
			{
				if (place.getName().equals("Tears of Guthix"))
				{
					assertEquals(Collections.singletonList(new WorldPoint(3257, 9517, 2)), place.getPoints());
					return;
				}
			}
		}
		throw new AssertionError("no Tears of Guthix in places.tsv");
	}

	@Test
	public void entrancesWithTheSameNameAreOneEntry() throws IOException
	{
		String tsv = "D\tSmoke Dungeon\t3309\t2962\t0\nD\tSmoke Dungeon\t3206\t9379\t0\nG\tCastle Wars\t2440\t3090\t0\n";
		List<MapSearch.Entry> places = MapSearch.parsePlaces(new ByteArrayInputStream(tsv.getBytes(
			StandardCharsets.UTF_8)), new java.util.ArrayList<>());
		assertEquals(2, places.size());
		assertEquals(2, places.get(0).getPoints().size());
		assertEquals(MapSearch.Kind.MINIGAME, places.get(1).getKind());
	}

	@Test
	public void spawnsGroupIntoNamedAreasNearestFirst()
	{
		List<WorldPoint> spawns = Arrays.asList(new WorldPoint(3240, 3230, 0), new WorldPoint(3245, 3236, 0),
			new WorldPoint(3255, 3240, 0), new WorldPoint(2990, 3350, 0));
		List<MapLabels.Label> labels = Arrays.asList(
			new MapLabels.Label(Collections.singletonList("Lumbridge"), 3239, 3234, 2, Color.WHITE),
			new MapLabels.Label(Collections.singletonList("Falador"), 2989, 3355, 2, Color.WHITE));
		List<SearchSpots.Area> areas = SearchSpots.areas(spawns, new WorldPoint(3000, 3360, 0), labels);
		assertEquals(2, areas.size());
		assertEquals("Falador", areas.get(0).getName());
		assertEquals(1, areas.get(0).getCount());
		assertEquals("Lumbridge", areas.get(1).getName());
		assertEquals(3, areas.get(1).getCount());
		assertEquals("2 spawns", SearchSpots.rows(Collections.singletonList(new SearchSpots.Area("X",
			new WorldPoint(1, 1, 1), 2, 0))).get(0).getNote());
		// far from any name: the tile
		assertEquals("100, 100", SearchSpots.name(new WorldPoint(100, 100, 0), labels));
	}

	@Test
	public void theOtherMapsPlacesAreListedByTheGroundOverThem()
	{
		// from Falador, a monster found only in dungeons: Taverley Dungeon, under the player, before the Myths' Guild's
		WorldPoint falador = new WorldPoint(2965, 3380, 0);
		WorldPoint taverley = new WorldPoint(2903, 9786, 0);
		List<SearchSpots.Area> areas = SearchSpots.areas(Arrays.asList(new WorldPoint(1928, 8973, 0), taverley), falador,
			Collections.emptyList());
		assertEquals(taverley, areas.get(0).getPoint());
		// from Taverley Dungeon, banks: Keldagrim's on this map first, then the surface's by the ground over the player
		// (Falador west, Ferox Enclave, Varrock west)
		WorldPoint dungeon = new WorldPoint(2884, 9798, 0);
		List<SideList.Row> rows = AdvancedMapPlugin.nearestRows(Arrays.asList(new WorldPoint(3185, 3436, 0),
			new WorldPoint(3130, 3631, 0), new WorldPoint(2946, 3368, 0), new WorldPoint(2837, 10209, 0)), dungeon,
			"Bank", Collections.emptyList(), Progress.NONE, Collections.emptyList());
		assertEquals("2837, 10209", rows.get(0).getText());
		assertEquals("411 tiles", rows.get(0).getNote());
		assertEquals("2946, 3368", rows.get(1).getText());
		assertEquals("far", rows.get(1).getNote());
		assertEquals("3130, 3631", rows.get(2).getText());
		assertEquals("3185, 3436", rows.get(3).getText());
		// the other map still counts as far, and another floor as a thousand tiles
		assertEquals(100_062, SearchSpots.distance(new WorldPoint(2946, 3368, 0), dungeon));
		assertEquals(1_010, SearchSpots.distance(new WorldPoint(10, 10, 1), new WorldPoint(20, 10, 0)));
	}

	@Test
	public void fairyRingsAreFoundByTheirCodes()
	{
		MapSearch.Entry cks = MapSearch.search(index, "cks", null).get(0);
		assertEquals(MapSearch.Kind.FAIRY_RING, cks.getKind());
		assertEquals("Fairy ring CKS", cks.getName());
		// every ring listed (the list scrolls)
		assertTrue(MapSearch.search(index, "fairy ring", null).size() > 40);
	}

	@Test
	public void fishingAndHunterSpotsAreFoundByWhatTheyCatch()
	{
		assertTrue(names("lobster").contains("Lobster fishing spots"));
		MapSearch.Entry chins = MapSearch.search(index, "carnivorous chinchompa hunting", null).get(0);
		assertEquals(MapSearch.Kind.HUNTER, chins.getKind());
		assertEquals("Lvl 63 Hunter", chins.getNote());
	}

	@Test
	public void asGoodMatchesListTheNearestFirst()
	{
		MapSearch.Entry far = new MapSearch.Entry(MapSearch.Kind.ICON, "Bank", "", Collections.singletonList(
			new WorldPoint(2000, 3000, 0)), Collections.emptyList(), null);
		MapSearch.Entry near = new MapSearch.Entry(MapSearch.Kind.ICON, "Banker", "", Collections.singletonList(
			new WorldPoint(3220, 3220, 0)), Collections.emptyList(), null);
		List<MapSearch.Entry> both = Arrays.asList(far, near);
		WorldPoint lumbridge = new WorldPoint(3222, 3218, 0);
		// "ban": both start with it, so the nearer comes first; "bank" is the whole of one name, which wins
		assertEquals(near, MapSearch.search(both, "ban", lumbridge).get(0));
		assertEquals(far, MapSearch.search(both, "bank", lumbridge).get(0));
		assertEquals(far, MapSearch.search(both, "ban", null).get(0));
	}

	private static MapSearch.Entry entry(MapSearch.Kind kind, String name, int importance)
	{
		return new MapSearch.Entry(kind, name, "", Collections.singletonList(new WorldPoint(2600, 3300, 0)),
			Collections.emptyList(), null, importance);
	}

	@Test
	public void aMarkerNamedLikeATownStillShows()
	{
		// the player's marker "Varrock" is theirs, not a second name for the town
		List<MapSearch.Entry> both = Arrays.asList(entry(MapSearch.Kind.PLACE, "Varrock", 3),
			entry(MapSearch.Kind.MARKER, "Varrock", 1));
		List<MapSearch.Entry> found = MapSearch.search(both, "varrock", null);
		assertEquals(2, found.size());
	}

	@Test
	public void theMapsNamesForMonstersAreNotPlaces()
	{
		List<Spawns.Creature> creatures = Arrays.asList(
			new Spawns.Creature("Blue dragon", true, "111", Collections.emptyList()),
			new Spawns.Creature("Brutal black dragon", true, "318", Collections.emptyList()),
			new Spawns.Creature("Brutal blue dragon", true, "271", Collections.emptyList()),
			new Spawns.Creature("Red dragon", true, "152", Collections.emptyList()),
			new Spawns.Creature("Chaos dwarf", true, "48", Collections.emptyList()),
			new Spawns.Creature("Goblin", true, "2", Collections.emptyList()),
			new Spawns.Creature("Lost soul", true, "5", Collections.emptyList()),
			new Spawns.Creature("Sea snake", true, "51", Collections.emptyList()),
			new Spawns.Creature("Iceberg (scenery)", false, "", Collections.emptyList()));
		MapSearch.CreatureNames names = new MapSearch.CreatureNames(creatures);
		assertTrue(names.named("Blue dragons"));
		assertTrue(names.named("Brutal black, blue & red dragons"));
		assertTrue(names.named("Chaos dwarves"));
		assertTrue(names.named("Goblin"));
		// places, and an NPC's
		assertFalse(names.named("Goblin Village"));
		assertFalse(names.named("Dragon Forge"));
		assertFalse(names.named("Sea of Souls"));
		assertFalse(names.named("Iceberg"));
		assertFalse(names.named("Varrock"));
	}

	@Test
	public void noMonsterOrShopTheGameRemovedIsBundled() throws IOException
	{
		// the wiki's discontinued content (the Realm of Memories, past holiday events) is left out of the data
		Spawns.load();
		assertTrue(Spawns.all().stream().noneMatch(c -> c.getName().contains("(Realm of Memories)")));
		assertTrue(Spawns.all().stream().anyMatch(c -> c.getName().equals("Blue dragon")));
	}

	@Test
	public void noMonsterOfAnotherGameModeIsFound()
	{
		// "Guard (Deadman Mode)", level 1337, is on Deadman worlds only: off the map's marks, so not to be found either
		List<String> guards = MapSearch.search(index, "guard", new WorldPoint(3222, 3218, 0)).stream()
			.map(MapSearch.Entry::getName).collect(Collectors.toList());
		assertFalse(guards.toString(), guards.contains("Guard (Deadman Mode)"));
		assertFalse(names("deadman").contains("Guard (Deadman Mode)"));
		// every world's guard still is
		assertEquals("Guard", guards.get(0));
		// nor is it in a dungeon's list of monsters, which reads the same table
		assertTrue(Spawns.all().stream().noneMatch(c -> c.getName().endsWith("(Deadman Mode)")));
	}

	@Test
	public void lettersOnlyInOrderAreLeftOutBesideARealMatch()
	{
		// "steel" is in order somewhere in "caSTle cELlar": that listed the cellar, a place, over every Steel name
		assertEquals("Steel dragon", names("steel").get(0));
		assertFalse(names("steel").contains("Lumbridge Castle cellar"));
		assertEquals("Green dragon", names("green").get(0));
		assertFalse(names("bolt").contains("Hobgoblin (The Slug Menace)"));
		assertFalse(names("rune").contains("Scabaras Dungeon"));
		// kept: letters in order when nothing matches better, initials, and a plural's singular beside a real match
		assertTrue(names("dscim").contains("Dragon scimitar"));
		assertEquals("Tombs of Amascut", names("toa").get(0));
		assertTrue(names("kq").contains("Kalphite Queen"));
		assertTrue(names("dragons").contains("Green dragon"));
		assertTrue(names("ogres").contains("Ogre"));
		assertTrue(names("anchovy").contains("Raw anchovies"));
	}

	@Test
	public void resultsAreGroupedPlacesMonstersItemsThenTheRest()
	{
		List<MapSearch.Entry> found = MapSearch.search(index, "dragon", null);
		int last = -1;
		for (MapSearch.Entry e : found)
		{
			int group = MapSearch.groupOf(e).ordinal();
			assertTrue("in group order: " + found, group >= last);
			last = group;
		}
		// NPCs (characters that cannot be attacked) are not listed with the monsters
		assertEquals(MapSearch.Group.OTHER, MapSearch.groupOf(MapSearch.Kind.NPC));
		assertEquals(MapSearch.Group.MONSTERS, MapSearch.groupOf(MapSearch.Kind.MONSTER));
		// a heading where each group starts, and rows below their heading
		int[] tops = MapSearch.rowTops(found);
		assertEquals(MapSearch.HEADING_ROW, tops[0]);
		assertEquals(MapSearch.headings(found) * MapSearch.HEADING_ROW + (found.size() - 1) * MapSearch.ROW,
			tops[found.size() - 1]);
	}

	@Test
	public void theResultsFitTheMapAndScroll()
	{
		MapSearch search = new MapSearch();
		search.setFocused(true);
		for (char c : "dragon".toCharArray())
		{
			search.type(c, index, null);
		}
		// a small map: the list stops above its bar and scrolls
		java.util.Map<MapPainter.Button, Rectangle> small = MapPainter.buttons(600, 400, false);
		MapSearch.Layout layout = search.layout(small, 600);
		Rectangle list = layout.getResults();
		Rectangle locate = small.get(MapPainter.Button.LOCATE);
		assertTrue(list.y + list.height <= locate.y + locate.height);
		assertTrue(list.height < search.results().size() * MapSearch.ROW);
		// the arrow keys keep the lit result in view
		search.move(search.results().size());
		int last = search.results().size() - 1;
		MapSearch.Hit hit = search.hitAt(list.x + 10, list.y + list.height - 6, layout);
		assertEquals(last, hit.getIndex());
		// a big map shows them all
		Rectangle tall = search.layout(MapPainter.buttons(1200, 3000, false), 1200).getResults();
		assertEquals(search.results().size() * MapSearch.ROW + MapSearch.headings(search.results()) * MapSearch.HEADING_ROW
			+ 4, tall.height);
	}

	@Test
	public void theBoxStaysOnTheTopRowOfASmallMap()
	{
		// the smallest box over the game (520 wide) and a small pop-out: shorter buttons, the box between them
		for (int width : new int[]{520, 600})
		{
			for (boolean window : new boolean[]{false, true})
			{
				java.util.Map<MapPainter.Button, Rectangle> buttons = MapPainter.buttons(width, 400, window);
				Rectangle box = MapSearch.layout(buttons, width, 0).getBox();
				Rectangle filters = buttons.get(MapPainter.Button.FILTERS);
				assertEquals(width + " " + window, filters.y, box.y);
				for (Rectangle button : buttons.values())
				{
					assertFalse(width + " " + window, button.intersects(box));
				}
			}
		}
		// a wide map keeps the full buttons
		assertTrue(MapPainter.buttons(1200, 800, false).get(MapPainter.Button.FILTERS).width
			> MapPainter.buttons(520, 400, false).get(MapPainter.Button.FILTERS).width);
	}

	@Test
	public void placesComeFirstTheBiggerFirst()
	{
		List<MapSearch.Entry> entries = Arrays.asList(
			entry(MapSearch.Kind.ITEM, "Ardougne cloak", 0),
			entry(MapSearch.Kind.SHOP, "Ardougne Gem Stall", 0),
			entry(MapSearch.Kind.PLACE, "Ardougne Zoo", 1),
			entry(MapSearch.Kind.PLACE, "East Ardougne", 2),
			entry(MapSearch.Kind.DUNGEON, "Ardougne Sewers", 1),
			entry(MapSearch.Kind.PLACE, "Ardougne Sewers", 1),
			entry(MapSearch.Kind.PLACE, "Nardah", 2),
			entry(MapSearch.Kind.PLACE, "Kingdom of Varlamore", 3),
			entry(MapSearch.Kind.PLACE, "Varrock", 2),
			entry(MapSearch.Kind.ITEM, "Varrock armour", 0),
			entry(MapSearch.Kind.PLACE, "Silvarea", 1));
		List<String> ardougne = MapSearch.search(entries, "ardougne", null).stream().map(MapSearch.Entry::getName)
			.collect(Collectors.toList());
		// the town before the smaller places, places before the cloak and the stall; the sewers once
		assertEquals(Arrays.asList("East Ardougne", "Ardougne Zoo", "Ardougne Sewers", "Ardougne cloak",
			"Ardougne Gem Stall"), ardougne);
		List<String> var = MapSearch.search(entries, "var", null).stream().map(MapSearch.Entry::getName)
			.collect(Collectors.toList());
		// the start of both names: the kingdom, then the town, then the armour; "var" inside a name comes last
		// grouped: the places (bigger first), then the items
		assertEquals(Arrays.asList("Kingdom of Varlamore", "Varrock", "Silvarea", "Varrock armour"), var);
		// a name typed in full still comes first
		assertEquals("Ardougne cloak", MapSearch.search(entries, "ardougne cloak", null).get(0).getName());
	}

	@Test
	public void nicknamesFindTheirPlaces()
	{
		List<MapSearch.Entry> entries = Arrays.asList(
			entry(MapSearch.Kind.ITEM, "Armadyl halo", 0),
			entry(MapSearch.Kind.PLACE, "West Ardougne", 2),
			entry(MapSearch.Kind.PLACE, "East Ardougne", 2),
			entry(MapSearch.Kind.PLACE, "Falador", 2));
		List<String> ardy = MapSearch.search(entries, "ardy", null).stream().map(MapSearch.Entry::getName)
			.collect(Collectors.toList());
		assertTrue(ardy.indexOf("East Ardougne") < 2 && ardy.indexOf("West Ardougne") < 2);
		assertEquals("Falador", MapSearch.search(entries, "Fally", null).get(0).getName());
		// in the bundled lists: "gotr" (owner, 2026-11-07) and the name itself both find the minigame first
		assertEquals("Guardians of the Rift", names("gotr").get(0));
		assertEquals("Guardians of the Rift", names("guardians of the rift").get(0));
		assertEquals("Games Zone", names("games zone").get(0));
		// raid 4, released 2026-10-20: its lobby at the bottom of the Chasm of Tears, also by "tfa" (owner, 2026-11-07)
		assertEquals("The Fractured Archive", names("tfa").get(0));
		assertEquals("The Fractured Archive", names("fractured archive").get(0));
		assertEquals("The Fractured Archive", names("fred").get(0));
		// the God Wars bosses by what players call them, and Nex, who the wiki gives no tile (owner, 2026-11-15)
		assertEquals("Kree'arra", names("arma").get(0));
		assertEquals("Kree'arra", names("armadyl").get(0));
		assertEquals("General Graardor", names("bandos").get(0));
		assertEquals("Commander Zilyana", names("zil").get(0));
		assertEquals("Commander Zilyana", names("sara").get(0));
		assertEquals("K'ril Tsutsaroth", names("zammy").get(0));
		assertEquals("K'ril Tsutsaroth", names("zamorak").get(0));
		assertEquals("K'ril Tsutsaroth", names("kril").get(0));
		assertEquals("Nex", names("nex").get(0));
		// the bosses placed by hand in 1.4 (owner, 2026-11-29), by name and by what players call them
		assertEquals("Zulrah", names("zulrah").get(0));
		assertEquals("Yama", names("yama").get(0));
		assertEquals("TzTok-Jad", names("jad").get(0));
		assertEquals("TzKal-Zuk", names("zuk").get(0));
		assertTrue(names("royal titans").subList(0, 2).containsAll(Arrays.asList("Branda the Fire Queen",
			"Eldric the Ice King")));
		assertTrue(names("hunllef").subList(0, 2).containsAll(Arrays.asList("Crystalline Hunllef",
			"Corrupted Hunllef")));
		assertTrue(names("barrows brothers").subList(0, 6).contains("Dharok the Wretched"));
		assertTrue(names("nightmare").contains("The Nightmare") && names("phosani").contains("Phosani's Nightmare"));
		// "raid" finds all four raids first
		List<String> raids = names("raid");
		for (String raid : Arrays.asList("Chambers of Xeric", "Theatre of Blood", "Tombs of Amascut",
			"The Fractured Archive"))
		{
			assertTrue(raid, raids.indexOf(raid) >= 0 && raids.indexOf(raid) < 4);
		}
	}

	@Test
	public void anIndexBuiltBeforeTheTablesWereReadIsBuiltAgainAfter()
	{
		// the tables are read in the background as the plugin starts: a search typed before they are read sees an
		// index without places, which must not be kept once they are
		MapSearch fresh = new MapSearch();
		List<MapLabels.Label> labels = Collections.singletonList(new MapLabels.Label(
			Collections.singletonList("Lumbridge"), 3239, 3234, 2, Color.WHITE));
		List<MapSearch.Entry> before = fresh.index(labels);
		assertTrue(before.stream().noneMatch(e -> e.getName().equals("Edgeville Dungeon")));
		fresh.load();
		List<MapSearch.Entry> after = fresh.index(labels);
		assertTrue(after.stream().anyMatch(e -> e.getName().equals("Edgeville Dungeon")));
	}

	@Test
	public void anItemIsFoundInShopsAndOnTheGround()
	{
		// a knife: sold in shops, and lying on tables (42 spots); both under Items, each its own result
		List<MapSearch.Entry> knife = MapSearch.search(index, "knife", new WorldPoint(3222, 3218, 0)).stream()
			.filter(entry -> entry.getName().equals("Knife")).collect(Collectors.toList());
		assertEquals(2, knife.size());
		MapSearch.Entry ground = knife.stream().filter(entry -> entry.getKind() == MapSearch.Kind.GROUND_ITEM)
			.findFirst().orElse(null);
		assertEquals("On the ground", ground.getNote());
		assertEquals(42, ground.getPoints().size());
		assertEquals(MapSearch.Group.ITEMS, MapSearch.groupOf(ground));
		assertTrue(ground.getCreature().isItem());
		assertTrue(knife.stream().anyMatch(entry -> entry.getKind() == MapSearch.Kind.ITEM));
		// an item on the ground is no creature: it names no place away ("Bucket" is not a monster's name)
		assertTrue(!new MapSearch.CreatureNames(Spawns.all()).named("Buckets"));
	}

	@Test
	public void theSearchInListLeavesKindsOfResultOut()
	{
		MapSearch search = new MapSearch();
		search.setFocused(true);
		for (char c : "knife".toCharArray())
		{
			search.type(c, index, null);
		}
		assertTrue(search.results().stream().anyMatch(entry -> entry.getKind() == MapSearch.Kind.GROUND_ITEM));

		// the lines beside the glass open the list, in place of the results
		Map<MapPainter.Button, Rectangle> buttons = MapPainter.buttons(1200, 800, false);
		MapSearch.Layout closed = search.layout(buttons, 1200);
		Rectangle lines = closed.getScopes();
		assertTrue(closed.getBox().contains(lines));
		assertEquals(MapSearch.Part.SCOPES, search.hitAt(lines.x + 4, lines.y + 4, closed).getPart());
		search.setScopesOpen(true);
		assertTrue("no results while the list is open", search.results().isEmpty());
		MapSearch.Layout open = search.layout(buttons, 1200);
		Rectangle list = open.getResults();
		assertEquals((MapSearch.Scope.values().length + 1) * MapSearch.ROW + 4, list.height);
		MapSearch.Hit first = search.hitAt(list.x + 10, list.y + 2 + 5, open);
		assertEquals(MapSearch.Part.SCOPE, first.getPart());
		assertEquals("Search everything", 0, first.getIndex());
		int ground = MapSearch.Scope.GROUND_ITEMS.ordinal() + 1;
		assertEquals(ground, search.hitAt(list.x + 10, list.y + 2 + ground * MapSearch.ROW + 5, open).getIndex());

		// items on the ground left out: the plugin searches what the search still looks in
		search.setSkipped(java.util.EnumSet.of(MapSearch.Scope.GROUND_ITEMS));
		List<MapSearch.Entry> looked = index.stream().filter(search::looksIn).collect(Collectors.toList());
		search.searchAgain(looked, null);
		search.setScopesOpen(false);
		assertFalse(search.results().isEmpty());
		assertTrue(search.results().stream().noneMatch(entry -> entry.getKind() == MapSearch.Kind.GROUND_ITEM));

		// typing closes the list and shows what it finds; leaving the bar closes it too
		search.setScopesOpen(true);
		search.type('s', looked, null);
		assertFalse(search.isScopesOpen());
		search.setScopesOpen(true);
		search.setFocused(false);
		assertFalse(search.isScopesOpen());
	}

	@Test
	public void everyKindOfResultCanBeLeftOutAndTheChoiceIsSaved()
	{
		for (MapSearch.Kind kind : MapSearch.Kind.values())
		{
			assertTrue(kind.name(), kind.scope != null);
		}
		java.util.Set<MapSearch.Scope> off = java.util.EnumSet.of(MapSearch.Scope.MONSTERS, MapSearch.Scope.NPCS);
		assertEquals("MONSTERS;NPCS", MapSearch.Scope.save(off));
		assertEquals(off, MapSearch.Scope.parse("MONSTERS;NPCS"));
		assertEquals("a name no longer known is left out", java.util.EnumSet.of(MapSearch.Scope.NPCS),
			MapSearch.Scope.parse("GONE;NPCS"));
		assertTrue(MapSearch.Scope.parse("").isEmpty());
	}

	@Test
	public void theSearchInListFitsTheSmallestBox()
	{
		// the smallest box over the game: the list is shorter than its rows at full height, so they are shorter
		MapSearch search = new MapSearch();
		search.setFocused(true);
		search.setScopesOpen(true);
		Map<MapPainter.Button, Rectangle> buttons = MapPainter.buttons(GameBox.MIN_WIDTH, GameBox.MIN_HEIGHT, false);
		MapSearch.Layout layout = search.layout(buttons, GameBox.MIN_WIDTH);
		Rectangle list = layout.getResults();
		int rows = MapSearch.Scope.values().length + 1;
		assertTrue("shorter than the list at full height: " + list.height, list.height < rows * MapSearch.ROW + 4);
		int row = MapSearch.scopeRow(list);
		assertTrue(row < MapSearch.ROW);
		assertTrue("every row inside the list", list.y + 2 + rows * row <= list.y + list.height);
		// the last row ("Your markers") can be clicked
		MapSearch.Hit last = search.hitAt(list.x + 10, list.y + 2 + (rows - 1) * row + row / 2, layout);
		assertEquals(MapSearch.Part.SCOPE, last.getPart());
		assertEquals(rows - 1, last.getIndex());
		// and there is room for a few letters beside the glass and the lines
		Rectangle box = layout.getBox();
		assertTrue(layout.getClear().x - (layout.getScopes().x + layout.getScopes().width) >= 30);
		assertTrue(box.contains(layout.getScopes()));
	}

	@Test
	public void aTallerMapShowsTheResultsFromTheirTop()
	{
		// the results scrolled to their end, then the map made taller: the rows stayed shifted up by the old scroll,
		// the first ones above the list and its lower part empty, until the wheel was turned
		for (boolean window : new boolean[]{true, false})
		{
			MapSearch search = new MapSearch();
			search.setFocused(true);
			for (char c : "gob".toCharArray())
			{
				search.type(c, index, null);
			}
			int[] tops = MapSearch.rowTops(search.results());
			int last = tops.length - 1;
			MapSearch.Layout small = search.layout(MapPainter.buttons(700, 350, window), 700);
			Rectangle list = small.getResults();
			assertTrue("it scrolls: " + list.height, list.height < tops[last] + MapSearch.ROW);
			search.scroll(1000);
			assertEquals(last, search.hitAt(list.x + 10, list.y + list.height - 6, small).getIndex());
			// taller, and still scrolling: the last row stays at the bottom, with no gap under it
			MapSearch.Layout mid = search.layout(MapPainter.buttons(700, 500, window), 700);
			list = mid.getResults();
			assertTrue("it still scrolls: " + list.height, list.height < tops[last] + MapSearch.ROW);
			assertEquals(last, search.hitAt(list.x + 10, list.y + list.height - 6, mid).getIndex());
			assertDrawnToItsEnd(search, mid);
			// tall enough for every row: the first is at the top again
			MapSearch.Layout tall = search.layout(MapPainter.buttons(700, 1000, window), 700);
			list = tall.getResults();
			assertTrue("all fit: " + list.height, list.height > tops[last] + MapSearch.ROW);
			assertEquals(0, search.hitAt(list.x + 10, list.y + 2 + tops[0] + 5, tall).getIndex());
			assertEquals(last, search.hitAt(list.x + 10, list.y + list.height - 6, tall).getIndex());
			assertDrawnToItsEnd(search, tall);
		}
	}

	/** The last row is drawn where a click finds it, at the list's bottom, and nothing is painted under the list. */
	private static void assertDrawnToItsEnd(MapSearch search, MapSearch.Layout layout)
	{
		Rectangle list = layout.getResults();
		// left of a row's text, so only the light under the mouse changes it
		Point mouse = new Point(list.x + 3, list.y + list.height - 6);
		BufferedImage plain = drawn(search, layout, null);
		BufferedImage lit = drawn(search, layout, mouse);
		assertNotEquals("a row is drawn under the mouse at the list's bottom", plain.getRGB(mouse.x, mouse.y),
			lit.getRGB(mouse.x, mouse.y));
		for (int y = list.y + list.height; y < plain.getHeight(); y++)
		{
			assertEquals("nothing drawn under the list at y=" + y, 0, plain.getRGB(list.x + list.width - 4, y) >>> 24);
		}
	}

	private static BufferedImage drawn(MapSearch search, MapSearch.Layout layout, Point mouse)
	{
		BufferedImage image = new BufferedImage(700, 1000, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = image.createGraphics();
		search.draw(g, layout, mouse);
		g.dispose();
		return image;
	}

	@Test
	public void aResultsNameIsWholeBeforeItsNote()
	{
		// fixed mode's default box has a 162 px list. The note was drawn whole and the name got what was left: the
		// Graceful outfit read "G...", and a note wider than the widest list left only "..." of Zombie (Tarn's Lair)
		assertEquals(162, MapSearch.layout(MapPainter.buttons(508, 311, false), 508, 5).getResults().width);
		Graphics2D g = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB).createGraphics();
		FontMetrics metrics = g.getFontMetrics(FontManager.getRunescapeSmallFont());
		g.dispose();
		for (int room : new int[]{162 - 16, MapSearch.WIDTH - 16})
		{
			for (MapSearch.Entry entry : index)
			{
				String label = entry.getName() + " in " + room;
				int name = metrics.stringWidth(entry.getName());
				String note = MapSearch.note(entry, metrics, room);
				// a name that fits the row is whole, with a gap before the note
				assertTrue(label, name > room || note.isEmpty() || name + 8 + metrics.stringWidth(note) <= room);
				// a name wider than the row has the row to itself
				assertTrue(label, name <= room || note.isEmpty());
				if (name + 8 + metrics.stringWidth(entry.getNote()) <= room)
				{
					assertEquals("a note that fits is whole, however short the room: " + label, entry.getNote(), note);
				}
				if (room > 200)
				{
					assertTrue("no bundled name is cut in the widest list: " + label, name <= room);
					assertEquals("and none loses its note: " + label, entry.getNote().isEmpty(), note.isEmpty());
				}
			}
		}
		MapSearch.Entry zombie = MapSearch.search(index, "zombie tarn's lair", null).get(0);
		assertEquals("Zombie (Tarn's Lair)", zombie.getName());
		String cut = MapSearch.note(zombie, metrics, MapSearch.WIDTH - 16);
		assertTrue(cut, cut.startsWith("Lvl 40, 42") && cut.endsWith("..."));
	}

	@Test
	public void theListDrawsTheNameWholeBesideItsNote()
	{
		// the row itself, drawn: in fixed mode's list the Graceful outfit's name ends where the whole name ends, and
		// its note starts a gap after it
		MapSearch search = new MapSearch();
		search.setFocused(true);
		for (char c : "graceful outfit".toCharArray())
		{
			search.type(c, index, null);
		}
		List<String> names = search.results().stream().map(MapSearch.Entry::getName).collect(Collectors.toList());
		int row = names.indexOf("Graceful outfit");
		assertTrue(names.toString(), row >= 0);
		MapSearch.Layout layout = search.layout(MapPainter.buttons(508, 311, false), 508);
		Rectangle list = layout.getResults();
		assertEquals(162, list.width);
		BufferedImage image = new BufferedImage(508, 311, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = image.createGraphics();
		search.draw(g, layout, null);
		int end = list.x + 8 + g.getFontMetrics(FontManager.getRunescapeSmallFont()).stringWidth("Graceful outfit");
		g.dispose();
		int top = list.y + 2 + MapSearch.rowTops(search.results())[row];
		assertTrue("the row is in view", top + MapSearch.ROW <= list.y + list.height);
		// the name's color and the note's, as far as each reaches in the row; short of the scrollbar's thumb
		int nameEnd = -1;
		int noteStart = Integer.MAX_VALUE;
		for (int y = top; y < top + MapSearch.ROW; y++)
		{
			for (int x = list.x; x < list.x + list.width - 8; x++)
			{
				int rgb = image.getRGB(x, y) & 0xFFFFFF;
				if (rgb == 0xE8E2D0)
				{
					nameEnd = Math.max(nameEnd, x);
				}
				else if (rgb == 0x8C8676)
				{
					noteStart = Math.min(noteStart, x);
				}
			}
		}
		assertTrue("the name is drawn whole: " + nameEnd + " of " + end, nameEnd >= end - 3 && nameEnd < end);
		assertTrue("a note is drawn", noteStart < Integer.MAX_VALUE);
		assertTrue("and starts after the name: " + noteStart + " after " + end, noteStart >= end + 8);
	}

	@Test
	public void coordinatesFindTheirTileAndItsRing()
	{
		// owner, 2026-11-14: paste coordinates from the bar or a reply and go there
		List<MapSearch.Entry> found = MapSearch.search(Collections.emptyList(), "1872, 7103", null);
		assertEquals(1, found.size());
		assertEquals(MapSearch.Kind.TILE, found.get(0).getKind());
		assertEquals("1872, 7103", found.get(0).getName());
		assertEquals(Collections.singletonList(new WorldPoint(1872, 7103, 0)), found.get(0).getPoints());
		// with a floor, and as typed with spaces only
		assertEquals(new WorldPoint(3205, 3209, 1), MapSearch.search(Collections.emptyList(), "3205 3209 1", null).get(0)
			.getPoints().get(0));
		assertEquals("3205, 3209, floor 1", MapSearch.search(Collections.emptyList(), "3205,3209,1", null).get(0).getName());
		// a tile inside Prifddinas as the game numbers it goes where the map draws the city (deep scan, 2026-11-15)
		WorldPoint city = new WorldPoint(3263, 6065, 0);
		assertFalse(city.equals(Prifddinas.toSurface(city)));
		assertEquals(Prifddinas.toSurface(city), MapSearch.search(Collections.emptyList(), "3263 6065", null).get(0)
			.getPoints().get(0));
		// not coordinates: too short, out of the world, a fourth number, words
		for (String no : new String[]{"300 20", "99999 3218", "3222 3218 4", "3222 3218 0 1", "rune 2000"})
		{
			assertNull(no, MapSearch.tile(MapSearch.normalize(no)));
		}
		// the ring: a closed circle round the tile, and a dot on it with its name
		MapLayer ring = MapSearch.ring("t", new WorldPoint(3222, 3218, 0), "3222, 3218");
		List<WorldPoint> circle = ring.getLines().get(0).getPoints();
		assertEquals(circle.get(0), circle.get(circle.size() - 1));
		assertTrue(circle.stream().allMatch(p -> Math.max(Math.abs(p.getX() - 3222), Math.abs(p.getY() - 3218)) == 3
			|| Math.abs(p.getX() - 3222) + Math.abs(p.getY() - 3218) >= 3));
		assertEquals("3222, 3218", ring.getMarkers().get(0).getLabel());
		// a monster's or an item's ring has no name: its spawns have dots of their own
		assertNull(MapSearch.ring("t", new WorldPoint(3222, 3218, 0), null).getMarkers().get(0).getLabel());
		assertEquals(MapSearch.Group.PLACES, MapSearch.groupOf(MapSearch.Kind.TILE));
	}
}

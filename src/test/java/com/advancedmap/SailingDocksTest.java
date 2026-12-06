/*
 * SPDX-License-Identifier: BSD-2-Clause
 * Copyright (c) 2026, Brettgod1355 <github.com/Brettgod1355>
 * See LICENSE for redistribution conditions and disclaimer.
 */
package com.advancedmap;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class SailingDocksTest
{
	private static MapLabels.Label label(int x, int y, String... lines)
	{
		return new MapLabels.Label(Arrays.asList(lines), x, y, MapLabels.TOWN, Color.WHITE);
	}

	@Test
	public void everyDockHasItsLevelAndQuest()
	{
		assertEquals(62, SailingDocks.all().size());
		SailingDocks.Dock corsairCove = SailingDocks.all().stream().filter(d -> d.getName().equals("Corsair Cove"))
			.findFirst().orElse(null);
		assertEquals(40, corsairCove.getLevel());
		assertEquals(Quest.THE_CORSAIR_CURSE, corsairCove.getQuest());
		// every quest named is one RuneLite knows
		for (SailingDocks.Dock dock : SailingDocks.all())
		{
			assertEquals(dock.getName(), dock.getQuest() == null, !Arrays.asList("Civitas illa Fortis", "Corsair Cove",
				"Sunset Coast", "The Summer Shore", "The Little Pearl", "Aldarin", "Rellekka", "Etceteria", "Port Tyras",
				"Jatizso", "Neitiznot", "Prifddinas", "Waterbirth Island", "Piscatoris", "Lunar Isle", "Weiss", "Red Rock",
				"The Graveyard", "Vatrachos Island", "Minotaurs' Rest", "Wyrmscraig Cavern")
				.contains(dock.getName()));
		}
	}

	@Test
	public void everyDockingIconOfTheGameTakesItsOwnDock()
	{
		// the game's own labels and docking icons: a misspelled row, a dock with no label of its name (Ardougne), one
		// whose label lies further from it than another dock's (Aldarin) and a dock the list leaves out all show here
		List<MapLabels.Label> labels = new ArrayList<>();
		List<String[]> icons = new ArrayList<>();
		for (String[] row : DataFiles.rows("dock-fixture.tsv"))
		{
			if (row[0].equals("L"))
			{
				labels.add(label(Integer.parseInt(row[1]), Integer.parseInt(row[2]), row[3]));
			}
			else
			{
				icons.add(row);
			}
		}
		assertEquals(62, icons.size());
		SailingDocks.place(labels);
		StringBuilder wrong = new StringBuilder();
		for (String[] icon : icons)
		{
			SailingDocks.Dock dock = SailingDocks.near(Integer.parseInt(icon[1]), Integer.parseInt(icon[2]));
			String reads = dock == null ? "nothing" : dock.getName() + " " + dock.getLevel();
			if (!reads.equals(icon[3] + " " + icon[4]))
			{
				wrong.append(icon[1]).append(",").append(icon[2]).append(" is ").append(icon[3]).append(" ")
					.append(icon[4]).append(" but reads ").append(reads).append("\n");
			}
		}
		SailingDocks.place(Collections.emptyList());
		assertEquals("", wrong.toString());
	}

	@Test
	public void aDockThatNeedsPartOfAQuestSaysSo()
	{
		// The Graveyard's dock opens part way through its quest (owner, 2026-12-05): the wiki does not say how far
		SailingDocks.Dock graveyard = SailingDocks.all().stream().filter(d -> d.getName().equals("The Graveyard"))
			.findFirst().orElse(null);
		assertEquals(65, graveyard.getLevel());
		assertEquals("The Graveyard", graveyard.getQuest().getName());
		assertTrue(graveyard.isPart());
		SailingDocks.Dock redRock = SailingDocks.all().stream().filter(d -> d.getName().equals("Red Rock"))
			.findFirst().orElse(null);
		assertEquals(Quest.THE_RED_REEF, redRock.getQuest());
		assertTrue(redRock.isPart());
		SailingDocks.Dock weiss = SailingDocks.all().stream().filter(d -> d.getName().equals("Weiss"))
			.findFirst().orElse(null);
		assertEquals(Quest.MAKING_FRIENDS_WITH_MY_ARM, weiss.getQuest());
		assertFalse(weiss.isPart());

		Quest quest = graveyard.getQuest();
		assertEquals("Needs part of The Graveyard", line(quest, true, QuestState.NOT_STARTED).getText());
		assertEquals(MapIcons.BAD, line(quest, true, QuestState.NOT_STARTED).getColor());
		assertEquals("under way: enough or not, the map cannot tell", MapIcons.PLAIN,
			line(quest, true, QuestState.IN_PROGRESS).getColor());
		assertEquals(MapIcons.GOOD, line(quest, true, QuestState.FINISHED).getColor());
		// a whole quest as before
		assertEquals("Needs The Graveyard", line(quest, false, QuestState.IN_PROGRESS).getText());
		assertEquals(MapIcons.BAD, line(quest, false, QuestState.IN_PROGRESS).getColor());
		assertEquals(MapIcons.GOOD, line(quest, false, QuestState.FINISHED).getColor());
		// logged out nothing is known
		List<MapIcons.Line> lines = new ArrayList<>();
		MapIcons.questLine(lines, quest, true, Progress.NONE);
		assertEquals(MapIcons.PLAIN, lines.get(0).getColor());
		MapIcons.questLine(lines, null, true, Progress.NONE);
		assertEquals(1, lines.size());
	}

	private static SailingDocks.Dock dock(String name)
	{
		return SailingDocks.all().stream().filter(d -> d.getName().equals(name)).findFirst().orElse(null);
	}

	@Test
	public void everyDockSaysWhatTheWikisMooringPointPageSays()
	{
		// owner, 2026-12-05: "do all the fixes including the ones that would need code"
		assertEquals(Quest.THE_FREMENNIK_ISLES, dock("Jatizso").getQuest());
		assertEquals(Quest.THE_FREMENNIK_ISLES, dock("Neitiznot").getQuest());
		assertEquals(Quest.THE_FREMENNIK_TRIALS, dock("Rellekka").getQuest());
		assertEquals(Quest.CHILDREN_OF_THE_SUN, dock("Vatrachos Island").getQuest());
		assertEquals(Quest.CHILDREN_OF_THE_SUN, dock("Minotaurs' Rest").getQuest());
		assertEquals(Quest.TROUBLED_TORTUGANS, dock("The Summer Shore").getQuest());
		assertTrue(dock("The Summer Shore").isPart());
		assertTrue(dock("The Little Pearl").isPart());
		assertEquals("Fallen From Grace", dock("Wyrmscraig Cavern").getQuest().getName());
		assertTrue(dock("Wyrmscraig Cavern").isPart());
		assertEquals("Raft or skiff only", dock("Wyrmscraig Cavern").getNote());
		for (String name : new String[]{"Land's End", "Hosidius", "Port Piscarilius"})
		{
			assertEquals(name, "Must have visited Kourend", dock(name).getNote());
		}
		for (String name : new String[]{"Civitas illa Fortis", "Sunset Coast", "Aldarin"})
		{
			assertEquals(name, "Must have visited Varlamore", dock(name).getNote());
			assertEquals(name, Quest.CHILDREN_OF_THE_SUN, dock(name).getQuest());
			assertFalse(name, dock(name).isPart());
		}
		assertEquals("No prohibited items", dock("Entrana").getNote());
		assertEquals(8, SailingDocks.all().stream().filter(d -> !d.getNote().isEmpty()).count());
		// a tile stays a tile with the note before it, and a row with neither has neither
		assertEquals(1727, dock("Hosidius").getX());
		assertEquals(1453, dock("Aldarin").getX());
		assertEquals(2672, dock("Ardougne").getX());
		assertEquals("", dock("Ardougne").getNote());
		assertEquals(0, dock("Land's End").getX());
		assertEquals(0, dock("Port Sarim").getX());

		// the box of Hosidius's docking icon: its level, then the note, plainly
		SailingDocks.place(Collections.singletonList(label(1700, 3500, "Elsewhere")));
		Progress kinds = new Progress(false, new int[Skill.values().length], Collections.emptyMap(),
			Collections.emptyMap(), Collections.singletonMap(7, MapIcons.DOCKING_POINT), Collections.emptyMap());
		List<MapIcons.Line> lines = MapIcons.info(MapSpot.icon(1727, 3452, 0, 0, 7), kinds, false,
			FloorNumbers.GROUND_IS_FIRST);
		SailingDocks.place(Collections.emptyList());
		List<String> texts = new ArrayList<>();
		lines.forEach(l -> texts.add(l.getText()));
		int at = texts.indexOf("Hosidius");
		assertTrue(texts.toString(), at >= 0);
		assertEquals("Needs 5 Sailing", texts.get(at + 1));
		assertEquals("Must have visited Kourend", texts.get(at + 2));
		assertEquals(MapIcons.PLAIN, lines.get(at + 2).getColor());
	}

	private static MapIcons.Line line(Quest quest, boolean part, QuestState state)
	{
		EnumMap<Quest, QuestState> states = new EnumMap<>(Quest.class);
		states.put(quest, state);
		List<MapIcons.Line> lines = new ArrayList<>();
		MapIcons.questLine(lines, quest, part, new Progress(true, new int[Skill.values().length], states,
			Collections.emptyMap(), Collections.emptyMap(), Collections.emptyMap()));
		return lines.get(0);
	}

	@Test
	public void aDockingIconTakesTheNearestDocksLabel()
	{
		// Port Sarim's dock lies nearer its own label than Rimmington's, a label on two lines matches whole
		SailingDocks.place(Arrays.asList(label(3025, 3220, "Port Sarim"), label(2957, 3214, "Rimmington"),
			label(2580, 2850, "Deepfin", "Point"), label(3222, 3218, "Lumbridge")));
		assertEquals("Port Sarim", SailingDocks.near(3051, 3193).getName());
		assertEquals("Rimmington", SailingDocks.near(2906, 3225).getName());
		assertEquals(67, SailingDocks.near(2600, 2860).getLevel());
		// no dock's label within reach
		assertNull(SailingDocks.near(1200, 1200));
		SailingDocks.place(Collections.emptyList());
		assertNull(SailingDocks.near(3051, 3193));
		// Witchaven's icon, within reach of Ardougne's own tile: no dock is named while no label is read
		assertNull(SailingDocks.near(2747, 3304));
	}
}

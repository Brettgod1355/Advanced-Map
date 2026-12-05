/*
 * SPDX-License-Identifier: BSD-2-Clause
 * Copyright (c) 2026, Brettgod1355 <github.com/Brettgod1355>
 * See LICENSE for redistribution conditions and disclaimer.
 */
package com.advancedmap;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.BeforeClass;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class SlayerTaskTest
{
	@BeforeClass
	public static void load()
	{
		Spawns.load();
		SlayerTask.load();
	}

	private static List<String> names(String task)
	{
		return SlayerTask.creatures(task).stream().map(Spawns.Creature::getName).collect(Collectors.toList());
	}

	@Test
	public void aBossTaskCoversItsBoss()
	{
		// the game names a boss's task "The Kalphite Queen" or "Cerberus": the monster has no "The" and keeps its "s"
		assertEquals(Arrays.asList("Kalphite Queen"), names("The Kalphite Queen"));
		assertEquals(Arrays.asList("Thermonuclear smoke devil"), names("The Thermonuclear Smoke Devil"));
		assertEquals(Arrays.asList("Cerberus"), names("Cerberus"));
		assertEquals(Arrays.asList("Duke Sucellus"), names("Duke Sucellus"));
		// a monster named with its "The" is still its task's
		assertEquals(Arrays.asList("The Leviathan"), names("The Leviathan"));
		// tasks named for several monsters, none of them by the task's words
		assertEquals(Arrays.asList("Dagannoth Prime", "Dagannoth Rex", "Dagannoth Supreme"), names("Dagannoth Kings"));
		// with the two the wiki gives no tile for, on the map since 1.4 where their caves are entered
		assertEquals(Arrays.asList("TzHaar-Hur", "TzHaar-Ket", "TzHaar-Mej", "TzHaar-Xil", "TzKal-Zuk", "TzTok-Jad"),
			names("Tzhaar"));
		assertEquals(4, SlayerTask.spawns("The Abyssal Sire").size());
	}

	@Test
	public void theBossesPlacedByHandAreOnTheMapAndTheirTasksCoverThem()
	{
		// owner, 2026-11-29: the bosses the wiki gives no tile for (fought in an instance, or behind a door) are put
		// where they are entered or fought, "all except for raids and the skilling bosses"
		String[] bosses = {"Zulrah", "Branda the Fire Queen", "Eldric the Ice King", "Doom of Mokhaiotl",
			"Maggot King", "The Nightmare", "Phosani's Nightmare", "Yama", "Demonic Brutus", "The Mimic", "Hespori",
			"Ahrim the Blighted", "Dharok the Wretched", "Guthan the Infested", "Karil the Tainted",
			"Torag the Corrupted", "Verac the Defiled", "Revenant maledictus", "Calvar'ion", "Spindel",
			"Shellbane gryphon", "Crystalline Hunllef", "Corrupted Hunllef", "TzTok-Jad", "TzKal-Zuk", "Sol Heredit"};
		assertEquals(26, bosses.length);
		for (String boss : bosses)
		{
			long marks = Spawns.all().stream().filter(c -> c.isMonster() && c.getName().equals(boss)).count();
			assertEquals(boss, 1, marks);
			// each with the wiki's picture of it, as every monster on the map has
			assertNotNull(boss, SlayerTask.class.getResource("monsters/" + boss + ".png"));
		}
		// the Revenant maledictus is not at an entrance (owner, 2026-12-04: it "spawns in a random location from the
		// list inside the cave"): one mark in each of the eleven places the wiki lists, all inside the caves
		Spawns.Creature maledictus = Spawns.all().stream().filter(c -> c.getName().equals("Revenant maledictus"))
			.findFirst().get();
		assertEquals(11, maledictus.getTiles().size());
		assertTrue(maledictus.getTiles().stream().allMatch(t -> t.getX() >= 3136 && t.getX() < 3264
			&& t.getY() >= 10048 && t.getY() < 10240));
		assertEquals(Arrays.asList("Zulrah"), names("Zulrah"));
		assertEquals(Arrays.asList("TzTok-Jad"), names("TzTok-Jad"));
		// Dusk and Dawn are left off for now (owner, 2026-11-29: "im not sure exactly where they go"): the roof's
		// door is not known, and a mark in the wrong place is worse than none
		assertEquals(Arrays.asList(), names("The Grotesque Guardians"));
		// the six brothers, none of them named by a word of their task: the table names them
		assertEquals(Arrays.asList("Ahrim the Blighted", "Dharok the Wretched", "Guthan the Infested",
			"Karil the Tainted", "Torag the Corrupted", "Verac the Defiled"), names("Barrows Brothers"));
	}

	@Test
	public void everyTaskNamedForAMonsterOnTheMapCoversIt()
	{
		StringBuilder missed = new StringBuilder();
		for (String[] row : DataFiles.rows("slayer-tasks.tsv"))
		{
			String monster = row[0].startsWith("The ") ? row[0].substring(4) : row[0];
			for (Spawns.Creature creature : Spawns.all())
			{
				if (creature.isMonster() && creature.getName().equalsIgnoreCase(monster)
					&& !SlayerTask.creatures(row[0]).contains(creature))
				{
					missed.append(row[0]).append("\n");
				}
			}
		}
		assertEquals("", missed.toString());
	}

	@Test
	public void aTaskLeavesOutTheMonstersItsRowNamesWithADash()
	{
		// Sailing's sea krakens are krakens by name only: a Kraken task is the old ones (owner, 2026-11-18)
		assertEquals(Arrays.asList("Cave kraken", "Kraken"), names("Cave kraken"));
		assertEquals(Arrays.asList("Cave kraken", "Kraken"), names("The Cave Kraken Boss"));
		assertEquals(26, SlayerTask.spawns("Cave kraken").size());
		List<String> vampyres = names("Vampyres");
		assertFalse(vampyres.contains("Vampyre kraken"));
		assertTrue(vampyres.contains("Vyrewatch"));
		assertTrue(vampyres.contains("Feral Vampyre"));
		// the troll named Rock is a troll; the crabs and lobsters with "Rock" in their names are not
		List<String> trolls = names("Trolls");
		assertTrue(trolls.contains("Rock (Troll)"));
		assertTrue(trolls.contains("Mountain troll"));
		assertFalse(trolls.contains("Rock Crab"));
		assertFalse(trolls.contains("Giant Rock Crab"));
		assertFalse(trolls.contains("Rock lobster"));
		assertTrue(names("Crabs").contains("Rock Crab"));
		// the giant bats of the Brine Rat Cavern have "Rat" in the name of their place only: bats, not rats
		List<String> rats = names("Rats");
		assertFalse(rats.contains("Giant bat (Brine Rat Cavern)"));
		assertTrue(rats.contains("Brine rat"));
		assertTrue(names("Bats").contains("Giant bat (Brine Rat Cavern)"));
	}

	@Test
	public void everyMonsterARowLeavesOutIsOnTheMapUnderThatName()
	{
		// the leaving out is by the exact name though words match in any case: an entry the spawns spell another way,
		// or no longer have, would leave nothing out and say nothing
		List<String> monsters = Spawns.all().stream().filter(Spawns.Creature::isMonster).map(Spawns.Creature::getName)
			.collect(Collectors.toList());
		StringBuilder stale = new StringBuilder();
		int leftOut = 0;
		for (String[] row : DataFiles.rows("slayer-tasks.tsv"))
		{
			for (String entry : row.length > 1 ? row[1].split(";") : new String[0])
			{
				if (entry.startsWith("-"))
				{
					leftOut++;
					if (!monsters.contains(entry.substring(1)))
					{
						stale.append(row[0]).append(": ").append(entry).append("\n");
					}
				}
			}
		}
		assertEquals("", stale.toString());
		assertTrue("the rows' entries were read", leftOut > 0);
	}

	@Test
	public void aTaskCoversItsMonstersAsWholeWords()
	{
		List<String> goblins = names("Goblins");
		assertTrue(goblins.contains("Goblin"));
		// "hobgoblin" is one word: not a goblin
		assertFalse(goblins.contains("Hobgoblin"));
		assertTrue(names("Kalphite").stream().anyMatch(name -> name.startsWith("Kalphite")));
		// a task's other targets: birds are chickens too
		assertTrue(names("Birds").contains("Chicken"));
		assertFalse(SlayerTask.spawns("Goblins").isEmpty());
		assertTrue(names("No such task").isEmpty());
	}
}

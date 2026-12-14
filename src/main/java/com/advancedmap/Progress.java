/*
 * SPDX-License-Identifier: BSD-2-Clause
 * Copyright (c) 2026, Brettgod1355 <github.com/Brettgod1355>
 * See LICENSE for redistribution conditions and disclaimer.
 */
package com.advancedmap;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;
import lombok.Value;
import lombok.With;
import net.runelite.api.Client;
import net.runelite.api.EnumComposition;
import net.runelite.api.GameState;
import net.runelite.api.Player;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import net.runelite.api.gameval.DBTableID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;

/**
 * What the map needs to know about the player and the game's own names, read on the client thread and kept as an
 * unchanging copy that the overlay and the window read from any thread: skill levels, quest states, each quest's
 * details by its start icon (from the game's quest table), the names of the icon categories, and the variables that say
 * what the player has built or unlocked.
 */
@Value
class Progress
{
	/** The game's names of its map icon categories, as on its world map's Key. */
	static final int CATEGORY_NAMES = 1713;
	static final String[] DIFFICULTY = {"Novice", "Intermediate", "Experienced", "Master", "Grandmaster", "Special"};
	static final String[] LENGTH = {"Very short", "Short", "Medium", "Long", "Very long"};

	static final Progress NONE = new Progress(false, new int[Skill.values().length], Collections.emptyMap(),
		Collections.emptyMap(), Collections.emptyMap(), Collections.emptyMap());

	/** A quest as its start icon shows it. */
	@Value
	static class QuestInfo
	{
		String name;
		@With
		QuestState state;
		int difficulty;
		int length;
		boolean members;
		/** What starting it needs: a skill's name, {@link #QUEST_POINTS} or {@link #COMBAT}, and the level. */
		Map<String, Integer> levels;
		/** The quests to have done first. */
		List<Quest> quests;
		/** What only finishing it needs, as {@link #levels}. */
		Map<String, Integer> toFinish;
		/** What is recommended besides, as {@link #levels}. */
		Map<String, Integer> recommended;
		/** Whether the player has all that starting it needs; false logged out. */
		@With
		boolean ready;
		/** Whether they have all that finishing it needs too, each of its parts included. */
		@With
		boolean finishable;
	}

	static final String QUEST_POINTS = "quest points";
	static final String COMBAT = "combat";
	/** Between a quest's name and its part's. */
	static final String PART = " - ";
	/** Where {@link #vars} has the player's quest points and combat level. */
	static final int POINTS_VAR = -VarPlayerID.QP - 1;
	static final int COMBAT_VAR = VarbitID.COMBATLEVEL_TRANSMIT;
	/** A quest's needs where the game's table and the wiki differ: the quest, the need, the level. */
	private static final List<String[]> CORRECTIONS = DataFiles.rows("quest-needs.tsv");

	boolean loggedIn;
	/** Levels by {@link Skill} ordinal, boosts included (shortcuts and spells can be boosted). */
	int[] levels;
	Map<Quest, QuestState> questStates;
	/** Quests by the map area of their start icon; the parts of one (Recipe for Disaster's) by their table row, below 0. */
	Map<Integer, QuestInfo> questsByIcon;
	Map<Integer, String> categoryNames;
	/** The player's values of the variables the map's unlocks read ({@link Unlock#getVariable()}). */
	Map<Integer, Integer> vars;

	int level(Skill skill)
	{
		return levels[skill.ordinal()];
	}

	/** The player's level of one of a quest's needs, or -1 when not read. */
	int have(String need)
	{
		for (Skill skill : Skill.values())
		{
			if (skill.getName().equals(need))
			{
				return level(skill);
			}
		}
		return value(QUEST_POINTS.equals(need) ? POINTS_VAR : COMBAT_VAR);
	}

	boolean hasAll(Map<String, Integer> needs, List<Quest> quests)
	{
		return loggedIn && needs.entrySet().stream().allMatch(need -> have(need.getKey()) >= need.getValue())
			&& quests.stream().allMatch(quest -> quest == null || state(quest) == QuestState.FINISHED);
	}

	/** The parts of a quest the game has as quests of their own (Recipe for Disaster's), in its order. */
	List<QuestInfo> parts(QuestInfo quest)
	{
		return questsByIcon.keySet().stream().filter(key -> key < 0).sorted(Collections.reverseOrder())
			.map(questsByIcon::get).filter(part -> part.name.startsWith(quest.name + PART))
			.collect(java.util.stream.Collectors.toList());
	}

	private boolean canFinish(QuestInfo quest)
	{
		return quest.ready && hasAll(quest.toFinish, Collections.emptyList()) && parts(quest).stream()
			.allMatch(part -> part.ready || part.state == QuestState.FINISHED);
	}

	QuestState state(Quest quest)
	{
		return questStates.get(quest);
	}

	String categoryName(int category)
	{
		return categoryNames.get(category);
	}

	/** The player's value of an unlock's variable, or -1 when not read (logged out, or not read yet). */
	int value(int var)
	{
		Integer value = vars.get(var);
		return value == null ? -1 : value;
	}

	/**
	 * Reads it all, with the variables of the unlocks found so far. What a quest needs does not change while the game
	 * runs: it is taken from the {@code last} reading when that has it. Client thread.
	 */
	static Progress read(Client client, Collection<Integer> watched, Progress last)
	{
		Map<Integer, String> names = new HashMap<>();
		EnumComposition categories = client.getEnum(CATEGORY_NAMES);
		if (categories != null)
		{
			for (int key : categories.getKeys())
			{
				names.put(key, categories.getStringValue(key));
			}
		}
		boolean loggedIn = client.getGameState() == GameState.LOGGED_IN;
		int[] levels = new int[Skill.values().length];
		Map<Quest, QuestState> states = new EnumMap<>(Quest.class);
		Map<Integer, Integer> vars = new HashMap<>();
		if (loggedIn)
		{
			for (int var : watched)
			{
				try
				{
					vars.put(var, var >= 0 ? client.getVarbitValue(var) : client.getVarpValue(-var - 1));
				}
				catch (RuntimeException e)
				{
					// a variable this game version does not have: its unlock stays unknown
				}
			}
			vars.put(POINTS_VAR, client.getVarpValue(VarPlayerID.QP));
			Player me = client.getLocalPlayer();
			if (me != null)
			{
				vars.put(COMBAT_VAR, me.getCombatLevel());
			}
			for (Skill skill : Skill.values())
			{
				levels[skill.ordinal()] = client.getBoostedSkillLevel(skill);
			}
			for (Quest quest : Quest.values())
			{
				states.put(quest, quest.getState(client));
			}
		}
		Map<Integer, Quest> byRow = new HashMap<>();
		for (Quest quest : Quest.values())
		{
			byRow.put(quest.getId(), quest);
		}
		Map<Integer, QuestInfo> byIcon = new HashMap<>();
		Progress now = new Progress(loggedIn, levels, states, byIcon, names, vars);
		for (int row : client.getDBTableRows(DBTableID.Quest.ID))
		{
			Object icon = field(client, row, DBTableID.Quest.COL_PARENT_QUEST) != null ? (Object) (-row)
				: field(client, row, DBTableID.Quest.COL_MAPELEMENT);
			if (!(icon instanceof Integer))
			{
				continue;
			}
			QuestInfo info = last.questsByIcon.get(icon);
			if (info == null)
			{
				info = quest(client, row, byRow);
			}
			if (info != null)
			{
				Quest quest = byRow.get(row);
				byIcon.put((Integer) icon, info.withState(quest == null ? null : states.get(quest))
					.withReady(now.hasAll(info.levels, info.quests)));
			}
		}
		byIcon.replaceAll((icon, info) -> info.withFinishable(now.canFinish(info)));
		return now;
	}

	/** A quest as the game's table and the corrections have it, the player aside; null for a row without a name. */
	private static QuestInfo quest(Client client, int row, Map<Integer, Quest> byRow)
	{
		Object name = field(client, row, DBTableID.Quest.COL_DISPLAYNAME);
		if (!(name instanceof String))
		{
			return null;
		}
		Map<String, Integer> needs = levels(client, row, DBTableID.Quest.COL_REQUIREMENT_STATS,
			DBTableID.Quest.COL_REQUIREMENT_COMBAT);
		needs.put(QUEST_POINTS, number(field(client, row, DBTableID.Quest.COL_REQUIREMENT_QUESTPOINTS)));
		Map<String, Integer> recommended = levels(client, row, DBTableID.Quest.COL_RECOMMENDED_STATS,
			DBTableID.Quest.COL_RECOMMENDED_COMBAT);
		correct(name + "*", recommended, Collections.emptyList());
		List<Quest> first = new ArrayList<>();
		for (Object other : part(client, row, DBTableID.Quest.COL_REQUIREMENT_QUESTS, 0))
		{
			first.add(byRow.get(number(other)));
		}
		correct((String) name, needs, first);
		if (field(client, row, DBTableID.Quest.COL_PARENT_QUEST) != null)
		{
			// a part does not name the parts before it
			String whole = ((String) name).substring(0, ((String) name).lastIndexOf(PART) + PART.length());
			first.removeIf(other -> other != null && other.getName().startsWith(whole));
		}
		Map<String, Integer> toFinish = new LinkedHashMap<>();
		correct(name + "+", toFinish, Collections.emptyList());
		needs.entrySet().removeAll(toFinish.entrySet());
		return new QuestInfo((String) name, null, number(field(client, row, DBTableID.Quest.COL_DIFFICULTY)),
			number(field(client, row, DBTableID.Quest.COL_LENGTH)),
			number(field(client, row, DBTableID.Quest.COL_MEMBERS)) == 1, needs, first, toFinish, recommended, false, false);
	}

	/** The skills and combat level two of the table's columns have for a quest. */
	private static Map<String, Integer> levels(Client client, int row, int skills, int combat)
	{
		return levels(number(field(client, row, combat)), part -> part(client, row, skills, part));
	}

	/**
	 * A combat level and a column of (skill, level) pairs, whose part 0 is every pair's skill and part 1 every pair's
	 * level. The table says combat 3, everyone's lowest, for a quest with none: that is left out.
	 */
	static Map<String, Integer> levels(int combat, IntFunction<Object[]> pairs)
	{
		Map<String, Integer> out = new LinkedHashMap<>();
		if (combat > 3)
		{
			out.put(COMBAT, combat);
		}
		Object[] skills = pairs.apply(0);
		Object[] levels = skills.length == 0 ? skills : pairs.apply(1);
		for (int i = 0; i < skills.length; i++)
		{
			int skill = number(skills[i]);
			if (skill >= 0 && skill < Skill.values().length)
			{
				out.put(Skill.values()[skill].getName(), number(levels[i]));
			}
		}
		return out;
	}

	/** Puts right what the game's table has otherwise than the wiki, and drops what is not needed at all. */
	static void correct(String quest, Map<String, Integer> levels, List<Quest> quests)
	{
		for (String[] row : CORRECTIONS)
		{
			int level = row[0].equals(quest) ? Integer.parseInt(row[2]) : -1;
			if (level >= 0 && row[1].equals(row[1].toUpperCase()))
			{
				Quest other = Quest.valueOf(row[1]);
				quests.remove(other);
				if (level > 0)
				{
					quests.add(other);
				}
			}
			else if (level >= 0)
			{
				levels.put(row[1], level);
			}
		}
		levels.values().removeIf(level -> level <= 0);
	}

	private static Object field(Client client, int row, int column)
	{
		Object[] values = part(client, row, column, 0);
		return values.length == 0 ? null : values[0];
	}

	private static int number(Object value)
	{
		return value instanceof Integer ? (Integer) value : -1;
	}

	/** One part of every entry a column has: its entries can have several parts, as a (skill, level) pair has two. */
	private static Object[] part(Client client, int row, int column, int part)
	{
		Object[] values = client.getDBTableField(row, column, part);
		return values == null ? new Object[0] : values;
	}
}

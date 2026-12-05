/*
 * SPDX-License-Identifier: BSD-2-Clause
 * Copyright (c) 2026, Brettgod1355 <github.com/Brettgod1355>
 * See LICENSE for redistribution conditions and disclaimer.
 */
package com.advancedmap;

import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.runelite.api.Quest;
import net.runelite.api.Skill;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class MapFiltersTest
{
	/** Bank (1055), General store (1049), Sword shop (1050), Quest (1056), each with a sample map area. */
	private static final Map<Integer, Integer> CATEGORIES = new HashMap<>();
	private static final Progress NAMES;

	static
	{
		CATEGORIES.put(1055, 6);
		CATEGORIES.put(1049, 0);
		CATEGORIES.put(1050, 1);
		CATEGORIES.put(1056, 700);
		Map<Integer, String> names = new HashMap<>();
		names.put(1055, "Bank");
		names.put(1049, "General store");
		names.put(1050, "Sword shop");
		names.put(1056, "Quest");
		NAMES = new Progress(false, new int[Skill.values().length], new EnumMap<>(Quest.class), Collections.emptyMap(),
			names, Collections.emptyMap());
	}

	private static MapSettings settings(Set<IconGroup> groups, Set<String> hiddenTypes)
	{
		return new MapSettings(groups, Collections.emptySet(), hiddenTypes, false, true, false, false, true, true,
			RoutingPlugin.SHORTEST_PATH, FloorNumbers.GROUND_IS_FIRST, 100, true, true, true, true, 100, 100, PlayerMarker.CROSSHAIR, java.awt.Color.BLUE, 100, false, ReadyRing.PULSE, java.awt.Color.MAGENTA, java.awt.Color.WHITE, true);
	}

	@Test
	public void everyGroupIsListedWithItsKindsByName()
	{
		List<MapFilters.Entry> entries = MapFilters.entries(CATEGORIES, NAMES, "");
		assertEquals("Banks", entries.get(0).getName());
		assertTrue(entries.get(0).isGroup());
		assertEquals("Bank", entries.get(1).getName());
		int shops = indexOf(entries, "Shops");
		assertEquals("General store", entries.get(shops + 1).getName());
		assertEquals("Sword shop", entries.get(shops + 2).getName());
		// the teleports' kinds are Advanced Map's own
		int teleports = indexOf(entries, "Teleports");
		assertEquals(Teleport.Type.NORMAL_MAGIC, entries.get(teleports + 1).getTeleportType());
		// every group is there, kinds or not
		assertEquals(IconGroup.values().length, entries.stream().filter(MapFilters.Entry::isGroup).count());
	}

	@Test
	public void searchingKeepsMatchingKindsAndWholeMatchingGroups()
	{
		List<MapFilters.Entry> sword = MapFilters.entries(CATEGORIES, NAMES, "SWORD");
		assertEquals(2, sword.size());
		assertEquals("Shops", sword.get(0).getName());
		assertEquals("Sword shop", sword.get(1).getName());
		List<MapFilters.Entry> shops = MapFilters.entries(CATEGORIES, NAMES, "shops");
		assertEquals(3, shops.size());
		assertTrue(MapFilters.entries(CATEGORIES, NAMES, "zzz").isEmpty());
	}

	@Test
	public void aClickFindsTheRowUnderIt()
	{
		MapFilters filters = new MapFilters();
		filters.setCategoryIcons(CATEGORIES);
		filters.setOpen(true);
		Rectangle button = MapPainter.buttons(1000, 700, false).get(MapPainter.Button.FILTERS);
		MapFilters.Layout layout = MapFilters.layout(button, 700);
		assertTrue(layout.getPanel().y > button.y + button.height - 1);
		assertTrue(layout.getPanel().y + layout.getPanel().height <= 700);
		// on a small map the list reaches down over the bar's place, which is not drawn while the list is open
		MapFilters.Layout small = MapFilters.layout(MapPainter.buttons(560, 330, false).get(MapPainter.Button.FILTERS), 330);
		assertEquals(330 - MapFilters.BOTTOM_ROOM, small.getPanel().y + small.getPanel().height);
		List<MapFilters.Entry> entries = filters.entries(NAMES);
		Rectangle list = layout.getList();
		MapFilters.Hit second = filters.hitAt(list.x + 50, list.y + MapFilters.ROW + 5, layout, entries);
		assertEquals(MapFilters.Part.ENTRY, second.getPart());
		assertEquals("Bank", second.getEntry().getName());
		assertEquals(MapFilters.Part.ALL_OFF, filters.hitAt(layout.getAllOff().x + 5, layout.getAllOff().y + 5, layout,
			entries).getPart());
		assertEquals(MapFilters.Part.OUTSIDE, filters.hitAt(5, 690, layout, entries).getPart());
		Rectangle showHidden = layout.getShowHidden();
		assertEquals(MapFilters.Part.SHOW_HIDDEN, filters.hitAt(showHidden.x + 5, showHidden.y + 5, layout, entries)
			.getPart());
		assertTrue(showHidden.y + showHidden.height < layout.getSearch().y);
		// the four switches two by two (owner, 2026-11-09: "beside each other to take up less vertical room"):
		// Monsters | Ground items at the very top, Multi-combat areas | Show hidden icons under them
		Rectangle monsters = layout.getMonsters();
		Rectangle items = layout.getItems();
		Rectangle multi = layout.getMultiCombat();
		assertEquals(MapFilters.Part.MONSTERS, filters.hitAt(monsters.x + 5, monsters.y + 5, layout, entries).getPart());
		assertEquals(MapFilters.Part.ITEMS, filters.hitAt(items.x + 5, items.y + 5, layout, entries).getPart());
		assertEquals(MapFilters.Part.MULTI_COMBAT, filters.hitAt(multi.x + 5, multi.y + 5, layout, entries).getPart());
		assertTrue(monsters.y >= layout.getPanel().y && monsters.y == items.y && multi.y == showHidden.y
			&& monsters.y + monsters.height <= multi.y);
		assertTrue(monsters.x + monsters.width < items.x && multi.x == monsters.x && showHidden.x == items.x);
		assertTrue(items.x + items.width <= layout.getPanel().x + layout.getPanel().width);
		// "Your Slayer task" under them, the full width for its task
		Rectangle slayer = layout.getSlayer();
		assertEquals(MapFilters.Part.SLAYER, filters.hitAt(slayer.x + 5, slayer.y + 5, layout, entries).getPart());
		assertTrue(showHidden.y + showHidden.height <= slayer.y && slayer.y + slayer.height < layout.getSearch().y);
		assertTrue(slayer.width > items.x + items.width - monsters.x - 1);
	}

	@Test
	public void aListGrownTallerStaysAtItsEnd()
	{
		// wheeled to its end on a short map, then the map made taller (its window dragged, the box's frame pulled): the
		// last rows sat high in the list with nothing under them and the scrollbar's thumb was painted under the panel
		Map<Integer, Integer> many = new HashMap<>();
		for (int category = 1049; category < 1129; category++)
		{
			many.put(category, -1);
		}
		MapFilters filters = new MapFilters();
		filters.setCategoryIcons(many);
		filters.setOpen(true);
		List<MapFilters.Entry> entries = filters.entries(NAMES);
		MapFilters.Entry last = entries.get(entries.size() - 1);
		Rectangle button = MapPainter.buttons(900, 300, true).get(MapPainter.Button.FILTERS);
		MapFilters.Layout small = MapFilters.layout(button, 300);
		filters.scroll(1000, small, entries.size());
		Rectangle list = small.getList();
		assertEquals(last, filters.hitAt(list.x + 20, list.y + list.height - 2, small, entries).getEntry());
		MapFilters.Layout tall = MapFilters.layout(button, 700);
		list = tall.getList();
		assertTrue("taller, and still scrolling", list.height > small.getList().height
			&& list.height < entries.size() * MapFilters.ROW);
		assertEquals(last, filters.hitAt(list.x + 20, list.y + list.height - 2, tall, entries).getEntry());
		BufferedImage image = new BufferedImage(900, 700, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = image.createGraphics();
		filters.draw(g, tall, entries, settings(EnumSet.allOf(IconGroup.class), Collections.emptySet()), new MapIcons(),
			null);
		g.dispose();
		Rectangle panel = tall.getPanel();
		for (int y = panel.y + panel.height; y < 700; y++)
		{
			assertEquals("nothing drawn under the panel at y=" + y, 0,
				image.getRGB(panel.x + panel.width - 6, y) >>> 24);
		}
		// the last row is drawn where a click finds it: its tick box is in the list's bottom row
		int rowY = list.y + list.height - MapFilters.ROW / 2;
		boolean drawn = false;
		for (int x = list.x + 8; x < list.x + 40; x++)
		{
			drawn |= image.getRGB(x, rowY) != image.getRGB(list.x + 2, rowY);
		}
		assertTrue("the last row is drawn at the list's end", drawn);
		// made short again, the list is where it was left
		list = small.getList();
		assertEquals(last, filters.hitAt(list.x + 20, list.y + list.height - 2, small, entries).getEntry());
	}

	@Test
	public void theFirstNotchUpMovesAGrownList()
	{
		// wheeled to its end on a short map, then the map made taller: the list shows its end, and the first notch up
		// was spent bringing the scroll back to that end, so nothing moved
		Map<Integer, Integer> many = new HashMap<>();
		for (int category = 1049; category < 1129; category++)
		{
			many.put(category, -1);
		}
		MapFilters filters = new MapFilters();
		filters.setCategoryIcons(many);
		filters.setOpen(true);
		List<MapFilters.Entry> entries = filters.entries(NAMES);
		Rectangle button = MapPainter.buttons(900, 300, true).get(MapPainter.Button.FILTERS);
		filters.scroll(1000, MapFilters.layout(button, 300), entries.size());
		MapFilters.Layout tall = MapFilters.layout(button, 700);
		Rectangle list = tall.getList();
		filters.scroll(-1, tall, entries.size());
		assertEquals("one notch is three rows", entries.get(entries.size() - 4),
			filters.hitAt(list.x + 20, list.y + list.height - 2, tall, entries).getEntry());
	}

	@Test
	public void aKindTurnedOffHidesOnlyThatKind()
	{
		MapSpot sword = MapSpot.icon(3208, 3220, 0, 1, 1050);
		MapSpot general = MapSpot.icon(3210, 3220, 0, 0, 1049);
		MapSettings settings = settings(EnumSet.allOf(IconGroup.class), Collections.singleton("c1050"));
		assertFalse(settings.shows(sword));
		assertTrue(settings.shows(general));
		assertEquals(IconGroup.SHOPS, MapSettings.groupOf("c1050"));
		assertEquals(IconGroup.TELEPORTS, MapSettings.groupOf(MapSettings.typeKey(Teleport.Type.JEWELLERY)));
		assertFalse(MapFilters.isOn(MapFilters.entries(CATEGORIES, NAMES, "sword").get(1), settings));
		// a group turned off turns all its kinds off
		MapSettings noShops = settings(EnumSet.complementOf(EnumSet.of(IconGroup.SHOPS)), Collections.emptySet());
		assertFalse(noShops.shows(general));
		assertFalse(MapFilters.isOn(MapFilters.entries(CATEGORIES, NAMES, "general").get(1), noShops));
	}

	@Test
	public void aGroupKnowsItsKinds()
	{
		MapFilters filters = new MapFilters();
		filters.setCategoryIcons(CATEGORIES);
		assertEquals(2, filters.keysOf(IconGroup.SHOPS).size());
		// every kind of teleport; the runecrafting altars are a kind of the altars'
		assertEquals(Teleport.Type.values().length - 1, filters.keysOf(IconGroup.TELEPORTS).size());
		assertFalse(filters.keysOf(IconGroup.TELEPORTS).contains("tALTAR"));
		assertEquals(java.util.Collections.singletonList("tALTAR"), filters.keysOf(IconGroup.ALTARS));
		java.util.List<MapFilters.Entry> altars = MapFilters.entries(CATEGORIES, NAMES, "runecrafting");
		assertEquals(IconGroup.ALTARS, altars.get(altars.size() - 1).getGroup());
		assertEquals("Runecrafting altar", altars.get(altars.size() - 1).getName());
	}

	@Test
	public void typingSearchesAndBackspaceTakesALetterBack()
	{
		MapFilters filters = new MapFilters();
		filters.type('b');
		filters.type('a');
		filters.backspace();
		assertEquals("b", filters.search());
		filters.backspace();
		filters.backspace();
		assertEquals("", filters.search());
	}

	@Test
	public void aLongSearchTextStaysInItsBoxWithItsEndInView()
	{
		// a key held with the list open (A or D turning the camera through Key Remapping) went on being typed: the
		// text ran out of the box, past the panel and across the map
		MapFilters.Layout layout = MapFilters.layout(new Rectangle(80, 4, 60, 20), 334);
		Rectangle box = layout.getSearch();
		Rectangle panel = layout.getPanel();
		String held = String.join("", Collections.nCopies(80, "W"));
		BufferedImage long1 = drawnTyping(held + "i", layout);
		BufferedImage long2 = drawnTyping(held + "W", layout);
		BufferedImage bank = drawnTyping("bank", layout);
		int text = MapFilters.TEXT.getRGB();
		boolean endInView = false;
		boolean shortAtTheLeft = false;
		for (int y = box.y; y < box.y + box.height; y++)
		{
			for (int x = box.x; x < long1.getWidth(); x++)
			{
				if (x >= box.x + box.width - 1)
				{
					assertTrue("no text past the box at " + x + ", " + y, long1.getRGB(x, y) != text);
				}
				if (x >= panel.x + panel.width)
				{
					assertEquals("nothing past the panel at " + x + ", " + y, 0, long1.getRGB(x, y) >>> 24);
				}
				endInView |= long1.getRGB(x, y) != long2.getRGB(x, y);
				shortAtTheLeft |= x < box.x + 16 && bank.getRGB(x, y) == text;
			}
		}
		assertTrue("the last letter typed is in view", endInView);
		assertTrue("a text that fits starts at the box's left, as before", shortAtTheLeft);
	}

	/** The open list with a text typed into its search box, drawn on an empty picture. */
	private static BufferedImage drawnTyping(String typed, MapFilters.Layout layout)
	{
		MapFilters filters = new MapFilters();
		filters.setOpen(true);
		for (char c : typed.toCharArray())
		{
			filters.type(c);
		}
		Caret.typed();
		BufferedImage image = new BufferedImage(900, 400, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = image.createGraphics();
		filters.draw(g, layout, Collections.emptyList(), settings(EnumSet.allOf(IconGroup.class),
			Collections.emptySet()), new MapIcons(), null);
		g.dispose();
		return image;
	}

	private static int indexOf(List<MapFilters.Entry> entries, String name)
	{
		for (int i = 0; i < entries.size(); i++)
		{
			if (entries.get(i).getName().equals(name))
			{
				return i;
			}
		}
		return -1;
	}

	@Test
	public void theTypedFilterGoesWithTheListWhenItCloses()
	{
		MapFilters filters = new MapFilters();
		filters.setOpen(true);
		filters.type('f');
		filters.type('i');
		assertEquals("fi", filters.search());
		// closed by Escape, a click elsewhere, or the plugin stopping: the text would otherwise filter the next opening
		// (and the next session, since RuneLite keeps the plugin object)
		filters.setOpen(false);
		assertEquals("", filters.search());
		filters.setOpen(true);
		assertEquals("", filters.search());
	}
}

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
import java.awt.Shape;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.Value;
import net.runelite.client.ui.FontManager;

/**
 * The Filters list that drops down below the map's Filters button: at the top the switch that shows the icons the
 * player hid one by one (faded, so they can be unhidden), then a search box, "All on" and "All off", then every
 * group of icons with each kind of icon in it (the game's own picture and name, or Advanced Map's teleport mark), each
 * with a box that turns it on or off. It scrolls with the mouse wheel. Holds what is open, typed and scrolled; the
 * settings themselves are the plugin's. Laid out the same way for drawing and for clicks.
 */
final class MapFilters
{
	static final int WIDTH = 290;
	static final int ROW = 22;
	private static final int PAD = 8;
	private static final int SEARCH_HEIGHT = 24;
	private static final int MAX_HEIGHT = 470;
	/** Room left under the list; the bar along the bottom of the map is not drawn while the list is open. */
	static final int BOTTOM_ROOM = 8;
	private static final int INDENT = 18;
	private static final int BOX = 12;

	static final Color PANEL = new Color(0x10, 0x18, 0x22, 240);
	static final Color EDGE = new Color(0x5A5040);
	static final Color TEXT = new Color(0xE8E2D0);
	static final Color QUIET = new Color(0x8C8676);
	static final Color FIELD = new Color(0x1E2833);
	/** A button under the mouse, which a click would press (owner, 2026-11-09). */
	private static final Color FIELD_LIT = new Color(0x3A4A5C);
	private static final Color ON = new Color(0x3FA34D);

	/** One row of the list: a group, or a kind of icon in it. */
	@Value
	static class Entry
	{
		IconGroup group;
		/** Null for a group's row; else as {@link MapSettings#typeKey}. */
		String key;
		/** For a game category, the map area whose picture it shows, else -1. */
		int areaId;
		/** For a kind of teleport, else null. */
		Teleport.Type teleportType;
		String name;

		boolean isGroup()
		{
			return key == null;
		}
	}

	/** Where each part of the list is on the screen. */
	@Value
	static class Layout
	{
		Rectangle panel;
		/** "Monsters" and "Ground items" side by side at the top, "Multi-combat areas" and "Show hidden icons" under them. */
		Rectangle monsters;
		Rectangle items;
		/** "Your Slayer task", under the four, a row of its own. */
		Rectangle slayer;
		Rectangle multiCombat;
		Rectangle showHidden;
		Rectangle search;
		Rectangle allOn;
		Rectangle allOff;
		Rectangle list;
	}

	enum Part
	{
		OUTSIDE,
		PANEL,
		MONSTERS,
		ITEMS,
		SLAYER,
		MULTI_COMBAT,
		SHOW_HIDDEN,
		SEARCH,
		ALL_ON,
		ALL_OFF,
		ENTRY
	}

	@Value
	static class Hit
	{
		Part part;
		/** For {@link Part#ENTRY}, the row. */
		Entry entry;
	}

	/** For each icon category the game has, the map area whose picture the list shows; empty until read. */
	private volatile Map<Integer, Integer> categoryIcons = Collections.emptyMap();
	private volatile boolean open;
	/** The Slayer task RuneLite's Slayer plugin has saved, "Kalphite workers (34 left)"; null when there is none. */
	private volatile String slayerTask;
	/** Whether the map tints the multi-combat areas, for the row's tick. */
	private volatile boolean multiCombat;
	private volatile String search = "";
	private volatile int scroll;

	void setSlayerTask(String task)
	{
		slayerTask = task;
	}

	void setMultiCombat(boolean on)
	{
		multiCombat = on;
	}

	/** The map area whose picture stands for an icon category, or null while not read or for no such category. */
	Integer areaOf(int category)
	{
		return categoryIcons.get(category);
	}

	void setCategoryIcons(Map<Integer, Integer> icons)
	{
		categoryIcons = Collections.unmodifiableMap(icons);
	}

	/** Every kind of icon in a group, as {@link MapSettings#typeKey}. */
	List<String> keysOf(IconGroup group)
	{
		List<String> keys = new ArrayList<>();
		for (Teleport.Type type : Teleport.Type.values())
		{
			if (MapSettings.groupOf(MapSettings.typeKey(type)) == group)
			{
				keys.add(MapSettings.typeKey(type));
			}
		}
		for (int category : categoryIcons.keySet())
		{
			if (group != IconGroup.TELEPORTS && IconGroup.of(category) == group)
			{
				keys.add(MapSettings.typeKey(category));
			}
		}
		return keys;
	}

	boolean hasCategories()
	{
		return !categoryIcons.isEmpty();
	}

	boolean isOpen()
	{
		return open;
	}

	void setOpen(boolean open)
	{
		this.open = open;
		if (open)
		{
			scroll = 0;
		}
		else
		{
			// typed to find a kind this time: the next opening starts with the whole list, not last week's filter
			search = "";
		}
	}

	String search()
	{
		return search;
	}

	void type(char c)
	{
		search = search + c;
		scroll = 0;
	}

	void backspace()
	{
		String now = search;
		search = now.isEmpty() ? now : now.substring(0, now.length() - 1);
		scroll = 0;
	}

	/** Scrolls the list by mouse wheel notches, kept within the list. */
	void scroll(double notches, Layout layout, int rows)
	{
		int max = Math.max(0, rows * ROW - layout.getList().height);
		// from the list's end when a map made taller left the scroll past it: the first notch up moves the list too
		scroll = (int) Math.max(0, Math.min(max, Math.min(scroll, max) + Math.round(notches * ROW * 3)));
	}

	/** How far the list is scrolled, no further than its end: a map made taller has a taller list. */
	private int offset(Layout layout, int rows)
	{
		return Math.min(scroll, Math.max(0, rows * ROW - layout.getList().height));
	}

	/** The rows to show: every group with its kinds, sorted by name; while searching, only what matches. */
	/** The entries as last made, with what they were made from: made again only when that changes (paints are many). */
	private volatile Object[] made;

	List<Entry> entries(Progress progress)
	{
		Map<Integer, Integer> icons = categoryIcons;
		String wanted = search;
		Object[] last = made;
		if (last != null && last[0] == icons && last[1] == progress && last[2].equals(wanted))
		{
			@SuppressWarnings("unchecked")
			List<Entry> entries = (List<Entry>) last[3];
			return entries;
		}
		List<Entry> entries = entries(icons, progress, wanted);
		made = new Object[]{icons, progress, wanted, entries};
		return entries;
	}

	static List<Entry> entries(Map<Integer, Integer> categoryIcons, Progress progress, String search)
	{
		String wanted = search.trim().toLowerCase(Locale.ROOT);
		List<Entry> out = new ArrayList<>();
		for (IconGroup group : IconGroup.values())
		{
			List<Entry> kinds = new ArrayList<>();
			if (group != IconGroup.TELEPORTS)
			{
				for (Map.Entry<Integer, Integer> category : categoryIcons.entrySet())
				{
					if (IconGroup.of(category.getKey()) != group)
					{
						continue;
					}
					String name = progress.categoryName(category.getKey());
					kinds.add(new Entry(group, MapSettings.typeKey(category.getKey()), category.getValue(), null,
						name != null ? name : "Icon " + category.getKey()));
				}
				kinds.sort(Comparator.comparing(entry -> entry.getName().toLowerCase(Locale.ROOT)));
			}
			// the teleports by kind, and with the altars the runecrafting ones
			for (Teleport.Type type : Teleport.Type.values())
			{
				if (MapSettings.groupOf(MapSettings.typeKey(type)) == group)
				{
					kinds.add(new Entry(group, MapSettings.typeKey(type), -1, type, type.label));
				}
			}
			boolean groupMatches = wanted.isEmpty() || group.label.toLowerCase(Locale.ROOT).contains(wanted);
			if (!groupMatches)
			{
				kinds.removeIf(entry -> !entry.getName().toLowerCase(Locale.ROOT).contains(wanted));
				if (kinds.isEmpty())
				{
					continue;
				}
			}
			out.add(new Entry(group, null, -1, null, group.label));
			out.addAll(kinds);
		}
		return out;
	}

	/** The list's parts, under the Filters button, as tall as the map allows. */
	static Layout layout(Rectangle button, int height)
	{
		int x = button.x;
		int y = button.y + button.height + 4;
		int panelHeight = Math.max(ROW * 8, Math.min(MAX_HEIGHT, height - y - BOTTOM_ROOM));
		Rectangle panel = new Rectangle(x, y, WIDTH, panelHeight);
		// the four switches two by two, the Slayer task under them on a row of its own for its task (owner, 2026-11-09:
		// "beside each other to take up less vertical room")
		int half = (WIDTH - PAD * 3) / 2;
		Rectangle monsters = new Rectangle(x + PAD, y + PAD / 2, half, ROW);
		Rectangle items = new Rectangle(x + PAD * 2 + half, monsters.y, half, ROW);
		Rectangle multiCombat = new Rectangle(monsters.x, monsters.y + ROW, half, ROW);
		Rectangle showHidden = new Rectangle(items.x, multiCombat.y, half, ROW);
		Rectangle slayer = new Rectangle(x + PAD, multiCombat.y + ROW, WIDTH - PAD * 2, ROW);
		int searchY = slayer.y + ROW + PAD;
		Rectangle search = new Rectangle(x + PAD, searchY, WIDTH - PAD * 2, SEARCH_HEIGHT);
		int buttonsY = search.y + search.height + 6;
		Rectangle allOn = new Rectangle(x + PAD, buttonsY, half, ROW);
		Rectangle allOff = new Rectangle(x + PAD * 2 + half, buttonsY, half, ROW);
		int listY = buttonsY + ROW + 6;
		Rectangle list = new Rectangle(x, listY, WIDTH, y + panelHeight - PAD / 2 - listY);
		return new Layout(panel, monsters, items, slayer, multiCombat, showHidden, search, allOn, allOff, list);
	}

	/** What a press at a point is on. */
	Hit hitAt(int x, int y, Layout layout, List<Entry> entries)
	{
		if (!layout.getPanel().contains(x, y))
		{
			return new Hit(Part.OUTSIDE, null);
		}
		if (layout.getMonsters().contains(x, y))
		{
			return new Hit(Part.MONSTERS, null);
		}
		if (layout.getItems().contains(x, y))
		{
			return new Hit(Part.ITEMS, null);
		}
		if (layout.getSlayer().contains(x, y))
		{
			return new Hit(Part.SLAYER, null);
		}
		if (layout.getMultiCombat().contains(x, y))
		{
			return new Hit(Part.MULTI_COMBAT, null);
		}
		if (layout.getShowHidden().contains(x, y))
		{
			return new Hit(Part.SHOW_HIDDEN, null);
		}
		if (layout.getSearch().contains(x, y))
		{
			return new Hit(Part.SEARCH, null);
		}
		if (layout.getAllOn().contains(x, y))
		{
			return new Hit(Part.ALL_ON, null);
		}
		if (layout.getAllOff().contains(x, y))
		{
			return new Hit(Part.ALL_OFF, null);
		}
		Rectangle list = layout.getList();
		if (list.contains(x, y))
		{
			int index = (y - list.y + offset(layout, entries.size())) / ROW;
			if (index >= 0 && index < entries.size())
			{
				return new Hit(Part.ENTRY, entries.get(index));
			}
		}
		return new Hit(Part.PANEL, null);
	}

	/** True when a row's box is ticked: its group is on and, for a kind, the kind is not turned off. */
	static boolean isOn(Entry entry, MapSettings settings)
	{
		if (!settings.shows(entry.getGroup()))
		{
			return false;
		}
		return entry.isGroup() || !settings.getHiddenTypes().contains(entry.getKey());
	}

	void draw(Graphics2D g, Layout layout, List<Entry> entries, MapSettings settings, MapIcons icons, Point mouse)
	{
		Rectangle panel = layout.getPanel();
		g.setColor(PANEL);
		g.fillRoundRect(panel.x, panel.y, panel.width, panel.height, 8, 8);
		g.setColor(EDGE);
		g.drawRoundRect(panel.x, panel.y, panel.width - 1, panel.height - 1, 8, 8);

		g.setFont(FontManager.getRunescapeSmallFont());
		FontMetrics metrics = g.getFontMetrics();
		drawSwitch(g, layout.getMonsters(), settings.isMonsterSpawns(), "Monsters", metrics);
		drawSwitch(g, layout.getItems(), settings.isItemSpawns(), "Ground items", metrics);
		drawSlayer(g, layout.getSlayer(), settings, icons, metrics);
		drawSwitch(g, layout.getMultiCombat(), multiCombat, "Multi-combat areas", metrics);
		// how many are hidden, beside it; how to hide one is on the help page (owner, 2026-11-11)
		int count = settings.getHidden().size();
		drawSwitch(g, layout.getShowHidden(), settings.isShowHidden(),
			count == 0 ? "Show hidden icons" : "Show hidden (" + count + ")", metrics);
		Rectangle slayer = layout.getSlayer();
		int lineY = slayer.y + slayer.height + PAD / 2;
		g.setColor(EDGE);
		g.drawLine(slayer.x, lineY, slayer.x + slayer.width, lineY);
		Rectangle search = layout.getSearch();
		g.setColor(FIELD);
		g.fillRect(search.x, search.y, search.width, search.height);
		g.setColor(EDGE);
		g.drawRect(search.x, search.y, search.width - 1, search.height - 1);
		int textY = search.y + (search.height + metrics.getAscent() - metrics.getDescent()) / 2;
		String typed = this.search;
		if (typed.isEmpty())
		{
			g.setColor(QUIET);
			g.drawString("Type to search", search.x + 6, textY);
		}
		else
		{
			String shown = typed + "|";
			while (metrics.stringWidth(shown) > search.width - 12 && shown.length() > 1)
			{
				// the end of a long text stays in view, as in the search bar
				shown = shown.substring(1);
			}
			g.setColor(TEXT);
			g.drawString(Caret.draw(shown), search.x + 6, textY);
		}
		drawButton(g, layout.getAllOn(), "All on", metrics, mouse);
		drawButton(g, layout.getAllOff(), "All off", metrics, mouse);

		Rectangle list = layout.getList();
		Shape clip = g.getClip();
		g.clip(list);
		int offset = offset(layout, entries.size());
		int y = list.y - offset;
		if (entries.isEmpty())
		{
			g.setColor(QUIET);
			g.drawString(categoryIcons.isEmpty() ? "Reading the icons..." : "Nothing matches", list.x + PAD,
				list.y + ROW - 6);
		}
		for (Entry entry : entries)
		{
			if (y + ROW >= list.y && y <= list.y + list.height)
			{
				drawEntry(g, entry, list.x, y, settings, icons, metrics);
			}
			y += ROW;
		}
		g.setClip(clip);

		int content = entries.size() * ROW;
		if (content > list.height)
		{
			int thumb = Math.max(20, list.height * list.height / content);
			int top = list.y + (list.height - thumb) * offset / Math.max(1, content - list.height);
			g.setColor(new Color(255, 255, 255, 60));
			g.fillRoundRect(list.x + list.width - 7, top, 4, thumb, 4, 4);
		}
	}

	private static void drawEntry(Graphics2D g, Entry entry, int x, int y, MapSettings settings, MapIcons icons,
		FontMetrics metrics)
	{
		boolean on = isOn(entry, settings);
		boolean groupOn = settings.shows(entry.getGroup());
		int left = x + PAD + (entry.isGroup() ? 0 : INDENT);
		drawBox(g, left, y + (ROW - BOX) / 2, on);
		int textX = left + BOX + 8;
		if (!entry.isGroup())
		{
			Rectangle at = new Rectangle(textX, y + (ROW - 15) / 2, 15, 15);
			if (entry.getTeleportType() == Teleport.Type.ALTAR)
			{
				// a rune, as on the map
				g.drawImage(Teleport.named("AIR_ALTAR").picture(), at.x, at.y, null);
			}
			else if (entry.getTeleportType() != null)
			{
				MapPainter.drawTeleportMark(g, at, entry.getTeleportType(), false);
			}
			else
			{
				BufferedImage image = icons.image(entry.getAreaId(), false);
				if (image != null)
				{
					g.drawImage(image, at.x + (15 - image.getWidth()) / 2, at.y + (15 - image.getHeight()) / 2, null);
				}
			}
			textX += 15 + 6;
		}
		g.setFont(entry.isGroup() ? FontManager.getRunescapeBoldFont() : FontManager.getRunescapeSmallFont());
		FontMetrics rowMetrics = g.getFontMetrics();
		g.setColor(entry.isGroup() || groupOn ? TEXT : QUIET);
		g.drawString(entry.getName(), textX, y + (ROW + rowMetrics.getAscent() - rowMetrics.getDescent()) / 2);
		g.setFont(metrics.getFont());
	}

	/** "Your Slayer task", ticked while its spawns are marked, with a Slayer master's picture and the task. */
	private void drawSlayer(Graphics2D g, Rectangle row, MapSettings settings, MapIcons icons, FontMetrics metrics)
	{
		drawBox(g, row.x, row.y + (ROW - BOX) / 2, settings.isSlayerShown());
		int textX = row.x + BOX + 8;
		Integer area = areaOf(IconGroup.SLAYER_MASTER);
		BufferedImage image = area == null ? null : icons.image(area, false);
		if (image != null)
		{
			g.drawImage(image, textX + (15 - image.getWidth()) / 2, row.y + (ROW - image.getHeight()) / 2, null);
		}
		textX += 15 + 6;
		int textY = row.y + (ROW + metrics.getAscent() - metrics.getDescent()) / 2;
		String label = "Your Slayer task";
		g.setColor(TEXT);
		g.drawString(label, textX, textY);
		// the task, or that there is none (RuneLite's Slayer plugin keeps it)
		String task = slayerTask;
		String note = SideList.fit(task != null ? task : "no task", metrics,
			row.x + row.width - textX - metrics.stringWidth(label) - 8);
		g.setColor(QUIET);
		g.drawString(note, row.x + row.width - metrics.stringWidth(note), textY);
	}

	/** A ticked or unticked switch at the top of the list, its name beside the box. */
	private static void drawSwitch(Graphics2D g, Rectangle row, boolean on, String label, FontMetrics metrics)
	{
		drawBox(g, row.x, row.y + (ROW - BOX) / 2, on);
		g.setColor(TEXT);
		g.drawString(label, row.x + BOX + 8, row.y + (ROW + metrics.getAscent() - metrics.getDescent()) / 2);
	}

	/** A tick box, green and ticked when on. */
	private static void drawBox(Graphics2D g, int x, int y, boolean on)
	{
		g.setColor(on ? ON : new Color(0x2A333D));
		g.fillRect(x, y, BOX, BOX);
		g.setColor(TEXT);
		g.drawRect(x, y, BOX, BOX);
		if (on)
		{
			g.drawLine(x + 3, y + 6, x + 5, y + 9);
			g.drawLine(x + 5, y + 9, x + 10, y + 3);
		}
	}

	static void drawButton(Graphics2D g, Rectangle button, String text, FontMetrics metrics, Point mouse)
	{
		boolean lit = mouse != null && button.contains(mouse);
		g.setColor(lit ? FIELD_LIT : FIELD);
		g.fillRoundRect(button.x, button.y, button.width, button.height, 6, 6);
		g.setColor(lit ? MapPainter.MENU_TEXT_LIT : TEXT);
		g.drawString(text, button.x + (button.width - metrics.stringWidth(text)) / 2,
			button.y + (button.height + metrics.getAscent() - metrics.getDescent()) / 2);
	}
}

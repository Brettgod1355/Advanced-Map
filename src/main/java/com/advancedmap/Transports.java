/*
 * SPDX-License-Identifier: BSD-2-Clause
 * Copyright (c) 2026, Brettgod1355 <github.com/Brettgod1355>
 * See LICENSE for redistribution conditions and disclaimer.
 */
package com.advancedmap;

import java.awt.Color;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.coords.WorldPoint;

/**
 * Where a transport goes: spirit trees, gnome gliders, fairy rings, balloons, carpets, mushtrees, quetzals, minecarts,
 * canoes, boats, ships and charter ships, from {@code transports.tsv} (derived from Shortest Path's transport lists),
 * and what each transport icon is called, from {@code transport-points.tsv} (transcribed from RuneLite's world map
 * plugin); see THIRD_PARTY_NOTICES.md. A network's every boarding spot reaches every one of its destinations; the
 * others list each spot's own.
 */
@Slf4j
final class Transports
{
	/** How far from a transport icon its boarding spot may be. */
	static final int REACH = 12;
	/** How far from an icon a network's stop may be to give the icon its name. */
	static final int NAME_REACH = 6;
	static final String LAYER = "advancedmap:transport";
	static final Color LINE = new Color(0xFFD23F);
	/** A spirit tree a player plants shows the game's farming patch icon, not a transport one. */
	static final String SPIRIT_TREE = "Spirit tree";
	/**
	 * The Wilderness obelisks: each sends whoever stands in it to one of the others (at random, or the one set once the
	 * Hard Wilderness Diary is done). Their icons are teleports of RuneLite's list, whose item is {@link #OBELISK_ITEM}.
	 */
	static final String OBELISK = "Wilderness obelisk";
	private static final String OBELISK_ITEM = "Obelisk";
	/** The Gemstone Crab's caves, dungeon icons on the game's map: each leads to the crab's mine of the moment. */
	static final String CRAB_CAVE = "Gemstone Crab cave";
	/**
	 * A pipe squeezed through between two dungeon icons of the game's map that it does not link, a few tiles apart
	 * (the game's "Pipe", object 3237): a line from one to the other (owner, 2026-12-01: "link these two together
	 * so it draws a transport line").
	 */
	private static final String PIPE = "Pipe";

	/** True for a kind that stands on a dungeon icon of the game's map, so gets no icon of its own. */
	private static boolean cave(String kind)
	{
		return CRAB_CAVE.equals(kind) || PIPE.equals(kind);
	}

	/**
	 * RuneLite's list names the Keldagrim carts but not where they go: the minecart station in Keldagrim, whose own
	 * carts go back to each, named by the row's fifth field.
	 */
	private static final String TO_KELDAGRIM = "Minecart to Keldagrim";
	private static final String KELDAGRIM = "Keldagrim Minecart System";

	/** A menu key before a stop's name: "1: Tree Gnome Village", "A: Port Piscarilius", "2. Verdant Valley". */
	private static final Pattern MENU_KEY = Pattern.compile("^[0-9A-Z][:.] ");
	/** The spaces of a fairy ring code: "D K R". */
	private static final Pattern CODE_SPACE = Pattern.compile("(?<=\\b[A-Z]) (?=[A-Z]\\b)");

	@Value
	static class Destination
	{
		WorldPoint point;
		String kind;
		String name;
		/** The fare in coins ("2500"), or empty when free or not known. */
		String fare;
		/** What the trip needs (quests, levels, things to bring), or empty. */
		String needs;

		Destination(WorldPoint point, String kind, String name)
		{
			this(point, kind, name, "", "");
		}

		/** Its name with its kind: "Fairy ring DKR", "Spirit tree: Grand Exchange". */
		String title()
		{
			// a boat's landing has no name of its own in the list: "Boat", not "Boat: "
			return name.isEmpty() ? kind : "Fairy ring".equals(kind) ? "Fairy ring " + name : kind + ": " + name;
		}

		Destination(WorldPoint point, String kind, String name, String fare, String needs)
		{
			this.point = point;
			this.kind = kind;
			this.name = name;
			this.fare = fare;
			this.needs = needs;
		}

		String label()
		{
			return name.isEmpty() ? kind : name;
		}

		/** The fare as shown: "2,500 gp", or empty. */
		String fareText()
		{
			try
			{
				return fare.isEmpty() ? "" : String.format("%,d gp", Long.parseLong(fare));
			}
			catch (NumberFormatException e)
			{
				return fare;
			}
		}
	}

	/**
	 * A trip's fare and needs from {@code transport-costs.tsv}: of a kind of transport, from a boarding tile (null for
	 * any stop of a network) to a place.
	 */
	@Value
	private static class Cost
	{
		String kind;
		WorldPoint from;
		WorldPoint to;
		String fare;
		String needs;
	}

	/** A place to board: a network's spot, a boat's or ship's spot, or a RuneLite transport icon that names its stop. */
	@Value
	private static class Station
	{
		WorldPoint point;
		String kind;
		/** Null for a network's spot: it reaches its kind's every destination. */
		List<Destination> destinations;
	}

	/** A transport icon's name in RuneLite's list. */
	@Value
	private static class Named
	{
		WorldPoint point;
		String name;
	}

	private static final class Data
	{
		final List<Station> stations = new ArrayList<>();
		final Map<String, List<Destination>> networks = new LinkedHashMap<>();
		final List<Named> names = new ArrayList<>();
		final List<Cost> costs = new ArrayList<>();
	}

	private static volatile Data data = new Data();
	/** True once the tables were read: a region's icons scanned before then lack the boarding spots. */
	private static volatile boolean loaded;

	private Transports()
	{
	}

	/** Reads the lists from the plugin's resources. Called once at start-up, off the client thread. */
	static void load()
	{
		try (InputStream transports = Transports.class.getResourceAsStream("transports.tsv");
			InputStream points = Transports.class.getResourceAsStream("transport-points.tsv");
			InputStream costs = Transports.class.getResourceAsStream("transport-costs.tsv"))
		{
			if (transports != null && points != null)
			{
				Data out = new Data();
				if (costs != null)
				{
					parseCosts(costs, out);
				}
				parseTransports(transports, out);
				parsePoints(points, out);
				data = out;
				loaded = true;
			}
		}
		catch (IOException | RuntimeException e)
		{
			log.debug("could not read the transports", e);
		}
	}

	/** A tile of the lists; one in Prifddinas on the surface, where the map draws the city. */
	private static WorldPoint point(String[] f, int at)
	{
		return Prifddinas.toSurface(new WorldPoint(Integer.parseInt(f[at]), Integer.parseInt(f[at + 1]),
			Integer.parseInt(f[at + 2])));
	}

	private static WorldPoint spacedPoint(String text)
	{
		if (text.trim().isEmpty())
		{
			return null;
		}
		String[] f = text.trim().split(" ");
		return Prifddinas.toSurface(new WorldPoint(Integer.parseInt(f[0]), Integer.parseInt(f[1]),
			Integer.parseInt(f[2])));
	}

	private static void parseCosts(InputStream in, Data out) throws IOException
	{
		for (String[] f : DataFiles.rows(in))
		{
			out.costs.add(new Cost(f[0], spacedPoint(f[1]), spacedPoint(f[2]), f.length > 3 ? f[3] : "",
				f.length > 4 ? f[4] : ""));
		}
	}

	/** A trip's fare and needs: boarding near {@code from} (or anywhere, for a network) to {@code to}. */
	private static Destination priced(Data data, WorldPoint from, WorldPoint to, String kind, String name)
	{
		Cost best = null;
		for (Cost cost : data.costs)
		{
			if (distance(cost.to, to.getX(), to.getY(), to.getPlane()) > 1)
			{
				continue;
			}
			// a network's row holds for any of its stops, so only for that network: the house's fairy ring stands where
			// the house's spirit tree lands, and is not the spirit tree
			if (cost.from == null ? cost.kind.equals(kind)
				: from != null && distance(cost.from, from.getX(), from.getY(), from.getPlane()) <= REACH)
			{
				best = cost;
				if (cost.from != null)
				{
					break;
				}
			}
		}
		return best == null ? new Destination(to, kind, name)
			: new Destination(to, kind, name, best.fare, best.needs);
	}

	private static void parseTransports(InputStream in, Data out) throws IOException
	{
		// a boat's or ship's spot sails to each of its own places: one station per spot and kind
		Map<String, List<Destination>> pairs = new LinkedHashMap<>();
		Map<String, WorldPoint> pairSpots = new LinkedHashMap<>();
		for (String[] f : DataFiles.rows(in))
		{
			String kind = f[1];
			WorldPoint first = point(f, 2);
			switch (f[0])
			{
				case "O":
					out.stations.add(new Station(first, kind, null));
					break;
				case "D":
					out.networks.computeIfAbsent(kind, k -> new ArrayList<>()).add(priced(out, null, first, kind,
						clean(f[5])));
					break;
				case "P":
					String key = kind + "@" + first;
					pairSpots.put(key, first);
					pairs.computeIfAbsent(key, k -> new ArrayList<>()).add(priced(out, first, point(f, 5), kind,
						clean(f[8])));
					break;
				default:
					break;
			}
		}
		pairs.forEach((key, to) -> out.stations.add(new Station(pairSpots.get(key), to.get(0).getKind(),
			Collections.unmodifiableList(to))));
	}

	private static void parsePoints(InputStream in, Data out) throws IOException
	{
		List<String[]> rows = DataFiles.rows(in);
		WorldPoint keldagrim = null;
		for (String[] f : rows)
		{
			if (KELDAGRIM.equals(f[0]))
			{
				keldagrim = point(f, 1);
			}
		}
		List<Destination> fromKeldagrim = new ArrayList<>();
		for (String[] f : rows)
		{
			String name = f[0];
			WorldPoint at = point(f, 1);
			out.names.add(new Named(at, name));
			WorldPoint to = f.length >= 7 ? point(f, 4) : TO_KELDAGRIM.equals(name) ? keldagrim : null;
			if (to != null)
			{
				int split = name.indexOf(" to ");
				String place = split < 0 ? "" : name.substring(split + 4);
				out.stations.add(new Station(at, name, Collections.singletonList(priced(out, at, to, name, place))));
			}
			if (TO_KELDAGRIM.equals(name))
			{
				fromKeldagrim.add(priced(out, keldagrim, at, KELDAGRIM, f.length == 5 ? f[4] : ""));
			}
		}
		if (keldagrim != null && !fromKeldagrim.isEmpty())
		{
			out.stations.add(new Station(keldagrim, KELDAGRIM, Collections.unmodifiableList(fromKeldagrim)));
		}
	}

	/**
	 * Every place a transport lands: each network's stops, and where each boat, ship and the like goes. Not a
	 * pipe's other end, a few tiles from where it is entered.
	 */
	static List<Destination> landings()
	{
		List<Destination> out = new ArrayList<>();
		data.networks.values().forEach(out::addAll);
		for (Station station : data.stations)
		{
			if (station.destinations != null && !PIPE.equals(station.kind))
			{
				out.addAll(station.destinations);
			}
		}
		return out;
	}

	/** A stop's name as shown: without its menu key or trailing stop, a fairy ring code without spaces. */
	static String clean(String name)
	{
		String out = MENU_KEY.matcher(name.trim()).replaceFirst("");
		if (out.endsWith("."))
		{
			out = out.substring(0, out.length() - 1);
		}
		return CODE_SPACE.matcher(out).replaceAll("").replace(" - ", ", ");
	}

	static boolean isLoaded()
	{
		return loaded;
	}

	/**
	 * Every place to board a transport: a network's spots, a boat's or ship's, a named transport icon that leads
	 * somewhere. Not the Gemstone Crab's caves or a pipe: the game's map marks each with a dungeon icon already.
	 */
	static List<WorldPoint> boardingSpots()
	{
		List<WorldPoint> out = new ArrayList<>();
		for (Station station : data.stations)
		{
			if (!cave(station.kind))
			{
				out.add(station.point);
			}
		}
		return out;
	}

	/** Every stop of a network ("Fairy ring", "Spirit tree"), or none. */
	static List<Destination> network(String kind)
	{
		return data.networks.getOrDefault(kind, Collections.emptyList());
	}

	/**
	 * Where the transport at or near a map icon goes: the one whose boarding spot is nearest, within {@link #REACH}
	 * tiles. A network's every other stop, or every place a boat, ship, canoe or carpet there sails to. Empty when no
	 * transport is near.
	 */
	static List<Destination> from(int x, int y, int plane)
	{
		return from(x, y, plane, null);
	}

	/**
	 * As {@link #from(int, int, int)}, only one kind of transport when {@code onlyKind} is set, and then only within
	 * {@link #NAME_REACH} tiles: a patch that is a spirit tree stands on it, one further off is another patch.
	 */
	static List<Destination> from(int x, int y, int plane, String onlyKind)
	{
		Data known = data;
		Station best = null;
		int bestDistance = (onlyKind == null ? REACH : NAME_REACH) + 1;
		for (Station station : known.stations)
		{
			int distance = distance(station.point, x, y, plane);
			// a dungeon icon is a crab's cave or a pipe, whichever stands on it
			if (distance < bestDistance && (onlyKind == null || onlyKind.equals(station.kind)
				|| cave(onlyKind) && cave(station.kind)))
			{
				best = station;
				bestDistance = distance;
			}
		}
		if (best == null)
		{
			return Collections.emptyList();
		}
		if (best.destinations != null)
		{
			return best.destinations;
		}
		List<Destination> out = new ArrayList<>();
		for (Destination to : known.networks.getOrDefault(best.kind, Collections.emptyList()))
		{
			// not back to the stop clicked
			if (distance(to.point, best.point.getX(), best.point.getY(), best.point.getPlane()) > NAME_REACH
				&& !out.contains(to))
			{
				out.add(to);
			}
		}
		return out;
	}

	/**
	 * The name of the network stop a map icon stands for, for a label beside it: a fairy ring's code ("DKR"), or the
	 * place of a spirit tree, balloon, quetzal, glider, mushtree or cart. Null for an icon that is no such stop.
	 */
	static String stopName(MapSpot spot)
	{
		Destination stop = stopAt(spot);
		return stop == null ? null : stop.name;
	}

	/** A stop's name with its kind, for an info box: "Fairy ring DKR", "Spirit tree: Grand Exchange"; or null. */
	static String stopTitle(MapSpot spot)
	{
		Destination stop = stopAt(spot);
		if (stop == null)
		{
			return null;
		}
		return stop.title();
	}

	/** What RuneLite's list calls a transport icon ("Minecart to Keldagrim"), or null. */
	static String iconName(MapSpot spot)
	{
		if (spot.getGroup() != IconGroup.TRANSPORTATION)
		{
			return null;
		}
		Named best = null;
		int bestDistance = NAME_REACH + 1;
		for (Named named : data.names)
		{
			int distance = distance(named.point, spot.getX(), spot.getY(), spot.getPlane());
			if (distance < bestDistance)
			{
				best = named;
				bestDistance = distance;
			}
		}
		return best == null ? null : best.name;
	}

	/**
	 * The kind of transport an icon may be: any for a transport icon, a spirit tree for a farming patch, the other
	 * obelisks for a Wilderness obelisk's, the crab's other mines for a Gemstone Crab cave's, else none. A house
	 * portal, the Transportation group's other icon, is none.
	 */
	static boolean mayBeTransport(MapSpot spot)
	{
		return spot.getCategory() == IconGroup.TRANSPORT || spot.getGroup() == IconGroup.FARMING || isObelisk(spot)
			|| spot.getGroup() == IconGroup.DUNGEONS
			&& !from(spot.getX(), spot.getY(), spot.getPlane(), CRAB_CAVE).isEmpty();
	}

	/** The only kind of transport an icon of its group may be: a farming patch a spirit tree, a dungeon a crab cave. */
	private static String onlyKind(MapSpot spot)
	{
		return spot.getGroup() == IconGroup.FARMING ? SPIRIT_TREE
			: spot.getGroup() == IconGroup.DUNGEONS ? CRAB_CAVE : null;
	}

	private static boolean isObelisk(MapSpot spot)
	{
		Teleport teleport = spot.getTeleport();
		return teleport != null && OBELISK_ITEM.equals(teleport.getItem());
	}

	/** Where a transport icon leads; a farming patch only as a spirit tree's, never a nearby boat's. */
	static List<Destination> from(MapSpot spot)
	{
		if (isObelisk(spot))
		{
			return obelisksFrom(spot);
		}
		if (!mayBeTransport(spot))
		{
			return Collections.emptyList();
		}
		return from(spot.getX(), spot.getY(), spot.getPlane(), onlyKind(spot));
	}

	/** The other Wilderness obelisks, by their Wilderness level ("Level 13"). */
	private static List<Destination> obelisksFrom(MapSpot spot)
	{
		List<Destination> out = new ArrayList<>();
		for (Teleport teleport : Teleport.values())
		{
			if (OBELISK_ITEM.equals(teleport.getItem())
				&& distance(teleport.getLocation(), spot.getX(), spot.getY(), spot.getPlane()) > NAME_REACH)
			{
				out.add(new Destination(teleport.getLocation(), OBELISK, "Level " + teleport.getDestination()));
			}
		}
		return out;
	}

	private static Destination stopAt(MapSpot spot)
	{
		if (!mayBeTransport(spot) || isObelisk(spot))
		{
			return null;
		}
		String onlyKind = onlyKind(spot);
		Destination best = null;
		int bestDistance = NAME_REACH + 1;
		for (List<Destination> network : data.networks.values())
		{
			for (Destination stop : network)
			{
				int distance = distance(stop.point, spot.getX(), spot.getY(), spot.getPlane());
				if (distance < bestDistance && !stop.name.isEmpty() && (onlyKind == null || onlyKind.equals(stop.kind)))
				{
					best = stop;
					bestDistance = distance;
				}
			}
		}
		return best;
	}

	/** Tiles between two spots, on one floor; a floor apart counts as out of reach. */
	private static int distance(WorldPoint point, int x, int y, int plane)
	{
		return point.getPlane() != plane ? Integer.MAX_VALUE
			: Math.max(Math.abs(point.getX() - x), Math.abs(point.getY() - y));
	}

	/**
	 * Where a transport icon leads when that is one place on the other map (the Grand Exchange's cart to Keldagrim,
	 * underground), or one place far off on the same one (the King Black Dragon's lever, whose lair lies thousands of
	 * tiles away on the underground map): the map opens there instead of drawing a line. Null otherwise.
	 */
	static WorldPoint elsewhere(MapSpot spot)
	{
		List<Destination> to = from(spot);
		if (to.size() != 1)
		{
			return null;
		}
		WorldPoint there = to.get(0).point;
		boolean farOff = Math.abs(there.getX() - spot.getX()) + Math.abs(there.getY() - spot.getY()) > FAR_OFF;
		return MapArea.of(there.getY()) != MapArea.of(spot.getY()) || farOff ? there : null;
	}

	/** Tiles apart (across and up) past which a transport's one place is gone to, not drawn: a line would leave the map. */
	static final int FAR_OFF = 2000;

	/**
	 * Lines from a transport to each place it goes on the same map, each place marked with its name. A place on the
	 * other map (Keldagrim, a player's house) gets no line: it would run off the map's edge. Prifddinas is on the
	 * surface ({@link Prifddinas}).
	 */
	static MapLayer layer(WorldPoint from, List<Destination> destinations)
	{
		List<MapLayer.Line> lines = new ArrayList<>();
		List<MapLayer.Marker> marks = new ArrayList<>();
		for (Destination to : destinations)
		{
			if (MapArea.of(to.point.getY()) != MapArea.of(from.getY()))
			{
				continue;
			}
			lines.add(new MapLayer.Line(Arrays.asList(from, to.point), LINE, 2, true));
			marks.add(new MapLayer.Marker(to.point, LINE, MapLayer.Shape.CIRCLE, 12, to.label()));
		}
		return new MapLayer(LAYER, 90, Collections.unmodifiableList(lines), Collections.unmodifiableList(marks));
	}
}

/*
 * SPDX-License-Identifier: BSD-2-Clause
 * Copyright (c) 2026, Brettgod1355 <github.com/Brettgod1355>
 * See LICENSE for redistribution conditions and disclaimer.
 */
package com.advancedmap;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.BeforeClass;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class FarmingTest
{
	/** A time on a 20-minute farming tick plus 800 seconds. */
	private static final long SAVED = 1_700_000_000L;

	@BeforeClass
	public static void load()
	{
		Farming.load();
	}

	private static Farming.Site falador()
	{
		Farming.Site site = Farming.siteNear(3052, 3309);
		assertNotNull(site);
		return site;
	}

	@Test
	public void faladorsSiteHasItsPatches()
	{
		assertEquals(60, Farming.sites().size());
		assertEquals(5, falador().getPatches().size());
		assertNull(Farming.siteNear(3222, 3218));
	}

	@Test
	public void everySiteHasItsPatches()
	{
		for (Farming.Site site : Farming.sites())
		{
			assertTrue(site.getLabel() + " at " + site.getPoint(), !site.getPatches().isEmpty());
		}
		// Etceteria's spirit tree and the Hespori patch, from the game's own icons
		assertEquals(4772, Farming.siteNear(2615, 3856).getPatches().get(0).getVarbit());
		assertEquals(7908, Farming.siteNear(1247, 10084).getPatches().get(0).getVarbit());
	}

	@Test
	public void aGrowingHerbIsReadyAfterItsLastTick()
	{
		Farming.Patch herb = falador().getPatches().stream().filter(p -> p.getKind().equals("HERB")).findFirst().get();
		Map<String, String> saved = new HashMap<>();
		// Ranarr at its third of five stages, 20-minute ticks: two ticks to go from the tick before the save
		saved.put("12083.4774", "34:" + SAVED);
		Farming.Reading early = Farming.read(herb, saved::get, SAVED + 100, false);
		assertEquals("Ranarr", early.getProduce());
		assertEquals(Farming.Status.GROWING, early.getStatus());
		assertEquals(SAVED - 800 + 2 * 1200, early.getDone());
		assertEquals(Farming.Status.READY, Farming.read(herb, saved::get, SAVED + 2000, false).getStatus());
		saved.put("12083.4774", "37:" + SAVED);
		assertEquals(Farming.Status.READY, Farming.read(herb, saved::get, SAVED, false).getStatus());
		saved.put("12083.4774", "2:" + SAVED);
		assertEquals(Farming.Status.EMPTY, Farming.read(herb, saved::get, SAVED, false).getStatus());
		saved.remove("12083.4774");
		assertNull(Farming.read(herb, saved::get, SAVED, false));
	}

	@Test
	public void aLeaguesWorldGrowsFiveTimesAsFast()
	{
		Farming.Patch herb = falador().getPatches().stream().filter(p -> p.getKind().equals("HERB")).findFirst().get();
		Map<String, String> saved = new HashMap<>();
		// Ranarr just planted, four ticks to go: of 20 minutes, and of 4 on a Leagues world, as Time Tracking has it
		// (the save is 80 seconds past a 4-minute tick)
		saved.put("12083.4774", "32:" + SAVED);
		assertEquals(SAVED - 800 + 4 * 1200, Farming.read(herb, saved::get, SAVED + 100, false).getDone());
		assertEquals(SAVED - 80 + 4 * 240, Farming.read(herb, saved::get, SAVED + 100, true).getDone());
		long later = SAVED + 16 * 60;
		assertEquals(Farming.Status.GROWING, Farming.read(herb, saved::get, later, false).getStatus());
		assertEquals(Farming.Status.READY, Farming.read(herb, saved::get, later, true).getStatus());
		// Time Tracking's tick offset counts once it is known to the length of a tick: the shorter tick's there
		saved.put(Farming.TICK_OFFSET_PRECISION, "4");
		saved.put(Farming.TICK_OFFSET, "3");
		assertEquals(SAVED - 800 + 4 * 1200, Farming.read(herb, saved::get, SAVED + 100, false).getDone());
		assertEquals(SAVED + 180 - (SAVED + 180) % 240 + 4 * 240 - 180,
			Farming.read(herb, saved::get, SAVED + 100, true).getDone());
	}

	@Test
	public void aSiteIsReadyWhenAnyPatchIs()
	{
		Map<String, String> saved = new HashMap<>();
		saved.put("12083.4774", "37:" + SAVED);
		saved.put("12083.4773", "2:" + SAVED);
		List<Farming.Reading> readings = Farming.readings(falador(), saved::get, SAVED, false);
		assertEquals(2, readings.size());
		assertEquals(Farming.Status.READY, Farming.summary(readings));
		assertTrue(Farming.timeLeft(5400).startsWith("1h 30m"));
		assertEquals("45m", Farming.timeLeft(2700));
	}
}

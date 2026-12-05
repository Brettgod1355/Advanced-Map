/*
 * SPDX-License-Identifier: BSD-2-Clause
 * Copyright (c) 2026, Brettgod1355 <github.com/Brettgod1355>
 * See LICENSE for redistribution conditions and disclaimer.
 */
package com.advancedmap;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import net.runelite.api.coords.WorldPoint;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class ShopsTest
{
	private static ByteArrayInputStream tsv(String text)
	{
		return new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
	}

	@Test
	public void aShopListsItsItemsAndPrices() throws IOException
	{
		List<Shops.Shop> shops = Shops.parse(tsv("# a comment\n"
			+ "S\tDaga's Scimitar Smithy\t2759\t2774\t0\tDaga\n"
			+ "I\tDragon scimitar\t100000\tCoins\t5\n"
			+ "S\tTzHaar-Hur-Tel's Equipment Store\t2479\t5146\t0\tTzHaar-Hur-Tel\n"
			+ "I\tObsidian cape\t90000\tTokkul\t10\n"
			+ "I\tFree thing\t\tCoins\t1\n"));
		assertEquals(2, shops.size());
		assertEquals(new WorldPoint(2759, 2774, 0), shops.get(0).getPoint());
		assertEquals("100,000 gp", shops.get(0).getItems().get(0).priceText());
		assertEquals("90,000 Tokkul", shops.get(1).getItems().get(0).priceText());
		assertEquals("", shops.get(1).getItems().get(1).priceText());
	}

	@Test
	public void theBundledShopsAreFoundByTheirIcons()
	{
		Shops.load();
		assertTrue(Shops.all().size() > 500);
		Shops.Shop daga = Shops.near(2759, 2774, 0);
		assertTrue(daga.getName().startsWith("Daga"));
		assertTrue(daga.getItems().stream().anyMatch(item -> item.getName().equals("Dragon scimitar")));
		assertNull(Shops.near(2759, 2774 + Shops.REACH + 50, 0));
		assertEquals(daga, Shops.within(2759, 2774, 0).get(0));
	}

	@Test
	public void anIconOfAnotherKindOnAShopsOwnTileStandsForIt()
	{
		// owner, 2026-11-14: the Keldagrim Stonemason's icon is the game's stonemason icon, not a shop icon
		Shops.load();
		MapSpot stonemason = MapSpot.icon(2849, 10184, 0, 1, IconGroup.QUEST + 1000);
		assertEquals("Keldagrim Stonemason", Shops.of(stonemason).getName());
		// an icon of another kind a few tiles off is not the shop's; a shop icon that far still is
		assertNull(Shops.of(MapSpot.icon(2849, 10188, 0, 1, IconGroup.QUEST + 1000)));
		assertEquals("Keldagrim Stonemason", Shops.of(MapSpot.icon(2849, 10188, 0, 1, 1049)).getName());
		// a farming patch's icon is no shop's: Lyra the gardener sells a tile from the Morytania patch's icon, and
		// her stock opened beside the patch's own box (owner, 2026-12-05: "mortania is also showing store info on
		// hover"). She is still a shop where she stands
		assertEquals("Lyra", Shops.near(3600, 3524, 0).getName());
		assertNull(Shops.of(MapSpot.icon(3599, 3524, 0, 1, 1101)));
		// a teleport's mark is where it lands, never a shop's icon: the Fishing Guild's lands beside the Master fisher
		// (deep scan, 2026-11-15)
		for (Teleport teleport : Teleport.values())
		{
			assertNull(String.valueOf(teleport.getDestination()), Shops.of(MapSpot.teleport(teleport)));
		}
		// "Ore seller", not the wiki's "Ore seller.&#91;sic&#93;" left encoded
		assertEquals("Ore seller", Shops.near(1936, 4966, 0).getName());
	}

	@Test
	public void spawnsReadTheirTilesAndLevels() throws IOException
	{
		List<Spawns.Creature> creatures = Spawns.parse(tsv("M\tGoblin\t2,5\t3250,3240,0;3251,3241,0\n"
			+ "N\tHans\t\t3221,3218,0\n"));
		assertEquals(2, creatures.size());
		assertTrue(creatures.get(0).isMonster());
		assertEquals("2, 5", creatures.get(0).getLevels());
		assertEquals(2, creatures.get(0).getTiles().size());
		assertEquals(new WorldPoint(3221, 3218, 0), creatures.get(1).getTiles().get(0));
		Spawns.load();
		assertTrue(Spawns.all().size() > 800);
	}

	@Test
	public void aShopUpstairsWhereTheMapDrawsNoGroundIsShownBelow() throws IOException
	{
		// Brother Jered, upstairs in the Edgeville Monastery: the game's map draws no ground on that floor there
		String tsv = "S\tBrother Jered\t3052\t3491\t0\tBrother Jered\t1\nS\tBob's Brilliant Axes\t3230\t3203\t0\tBob\n";
		List<Shops.Shop> shops = Shops.parse(new ByteArrayInputStream(tsv.getBytes(StandardCharsets.UTF_8)));
		assertEquals(new WorldPoint(3052, 3491, 0), shops.get(0).getPoint());
		assertEquals(1, shops.get(0).getFloor());
		assertEquals("a shop on its own floor", 0, shops.get(1).getFloor());
		Shops.load();
		assertTrue(Shops.all().stream().anyMatch(shop -> shop.getName().equals("Brother Jered") && shop.getFloor() == 1
			&& shop.getPoint().getPlane() == 0));
	}

	@Test
	public void pointingAtAShopListsWhatAClickLists()
	{
		// the hover shows the click's list on the right, not lines in the small box (owner, 2026-11-07)
		Shops.load();
		Shops.Shop daga = Shops.near(2759, 2774, 0);
		List<SideList.Row> rows = SideList.shopRows(daga);
		assertEquals("Bronze scimitar", rows.get(0).getText());
		assertEquals(daga.getItems().get(0).priceText(), rows.get(0).getNote());
		assertTrue(rows.size() >= daga.getItems().size());
	}
}

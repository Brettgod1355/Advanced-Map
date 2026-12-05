/*
 * SPDX-License-Identifier: BSD-2-Clause
 * Copyright (c) 2026, Brettgod1355 <github.com/Brettgod1355>
 * See LICENSE for redistribution conditions and disclaimer.
 */
package com.advancedmap;

import lombok.RequiredArgsConstructor;

/** How the ring on a farming patch that is ready shows. */
@RequiredArgsConstructor
public enum ReadyRing
{
	OFF("Off"),
	PULSE("Pulse"),
	SOLID("Solid"),
	TWO_COLORS("Two colors");

	private final String label;

	@Override
	public String toString()
	{
		return label;
	}
}

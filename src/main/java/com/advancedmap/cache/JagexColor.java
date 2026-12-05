/*
 * Copyright (c) 2020 Abex
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *
 * 1. Redistributions of source code must retain the above copyright notice, this
 *    list of conditions and the following disclaimer.
 * 2. Redistributions in binary form must reproduce the above copyright notice,
 *    this list of conditions and the following disclaimer in the documentation
 *    and/or other materials provided with the distribution.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND
 * ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED
 * WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 * DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT OWNER OR CONTRIBUTORS BE LIABLE FOR
 * ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES
 * (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES;
 * LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND
 * ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
 * (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS
 * SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */
package com.advancedmap.cache;

public final class JagexColor
{
	private JagexColor()
	{
	}

	public static int packHSLFull(int hue, int saturation, int luminance)
	{
		return (hue & 0xFF) << 16
			| (saturation & 0xFF) << 8
			| (luminance & 0xFF);

	}

	public static int unpackHue(short hsl)
	{
		return hsl >> 10 & 63;
	}

	public static int unpackSaturation(short hsl)
	{
		return hsl >> 7 & 7;
	}

	public static int unpackLuminance(short hsl)
	{
		return hsl & 127;
	}

	public static int unpackHueFull(int hsl)
	{
		return (hsl >> 16 & 0xFF);
	}

	public static int unpackSaturationFull(int hsl)
	{
		return (hsl >> 8 & 0xFF);
	}

	public static int unpackLuminanceFull(int hsl)
	{
		return (hsl & 0xFF);
	}

	public static int HSLtoRGBFull(int hsl)
	{
		double hue = (double) unpackHueFull(hsl) / 256.D;
		double saturation = (double) unpackSaturationFull(hsl) / 256.D;
		double luminance = (double) unpackLuminanceFull(hsl) / 256.D;

		// This is just a standard hsl to rgb transform
		// the only difference is the offsets above and the brightness transform below
		double chroma = (1.D - Math.abs((2.D * luminance) - 1.D)) * saturation;
		double x = chroma * (1 - Math.abs(((hue * 6.D) % 2.D) - 1.D));
		double lightness = luminance - (chroma / 2);

		double r = lightness, g = lightness, b = lightness;
		switch ((int) (hue * 6.D))
		{
			case 0:
				r += chroma;
				g += x;
				break;
			case 1:
				g += chroma;
				r += x;
				break;
			case 2:
				g += chroma;
				b += x;
				break;
			case 3:
				b += chroma;
				g += x;
				break;
			case 4:
				b += chroma;
				r += x;
				break;
			default:
				r += chroma;
				b += x;
				break;
		}

		int rgb = ((((int) (r * 256.0D)) & 255) << 16)
			| ((((int) (g * 256.0D)) & 255) << 8)
			| ((int) (b * 256.0D)) & 255;

		if (rgb == 0)
		{
			rgb = 1;
		}
		return rgb;
	}

	/**
	 * A color's hue as a part of a turn (0 to 1), its saturation and its lightness (0 to 1), as the game works them
	 * out for a kind of ground: the arithmetic OverlayDefinition and UnderlayDefinition each have written out in the
	 * original, in the same order.
	 */
	public static double[] hsl(int rgb)
	{
		double r = (rgb >> 16 & 255) / 256.0D;
		double g = (rgb >> 8 & 255) / 256.0D;
		double b = (rgb & 255) / 256.0D;
		double min = Math.min(r, Math.min(g, b));
		double max = Math.max(r, Math.max(g, b));
		double hue = 0.0D;
		double saturation = 0.0D;
		double lightness = (min + max) / 2.0D;
		if (max != min)
		{
			saturation = (max - min) / (lightness < 0.5D ? max + min : 2.0D - max - min);
			if (r == max)
			{
				hue = (g - b) / (max - min);
			}
			else if (g == max)
			{
				hue = 2.0D + (b - r) / (max - min);
			}
			else
			{
				hue = 4.0D + (r - g) / (max - min);
			}
		}
		return new double[]{hue / 6.0D, saturation, lightness};
	}
}

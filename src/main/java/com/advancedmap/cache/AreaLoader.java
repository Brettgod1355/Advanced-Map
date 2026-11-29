/*
 * Copyright (c) 2017, Adam <Adam@sigterm.info>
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


public class AreaLoader
{
	public AreaDefinition load(byte[] b, int id)
	{
		InputStream in = new InputStream(b);
		AreaDefinition def = new AreaDefinition();
		def.id = id;

		for (;;)
		{
			int opcode = in.readUnsignedByte();
			if (opcode == 0)
			{
				break;
			}

			if (!processOpcode(def, in, opcode))
			{
				// an opcode added by a game update: nothing after it can be read in step, so what was read stands
				break;
			}
		}

		return def;
	}

	/** Reads one attribute; false for an opcode this loader does not know. */
	private boolean processOpcode(AreaDefinition def, InputStream in, int opcode)
	{
		if (opcode == 1)
		{
			def.spriteId = in.readBigSmart2();
		}
		else if (opcode == 2 || opcode == 18 || opcode == 25)
		{
			in.readBigSmart2();
		}
		else if (opcode == 3)
		{
			def.name = in.readString();
		}
		else if (opcode == 4)
		{
			def.textColor = in.read24BitInt();
		}
		else if (opcode == 5 || opcode == 23)
		{
			in.skip(3);
		}
		else if (opcode == 6)
		{
			def.textScale = in.readUnsignedByte();
		}
		else if (opcode == 7 || opcode == 8 || opcode >= 28 && opcode <= 30)
		{
			in.skip(1);
		}
		else if (opcode >= 10 && opcode <= 14 || opcode == 17)
		{
			in.readString();
		}
		else if (opcode == 15)
		{
			// a shape: that many pairs of points, an int, a counted list of ints, then a byte for each pair
			int pairs = in.readUnsignedByte();
			in.skip(pairs * 4 + 4);
			in.skip(in.readUnsignedByte() * 4 + pairs);
		}
		else if (opcode == 16)
		{
			// a switch with nothing after it
		}
		else if (opcode == 19)
		{
			def.category = in.readUnsignedShort();
		}
		else if (opcode == 21 || opcode == 22 || opcode == 24)
		{
			in.skip(4);
		}
		else
		{
			return false;
		}
		return true;
	}
}

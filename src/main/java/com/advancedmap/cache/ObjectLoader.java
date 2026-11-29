/*
 * Copyright (c) 2016-2017, Adam <Adam@sigterm.info>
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

import lombok.extern.slf4j.Slf4j;

@Slf4j
public class ObjectLoader
{
	private final EntityOpsLoader entityOpsLoader = new EntityOpsLoader();

	public ObjectDefinition load(int id, byte[] b)
	{
		ObjectDefinition def = new ObjectDefinition();
		InputStream is = new InputStream(b);

		def.setId(id);

		for (;;)
		{
			int opcode = is.readUnsignedByte();
			if (opcode == 0)
			{
				break;
			}

			if (!processOp(opcode, def, is))
			{
				// an opcode added by a game update: nothing after it can be read in step, so what was read stands
				break;
			}
		}

		post(def);

		return def;
	}

	/**
	 * Reads one attribute; false for an opcode this loader does not know. What the map has no use for (an object's
	 * colors, sounds, animation and model sizes) is read past, to stay in step.
	 */
	private boolean processOp(int opcode, ObjectDefinition def, InputStream is)
	{
		if (opcode == 1)
		{
			int length = is.readUnsignedByte();
			if (length > 0)
			{
				int[] objectTypes = new int[length];
				int[] objectModels = new int[length];

				for (int index = 0; index < length; ++index)
				{
					objectModels[index] = is.readUnsignedShort();
					objectTypes[index] = is.readUnsignedByte();
				}

				def.setObjectTypes(objectTypes);
				def.setObjectModels(objectModels);
			}
		}
		else if (opcode == 2)
		{
			def.setName(is.readString());
		}
		else if (opcode == 5)
		{
			int length = is.readUnsignedByte();
			if (length > 0)
			{
				def.setObjectTypes(null);
				int[] objectModels = new int[length];

				for (int index = 0; index < length; ++index)
				{
					objectModels[index] = is.readUnsignedShort();
				}

				def.setObjectModels(objectModels);
			}
		}
		else if (opcode == 6)
		{
			int length = is.readUnsignedByte();
			if (length > 0)
			{
				int[] objectTypes = new int[length];
				int[] objectModels = new int[length];

				for (int index = 0; index < length; ++index)
				{
					objectModels[index] = is.readInt();
					objectTypes[index] = is.readUnsignedByte();
				}

				def.setObjectTypes(objectTypes);
				def.setObjectModels(objectModels);
			}
		}
		else if (opcode == 7)
		{
			int length = is.readUnsignedByte();
			if (length > 0)
			{
				def.setObjectTypes(null);
				int[] objectModels = new int[length];

				for (int index = 0; index < length; ++index)
				{
					objectModels[index] = is.readInt();
				}

				def.setObjectModels(objectModels);
			}
		}
		else if (opcode == 15)
		{
			def.setSizeY(is.readUnsignedByte());
		}
		else if (opcode == 17 || opcode == 18 || opcode >= 21 && opcode <= 23 || opcode == 27 || opcode == 62
			|| opcode == 64 || opcode == 73 || opcode == 74 || opcode == 89 || opcode == 90 || opcode == 94)
		{
			// a switch with nothing after it
		}
		else if (opcode == 14 || opcode == 28 || opcode == 29 || opcode == 39 || opcode == 69 || opcode == 75
			|| opcode == 81 || opcode == 91 || opcode == 95 || opcode == 96)
		{
			is.skip(1);
		}
		else if (opcode == 24 || opcode == 42 || opcode >= 65 && opcode <= 67 || opcode == 71)
		{
			is.skip(2);
		}
		else if (opcode == 19)
		{
			def.setWallOrDoor(is.readUnsignedByte());
		}
		else if (opcode >= 30 && opcode < 35)
		{
			entityOpsLoader.decodeOp(def.getOps(), is, opcode - 30);
		}
		else if (opcode == 40 || opcode == 41)
		{
			// pairs of colors or textures
			is.skip(4 * is.readUnsignedByte());
		}
		else if (opcode == 61)
		{
			def.setCategory(is.readUnsignedShort());
		}
		else if (opcode == 68)
		{
			def.setMapSceneID(is.readUnsignedShort());
		}
		else if (opcode == 70)
		{
			def.setOffsetX(is.readUnsignedShort());
		}
		else if (opcode == 72)
		{
			def.setOffsetY(is.readUnsignedShort());
		}
		else if (opcode == 77)
		{
			int varpID = is.readUnsignedShort();
			if (varpID == 0xFFFF)
			{
				varpID = -1;
			}
			def.setVarbitID(varpID);

			int configId = is.readUnsignedShort();
			if (configId == 0xFFFF)
			{
				configId = -1;
			}
			def.setVarpID(configId);

			int length = is.readUnsignedByte();
			int[] configChangeDest = new int[length + 2];

			for (int index = 0; index <= length; ++index)
			{
				configChangeDest[index] = is.readUnsignedShort();
				if (0xFFFF == configChangeDest[index])
				{
					configChangeDest[index] = -1;
				}
			}

			configChangeDest[length + 1] = -1;

			def.setConfigChangeDest(configChangeDest);
		}
		else if (opcode == 78)
		{
			// a sound, how far it carries and whether it is kept
			is.skip(4);
		}
		else if (opcode == 79)
		{
			// several sounds: two delays, how far they carry and whether they are kept, then the sounds
			is.skip(6);
			is.skip(2 * is.readUnsignedByte());
		}
		else if (opcode == 82)
		{
			def.setMapAreaId(is.readUnsignedShort());
		}
		else if (opcode == 92)
		{
			int varpID = is.readUnsignedShort();
			if (varpID == 0xFFFF)
			{
				varpID = -1;
			}
			def.setVarbitID(varpID);

			int configId = is.readUnsignedShort();
			if (configId == 0xFFFF)
			{
				configId = -1;
			}
			def.setVarpID(configId);


			int var = is.readUnsignedShort();
			if (var == 0xFFFF)
			{
				var = -1;
			}

			int length = is.readUnsignedByte();
			int[] configChangeDest = new int[length + 2];

			for (int index = 0; index <= length; ++index)
			{
				configChangeDest[index] = is.readUnsignedShort();
				if (0xFFFF == configChangeDest[index])
				{
					configChangeDest[index] = -1;
				}
			}

			configChangeDest[length + 1] = var;

			def.setConfigChangeDest(configChangeDest);
		}
		else if (opcode == 93)
		{
			// how a sound fades in and out
			is.skip(6);
		}
		else if (opcode == 100)
		{
			entityOpsLoader.decodeSubOp(def.getOps(), is);
		}
		else if (opcode == 101)
		{
			entityOpsLoader.decodeConditionalOp(def.getOps(), is);
		}
		else if (opcode == 102)
		{
			entityOpsLoader.decodeConditionalSubOp(def.getOps(), is);
		}
		else if (opcode == 249)
		{
			is.readParams();
		}
		else
		{
			log.debug("Unrecognized object opcode {}", opcode);
			return false;
		}
		return true;
	}


	private void post(ObjectDefinition def)
	{
		if (def.getWallOrDoor() == -1)
		{
			def.setWallOrDoor(0);
			if (def.getObjectModels() != null && (def.getObjectTypes() == null || def.getObjectTypes()[0] == 10))
			{
				def.setWallOrDoor(1);
			}

			if (def.getOps().ops.stream().anyMatch(op -> op != null && op.text != null))
			{
				def.setWallOrDoor(1);
			}
		}
	}
}

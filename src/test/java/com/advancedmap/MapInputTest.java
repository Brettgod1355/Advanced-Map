/*
 * SPDX-License-Identifier: BSD-2-Clause
 * Copyright (c) 2026, Brettgod1355 <github.com/Brettgod1355>
 * See LICENSE for redistribution conditions and disclaimer.
 */
package com.advancedmap;

import java.awt.Component;
import java.awt.Panel;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class MapInputTest
{
	/** The plugin as the input sees it: an open map in a box, with nothing behind the calls it makes. */
	static class Stub extends AdvancedMapPlugin
	{
		boolean open = true;
		boolean loggedIn = true;
		boolean typing;
		boolean menuOpen;
		int outsideClicks;
		int touches;
		final GameBox box = new GameBox("100,100,600,400", false);

		@Override
		boolean isMapOpen()
		{
			return open;
		}

		@Override
		boolean mapTakesInput()
		{
			return open && loggedIn;
		}

		@Override
		GameBox gameBox()
		{
			return box;
		}

		@Override
		boolean gameMenuOpen()
		{
			return menuOpen;
		}

		@Override
		void clickedOutside()
		{
			outsideClicks++;
		}

		int keysTaken;

		@Override
		void takeKeys()
		{
			keysTaken++;
		}

		@Override
		void touched()
		{
			touches++;
		}

		@Override
		boolean pressPanels(int x, int y, int width, int height, boolean window)
		{
			return false;
		}

		int menuPresses;
		boolean onMenu;

		@Override
		boolean pressMenu(int x, int y, int width, int height)
		{
			menuPresses++;
			return onMenu;
		}

		@Override
		MapSettings settings()
		{
			return null;
		}

		@Override
		boolean typing()
		{
			return typing;
		}

		@Override
		boolean sideListOpen()
		{
			return false;
		}

		@Override
		MapPainter.Selection selection()
		{
			return null;
		}

		final StringBuilder typed = new StringBuilder();
		final java.util.List<Integer> typingKeys = new java.util.ArrayList<>();
		/** The count of touches when a letter was typed and when the wheel was turned: -1 before either. */
		int touchesWhenTyped = -1;
		int touchesWhenWheeled = -1;

		@Override
		void type(char c)
		{
			touchesWhenTyped = touches;
			typed.append(c);
		}

		@Override
		boolean wheelPanels(int x, int y, double notches, int width, int height, boolean window)
		{
			touchesWhenWheeled = touches;
			return false;
		}

		@Override
		void typingKey(int keyCode)
		{
			typingKeys.add(keyCode);
		}

		boolean drag;
		int leftClicks;

		@Override
		void setDragging(boolean on)
		{
			drag = on;
		}

		@Override
		void leftClick(int x, int y, int width, int height)
		{
			leftClicks++;
		}

		@Override
		void rightClick(int x, int y, int width, int height)
		{
		}

		String savedBox;

		@Override
		void saveGameBox(String bounds)
		{
			savedBox = bounds;
		}

		@Override
		MapViewport viewport()
		{
			return MapArea.SURFACE.newViewport();
		}
	}

	private static final Component SOURCE = new Panel();

	static MouseEvent press(int x, int y)
	{
		return new MouseEvent(SOURCE, MouseEvent.MOUSE_PRESSED, 0, MouseEvent.BUTTON1_DOWN_MASK, x, y, 1, false,
			MouseEvent.BUTTON1);
	}

	static MouseEvent move(int x, int y)
	{
		return new MouseEvent(SOURCE, MouseEvent.MOUSE_MOVED, 0, 0, x, y, 0, false, MouseEvent.NOBUTTON);
	}

	/**
	 * A press of a key that Key Remapping turned into another: the key code changed, the character dropped; the
	 * extended key code, which only the platform's own code sets on a real event, still names the key.
	 */
	static KeyEvent remapped(int key, int modifiers, int mappedTo)
	{
		KeyEvent e = new KeyEvent(SOURCE, KeyEvent.KEY_PRESSED, 0, modifiers, mappedTo, KeyEvent.CHAR_UNDEFINED)
		{
			@Override
			public int getExtendedKeyCode()
			{
				return key;
			}
		};
		return e;
	}

	static KeyEvent key(int id, int code, int modifiers)
	{
		return new KeyEvent(SOURCE, id, 0, modifiers, code, code == KeyEvent.VK_UNDEFINED ? 'a' : KeyEvent.CHAR_UNDEFINED);
	}

	/**
	 * The map keeps a press on its box from the game, so Java does not hand the game the keyboard for that click:
	 * the map asks for it itself. Otherwise, after a click in RuneLite's side panel, nothing could be typed into a
	 * marker's name or the search (reported on Discord, 2026-11-17).
	 */
	@Test
	public void aPressOnTheMapBringsTheKeyboardWithIt()
	{
		Stub plugin = new Stub();
		MapInput input = new MapInput(plugin, () -> 1280, () -> 800, at -> at);
		input.mousePressed(press(400, 300));
		assertEquals("a press on the map", 1, plugin.keysTaken);
		input.mousePressed(press(120, 104));
		assertEquals("a press on the box's frame", 2, plugin.keysTaken);
		// a press in the game beside the box is the game's: Java gives it the keyboard as always
		input.mousePressed(press(50, 50));
		assertEquals(2, plugin.keysTaken);
		// and so is any press while the map is closed
		plugin.open = false;
		input.mousePressed(press(400, 300));
		assertEquals(2, plugin.keysTaken);
	}

	@Test
	public void anOpenMapTakesTheClicksInItsBoxOnlyWhileTheGameIsLoggedIn()
	{
		Stub plugin = new Stub();
		MapInput input = new MapInput(plugin, () -> 1280, () -> 800, at -> at);
		MouseEvent inside = press(400, 300);
		input.mousePressed(inside);
		assertTrue("a press on the map is the map's", inside.isConsumed());

		// the login screen: RuneLite draws no overlay, so what the player sees must get the clicks
		plugin.loggedIn = false;
		MouseEvent onLoginScreen = press(400, 300);
		input.mousePressed(onLoginScreen);
		assertFalse("nothing is drawn: the press is the login screen's", onLoginScreen.isConsumed());
		MouseEvent movedThere = move(400, 300);
		input.mouseMoved(movedThere);
		assertFalse(movedThere.isConsumed());
		assertEquals(0, plugin.outsideClicks);

		plugin.loggedIn = true;
		MouseEvent outside = press(10, 10);
		input.mousePressed(outside);
		assertFalse("a press on the game beside the box is the game's", outside.isConsumed());
		assertEquals(1, plugin.outsideClicks);
	}

	@Test
	public void aKeyReleaseIsTheMapsOnlyWhenItsPressWas()
	{
		Stub plugin = new Stub();
		MapInput input = new MapInput(plugin, () -> 1280, () -> 800, at -> at);
		// an arrow held to turn the camera, then the search bar clicked, then the arrow let go: the game had the
		// press, so it must get the release, or it keeps turning
		KeyEvent pressed = key(KeyEvent.KEY_PRESSED, KeyEvent.VK_LEFT, 0);
		input.keyPressed(pressed);
		assertFalse(pressed.isConsumed());
		plugin.typing = true;
		KeyEvent released = key(KeyEvent.KEY_RELEASED, KeyEvent.VK_LEFT, 0);
		input.keyReleased(released);
		assertFalse("the release goes where the press went", released.isConsumed());

		// typed into the search bar: both are the map's, even when the bar lost the keys in between
		KeyEvent typedPress = key(KeyEvent.KEY_PRESSED, KeyEvent.VK_V, 0);
		input.keyPressed(typedPress);
		assertTrue(typedPress.isConsumed());
		plugin.typing = false;
		KeyEvent typedRelease = key(KeyEvent.KEY_RELEASED, KeyEvent.VK_V, 0);
		input.keyReleased(typedRelease);
		assertTrue("the release of a key the map took is the map's", typedRelease.isConsumed());
		KeyEvent again = key(KeyEvent.KEY_RELEASED, KeyEvent.VK_V, 0);
		input.keyReleased(again);
		assertFalse("once", again.isConsumed());
	}

	@Test
	public void altGrTypingLeavesTheGameItsCtrlPressAndRelease()
	{
		Stub plugin = new Stub();
		plugin.typing = true;
		MapInput input = new MapInput(plugin, () -> 1280, () -> 800, at -> at);
		// Windows reports AltGr as Ctrl then Alt: the Ctrl press is a shortcut (the game's), so its release is too
		KeyEvent ctrl = key(KeyEvent.KEY_PRESSED, KeyEvent.VK_CONTROL, KeyEvent.CTRL_DOWN_MASK);
		input.keyPressed(ctrl);
		assertFalse(ctrl.isConsumed());
		KeyEvent ctrlUp = key(KeyEvent.KEY_RELEASED, KeyEvent.VK_CONTROL, 0);
		input.keyReleased(ctrlUp);
		assertFalse(ctrlUp.isConsumed());
	}

	@Test
	public void onlyWhatHappensOnTheMapHasItDrawnAgainAtOnce()
	{
		Stub plugin = new Stub();
		MapInput input = new MapInput(plugin, () -> 1280, () -> 800, at -> at);
		input.mouseMoved(move(10, 10));
		input.mouseMoved(move(400, 300));
		input.mouseEntered(move(400, 300));
		input.mouseExited(move(400, 300));
		input.keyPressed(key(KeyEvent.KEY_PRESSED, KeyEvent.VK_F2, 0));
		input.keyReleased(key(KeyEvent.KEY_RELEASED, KeyEvent.VK_F2, 0));
		input.mousePressed(press(10, 10));
		assertEquals("moves, keys the game keeps and clicks beside the box draw nothing", 0, plugin.touches);
		input.mousePressed(press(400, 300));
		assertEquals(1, plugin.touches);
		plugin.typing = true;
		input.keyPressed(key(KeyEvent.KEY_PRESSED, KeyEvent.VK_A, 0));
		assertEquals(2, plugin.touches);
	}

	@Test
	public void theMapIsToldToPaintOnlyOnceTheChangeIsIn()
	{
		// the count of touches was raised before the letter was in the search: a frame of the game that fell between
		// the two painted the last letter's results and took the count as shown, so they stayed until the next touch
		Stub plugin = new Stub();
		plugin.typing = true;
		MapInput input = new MapInput(plugin, () -> 1280, () -> 800, at -> at);
		KeyEvent typed = new KeyEvent(SOURCE, KeyEvent.KEY_TYPED, 0, 0, KeyEvent.VK_UNDEFINED, 'a');
		input.keyTyped(typed);
		assertEquals("a", plugin.typed.toString());
		assertTrue(typed.isConsumed());
		assertEquals("the letter is in before the count is raised", 0, plugin.touchesWhenTyped);
		assertEquals(1, plugin.touches);

		// the wheel over the map: zoomed (or a list scrolled) first, counted after
		java.awt.event.MouseWheelEvent wheel = new java.awt.event.MouseWheelEvent(SOURCE, MouseEvent.MOUSE_WHEEL, 0, 0,
			400, 300, 0, false, java.awt.event.MouseWheelEvent.WHEEL_UNIT_SCROLL, 3, 1);
		input.mouseWheelMoved(wheel);
		assertTrue(wheel.isConsumed());
		assertEquals(1, plugin.touchesWhenWheeled);
		assertEquals(2, plugin.touches);
	}

	@Test
	public void aLetterTheKeyRemappingPluginTurnedIntoACameraKeyIsStillTypedIntoTheSearch()
	{
		Stub plugin = new Stub();
		plugin.typing = true;
		MapInput input = new MapInput(plugin, () -> 1280, () -> 800, at -> at);
		// RuneLite's Key Remapping plugin runs first: "a" becomes Left with no character, and the typed event never comes
		KeyEvent a = remapped(KeyEvent.VK_A, 0, KeyEvent.VK_LEFT);
		input.keyPressed(a);
		assertTrue(a.isConsumed());
		input.keyPressed(remapped(KeyEvent.VK_D, KeyEvent.SHIFT_DOWN_MASK, KeyEvent.VK_RIGHT));
		input.keyPressed(remapped(KeyEvent.VK_1, 0, KeyEvent.VK_F1));
		assertEquals("aD1", plugin.typed.toString());
		assertTrue("the arrow it was turned into does not move the highlight", plugin.typingKeys.isEmpty());

		// a real arrow, and a letter nobody remapped, are handled as before
		input.keyPressed(key(KeyEvent.KEY_PRESSED, KeyEvent.VK_LEFT, 0));
		assertEquals(java.util.Collections.singletonList(KeyEvent.VK_LEFT), plugin.typingKeys);
		KeyEvent plain = new KeyEvent(SOURCE, KeyEvent.KEY_PRESSED, 0, 0, KeyEvent.VK_A, 'a');
		input.keyPressed(plain);
		assertEquals("typed by the typed event that follows, not twice", "aD1", plugin.typed.toString());
		assertEquals(KeyEvent.CHAR_UNDEFINED, MapInput.remappedChar(plain));
		// a key of another layout with no plain key code, which keeps its character: typed once, by its typed event
		KeyEvent umlaut = new KeyEvent(SOURCE, KeyEvent.KEY_PRESSED, 0, 0, KeyEvent.VK_UNDEFINED, '\u00e4');
		assertEquals(KeyEvent.CHAR_UNDEFINED, MapInput.remappedChar(umlaut));
	}

	@Test
	public void aHeldKeyStaysWhereItsFirstPressWentThroughItsRepeats()
	{
		Stub plugin = new Stub();
		MapInput input = new MapInput(plugin, () -> 1280, () -> 800, at -> at);
		// Left held to turn the camera, the search bar clicked meanwhile: the repeats the OS sends while it is held are
		// the game's too, and so is the release, else the camera keeps turning
		input.keyPressed(key(KeyEvent.KEY_PRESSED, KeyEvent.VK_LEFT, 0));
		plugin.typing = true;
		KeyEvent repeat = key(KeyEvent.KEY_PRESSED, KeyEvent.VK_LEFT, 0);
		input.keyPressed(repeat);
		assertFalse("a repeat of the game's key is the game's", repeat.isConsumed());
		assertTrue("and does not move the search highlight", plugin.typingKeys.isEmpty());
		KeyEvent released = key(KeyEvent.KEY_RELEASED, KeyEvent.VK_LEFT, 0);
		input.keyReleased(released);
		assertFalse(released.isConsumed());

		// Shift held for a capital in the search bar, then a click beside the box (the keys go back to the game) while
		// it is still held: its repeats and release are the map's, else the game is left with Shift down (plain clicks
		// on items drop them)
		KeyEvent shift = key(KeyEvent.KEY_PRESSED, KeyEvent.VK_SHIFT, KeyEvent.SHIFT_DOWN_MASK);
		input.keyPressed(shift);
		assertTrue(shift.isConsumed());
		plugin.typing = false;
		KeyEvent shiftAgain = key(KeyEvent.KEY_PRESSED, KeyEvent.VK_SHIFT, KeyEvent.SHIFT_DOWN_MASK);
		input.keyPressed(shiftAgain);
		assertTrue("a repeat of the map's key is the map's", shiftAgain.isConsumed());
		KeyEvent shiftUp = key(KeyEvent.KEY_RELEASED, KeyEvent.VK_SHIFT, 0);
		input.keyReleased(shiftUp);
		assertTrue(shiftUp.isConsumed());
		// pressed anew: the game's
		KeyEvent shiftLater = key(KeyEvent.KEY_PRESSED, KeyEvent.VK_SHIFT, KeyEvent.SHIFT_DOWN_MASK);
		input.keyPressed(shiftLater);
		assertFalse(shiftLater.isConsumed());
	}

	@Test
	public void aReleaseThatWentToAnotherWindowIsNotWaitedFor()
	{
		Stub plugin = new Stub();
		plugin.typing = true;
		MapInput input = new MapInput(plugin, () -> 1280, () -> 800, at -> at);
		// Shift held for a capital, another window takes the focus, Shift released there: the map would otherwise eat
		// the release of the next Shift the game is given
		input.keyPressed(key(KeyEvent.KEY_PRESSED, KeyEvent.VK_SHIFT, KeyEvent.SHIFT_DOWN_MASK));
		input.focusLost();
		plugin.typing = false;
		KeyEvent pressed = key(KeyEvent.KEY_PRESSED, KeyEvent.VK_SHIFT, KeyEvent.SHIFT_DOWN_MASK);
		input.keyPressed(pressed);
		assertFalse(pressed.isConsumed());
		KeyEvent released = key(KeyEvent.KEY_RELEASED, KeyEvent.VK_SHIFT, 0);
		input.keyReleased(released);
		assertFalse("the game had the press, it gets the release", released.isConsumed());
	}

	@Test
	public void theReleaseOfAPressTheMapTookIsTheMapsEvenAfterTheMapClosed()
	{
		Stub plugin = new Stub();
		MapInput input = new MapInput(plugin, () -> 1280, () -> 800, at -> at);
		input.mousePressed(press(400, 300));
		plugin.open = false;
		MouseEvent released = new MouseEvent(SOURCE, MouseEvent.MOUSE_RELEASED, 0, 0, 400, 300, 1, false,
			MouseEvent.BUTTON1);
		input.mouseReleased(released);
		assertTrue("the game had no press to release", released.isConsumed());
		// a release with no press on the map behind it is the game's
		MouseEvent stray = new MouseEvent(SOURCE, MouseEvent.MOUSE_RELEASED, 0, 0, 400, 300, 1, false,
			MouseEvent.BUTTON1);
		input.mouseReleased(stray);
		assertFalse(stray.isConsumed());
	}

	@Test
	public void punctuationTheKeyRemappingPluginTurnedIntoOtherKeysIsTypedToo()
	{
		Stub plugin = new Stub();
		plugin.typing = true;
		MapInput input = new MapInput(plugin, () -> 1280, () -> 800, at -> at);
		// camera on ";" and "'" (IJKL layouts), Key Remapping's own default F11 and F12 on "-" and "=", Control on "`",
		// Space on Space: all typed; an accented letter of another layout by its character; Shift and a key with
		// no character (a numpad key, an F key) are not guessed at
		input.keyPressed(remapped(KeyEvent.VK_SEMICOLON, 0, KeyEvent.VK_DOWN));
		input.keyPressed(remapped(KeyEvent.VK_QUOTE, 0, KeyEvent.VK_RIGHT));
		input.keyPressed(remapped(KeyEvent.VK_MINUS, 0, KeyEvent.VK_F11));
		input.keyPressed(remapped(KeyEvent.VK_EQUALS, 0, KeyEvent.VK_F12));
		input.keyPressed(remapped(KeyEvent.VK_BACK_QUOTE, 0, KeyEvent.VK_CONTROL));
		input.keyPressed(remapped(KeyEvent.VK_SPACE, 0, KeyEvent.VK_CONTROL));
		input.keyPressed(remapped(0x01000000 | '\u00e4', 0, KeyEvent.VK_UP));
		input.keyPressed(remapped(KeyEvent.VK_SEMICOLON, KeyEvent.SHIFT_DOWN_MASK, KeyEvent.VK_DOWN));
		input.keyPressed(remapped(KeyEvent.VK_NUMPAD4, 0, KeyEvent.VK_LEFT));
		input.keyPressed(remapped(KeyEvent.VK_F5, 0, KeyEvent.VK_LEFT));
		assertEquals(";'-=` \u00e4", plugin.typed.toString());
	}

	@Test
	public void aHeldKeysTypedRepeatsFollowItsPress()
	{
		Stub plugin = new Stub();
		MapInput input = new MapInput(plugin, () -> 1280, () -> 800, at -> at);
		// Space held in the game (a dialogue), then the Filters list opened while it is held
		KeyEvent space = new KeyEvent(SOURCE, KeyEvent.KEY_PRESSED, 0, 0, KeyEvent.VK_SPACE, ' ');
		input.keyPressed(space);
		assertFalse(space.isConsumed());
		input.keyTyped(new KeyEvent(SOURCE, KeyEvent.KEY_TYPED, 0, 0, KeyEvent.VK_UNDEFINED, ' '));
		plugin.typing = true;
		KeyEvent repeat = new KeyEvent(SOURCE, KeyEvent.KEY_PRESSED, 0, 0, KeyEvent.VK_SPACE, ' ');
		input.keyPressed(repeat);
		assertFalse(repeat.isConsumed());
		KeyEvent typed = new KeyEvent(SOURCE, KeyEvent.KEY_TYPED, 0, 0, KeyEvent.VK_UNDEFINED, ' ');
		input.keyTyped(typed);
		assertEquals("the game's held key types nothing into the map", "", plugin.typed.toString());
		assertFalse(typed.isConsumed());
		input.keyReleased(key(KeyEvent.KEY_RELEASED, KeyEvent.VK_SPACE, 0));

		// a letter held while typing in the search bar, then a click beside the box while it is held
		KeyEvent a = new KeyEvent(SOURCE, KeyEvent.KEY_PRESSED, 0, 0, KeyEvent.VK_A, 'a');
		input.keyPressed(a);
		assertTrue(a.isConsumed());
		input.keyTyped(new KeyEvent(SOURCE, KeyEvent.KEY_TYPED, 0, 0, KeyEvent.VK_UNDEFINED, 'a'));
		assertEquals("a", plugin.typed.toString());
		plugin.typing = false;
		KeyEvent aRepeat = new KeyEvent(SOURCE, KeyEvent.KEY_PRESSED, 0, 0, KeyEvent.VK_A, 'a');
		input.keyPressed(aRepeat);
		assertTrue(aRepeat.isConsumed());
		KeyEvent aTyped = new KeyEvent(SOURCE, KeyEvent.KEY_TYPED, 0, 0, KeyEvent.VK_UNDEFINED, 'a');
		input.keyTyped(aTyped);
		assertTrue("the typed event of a press the map took is the map's", aTyped.isConsumed());
		assertEquals("a", plugin.typed.toString());
	}

	static MouseEvent pressWith(int x, int y, int button, int modifiers)
	{
		return new MouseEvent(SOURCE, MouseEvent.MOUSE_PRESSED, 0, modifiers, x, y, 1, false, button);
	}

	static MouseEvent releaseWith(int x, int y, int button)
	{
		return new MouseEvent(SOURCE, MouseEvent.MOUSE_RELEASED, 0, 0, x, y, 1, false, button);
	}

	@Test
	public void aButtonPressedOnTheGameWhileAnotherHoldsTheMapKeepsItsOwnRelease()
	{
		Stub plugin = new Stub();
		MapInput input = new MapInput(plugin, () -> 1280, () -> 800, at -> at);
		// the left button drags the map; the right button clicks an inventory item beside the box meanwhile: the
		// right release is the game's, the left one the map's, whichever comes first
		assertTrue(input.mousePressed(pressWith(400, 300, MouseEvent.BUTTON1, MouseEvent.BUTTON1_DOWN_MASK)).isConsumed());
		MouseEvent rightPress = pressWith(10, 10, MouseEvent.BUTTON3, MouseEvent.BUTTON1_DOWN_MASK | MouseEvent.BUTTON3_DOWN_MASK);
		input.mousePressed(rightPress);
		assertFalse(rightPress.isConsumed());
		MouseEvent rightRelease = releaseWith(10, 10, MouseEvent.BUTTON3);
		input.mouseReleased(rightRelease);
		assertFalse("the game had the press, it gets the release", rightRelease.isConsumed());
		// let go after a drag (farther than a click's wobble), so no click is made of it
		MouseEvent leftRelease = releaseWith(440, 340, MouseEvent.BUTTON1);
		input.mouseReleased(leftRelease);
		assertTrue(leftRelease.isConsumed());

		// the frame dragged with the left button is not let go of by the right button's release on the game
		assertTrue(input.mousePressed(pressWith(400, 102, MouseEvent.BUTTON1, MouseEvent.BUTTON1_DOWN_MASK)).isConsumed());
		assertTrue(plugin.box.isGrabbed());
		input.mousePressed(pressWith(10, 10, MouseEvent.BUTTON3, MouseEvent.BUTTON1_DOWN_MASK | MouseEvent.BUTTON3_DOWN_MASK));
		input.mouseReleased(releaseWith(10, 10, MouseEvent.BUTTON3));
		assertTrue("the frame stays grabbed", plugin.box.isGrabbed());
		MouseEvent frameRelease = releaseWith(400, 102, MouseEvent.BUTTON1);
		input.mouseReleased(frameRelease);
		assertTrue(frameRelease.isConsumed());
		assertFalse(plugin.box.isGrabbed());
	}

	/** A move with the left button down. */
	static MouseEvent drag(int x, int y)
	{
		return new MouseEvent(SOURCE, MouseEvent.MOUSE_DRAGGED, 0, MouseEvent.BUTTON1_DOWN_MASK, x, y, 0, false,
			MouseEvent.NOBUTTON);
	}

	@Test
	public void anotherButtonLetGoOnTheBoxKeepsTheFrameGrabbed()
	{
		// the top bar held with the left button to move the box; another button clicked meanwhile on the bar under
		// the pointer, or on the map: the box froze where it was, the left button still down
		int[][] others = {
			{MouseEvent.BUTTON3, MouseEvent.BUTTON3_DOWN_MASK, 420, 122},
			{MouseEvent.BUTTON3, MouseEvent.BUTTON3_DOWN_MASK, 420, 320},
			{MouseEvent.BUTTON2, MouseEvent.BUTTON2_DOWN_MASK, 420, 122},
		};
		for (int[] other : others)
		{
			Stub plugin = new Stub();
			MapInput input = new MapInput(plugin, () -> 1280, () -> 800, at -> at);
			input.mousePressed(pressWith(400, 102, MouseEvent.BUTTON1, MouseEvent.BUTTON1_DOWN_MASK));
			assertTrue(plugin.box.isGrabbed());
			input.mouseDragged(drag(420, 122));
			assertEquals(new java.awt.Rectangle(120, 120, 600, 400), plugin.box.outer(1280, 800));
			input.mousePressed(pressWith(other[2], other[3], other[0], MouseEvent.BUTTON1_DOWN_MASK | other[1]));
			MouseEvent otherRelease = releaseWith(other[2], other[3], other[0]);
			input.mouseReleased(otherRelease);
			assertTrue("its press was the map's, so its release is", otherRelease.isConsumed());
			assertTrue("the frame stays grabbed", plugin.box.isGrabbed());
			assertEquals("and the box is not saved half moved", null, plugin.savedBox);
			input.mouseDragged(drag(460, 162));
			assertEquals("the box still follows the pointer", new java.awt.Rectangle(160, 160, 600, 400),
				plugin.box.outer(1280, 800));
			input.mouseReleased(releaseWith(460, 162, MouseEvent.BUTTON1));
			assertFalse("the left button lets go of it", plugin.box.isGrabbed());
			assertEquals("160,160,600,400", plugin.savedBox);
		}
	}

	@Test
	public void aKeyHeldIntoTheLoginScreenIsForgotten()
	{
		Stub plugin = new Stub();
		plugin.typing = true;
		MapInput input = new MapInput(plugin, () -> 1280, () -> 800, at -> at);
		// Shift held in the search bar when the connection drops: its release lands on the login screen, which this
		// listener is not told of, so it would have eaten the first Shift of the next session
		KeyEvent held = key(KeyEvent.KEY_PRESSED, KeyEvent.VK_SHIFT, KeyEvent.SHIFT_DOWN_MASK);
		input.keyPressed(held);
		assertTrue(held.isConsumed());
		input.forgetKeys();
		plugin.typing = false;
		plugin.open = false;
		KeyEvent pressed = key(KeyEvent.KEY_PRESSED, KeyEvent.VK_SHIFT, KeyEvent.SHIFT_DOWN_MASK);
		input.keyPressed(pressed);
		assertFalse(pressed.isConsumed());
		KeyEvent released = key(KeyEvent.KEY_RELEASED, KeyEvent.VK_SHIFT, 0);
		input.keyReleased(released);
		assertFalse(released.isConsumed());
	}

	@Test
	public void aPressWhoseReleaseWentToAnotherWindowIsForgotten()
	{
		Stub plugin = new Stub();
		MapInput input = new MapInput(plugin, () -> 1280, () -> 800, at -> at);
		// the frame grabbed, then another window takes the focus with the button down: the release goes there
		assertTrue(input.mousePressed(press(400, 102)).isConsumed());
		assertTrue(plugin.box.isGrabbed());
		input.focusLost();
		assertFalse("the frame is let go of", plugin.box.isGrabbed());
		assertTrue("and where it is, saved", plugin.savedBox != null);
		MouseEvent moved = move(10, 10);
		input.mouseMoved(moved);
		assertFalse("moves on the game are the game's again", moved.isConsumed());
		MouseEvent release = releaseWith(10, 10, MouseEvent.BUTTON1);
		input.mouseReleased(release);
		assertFalse("a release the map has no press for is the game's", release.isConsumed());
	}

	@Test
	public void onlyTheLeftButtonPicksFromTheRightClickMenu()
	{
		// the stress test, 2026-11-15: the middle button (the game's camera button) pressed on "Remove marker" ran
		// it, the press being handed to the menu before its button was looked at
		Stub plugin = new Stub();
		plugin.onMenu = true;
		MapInput input = new MapInput(plugin, () -> 1280, () -> 800, at -> at);
		MouseEvent middle = pressWith(400, 300, MouseEvent.BUTTON2, MouseEvent.BUTTON2_DOWN_MASK);
		input.mousePressed(middle);
		assertTrue("on the map: the map's, not the game's camera", middle.isConsumed());
		assertEquals("and not the menu's", 0, plugin.menuPresses);
		input.mouseReleased(releaseWith(400, 300, MouseEvent.BUTTON2));
		input.mousePressed(pressWith(400, 300, MouseEvent.BUTTON1, MouseEvent.BUTTON1_DOWN_MASK));
		assertEquals("the left button's is", 1, plugin.menuPresses);
		assertFalse("and a press on the menu drags nothing", plugin.drag);
		input.mouseReleased(releaseWith(400, 300, MouseEvent.BUTTON1));
	}

	@Test
	public void aRightClickOnTheMapDuringADragNeitherEndsTheDragNorClicks()
	{
		Stub plugin = new Stub();
		MapInput input = new MapInput(plugin, () -> 1280, () -> 800, at -> at);
		input.mousePressed(pressWith(400, 300, MouseEvent.BUTTON1, MouseEvent.BUTTON1_DOWN_MASK));
		assertTrue(plugin.drag);
		input.mousePressed(pressWith(402, 301, MouseEvent.BUTTON3, MouseEvent.BUTTON1_DOWN_MASK | MouseEvent.BUTTON3_DOWN_MASK));
		MouseEvent right = releaseWith(402, 301, MouseEvent.BUTTON3);
		input.mouseReleased(right);
		assertTrue("the right release is the map's", right.isConsumed());
		assertTrue("the left button still drags", plugin.drag);
		assertEquals("and no left click is made of the right release", 0, plugin.leftClicks);
		input.mouseReleased(releaseWith(401, 300, MouseEvent.BUTTON1));
		assertFalse(plugin.drag);
		assertEquals("the left release, close to its press, is the click", 1, plugin.leftClicks);
	}

	@Test
	public void aSecondButtonLetGoDuringASceneLoadLeavesTheDragToTheLeftButton()
	{
		// the map dragged with the left button, the right one down on the box too, and the game loads a scene (the
		// map stays open but takes no input): the right release forgot the drag without telling the painter, which
		// then showed no info box on hover and no button tips until the next click on the map
		Stub plugin = new Stub();
		MapInput input = new MapInput(plugin, () -> 1280, () -> 800, at -> at);
		input.mousePressed(pressWith(400, 300, MouseEvent.BUTTON1, MouseEvent.BUTTON1_DOWN_MASK));
		assertTrue(plugin.drag);
		input.mousePressed(pressWith(402, 301, MouseEvent.BUTTON3, MouseEvent.BUTTON1_DOWN_MASK | MouseEvent.BUTTON3_DOWN_MASK));
		plugin.loggedIn = false;
		MouseEvent right = releaseWith(402, 301, MouseEvent.BUTTON3);
		input.mouseReleased(right);
		assertTrue("the right release is the map's", right.isConsumed());
		assertTrue("the left button still drags", plugin.drag);
		plugin.loggedIn = true;
		input.mouseReleased(releaseWith(401, 300, MouseEvent.BUTTON1));
		assertFalse("the left release ends the drag for the painter too", plugin.drag);
		assertEquals("and, close to its press, is the click", 1, plugin.leftClicks);

		// both let go during the load, the right one first
		input.mousePressed(pressWith(400, 300, MouseEvent.BUTTON1, MouseEvent.BUTTON1_DOWN_MASK));
		input.mousePressed(pressWith(402, 301, MouseEvent.BUTTON3, MouseEvent.BUTTON1_DOWN_MASK | MouseEvent.BUTTON3_DOWN_MASK));
		plugin.loggedIn = false;
		input.mouseReleased(releaseWith(402, 301, MouseEvent.BUTTON3));
		MouseEvent left = releaseWith(401, 300, MouseEvent.BUTTON1);
		input.mouseReleased(left);
		assertTrue(left.isConsumed());
		assertFalse(plugin.drag);
		assertEquals("a release while the map takes no input clicks nothing", 1, plugin.leftClicks);
	}

	@Test
	public void theGameSeesThePointerLeaveItsOpenMenu()
	{
		Stub plugin = new Stub();
		MapInput input = new MapInput(plugin, () -> 1280, () -> 800, at -> at);
		MouseEvent onTheBox = move(400, 300);
		input.mouseMoved(onTheBox);
		assertTrue("over the box, moves are the map's", onTheBox.isConsumed());

		// a menu opened beside the box: the game follows the pointer onto it and closes the menu itself
		plugin.menuOpen = true;
		MouseEvent away = move(400, 300);
		input.mouseMoved(away);
		assertFalse(away.isConsumed());
		assertEquals("and draws nothing for it", 0, plugin.touches);

		// a press on the box stays the map's: the game is never handed a click under the map
		assertTrue(input.mousePressed(press(400, 300)).isConsumed());
	}

	@Test
	public void theFKeysOpenTheGamesTabsWhileTheSearchIsTypedInto()
	{
		Stub plugin = new Stub();
		plugin.typing = true;
		MapInput input = new MapInput(plugin, () -> 1280, () -> 800, at -> at);
		KeyEvent letter = key(KeyEvent.KEY_PRESSED, KeyEvent.VK_A, 0);
		input.keyPressed(letter);
		assertTrue("a letter is the search's", letter.isConsumed());
		for (int code = KeyEvent.VK_F1; code <= KeyEvent.VK_F12; code++)
		{
			KeyEvent down = key(KeyEvent.KEY_PRESSED, code, 0);
			input.keyPressed(down);
			assertFalse("F" + (code - KeyEvent.VK_F1 + 1) + " is the game's", down.isConsumed());
			KeyEvent up = key(KeyEvent.KEY_RELEASED, code, 0);
			input.keyReleased(up);
			assertFalse("and so is its release", up.isConsumed());
		}

		// Key Remapping turns 1 into F1 outside the game's chat: in the search it is still a 1
		input.keyPressed(remapped(KeyEvent.VK_1, 0, KeyEvent.VK_F1));
		assertEquals("1", plugin.typed.toString());
	}

	@Test
	public void stretchedTheMapReadsTheGamesPositionAndPassesTheEventOnAsItCame()
	{
		// the window twice the game's size: the map hears the mouse ahead of Stretched Mode (owner, 2026-11-11)
		java.awt.Dimension stretched = new java.awt.Dimension(2560, 1600);
		java.awt.Dimension real = new java.awt.Dimension(1280, 800);
		assertEquals(new java.awt.Point(500, 300), MapInput.unstretched(new java.awt.Point(1000, 600), stretched, real));
		// not stretched, or not known yet: the same point
		assertEquals(new java.awt.Point(7, 9), MapInput.unstretched(new java.awt.Point(7, 9), real, real));
		assertEquals(new java.awt.Point(7, 9), MapInput.unstretched(new java.awt.Point(7, 9), null, real));

		Stub plugin = new Stub();
		MapInput input = new MapInput(plugin, () -> 1280, () -> 800, at -> MapInput.unstretched(at, stretched, real));
		// 1000, 600 on the window is 500, 300 in the game, on the map (its box is 100-700 by 100-500)
		MouseEvent onMap = press(1000, 600);
		assertTrue(input.mousePressed(onMap) == onMap);
		assertTrue("the map's: kept from the game", onMap.isConsumed());
		assertEquals("passed on unchanged, for Stretched Mode to turn into the game's", 1000, onMap.getX());
		input.mouseReleased(releaseWith(1000, 600, MouseEvent.BUTTON1));
		// 180, 180 on the window is 90, 90 in the game: beside the box, though 180, 180 itself would be on it
		MouseEvent beside = press(180, 180);
		input.mousePressed(beside);
		assertFalse("the game's", beside.isConsumed());
		assertEquals(1, plugin.outsideClicks);
		// a move on the map is read where the game has it, and goes on as it came
		MouseEvent over = move(1000, 600);
		assertTrue(input.mouseMoved(over) == over);
		assertEquals(new java.awt.Point(500, 300), input.mouse());
		assertTrue(over.isConsumed());
		// the map closed: still where the game has the mouse (the map may open under it), and nothing is kept from
		// the game (the PR audit, 2026-11-15: no event of the map's own is made for a move it does not read)
		plugin.open = false;
		MouseEvent closed = move(1200, 700);
		assertTrue(input.mouseMoved(closed) == closed);
		assertEquals(new java.awt.Point(600, 350), input.mouse());
		assertFalse(closed.isConsumed());
		MouseEvent click = press(1000, 600);
		input.mousePressed(click);
		input.mouseReleased(releaseWith(1000, 600, MouseEvent.BUTTON1));
		assertFalse(click.isConsumed());
		assertEquals("a click is no move", new java.awt.Point(600, 350), input.mouse());
	}
}

/*
 * SPDX-License-Identifier: BSD-2-Clause
 * Copyright (c) 2026, Brettgod1355 <github.com/Brettgod1355>
 * See LICENSE for redistribution conditions and disclaimer.
 */
package com.advancedmap;

import java.awt.Component;
import java.awt.Dimension;
import java.awt.Point;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.util.HashSet;
import java.util.Set;
import java.util.function.IntSupplier;
import java.util.function.UnaryOperator;
import javax.swing.SwingUtilities;
import net.runelite.client.input.KeyListener;
import net.runelite.client.input.MouseListener;
import net.runelite.client.input.MouseWheelListener;

/**
 * Mouse and keys while the map is open over the game, in its box ({@link GameBox}): inside, drag to move, the wheel
 * to zoom about the pointer, the buttons, a click on an icon for its info box and a right click for its menu; the
 * box's frame moves and sizes it; Escape or the close button closes the map. Events inside the box are kept from the
 * game, so a click on the map never walks the player or opens the game's menu; outside it the game has the mouse.
 */
class MapInput implements MouseListener, MouseWheelListener, KeyListener
{
	/** How much one notch of the wheel zooms. */
	static final double WHEEL_STEP = 1.25;

	private final AdvancedMapPlugin plugin;
	private final IntSupplier width;
	private final IntSupplier height;
	private int lastX;
	private int lastY;
	private int pressX;
	private int pressY;
	private boolean dragging;
	/**
	 * The buttons (bit {@code 1 << button}) whose press began on the box (the map or its frame): their drags and
	 * release are the map's too; another button pressed on the game beside it meanwhile is the game's, release and all.
	 */
	private int heldButtons;
	/**
	 * The keys whose press the map took: their repeats (a held key is pressed again and again, with no release
	 * between) and their release are the map's too, whatever is typed into by then, so the game never gets a release
	 * without its press (it would keep the key as held: a camera key, Shift) or the reverse.
	 */
	private final Set<Integer> pressedHere = new HashSet<>();
	/** The keys whose press went to the game: their repeats and release are the game's, even once a box is typed into. */
	private final Set<Integer> pressedInGame = new HashSet<>();
	/** The code of the last press seen: the typed event that follows a press has no code of its own. */
	private int lastPressed = KeyEvent.VK_UNDEFINED;

	/** The window's mouse position as the game's: the same point unless Stretched Mode stretches the game. */
	private final UnaryOperator<Point> toGame;

	MapInput(AdvancedMapPlugin plugin, IntSupplier width, IntSupplier height, UnaryOperator<Point> toGame)
	{
		this.plugin = plugin;
		this.width = width;
		this.height = height;
		this.toGame = toGame;
	}

	/**
	 * A point on the stretched window where it is on the game, by Stretched Mode's own sum (RuneLite's
	 * {@code TranslateMouseListener}): the map hears the mouse ahead of it (see {@code AdvancedMapPlugin.hearMouseFirst}).
	 */
	static Point unstretched(Point at, Dimension stretched, Dimension real)
	{
		if (stretched == null || real == null || stretched.width <= 0 || stretched.height <= 0 || real.width <= 0
			|| real.height <= 0)
		{
			return at;
		}
		return new Point((int) (at.x / (stretched.width / real.getWidth())),
			(int) (at.y / (stretched.height / real.getHeight())));
	}

	/**
	 * The event where the game has it: the map reads this one, and the one it was given goes on as it came. While the
	 * map is not up and holds no button it reads nothing of an event but where the mouse is, so none is made for it
	 * (the PR audit, 2026-11-15: one for every move under Stretched Mode, map open or not).
	 */
	private MouseEvent inGame(MouseEvent e)
	{
		Point at = toGame.apply(e.getPoint());
		if (e.getID() == MouseEvent.MOUSE_MOVED || e.getID() == MouseEvent.MOUSE_DRAGGED)
		{
			mouse = at;
		}
		if (at.x == e.getX() && at.y == e.getY() || !plugin.mapTakesInput() && heldButtons == 0)
		{
			return e;
		}
		MouseEvent seen = new MouseEvent((Component) e.getSource(), e.getID(), e.getWhen(), e.getModifiersEx(), at.x,
			at.y, e.getClickCount(), e.isPopupTrigger(), e.getButton());
		if (e.isConsumed())
		{
			seen.consume();
		}
		return seen;
	}

	/** The event as it came, kept from the game and the other plugins when the map kept the one it read. */
	private static <E extends MouseEvent> E passOn(E given, MouseEvent seen)
	{
		if (seen.isConsumed())
		{
			given.consume();
		}
		return given;
	}

	/**
	 * Where the mouse is on the game view, or null when it is off it: the game is not told of moves over the box (they
	 * are the map's), so its own idea of where the mouse is would stay where it left the game.
	 */
	private volatile java.awt.Point mouse;

	java.awt.Point mouse()
	{
		return mouse;
	}

	/** True while the mouse is on the box (the map or its frame). */
	private boolean mouseOnBox()
	{
		java.awt.Point at = mouse;
		return at != null && plugin.gameBox().partAt(at.x, at.y, width.getAsInt(), height.getAsInt())
			!= GameBox.Part.OUTSIDE;
	}

	private GameBox.Part partAt(MouseEvent e)
	{
		return plugin.gameBox().partAt(e.getX(), e.getY(), width.getAsInt(), height.getAsInt());
	}

	/** Where the map is drawn on the game view: its box less the frame. */
	private java.awt.Rectangle map()
	{
		return plugin.gameBox().map(width.getAsInt(), height.getAsInt());
	}

	@Override
	public MouseEvent mousePressed(MouseEvent e)
	{
		return passOn(e, pressed(inGame(e)));
	}

	@Override
	public MouseEvent mouseDragged(MouseEvent e)
	{
		return passOn(e, dragged(inGame(e)));
	}

	@Override
	public MouseEvent mouseReleased(MouseEvent e)
	{
		return passOn(e, released(inGame(e)));
	}

	@Override
	public MouseEvent mouseClicked(MouseEvent e)
	{
		return passOn(e, swallow(inGame(e)));
	}

	@Override
	public MouseEvent mouseEntered(MouseEvent e)
	{
		return e;
	}

	@Override
	public MouseEvent mouseExited(MouseEvent e)
	{
		mouse = null;
		return e;
	}

	@Override
	public MouseEvent mouseMoved(MouseEvent e)
	{
		return passOn(e, moved(inGame(e)));
	}

	private MouseEvent pressed(MouseEvent e)
	{
		if (!plugin.mapTakesInput())
		{
			// the globe on an open clue: the one thing of the map's on the game while the map is closed
			if (SwingUtilities.isLeftMouseButton(e) && plugin.pressClueIcon(toGame.apply(e.getPoint())))
			{
				e.consume();
			}
			return e;
		}
		GameBox.Part part = partAt(e);
		if (part == GameBox.Part.OUTSIDE)
		{
			// a click in the game: the map stops taking the keys
			plugin.clickedOutside();
			return e;
		}
		// whatever the mouse or keys do on the map, it is drawn again at once; what happens on the game beside it
		// is the game's and draws nothing
		plugin.touched();
		// held even for the side buttons: their release is the map's too
		heldButtons |= 1 << e.getButton();
		e.consume();
		plugin.takeKeys();
		if (plugin.historyButton(e.getButton()))
		{
			return e;
		}
		if (part != GameBox.Part.MAP)
		{
			if (SwingUtilities.isLeftMouseButton(e))
			{
				plugin.gameBox().grab(e.getX(), e.getY(), width.getAsInt(), height.getAsInt());
			}
			return e;
		}
		java.awt.Rectangle map = map();
		int x = e.getX() - map.x;
		int y = e.getY() - map.y;
		int w = map.width;
		int h = map.height;
		if (SwingUtilities.isLeftMouseButton(e) && plugin.pressPanels(x, y, w, h, false))
		{
			return e;
		}
		if (SwingUtilities.isRightMouseButton(e))
		{
			plugin.rightClick(x, y, w, h);
			return e;
		}
		MapPainter.Button button = SwingUtilities.isLeftMouseButton(e)
			? MapPainter.buttonAt(x, y, w, h, false) : null;
		if (button != null)
		{
			plugin.pressButton(button, false, w, h);
		}
		else if (SwingUtilities.isLeftMouseButton(e) && !plugin.pressMenu(x, y, w, h))
		{
			dragging = true;
			plugin.setDragging(true);
			lastX = x;
			lastY = y;
			pressX = x;
			pressY = y;
		}
		return e;
	}

	private MouseEvent dragged(MouseEvent e)
	{
		if (!plugin.mapTakesInput() || heldButtons == 0)
		{
			return e;
		}
		plugin.touched();
		GameBox box = plugin.gameBox();
		if (box.isGrabbed())
		{
			box.dragTo(e.getX(), e.getY(), width.getAsInt(), height.getAsInt());
		}
		else if (dragging)
		{
			java.awt.Rectangle map = map();
			int x = e.getX() - map.x;
			int y = e.getY() - map.y;
			if (Math.abs(x - pressX) > AdvancedMapPlugin.CLICK_SLOP || Math.abs(y - pressY) > AdvancedMapPlugin.CLICK_SLOP)
			{
				// moved by hand: the map stops following the player (a click that wobbles does not count)
				plugin.setFollowing(false);
			}
			plugin.viewport().drag(x - lastX, y - lastY);
			lastX = x;
			lastY = y;
		}
		e.consume();
		return e;
	}

	private MouseEvent released(MouseEvent e)
	{
		// a release names its button; one that names none (never seen from AWT) lets go of all the map holds
		int bit = e.getButton() == MouseEvent.NOBUTTON ? heldButtons : 1 << e.getButton();
		boolean wasHeld = (heldButtons & bit) != 0;
		heldButtons &= ~bit;
		if (!wasHeld)
		{
			// the game had the press (beside the box, or before the map opened): its release is the game's, and
			// nothing of the map's (a frame drag with the other button) ends with it
			return e;
		}
		plugin.touched();
		// the drag of the map (and a click made of it) and of the frame are the left button's: another button let go
		// meanwhile (a right click on the map during a drag) ends none of them
		boolean left = e.getButton() == MouseEvent.BUTTON1 || e.getButton() == MouseEvent.NOBUTTON;
		boolean endsDrag = dragging && left;
		if (endsDrag)
		{
			// forgotten here and for the painter together, and by no other button's release: one let go while the
			// map takes no input (a scene loading) left the painter with a drag nothing would end
			dragging = false;
			plugin.setDragging(false);
		}
		String moved = left ? plugin.gameBox().release() : null;
		if (moved != null)
		{
			plugin.saveGameBox(moved);
		}
		// the press was the map's, so its release is too, even when the map closed between them (Escape with the
		// button down, a logout): the game never gets a release without its press
		e.consume();
		if (!endsDrag || !plugin.mapTakesInput())
		{
			return e;
		}
		java.awt.Rectangle map = map();
		int x = e.getX() - map.x;
		int y = e.getY() - map.y;
		if (Math.abs(x - pressX) <= AdvancedMapPlugin.CLICK_SLOP && Math.abs(y - pressY) <= AdvancedMapPlugin.CLICK_SLOP)
		{
			plugin.leftClick(x, y, map.width, map.height);
		}
		return e;
	}

	/**
	 * A move only moves the pointer the map draws with at its next redraw (every 50 ms): nothing is drawn at once. While
	 * the game's right-click menu is open the game sees the pointer go onto the box too: it closes its menu itself once
	 * the pointer has left it, which it never saw happen when the move stopped at the box.
	 */
	private MouseEvent moved(MouseEvent e)
	{
		if (heldButtons == 0 && plugin.gameMenuOpen())
		{
			return e;
		}
		return swallow(e);
	}

	@Override
	public MouseWheelEvent mouseWheelMoved(MouseWheelEvent e)
	{
		if (!plugin.mapTakesInput())
		{
			return e;
		}
		// where the game has the wheel (see inGame); the event itself goes on as it came
		Point at = toGame.apply(e.getPoint());
		GameBox.Part part = plugin.gameBox().partAt(at.x, at.y, width.getAsInt(), height.getAsInt());
		if (part == GameBox.Part.OUTSIDE)
		{
			// the game's own camera zoom
			return e;
		}
		java.awt.Rectangle map = map();
		int x = at.x - map.x;
		int y = at.y - map.y;
		if (part == GameBox.Part.MAP && !plugin.wheelPanels(x, y, e.getPreciseWheelRotation(), map.width, map.height,
			false))
		{
			double factor = Math.pow(WHEEL_STEP, -e.getPreciseWheelRotation());
			plugin.viewport().zoomAt(factor, x, y, map.width, map.height);
		}
		// touched once it has zoomed or scrolled (see keyTyped)
		plugin.touched();
		e.consume();
		return e;
	}

	@Override
	public void keyTyped(KeyEvent e)
	{
		if (pressedInGame.contains(lastPressed))
		{
			// typed by a key the game holds (Space held through a dialogue, then a box opened): the game's
			return;
		}
		if (plugin.mapTakesInput() && plugin.typing() && !hasShortcutKey(e))
		{
			// touched once the letter is in, as in keyPressed: a frame that fell between the two painted the last
			// letter's results and took the touch as shown
			plugin.type(e.getKeyChar());
			plugin.touched();
			e.consume();
		}
		else if (pressedHere.contains(lastPressed))
		{
			// typed by a key the map holds, now that nothing is typed into: the game had no press for it
			e.consume();
		}
	}

	@Override
	public void keyPressed(KeyEvent e)
	{
		int code = e.getKeyCode();
		lastPressed = code;
		if (pressedInGame.contains(code))
		{
			// held in the game since before a box was typed into (an arrow turning the camera): the game's still
			return;
		}
		boolean typing = plugin.mapTakesInput() && plugin.typing() && !hasShortcutKey(e);
		char remapped = typing ? remappedChar(e) : KeyEvent.CHAR_UNDEFINED;
		if (remapped != KeyEvent.CHAR_UNDEFINED)
		{
			plugin.type(remapped);
		}
		// Escape is the map's while the mouse is on its box or something of it is open or typed into; else it is the
		// game's (closing the bank beside a small map)
		else if (plugin.mapTakesInput() && code == KeyEvent.VK_ESCAPE
			&& (mouseOnBox() || plugin.typing() || plugin.sideListOpen() || plugin.selection() != null))
		{
			plugin.escape();
		}
		else if (typing && (code < KeyEvent.VK_F1 || code > KeyEvent.VK_F12))
		{
			// typing in a search box: keep the keys from the game's chat; the F-keys still open the game's tabs, as
			// they do while typing in the game's own chat
			plugin.typingKey(code);
		}
		else if (!pressedHere.contains(code))
		{
			pressedInGame.add(code);
			return;
		}
		// else a repeat of a key the map took, now that it no longer takes keys (Escape held past the close, Shift
		// held past a click beside the box): still the map's, as its release will be
		plugin.touched();
		pressedHere.add(code);
		e.consume();
	}

	@Override
	public void keyReleased(KeyEvent e)
	{
		if (pressedHere.remove(e.getKeyCode()))
		{
			plugin.touched();
			e.consume();
		}
		else
		{
			pressedInGame.remove(e.getKeyCode());
		}
	}

	/**
	 * The client lost focus: the releases of the keys and buttons held now go to another window, and the game forgets
	 * its held keys too, so nothing is owed either way. Swing thread.
	 */
	@Override
	public void focusLost()
	{
		forgetKeys();
		heldButtons = 0;
		if (dragging)
		{
			plugin.setDragging(false);
		}
		dragging = false;
		// a frame drag cut short: the box stays where it was dragged to, and is saved there
		String moved = plugin.gameBox().release();
		if (moved != null)
		{
			plugin.saveGameBox(moved);
		}
	}

	/**
	 * The login screen took the keys (RuneLite hands this listener nothing there, releases included): a key held into
	 * it is not waited for. Swing thread.
	 */
	void forgetKeys()
	{
		pressedHere.clear();
		pressedInGame.clear();
	}

	/**
	 * The character a key was pressed as when RuneLite's Key Remapping plugin, whose listener runs before this one,
	 * had turned it into a camera, F or other key: it changes the key code, drops the character and eats the typed
	 * event that follows, since the game's chat is not typed into; the extended key code still names the key, as its
	 * unshifted character (a letter follows Shift; what Shift makes of any other key depends on the layout, so that
	 * is left). {@link KeyEvent#CHAR_UNDEFINED} for a key pressed as itself, or one with no character.
	 */
	static char remappedChar(KeyEvent e)
	{
		int key = e.getExtendedKeyCode();
		if (key == e.getKeyCode() || e.getKeyChar() != KeyEvent.CHAR_UNDEFINED)
		{
			return KeyEvent.CHAR_UNDEFINED;
		}
		if (key >= KeyEvent.VK_A && key <= KeyEvent.VK_Z)
		{
			return e.isShiftDown() ? (char) key : Character.toLowerCase((char) key);
		}
		if (e.isShiftDown())
		{
			return KeyEvent.CHAR_UNDEFINED;
		}
		switch (key)
		{
			case KeyEvent.VK_0: case KeyEvent.VK_1: case KeyEvent.VK_2: case KeyEvent.VK_3: case KeyEvent.VK_4:
			case KeyEvent.VK_5: case KeyEvent.VK_6: case KeyEvent.VK_7: case KeyEvent.VK_8: case KeyEvent.VK_9:
			case KeyEvent.VK_SPACE: case KeyEvent.VK_COMMA: case KeyEvent.VK_MINUS: case KeyEvent.VK_PERIOD:
			case KeyEvent.VK_SLASH: case KeyEvent.VK_SEMICOLON: case KeyEvent.VK_EQUALS: case KeyEvent.VK_OPEN_BRACKET:
			case KeyEvent.VK_BACK_SLASH: case KeyEvent.VK_CLOSE_BRACKET:
				// these codes are their own character
				return (char) key;
			case KeyEvent.VK_BACK_QUOTE:
				return '`';
			case KeyEvent.VK_QUOTE:
				return '\'';
			// the unshifted characters of other layouts' keys
			case KeyEvent.VK_AMPERSAND:
				return '&';
			case KeyEvent.VK_ASTERISK:
				return '*';
			case KeyEvent.VK_QUOTEDBL:
				return '"';
			case KeyEvent.VK_LESS:
				return '<';
			case KeyEvent.VK_GREATER:
				return '>';
			case KeyEvent.VK_AT:
				return '@';
			case KeyEvent.VK_COLON:
				return ':';
			case KeyEvent.VK_CIRCUMFLEX:
				return '^';
			case KeyEvent.VK_DOLLAR:
				return '$';
			case KeyEvent.VK_EXCLAMATION_MARK:
				return '!';
			case KeyEvent.VK_LEFT_PARENTHESIS:
				return '(';
			case KeyEvent.VK_NUMBER_SIGN:
				return '#';
			case KeyEvent.VK_PLUS:
				return '+';
			case KeyEvent.VK_RIGHT_PARENTHESIS:
				return ')';
			case KeyEvent.VK_UNDERSCORE:
				return '_';
			default:
				// a character with no key code of its own (an accented letter) is its code's low bits
				return (key & 0xFF000000) == 0x01000000 ? (char) (key & 0xFFFF) : KeyEvent.CHAR_UNDEFINED;
		}
	}

	/**
	 * Keys held with Ctrl, Alt or Meta stay shortcuts (Ctrl+M closes the map) even while typing a search. AltGr, which
	 * Windows reports as Ctrl and Alt together, types "@" and accented letters on many keyboards: that is typing.
	 */
	static boolean hasShortcutKey(KeyEvent e)
	{
		boolean altGraph = e.isAltGraphDown() || e.isControlDown() && e.isAltDown();
		return !altGraph && (e.isControlDown() || e.isAltDown()) || e.isMetaDown();
	}

	/** Keeps an event on the box (or of a press that began there) from the game. */
	private MouseEvent swallow(MouseEvent e)
	{
		if (plugin.mapTakesInput() && (heldButtons != 0 || partAt(e) != GameBox.Part.OUTSIDE))
		{
			e.consume();
		}
		return e;
	}
}

/*
 * This library is distributed under a modified BSD license.  See the included
 * LICENSE file for details.
 */
package org.jd.gui.view.component.diff;

import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.util.Map;
import javax.swing.AbstractAction;
import javax.swing.InputMap;
import javax.swing.JComponent;
import javax.swing.KeyStroke;
import javax.swing.UIManager;

import org.fife.ui.rtextarea.RTextAreaBase;
import org.jd.gui.util.KeyBindings;
import org.jd.gui.util.KeyBindings.Binding;


/**
 * Customizable key bindings for the diff viewer. Each binding resolves its
 * {@link KeyStroke} from {@link UIManager} (accepting either a
 * {@link KeyStroke} or a string parsed by {@link KeyStroke#getKeyStroke(String)})
 * when installed and whenever Swing installs a new UI.
 */
enum DiffKeyBinding {

	FIND("find", "diffPanel.find", defaultFindKeyStroke()),
	FIND_NEXT("findNext", "diffPanel.findNext", KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0)),
	FIND_PREVIOUS("findPrevious", "diffPanel.findPrevious",
		KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, InputEvent.SHIFT_DOWN_MASK)),
	CLOSE_SEARCH("closeSearch", "diffPanel.closeSearch", KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0)),
	REGEX("regex", "diffPanel.regex", null),
	MATCH_CASE("matchCase", "diffPanel.matchCase", null),
	WHOLE_WORD("wholeWord", "diffPanel.wholeWord", null),
	WRAP("wrap", "diffPanel.wrap", null),
	HIGHLIGHT_ALL("highlightAll", "diffPanel.highlightAll", null),
	PREVIOUS_DIFFERENCE("previousDifference", "diffPanel.previousDifference", null),
	NEXT_DIFFERENCE("nextDifference", "diffPanel.nextDifference", null);

	private final String key;
	private final String actionName;
	private final KeyStroke defaultStroke;


	DiffKeyBinding(String name, String actionName, KeyStroke defaultStroke) {
		this.key = "DiffPanel." + name + "KeyStroke";
		this.actionName = actionName;
		this.defaultStroke = defaultStroke;
	}


	String actionName() {
		return actionName;
	}


	KeyStroke resolve(Map<String, String> preferences) {
		Object custom = UIManager.get(key);
		if (custom instanceof KeyStroke keyStroke) {
			return keyStroke;
		}
		if (custom instanceof String string) {
			KeyStroke parsed = KeyStroke.getKeyStroke(string);
			if (parsed != null) {
				return parsed;
			}
		}
		Binding binding = switch (this) {
			case FIND -> Binding.FIND;
			case FIND_NEXT -> Binding.FIND_NEXT;
			case FIND_PREVIOUS -> Binding.FIND_PREVIOUS;
			case REGEX -> Binding.FIND_REGEX;
			case MATCH_CASE -> Binding.FIND_MATCH_CASE;
			case WHOLE_WORD -> Binding.FIND_WHOLE_WORD;
			case WRAP -> Binding.FIND_WRAP_AROUND;
			case HIGHLIGHT_ALL -> Binding.FIND_HIGHLIGHT;
			default -> null;
		};
		return binding == null ? defaultStroke : KeyBindings.getConfiguredKeyStroke(preferences, binding);
	}


	void bind(JComponent component, Runnable action) {
		bind(component, JComponent.WHEN_FOCUSED, action);
	}


	void bind(JComponent component, int condition, Runnable action) {
		component.getActionMap().put(actionName, new AbstractAction() {
			@Override
			public void actionPerformed(ActionEvent e) {
				action.run();
			}
		});
		refresh(component, condition);
	}


	void refresh(JComponent component, int condition) {
		refresh(component, condition, Map.of());
	}


	void refresh(JComponent component, int condition, Map<String, String> preferences) {
		InputMap map = component.getInputMap(condition);
		KeyStroke[] keys = map.keys();
		if (keys != null) {
			for (KeyStroke existing : keys) {
				if (actionName.equals(map.get(existing))) {
					map.remove(existing);
				}
			}
		}
		KeyStroke stroke = resolve(preferences);
		if (stroke != null) {
			map.put(stroke, actionName);
		}
	}


	private static KeyStroke defaultFindKeyStroke() {
		int menu = RTextAreaBase.isOSX() ? InputEvent.META_DOWN_MASK : InputEvent.CTRL_DOWN_MASK;
		return KeyStroke.getKeyStroke(KeyEvent.VK_F, menu);
	}
}

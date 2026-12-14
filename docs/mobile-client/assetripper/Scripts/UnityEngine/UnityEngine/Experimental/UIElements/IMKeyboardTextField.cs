namespace UnityEngine.Experimental.UIElements;

internal class IMKeyboardTextField : IMTextField
{
	private bool m_Changed;

	public override bool OnGUI(Event evt)
	{
		SyncTextEditor();
		m_Changed = false;
		bool flag = false;
		switch (evt.type)
		{
		case EventType.MouseDown:
			flag = DoMouseDown(new MouseEventArgs(evt.mousePosition, evt.clickCount, evt.modifiers));
			break;
		case EventType.MouseDrag:
			flag = DoMouseDrag(new MouseEventArgs(evt.mousePosition, evt.clickCount, evt.modifiers));
			break;
		case EventType.MouseUp:
			flag = DoMouseUp(new MouseEventArgs(evt.mousePosition, evt.clickCount, evt.modifiers));
			break;
		case EventType.KeyDown:
			flag = DoKeyDown(new KeyboardEventArgs(evt.character, evt.keyCode, evt.modifiers));
			break;
		case EventType.Repaint:
			DoRepaint(new StylePainter(evt.mousePosition));
			break;
		}
		if (flag)
		{
			evt.Use();
		}
		if (GUIUtility.keyboardControl == base.id)
		{
			GUIUtility.textFieldInput = true;
		}
		if (m_Changed)
		{
			GUI.changed = true;
			base.text = base.editor.text;
			if (base.maxLength >= 0 && base.text.Length > base.maxLength)
			{
				base.text = base.text.Substring(0, base.maxLength);
			}
			evt.Use();
		}
		base.editor.UpdateScrollOffsetIfNeeded(evt);
		return flag;
	}

	internal override void DoRepaint(IStylePainter args)
	{
		if (GUIUtility.keyboardControl != base.id)
		{
			base.style.Draw(base.position, GUIContent.Temp(base.text), base.id, on: false);
		}
		else
		{
			base.editor.DrawCursor(base.text);
		}
	}

	protected override bool DoMouseDown(MouseEventArgs args)
	{
		if (base.position.Contains(args.mousePosition))
		{
			GUIUtility.hotControl = base.id;
			GUIUtility.keyboardControl = base.id;
			base.editor.m_HasFocus = true;
			base.editor.MoveCursorToPosition(args.mousePosition);
			if (args.clickCount == 2 && GUI.skin.settings.doubleClickSelectsWord)
			{
				base.editor.SelectCurrentWord();
				base.editor.DblClickSnap(UnityEngine.TextEditor.DblClickSnapping.WORDS);
				base.editor.MouseDragSelectsWholeWords(on: true);
			}
			else if (args.clickCount == 3 && GUI.skin.settings.tripleClickSelectsLine)
			{
				base.editor.SelectCurrentParagraph();
				base.editor.MouseDragSelectsWholeWords(on: true);
				base.editor.DblClickSnap(UnityEngine.TextEditor.DblClickSnapping.PARAGRAPHS);
			}
			return true;
		}
		return false;
	}

	protected override bool DoMouseUp(MouseEventArgs args)
	{
		if (GUIUtility.hotControl == base.id)
		{
			base.editor.MouseDragSelectsWholeWords(on: false);
			GUIUtility.hotControl = 0;
			return true;
		}
		return false;
	}

	protected override bool DoMouseDrag(MouseEventArgs args)
	{
		if (GUIUtility.hotControl == base.id)
		{
			if (args.shift)
			{
				base.editor.MoveCursorToPosition(args.mousePosition);
			}
			else
			{
				base.editor.SelectToPosition(args.mousePosition);
			}
			return true;
		}
		return false;
	}

	protected override bool DoKeyDown(KeyboardEventArgs args)
	{
		if (GUIUtility.keyboardControl != base.id)
		{
			return false;
		}
		if (base.editor.HandleKeyEvent(args.ToEvent()))
		{
			m_Changed = true;
			base.text = base.editor.text;
			return true;
		}
		if (args.keyCode == KeyCode.Tab || args.character == '\t')
		{
			return false;
		}
		char character = args.character;
		if (character == '\n' && !base.multiline && !args.alt)
		{
			return false;
		}
		Font font = base.style.font;
		if (font == null)
		{
			font = GUI.skin.font;
		}
		if (!font.HasCharacter(character))
		{
			switch (character)
			{
			case '\n':
				break;
			case '\0':
				if (Input.compositionString.Length > 0)
				{
					base.editor.ReplaceSelection("");
					m_Changed = true;
				}
				return true;
			default:
				return false;
			}
		}
		base.editor.Insert(character);
		m_Changed = true;
		return character == '\n';
	}
}

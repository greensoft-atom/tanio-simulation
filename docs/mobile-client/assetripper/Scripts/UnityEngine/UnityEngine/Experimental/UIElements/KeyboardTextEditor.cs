using System;

namespace UnityEngine.Experimental.UIElements;

internal class KeyboardTextEditor(TextField textField) : TextEditor(textField)
{
	internal bool m_Changed;

	private bool m_Dragged;

	private bool m_DragToPosition = true;

	private bool m_PostPoneMove;

	private bool m_SelectAllOnMouseUp = true;

	private string m_PreDrawCursorText;

	public override EventPropagation HandleEvent(Event evt, VisualElement finalTarget)
	{
		SyncTextEditor();
		m_Changed = false;
		EventPropagation result = EventPropagation.Continue;
		switch (evt.type)
		{
		case EventType.MouseDown:
			result = DoMouseDown(evt);
			break;
		case EventType.MouseDrag:
			result = DoMouseDrag(evt);
			break;
		case EventType.MouseUp:
			result = DoMouseUp(evt);
			break;
		case EventType.KeyDown:
			result = DoKeyDown(evt);
			break;
		case EventType.ExecuteCommand:
			result = DoExecuteCommand(evt);
			break;
		case EventType.ValidateCommand:
			result = DoValidateCommand(evt);
			break;
		}
		if (m_Changed)
		{
			if (base.maxLength >= 0 && base.text != null && base.text.Length > base.maxLength)
			{
				base.text = base.text.Substring(0, base.maxLength);
			}
			base.textField.text = base.text;
			result = EventPropagation.Stop;
		}
		UpdateScrollOffset();
		return result;
	}

	private EventPropagation DoMouseDown(Event evt)
	{
		this.TakeCapture();
		if (!m_HasFocus)
		{
			m_HasFocus = true;
			MoveCursorToPosition_Internal(evt.mousePosition, evt.shift);
			return EventPropagation.Stop;
		}
		if (evt.clickCount == 2 && base.doubleClickSelectsWord)
		{
			SelectCurrentWord();
			DblClickSnap(DblClickSnapping.WORDS);
			MouseDragSelectsWholeWords(on: true);
			m_DragToPosition = false;
		}
		else if (evt.clickCount == 3 && base.tripleClickSelectsLine)
		{
			SelectCurrentParagraph();
			MouseDragSelectsWholeWords(on: true);
			DblClickSnap(DblClickSnapping.PARAGRAPHS);
			m_DragToPosition = false;
		}
		else
		{
			MoveCursorToPosition_Internal(evt.mousePosition, evt.shift);
			m_SelectAllOnMouseUp = false;
		}
		return EventPropagation.Stop;
	}

	private EventPropagation DoMouseUp(Event evt)
	{
		if (!this.HasCapture())
		{
			return EventPropagation.Continue;
		}
		if (m_Dragged && m_DragToPosition)
		{
			MoveSelectionToAltCursor();
		}
		else if (m_PostPoneMove)
		{
			MoveCursorToPosition_Internal(evt.mousePosition, evt.shift);
		}
		else if (m_SelectAllOnMouseUp)
		{
			m_SelectAllOnMouseUp = false;
		}
		MouseDragSelectsWholeWords(on: false);
		this.ReleaseCapture();
		m_DragToPosition = true;
		m_Dragged = false;
		m_PostPoneMove = false;
		return EventPropagation.Stop;
	}

	private EventPropagation DoMouseDrag(Event evt)
	{
		if (!this.HasCapture())
		{
			return EventPropagation.Continue;
		}
		if (!evt.shift && base.hasSelection && m_DragToPosition)
		{
			MoveAltCursorToPosition(Event.current.mousePosition);
		}
		else
		{
			if (evt.shift)
			{
				MoveCursorToPosition_Internal(evt.mousePosition, evt.shift);
			}
			else
			{
				SelectToPosition(evt.mousePosition);
			}
			m_DragToPosition = false;
			m_SelectAllOnMouseUp = !base.hasSelection;
		}
		m_Dragged = true;
		return EventPropagation.Stop;
	}

	private EventPropagation DoKeyDown(Event evt)
	{
		if (!base.textField.hasFocus)
		{
			return EventPropagation.Continue;
		}
		if (HandleKeyEvent(evt))
		{
			m_Changed = true;
			base.textField.text = base.text;
			return EventPropagation.Stop;
		}
		if (evt.keyCode == KeyCode.Tab || evt.character == '\t')
		{
			return EventPropagation.Continue;
		}
		char character = evt.character;
		if (character == '\n' && !multiline && !evt.alt)
		{
			return EventPropagation.Continue;
		}
		if (!(base.textField.font != null) || !base.textField.font.HasCharacter(character))
		{
			switch (character)
			{
			case '\n':
				break;
			case '\0':
				if (!string.IsNullOrEmpty(Input.compositionString))
				{
					ReplaceSelection("");
					m_Changed = true;
				}
				return EventPropagation.Stop;
			default:
				return EventPropagation.Continue;
			}
		}
		Insert(character);
		m_Changed = true;
		return EventPropagation.Continue;
	}

	private EventPropagation DoValidateCommand(Event evt)
	{
		if (!base.textField.hasFocus)
		{
			return EventPropagation.Continue;
		}
		switch (evt.commandName)
		{
		case "Cut":
		case "Copy":
			if (!base.hasSelection)
			{
				return EventPropagation.Continue;
			}
			break;
		case "Paste":
			if (!CanPaste())
			{
				return EventPropagation.Continue;
			}
			break;
		}
		return EventPropagation.Stop;
	}

	private EventPropagation DoExecuteCommand(Event evt)
	{
		bool flag = false;
		string text = base.text;
		if (!base.textField.hasFocus)
		{
			return EventPropagation.Continue;
		}
		switch (evt.commandName)
		{
		case "OnLostFocus":
			return EventPropagation.Stop;
		case "Cut":
			Cut();
			flag = true;
			break;
		case "Copy":
			Copy();
			return EventPropagation.Stop;
		case "Paste":
			Paste();
			flag = true;
			break;
		case "SelectAll":
			SelectAll();
			return EventPropagation.Stop;
		case "Delete":
			if (SystemInfo.operatingSystemFamily == OperatingSystemFamily.MacOSX)
			{
				Delete();
			}
			else
			{
				Cut();
			}
			flag = true;
			break;
		}
		if (flag)
		{
			if (text != base.text)
			{
				m_Changed = true;
			}
			return EventPropagation.Stop;
		}
		return EventPropagation.Continue;
	}

	public void PreDrawCursor(string newText)
	{
		SyncTextEditor();
		m_PreDrawCursorText = base.text;
		int num = base.cursorIndex;
		if (!string.IsNullOrEmpty(Input.compositionString))
		{
			base.text = newText.Substring(0, base.cursorIndex) + Input.compositionString + newText.Substring(base.selectIndex);
			num += Input.compositionString.Length;
		}
		else
		{
			base.text = newText;
		}
		if (base.maxLength >= 0 && base.text != null && base.text.Length > base.maxLength)
		{
			base.text = base.text.Substring(0, base.maxLength);
			num = Math.Min(num, base.maxLength - 1);
		}
		graphicalCursorPos = style.GetCursorPixelPosition(localPosition, new GUIContent(base.text), num);
	}

	public void PostDrawCursor()
	{
		base.text = m_PreDrawCursorText;
	}
}

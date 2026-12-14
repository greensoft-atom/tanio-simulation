namespace UnityEngine.Experimental.UIElements;

internal class TouchScreenTextEditor : TextEditor
{
	private string m_SecureText;

	public string secureText
	{
		get
		{
			return m_SecureText;
		}
		set
		{
			string text = value ?? string.Empty;
			if (text != m_SecureText)
			{
				m_SecureText = text;
			}
		}
	}

	public TouchScreenTextEditor(TextField textField)
		: base(textField)
	{
		secureText = string.Empty;
	}

	public override EventPropagation HandleEvent(Event evt, VisualElement finalTarget)
	{
		SyncTextEditor();
		EventPropagation result = EventPropagation.Continue;
		if (evt.type == EventType.MouseDown)
		{
			result = DoMouseDown();
		}
		UpdateScrollOffset();
		return result;
	}

	private EventPropagation DoMouseDown()
	{
		base.textField.TakeCapture();
		keyboardOnScreen = TouchScreenKeyboard.Open(string.IsNullOrEmpty(secureText) ? base.textField.text : secureText, TouchScreenKeyboardType.Default, autocorrection: true, multiline, !string.IsNullOrEmpty(secureText));
		return EventPropagation.Stop;
	}
}

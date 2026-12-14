namespace UnityEngine.Experimental.UIElements;

internal class IMTouchScreenTextField : IMTextField
{
	private static int s_HotTextField = -1;

	private string m_SecureText;

	private char m_MaskChar;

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

	public char maskChar
	{
		get
		{
			return m_MaskChar;
		}
		set
		{
			if (m_MaskChar != value)
			{
				m_MaskChar = value;
			}
		}
	}

	public IMTouchScreenTextField()
	{
		secureText = string.Empty;
		maskChar = '\0';
	}

	public override bool OnGUI(Event evt)
	{
		SyncTextEditor();
		bool flag = false;
		switch (evt.type)
		{
		case EventType.MouseDown:
			flag = DoMouseDown(new MouseEventArgs(evt.mousePosition, evt.clickCount, evt.modifiers));
			break;
		case EventType.Repaint:
			DoRepaint(new StylePainter(evt.mousePosition));
			break;
		}
		if (flag)
		{
			evt.Use();
		}
		base.editor.UpdateScrollOffsetIfNeeded(evt);
		return flag;
	}

	protected override int DoGenerateControlID()
	{
		return GUIUtility.GetControlID("TouchScreenTextField".GetHashCode(), base.focusType, base.position);
	}

	internal override void DoRepaint(IStylePainter args)
	{
		if (base.editor.keyboardOnScreen != null)
		{
			base.text = base.editor.keyboardOnScreen.text;
			if (base.maxLength >= 0 && base.text != null && base.text.Length > base.maxLength)
			{
				base.text = base.text.Substring(0, base.maxLength);
			}
			if (base.editor.keyboardOnScreen.done)
			{
				base.editor.keyboardOnScreen = null;
				GUI.changed = true;
			}
		}
		string password = base.text;
		if (!string.IsNullOrEmpty(secureText))
		{
			base.text = GUI.PasswordFieldGetStrToShow(password, maskChar);
		}
		base.style.Draw(base.position, GUIContent.Temp(base.text), base.id, on: false);
		base.text = password;
	}

	protected override bool DoMouseDown(MouseEventArgs args)
	{
		if (base.position.Contains(args.mousePosition))
		{
			GUIUtility.hotControl = base.id;
			if (s_HotTextField != -1 && s_HotTextField != base.id)
			{
				UnityEngine.TextEditor textEditor = (UnityEngine.TextEditor)GUIUtility.GetStateObject(typeof(UnityEngine.TextEditor), s_HotTextField);
				textEditor.keyboardOnScreen = null;
			}
			s_HotTextField = base.id;
			if (GUIUtility.keyboardControl != base.id)
			{
				GUIUtility.keyboardControl = base.id;
			}
			base.editor.keyboardOnScreen = TouchScreenKeyboard.Open(string.IsNullOrEmpty(secureText) ? base.text : secureText, TouchScreenKeyboardType.Default, autocorrection: true, base.multiline, !string.IsNullOrEmpty(secureText));
			return true;
		}
		return false;
	}
}

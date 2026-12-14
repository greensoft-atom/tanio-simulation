using UnityEngine.Experimental.UIElements.StyleSheets;

namespace UnityEngine.Experimental.UIElements;

public class TextField : VisualElement
{
	private bool m_Multiline;

	private bool m_IsPasswordField;

	internal const int kMaxLengthNone = -1;

	private GUIStyle m_DrawGUIStyle;

	public bool multiline
	{
		get
		{
			return m_Multiline;
		}
		set
		{
			m_Multiline = value;
			if (!value)
			{
				base.text = base.text.Replace("\n", "");
			}
		}
	}

	public bool isPasswordField
	{
		get
		{
			return m_IsPasswordField;
		}
		set
		{
			m_IsPasswordField = value;
			if (value)
			{
				multiline = false;
			}
		}
	}

	public char maskChar { get; set; }

	public bool doubleClickSelectsWord { get; set; }

	public bool tripleClickSelectsLine { get; set; }

	public int maxLength { get; set; }

	private bool touchScreenTextField => TouchScreenKeyboard.isSupported;

	internal GUIStyle style => m_DrawGUIStyle ?? (m_DrawGUIStyle = new GUIStyle());

	public bool hasFocus => base.elementPanel != null && base.elementPanel.focusedElement == this;

	public TextEditor editor { get; protected set; }

	public TextField()
		: this(-1, multiline: false, isPasswordField: false, '\0')
	{
	}

	public TextField(int maxLength, bool multiline, bool isPasswordField, char maskChar)
	{
		this.maxLength = maxLength;
		this.multiline = multiline;
		this.isPasswordField = isPasswordField;
		this.maskChar = maskChar;
		if (touchScreenTextField)
		{
			editor = new TouchScreenTextEditor(this);
		}
		else
		{
			doubleClickSelectsWord = true;
			tripleClickSelectsLine = true;
			editor = new KeyboardTextEditor(this);
		}
		AddManipulator(editor);
	}

	public override void OnStylesResolved(ICustomStyles styles)
	{
		base.OnStylesResolved(styles);
		m_Styles.WriteToGUIStyle(style);
	}

	internal override void DoRepaint(IStylePainter painter)
	{
		if (touchScreenTextField)
		{
			TouchScreenTextEditor touchScreenTextEditor = editor as TouchScreenTextEditor;
			if (touchScreenTextEditor != null && touchScreenTextEditor.keyboardOnScreen != null)
			{
				base.text = touchScreenTextEditor.keyboardOnScreen.text;
				if (editor.maxLength >= 0 && base.text != null && base.text.Length > editor.maxLength)
				{
					base.text = base.text.Substring(0, editor.maxLength);
				}
				if (touchScreenTextEditor.keyboardOnScreen.done)
				{
					touchScreenTextEditor.keyboardOnScreen = null;
					GUI.changed = true;
				}
			}
			string t = base.text;
			if (touchScreenTextEditor != null && !string.IsNullOrEmpty(touchScreenTextEditor.secureText))
			{
				t = "".PadRight(touchScreenTextEditor.secureText.Length, maskChar);
			}
			style.Draw(base.position, GUIContent.Temp(t), 0, on: false);
		}
		else if (isPasswordField)
		{
			string text = "".PadRight(base.text.Length, maskChar);
			if (!hasFocus)
			{
				style.Draw(base.position, GUIContent.Temp(text), 0, on: false);
			}
			else
			{
				DrawCursor(text);
			}
		}
		else if (!hasFocus)
		{
			style.Draw(base.position, GUIContent.Temp(base.text), 0, on: false);
		}
		else
		{
			DrawCursor(base.text);
		}
	}

	private void DrawCursor(string newText)
	{
		if (editor is KeyboardTextEditor keyboardTextEditor)
		{
			keyboardTextEditor.PreDrawCursor(newText);
			int cursorIndex = keyboardTextEditor.cursorIndex;
			int selectIndex = keyboardTextEditor.selectIndex;
			Rect localPosition = keyboardTextEditor.localPosition;
			Vector2 scrollOffset = keyboardTextEditor.scrollOffset;
			Vector2 contentOffset = style.contentOffset;
			style.contentOffset -= scrollOffset;
			style.Internal_clipOffset = scrollOffset;
			Input.compositionCursorPos = keyboardTextEditor.graphicalCursorPos - scrollOffset + new Vector2(localPosition.x, localPosition.y + style.lineHeight);
			GUIContent content = new GUIContent(keyboardTextEditor.text);
			if (!string.IsNullOrEmpty(Input.compositionString))
			{
				style.DrawWithTextSelection(base.position, content, this.HasCapture(), hasFocus, cursorIndex, cursorIndex + Input.compositionString.Length, drawSelectionAsComposition: true);
			}
			else
			{
				style.DrawWithTextSelection(base.position, content, this.HasCapture(), hasFocus, cursorIndex, selectIndex, drawSelectionAsComposition: false);
			}
			if (keyboardTextEditor.altCursorPosition != -1)
			{
				style.DrawCursor(base.position, content, 0, keyboardTextEditor.altCursorPosition);
			}
			style.contentOffset = contentOffset;
			style.Internal_clipOffset = Vector2.zero;
			keyboardTextEditor.PostDrawCursor();
		}
	}
}

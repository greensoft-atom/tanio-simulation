namespace UnityEngine.Experimental.UIElements;

public class TextEditor : UnityEngine.TextEditor, IManipulator, IEventHandler
{
	public int maxLength { get; set; }

	public char maskChar { get; set; }

	public bool doubleClickSelectsWord { get; set; }

	public bool tripleClickSelectsLine { get; set; }

	protected TextField textField { get; set; }

	internal override Rect localPosition => new Rect(0f, 0f, base.position.width, base.position.height);

	public VisualElement target { get; set; }

	public EventPhase phaseInterest { get; set; }

	public IPanel panel
	{
		get
		{
			if (target != null)
			{
				return target.panel;
			}
			return null;
		}
	}

	protected TextEditor(TextField textField)
	{
		phaseInterest = EventPhase.BubbleUp;
		this.textField = textField;
		SyncTextEditor();
	}

	public virtual EventPropagation HandleEvent(Event evt, VisualElement finalTarget)
	{
		return EventPropagation.Continue;
	}

	public virtual void OnLostCapture()
	{
	}

	public virtual void OnLostKeyboardFocus()
	{
	}

	protected void SyncTextEditor()
	{
		string text = textField.text;
		if (maxLength >= 0 && text != null && text.Length > maxLength)
		{
			text = text.Substring(0, maxLength);
		}
		base.text = text;
		SaveBackup();
		style = textField.style;
		base.position = textField.position;
		maxLength = textField.maxLength;
		multiline = textField.multiline;
		isPasswordField = textField.isPasswordField;
		maskChar = textField.maskChar;
		doubleClickSelectsWord = textField.doubleClickSelectsWord;
		tripleClickSelectsLine = textField.tripleClickSelectsLine;
		DetectFocusChange();
	}

	internal override void OnDetectFocusChange()
	{
		if (m_HasFocus && !textField.hasFocus)
		{
			OnFocus();
		}
		if (!m_HasFocus && textField.hasFocus)
		{
			OnLostFocus();
		}
	}
}

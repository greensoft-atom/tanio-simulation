using System;

namespace UnityEngine.Experimental.UIElements;

public class Toggle : VisualElement
{
	private readonly Action clickEvent;

	public bool on
	{
		get
		{
			return (base.pseudoStates & PseudoStates.Checked) == PseudoStates.Checked;
		}
		set
		{
			if (value)
			{
				base.pseudoStates |= PseudoStates.Checked;
			}
			else
			{
				base.pseudoStates &= ~PseudoStates.Checked;
			}
		}
	}

	public Toggle(Action clickEvent)
	{
		this.clickEvent = clickEvent;
		AddManipulator(new Clickable(OnClick));
	}

	private void OnClick()
	{
		on = !on;
		if (clickEvent != null)
		{
			clickEvent();
		}
	}
}

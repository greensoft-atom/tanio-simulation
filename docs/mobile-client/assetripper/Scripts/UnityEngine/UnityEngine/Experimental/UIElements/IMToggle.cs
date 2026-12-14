namespace UnityEngine.Experimental.UIElements;

internal class IMToggle : IMElement
{
	public bool value { get; set; }

	public IMToggle()
	{
		base.focusType = FocusType.Passive;
	}

	public void ForceIdValue(int newId)
	{
		base.id = newId;
	}

	protected override int DoGenerateControlID()
	{
		return GUIUtility.GetControlID("IMToggle".GetHashCode(), base.focusType, base.position);
	}

	internal override void DoRepaint(IStylePainter args)
	{
		base.style.Draw(base.position, GUIContent.Temp(base.text), base.id, value);
	}

	protected override bool DoMouseDown(MouseEventArgs args)
	{
		if (base.position.Contains(args.mousePosition))
		{
			GUIUtility.hotControl = base.id;
			return true;
		}
		return false;
	}

	protected override bool DoMouseUp(MouseEventArgs args)
	{
		if (GUIUtility.hotControl == base.id)
		{
			GUIUtility.hotControl = 0;
			if (base.position.Contains(args.mousePosition))
			{
				GUIUtility.SetChanged(changed: true);
				value = !value;
			}
			return true;
		}
		return false;
	}

	protected override bool DoKeyDown(KeyboardEventArgs args)
	{
		if (args.character == ' ' && GUIUtility.keyboardControl == base.id)
		{
			GUIUtility.SetChanged(changed: true);
			value = !value;
			return true;
		}
		return false;
	}

	protected override bool DoMouseDrag(MouseEventArgs args)
	{
		if (GUIUtility.hotControl == base.id)
		{
			return true;
		}
		return false;
	}
}

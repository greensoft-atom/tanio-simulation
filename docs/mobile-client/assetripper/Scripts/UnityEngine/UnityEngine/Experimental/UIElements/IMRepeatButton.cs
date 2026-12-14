namespace UnityEngine.Experimental.UIElements;

internal class IMRepeatButton : IMElement
{
	public bool isPressed { get; private set; }

	public IMRepeatButton()
	{
		base.focusType = FocusType.Keyboard;
	}

	public override bool OnGUI(Event evt)
	{
		isPressed = false;
		return base.OnGUI(evt);
	}

	protected override int DoGenerateControlID()
	{
		return GUIUtility.GetControlID("IMRepeatButton".GetHashCode(), base.focusType, base.position);
	}

	internal override void DoRepaint(IStylePainter args)
	{
		base.style.Draw(base.position, GUIContent.Temp(base.text), base.id);
		if (GUIUtility.hotControl == base.id)
		{
			isPressed = base.position.Contains(args.mousePosition);
		}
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
			isPressed = base.position.Contains(args.mousePosition);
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

	protected override bool DoKeyDown(KeyboardEventArgs args)
	{
		if (args.character == ' ' && GUIUtility.keyboardControl == base.id)
		{
			GUIUtility.SetChanged(changed: true);
			isPressed = true;
			return true;
		}
		return false;
	}

	protected override bool DoKeyUp(KeyboardEventArgs args)
	{
		if (args.character == ' ' && GUIUtility.keyboardControl == base.id)
		{
			isPressed = false;
			return true;
		}
		return false;
	}
}

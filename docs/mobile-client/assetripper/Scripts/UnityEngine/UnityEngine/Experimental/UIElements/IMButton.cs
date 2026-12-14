namespace UnityEngine.Experimental.UIElements;

internal class IMButton : IMElement
{
	public bool wasPressed { get; private set; }

	public override bool OnGUI(Event evt)
	{
		wasPressed = false;
		return base.OnGUI(evt);
	}

	protected override int DoGenerateControlID()
	{
		return GUIUtility.GetControlID("IMButton".GetHashCode(), base.focusType, base.position);
	}

	internal override void DoRepaint(IStylePainter args)
	{
		base.style.Draw(base.position, GUIContent.Temp(base.text), base.id, on: false);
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

	protected override bool DoMouseMove(MouseEventArgs args)
	{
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
				wasPressed = true;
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
			wasPressed = true;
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

namespace UnityEngine.Experimental.UIElements;

public struct ManipulatorActivationFilter
{
	public MouseButton button;

	public EventModifiers modifiers;

	public bool Matches(Event evt)
	{
		return button == (MouseButton)evt.button && HasModifiers(evt);
	}

	private bool HasModifiers(Event evt)
	{
		if (((modifiers & EventModifiers.Alt) != EventModifiers.None && !evt.alt) || ((modifiers & EventModifiers.Alt) == 0 && evt.alt))
		{
			return false;
		}
		if (((modifiers & EventModifiers.Control) != EventModifiers.None && !evt.control) || ((modifiers & EventModifiers.Control) == 0 && evt.control))
		{
			return false;
		}
		if (((modifiers & EventModifiers.Shift) != EventModifiers.None && !evt.shift) || ((modifiers & EventModifiers.Shift) == 0 && evt.shift))
		{
			return false;
		}
		if (((modifiers & EventModifiers.Command) != EventModifiers.None && !evt.command) || ((modifiers & EventModifiers.Command) == 0 && evt.command))
		{
			return false;
		}
		return true;
	}
}

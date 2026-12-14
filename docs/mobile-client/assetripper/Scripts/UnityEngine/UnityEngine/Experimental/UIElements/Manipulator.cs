namespace UnityEngine.Experimental.UIElements;

public class Manipulator : IManipulator, IEventHandler
{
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

	public Manipulator()
	{
		phaseInterest = EventPhase.BubbleUp;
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
}

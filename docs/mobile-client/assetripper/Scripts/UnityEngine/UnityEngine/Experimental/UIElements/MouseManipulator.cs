using System.Collections.Generic;

namespace UnityEngine.Experimental.UIElements;

public class MouseManipulator : Manipulator
{
	private ManipulatorActivationFilter m_currentActivator;

	public List<ManipulatorActivationFilter> activators { get; private set; }

	public MouseManipulator()
	{
		activators = new List<ManipulatorActivationFilter>();
	}

	protected bool CanStartManipulation(Event evt)
	{
		foreach (ManipulatorActivationFilter activator in activators)
		{
			if (activator.Matches(evt))
			{
				m_currentActivator = activator;
				return true;
			}
		}
		return false;
	}

	protected bool CanStopManipulation(Event evt)
	{
		return evt.button == (int)m_currentActivator.button && this.HasCapture();
	}
}

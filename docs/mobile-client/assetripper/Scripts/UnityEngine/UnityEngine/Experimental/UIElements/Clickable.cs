using System;
using System.Diagnostics;
using System.Threading;

namespace UnityEngine.Experimental.UIElements;

public class Clickable : MouseManipulator
{
	[DebuggerBrowsable(DebuggerBrowsableState.Never)]
	private Action clicked__BackingField;

	private readonly long m_Delay;

	private readonly long m_Interval;

	public Vector2 lastMousePosition { get; private set; }

	public event Action clicked
	{
		add
		{
			Action action = clicked__BackingField;
			Action action2;
			do
			{
				action2 = action;
				action = Interlocked.CompareExchange(ref clicked__BackingField, (Action)Delegate.Combine(action2, value), action);
			}
			while ((object)action != action2);
		}
		remove
		{
			Action action = clicked__BackingField;
			Action action2;
			do
			{
				action2 = action;
				action = Interlocked.CompareExchange(ref clicked__BackingField, (Action)Delegate.Remove(action2, value), action);
			}
			while ((object)action != action2);
		}
	}

	public Clickable(Action handler, long delay, long interval)
		: this(handler)
	{
		m_Delay = delay;
		m_Interval = interval;
	}

	public Clickable(Action handler)
	{
		clicked__BackingField = handler;
		base.activators.Add(new ManipulatorActivationFilter
		{
			button = MouseButton.LeftMouse
		});
	}

	private void OnTimer(TimerState timerState)
	{
		if (clicked__BackingField != null && IsRepeatable())
		{
			if (base.target.ContainsPointToLocal(lastMousePosition))
			{
				clicked__BackingField();
				base.target.pseudoStates |= PseudoStates.Active;
			}
			else
			{
				base.target.pseudoStates &= ~PseudoStates.Active;
			}
		}
	}

	private bool IsRepeatable()
	{
		return m_Delay > 0 || m_Interval > 0;
	}

	public override EventPropagation HandleEvent(Event evt, VisualElement finalTarget)
	{
		switch (evt.type)
		{
		case EventType.MouseDown:
			if (!CanStartManipulation(evt))
			{
				break;
			}
			this.TakeCapture();
			lastMousePosition = evt.mousePosition;
			if (IsRepeatable())
			{
				if (clicked__BackingField != null && base.target.ContainsPointToLocal(evt.mousePosition))
				{
					clicked__BackingField();
				}
				this.Schedule(OnTimer).StartingIn(m_Delay).Every(m_Interval);
			}
			base.target.pseudoStates |= PseudoStates.Active;
			return EventPropagation.Stop;
		case EventType.MouseUp:
			if (CanStopManipulation(evt))
			{
				this.ReleaseCapture();
				if (IsRepeatable())
				{
					base.target.Unschedule(OnTimer);
				}
				else if (clicked__BackingField != null && base.target.ContainsPointToLocal(evt.mousePosition))
				{
					clicked__BackingField();
				}
				base.target.pseudoStates &= ~PseudoStates.Active;
				return EventPropagation.Stop;
			}
			break;
		case EventType.MouseDrag:
			if (this.HasCapture())
			{
				lastMousePosition = evt.mousePosition;
				return EventPropagation.Stop;
			}
			break;
		}
		return EventPropagation.Continue;
	}
}

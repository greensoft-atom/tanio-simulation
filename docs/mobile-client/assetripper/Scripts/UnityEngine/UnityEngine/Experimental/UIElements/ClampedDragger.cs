using System;
using System.Diagnostics;
using System.Threading;

namespace UnityEngine.Experimental.UIElements;

internal class ClampedDragger : Clickable
{
	[Flags]
	public enum DragDirection
	{
		None = 0,
		LowToHigh = 1,
		HighToLow = 2,
		Free = 4
	}

	[DebuggerBrowsable(DebuggerBrowsableState.Never)]
	private Action dragging__BackingField;

	public DragDirection dragDirection { get; set; }

	private Slider slider { get; set; }

	public Vector2 startMousePosition { get; private set; }

	public Vector2 delta => base.lastMousePosition - startMousePosition;

	public event Action dragging
	{
		add
		{
			Action action = dragging__BackingField;
			Action action2;
			do
			{
				action2 = action;
				action = Interlocked.CompareExchange(ref dragging__BackingField, (Action)Delegate.Combine(action2, value), action);
			}
			while ((object)action != action2);
		}
		remove
		{
			Action action = dragging__BackingField;
			Action action2;
			do
			{
				action2 = action;
				action = Interlocked.CompareExchange(ref dragging__BackingField, (Action)Delegate.Remove(action2, value), action);
			}
			while ((object)action != action2);
		}
	}

	public ClampedDragger(Slider slider, Action clickHandler, Action dragHandler)
		: base(clickHandler, 250L, 30L)
	{
		dragDirection = DragDirection.None;
		this.slider = slider;
		dragging += dragHandler;
	}

	public override EventPropagation HandleEvent(Event evt, VisualElement finalTarget)
	{
		switch (evt.type)
		{
		case EventType.MouseDown:
			if (CanStartManipulation(evt))
			{
				startMousePosition = evt.mousePosition;
				dragDirection = DragDirection.None;
				base.HandleEvent(evt, finalTarget);
				return EventPropagation.Stop;
			}
			break;
		case EventType.MouseDrag:
			if (this.HasCapture())
			{
				base.HandleEvent(evt, finalTarget);
				if (dragDirection == DragDirection.None)
				{
					dragDirection = DragDirection.Free;
				}
				if (dragDirection == DragDirection.Free && dragging__BackingField != null)
				{
					dragging__BackingField();
				}
				return EventPropagation.Stop;
			}
			break;
		case EventType.MouseUp:
			if (CanStopManipulation(evt))
			{
				return base.HandleEvent(evt, finalTarget);
			}
			break;
		}
		return EventPropagation.Continue;
	}
}

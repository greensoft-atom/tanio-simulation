using System;
using System.Diagnostics;
using System.Threading;
using UnityEngine.Experimental.UIElements.StyleEnums;

namespace UnityEngine.Experimental.UIElements;

public class Scroller : VisualContainer
{
	[DebuggerBrowsable(DebuggerBrowsableState.Never)]
	private Action<float> valueChanged__BackingField;

	public Slider slider { get; private set; }

	public ScrollerButton lowButton { get; private set; }

	public ScrollerButton highButton { get; private set; }

	public float value
	{
		get
		{
			return slider.value;
		}
		set
		{
			slider.value = value;
			if (valueChanged__BackingField != null)
			{
				valueChanged__BackingField(slider.value);
			}
			Dirty(ChangeType.Repaint);
		}
	}

	public float lowValue => slider.lowValue;

	public float highValue => slider.highValue;

	public Slider.Direction direction
	{
		get
		{
			return (base.flexDirection != FlexDirection.Row) ? Slider.Direction.Vertical : Slider.Direction.Horizontal;
		}
		set
		{
			if (value == Slider.Direction.Horizontal)
			{
				base.flexDirection = FlexDirection.Row;
				AddToClassList("horizontal");
			}
			else
			{
				base.flexDirection = FlexDirection.Column;
				AddToClassList("vertical");
			}
		}
	}

	public override bool enabled
	{
		get
		{
			return base.enabled;
		}
		set
		{
			base.enabled = value;
			PropagateEnabled(this, value);
		}
	}

	public event Action<float> valueChanged
	{
		add
		{
			Action<float> action = valueChanged__BackingField;
			Action<float> action2;
			do
			{
				action2 = action;
				action = Interlocked.CompareExchange(ref valueChanged__BackingField, (Action<float>)Delegate.Combine(action2, value), action);
			}
			while ((object)action != action2);
		}
		remove
		{
			Action<float> action = valueChanged__BackingField;
			Action<float> action2;
			do
			{
				action2 = action;
				action = Interlocked.CompareExchange(ref valueChanged__BackingField, (Action<float>)Delegate.Remove(action2, value), action);
			}
			while ((object)action != action2);
		}
	}

	public Scroller(float lowValue, float highValue, Action<float> valueChanged, Slider.Direction direction = Slider.Direction.Vertical)
	{
		base.phaseInterest = EventPhase.BubbleUp;
		this.direction = direction;
		valueChanged__BackingField = valueChanged;
		slider = new Slider(lowValue, highValue, OnSliderValueChange, direction)
		{
			name = "Slider"
		};
		AddChild(slider);
		lowButton = new ScrollerButton(ScrollPageUp, 250L, 30L)
		{
			name = "LowButton"
		};
		AddChild(lowButton);
		highButton = new ScrollerButton(ScrollPageDown, 250L, 30L)
		{
			name = "HighButton"
		};
		AddChild(highButton);
	}

	public void PropagateEnabled(VisualContainer c, bool enabled)
	{
		if (c == null)
		{
			return;
		}
		foreach (VisualElement item in c)
		{
			item.enabled = enabled;
			PropagateEnabled(item as VisualContainer, enabled);
		}
	}

	public void Adjust(float factor)
	{
		enabled = factor < 1f;
		slider.AdjustDragElement(factor);
	}

	private void OnSliderValueChange(float newValue)
	{
		value = newValue;
	}

	public void ScrollPageUp()
	{
		value -= slider.pageSize * ((!(slider.lowValue < slider.highValue)) ? (-1f) : 1f);
	}

	public void ScrollPageDown()
	{
		value += slider.pageSize * ((!(slider.lowValue < slider.highValue)) ? (-1f) : 1f);
	}
}

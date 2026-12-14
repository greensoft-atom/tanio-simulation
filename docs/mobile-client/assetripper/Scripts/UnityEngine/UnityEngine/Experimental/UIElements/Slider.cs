using System;
using System.Diagnostics;
using System.Threading;
using UnityEngine.Experimental.UIElements.StyleSheets;

namespace UnityEngine.Experimental.UIElements;

public class Slider : VisualContainer
{
	public enum Direction
	{
		Horizontal = 0,
		Vertical = 1
	}

	[DebuggerBrowsable(DebuggerBrowsableState.Never)]
	private Action<float> valueChanged__BackingField;

	private Rect m_DragElementStartPos;

	private float m_Value;

	private Direction m_Direction;

	public VisualElement dragElement { get; private set; }

	public float lowValue { get; set; }

	public float highValue { get; set; }

	public float range => highValue - lowValue;

	public float pageSize { get; set; }

	internal ClampedDragger clampedDragger { get; private set; }

	public float value
	{
		get
		{
			return m_Value;
		}
		set
		{
			float b = Mathf.Clamp(value, lowValue, highValue);
			if (!Mathf.Approximately(m_Value, b))
			{
				m_Value = b;
				UpdateDragElementPosition();
				if (valueChanged__BackingField != null)
				{
					valueChanged__BackingField(m_Value);
				}
				Dirty(ChangeType.Repaint);
			}
		}
	}

	public Direction direction
	{
		get
		{
			return m_Direction;
		}
		set
		{
			m_Direction = value;
			if (m_Direction == Direction.Horizontal)
			{
				RemoveFromClassList("vertical");
				AddToClassList("horizontal");
			}
			else
			{
				RemoveFromClassList("horizontal");
				AddToClassList("vertical");
			}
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

	public Slider(float start, float end, Action<float> valueChanged, Direction direction = Direction.Horizontal, float pageSize = 10f)
	{
		valueChanged__BackingField = valueChanged;
		this.direction = direction;
		this.pageSize = pageSize;
		lowValue = start;
		highValue = end;
		AddChild(new VisualElement
		{
			name = "TrackElement"
		});
		m_Value = lowValue;
		dragElement = new VisualElement
		{
			name = "DragElement"
		};
		AddChild(dragElement);
		clampedDragger = new ClampedDragger(this, SetSliderValueFromClick, SetSliderValueFromDrag);
		AddManipulator(clampedDragger);
	}

	private void SetSliderValueFromDrag()
	{
		if (clampedDragger.dragDirection == ClampedDragger.DragDirection.Free)
		{
			Vector2 delta = clampedDragger.delta;
			if (direction == Direction.Horizontal)
			{
				ComputeValueAndDirectionFromDrag(base.position.width, dragElement.position.width, m_DragElementStartPos.x + delta.x);
			}
			else
			{
				ComputeValueAndDirectionFromDrag(base.position.height, dragElement.position.height, m_DragElementStartPos.y + delta.y);
			}
		}
	}

	private void ComputeValueAndDirectionFromDrag(float sliderLength, float dragElementLength, float dragElementPos)
	{
		float num = sliderLength - dragElementLength;
		if (!(Mathf.Abs(num) < Mathf.Epsilon))
		{
			value = Mathf.Max(0f, Mathf.Min(dragElementPos, num)) / num * range + lowValue;
		}
	}

	private void SetSliderValueFromClick()
	{
		if (clampedDragger.dragDirection == ClampedDragger.DragDirection.Free)
		{
			return;
		}
		if (clampedDragger.dragDirection == ClampedDragger.DragDirection.None)
		{
			if (pageSize == 0f)
			{
				float x = ((direction != Direction.Horizontal) ? dragElement.position.x : (clampedDragger.startMousePosition.x - dragElement.position.width / 2f));
				float y = ((direction != Direction.Horizontal) ? (clampedDragger.startMousePosition.y - dragElement.position.height / 2f) : dragElement.position.y);
				Rect dragElementStartPos = new Rect(x, y, dragElement.position.width, dragElement.position.height);
				dragElement.position = dragElementStartPos;
				m_DragElementStartPos = dragElementStartPos;
				clampedDragger.dragDirection = ClampedDragger.DragDirection.Free;
				if (direction == Direction.Horizontal)
				{
					ComputeValueAndDirectionFromDrag(base.position.width, dragElement.position.width, m_DragElementStartPos.x);
				}
				else
				{
					ComputeValueAndDirectionFromDrag(base.position.height, dragElement.position.height, m_DragElementStartPos.y);
				}
				return;
			}
			m_DragElementStartPos = dragElement.position;
		}
		if (direction == Direction.Horizontal)
		{
			ComputeValueAndDirectionFromClick(base.position.width, dragElement.position.width, dragElement.position.x, clampedDragger.lastMousePosition.x);
		}
		else
		{
			ComputeValueAndDirectionFromClick(base.position.height, dragElement.position.height, dragElement.position.y, clampedDragger.lastMousePosition.y);
		}
	}

	private void ComputeValueAndDirectionFromClick(float sliderLength, float dragElementLength, float dragElementPos, float dragElementLastPos)
	{
		float num = sliderLength - dragElementLength;
		if (!(Mathf.Abs(num) < Mathf.Epsilon))
		{
			if (dragElementLastPos < dragElementPos && clampedDragger.dragDirection != ClampedDragger.DragDirection.LowToHigh)
			{
				clampedDragger.dragDirection = ClampedDragger.DragDirection.HighToLow;
				value = Mathf.Max(0f, Mathf.Min(dragElementPos - pageSize, num)) / num * range + lowValue;
			}
			else if (dragElementLastPos > dragElementPos + dragElementLength && clampedDragger.dragDirection != ClampedDragger.DragDirection.HighToLow)
			{
				clampedDragger.dragDirection = ClampedDragger.DragDirection.LowToHigh;
				value = Mathf.Max(0f, Mathf.Min(dragElementPos + pageSize, num)) / num * range + lowValue;
			}
		}
	}

	public void AdjustDragElement(float factor)
	{
		Rect rect;
		if (factor >= 1f)
		{
			rect = ((direction != Direction.Horizontal) ? new Rect(dragElement.position.x, dragElement.position.y, dragElement.width, 0f) : new Rect(dragElement.position.x, dragElement.position.y, 0f, dragElement.height));
		}
		else
		{
			VisualElementStyles visualElementStyles = dragElement.styles;
			rect = dragElement.position;
			if (direction == Direction.Horizontal)
			{
				float specifiedValueOrDefault = visualElementStyles.minWidth.GetSpecifiedValueOrDefault(0f);
				rect.width = Mathf.Max(base.position.width * factor, specifiedValueOrDefault);
			}
			else
			{
				float specifiedValueOrDefault2 = visualElementStyles.minHeight.GetSpecifiedValueOrDefault(0f);
				rect.height = Mathf.Max(base.position.height * factor, specifiedValueOrDefault2);
			}
		}
		dragElement.position = rect;
	}

	private void UpdateDragElementPosition()
	{
		if (base.panel != null)
		{
			float num = m_Value - lowValue;
			float num2 = dragElement.position.width;
			float num3 = dragElement.position.height;
			if (direction == Direction.Horizontal)
			{
				float num4 = base.position.width - num2;
				dragElement.position = new Rect(num / range * num4, dragElement.position.y, num2, num3);
			}
			else
			{
				float num5 = base.position.height - num3;
				dragElement.position = new Rect(dragElement.position.x, num / range * num5, num2, num3);
			}
		}
	}

	protected internal override void OnPostLayout(bool hasNewLayout)
	{
		if (hasNewLayout)
		{
			UpdateDragElementPosition();
		}
	}
}

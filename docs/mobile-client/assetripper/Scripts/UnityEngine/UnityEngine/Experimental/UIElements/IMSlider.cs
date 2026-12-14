using System;

namespace UnityEngine.Experimental.UIElements;

internal class IMSlider : IMElement
{
	private float m_PageSize;

	private float m_Start;

	private float m_End;

	private GUIStyle m_SliderStyle = GUIStyle.none;

	private GUIStyle m_ThumbStyle = GUIStyle.none;

	private bool m_Horiz;

	public float value { get; set; }

	public DateTime nextScrollStepTime { get; set; }

	private int scrollTroughSide { get; set; }

	public IMSlider()
	{
		nextScrollStepTime = DateTime.Now;
		scrollTroughSide = 0;
	}

	public void SetProperties(Rect pos, float val, float pageSize, float start, float end, GUIStyle sliderStyle, GUIStyle thumbStyle, bool horiz)
	{
		base.position = pos;
		value = val;
		m_PageSize = pageSize;
		m_Start = start;
		m_End = end;
		m_SliderStyle = sliderStyle;
		m_ThumbStyle = thumbStyle;
		m_Horiz = horiz;
	}

	public override bool OnGUI(Event evt)
	{
		if (m_SliderStyle == null || m_ThumbStyle == null)
		{
			return false;
		}
		return base.OnGUI(evt);
	}

	protected override int DoGenerateControlID()
	{
		return GUIUtility.GetControlID("IMSlider".GetHashCode(), base.focusType, base.position);
	}

	protected override bool DoMouseDown(MouseEventArgs args)
	{
		if (!base.position.Contains(args.mousePosition) || IsEmptySlider())
		{
			return false;
		}
		scrollTroughSide = 0;
		GUIUtility.hotControl = base.id;
		if (ThumbSelectionRect().Contains(args.mousePosition))
		{
			StartDraggingWithValue(Clampedvalue(), args.mousePosition);
			return true;
		}
		GUI.changed = true;
		if (SupportsPageMovements())
		{
			SliderState().isDragging = false;
			nextScrollStepTime = SystemClock.now.AddMilliseconds(250.0);
			scrollTroughSide = CurrentScrollTroughSide(args.mousePosition);
			value = PageMovementValue(args.mousePosition);
			return true;
		}
		float num = ValueForCurrentMousePosition(args.mousePosition);
		StartDraggingWithValue(num, args.mousePosition);
		value = Clamp(num);
		return true;
	}

	protected override bool DoMouseDrag(MouseEventArgs args)
	{
		if (GUIUtility.hotControl != base.id)
		{
			return false;
		}
		SliderState sliderState = SliderState();
		if (!sliderState.isDragging)
		{
			return false;
		}
		GUI.changed = true;
		float num = MousePosition(args.mousePosition) - sliderState.dragStartPos;
		float val = sliderState.dragStartValue + num / ValuesPerPixel();
		value = Clamp(val);
		return true;
	}

	protected override bool DoMouseUp(MouseEventArgs args)
	{
		if (GUIUtility.hotControl == base.id)
		{
			GUIUtility.hotControl = 0;
			return true;
		}
		return false;
	}

	internal override void DoRepaint(IStylePainter args)
	{
		m_SliderStyle.Draw(base.position, GUIContent.none, base.id);
		if (!IsEmptySlider())
		{
			m_ThumbStyle.Draw(ThumbRect(), GUIContent.none, base.id);
		}
		if (GUIUtility.hotControl != base.id || !base.position.Contains(args.mousePosition) || IsEmptySlider())
		{
			return;
		}
		if (ThumbRect().Contains(args.mousePosition))
		{
			if (scrollTroughSide != 0)
			{
				GUIUtility.hotControl = 0;
			}
			return;
		}
		GUI.InternalRepaintEditorWindow();
		if (!(SystemClock.now < nextScrollStepTime) && CurrentScrollTroughSide(args.mousePosition) == scrollTroughSide)
		{
			nextScrollStepTime = SystemClock.now.AddMilliseconds(30.0);
			if (SupportsPageMovements())
			{
				SliderState().isDragging = false;
				GUI.changed = true;
				value = PageMovementValue(args.mousePosition);
			}
			else
			{
				value = Clampedvalue();
			}
		}
	}

	private int CurrentScrollTroughSide(Vector2 mousePosition)
	{
		float num = ((!m_Horiz) ? mousePosition.y : mousePosition.x);
		float num2 = ((!m_Horiz) ? ThumbRect().y : ThumbRect().x);
		return (num > num2) ? 1 : (-1);
	}

	private bool IsEmptySlider()
	{
		return m_Start == m_End;
	}

	private bool SupportsPageMovements()
	{
		return m_PageSize != 0f && GUI.usePageScrollbars;
	}

	private float PageMovementValue(Vector2 currentMousePos)
	{
		float num = value;
		int num2 = ((!(m_Start > m_End)) ? 1 : (-1));
		num = ((!(MousePosition(currentMousePos) > PageUpMovementBound())) ? (num - m_PageSize * (float)num2 * 0.9f) : (num + m_PageSize * (float)num2 * 0.9f));
		return Clamp(num);
	}

	private float PageUpMovementBound()
	{
		if (m_Horiz)
		{
			return ThumbRect().xMax - base.position.x;
		}
		return ThumbRect().yMax - base.position.y;
	}

	private float ValueForCurrentMousePosition(Vector2 currentMousePos)
	{
		if (m_Horiz)
		{
			return (MousePosition(currentMousePos) - ThumbRect().width * 0.5f) / ValuesPerPixel() + m_Start - m_PageSize * 0.5f;
		}
		return (MousePosition(currentMousePos) - ThumbRect().height * 0.5f) / ValuesPerPixel() + m_Start - m_PageSize * 0.5f;
	}

	private float Clamp(float val)
	{
		return Mathf.Clamp(val, MinValue(), MaxValue());
	}

	private Rect ThumbSelectionRect()
	{
		return ThumbRect();
	}

	private void StartDraggingWithValue(float dragStartValue, Vector2 currentMousePos)
	{
		SliderState sliderState = SliderState();
		sliderState.dragStartPos = MousePosition(currentMousePos);
		sliderState.dragStartValue = dragStartValue;
		sliderState.isDragging = true;
	}

	private SliderState SliderState()
	{
		return (SliderState)GUIUtility.GetStateObject(typeof(SliderState), base.id);
	}

	private Rect ThumbRect()
	{
		return (!m_Horiz) ? VerticalThumbRect() : HorizontalThumbRect();
	}

	private Rect VerticalThumbRect()
	{
		float num = ValuesPerPixel();
		if (m_Start < m_End)
		{
			return new Rect(base.position.x + (float)m_SliderStyle.padding.left, (Clampedvalue() - m_Start) * num + base.position.y + (float)m_SliderStyle.padding.top, base.position.width - (float)m_SliderStyle.padding.horizontal, m_PageSize * num + ThumbSize());
		}
		return new Rect(base.position.x + (float)m_SliderStyle.padding.left, (Clampedvalue() + m_PageSize - m_Start) * num + base.position.y + (float)m_SliderStyle.padding.top, base.position.width - (float)m_SliderStyle.padding.horizontal, m_PageSize * (0f - num) + ThumbSize());
	}

	private Rect HorizontalThumbRect()
	{
		float num = ValuesPerPixel();
		if (m_Start < m_End)
		{
			return new Rect((Clampedvalue() - m_Start) * num + base.position.x + (float)m_SliderStyle.padding.left, base.position.y + (float)m_SliderStyle.padding.top, m_PageSize * num + ThumbSize(), base.position.height - (float)m_SliderStyle.padding.vertical);
		}
		return new Rect((Clampedvalue() + m_PageSize - m_Start) * num + base.position.x + (float)m_SliderStyle.padding.left, base.position.y, m_PageSize * (0f - num) + ThumbSize(), base.position.height);
	}

	private float Clampedvalue()
	{
		return Clamp(value);
	}

	private float MousePosition(Vector2 currentMousePos)
	{
		if (m_Horiz)
		{
			return currentMousePos.x - base.position.x;
		}
		return currentMousePos.y - base.position.y;
	}

	private float ValuesPerPixel()
	{
		if (m_Horiz)
		{
			return (base.position.width - (float)m_SliderStyle.padding.horizontal - ThumbSize()) / (m_End - m_Start);
		}
		return (base.position.height - (float)m_SliderStyle.padding.vertical - ThumbSize()) / (m_End - m_Start);
	}

	private float ThumbSize()
	{
		if (m_Horiz)
		{
			return (m_ThumbStyle.fixedWidth == 0f) ? ((float)m_ThumbStyle.padding.horizontal) : m_ThumbStyle.fixedWidth;
		}
		return (m_ThumbStyle.fixedHeight == 0f) ? ((float)m_ThumbStyle.padding.vertical) : m_ThumbStyle.fixedHeight;
	}

	private float MaxValue()
	{
		return Mathf.Max(m_Start, m_End) - m_PageSize;
	}

	private float MinValue()
	{
		return Mathf.Min(m_Start, m_End);
	}
}

using System;

namespace UnityEngine.Experimental.UIElements;

internal class IMScroller : IMElement
{
	private const float ScrollStepSize = 10f;

	private readonly IMSlider m_Slider;

	private readonly IMRepeatButton m_LeftButton;

	private readonly IMRepeatButton m_RightButton;

	private float m_PageSize;

	private float m_LeftValue;

	private float m_RightValue;

	public DateTime m_NextScrollStepTime = DateTime.Now;

	private static int s_ScrollControlId = 0;

	public float value { get; private set; }

	public IMScroller()
	{
		m_NextScrollStepTime = DateTime.Now;
		m_Slider = new IMSlider();
		m_LeftButton = new IMRepeatButton();
		m_RightButton = new IMRepeatButton();
	}

	public void SetProperties(Rect pos, float val, float size, float leftValue, float rightValue, GUIStyle slider, GUIStyle thumb, GUIStyle leftButton, GUIStyle rightButton, bool horiz)
	{
		base.position = pos;
		m_PageSize = size;
		m_LeftValue = leftValue;
		m_RightValue = rightValue;
		value = val;
		GetRects(horiz, base.position, leftButton, rightButton, out var sliderRect, out var minRect, out var maxRect);
		m_Slider.SetProperties(sliderRect, value, size, leftValue, rightValue, slider, thumb, horiz);
		m_LeftButton.position = minRect;
		m_LeftButton.style = leftButton;
		m_RightButton.position = maxRect;
		m_RightButton.style = rightButton;
	}

	public override void OnReuse()
	{
		base.OnReuse();
		m_Slider.OnReuse();
		m_LeftButton.OnReuse();
		m_RightButton.OnReuse();
	}

	public override bool OnGUI(Event evt)
	{
		bool flag = m_Slider.OnGUI(evt);
		value = m_Slider.value;
		bool flag2 = evt.type == EventType.MouseUp;
		flag |= m_LeftButton.OnGUI(evt);
		if (m_LeftButton.isPressed && OnScrollerButton(evt))
		{
			value -= 10f * ((!(m_LeftValue < m_RightValue)) ? (-1f) : 1f);
		}
		flag |= m_RightButton.OnGUI(evt);
		if (m_RightButton.isPressed && OnScrollerButton(evt))
		{
			value += 10f * ((!(m_LeftValue < m_RightValue)) ? (-1f) : 1f);
		}
		if (flag2 && evt.type == EventType.Used)
		{
			s_ScrollControlId = 0;
		}
		if (m_LeftValue < m_RightValue)
		{
			value = Mathf.Clamp(value, m_LeftValue, m_RightValue - m_PageSize);
		}
		else
		{
			value = Mathf.Clamp(value, m_RightValue, m_LeftValue - m_PageSize);
		}
		if (flag)
		{
			evt.Use();
		}
		m_Slider.value = value;
		return flag;
	}

	protected override int DoGenerateControlID()
	{
		m_Slider.GenerateControlID();
		m_LeftButton.GenerateControlID();
		m_RightButton.GenerateControlID();
		return GUIUtility.GetControlID("IMScroller".GetHashCode(), base.focusType, base.position);
	}

	private void GetRects(bool horiz, Rect pos, GUIStyle leftButton, GUIStyle rightButton, out Rect sliderRect, out Rect minRect, out Rect maxRect)
	{
		if (horiz)
		{
			sliderRect = new Rect(pos.x + leftButton.fixedWidth, pos.y, pos.width - leftButton.fixedWidth - rightButton.fixedWidth, pos.height);
			minRect = new Rect(pos.x, pos.y, leftButton.fixedWidth, pos.height);
			maxRect = new Rect(pos.xMax - rightButton.fixedWidth, pos.y, rightButton.fixedWidth, pos.height);
		}
		else
		{
			sliderRect = new Rect(pos.x, pos.y + leftButton.fixedHeight, pos.width, pos.height - leftButton.fixedHeight - rightButton.fixedHeight);
			minRect = new Rect(pos.x, pos.y, pos.width, leftButton.fixedHeight);
			maxRect = new Rect(pos.x, pos.yMax - rightButton.fixedHeight, pos.width, rightButton.fixedHeight);
		}
	}

	private bool OnScrollerButton(Event evt)
	{
		bool flag = s_ScrollControlId != m_Slider.id;
		s_ScrollControlId = m_Slider.id;
		bool result = false;
		if (flag)
		{
			result = true;
			m_NextScrollStepTime = DateTime.Now.AddMilliseconds(250.0);
		}
		else if (DateTime.Now >= m_NextScrollStepTime)
		{
			result = true;
			m_NextScrollStepTime = DateTime.Now.AddMilliseconds(30.0);
		}
		if (evt.type == EventType.Repaint)
		{
			GUI.InternalRepaintEditorWindow();
		}
		return result;
	}
}

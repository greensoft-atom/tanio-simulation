namespace UnityEngine.Experimental.UIElements;

internal class IMButtonGrid : IMElement
{
	private GUIContent[] s_EmptyContents = new GUIContent[0];

	private GUIContent[] m_Contents;

	private GUIStyle m_FirstStyle = GUIStyle.none;

	private GUIStyle m_MidStyle = GUIStyle.none;

	private GUIStyle m_LastStyle = GUIStyle.none;

	public GUIContent[] contents
	{
		get
		{
			return m_Contents;
		}
		set
		{
			m_Contents = value ?? s_EmptyContents;
		}
	}

	public int xCount { get; set; }

	public int selected { get; set; }

	public GUIStyle firstStyle
	{
		get
		{
			return m_FirstStyle;
		}
		set
		{
			m_FirstStyle = value ?? GUIStyle.none;
		}
	}

	public GUIStyle midStyle
	{
		get
		{
			return m_MidStyle;
		}
		set
		{
			m_MidStyle = value ?? GUIStyle.none;
		}
	}

	public GUIStyle lastStyle
	{
		get
		{
			return m_LastStyle;
		}
		set
		{
			m_LastStyle = value ?? GUIStyle.none;
		}
	}

	protected override int DoGenerateControlID()
	{
		return GUIUtility.GetControlID("IMButtonGrid".GetHashCode(), base.focusType, base.position);
	}

	protected override bool DoMouseDown(MouseEventArgs args)
	{
		if (base.position.Contains(args.mousePosition) && ComputeElemDimensions(out var count, out var elemWidth, out var elemHeight))
		{
			Rect[] buttonRects = CalcMouseRects(base.position, count, xCount, elemWidth, elemHeight, base.style, firstStyle, midStyle, lastStyle, addBorders: false);
			if (GetButtonGridMouseSelection(buttonRects, args.mousePosition, findNearest: true) != -1)
			{
				GUIUtility.hotControl = base.id;
				return true;
			}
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

	protected override bool DoMouseUp(MouseEventArgs args)
	{
		if (GUIUtility.hotControl == base.id && ComputeElemDimensions(out var count, out var elemWidth, out var elemHeight))
		{
			GUIUtility.hotControl = 0;
			Rect[] buttonRects = CalcMouseRects(base.position, count, xCount, elemWidth, elemHeight, base.style, firstStyle, midStyle, lastStyle, addBorders: false);
			int buttonGridMouseSelection = GetButtonGridMouseSelection(buttonRects, args.mousePosition, findNearest: true);
			GUI.changed = true;
			selected = buttonGridMouseSelection;
			return true;
		}
		return false;
	}

	internal override void DoRepaint(IStylePainter args)
	{
		if (!ComputeElemDimensions(out var count, out var elemWidth, out var elemHeight))
		{
			return;
		}
		GUIStyle gUIStyle = GUIStyle.none;
		GUIClip.Internal_Push(base.position, Vector2.zero, Vector2.zero, resetOffset: false);
		Rect rect = new Rect(0f, 0f, base.position.width, base.position.height);
		Rect[] array = CalcMouseRects(rect, count, xCount, elemWidth, elemHeight, base.style, firstStyle, midStyle, lastStyle, addBorders: false);
		Vector2 mousePos = args.mousePosition - base.position.position;
		int buttonGridMouseSelection = GetButtonGridMouseSelection(array, mousePos, base.id == GUIUtility.hotControl);
		bool flag = rect.Contains(args.mousePosition);
		GUIUtility.mouseUsed |= flag;
		for (int i = 0; i < count; i++)
		{
			GUIStyle gUIStyle2 = ((i == 0) ? firstStyle : midStyle);
			if (i == count - 1)
			{
				gUIStyle2 = lastStyle;
			}
			if (count == 1)
			{
				gUIStyle2 = base.style;
			}
			if (i != selected)
			{
				gUIStyle2.Draw(array[i], contents[i], i == buttonGridMouseSelection && (enabled || base.id == GUIUtility.hotControl) && (base.id == GUIUtility.hotControl || GUIUtility.hotControl == 0), base.id == GUIUtility.hotControl && enabled, on: false, hasKeyboardFocus: false);
			}
			else
			{
				gUIStyle = gUIStyle2;
			}
		}
		if (selected < count && selected > -1)
		{
			gUIStyle.Draw(array[selected], contents[selected], selected == buttonGridMouseSelection && (enabled || base.id == GUIUtility.hotControl) && (base.id == GUIUtility.hotControl || GUIUtility.hotControl == 0), base.id == GUIUtility.hotControl, on: true, hasKeyboardFocus: false);
		}
		if (buttonGridMouseSelection >= 0)
		{
			GUI.tooltip = contents[buttonGridMouseSelection].tooltip;
		}
		GUIClip.Internal_Pop();
	}

	private static Rect[] CalcMouseRects(Rect position, int count, int xCount, float elemWidth, float elemHeight, GUIStyle style, GUIStyle firstStyle, GUIStyle midStyle, GUIStyle lastStyle, bool addBorders)
	{
		int num = 0;
		float num2 = position.xMin;
		float num3 = position.yMin;
		GUIStyle gUIStyle = style;
		Rect[] array = new Rect[count];
		if (count > 1)
		{
			gUIStyle = firstStyle;
		}
		for (int i = 0; i < count; i++)
		{
			if (!addBorders)
			{
				ref Rect reference = ref array[i];
				reference = new Rect(num2, num3, elemWidth, elemHeight);
			}
			else
			{
				ref Rect reference2 = ref array[i];
				reference2 = gUIStyle.margin.Add(new Rect(num2, num3, elemWidth, elemHeight));
			}
			array[i].width = Mathf.Round(array[i].xMax) - Mathf.Round(array[i].x);
			array[i].x = Mathf.Round(array[i].x);
			GUIStyle gUIStyle2 = midStyle;
			if (i == count - 2)
			{
				gUIStyle2 = lastStyle;
			}
			num2 += elemWidth + (float)Mathf.Max(gUIStyle.margin.right, gUIStyle2.margin.left);
			num++;
			if (num >= xCount)
			{
				num = 0;
				num3 += elemHeight + (float)Mathf.Max(style.margin.top, style.margin.bottom);
				num2 = position.xMin;
			}
		}
		return array;
	}

	private int GetButtonGridMouseSelection(Rect[] buttonRects, Vector2 mousePos, bool findNearest)
	{
		for (int i = 0; i < buttonRects.Length; i++)
		{
			if (buttonRects[i].Contains(mousePos))
			{
				return i;
			}
		}
		if (!findNearest)
		{
			return -1;
		}
		float num = float.MaxValue;
		int result = -1;
		for (int j = 0; j < buttonRects.Length; j++)
		{
			Rect rect = buttonRects[j];
			Vector2 vector = new Vector2(Mathf.Clamp(mousePos.x, rect.xMin, rect.xMax), Mathf.Clamp(mousePos.y, rect.yMin, rect.yMax));
			float sqrMagnitude = (mousePos - vector).sqrMagnitude;
			if (sqrMagnitude < num)
			{
				result = j;
				num = sqrMagnitude;
			}
		}
		return result;
	}

	private int CalcTotalHorizSpacing()
	{
		if (xCount < 2)
		{
			return 0;
		}
		if (xCount == 2)
		{
			return Mathf.Max(firstStyle.margin.right, lastStyle.margin.left);
		}
		int num = Mathf.Max(midStyle.margin.left, midStyle.margin.right);
		return Mathf.Max(firstStyle.margin.right, midStyle.margin.left) + Mathf.Max(midStyle.margin.right, lastStyle.margin.left) + num * (xCount - 3);
	}

	private bool ComputeElemDimensions(out int count, out float elemWidth, out float elemHeight)
	{
		count = contents.Length;
		elemWidth = 0f;
		elemHeight = 0f;
		if (count == 0)
		{
			return false;
		}
		if (xCount <= 0)
		{
			Debug.LogWarning("You are trying to create a SelectionGrid with zero or less elements to be displayed in the horizontal direction. Set xCount to a positive value.");
			return false;
		}
		int num = count / xCount;
		if (count % xCount != 0)
		{
			num++;
		}
		float num2 = CalcTotalHorizSpacing();
		float num3 = Mathf.Max(base.style.margin.top, base.style.margin.bottom) * (num - 1);
		elemWidth = (base.position.width - num2) / (float)xCount;
		elemHeight = (base.position.height - num3) / (float)num;
		if (base.style.fixedWidth != 0f)
		{
			elemWidth = base.style.fixedWidth;
		}
		if (base.style.fixedHeight != 0f)
		{
			elemHeight = base.style.fixedHeight;
		}
		return true;
	}
}

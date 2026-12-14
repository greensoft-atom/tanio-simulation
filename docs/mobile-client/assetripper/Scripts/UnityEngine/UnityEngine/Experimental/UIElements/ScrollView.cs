namespace UnityEngine.Experimental.UIElements;

public class ScrollView : VisualContainer
{
	public static readonly Vector2 kDefaultScrollerValues = new Vector2(0f, 100f);

	private Vector2 m_ScrollOffset;

	public Vector2 horizontalScrollerValues { get; set; }

	public Vector2 verticalScrollerValues { get; set; }

	public bool showHorizontal { get; set; }

	public bool showVertical { get; set; }

	public bool needsHorizontal => showHorizontal || contentView.position.width - base.position.width > 0f;

	public bool needsVertical => showVertical || contentView.position.height - base.position.height > 0f;

	public Vector2 scrollOffset
	{
		get
		{
			return m_ScrollOffset;
		}
		set
		{
			m_ScrollOffset = value;
			UpdateContentViewTransform();
		}
	}

	public VisualContainer contentView { get; private set; }

	public VisualContainer contentViewport { get; private set; }

	public Scroller horizontalScroller { get; private set; }

	public Scroller verticalScroller { get; private set; }

	public ScrollView()
		: this(kDefaultScrollerValues, kDefaultScrollerValues)
	{
	}

	public ScrollView(Vector2 horizontalScrollerValues, Vector2 verticalScrollerValues)
	{
		this.horizontalScrollerValues = horizontalScrollerValues;
		this.verticalScrollerValues = verticalScrollerValues;
		contentView = new VisualContainer
		{
			name = "ContentView"
		};
		contentViewport = new VisualContainer
		{
			name = "ContentViewport"
		};
		contentViewport.clipChildren = true;
		contentViewport.AddChild(contentView);
		AddChild(contentViewport);
		horizontalScroller = new Scroller(horizontalScrollerValues.x, horizontalScrollerValues.y, (float value) =>
		{
			scrollOffset = new Vector2(value, scrollOffset.y);
		}, Slider.Direction.Horizontal)
		{
			name = "HorizontalScroller"
		};
		AddChild(horizontalScroller);
		verticalScroller = new Scroller(verticalScrollerValues.x, verticalScrollerValues.y, (float value) =>
		{
			scrollOffset = new Vector2(scrollOffset.x, value);
		})
		{
			name = "VerticalScroller"
		};
		AddChild(verticalScroller);
	}

	private void UpdateContentViewTransform()
	{
		Vector2 vector = m_ScrollOffset;
		vector.x -= horizontalScroller.lowValue;
		vector.x /= horizontalScroller.highValue - horizontalScroller.lowValue;
		vector.y -= verticalScroller.lowValue;
		vector.y /= verticalScroller.highValue - verticalScroller.lowValue;
		float num = contentView.position.width - contentViewport.position.width;
		float num2 = contentView.position.height - contentViewport.position.height;
		Matrix4x4 matrix4x = contentView.transform;
		matrix4x.m03 = 0f - vector.x * num;
		matrix4x.m13 = 0f - vector.y * num2;
		contentView.transform = matrix4x;
		Dirty(ChangeType.Repaint);
	}

	protected internal override void OnPostLayout(bool hasNewLayout)
	{
		if (hasNewLayout)
		{
			if (contentView.position.width > Mathf.Epsilon)
			{
				horizontalScroller.Adjust(contentViewport.position.width / contentView.position.width);
			}
			if (contentView.position.height > Mathf.Epsilon)
			{
				verticalScroller.Adjust(contentViewport.position.height / contentView.position.height);
			}
			horizontalScroller.enabled = contentView.position.width - base.position.width > 0f;
			verticalScroller.enabled = contentView.position.height - base.position.height > 0f;
			horizontalScroller.visible = needsHorizontal;
			verticalScroller.visible = needsVertical;
			UpdateContentViewTransform();
		}
	}

	public override EventPropagation HandleEvent(Event evt, VisualElement finalTarget)
	{
		EventType type = evt.type;
		if (type == EventType.ScrollWheel)
		{
			if (contentView.position.height - base.position.height > 0f)
			{
				if (evt.delta.y < 0f)
				{
					verticalScroller.ScrollPageUp();
				}
				else if (evt.delta.y > 0f)
				{
					verticalScroller.ScrollPageDown();
				}
			}
			return EventPropagation.Stop;
		}
		return EventPropagation.Continue;
	}
}

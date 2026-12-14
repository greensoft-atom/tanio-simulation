namespace UnityEngine.Experimental.UIElements;

internal class IMContainer : VisualContainer, IOnGUIHandler, IRecyclable
{
	private GUIStyle m_GUIStyle;

	public Vector2 translation
	{
		get
		{
			return new Vector2(base.transform.m03, base.transform.m13);
		}
		set
		{
			m_Transform.m03 = value.x;
			m_Transform.m13 = value.y;
			Dirty(ChangeType.Repaint);
		}
	}

	public int id { get; set; }

	public bool isTrashed { get; set; }

	internal GUIStyle style
	{
		get
		{
			return m_GUIStyle;
		}
		set
		{
			m_GUIStyle = value;
		}
	}

	public IMContainer()
	{
		style = GUIStyle.none;
		base.clipChildren = true;
	}

	public virtual void OnTrash()
	{
	}

	public virtual void OnReuse()
	{
		style = GUIStyle.none;
		translation = Vector2.zero;
		base.position = new Rect(0f, 0f, 0f, 0f);
	}

	public virtual bool OnGUI(Event evt)
	{
		return false;
	}

	public virtual void GenerateControlID()
	{
		id = 0;
	}
}

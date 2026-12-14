using System;

namespace UnityEngine.Experimental.UIElements;

public class IMGUIContainer : VisualElement
{
	private struct GUIGlobals
	{
		public Matrix4x4 matrix;

		public Color color;

		public Color contentColor;

		public Color backgroundColor;

		public bool enabled;

		public bool changed;

		public int displayIndex;
	}

	private readonly Action m_OnGUIHandler;

	private GUILayoutUtility.LayoutCache m_Cache = null;

	private int newKeyboardFocusControlID = 0;

	private GUIGlobals m_GUIGlobals;

	public int executionContext { get; set; }

	internal Rect lastWorldClip { get; set; }

	private GUILayoutUtility.LayoutCache cache
	{
		get
		{
			if (m_Cache == null)
			{
				m_Cache = new GUILayoutUtility.LayoutCache();
			}
			return m_Cache;
		}
	}

	public ContextType contextType { get; set; }

	internal int GUIDepth { get; private set; }

	public IMGUIContainer(Action onGUIHandler)
	{
		m_OnGUIHandler = onGUIHandler;
		contextType = ContextType.Editor;
	}

	internal override void DoRepaint(IStylePainter painter)
	{
		base.DoRepaint(painter);
		lastWorldClip = painter.currentWorldClip;
		HandleEvent(painter.repaintEvent, this);
	}

	internal override void ChangePanel(BaseVisualElementPanel p)
	{
		if (base.elementPanel != null)
		{
			base.elementPanel.IMGUIContainersCount--;
		}
		base.ChangePanel(p);
		if (base.elementPanel != null)
		{
			base.elementPanel.IMGUIContainersCount++;
		}
	}

	private void SaveGlobals()
	{
		m_GUIGlobals.matrix = GUI.matrix;
		m_GUIGlobals.color = GUI.color;
		m_GUIGlobals.contentColor = GUI.contentColor;
		m_GUIGlobals.backgroundColor = GUI.backgroundColor;
		m_GUIGlobals.enabled = GUI.enabled;
		m_GUIGlobals.changed = GUI.changed;
		m_GUIGlobals.displayIndex = Event.current.displayIndex;
	}

	private void RestoreGlobals()
	{
		GUI.matrix = m_GUIGlobals.matrix;
		GUI.color = m_GUIGlobals.color;
		GUI.contentColor = m_GUIGlobals.contentColor;
		GUI.backgroundColor = m_GUIGlobals.backgroundColor;
		GUI.enabled = m_GUIGlobals.enabled;
		GUI.changed = m_GUIGlobals.changed;
		Event.current.displayIndex = m_GUIGlobals.displayIndex;
	}

	private bool DoOnGUI(Event evt)
	{
		if (m_OnGUIHandler == null || base.panel == null)
		{
			return false;
		}
		int num = GUIClip.Internal_GetCount();
		SaveGlobals();
		int instanceID = ((executionContext == 0) ? base.elementPanel.instanceID : executionContext);
		UIElementsUtility.BeginContainerGUI(cache, instanceID, evt, this);
		GUIDepth = GUIUtility.Internal_GetGUIDepth();
		EventType type = Event.current.type;
		bool flag = false;
		try
		{
			m_OnGUIHandler();
		}
		catch (Exception exception)
		{
			if (type != EventType.Layout)
			{
				throw;
			}
			flag = GUIUtility.IsExitGUIException(exception);
			if (!flag)
			{
				Debug.LogException(exception);
			}
		}
		int keyboardControl = GUIUtility.keyboardControl;
		if (GUIUtility.CheckForTabEvent(evt) && GUIUtility.keyboardControl != keyboardControl)
		{
			newKeyboardFocusControlID = GUIUtility.keyboardControl;
		}
		EventType type2 = Event.current.type;
		UIElementsUtility.EndContainerGUI();
		RestoreGlobals();
		if (!flag && type2 != EventType.Ignore && type2 != EventType.Used)
		{
			int num2 = GUIClip.Internal_GetCount();
			if (num2 > num)
			{
				Debug.LogError("GUI Error: You are pushing more GUIClips than you are popping. Make sure they are balanced)");
			}
			else if (num2 < num)
			{
				Debug.LogError("GUI Error: You are popping more GUIClips than you are pushing. Make sure they are balanced)");
			}
		}
		while (GUIClip.Internal_GetCount() > num)
		{
			GUIClip.Internal_Pop();
		}
		if (type2 == EventType.Used)
		{
			Dirty(ChangeType.Repaint);
			return true;
		}
		return false;
	}

	public override void OnLostKeyboardFocus()
	{
		GUIUtility.keyboardControl = 0;
	}

	public override EventPropagation HandleEvent(Event evt, VisualElement finalTarget)
	{
		if (m_OnGUIHandler == null || base.elementPanel == null || !base.elementPanel.IMGUIEventInterests.WantsEvent(evt.type))
		{
			return EventPropagation.Continue;
		}
		EventType type = evt.type;
		evt.type = EventType.Layout;
		bool flag = DoOnGUI(evt);
		evt.type = type;
		flag |= DoOnGUI(evt);
		if (newKeyboardFocusControlID > 0)
		{
			newKeyboardFocusControlID = 0;
			Event obj = new Event();
			obj.type = EventType.Layout;
			DoOnGUI(obj);
			obj.type = EventType.ExecuteCommand;
			obj.commandName = "NewKeyboardFocus";
			DoOnGUI(obj);
		}
		if (flag)
		{
			return EventPropagation.Stop;
		}
		if (evt.type == EventType.MouseUp && this.HasCapture())
		{
			GUIUtility.hotControl = 0;
		}
		if (base.elementPanel == null)
		{
			GUIUtility.ExitGUI();
		}
		return EventPropagation.Continue;
	}

	protected internal override Vector2 DoMeasure(float desiredWidth, MeasureMode widthMode, float desiredHeight, MeasureMode heightMode)
	{
		float num = float.NaN;
		float num2 = float.NaN;
		if (widthMode != MeasureMode.Exactly || heightMode != MeasureMode.Exactly)
		{
			DoOnGUI(new Event
			{
				type = EventType.Layout
			});
			num = m_Cache.topLevel.minWidth;
			num2 = m_Cache.topLevel.minHeight;
		}
		switch (widthMode)
		{
		case MeasureMode.Exactly:
			num = desiredWidth;
			break;
		case MeasureMode.AtMost:
			num = Mathf.Min(num, desiredWidth);
			break;
		}
		switch (heightMode)
		{
		case MeasureMode.Exactly:
			num2 = desiredHeight;
			break;
		case MeasureMode.AtMost:
			num2 = Mathf.Min(num2, desiredHeight);
			break;
		}
		return new Vector2(num, num2);
	}
}

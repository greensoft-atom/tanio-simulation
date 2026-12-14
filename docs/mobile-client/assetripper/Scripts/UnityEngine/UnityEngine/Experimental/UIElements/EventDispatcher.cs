#define UNITY_ASSERTIONS
using System.Collections.Generic;

namespace UnityEngine.Experimental.UIElements;

internal class EventDispatcher : IDispatcher
{
	private VisualElement m_ElementUnderMouse;

	public IEventHandler capture { get; set; }

	private VisualElement elementUnderMouse
	{
		get
		{
			return m_ElementUnderMouse;
		}
		set
		{
			if (m_ElementUnderMouse != value)
			{
				if (m_ElementUnderMouse != null)
				{
					m_ElementUnderMouse.pseudoStates &= ~PseudoStates.Hover;
				}
				m_ElementUnderMouse = value;
				if (m_ElementUnderMouse != null)
				{
					m_ElementUnderMouse.pseudoStates |= PseudoStates.Hover;
				}
			}
		}
	}

	public void ReleaseCapture(IEventHandler handler)
	{
		Debug.Assert(handler == capture, "Element releasing capture does not have capture");
		capture = null;
	}

	public void RemoveCapture()
	{
		if (capture != null)
		{
			capture.OnLostCapture();
		}
		capture = null;
	}

	public void TakeCapture(IEventHandler handler)
	{
		if (capture != handler)
		{
			if (GUIUtility.hotControl != 0)
			{
				Debug.Log("Should not be capturing when there is a hotcontrol");
				return;
			}
			RemoveCapture();
			capture = handler;
		}
	}

	public EventPropagation DispatchEvent(Event e, BaseVisualElementPanel panel)
	{
		if (e.type == EventType.Repaint)
		{
			Debug.Log("Repaint should be handled by Panel before Dispatcher");
			return EventPropagation.Continue;
		}
		bool flag = false;
		if (capture != null && capture.panel == null)
		{
			Debug.Log($"Capture has no panel, forcing removal (capture={capture} eventType={e.type})");
			RemoveCapture();
		}
		if (capture != null)
		{
			if (capture.panel.contextType != panel.contextType)
			{
				return EventPropagation.Continue;
			}
			if (capture is VisualElement ele)
			{
				e.mousePosition = ele.GlobalToBound(e.mousePosition);
			}
			else if (capture is IManipulator manipulator)
			{
				e.mousePosition = manipulator.target.GlobalToBound(e.mousePosition);
			}
			flag = true;
			if (capture.HandleEvent(e, capture as VisualElement) == EventPropagation.Stop)
			{
				return EventPropagation.Stop;
			}
		}
		if (e.isKey)
		{
			flag = true;
			if (panel.focusedElement != null)
			{
				if (PropagateEvent(panel.focusedElement, e) == EventPropagation.Stop)
				{
					return EventPropagation.Stop;
				}
			}
			else if (SendEventToIMGUIContainers(panel.visualTree, e, panel.focusedElement) == EventPropagation.Stop)
			{
				return EventPropagation.Stop;
			}
		}
		else if (e.isMouse || e.isScrollWheel || e.type == EventType.DragUpdated || e.type == EventType.DragPerform || e.type == EventType.DragExited)
		{
			if (e.type == EventType.MouseLeaveWindow)
			{
				elementUnderMouse = null;
			}
			else
			{
				elementUnderMouse = panel.Pick(e.mousePosition);
			}
			if (e.type == EventType.MouseDown && elementUnderMouse != null && elementUnderMouse.enabled)
			{
				SetFocusedElement(panel, elementUnderMouse);
			}
			if (elementUnderMouse != null)
			{
				flag = true;
				if (PropagateEvent(elementUnderMouse, e) == EventPropagation.Stop)
				{
					return EventPropagation.Stop;
				}
			}
			if (e.type == EventType.MouseEnterWindow || e.type == EventType.MouseLeaveWindow)
			{
				flag = true;
				if (SendEventToIMGUIContainers(panel.visualTree, e, null) == EventPropagation.Stop)
				{
					return EventPropagation.Stop;
				}
			}
		}
		if (e.type == EventType.ExecuteCommand || e.type == EventType.ValidateCommand)
		{
			flag = true;
			if (panel.focusedElement != null && PropagateEvent(panel.focusedElement, e) == EventPropagation.Stop)
			{
				return EventPropagation.Stop;
			}
			if (SendEventToIMGUIContainers(panel.visualTree, e, panel.focusedElement) == EventPropagation.Stop)
			{
				return EventPropagation.Stop;
			}
		}
		if (e.type == EventType.Used)
		{
			flag = true;
			if (SendEventToIMGUIContainers(panel.visualTree, e, null) == EventPropagation.Stop)
			{
				return EventPropagation.Stop;
			}
		}
		if (!flag && SendEventToIMGUIContainers(panel.visualTree, e, null) == EventPropagation.Stop)
		{
			return EventPropagation.Stop;
		}
		return EventPropagation.Continue;
	}

	private EventPropagation SendEventToIMGUIContainers(VisualElement root, Event evt, VisualElement skipElement)
	{
		if (root is IMGUIContainer iMGUIContainer && iMGUIContainer != skipElement)
		{
			if (iMGUIContainer.HandleEvent(evt, iMGUIContainer) == EventPropagation.Stop)
			{
				return EventPropagation.Stop;
			}
			return EventPropagation.Continue;
		}
		if (root is VisualContainer visualContainer)
		{
			for (int i = 0; i < visualContainer.childrenCount; i++)
			{
				if (SendEventToIMGUIContainers(visualContainer.GetChildAt(i), evt, skipElement) == EventPropagation.Stop)
				{
					return EventPropagation.Stop;
				}
			}
		}
		return EventPropagation.Continue;
	}

	private EventPropagation PropagateEvent(VisualElement target, Event evt)
	{
		List<VisualElement> list = BuildPropagationPath(target);
		Vector2 mousePosition = evt.mousePosition;
		for (int i = 0; i < list.Count; i++)
		{
			VisualElement visualElement = list[i];
			if (!visualElement.enabled)
			{
				continue;
			}
			evt.mousePosition = visualElement.GlobalToBound(mousePosition);
			List<IManipulator>.Enumerator manipulatorsInternal = visualElement.GetManipulatorsInternal();
			while (manipulatorsInternal.MoveNext())
			{
				IManipulator current = manipulatorsInternal.Current;
				if (current.phaseInterest == EventPhase.Capture && current.HandleEvent(evt, target) == EventPropagation.Stop)
				{
					return EventPropagation.Stop;
				}
			}
			if (visualElement.phaseInterest == EventPhase.Capture && visualElement.HandleEvent(evt, target) == EventPropagation.Stop)
			{
				return EventPropagation.Stop;
			}
		}
		if (target.enabled)
		{
			evt.mousePosition = target.GlobalToBound(mousePosition);
			List<IManipulator>.Enumerator manipulatorsInternal2 = target.GetManipulatorsInternal();
			while (manipulatorsInternal2.MoveNext())
			{
				IManipulator current2 = manipulatorsInternal2.Current;
				if (current2.phaseInterest == EventPhase.Capture && current2.HandleEvent(evt, target) == EventPropagation.Stop)
				{
					return EventPropagation.Stop;
				}
			}
			if (target.HandleEvent(evt, target) == EventPropagation.Stop)
			{
				return EventPropagation.Stop;
			}
			manipulatorsInternal2 = target.GetManipulatorsInternal();
			while (manipulatorsInternal2.MoveNext())
			{
				IManipulator current3 = manipulatorsInternal2.Current;
				if (current3.phaseInterest == EventPhase.BubbleUp && current3.HandleEvent(evt, target) == EventPropagation.Stop)
				{
					return EventPropagation.Stop;
				}
			}
		}
		for (int num = list.Count - 1; num >= 0; num--)
		{
			VisualElement visualElement2 = list[num];
			if (visualElement2.enabled)
			{
				evt.mousePosition = visualElement2.GlobalToBound(mousePosition);
				if (visualElement2.phaseInterest == EventPhase.BubbleUp && visualElement2.HandleEvent(evt, target) == EventPropagation.Stop)
				{
					return EventPropagation.Stop;
				}
				List<IManipulator>.Enumerator manipulatorsInternal3 = visualElement2.GetManipulatorsInternal();
				while (manipulatorsInternal3.MoveNext())
				{
					IManipulator current4 = manipulatorsInternal3.Current;
					if (current4.phaseInterest == EventPhase.BubbleUp && current4.HandleEvent(evt, target) == EventPropagation.Stop)
					{
						return EventPropagation.Stop;
					}
				}
			}
		}
		return EventPropagation.Continue;
	}

	private void SetFocusedElement(BaseVisualElementPanel panel, VisualElement element)
	{
		if (panel.focusedElement != element)
		{
			if (panel.focusedElement != null)
			{
				panel.focusedElement.pseudoStates = panel.focusedElement.pseudoStates & ~PseudoStates.Focus;
				panel.focusedElement.OnLostKeyboardFocus();
			}
			panel.focusedElement = element;
			if (element != null)
			{
				element.pseudoStates |= PseudoStates.Focus;
			}
		}
	}

	private List<VisualElement> BuildPropagationPath(VisualElement elem)
	{
		List<VisualElement> list = new List<VisualElement>();
		if (elem == null)
		{
			return list;
		}
		while (elem.parent != null)
		{
			list.Insert(0, elem.parent);
			elem = elem.parent;
		}
		return list;
	}
}

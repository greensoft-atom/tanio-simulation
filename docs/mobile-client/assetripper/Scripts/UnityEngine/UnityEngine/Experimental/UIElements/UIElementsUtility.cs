#define UNITY_ASSERTIONS
using System;
using System.Collections.Generic;

namespace UnityEngine.Experimental.UIElements;

internal class UIElementsUtility
{
	private static Stack<IMGUIContainer> s_ContainerStack;

	private static Dictionary<int, Panel> s_UIElementsCache;

	private static Event s_EventInstance;

	private static EventDispatcher s_EventDispatcher;

	internal static IDispatcher eventDispatcher
	{
		get
		{
			if (s_EventDispatcher == null)
			{
				s_EventDispatcher = new EventDispatcher();
			}
			return s_EventDispatcher;
		}
	}

	static UIElementsUtility()
	{
		s_ContainerStack = new Stack<IMGUIContainer>();
		s_UIElementsCache = new Dictionary<int, Panel>();
		s_EventInstance = new Event();
		GUIUtility.takeCapture = (Action)Delegate.Combine(GUIUtility.takeCapture, new Action(TakeCapture));
		GUIUtility.releaseCapture = (Action)Delegate.Combine(GUIUtility.releaseCapture, new Action(ReleaseCapture));
		GUIUtility.processEvent = (Func<int, IntPtr, bool>)Delegate.Combine(GUIUtility.processEvent, new Func<int, IntPtr, bool>(ProcessEvent));
		GUIUtility.cleanupRoots = (Action)Delegate.Combine(GUIUtility.cleanupRoots, new Action(CleanupRoots));
		GUIUtility.endContainerGUIFromException = (Func<Exception, bool>)Delegate.Combine(GUIUtility.endContainerGUIFromException, new Func<Exception, bool>(EndContainerGUIFromException));
	}

	private static void TakeCapture()
	{
		if (s_ContainerStack.Count <= 0)
		{
			return;
		}
		IMGUIContainer iMGUIContainer = s_ContainerStack.Peek();
		if (iMGUIContainer.GUIDepth == GUIUtility.Internal_GetGUIDepth())
		{
			if (eventDispatcher.capture != null && eventDispatcher.capture != iMGUIContainer)
			{
				Debug.Log($"Should not grab hot control with an active capture (current={eventDispatcher.capture} new={iMGUIContainer}");
			}
			eventDispatcher.TakeCapture(iMGUIContainer);
		}
	}

	private static void ReleaseCapture()
	{
		eventDispatcher.RemoveCapture();
	}

	private static bool ProcessEvent(int instanceID, IntPtr nativeEventPtr)
	{
		if (nativeEventPtr != IntPtr.Zero && s_UIElementsCache.TryGetValue(instanceID, out var value))
		{
			s_EventInstance.CopyFromPtr(nativeEventPtr);
			return DoDispatch(value);
		}
		return false;
	}

	private static void CleanupRoots()
	{
		s_EventInstance = null;
		s_EventDispatcher = null;
		s_UIElementsCache = null;
		s_ContainerStack = null;
	}

	private static bool EndContainerGUIFromException(Exception exception)
	{
		if (s_ContainerStack.Count > 0)
		{
			GUIUtility.EndContainer();
			s_ContainerStack.Pop();
		}
		return GUIUtility.ShouldRethrowException(exception);
	}

	internal static void BeginContainerGUI(GUILayoutUtility.LayoutCache cache, int instanceID, Event evt, IMGUIContainer container)
	{
		GUIUtility.BeginContainer(instanceID);
		s_ContainerStack.Push(container);
		GUIUtility.s_SkinMode = (int)container.contextType;
		GUIUtility.s_OriginalID = instanceID;
		Event.current = evt;
		GUILayoutUtility.BeginContainer(cache);
		GUIUtility.ResetGlobalState();
		Rect clipRect = container.lastWorldClip;
		if (clipRect.width == 0f || clipRect.height == 0f)
		{
			clipRect = container.globalBound;
		}
		Matrix4x4 matrix4x = Matrix4x4.TRS(new Vector3(container.position.x, container.position.y, 0f), Quaternion.identity, Vector3.one);
		GUIClip.SetTransform(container.globalTransform * matrix4x, clipRect);
	}

	internal static void EndContainerGUI()
	{
		if (Event.current.type == EventType.Layout && s_ContainerStack.Count > 0)
		{
			Rect globalBound = s_ContainerStack.Peek().globalBound;
			GUILayoutUtility.LayoutFromContainer(globalBound.width, globalBound.height);
		}
		GUILayoutUtility.SelectIDList(GUIUtility.s_OriginalID, isWindow: false);
		GUIContent.ClearStaticCache();
		if (s_ContainerStack.Count > 0)
		{
			GUIUtility.EndContainer();
			s_ContainerStack.Pop();
		}
	}

	internal static ContextType GetGUIContextType()
	{
		return (GUIUtility.s_SkinMode != 0) ? ContextType.Editor : ContextType.Player;
	}

	private static bool DoDispatch(BaseVisualElementPanel panel)
	{
		if (s_EventInstance.type == EventType.Repaint)
		{
			panel.Repaint(s_EventInstance);
			return panel.IMGUIContainersCount > 0;
		}
		panel.ValidateLayout();
		EventPropagation eventPropagation = s_EventDispatcher.DispatchEvent(s_EventInstance, panel);
		if (eventPropagation == EventPropagation.Stop)
		{
			panel.visualTree.Dirty(ChangeType.Repaint);
		}
		return eventPropagation == EventPropagation.Stop;
	}

	internal static Dictionary<int, Panel>.Enumerator GetPanelsIterator()
	{
		return s_UIElementsCache.GetEnumerator();
	}

	internal static Panel FindOrCreatePanel(int instanceId, ContextType contextType, IDataWatchService dataWatch = null, LoadResourceFunction loadResourceFunction = null)
	{
		if (!s_UIElementsCache.TryGetValue(instanceId, out var value))
		{
			value = new Panel(instanceId, contextType, loadResourceFunction, dataWatch, eventDispatcher);
			s_UIElementsCache.Add(instanceId, value);
		}
		else
		{
			Debug.Assert(contextType == value.contextType, "Context type mismatch");
		}
		return value;
	}

	internal static Panel FindOrCreatePanel(int instanceId)
	{
		return FindOrCreatePanel(instanceId, GetGUIContextType());
	}

	internal static void BeginBuilder(VisualContainer w)
	{
	}
}

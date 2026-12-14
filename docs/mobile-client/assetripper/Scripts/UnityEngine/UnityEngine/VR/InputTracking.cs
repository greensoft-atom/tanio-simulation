using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.Runtime.CompilerServices;
using System.Threading;
using UnityEngine.Scripting;

namespace UnityEngine.VR;

[RequiredByNativeCode]
public static class InputTracking
{
	private enum TrackingStateEventType
	{
		NodeAdded = 0,
		NodeRemoved = 1,
		TrackingAcquired = 2,
		TrackingLost = 3
	}

	[DebuggerBrowsable(DebuggerBrowsableState.Never)]
	private static Action<VRNodeState> trackingAcquired__BackingField = null;

	[DebuggerBrowsable(DebuggerBrowsableState.Never)]
	private static Action<VRNodeState> trackingLost__BackingField = null;

	[DebuggerBrowsable(DebuggerBrowsableState.Never)]
	private static Action<VRNodeState> nodeAdded__BackingField = null;

	[DebuggerBrowsable(DebuggerBrowsableState.Never)]
	private static Action<VRNodeState> nodeRemoved__BackingField = null;

	public static extern bool disablePositionalTracking
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		set;
	}

	public static event Action<VRNodeState> trackingAcquired
	{
		add
		{
			Action<VRNodeState> action = trackingAcquired__BackingField;
			Action<VRNodeState> action2;
			do
			{
				action2 = action;
				action = Interlocked.CompareExchange(ref trackingAcquired__BackingField, (Action<VRNodeState>)Delegate.Combine(action2, value), action);
			}
			while ((object)action != action2);
		}
		remove
		{
			Action<VRNodeState> action = trackingAcquired__BackingField;
			Action<VRNodeState> action2;
			do
			{
				action2 = action;
				action = Interlocked.CompareExchange(ref trackingAcquired__BackingField, (Action<VRNodeState>)Delegate.Remove(action2, value), action);
			}
			while ((object)action != action2);
		}
	}

	public static event Action<VRNodeState> trackingLost
	{
		add
		{
			Action<VRNodeState> action = trackingLost__BackingField;
			Action<VRNodeState> action2;
			do
			{
				action2 = action;
				action = Interlocked.CompareExchange(ref trackingLost__BackingField, (Action<VRNodeState>)Delegate.Combine(action2, value), action);
			}
			while ((object)action != action2);
		}
		remove
		{
			Action<VRNodeState> action = trackingLost__BackingField;
			Action<VRNodeState> action2;
			do
			{
				action2 = action;
				action = Interlocked.CompareExchange(ref trackingLost__BackingField, (Action<VRNodeState>)Delegate.Remove(action2, value), action);
			}
			while ((object)action != action2);
		}
	}

	public static event Action<VRNodeState> nodeAdded
	{
		add
		{
			Action<VRNodeState> action = nodeAdded__BackingField;
			Action<VRNodeState> action2;
			do
			{
				action2 = action;
				action = Interlocked.CompareExchange(ref nodeAdded__BackingField, (Action<VRNodeState>)Delegate.Combine(action2, value), action);
			}
			while ((object)action != action2);
		}
		remove
		{
			Action<VRNodeState> action = nodeAdded__BackingField;
			Action<VRNodeState> action2;
			do
			{
				action2 = action;
				action = Interlocked.CompareExchange(ref nodeAdded__BackingField, (Action<VRNodeState>)Delegate.Remove(action2, value), action);
			}
			while ((object)action != action2);
		}
	}

	public static event Action<VRNodeState> nodeRemoved
	{
		add
		{
			Action<VRNodeState> action = nodeRemoved__BackingField;
			Action<VRNodeState> action2;
			do
			{
				action2 = action;
				action = Interlocked.CompareExchange(ref nodeRemoved__BackingField, (Action<VRNodeState>)Delegate.Combine(action2, value), action);
			}
			while ((object)action != action2);
		}
		remove
		{
			Action<VRNodeState> action = nodeRemoved__BackingField;
			Action<VRNodeState> action2;
			do
			{
				action2 = action;
				action = Interlocked.CompareExchange(ref nodeRemoved__BackingField, (Action<VRNodeState>)Delegate.Remove(action2, value), action);
			}
			while ((object)action != action2);
		}
	}

	[RequiredByNativeCode]
	private static void InvokeTrackingEvent(TrackingStateEventType eventType, VRNode nodeType, long uniqueID, bool tracked)
	{
		Action<VRNodeState> action = null;
		VRNodeState obj = new VRNodeState
		{
			uniqueID = (ulong)uniqueID,
			nodeType = nodeType,
			tracked = tracked
		};
		((Action<VRNodeState>)(eventType switch
		{
			TrackingStateEventType.TrackingAcquired => trackingAcquired__BackingField, 
			TrackingStateEventType.TrackingLost => trackingLost__BackingField, 
			TrackingStateEventType.NodeAdded => nodeAdded__BackingField, 
			TrackingStateEventType.NodeRemoved => nodeRemoved__BackingField, 
			_ => throw new ArgumentException("TrackingEventHandler - Invalid EventType: " + eventType), 
		}))?.Invoke(obj);
	}

	public static Vector3 GetLocalPosition(VRNode node)
	{
		INTERNAL_CALL_GetLocalPosition(node, out var value);
		return value;
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void INTERNAL_CALL_GetLocalPosition(VRNode node, out Vector3 value);

	public static Quaternion GetLocalRotation(VRNode node)
	{
		INTERNAL_CALL_GetLocalRotation(node, out var value);
		return value;
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void INTERNAL_CALL_GetLocalRotation(VRNode node, out Quaternion value);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	public static extern void Recenter();

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	public static extern string GetNodeName(ulong uniqueID);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void GetNodeStatesInternal(object nodeStates);

	public static void GetNodeStates(List<VRNodeState> nodeStates)
	{
		if (nodeStates == null)
		{
			throw new ArgumentNullException("nodeStates");
		}
		nodeStates.Clear();
		GetNodeStatesInternal(nodeStates);
	}
}

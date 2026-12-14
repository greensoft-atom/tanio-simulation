using System;
using System.Runtime.CompilerServices;
using UnityEngine.Playables;
using UnityEngine.Scripting;

namespace UnityEngine.Animations;

[RequiredByNativeCode]
internal struct AnimationOffsetPlayable : IPlayable, IEquatable<AnimationOffsetPlayable>
{
	private PlayableHandle m_Handle;

	private static readonly AnimationOffsetPlayable m_NullPlayable = new AnimationOffsetPlayable(PlayableHandle.Null);

	public static AnimationOffsetPlayable Null => m_NullPlayable;

	internal AnimationOffsetPlayable(PlayableHandle handle)
	{
		if (handle.IsValid() && !handle.IsPlayableOfType<AnimationOffsetPlayable>())
		{
			throw new InvalidCastException("Can't set handle: the playable is not an AnimationOffsetPlayable.");
		}
		m_Handle = handle;
	}

	public static AnimationOffsetPlayable Create(PlayableGraph graph, Vector3 position, Quaternion rotation, int inputCount)
	{
		PlayableHandle handle = CreateHandle(graph, position, rotation, inputCount);
		return new AnimationOffsetPlayable(handle);
	}

	private static PlayableHandle CreateHandle(PlayableGraph graph, Vector3 position, Quaternion rotation, int inputCount)
	{
		PlayableHandle handle = PlayableHandle.Null;
		if (!CreateHandleInternal(graph, position, rotation, ref handle))
		{
			return PlayableHandle.Null;
		}
		handle.SetInputCount(inputCount);
		return handle;
	}

	public PlayableHandle GetHandle()
	{
		return m_Handle;
	}

	public static implicit operator Playable(AnimationOffsetPlayable playable)
	{
		return new Playable(playable.GetHandle());
	}

	public static explicit operator AnimationOffsetPlayable(Playable playable)
	{
		return new AnimationOffsetPlayable(playable.GetHandle());
	}

	public bool Equals(AnimationOffsetPlayable other)
	{
		return Equals(other.GetHandle());
	}

	private static bool CreateHandleInternal(PlayableGraph graph, Vector3 position, Quaternion rotation, ref PlayableHandle handle)
	{
		return INTERNAL_CALL_CreateHandleInternal(ref graph, ref position, ref rotation, ref handle);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern bool INTERNAL_CALL_CreateHandleInternal(ref PlayableGraph graph, ref Vector3 position, ref Quaternion rotation, ref PlayableHandle handle);

	public Vector3 GetPosition()
	{
		return GetPositionInternal(ref m_Handle);
	}

	public void SetPosition(Vector3 value)
	{
		SetPositionInternal(ref m_Handle, value);
	}

	public Quaternion GetRotation()
	{
		return GetRotationInternal(ref m_Handle);
	}

	public void SetRotation(Quaternion value)
	{
		SetRotationInternal(ref m_Handle, value);
	}

	private static Vector3 GetPositionInternal(ref PlayableHandle handle)
	{
		INTERNAL_CALL_GetPositionInternal(ref handle, out var value);
		return value;
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void INTERNAL_CALL_GetPositionInternal(ref PlayableHandle handle, out Vector3 value);

	private static void SetPositionInternal(ref PlayableHandle handle, Vector3 value)
	{
		INTERNAL_CALL_SetPositionInternal(ref handle, ref value);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void INTERNAL_CALL_SetPositionInternal(ref PlayableHandle handle, ref Vector3 value);

	private static Quaternion GetRotationInternal(ref PlayableHandle handle)
	{
		INTERNAL_CALL_GetRotationInternal(ref handle, out var value);
		return value;
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void INTERNAL_CALL_GetRotationInternal(ref PlayableHandle handle, out Quaternion value);

	private static void SetRotationInternal(ref PlayableHandle handle, Quaternion value)
	{
		INTERNAL_CALL_SetRotationInternal(ref handle, ref value);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void INTERNAL_CALL_SetRotationInternal(ref PlayableHandle handle, ref Quaternion value);
}

using System;
using System.Runtime.CompilerServices;
using UnityEngine.Playables;
using UnityEngine.Scripting;

namespace UnityEngine.Animations;

[RequiredByNativeCode]
public struct AnimationClipPlayable : IPlayable, IEquatable<AnimationClipPlayable>
{
	private PlayableHandle m_Handle;

	internal AnimationClipPlayable(PlayableHandle handle)
	{
		if (handle.IsValid() && !handle.IsPlayableOfType<AnimationClipPlayable>())
		{
			throw new InvalidCastException("Can't set handle: the playable is not an AnimationClipPlayable.");
		}
		m_Handle = handle;
	}

	public static AnimationClipPlayable Create(PlayableGraph graph, AnimationClip clip)
	{
		PlayableHandle handle = CreateHandle(graph, clip);
		return new AnimationClipPlayable(handle);
	}

	private static PlayableHandle CreateHandle(PlayableGraph graph, AnimationClip clip)
	{
		PlayableHandle handle = PlayableHandle.Null;
		if (!CreateHandleInternal(graph, clip, ref handle))
		{
			return PlayableHandle.Null;
		}
		return handle;
	}

	public PlayableHandle GetHandle()
	{
		return m_Handle;
	}

	public static implicit operator Playable(AnimationClipPlayable playable)
	{
		return new Playable(playable.GetHandle());
	}

	public static explicit operator AnimationClipPlayable(Playable playable)
	{
		return new AnimationClipPlayable(playable.GetHandle());
	}

	public bool Equals(AnimationClipPlayable other)
	{
		return GetHandle() == other.GetHandle();
	}

	private static bool CreateHandleInternal(PlayableGraph graph, AnimationClip clip, ref PlayableHandle handle)
	{
		return INTERNAL_CALL_CreateHandleInternal(ref graph, clip, ref handle);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern bool INTERNAL_CALL_CreateHandleInternal(ref PlayableGraph graph, AnimationClip clip, ref PlayableHandle handle);

	public AnimationClip GetAnimationClip()
	{
		return GetAnimationClipInternal(ref m_Handle);
	}

	public bool GetApplyFootIK()
	{
		return GetApplyFootIKInternal(ref m_Handle);
	}

	public void SetApplyFootIK(bool value)
	{
		SetApplyFootIKInternal(ref m_Handle, value);
	}

	internal bool GetRemoveStartOffset()
	{
		return GetRemoveStartOffsetInternal(ref m_Handle);
	}

	internal void SetRemoveStartOffset(bool value)
	{
		SetRemoveStartOffsetInternal(ref m_Handle, value);
	}

	private static AnimationClip GetAnimationClipInternal(ref PlayableHandle handle)
	{
		return INTERNAL_CALL_GetAnimationClipInternal(ref handle);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern AnimationClip INTERNAL_CALL_GetAnimationClipInternal(ref PlayableHandle handle);

	private static bool GetApplyFootIKInternal(ref PlayableHandle handle)
	{
		return INTERNAL_CALL_GetApplyFootIKInternal(ref handle);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern bool INTERNAL_CALL_GetApplyFootIKInternal(ref PlayableHandle handle);

	private static void SetApplyFootIKInternal(ref PlayableHandle handle, bool value)
	{
		INTERNAL_CALL_SetApplyFootIKInternal(ref handle, value);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void INTERNAL_CALL_SetApplyFootIKInternal(ref PlayableHandle handle, bool value);

	private static bool GetRemoveStartOffsetInternal(ref PlayableHandle handle)
	{
		return INTERNAL_CALL_GetRemoveStartOffsetInternal(ref handle);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern bool INTERNAL_CALL_GetRemoveStartOffsetInternal(ref PlayableHandle handle);

	private static void SetRemoveStartOffsetInternal(ref PlayableHandle handle, bool value)
	{
		INTERNAL_CALL_SetRemoveStartOffsetInternal(ref handle, value);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void INTERNAL_CALL_SetRemoveStartOffsetInternal(ref PlayableHandle handle, bool value);
}

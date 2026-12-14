using System;
using System.Runtime.CompilerServices;
using UnityEngine.Playables;
using UnityEngine.Scripting;

namespace UnityEngine.Animations;

[RequiredByNativeCode]
public struct AnimationPlayableOutput : IPlayableOutput
{
	private PlayableOutputHandle m_Handle;

	public static AnimationPlayableOutput Null => new AnimationPlayableOutput(PlayableOutputHandle.Null);

	internal AnimationPlayableOutput(PlayableOutputHandle handle)
	{
		if (handle.IsValid() && !handle.IsPlayableOutputOfType<AnimationPlayableOutput>())
		{
			throw new InvalidCastException("Can't set handle: the playable is not an AnimationPlayableOutput.");
		}
		m_Handle = handle;
	}

	public static AnimationPlayableOutput Create(PlayableGraph graph, string name, Animator target)
	{
		if (!AnimationPlayableGraphExtensions.InternalCreateAnimationOutput(ref graph, name, out var handle))
		{
			return Null;
		}
		AnimationPlayableOutput result = new AnimationPlayableOutput(handle);
		result.SetTarget(target);
		return result;
	}

	public PlayableOutputHandle GetHandle()
	{
		return m_Handle;
	}

	public static implicit operator PlayableOutput(AnimationPlayableOutput output)
	{
		return new PlayableOutput(output.GetHandle());
	}

	public static explicit operator AnimationPlayableOutput(PlayableOutput output)
	{
		return new AnimationPlayableOutput(output.GetHandle());
	}

	public Animator GetTarget()
	{
		return InternalGetTarget(ref m_Handle);
	}

	public void SetTarget(Animator value)
	{
		InternalSetTarget(ref m_Handle, value);
	}

	private static Animator InternalGetTarget(ref PlayableOutputHandle handle)
	{
		return INTERNAL_CALL_InternalGetTarget(ref handle);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern Animator INTERNAL_CALL_InternalGetTarget(ref PlayableOutputHandle handle);

	private static void InternalSetTarget(ref PlayableOutputHandle handle, Animator target)
	{
		INTERNAL_CALL_InternalSetTarget(ref handle, target);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void INTERNAL_CALL_InternalSetTarget(ref PlayableOutputHandle handle, Animator target);
}

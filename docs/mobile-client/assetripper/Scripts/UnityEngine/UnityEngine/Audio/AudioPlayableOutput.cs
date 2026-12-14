using System;
using System.Runtime.CompilerServices;
using UnityEngine.Playables;
using UnityEngine.Scripting;

namespace UnityEngine.Audio;

[RequiredByNativeCode]
public struct AudioPlayableOutput : IPlayableOutput
{
	private PlayableOutputHandle m_Handle;

	public static AudioPlayableOutput Null => new AudioPlayableOutput(PlayableOutputHandle.Null);

	internal AudioPlayableOutput(PlayableOutputHandle handle)
	{
		if (handle.IsValid() && !handle.IsPlayableOutputOfType<AudioPlayableOutput>())
		{
			throw new InvalidCastException("Can't set handle: the playable is not an AudioPlayableOutput.");
		}
		m_Handle = handle;
	}

	public static AudioPlayableOutput Create(PlayableGraph graph, string name, AudioSource target)
	{
		if (!AudioPlayableGraphExtensions.InternalCreateAudioOutput(ref graph, name, out var handle))
		{
			return Null;
		}
		AudioPlayableOutput result = new AudioPlayableOutput(handle);
		result.SetTarget(target);
		return result;
	}

	public PlayableOutputHandle GetHandle()
	{
		return m_Handle;
	}

	public static implicit operator PlayableOutput(AudioPlayableOutput output)
	{
		return new PlayableOutput(output.GetHandle());
	}

	public static explicit operator AudioPlayableOutput(PlayableOutput output)
	{
		return new AudioPlayableOutput(output.GetHandle());
	}

	public AudioSource GetTarget()
	{
		return InternalGetTarget(ref m_Handle);
	}

	public void SetTarget(AudioSource value)
	{
		InternalSetTarget(ref m_Handle, value);
	}

	private static AudioSource InternalGetTarget(ref PlayableOutputHandle output)
	{
		return INTERNAL_CALL_InternalGetTarget(ref output);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern AudioSource INTERNAL_CALL_InternalGetTarget(ref PlayableOutputHandle output);

	private static void InternalSetTarget(ref PlayableOutputHandle output, AudioSource target)
	{
		INTERNAL_CALL_InternalSetTarget(ref output, target);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void INTERNAL_CALL_InternalSetTarget(ref PlayableOutputHandle output, AudioSource target);
}

using System;
using System.Runtime.CompilerServices;
using UnityEngine.Playables;
using UnityEngine.Scripting;

namespace UnityEngine.Audio;

[RequiredByNativeCode]
public struct AudioMixerPlayable : IPlayable, IEquatable<AudioMixerPlayable>
{
	private PlayableHandle m_Handle;

	internal AudioMixerPlayable(PlayableHandle handle)
	{
		if (handle.IsValid() && !handle.IsPlayableOfType<AudioMixerPlayable>())
		{
			throw new InvalidCastException("Can't set handle: the playable is not an AudioMixerPlayable.");
		}
		m_Handle = handle;
	}

	public static AudioMixerPlayable Create(PlayableGraph graph, int inputCount = 0, bool normalizeInputVolumes = false)
	{
		PlayableHandle handle = CreateHandle(graph, inputCount, normalizeInputVolumes);
		return new AudioMixerPlayable(handle);
	}

	private static PlayableHandle CreateHandle(PlayableGraph graph, int inputCount, bool normalizeInputVolumes)
	{
		PlayableHandle handle = PlayableHandle.Null;
		if (!CreateAudioMixerPlayableInternal(ref graph, inputCount, normalizeInputVolumes, ref handle))
		{
			return PlayableHandle.Null;
		}
		return handle;
	}

	public PlayableHandle GetHandle()
	{
		return m_Handle;
	}

	public static implicit operator Playable(AudioMixerPlayable playable)
	{
		return new Playable(playable.GetHandle());
	}

	public static explicit operator AudioMixerPlayable(Playable playable)
	{
		return new AudioMixerPlayable(playable.GetHandle());
	}

	public bool Equals(AudioMixerPlayable other)
	{
		return GetHandle() == other.GetHandle();
	}

	public bool GetAutoNormalizeVolumes()
	{
		return GetAutoNormalizeInternal(ref m_Handle);
	}

	public void GetAutoNormalizeVolumes(bool value)
	{
		SetAutoNormalizeInternal(ref m_Handle, value);
	}

	private static bool GetAutoNormalizeInternal(ref PlayableHandle hdl)
	{
		return INTERNAL_CALL_GetAutoNormalizeInternal(ref hdl);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern bool INTERNAL_CALL_GetAutoNormalizeInternal(ref PlayableHandle hdl);

	private static void SetAutoNormalizeInternal(ref PlayableHandle hdl, bool normalise)
	{
		INTERNAL_CALL_SetAutoNormalizeInternal(ref hdl, normalise);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void INTERNAL_CALL_SetAutoNormalizeInternal(ref PlayableHandle hdl, bool normalise);

	private static bool CreateAudioMixerPlayableInternal(ref PlayableGraph graph, int inputCount, bool normalizeInputVolumes, ref PlayableHandle handle)
	{
		return INTERNAL_CALL_CreateAudioMixerPlayableInternal(ref graph, inputCount, normalizeInputVolumes, ref handle);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern bool INTERNAL_CALL_CreateAudioMixerPlayableInternal(ref PlayableGraph graph, int inputCount, bool normalizeInputVolumes, ref PlayableHandle handle);
}

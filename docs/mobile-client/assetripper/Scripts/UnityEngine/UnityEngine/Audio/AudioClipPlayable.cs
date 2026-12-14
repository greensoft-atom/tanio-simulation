using System;
using System.Runtime.CompilerServices;
using UnityEngine.Internal;
using UnityEngine.Playables;
using UnityEngine.Scripting;

namespace UnityEngine.Audio;

[RequiredByNativeCode]
public struct AudioClipPlayable : IPlayable, IEquatable<AudioClipPlayable>
{
	private PlayableHandle m_Handle;

	internal AudioClipPlayable(PlayableHandle handle)
	{
		if (handle.IsValid() && !handle.IsPlayableOfType<AudioClipPlayable>())
		{
			throw new InvalidCastException("Can't set handle: the playable is not an AudioClipPlayable.");
		}
		m_Handle = handle;
	}

	public static AudioClipPlayable Create(PlayableGraph graph, AudioClip clip, bool looping)
	{
		PlayableHandle handle = CreateHandle(graph, clip, looping);
		AudioClipPlayable audioClipPlayable = new AudioClipPlayable(handle);
		if (clip != null)
		{
			audioClipPlayable.SetDuration(clip.length);
		}
		return audioClipPlayable;
	}

	private static PlayableHandle CreateHandle(PlayableGraph graph, AudioClip clip, bool looping)
	{
		PlayableHandle handle = PlayableHandle.Null;
		if (!InternalCreateAudioClipPlayable(ref graph, clip, looping, ref handle))
		{
			return PlayableHandle.Null;
		}
		return handle;
	}

	public PlayableHandle GetHandle()
	{
		return m_Handle;
	}

	public static implicit operator Playable(AudioClipPlayable playable)
	{
		return new Playable(playable.GetHandle());
	}

	public static explicit operator AudioClipPlayable(Playable playable)
	{
		return new AudioClipPlayable(playable.GetHandle());
	}

	public bool Equals(AudioClipPlayable other)
	{
		return GetHandle() == other.GetHandle();
	}

	public AudioClip GetClip()
	{
		return GetClipInternal(ref m_Handle);
	}

	public void GetClip(AudioClip value)
	{
		SetClipInternal(ref m_Handle, value);
	}

	private static AudioClip GetClipInternal(ref PlayableHandle hdl)
	{
		return INTERNAL_CALL_GetClipInternal(ref hdl);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern AudioClip INTERNAL_CALL_GetClipInternal(ref PlayableHandle hdl);

	private static void SetClipInternal(ref PlayableHandle hdl, AudioClip clip)
	{
		INTERNAL_CALL_SetClipInternal(ref hdl, clip);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void INTERNAL_CALL_SetClipInternal(ref PlayableHandle hdl, AudioClip clip);

	public bool GetLooped()
	{
		return GetLoopedInternal(ref m_Handle);
	}

	public void SetLooped(bool value)
	{
		SetLoopedInternal(ref m_Handle, value);
	}

	private static bool GetLoopedInternal(ref PlayableHandle hdl)
	{
		return INTERNAL_CALL_GetLoopedInternal(ref hdl);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern bool INTERNAL_CALL_GetLoopedInternal(ref PlayableHandle hdl);

	private static void SetLoopedInternal(ref PlayableHandle hdl, bool looped)
	{
		INTERNAL_CALL_SetLoopedInternal(ref hdl, looped);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void INTERNAL_CALL_SetLoopedInternal(ref PlayableHandle hdl, bool looped);

	public bool IsPlaying()
	{
		return GetIsPlayingInternal(ref m_Handle);
	}

	private static bool GetIsPlayingInternal(ref PlayableHandle hdl)
	{
		return INTERNAL_CALL_GetIsPlayingInternal(ref hdl);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern bool INTERNAL_CALL_GetIsPlayingInternal(ref PlayableHandle hdl);

	public double GetStartDelay()
	{
		return GetStartDelayInternal(ref m_Handle);
	}

	internal void SetStartDelay(double value)
	{
		ValidateStartDelayInternal(value);
		SetStartDelayInternal(ref m_Handle, value);
	}

	private static double GetStartDelayInternal(ref PlayableHandle hdl)
	{
		return INTERNAL_CALL_GetStartDelayInternal(ref hdl);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern double INTERNAL_CALL_GetStartDelayInternal(ref PlayableHandle hdl);

	private static void SetStartDelayInternal(ref PlayableHandle hdl, double delay)
	{
		INTERNAL_CALL_SetStartDelayInternal(ref hdl, delay);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void INTERNAL_CALL_SetStartDelayInternal(ref PlayableHandle hdl, double delay);

	public double GetPauseDelay()
	{
		return GetPauseDelayInternal(ref m_Handle);
	}

	internal void GetPauseDelay(double value)
	{
		double pauseDelayInternal = GetPauseDelayInternal(ref m_Handle);
		if (m_Handle.GetPlayState() == PlayState.Playing && (value < 0.05 || (pauseDelayInternal != 0.0 && pauseDelayInternal < 0.05)))
		{
			throw new ArgumentException("AudioClipPlayable.pauseDelay: Setting new delay when existing delay is too small or 0.0 (" + pauseDelayInternal + "), audio system will not be able to change in time");
		}
		SetPauseDelayInternal(ref m_Handle, value);
	}

	private static double GetPauseDelayInternal(ref PlayableHandle hdl)
	{
		return INTERNAL_CALL_GetPauseDelayInternal(ref hdl);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern double INTERNAL_CALL_GetPauseDelayInternal(ref PlayableHandle hdl);

	private static void SetPauseDelayInternal(ref PlayableHandle hdl, double delay)
	{
		INTERNAL_CALL_SetPauseDelayInternal(ref hdl, delay);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void INTERNAL_CALL_SetPauseDelayInternal(ref PlayableHandle hdl, double delay);

	private static bool InternalCreateAudioClipPlayable(ref PlayableGraph graph, AudioClip clip, bool looping, ref PlayableHandle handle)
	{
		return INTERNAL_CALL_InternalCreateAudioClipPlayable(ref graph, clip, looping, ref handle);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern bool INTERNAL_CALL_InternalCreateAudioClipPlayable(ref PlayableGraph graph, AudioClip clip, bool looping, ref PlayableHandle handle);

	private static bool ValidateType(ref PlayableHandle hdl)
	{
		return INTERNAL_CALL_ValidateType(ref hdl);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern bool INTERNAL_CALL_ValidateType(ref PlayableHandle hdl);

	[ExcludeFromDocs]
	public void Seek(double startTime, double startDelay)
	{
		double duration = 0.0;
		Seek(startTime, startDelay, duration);
	}

	public void Seek(double startTime, double startDelay, [DefaultValue("0")] double duration)
	{
		ValidateStartDelayInternal(startDelay);
		SetStartDelayInternal(ref m_Handle, startDelay);
		if (duration > 0.0)
		{
			m_Handle.SetDuration(duration + startTime);
			SetPauseDelayInternal(ref m_Handle, startDelay + duration);
		}
		else
		{
			m_Handle.SetDuration(double.MaxValue);
			SetPauseDelayInternal(ref m_Handle, 0.0);
		}
		m_Handle.SetTime(startTime);
		m_Handle.SetPlayState(PlayState.Playing);
	}

	private void ValidateStartDelayInternal(double startDelay)
	{
		double startDelayInternal = GetStartDelayInternal(ref m_Handle);
		if (IsPlaying() && (startDelay < 0.05 || (startDelayInternal >= 1E-05 && startDelayInternal < 0.05)))
		{
			Debug.LogWarning("AudioClipPlayable.StartDelay: Setting new delay when existing delay is too small or 0.0 (" + startDelayInternal + "), audio system will not be able to change in time");
		}
	}
}

using System;
using System.Diagnostics;
using System.Runtime.CompilerServices;
using System.Threading;
using UnityEngine.Scripting;

namespace UnityEngine;

public sealed class AudioSettings
{
	public delegate void AudioConfigurationChangeHandler(bool deviceWasChanged);

	[DebuggerBrowsable(DebuggerBrowsableState.Never)]
	private static AudioConfigurationChangeHandler OnAudioConfigurationChanged__BackingField;

	public static extern AudioSpeakerMode driverCapabilities
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
	}

	public static extern AudioSpeakerMode speakerMode
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		set;
	}

	internal static extern int profilerCaptureFlags
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
	}

	[ThreadAndSerializationSafe]
	public static extern double dspTime
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
	}

	public static extern int outputSampleRate
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		set;
	}

	internal static extern bool unityAudioDisabled
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
	}

	public static event AudioConfigurationChangeHandler OnAudioConfigurationChanged
	{
		add
		{
			AudioConfigurationChangeHandler audioConfigurationChangeHandler = OnAudioConfigurationChanged__BackingField;
			AudioConfigurationChangeHandler audioConfigurationChangeHandler2;
			do
			{
				audioConfigurationChangeHandler2 = audioConfigurationChangeHandler;
				audioConfigurationChangeHandler = Interlocked.CompareExchange(ref OnAudioConfigurationChanged__BackingField, (AudioConfigurationChangeHandler)Delegate.Combine(audioConfigurationChangeHandler2, value), audioConfigurationChangeHandler);
			}
			while ((object)audioConfigurationChangeHandler != audioConfigurationChangeHandler2);
		}
		remove
		{
			AudioConfigurationChangeHandler audioConfigurationChangeHandler = OnAudioConfigurationChanged__BackingField;
			AudioConfigurationChangeHandler audioConfigurationChangeHandler2;
			do
			{
				audioConfigurationChangeHandler2 = audioConfigurationChangeHandler;
				audioConfigurationChangeHandler = Interlocked.CompareExchange(ref OnAudioConfigurationChanged__BackingField, (AudioConfigurationChangeHandler)Delegate.Remove(audioConfigurationChangeHandler2, value), audioConfigurationChangeHandler);
			}
			while ((object)audioConfigurationChangeHandler != audioConfigurationChangeHandler2);
		}
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	public static extern void GetDSPBufferSize(out int bufferLength, out int numBuffers);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[Obsolete("AudioSettings.SetDSPBufferSize is deprecated and has been replaced by audio project settings and the AudioSettings.GetConfiguration/AudioSettings.Reset API.")]
	[GeneratedByOldBindingsGenerator]
	public static extern void SetDSPBufferSize(int bufferLength, int numBuffers);

	public static AudioConfiguration GetConfiguration()
	{
		INTERNAL_CALL_GetConfiguration(out var value);
		return value;
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void INTERNAL_CALL_GetConfiguration(out AudioConfiguration value);

	public static bool Reset(AudioConfiguration config)
	{
		return INTERNAL_CALL_Reset(ref config);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern bool INTERNAL_CALL_Reset(ref AudioConfiguration config);

	[RequiredByNativeCode]
	internal static void InvokeOnAudioConfigurationChanged(bool deviceWasChanged)
	{
		if (OnAudioConfigurationChanged__BackingField != null)
		{
			OnAudioConfigurationChanged__BackingField(deviceWasChanged);
		}
	}
}

using System;
using System.Diagnostics;
using System.Runtime.CompilerServices;
using System.Threading;
using UnityEngine.Scripting;

namespace UnityEngine;

public sealed class AudioClip : Object
{
	public delegate void PCMReaderCallback(float[] data);

	public delegate void PCMSetPositionCallback(int position);

	[DebuggerBrowsable(DebuggerBrowsableState.Never)]
	private PCMReaderCallback m_PCMReaderCallback__BackingField = null;

	[DebuggerBrowsable(DebuggerBrowsableState.Never)]
	private PCMSetPositionCallback m_PCMSetPositionCallback__BackingField = null;

	public extern float length
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
	}

	public extern int samples
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
	}

	public extern int channels
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
	}

	public extern int frequency
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
	}

	[Obsolete("Use AudioClip.loadState instead to get more detailed information about the loading process.")]
	public extern bool isReadyToPlay
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
	}

	public extern AudioClipLoadType loadType
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
	}

	public extern bool preloadAudioData
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
	}

	public extern bool ambisonic
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
	}

	public extern AudioDataLoadState loadState
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
	}

	public extern bool loadInBackground
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
	}

	private event PCMReaderCallback m_PCMReaderCallback
	{
		add
		{
			PCMReaderCallback pCMReaderCallback = m_PCMReaderCallback__BackingField;
			PCMReaderCallback pCMReaderCallback2;
			do
			{
				pCMReaderCallback2 = pCMReaderCallback;
				pCMReaderCallback = Interlocked.CompareExchange(ref m_PCMReaderCallback__BackingField, (PCMReaderCallback)Delegate.Combine(pCMReaderCallback2, value), pCMReaderCallback);
			}
			while ((object)pCMReaderCallback != pCMReaderCallback2);
		}
		remove
		{
			PCMReaderCallback pCMReaderCallback = m_PCMReaderCallback__BackingField;
			PCMReaderCallback pCMReaderCallback2;
			do
			{
				pCMReaderCallback2 = pCMReaderCallback;
				pCMReaderCallback = Interlocked.CompareExchange(ref m_PCMReaderCallback__BackingField, (PCMReaderCallback)Delegate.Remove(pCMReaderCallback2, value), pCMReaderCallback);
			}
			while ((object)pCMReaderCallback != pCMReaderCallback2);
		}
	}

	private event PCMSetPositionCallback m_PCMSetPositionCallback
	{
		add
		{
			PCMSetPositionCallback pCMSetPositionCallback = m_PCMSetPositionCallback__BackingField;
			PCMSetPositionCallback pCMSetPositionCallback2;
			do
			{
				pCMSetPositionCallback2 = pCMSetPositionCallback;
				pCMSetPositionCallback = Interlocked.CompareExchange(ref m_PCMSetPositionCallback__BackingField, (PCMSetPositionCallback)Delegate.Combine(pCMSetPositionCallback2, value), pCMSetPositionCallback);
			}
			while ((object)pCMSetPositionCallback != pCMSetPositionCallback2);
		}
		remove
		{
			PCMSetPositionCallback pCMSetPositionCallback = m_PCMSetPositionCallback__BackingField;
			PCMSetPositionCallback pCMSetPositionCallback2;
			do
			{
				pCMSetPositionCallback2 = pCMSetPositionCallback;
				pCMSetPositionCallback = Interlocked.CompareExchange(ref m_PCMSetPositionCallback__BackingField, (PCMSetPositionCallback)Delegate.Remove(pCMSetPositionCallback2, value), pCMSetPositionCallback);
			}
			while ((object)pCMSetPositionCallback != pCMSetPositionCallback2);
		}
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	public extern bool LoadAudioData();

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	public extern bool UnloadAudioData();

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	public extern bool GetData(float[] data, int offsetSamples);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	public extern bool SetData(float[] data, int offsetSamples);

	[Obsolete("The _3D argument of AudioClip is deprecated. Use the spatialBlend property of AudioSource instead to morph between 2D and 3D playback.")]
	public static AudioClip Create(string name, int lengthSamples, int channels, int frequency, bool _3D, bool stream)
	{
		return Create(name, lengthSamples, channels, frequency, stream);
	}

	[Obsolete("The _3D argument of AudioClip is deprecated. Use the spatialBlend property of AudioSource instead to morph between 2D and 3D playback.")]
	public static AudioClip Create(string name, int lengthSamples, int channels, int frequency, bool _3D, bool stream, PCMReaderCallback pcmreadercallback)
	{
		return Create(name, lengthSamples, channels, frequency, stream, pcmreadercallback, null);
	}

	[Obsolete("The _3D argument of AudioClip is deprecated. Use the spatialBlend property of AudioSource instead to morph between 2D and 3D playback.")]
	public static AudioClip Create(string name, int lengthSamples, int channels, int frequency, bool _3D, bool stream, PCMReaderCallback pcmreadercallback, PCMSetPositionCallback pcmsetpositioncallback)
	{
		return Create(name, lengthSamples, channels, frequency, stream, pcmreadercallback, pcmsetpositioncallback);
	}

	public static AudioClip Create(string name, int lengthSamples, int channels, int frequency, bool stream)
	{
		return Create(name, lengthSamples, channels, frequency, stream, null, null);
	}

	public static AudioClip Create(string name, int lengthSamples, int channels, int frequency, bool stream, PCMReaderCallback pcmreadercallback)
	{
		return Create(name, lengthSamples, channels, frequency, stream, pcmreadercallback, null);
	}

	public static AudioClip Create(string name, int lengthSamples, int channels, int frequency, bool stream, PCMReaderCallback pcmreadercallback, PCMSetPositionCallback pcmsetpositioncallback)
	{
		if (name == null)
		{
			throw new NullReferenceException();
		}
		if (lengthSamples <= 0)
		{
			throw new ArgumentException("Length of created clip must be larger than 0");
		}
		if (channels <= 0)
		{
			throw new ArgumentException("Number of channels in created clip must be greater than 0");
		}
		if (frequency <= 0)
		{
			throw new ArgumentException("Frequency in created clip must be greater than 0");
		}
		AudioClip audioClip = Construct_Internal();
		if (pcmreadercallback != null)
		{
			audioClip.m_PCMReaderCallback += pcmreadercallback;
		}
		if (pcmsetpositioncallback != null)
		{
			audioClip.m_PCMSetPositionCallback += pcmsetpositioncallback;
		}
		audioClip.Init_Internal(name, lengthSamples, channels, frequency, stream);
		return audioClip;
	}

	[RequiredByNativeCode]
	private void InvokePCMReaderCallback_Internal(float[] data)
	{
		if (m_PCMReaderCallback__BackingField != null)
		{
			m_PCMReaderCallback__BackingField(data);
		}
	}

	[RequiredByNativeCode]
	private void InvokePCMSetPositionCallback_Internal(int position)
	{
		if (m_PCMSetPositionCallback__BackingField != null)
		{
			m_PCMSetPositionCallback__BackingField(position);
		}
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern AudioClip Construct_Internal();

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private extern void Init_Internal(string name, int lengthSamples, int channels, int frequency, bool stream);
}

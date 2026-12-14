using System;
using System.Runtime.CompilerServices;
using UnityEngine.Scripting;

namespace UnityEngine.Playables;

[UsedByNativeCode]
public struct PlayableOutputHandle
{
	internal IntPtr m_Handle;

	internal int m_Version;

	public static PlayableOutputHandle Null => new PlayableOutputHandle
	{
		m_Version = int.MaxValue
	};

	internal bool IsValid()
	{
		return IsValidInternal(ref this);
	}

	internal static bool IsValidInternal(ref PlayableOutputHandle handle)
	{
		return INTERNAL_CALL_IsValidInternal(ref handle);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern bool INTERNAL_CALL_IsValidInternal(ref PlayableOutputHandle handle);

	internal static Type GetPlayableOutputTypeOf(ref PlayableOutputHandle handle)
	{
		return INTERNAL_CALL_GetPlayableOutputTypeOf(ref handle);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern Type INTERNAL_CALL_GetPlayableOutputTypeOf(ref PlayableOutputHandle handle);

	internal bool IsPlayableOutputOfType<T>()
	{
		return GetPlayableOutputTypeOf(ref this) == typeof(T);
	}

	internal Object GetReferenceObject()
	{
		return GetInternalReferenceObject(ref this);
	}

	internal void SetReferenceObject(Object value)
	{
		SetInternalReferenceObject(ref this, value);
	}

	internal static Object GetInternalReferenceObject(ref PlayableOutputHandle handle)
	{
		return INTERNAL_CALL_GetInternalReferenceObject(ref handle);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern Object INTERNAL_CALL_GetInternalReferenceObject(ref PlayableOutputHandle handle);

	internal static void SetInternalReferenceObject(ref PlayableOutputHandle handle, Object target)
	{
		INTERNAL_CALL_SetInternalReferenceObject(ref handle, target);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void INTERNAL_CALL_SetInternalReferenceObject(ref PlayableOutputHandle handle, Object target);

	internal Object GetUserData()
	{
		return GetInternalUserData(ref this);
	}

	internal void SetUserData(Object value)
	{
		SetInternalUserData(ref this, value);
	}

	internal static Object GetInternalUserData(ref PlayableOutputHandle handle)
	{
		return INTERNAL_CALL_GetInternalUserData(ref handle);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern Object INTERNAL_CALL_GetInternalUserData(ref PlayableOutputHandle handle);

	internal static void SetInternalUserData(ref PlayableOutputHandle handle, [Writable] Object target)
	{
		INTERNAL_CALL_SetInternalUserData(ref handle, target);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void INTERNAL_CALL_SetInternalUserData(ref PlayableOutputHandle handle, [Writable] Object target);

	internal PlayableHandle GetSourcePlayable()
	{
		return GetSourcePlayableInternal(ref this);
	}

	internal void SetSourcePlayable(PlayableHandle value)
	{
		SetSourcePlayableInternal(ref this, ref value);
	}

	internal static PlayableHandle GetSourcePlayableInternal(ref PlayableOutputHandle handle)
	{
		INTERNAL_CALL_GetSourcePlayableInternal(ref handle, out var value);
		return value;
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void INTERNAL_CALL_GetSourcePlayableInternal(ref PlayableOutputHandle handle, out PlayableHandle value);

	internal static void SetSourcePlayableInternal(ref PlayableOutputHandle handle, ref PlayableHandle target)
	{
		INTERNAL_CALL_SetSourcePlayableInternal(ref handle, ref target);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void INTERNAL_CALL_SetSourcePlayableInternal(ref PlayableOutputHandle handle, ref PlayableHandle target);

	internal int GetSourceInputPort()
	{
		return GetSourceInputPortInternal(ref this);
	}

	internal void SetSourceInputPort(int value)
	{
		SetSourceInputPortInternal(ref this, value);
	}

	internal static int GetSourceInputPortInternal(ref PlayableOutputHandle handle)
	{
		return INTERNAL_CALL_GetSourceInputPortInternal(ref handle);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern int INTERNAL_CALL_GetSourceInputPortInternal(ref PlayableOutputHandle handle);

	internal static void SetSourceInputPortInternal(ref PlayableOutputHandle handle, int port)
	{
		INTERNAL_CALL_SetSourceInputPortInternal(ref handle, port);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void INTERNAL_CALL_SetSourceInputPortInternal(ref PlayableOutputHandle handle, int port);

	internal float GetWeight()
	{
		return GetWeightInternal(ref this);
	}

	internal void SetWeight(float value)
	{
		SetWeightInternal(ref this, value);
	}

	internal static void SetWeightInternal(ref PlayableOutputHandle handle, float weight)
	{
		INTERNAL_CALL_SetWeightInternal(ref handle, weight);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void INTERNAL_CALL_SetWeightInternal(ref PlayableOutputHandle handle, float weight);

	internal static float GetWeightInternal(ref PlayableOutputHandle handle)
	{
		return INTERNAL_CALL_GetWeightInternal(ref handle);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern float INTERNAL_CALL_GetWeightInternal(ref PlayableOutputHandle handle);

	public override int GetHashCode()
	{
		return m_Handle.GetHashCode() ^ m_Version.GetHashCode();
	}

	public static bool operator ==(PlayableOutputHandle lhs, PlayableOutputHandle rhs)
	{
		return CompareVersion(lhs, rhs);
	}

	public static bool operator !=(PlayableOutputHandle lhs, PlayableOutputHandle rhs)
	{
		return !CompareVersion(lhs, rhs);
	}

	public override bool Equals(object p)
	{
		return p is PlayableOutputHandle && CompareVersion(this, (PlayableOutputHandle)p);
	}

	internal static bool CompareVersion(PlayableOutputHandle lhs, PlayableOutputHandle rhs)
	{
		return lhs.m_Handle == rhs.m_Handle && lhs.m_Version == rhs.m_Version;
	}
}

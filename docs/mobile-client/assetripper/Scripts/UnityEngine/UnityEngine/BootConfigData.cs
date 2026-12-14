using System;
using System.Runtime.CompilerServices;
using UnityEngine.Scripting;

namespace UnityEngine;

internal sealed class BootConfigData
{
	private IntPtr m_Ptr;

	private BootConfigData(IntPtr nativeHandle)
	{
		if (nativeHandle == IntPtr.Zero)
		{
			throw new ArgumentException("native handle can not be null");
		}
		m_Ptr = nativeHandle;
	}

	public void AddKey(string key)
	{
		Append(m_Ptr, key, null);
	}

	public void Append(string key, string value)
	{
		Append(m_Ptr, key, value);
	}

	public void Set(string key, string value)
	{
		Set(m_Ptr, key, value);
	}

	private static BootConfigData Wrap(IntPtr nativeHandle)
	{
		return new BootConfigData(nativeHandle);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void Append(IntPtr nativeHandle, string key, string val);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void Set(IntPtr nativeHandle, string key, string val);
}

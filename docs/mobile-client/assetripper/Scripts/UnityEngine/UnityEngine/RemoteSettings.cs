using System;
using System.Diagnostics;
using System.Runtime.CompilerServices;
using System.Threading;
using UnityEngine.Internal;
using UnityEngine.Scripting;

namespace UnityEngine;

public static class RemoteSettings
{
	public delegate void UpdatedEventHandler();

	[DebuggerBrowsable(DebuggerBrowsableState.Never)]
	private static UpdatedEventHandler Updated__BackingField;

	public static event UpdatedEventHandler Updated
	{
		add
		{
			UpdatedEventHandler updatedEventHandler = Updated__BackingField;
			UpdatedEventHandler updatedEventHandler2;
			do
			{
				updatedEventHandler2 = updatedEventHandler;
				updatedEventHandler = Interlocked.CompareExchange(ref Updated__BackingField, (UpdatedEventHandler)Delegate.Combine(updatedEventHandler2, value), updatedEventHandler);
			}
			while ((object)updatedEventHandler != updatedEventHandler2);
		}
		remove
		{
			UpdatedEventHandler updatedEventHandler = Updated__BackingField;
			UpdatedEventHandler updatedEventHandler2;
			do
			{
				updatedEventHandler2 = updatedEventHandler;
				updatedEventHandler = Interlocked.CompareExchange(ref Updated__BackingField, (UpdatedEventHandler)Delegate.Remove(updatedEventHandler2, value), updatedEventHandler);
			}
			while ((object)updatedEventHandler != updatedEventHandler2);
		}
	}

	[RequiredByNativeCode]
	public static void CallOnUpdate()
	{
		Updated__BackingField?.Invoke();
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	public static extern void ForceUpdate();

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	public static extern int GetInt(string key, [DefaultValue("0")] int defaultValue);

	[ExcludeFromDocs]
	public static int GetInt(string key)
	{
		int defaultValue = 0;
		return GetInt(key, defaultValue);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	public static extern float GetFloat(string key, [DefaultValue("0.0F")] float defaultValue);

	[ExcludeFromDocs]
	public static float GetFloat(string key)
	{
		float defaultValue = 0f;
		return GetFloat(key, defaultValue);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	public static extern string GetString(string key, [DefaultValue("\"\"")] string defaultValue);

	[ExcludeFromDocs]
	public static string GetString(string key)
	{
		string defaultValue = "";
		return GetString(key, defaultValue);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	public static extern bool GetBool(string key, [DefaultValue("false")] bool defaultValue);

	[ExcludeFromDocs]
	public static bool GetBool(string key)
	{
		bool defaultValue = false;
		return GetBool(key, defaultValue);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	public static extern bool HasKey(string key);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	public static extern int GetCount();

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	public static extern string[] GetKeys();
}

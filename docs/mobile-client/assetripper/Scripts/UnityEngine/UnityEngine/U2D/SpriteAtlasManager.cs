using System;
using System.Diagnostics;
using System.Runtime.CompilerServices;
using System.Threading;
using UnityEngine.Scripting;

namespace UnityEngine.U2D;

public sealed class SpriteAtlasManager
{
	public delegate void RequestAtlasCallback(string tag, Action<SpriteAtlas> action);

	[DebuggerBrowsable(DebuggerBrowsableState.Never)]
	private static RequestAtlasCallback atlasRequested__BackingField = null;

	public static event RequestAtlasCallback atlasRequested
	{
		add
		{
			RequestAtlasCallback requestAtlasCallback = atlasRequested__BackingField;
			RequestAtlasCallback requestAtlasCallback2;
			do
			{
				requestAtlasCallback2 = requestAtlasCallback;
				requestAtlasCallback = Interlocked.CompareExchange(ref atlasRequested__BackingField, (RequestAtlasCallback)Delegate.Combine(requestAtlasCallback2, value), requestAtlasCallback);
			}
			while ((object)requestAtlasCallback != requestAtlasCallback2);
		}
		remove
		{
			RequestAtlasCallback requestAtlasCallback = atlasRequested__BackingField;
			RequestAtlasCallback requestAtlasCallback2;
			do
			{
				requestAtlasCallback2 = requestAtlasCallback;
				requestAtlasCallback = Interlocked.CompareExchange(ref atlasRequested__BackingField, (RequestAtlasCallback)Delegate.Remove(requestAtlasCallback2, value), requestAtlasCallback);
			}
			while ((object)requestAtlasCallback != requestAtlasCallback2);
		}
	}

	[RequiredByNativeCode]
	private static bool RequestAtlas(string tag)
	{
		if (atlasRequested__BackingField != null)
		{
			atlasRequested__BackingField(tag, Register);
			return true;
		}
		return false;
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	internal static extern void Register(SpriteAtlas spriteAtlas);
}

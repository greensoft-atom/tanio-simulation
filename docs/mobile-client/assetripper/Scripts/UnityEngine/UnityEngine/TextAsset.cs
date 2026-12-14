using System.Runtime.CompilerServices;
using UnityEngine.Scripting;

namespace UnityEngine;

public class TextAsset : Object
{
	public extern string text
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
	}

	public extern byte[] bytes
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
	}

	public TextAsset()
	{
		Internal_CreateTextAsset(this);
	}

	public override string ToString()
	{
		return text;
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void Internal_CreateTextAsset([Writable] TextAsset mono);
}

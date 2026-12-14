using System.Runtime.CompilerServices;
using UnityEngine.Bindings;

namespace UnityEngine;

internal class PropertyNameUtils
{
	public static PropertyName PropertyNameFromString([Unmarshalled] string name)
	{
		PropertyNameFromString_Injected(name, out var ret);
		return ret;
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	private static extern void PropertyNameFromString_Injected(string name, out PropertyName ret);
}

using System.Runtime.CompilerServices;
using UnityEngine.Scripting;

namespace UnityEngine;

[UsedByNativeCode]
public struct Hash128(uint u32_0, uint u32_1, uint u32_2, uint u32_3)
{
	private uint m_u32_0 = u32_0;

	private uint m_u32_1 = u32_1;

	private uint m_u32_2 = u32_2;

	private uint m_u32_3 = u32_3;

	public bool isValid => m_u32_0 != 0 || m_u32_1 != 0 || m_u32_2 != 0 || m_u32_3 != 0;

	public override string ToString()
	{
		return Internal_Hash128ToString(m_u32_0, m_u32_1, m_u32_2, m_u32_3);
	}

	public static Hash128 Parse(string hashString)
	{
		INTERNAL_CALL_Parse(hashString, out var value);
		return value;
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void INTERNAL_CALL_Parse(string hashString, out Hash128 value);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	internal static extern string Internal_Hash128ToString(uint d0, uint d1, uint d2, uint d3);

	public override bool Equals(object obj)
	{
		return obj is Hash128 && this == (Hash128)obj;
	}

	public override int GetHashCode()
	{
		return m_u32_0.GetHashCode() ^ m_u32_1.GetHashCode() ^ m_u32_2.GetHashCode() ^ m_u32_3.GetHashCode();
	}

	public static bool operator ==(Hash128 hash1, Hash128 hash2)
	{
		return hash1.m_u32_0 == hash2.m_u32_0 && hash1.m_u32_1 == hash2.m_u32_1 && hash1.m_u32_2 == hash2.m_u32_2 && hash1.m_u32_3 == hash2.m_u32_3;
	}

	public static bool operator !=(Hash128 hash1, Hash128 hash2)
	{
		return !(hash1 == hash2);
	}
}

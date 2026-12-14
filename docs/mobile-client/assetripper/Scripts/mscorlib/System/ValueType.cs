using System.Runtime.CompilerServices;
using System.Runtime.InteropServices;

namespace System;

/// <summary>Provides the base class for value types.</summary>
/// <filterpriority>2</filterpriority>
[Serializable]
[ComVisible(true)]
public abstract class ValueType
{
	/// <summary>Initializes a new instance of the <see cref="T:System.ValueType" /> class. </summary>
	protected ValueType()
	{
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	private static extern bool InternalEquals(object o1, object o2, out object[] fields);

	internal static bool DefaultEquals(object o1, object o2)
	{
		if (o2 == null)
		{
			return false;
		}
		bool result = InternalEquals(o1, o2, out var fields);
		if (fields == null)
		{
			return result;
		}
		for (int i = 0; i < fields.Length; i += 2)
		{
			object obj = fields[i];
			object obj2 = fields[i + 1];
			if (obj == null)
			{
				if (obj2 != null)
				{
					return false;
				}
			}
			else if (!obj.Equals(obj2))
			{
				return false;
			}
		}
		return true;
	}

	/// <summary>Indicates whether this instance and a specified object are equal.</summary>
	/// <returns>true if <paramref name="obj" /> and this instance are the same type and represent the same value; otherwise, false.</returns>
	/// <param name="obj">Another object to compare to. </param>
	/// <filterpriority>2</filterpriority>
	public override bool Equals(object obj)
	{
		return DefaultEquals(this, obj);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	internal static extern int InternalGetHashCode(object o, out object[] fields);

	/// <summary>Returns the hash code for this instance.</summary>
	/// <returns>A 32-bit signed integer that is the hash code for this instance.</returns>
	/// <filterpriority>2</filterpriority>
	public override int GetHashCode()
	{
		int num = InternalGetHashCode(this, out var fields);
		if (fields != null)
		{
			for (int i = 0; i < fields.Length; i++)
			{
				if (fields[i] != null)
				{
					num ^= fields[i].GetHashCode();
				}
			}
		}
		return num;
	}

	/// <summary>Returns the fully qualified type name of this instance.</summary>
	/// <returns>A <see cref="T:System.String" /> containing a fully qualified type name.</returns>
	/// <filterpriority>2</filterpriority>
	public override string ToString()
	{
		return GetType().FullName;
	}
}

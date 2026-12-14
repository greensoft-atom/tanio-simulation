using System.Runtime.InteropServices;

namespace System.Reflection;

/// <summary>Discovers the attributes of a local variable and provides access to local variable metadata.</summary>
[ComVisible(true)]
public class LocalVariableInfo
{
	internal Type type;

	internal bool is_pinned;

	internal ushort position;

	/// <summary>Gets a <see cref="T:System.Boolean" /> value indicating whether the object referred to by the local variable is pinned in memory.</summary>
	/// <returns>true if the object referred to by the variable is pinned in memory; otherwise, false.</returns>
	public virtual bool IsPinned => is_pinned;

	/// <summary>Gets the index of the local variable within the method body.</summary>
	/// <returns>An integer value that represents the order of declaration of the local variable within the method body.</returns>
	public virtual int LocalIndex => position;

	/// <summary>Gets the type of the local variable.</summary>
	/// <returns>A <see cref="T:System.Type" /> object that represents the type of the local variable.</returns>
	public virtual Type LocalType => type;

	internal LocalVariableInfo()
	{
	}

	/// <summary>Returns a user-readable string that describes the local variable.</summary>
	/// <returns>A string that displays information about the local variable, including the type name, index, and pinned status.</returns>
	public override string ToString()
	{
		if (is_pinned)
		{
			return $"{type} ({position}) (pinned)";
		}
		return $"{type} ({position})";
	}
}

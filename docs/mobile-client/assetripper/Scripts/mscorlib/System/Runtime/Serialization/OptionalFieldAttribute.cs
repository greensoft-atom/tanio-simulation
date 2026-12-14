using System.Runtime.InteropServices;

namespace System.Runtime.Serialization;

/// <summary>Specifies that a field can be missing from a serialization stream so that the <see cref="T:System.Runtime.Serialization.Formatters.Binary.BinaryFormatter" /> and the <see cref="T:System.Runtime.Serialization.Formatters.Soap.SoapFormatter" /> does not throw an exception. </summary>
[ComVisible(true)]
[AttributeUsage(AttributeTargets.Field, Inherited = false)]
public sealed class OptionalFieldAttribute : Attribute
{
	private int version_added;

	/// <summary>This property is unused and is reserved.</summary>
	/// <returns>This property is reserved.</returns>
	public int VersionAdded
	{
		get
		{
			return version_added;
		}
		set
		{
			version_added = value;
		}
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.Runtime.Serialization.OptionalFieldAttribute" /> class. </summary>
	public OptionalFieldAttribute()
	{
	}
}

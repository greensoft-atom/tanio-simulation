using System.Runtime.InteropServices;

namespace System.Runtime.Serialization;

/// <summary>When applied to a method, specifies that the method is called after serialization of an object graph.</summary>
[ComVisible(true)]
[AttributeUsage(AttributeTargets.Method, Inherited = false)]
public sealed class OnSerializedAttribute : Attribute
{
	/// <summary>Initializes a new instance of the <see cref="T:System.Runtime.Serialization.OnSerializedAttribute" /> class. </summary>
	public OnSerializedAttribute()
	{
	}
}

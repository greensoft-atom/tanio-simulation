using System.Runtime.InteropServices;

namespace System.Reflection;

/// <summary>Defines a copyright custom attribute for an assembly manifest.</summary>
[ComVisible(true)]
[AttributeUsage(AttributeTargets.Assembly, Inherited = false)]
public sealed class AssemblyCopyrightAttribute : Attribute
{
	private string name;

	/// <summary>Gets copyright information.</summary>
	/// <returns>A string containing the copyright information.</returns>
	public string Copyright => name;

	/// <summary>Initializes a new instance of the <see cref="T:System.Reflection.AssemblyCopyrightAttribute" /> class.</summary>
	/// <param name="copyright">The copyright information. </param>
	public AssemblyCopyrightAttribute(string copyright)
	{
		name = copyright;
	}
}

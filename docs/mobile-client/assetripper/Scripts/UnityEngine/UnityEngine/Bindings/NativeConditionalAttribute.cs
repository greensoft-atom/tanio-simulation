using System;

namespace UnityEngine.Bindings;

[AttributeUsage(AttributeTargets.Class | AttributeTargets.Struct | AttributeTargets.Method | AttributeTargets.Property)]
internal class NativeConditionalAttribute : Attribute, IBindingsAttribute
{
	public string Condition { get; set; }

	public bool Enabled { get; set; }

	public NativeConditionalAttribute()
	{
	}

	public NativeConditionalAttribute(string condition)
	{
		Condition = condition;
		Enabled = true;
	}

	public NativeConditionalAttribute(bool enabled)
	{
		Enabled = enabled;
	}

	public NativeConditionalAttribute(string condition, bool enabled)
		: this(condition)
	{
		Enabled = enabled;
	}
}

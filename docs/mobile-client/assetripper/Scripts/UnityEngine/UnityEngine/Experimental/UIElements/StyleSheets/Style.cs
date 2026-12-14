namespace UnityEngine.Experimental.UIElements.StyleSheets;

public struct Style<T>
{
	internal int specificity;

	public T value;

	private static readonly Style<T> defaultStyle = default;

	public static Style<T> nil => defaultStyle;

	public Style(T value)
	{
		this.value = value;
		specificity = 0;
	}

	internal Style(T value, int specifity)
	{
		this.value = value;
		specificity = specifity;
	}

	public T GetSpecifiedValueOrDefault(T defaultValue)
	{
		if (specificity > 0)
		{
			defaultValue = value;
		}
		return defaultValue;
	}

	public static implicit operator T(Style<T> sp)
	{
		return sp.value;
	}

	internal void Apply(Style<T> other, StylePropertyApplyMode mode)
	{
		switch (mode)
		{
		case StylePropertyApplyMode.Copy:
			value = other.value;
			specificity = other.specificity;
			break;
		case StylePropertyApplyMode.CopyIfMoreSpecific:
			if (other.specificity >= specificity)
			{
				value = other.value;
				specificity = other.specificity;
			}
			break;
		case StylePropertyApplyMode.CopyIfNotInline:
			if (specificity < int.MaxValue)
			{
				value = other.value;
				specificity = other.specificity;
			}
			break;
		}
	}

	public static implicit operator Style<T>(T value)
	{
		return new Style<T>(value);
	}

	public static Style<T> Create(T value)
	{
		return new Style<T>(value, int.MaxValue);
	}

	public override string ToString()
	{
		return string.Format("[StyleProperty<{2}>: specifity={0}, value={1}]", specificity, value, typeof(T).Name);
	}
}

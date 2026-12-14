using System;

namespace UnityEngine.StyleSheets;

[Serializable]
internal struct StyleSelectorPart
{
	[SerializeField]
	private string m_Value;

	[SerializeField]
	private StyleSelectorType m_Type;

	public string value
	{
		get
		{
			return m_Value;
		}
		internal set
		{
			m_Value = value;
		}
	}

	public StyleSelectorType type
	{
		get
		{
			return m_Type;
		}
		internal set
		{
			m_Type = value;
		}
	}

	public override string ToString()
	{
		return $"[StyleSelectorPart: value={value}, type={type}]";
	}
}

using System.Runtime.InteropServices;
using System.Runtime.Serialization;
using System.Text;

namespace System.Globalization;

/// <summary>Defines text properties and behaviors, such as casing, that are specific to a writing system. </summary>
[Serializable]
[ComVisible(true)]
[MonoTODO("IDeserializationCallback isn't implemented.")]
public class TextInfo : ICloneable, IDeserializationCallback
{
	private struct Data
	{
		public int ansi;

		public int ebcdic;

		public int mac;

		public int oem;

		public byte list_sep;
	}

	private string m_listSeparator;

	private bool m_isReadOnly;

	private string customCultureName;

	[NonSerialized]
	private int m_nDataItem;

	private bool m_useUserOverride;

	private int m_win32LangID;

	[NonSerialized]
	private readonly CultureInfo ci;

	[NonSerialized]
	private readonly bool handleDotI;

	[NonSerialized]
	private readonly Data data;

	/// <summary>Gets the American National Standards Institute (ANSI) code page used by the writing system represented by the current <see cref="T:System.Globalization.TextInfo" />.</summary>
	/// <returns>The ANSI code page used by the writing system represented by the current <see cref="T:System.Globalization.TextInfo" />.</returns>
	public virtual int ANSICodePage
	{
		get
		{
			Data data = this.data;
			return data.ansi;
		}
	}

	/// <summary>Gets the Extended Binary Coded Decimal Interchange Code (EBCDIC) code page used by the writing system represented by the current <see cref="T:System.Globalization.TextInfo" />.</summary>
	/// <returns>The EBCDIC code page used by the writing system represented by the current <see cref="T:System.Globalization.TextInfo" />.</returns>
	public virtual int EBCDICCodePage
	{
		get
		{
			Data data = this.data;
			return data.ebcdic;
		}
	}

	/// <summary>Gets the culture identifier for the culture associated with the current <see cref="T:System.Globalization.TextInfo" /> object.</summary>
	/// <returns>A number that identifies the culture from which the current <see cref="T:System.Globalization.TextInfo" /> object was created.</returns>
	[ComVisible(false)]
	public int LCID => m_win32LangID;

	/// <summary>Gets or sets the string that separates items in a list.</summary>
	/// <returns>The string that separates items in a list.</returns>
	/// <exception cref="T:System.ArgumentNullException">The value in a set operation is null.</exception>
	/// <exception cref="T:System.InvalidOperationException">In a set operation, the current <see cref="T:System.Globalization.TextInfo" /> object is read-only.</exception>
	public virtual string ListSeparator
	{
		get
		{
			if (m_listSeparator == null)
			{
				Data data = this.data;
				m_listSeparator = ((char)data.list_sep).ToString();
			}
			return m_listSeparator;
		}
		[ComVisible(false)]
		set
		{
			m_listSeparator = value;
		}
	}

	/// <summary>Gets the Macintosh code page used by the writing system represented by the current <see cref="T:System.Globalization.TextInfo" />.</summary>
	/// <returns>The Macintosh code page used by the writing system represented by the current <see cref="T:System.Globalization.TextInfo" />.</returns>
	public virtual int MacCodePage
	{
		get
		{
			Data data = this.data;
			return data.mac;
		}
	}

	/// <summary>Gets the original equipment manufacturer (OEM) code page used by the writing system represented by the current <see cref="T:System.Globalization.TextInfo" />.</summary>
	/// <returns>The OEM code page used by the writing system represented by the current <see cref="T:System.Globalization.TextInfo" />.</returns>
	public virtual int OEMCodePage
	{
		get
		{
			Data data = this.data;
			return data.oem;
		}
	}

	/// <summary>Gets the name of the culture associated with the current <see cref="T:System.Globalization.TextInfo" /> object.</summary>
	/// <returns>The name of a culture. </returns>
	[ComVisible(false)]
	public string CultureName
	{
		get
		{
			if (customCultureName == null)
			{
				customCultureName = ci.Name;
			}
			return customCultureName;
		}
	}

	/// <summary>Gets a value indicating whether the current <see cref="T:System.Globalization.TextInfo" /> object is read-only.</summary>
	/// <returns>true if the current <see cref="T:System.Globalization.TextInfo" /> object is read-only; otherwise, false.</returns>
	[ComVisible(false)]
	public bool IsReadOnly => m_isReadOnly;

	/// <summary>Gets a value indicating whether the current <see cref="T:System.Globalization.TextInfo" /> object represents a writing system where text flows from right to left.</summary>
	/// <returns>true if text flows from right to left; otherwise, false.</returns>
	[ComVisible(false)]
	public bool IsRightToLeft
	{
		get
		{
			int win32LangID = m_win32LangID;
			if (win32LangID == 1 || win32LangID == 13 || win32LangID == 32 || win32LangID == 41 || win32LangID == 90 || win32LangID == 101 || win32LangID == 1025 || win32LangID == 1037 || win32LangID == 1056 || win32LangID == 1065 || win32LangID == 1114 || win32LangID == 1125 || win32LangID == 2049 || win32LangID == 3073 || win32LangID == 4097 || win32LangID == 5121 || win32LangID == 6145 || win32LangID == 7169 || win32LangID == 8193 || win32LangID == 9217 || win32LangID == 10241 || win32LangID == 11265 || win32LangID == 12289 || win32LangID == 13313 || win32LangID == 14337 || win32LangID == 15361 || win32LangID == 16385)
			{
				return true;
			}
			return false;
		}
	}

	internal unsafe TextInfo(CultureInfo ci, int lcid, void* data, bool read_only)
	{
		m_isReadOnly = read_only;
		m_win32LangID = lcid;
		this.ci = ci;
		if (data != null)
		{
			this.data = *(Data*)data;
		}
		else
		{
			this.data = default;
			this.data.list_sep = 44;
		}
		CultureInfo cultureInfo = ci;
		while (cultureInfo.Parent != null && cultureInfo.Parent.LCID != 127 && cultureInfo.Parent != cultureInfo)
		{
			cultureInfo = cultureInfo.Parent;
		}
		if (cultureInfo != null)
		{
			int lCID = cultureInfo.LCID;
			if (lCID == 31 || lCID == 44)
			{
				handleDotI = true;
			}
		}
	}

	private TextInfo(TextInfo textInfo)
	{
		m_win32LangID = textInfo.m_win32LangID;
		m_nDataItem = textInfo.m_nDataItem;
		m_useUserOverride = textInfo.m_useUserOverride;
		m_listSeparator = textInfo.ListSeparator;
		customCultureName = textInfo.CultureName;
		ci = textInfo.ci;
		handleDotI = textInfo.handleDotI;
		data = textInfo.data;
	}

	/// <summary>Raises the deserialization event when deserialization is complete.</summary>
	/// <param name="sender">The source of the deserialization event. </param>
	[MonoTODO]
	void IDeserializationCallback.OnDeserialization(object sender)
	{
	}

	/// <summary>Determines whether the specified object represents the same writing system as the current <see cref="T:System.Globalization.TextInfo" /> object.</summary>
	/// <returns>true if <paramref name="obj" /> represents the same writing system as the current <see cref="T:System.Globalization.TextInfo" />; otherwise, false.</returns>
	/// <param name="obj">The object to compare with the current <see cref="T:System.Globalization.TextInfo" />. </param>
	public override bool Equals(object obj)
	{
		if (obj == null)
		{
			return false;
		}
		if (!(obj is TextInfo textInfo))
		{
			return false;
		}
		if (textInfo.m_win32LangID != m_win32LangID)
		{
			return false;
		}
		if (textInfo.ci != ci)
		{
			return false;
		}
		return true;
	}

	/// <summary>Serves as a hash function for the current <see cref="T:System.Globalization.TextInfo" />, suitable for hashing algorithms and data structures, such as a hash table.</summary>
	/// <returns>A hash code for the current <see cref="T:System.Globalization.TextInfo" />.</returns>
	public override int GetHashCode()
	{
		return m_win32LangID;
	}

	/// <summary>Returns a string that represents the current <see cref="T:System.Globalization.TextInfo" />.</summary>
	/// <returns>A string that represents the current <see cref="T:System.Globalization.TextInfo" />.</returns>
	public override string ToString()
	{
		return "TextInfo - " + m_win32LangID;
	}

	/// <summary>Converts the specified string to titlecase.</summary>
	/// <returns>The specified string converted to titlecase.</returns>
	/// <param name="str">The string to convert to titlecase. </param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="str" /> is null. </exception>
	public string ToTitleCase(string str)
	{
		if (str == null)
		{
			throw new ArgumentNullException("str");
		}
		StringBuilder stringBuilder = null;
		int num = 0;
		int num2 = 0;
		while (num < str.Length)
		{
			if (!char.IsLetter(str[num++]))
			{
				continue;
			}
			num--;
			char c = ToTitleCase(str[num]);
			bool flag = true;
			if (c == str[num])
			{
				flag = false;
				bool flag2 = true;
				int num3 = num;
				while (++num < str.Length && !char.IsWhiteSpace(str[num]))
				{
					c = ToTitleCase(str[num]);
					if (c != str[num])
					{
						flag2 = false;
						break;
					}
				}
				if (flag2)
				{
					continue;
				}
				num = num3;
				while (++num < str.Length && !char.IsWhiteSpace(str[num]))
				{
					if (ToLower(str[num]) != str[num])
					{
						flag = true;
						num = num3;
						break;
					}
				}
			}
			if (flag)
			{
				if (stringBuilder == null)
				{
					stringBuilder = new StringBuilder(str.Length);
				}
				stringBuilder.Append(str, num2, num - num2);
				stringBuilder.Append(ToTitleCase(str[num]));
				num2 = num + 1;
				while (++num < str.Length && !char.IsWhiteSpace(str[num]))
				{
					stringBuilder.Append(ToLower(str[num]));
				}
				num2 = num;
			}
		}
		stringBuilder?.Append(str, num2, str.Length - num2);
		return (stringBuilder == null) ? str : stringBuilder.ToString();
	}

	/// <summary>Converts the specified character to lowercase.</summary>
	/// <returns>The specified character converted to lowercase.</returns>
	/// <param name="c">The character to convert to lowercase. </param>
	public virtual char ToLower(char c)
	{
		if (c < '@' || ('`' < c && c < '\u0080'))
		{
			return c;
		}
		if ('A' <= c && c <= 'Z' && (!handleDotI || c != 'I'))
		{
			return (char)(c + 32);
		}
		if (ci == null || ci.LCID == 127)
		{
			return char.ToLowerInvariant(c);
		}
		switch (c)
		{
		case 'I':
			if (handleDotI)
			{
				return 'ı';
			}
			break;
		case 'İ':
			return 'i';
		case 'ǅ':
			return 'ǆ';
		case 'ǈ':
			return 'ǉ';
		case 'ǋ':
			return 'ǌ';
		case 'ǲ':
			return 'ǳ';
		case 'ϒ':
			return 'υ';
		case 'ϓ':
			return 'ύ';
		case 'ϔ':
			return 'ϋ';
		}
		return char.ToLowerInvariant(c);
	}

	/// <summary>Converts the specified character to uppercase.</summary>
	/// <returns>The specified character converted to uppercase.</returns>
	/// <param name="c">The character to convert to uppercase. </param>
	public virtual char ToUpper(char c)
	{
		if (c < '`')
		{
			return c;
		}
		if ('a' <= c && c <= 'z' && (!handleDotI || c != 'i'))
		{
			return (char)(c - 32);
		}
		if (ci == null || ci.LCID == 127)
		{
			return char.ToUpperInvariant(c);
		}
		switch (c)
		{
		case 'i':
			if (handleDotI)
			{
				return 'İ';
			}
			break;
		case 'ı':
			return 'I';
		case 'ǅ':
			return 'Ǆ';
		case 'ǈ':
			return 'Ǉ';
		case 'ǋ':
			return 'Ǌ';
		case 'ǲ':
			return 'Ǳ';
		case 'ΐ':
			return 'Ϊ';
		case 'ΰ':
			return 'Ϋ';
		case 'ϐ':
			return 'Β';
		case 'ϑ':
			return 'Θ';
		case 'ϕ':
			return 'Φ';
		case 'ϖ':
			return 'Π';
		case 'ϰ':
			return 'Κ';
		case 'ϱ':
			return 'Ρ';
		}
		return char.ToUpperInvariant(c);
	}

	private char ToTitleCase(char c)
	{
		switch (c)
		{
		case 'Ǆ':
		case 'ǅ':
		case 'ǆ':
			return 'ǅ';
		case 'Ǉ':
		case 'ǈ':
		case 'ǉ':
			return 'ǈ';
		case 'Ǌ':
		case 'ǋ':
		case 'ǌ':
			return 'ǋ';
		case 'Ǳ':
		case 'ǲ':
		case 'ǳ':
			return 'ǲ';
		default:
			if (('ⅰ' <= c && c <= 'ⅿ') || ('ⓐ' <= c && c <= 'ⓩ'))
			{
				return c;
			}
			return ToUpper(c);
		}
	}

	/// <summary>Converts the specified string to lowercase.</summary>
	/// <returns>The specified string converted to lowercase.</returns>
	/// <param name="str">The string to convert to lowercase. </param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="str" /> is null. </exception>
	public unsafe virtual string ToLower(string str)
	{
		if (str == null)
		{
			throw new ArgumentNullException("str");
		}
		if (str.Length == 0)
		{
			return string.Empty;
		}
		string text = string.InternalAllocateStr(str.Length);
		fixed (char* ptr = str)
		{
			fixed (char* ptr2 = text)
			{
				char* ptr3 = ptr2;
				char* ptr4 = ptr;
				for (int i = 0; i < str.Length; i++)
				{
					*ptr3 = ToLower(*ptr4);
					ptr4++;
					ptr3++;
				}
			}
		}
		return text;
	}

	/// <summary>Converts the specified string to uppercase.</summary>
	/// <returns>The specified string converted to uppercase.</returns>
	/// <param name="str">The string to convert to uppercase. </param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="str" /> is null. </exception>
	public unsafe virtual string ToUpper(string str)
	{
		if (str == null)
		{
			throw new ArgumentNullException("str");
		}
		if (str.Length == 0)
		{
			return string.Empty;
		}
		string text = string.InternalAllocateStr(str.Length);
		fixed (char* ptr = str)
		{
			fixed (char* ptr2 = text)
			{
				char* ptr3 = ptr2;
				char* ptr4 = ptr;
				for (int i = 0; i < str.Length; i++)
				{
					*ptr3 = ToUpper(*ptr4);
					ptr4++;
					ptr3++;
				}
			}
		}
		return text;
	}

	/// <summary>Returns a read-only version of the specified <see cref="T:System.Globalization.TextInfo" /> object.</summary>
	/// <returns>The <see cref="T:System.Globalization.TextInfo" /> object specified by the <paramref name="textInfo" /> parameter, if <paramref name="textInfo" /> is read-only.-or-A read-only memberwise clone of the <see cref="T:System.Globalization.TextInfo" /> object specified by <paramref name="textInfo" />, if <paramref name="textInfo" /> is not read-only.</returns>
	/// <param name="textInfo">A <see cref="T:System.Globalization.TextInfo" /> object.</param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="textInfo" /> is null.</exception>
	[ComVisible(false)]
	public static TextInfo ReadOnly(TextInfo textInfo)
	{
		if (textInfo == null)
		{
			throw new ArgumentNullException("textInfo");
		}
		TextInfo textInfo2 = new TextInfo(textInfo);
		textInfo2.m_isReadOnly = true;
		return textInfo2;
	}

	/// <summary>Creates a new object that is a copy of the current <see cref="T:System.Globalization.TextInfo" /> object.</summary>
	/// <returns>A new instance of <see cref="T:System.Object" /> that is the memberwise clone of the current <see cref="T:System.Globalization.TextInfo" /> object.</returns>
	[ComVisible(false)]
	public virtual object Clone()
	{
		return new TextInfo(this);
	}
}

using System.Globalization;
using System.Runtime.InteropServices;
using System.Threading;

namespace System;

/// <summary>Represents a 64-bit signed integer.</summary>
/// <filterpriority>1</filterpriority>
[Serializable]
[ComVisible(true)]
public struct Int64 : IFormattable, IConvertible, IComparable, IComparable<long>, IEquatable<long>
{
	/// <summary>Represents the largest possible value of an Int64. This field is constant.</summary>
	/// <filterpriority>1</filterpriority>
	public const long MaxValue = 9223372036854775807L;

	/// <summary>Represents the smallest possible value of an Int64. This field is constant.</summary>
	/// <filterpriority>1</filterpriority>
	public const long MinValue = -9223372036854775808L;

	internal long m_value;

	/// <summary>For a description of this member, see <see cref="M:System.IConvertible.ToBoolean(System.IFormatProvider)" />. </summary>
	/// <returns>true if the value of the current instance is not zero; otherwise, false.</returns>
	/// <param name="provider">This parameter is ignored.</param>
	bool IConvertible.ToBoolean(IFormatProvider provider)
	{
		return Convert.ToBoolean(this);
	}

	/// <summary>For a description of this member, see <see cref="M:System.IConvertible.ToByte(System.IFormatProvider)" />. </summary>
	/// <returns>The value of the current instance, converted to a <see cref="T:System.Byte" />.</returns>
	/// <param name="provider">This parameter is ignored.</param>
	byte IConvertible.ToByte(IFormatProvider provider)
	{
		return Convert.ToByte(this);
	}

	/// <summary>For a description of this member, see <see cref="M:System.IConvertible.ToChar(System.IFormatProvider)" />. </summary>
	/// <returns>The value of the current instance, converted to a <see cref="T:System.Char" />.</returns>
	/// <param name="provider">This parameter is ignored.</param>
	char IConvertible.ToChar(IFormatProvider provider)
	{
		return Convert.ToChar(this);
	}

	/// <summary>This conversion is not supported. Attempting to use this method throws an <see cref="T:System.InvalidCastException" />. </summary>
	/// <returns>This conversion is not supported. No value is returned.</returns>
	/// <param name="provider">This parameter is ignored.</param>
	/// <exception cref="T:System.InvalidCastException">In all cases.</exception>
	DateTime IConvertible.ToDateTime(IFormatProvider provider)
	{
		return Convert.ToDateTime(this);
	}

	/// <summary>For a description of this member, see <see cref="M:System.IConvertible.ToDecimal(System.IFormatProvider)" />. </summary>
	/// <returns>The value of the current instance, converted to a <see cref="T:System.Decimal" />.</returns>
	/// <param name="provider">This parameter is ignored.</param>
	decimal IConvertible.ToDecimal(IFormatProvider provider)
	{
		return Convert.ToDecimal(this);
	}

	/// <summary>For a description of this member, see <see cref="M:System.IConvertible.ToDouble(System.IFormatProvider)" />. </summary>
	/// <returns>The value of the current instance, converted to a <see cref="T:System.Double" />.</returns>
	/// <param name="provider">This parameter is ignored.</param>
	double IConvertible.ToDouble(IFormatProvider provider)
	{
		return Convert.ToDouble(this);
	}

	/// <summary>For a description of this member, see <see cref="M:System.IConvertible.ToInt16(System.IFormatProvider)" />. </summary>
	/// <returns>The value of the current instance, converted to an <see cref="T:System.Int16" />.</returns>
	/// <param name="provider">This parameter is ignored.</param>
	short IConvertible.ToInt16(IFormatProvider provider)
	{
		return Convert.ToInt16(this);
	}

	/// <summary>For a description of this member, see <see cref="M:System.IConvertible.ToInt32(System.IFormatProvider)" />. </summary>
	/// <returns>The value of the current instance, converted to an <see cref="T:System.Int32" />.</returns>
	/// <param name="provider">This parameter is ignored.</param>
	int IConvertible.ToInt32(IFormatProvider provider)
	{
		return Convert.ToInt32(this);
	}

	/// <summary>For a description of this member, see <see cref="M:System.IConvertible.ToInt64(System.IFormatProvider)" />. </summary>
	/// <returns>The value of the current instance, unchanged.</returns>
	/// <param name="provider">This parameter is ignored.</param>
	long IConvertible.ToInt64(IFormatProvider provider)
	{
		return Convert.ToInt64(this);
	}

	/// <summary>For a description of this member, see <see cref="M:System.IConvertible.ToSByte(System.IFormatProvider)" />. </summary>
	/// <returns>The value of the current instance, converted to an <see cref="T:System.SByte" />.</returns>
	/// <param name="provider">This parameter is ignored.</param>
	sbyte IConvertible.ToSByte(IFormatProvider provider)
	{
		return Convert.ToSByte(this);
	}

	/// <summary>For a description of this member, see <see cref="M:System.IConvertible.ToSingle(System.IFormatProvider)" />. </summary>
	/// <returns>The value of the current instance, converted to a <see cref="T:System.Single" />.</returns>
	/// <param name="provider">This parameter is ignored.</param>
	float IConvertible.ToSingle(IFormatProvider provider)
	{
		return Convert.ToSingle(this);
	}

	/// <summary>For a description of this member, see <see cref="M:System.IConvertible.ToType(System.Type,System.IFormatProvider)" />. </summary>
	/// <returns>The value of the current instance, converted to <paramref name="type" />.</returns>
	/// <param name="type">The type to which to convert this <see cref="T:System.Int64" /> value.</param>
	/// <param name="provider">An <see cref="T:System.IFormatProvider" /> implementation that provides information about the format of the returned value.</param>
	object IConvertible.ToType(Type targetType, IFormatProvider provider)
	{
		if (targetType == null)
		{
			throw new ArgumentNullException("targetType");
		}
		return Convert.ToType(this, targetType, provider, try_target_to_type: false);
	}

	/// <summary>For a description of this member, see <see cref="M:System.IConvertible.ToUInt16(System.IFormatProvider)" />. </summary>
	/// <returns>The value of the current instance, converted to a <see cref="T:System.UInt16" />.</returns>
	/// <param name="provider">This parameter is ignored.</param>
	ushort IConvertible.ToUInt16(IFormatProvider provider)
	{
		return Convert.ToUInt16(this);
	}

	/// <summary>For a description of this member, see <see cref="M:System.IConvertible.ToUInt32(System.IFormatProvider)" />. </summary>
	/// <returns>The value of the current instance, converted to a <see cref="T:System.UInt32" />.</returns>
	/// <param name="provider">This parameter is ignored.</param>
	uint IConvertible.ToUInt32(IFormatProvider provider)
	{
		return Convert.ToUInt32(this);
	}

	/// <summary>For a description of this member, see <see cref="M:System.IConvertible.ToUInt64(System.IFormatProvider)" />. </summary>
	/// <returns>The value of the current instance, converted to a <see cref="T:System.UInt64" />.</returns>
	/// <param name="provider">This parameter is ignored.</param>
	ulong IConvertible.ToUInt64(IFormatProvider provider)
	{
		return Convert.ToUInt64(this);
	}

	/// <summary>Compares this instance to a specified object and returns an indication of their relative values.</summary>
	/// <returns>A signed number indicating the relative values of this instance and <paramref name="value" />.Return Value Description Less than zero This instance is less than <paramref name="value" />. Zero This instance is equal to <paramref name="value" />. Greater than zero This instance is greater than <paramref name="value" />.-or- <paramref name="value" /> is null. </returns>
	/// <param name="value">An object to compare, or null. </param>
	/// <exception cref="T:System.ArgumentException">
	///   <paramref name="value" /> is not an <see cref="T:System.Int64" />. </exception>
	/// <filterpriority>2</filterpriority>
	public int CompareTo(object value)
	{
		if (value == null)
		{
			return 1;
		}
		if (!(value is long num))
		{
			throw new ArgumentException(Locale.GetText("Value is not a System.Int64"));
		}
		if (this == num)
		{
			return 0;
		}
		return (this >= num) ? 1 : (-1);
	}

	/// <summary>Returns a value indicating whether this instance is equal to a specified object.</summary>
	/// <returns>true if <paramref name="obj" /> is an instance of an <see cref="T:System.Int64" /> and equals the value of this instance; otherwise, false.</returns>
	/// <param name="obj">An object to compare with this instance. </param>
	/// <filterpriority>2</filterpriority>
	public override bool Equals(object obj)
	{
		if (!(obj is long))
		{
			return false;
		}
		return (long)obj == this;
	}

	/// <summary>Returns the hash code for this instance.</summary>
	/// <returns>A 32-bit signed integer hash code.</returns>
	/// <filterpriority>2</filterpriority>
	public override int GetHashCode()
	{
		return (int)(this & 0xFFFFFFFFu) ^ (int)(this >> 32);
	}

	/// <summary>Compares this instance to a specified 64-bit signed integer and returns an indication of their relative values.</summary>
	/// <returns>A signed number indicating the relative values of this instance and <paramref name="value" />.Return Value Description Less than zero This instance is less than <paramref name="value" />. Zero This instance is equal to <paramref name="value" />. Greater than zero This instance is greater than <paramref name="value" />. </returns>
	/// <param name="value">An integer to compare. </param>
	/// <filterpriority>2</filterpriority>
	public int CompareTo(long value)
	{
		if (this == value)
		{
			return 0;
		}
		if (this > value)
		{
			return 1;
		}
		return -1;
	}

	/// <summary>Returns a value indicating whether this instance is equal to a specified <see cref="T:System.Int64" /> value.</summary>
	/// <returns>true if <paramref name="obj" /> has the same value as this instance; otherwise, false.</returns>
	/// <param name="obj">An <see cref="T:System.Int64" /> value to compare to this instance.</param>
	/// <filterpriority>2</filterpriority>
	public bool Equals(long obj)
	{
		return obj == this;
	}

	internal static bool Parse(string s, bool tryParse, out long result, out Exception exc)
	{
		long num = 0L;
		int num2 = 1;
		bool flag = false;
		result = 0L;
		exc = null;
		if (s == null)
		{
			if (!tryParse)
			{
				exc = new ArgumentNullException("s");
			}
			return false;
		}
		int length = s.Length;
		int i;
		for (i = 0; i < length; i++)
		{
			char c = s[i];
			if (!char.IsWhiteSpace(c))
			{
				break;
			}
		}
		if (i == length)
		{
			if (!tryParse)
			{
				exc = int.GetFormatException();
			}
			return false;
		}
		switch (s[i])
		{
		case '+':
			i++;
			break;
		case '-':
			num2 = -1;
			i++;
			break;
		}
		while (true)
		{
			if (i < length)
			{
				char c = s[i];
				if (c >= '0' && c <= '9')
				{
					byte b = (byte)(c - 48);
					if (num > 922337203685477580L)
					{
						break;
					}
					if (num == 922337203685477580L)
					{
						if ((long)(int)b > 7L && (num2 == 1 || (long)(int)b > 8L))
						{
							break;
						}
						num = ((num2 != -1) ? (num * 10 + (int)b) : (num * num2 * 10 - (int)b));
						if (int.ProcessTrailingWhitespace(tryParse, s, i + 1, ref exc))
						{
							result = num;
							return true;
						}
						break;
					}
					num = num * 10 + (int)b;
					flag = true;
				}
				else if (!int.ProcessTrailingWhitespace(tryParse, s, i, ref exc))
				{
					return false;
				}
				i++;
				continue;
			}
			if (!flag)
			{
				if (!tryParse)
				{
					exc = int.GetFormatException();
				}
				return false;
			}
			if (num2 == -1)
			{
				result = num * num2;
			}
			else
			{
				result = num;
			}
			return true;
		}
		if (!tryParse)
		{
			exc = new OverflowException("Value is too large");
		}
		return false;
	}

	/// <summary>Converts the string representation of a number in a specified culture-specific format to its 64-bit signed integer equivalent.</summary>
	/// <returns>A 64-bit signed integer equivalent to the number specified in <paramref name="s" />.</returns>
	/// <param name="s">A string containing a number to convert. </param>
	/// <param name="provider">An object that supplies culture-specific formatting information about <paramref name="s" />. </param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="s" /> is null. </exception>
	/// <exception cref="T:System.FormatException">
	///   <paramref name="s" /> is not in the correct format. </exception>
	/// <exception cref="T:System.OverflowException">
	///   <paramref name="s" /> represents a number less than <see cref="F:System.Int64.MinValue" /> or greater than <see cref="F:System.Int64.MaxValue" />. </exception>
	/// <filterpriority>1</filterpriority>
	public static long Parse(string s, IFormatProvider provider)
	{
		return Parse(s, NumberStyles.Integer, provider);
	}

	/// <summary>Converts the string representation of a number in a specified style to its 64-bit signed integer equivalent.</summary>
	/// <returns>A 64-bit signed integer equivalent to the number specified in <paramref name="s" />.</returns>
	/// <param name="s">A string containing a number to convert. </param>
	/// <param name="style">A bitwise combination of <see cref="T:System.Globalization.NumberStyles" /> values that indicates the permitted format of <paramref name="s" />. A typical value to specify is <see cref="F:System.Globalization.NumberStyles.Integer" />.</param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="s" /> is null. </exception>
	/// <exception cref="T:System.ArgumentException">
	///   <paramref name="style" /> is not a <see cref="T:System.Globalization.NumberStyles" /> value. -or-<paramref name="style" /> is not a combination of <see cref="F:System.Globalization.NumberStyles.AllowHexSpecifier" /> and <see cref="F:System.Globalization.NumberStyles.HexNumber" /> values.</exception>
	/// <exception cref="T:System.FormatException">
	///   <paramref name="s" /> is not in a format compliant with <paramref name="style" />. </exception>
	/// <exception cref="T:System.OverflowException">
	///   <paramref name="s" /> represents a number less than <see cref="F:System.Int64.MinValue" /> or greater than <see cref="F:System.Int64.MaxValue" />.-or-<paramref name="style" /> supports fractional digits but <paramref name="s" /> includes non-zero fractional digits. </exception>
	/// <filterpriority>1</filterpriority>
	public static long Parse(string s, NumberStyles style)
	{
		return Parse(s, style, null);
	}

	internal static bool Parse(string s, NumberStyles style, IFormatProvider fp, bool tryParse, out long result, out Exception exc)
	{
		result = 0L;
		exc = null;
		if (s == null)
		{
			if (!tryParse)
			{
				exc = new ArgumentNullException("s");
			}
			return false;
		}
		if (s.Length == 0)
		{
			if (!tryParse)
			{
				exc = new FormatException("Input string was not in the correct format: s.Length==0.");
			}
			return false;
		}
		NumberFormatInfo numberFormatInfo = null;
		if (fp != null)
		{
			Type typeFromHandle = typeof(NumberFormatInfo);
			numberFormatInfo = (NumberFormatInfo)fp.GetFormat(typeFromHandle);
		}
		if (numberFormatInfo == null)
		{
			numberFormatInfo = Thread.CurrentThread.CurrentCulture.NumberFormat;
		}
		if (!int.CheckStyle(style, tryParse, ref exc))
		{
			return false;
		}
		bool flag = (style & NumberStyles.AllowCurrencySymbol) != 0;
		bool flag2 = (style & NumberStyles.AllowHexSpecifier) != 0;
		bool flag3 = (style & NumberStyles.AllowThousands) != 0;
		bool flag4 = (style & NumberStyles.AllowDecimalPoint) != 0;
		bool flag5 = (style & NumberStyles.AllowParentheses) != 0;
		bool flag6 = (style & NumberStyles.AllowTrailingSign) != 0;
		bool flag7 = (style & NumberStyles.AllowLeadingSign) != 0;
		bool flag8 = (style & NumberStyles.AllowTrailingWhite) != 0;
		bool flag9 = (style & NumberStyles.AllowLeadingWhite) != 0;
		int pos = 0;
		if (flag9 && !int.JumpOverWhite(ref pos, s, reportError: true, tryParse, ref exc))
		{
			return false;
		}
		bool flag10 = false;
		bool negative = false;
		bool foundSign = false;
		bool foundCurrency = false;
		if (flag5 && s[pos] == '(')
		{
			flag10 = true;
			foundSign = true;
			negative = true;
			pos++;
			if (flag9 && !int.JumpOverWhite(ref pos, s, reportError: true, tryParse, ref exc))
			{
				return false;
			}
			if (s.Substring(pos, numberFormatInfo.NegativeSign.Length) == numberFormatInfo.NegativeSign)
			{
				if (!tryParse)
				{
					exc = new FormatException("Input string was not in the correct format: Has Negative Sign.");
				}
				return false;
			}
			if (s.Substring(pos, numberFormatInfo.PositiveSign.Length) == numberFormatInfo.PositiveSign)
			{
				if (!tryParse)
				{
					exc = new FormatException("Input string was not in the correct format: Has Positive Sign.");
				}
				return false;
			}
		}
		if (flag7 && !foundSign)
		{
			int.FindSign(ref pos, s, numberFormatInfo, ref foundSign, ref negative);
			if (foundSign)
			{
				if (flag9 && !int.JumpOverWhite(ref pos, s, reportError: true, tryParse, ref exc))
				{
					return false;
				}
				if (flag)
				{
					int.FindCurrency(ref pos, s, numberFormatInfo, ref foundCurrency);
					if (foundCurrency && flag9 && !int.JumpOverWhite(ref pos, s, reportError: true, tryParse, ref exc))
					{
						return false;
					}
				}
			}
		}
		if (flag && !foundCurrency)
		{
			int.FindCurrency(ref pos, s, numberFormatInfo, ref foundCurrency);
			if (foundCurrency)
			{
				if (flag9 && !int.JumpOverWhite(ref pos, s, reportError: true, tryParse, ref exc))
				{
					return false;
				}
				if (foundCurrency && !foundSign && flag7)
				{
					int.FindSign(ref pos, s, numberFormatInfo, ref foundSign, ref negative);
					if (foundSign && flag9 && !int.JumpOverWhite(ref pos, s, reportError: true, tryParse, ref exc))
					{
						return false;
					}
				}
			}
		}
		long num = 0L;
		int num2 = 0;
		bool flag11 = false;
		do
		{
			if (!int.ValidDigit(s[pos], flag2))
			{
				if (!flag3 || (!int.FindOther(ref pos, s, numberFormatInfo.NumberGroupSeparator) && !int.FindOther(ref pos, s, numberFormatInfo.CurrencyGroupSeparator)))
				{
					if (flag11 || !flag4 || (!int.FindOther(ref pos, s, numberFormatInfo.NumberDecimalSeparator) && !int.FindOther(ref pos, s, numberFormatInfo.CurrencyDecimalSeparator)))
					{
						break;
					}
					flag11 = true;
				}
				continue;
			}
			if (flag2)
			{
				num2++;
				char c = s[pos++];
				int num3 = (char.IsDigit(c) ? (c - 48) : ((!char.IsLower(c)) ? (c - 65 + 10) : (c - 97 + 10)));
				ulong num4 = (ulong)num;
				try
				{
					num = (long)checked(num4 * 16 + (ulong)num3);
				}
				catch (OverflowException ex)
				{
					if (!tryParse)
					{
						exc = ex;
					}
					return false;
				}
				continue;
			}
			if (flag11)
			{
				num2++;
				if (s[pos++] != '0')
				{
					if (!tryParse)
					{
						exc = new OverflowException("Value too large or too small.");
					}
					return false;
				}
				continue;
			}
			num2++;
			try
			{
				num = checked(num * 10 - (s[pos++] - 48));
			}
			catch (OverflowException)
			{
				if (!tryParse)
				{
					exc = new OverflowException("Value too large or too small.");
				}
				return false;
			}
		}
		while (pos < s.Length);
		if (num2 == 0)
		{
			if (!tryParse)
			{
				exc = new FormatException("Input string was not in the correct format: nDigits == 0.");
			}
			return false;
		}
		if (flag6 && !foundSign)
		{
			int.FindSign(ref pos, s, numberFormatInfo, ref foundSign, ref negative);
			if (foundSign)
			{
				if (flag8 && !int.JumpOverWhite(ref pos, s, reportError: true, tryParse, ref exc))
				{
					return false;
				}
				if (flag)
				{
					int.FindCurrency(ref pos, s, numberFormatInfo, ref foundCurrency);
				}
			}
		}
		if (flag && !foundCurrency)
		{
			if (numberFormatInfo.CurrencyPositivePattern == 3 && s[pos++] != ' ')
			{
				if (tryParse)
				{
					return false;
				}
				throw new FormatException("Input string was not in the correct format: no space between number and currency symbol.");
			}
			int.FindCurrency(ref pos, s, numberFormatInfo, ref foundCurrency);
			if (foundCurrency && pos < s.Length)
			{
				if (flag8 && !int.JumpOverWhite(ref pos, s, reportError: true, tryParse, ref exc))
				{
					return false;
				}
				if (!foundSign && flag6)
				{
					int.FindSign(ref pos, s, numberFormatInfo, ref foundSign, ref negative);
				}
			}
		}
		if (flag8 && pos < s.Length && !int.JumpOverWhite(ref pos, s, reportError: false, tryParse, ref exc))
		{
			return false;
		}
		if (flag10)
		{
			if (pos >= s.Length || s[pos++] != ')')
			{
				if (!tryParse)
				{
					exc = new FormatException("Input string was not in the correct format: No room for close parens.");
				}
				return false;
			}
			if (flag8 && pos < s.Length && !int.JumpOverWhite(ref pos, s, reportError: false, tryParse, ref exc))
			{
				return false;
			}
		}
		if (pos < s.Length && s[pos] != 0)
		{
			if (!tryParse)
			{
				exc = new FormatException("Input string was not in the correct format: Did not parse entire string. pos = " + pos + " s.Length = " + s.Length);
			}
			return false;
		}
		if (!negative && !flag2)
		{
			try
			{
				num = checked(-num);
			}
			catch (OverflowException ex3)
			{
				if (!tryParse)
				{
					exc = ex3;
				}
				return false;
			}
		}
		result = num;
		return true;
	}

	/// <summary>Converts the string representation of a number to its 64-bit signed integer equivalent.</summary>
	/// <returns>A 64-bit signed integer equivalent to the number contained in <paramref name="s" />.</returns>
	/// <param name="s">A string containing a number to convert. </param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="s" /> is null. </exception>
	/// <exception cref="T:System.FormatException">
	///   <paramref name="s" /> is not in the correct format. </exception>
	/// <exception cref="T:System.OverflowException">
	///   <paramref name="s" /> represents a number less than <see cref="F:System.Int64.MinValue" /> or greater than <see cref="F:System.Int64.MaxValue" />. </exception>
	/// <filterpriority>1</filterpriority>
	public static long Parse(string s)
	{
		if (!Parse(s, tryParse: false, out var result, out var exc))
		{
			throw exc;
		}
		return result;
	}

	/// <summary>Converts the string representation of a number in a specified style and culture-specific format to its 64-bit signed integer equivalent.</summary>
	/// <returns>A 64-bit signed integer equivalent to the number specified in <paramref name="s" />.</returns>
	/// <param name="s">A string containing a number to convert. </param>
	/// <param name="style">A bitwise combination of enumeration values that indicates the style elements that can be present in <paramref name="s" />. A typical value to specify is <see cref="F:System.Globalization.NumberStyles.Integer" />.</param>
	/// <param name="provider">An <see cref="T:System.IFormatProvider" /> that supplies culture-specific formatting information about <paramref name="s" />. </param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="s" /> is null. </exception>
	/// <exception cref="T:System.ArgumentException">
	///   <paramref name="style" /> is not a <see cref="T:System.Globalization.NumberStyles" /> value. -or-<paramref name="style" /> is not a combination of <see cref="F:System.Globalization.NumberStyles.AllowHexSpecifier" /> and <see cref="F:System.Globalization.NumberStyles.HexNumber" /> values.</exception>
	/// <exception cref="T:System.FormatException">
	///   <paramref name="s" /> is not in a format compliant with <paramref name="style" />. </exception>
	/// <exception cref="T:System.OverflowException">
	///   <paramref name="s" /> represents a number less than <see cref="F:System.Int64.MinValue" /> or greater than <see cref="F:System.Int64.MaxValue" />. -or-<paramref name="style" /> supports fractional digits, but <paramref name="s" /> includes non-zero fractional digits.</exception>
	/// <filterpriority>1</filterpriority>
	public static long Parse(string s, NumberStyles style, IFormatProvider provider)
	{
		if (!Parse(s, style, provider, tryParse: false, out var result, out var exc))
		{
			throw exc;
		}
		return result;
	}

	/// <summary>Converts the string representation of a number to its 64-bit signed integer equivalent. A return value indicates whether the conversion succeeded or failed.</summary>
	/// <returns>true if <paramref name="s" /> was converted successfully; otherwise, false.</returns>
	/// <param name="s">A string containing a number to convert. </param>
	/// <param name="result">When this method returns, contains the 64-bit signed integer value equivalent to the number contained in <paramref name="s" />, if the conversion succeeded, or zero if the conversion failed. The conversion fails if the <paramref name="s" /> parameter is null, is not of the correct format, or represents a number less than <see cref="F:System.Int64.MinValue" /> or greater than <see cref="F:System.Int64.MaxValue" />. This parameter is passed uninitialized. </param>
	/// <filterpriority>1</filterpriority>
	public static bool TryParse(string s, out long result)
	{
		if (!Parse(s, tryParse: true, out result, out var _))
		{
			result = 0L;
			return false;
		}
		return true;
	}

	/// <summary>Converts the string representation of a number in a specified style and culture-specific format to its 64-bit signed integer equivalent. A return value indicates whether the conversion succeeded or failed.</summary>
	/// <returns>true if <paramref name="s" /> was converted successfully; otherwise, false.</returns>
	/// <param name="s">A string containing a number to convert. The string is interpreted using the style specified by <paramref name="style" />. </param>
	/// <param name="style">A bitwise combination of enumeration values that indicates the style elements that can be present in <paramref name="s" />. A typical value to specify is <see cref="F:System.Globalization.NumberStyles.Integer" />.</param>
	/// <param name="provider">An object that supplies culture-specific formatting information about <paramref name="s" />. </param>
	/// <param name="result">When this method returns, contains the 64-bit signed integer value equivalent to the number contained in <paramref name="s" />, if the conversion succeeded, or zero if the conversion failed. The conversion fails if the <paramref name="s" /> parameter is null, is not in a format compliant with <paramref name="style" />, or represents a number less than <see cref="F:System.Int64.MinValue" /> or greater than <see cref="F:System.Int64.MaxValue" />. This parameter is passed uninitialized. </param>
	/// <exception cref="T:System.ArgumentException">
	///   <paramref name="style" /> is not a <see cref="T:System.Globalization.NumberStyles" /> value. -or-<paramref name="style" /> is not a combination of <see cref="F:System.Globalization.NumberStyles.AllowHexSpecifier" /> and <see cref="F:System.Globalization.NumberStyles.HexNumber" /> values.</exception>
	/// <filterpriority>1</filterpriority>
	public static bool TryParse(string s, NumberStyles style, IFormatProvider provider, out long result)
	{
		if (!Parse(s, style, provider, tryParse: true, out result, out var _))
		{
			result = 0L;
			return false;
		}
		return true;
	}

	/// <summary>Converts the numeric value of this instance to its equivalent string representation.</summary>
	/// <returns>The string representation of the value of this instance, consisting of a minus sign if the value is negative, and a sequence of digits ranging from 0 to 9 with no leading zeroes.</returns>
	/// <filterpriority>1</filterpriority>
	public override string ToString()
	{
		return NumberFormatter.NumberToString(this, null);
	}

	/// <summary>Converts the numeric value of this instance to its equivalent string representation using the specified culture-specific format information.</summary>
	/// <returns>The string representation of the value of this instance as specified by <paramref name="provider" />.</returns>
	/// <param name="provider">An <see cref="T:System.IFormatProvider" /> that supplies culture-specific formatting information. </param>
	/// <filterpriority>1</filterpriority>
	public string ToString(IFormatProvider provider)
	{
		return NumberFormatter.NumberToString(this, provider);
	}

	/// <summary>Converts the numeric value of this instance to its equivalent string representation, using the specified format.</summary>
	/// <returns>The string representation of the value of this instance as specified by <paramref name="format" />.</returns>
	/// <param name="format">A numeric format string (see Remarks).</param>
	/// <exception cref="T:System.FormatException">
	///   <paramref name="format" /> is invalid or not supported.</exception>
	/// <filterpriority>1</filterpriority>
	public string ToString(string format)
	{
		return ToString(format, null);
	}

	/// <summary>Converts the numeric value of this instance to its equivalent string representation using the specified format and culture-specific format information.</summary>
	/// <returns>The string representation of the value of this instance as specified by <paramref name="format" /> and <paramref name="provider" />.</returns>
	/// <param name="format">A numeric format string (see Remarks).</param>
	/// <param name="provider">An object that supplies culture-specific formatting information about this instance. </param>
	/// <exception cref="T:System.FormatException">
	///   <paramref name="format" /> is invalid or not supported.</exception>
	/// <filterpriority>1</filterpriority>
	public string ToString(string format, IFormatProvider provider)
	{
		return NumberFormatter.NumberToString(format, this, provider);
	}

	/// <summary>Returns the <see cref="T:System.TypeCode" /> for value type <see cref="T:System.Int64" />.</summary>
	/// <returns>The enumerated constant, <see cref="F:System.TypeCode.Int64" />.</returns>
	/// <filterpriority>2</filterpriority>
	public TypeCode GetTypeCode()
	{
		return TypeCode.Int64;
	}
}

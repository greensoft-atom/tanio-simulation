using System.Runtime.InteropServices;
using System.Threading;

namespace System.Globalization;

/// <summary>Defines how numeric values are formatted and displayed, depending on the culture.</summary>
[Serializable]
[ComVisible(true)]
public sealed class NumberFormatInfo : ICloneable, IFormatProvider
{
	private bool isReadOnly;

	private string decimalFormats;

	private string currencyFormats;

	private string percentFormats;

	private string digitPattern = "#";

	private string zeroPattern = "0";

	private int currencyDecimalDigits;

	private string currencyDecimalSeparator;

	private string currencyGroupSeparator;

	private int[] currencyGroupSizes;

	private int currencyNegativePattern;

	private int currencyPositivePattern;

	private string currencySymbol;

	private string nanSymbol;

	private string negativeInfinitySymbol;

	private string negativeSign;

	private int numberDecimalDigits;

	private string numberDecimalSeparator;

	private string numberGroupSeparator;

	private int[] numberGroupSizes;

	private int numberNegativePattern;

	private int percentDecimalDigits;

	private string percentDecimalSeparator;

	private string percentGroupSeparator;

	private int[] percentGroupSizes;

	private int percentNegativePattern;

	private int percentPositivePattern;

	private string percentSymbol;

	private string perMilleSymbol;

	private string positiveInfinitySymbol;

	private string positiveSign;

	private string ansiCurrencySymbol;

	private int m_dataItem;

	private bool m_useUserOverride;

	private bool validForParseAsNumber;

	private bool validForParseAsCurrency;

	private string[] nativeDigits = invariantNativeDigits;

	private int digitSubstitution = 1;

	private static readonly string[] invariantNativeDigits = new string[10] { "0", "1", "2", "3", "4", "5", "6", "7", "8", "9" };

	/// <summary>Gets or sets the number of decimal places to use in currency values.</summary>
	/// <returns>The number of decimal places to use in currency values. The default for <see cref="P:System.Globalization.NumberFormatInfo.InvariantInfo" /> is 2.</returns>
	/// <exception cref="T:System.ArgumentOutOfRangeException">The property is being set to a value that is less than 0 or greater than 99. </exception>
	/// <exception cref="T:System.InvalidOperationException">The property is being set and the <see cref="T:System.Globalization.NumberFormatInfo" /> is read-only. </exception>
	public int CurrencyDecimalDigits
	{
		get
		{
			return currencyDecimalDigits;
		}
		set
		{
			if (value < 0 || value > 99)
			{
				throw new ArgumentOutOfRangeException("The value specified for the property is less than 0 or greater than 99");
			}
			if (isReadOnly)
			{
				throw new InvalidOperationException("The current instance is read-only and a set operation was attempted");
			}
			currencyDecimalDigits = value;
		}
	}

	/// <summary>Gets or sets the string to use as the decimal separator in currency values.</summary>
	/// <returns>The string to use as the decimal separator in currency values. The default for <see cref="P:System.Globalization.NumberFormatInfo.InvariantInfo" /> is ".".</returns>
	/// <exception cref="T:System.ArgumentNullException">The property is being set to null. </exception>
	/// <exception cref="T:System.InvalidOperationException">The property is being set and the <see cref="T:System.Globalization.NumberFormatInfo" /> is read-only. </exception>
	/// <exception cref="T:System.ArgumentException">The property is being set to an empty string.</exception>
	public string CurrencyDecimalSeparator
	{
		get
		{
			return currencyDecimalSeparator;
		}
		set
		{
			if (value == null)
			{
				throw new ArgumentNullException("The value specified for the property is a null reference");
			}
			if (isReadOnly)
			{
				throw new InvalidOperationException("The current instance is read-only and a set operation was attempted");
			}
			currencyDecimalSeparator = value;
		}
	}

	/// <summary>Gets or sets the string that separates groups of digits to the left of the decimal in currency values.</summary>
	/// <returns>The string that separates groups of digits to the left of the decimal in currency values. The default for <see cref="P:System.Globalization.NumberFormatInfo.InvariantInfo" /> is ",".</returns>
	/// <exception cref="T:System.ArgumentNullException">The property is being set to null. </exception>
	/// <exception cref="T:System.InvalidOperationException">The property is being set and the <see cref="T:System.Globalization.NumberFormatInfo" /> is read-only. </exception>
	public string CurrencyGroupSeparator
	{
		get
		{
			return currencyGroupSeparator;
		}
		set
		{
			if (value == null)
			{
				throw new ArgumentNullException("The value specified for the property is a null reference");
			}
			if (isReadOnly)
			{
				throw new InvalidOperationException("The current instance is read-only and a set operation was attempted");
			}
			currencyGroupSeparator = value;
		}
	}

	/// <summary>Gets or sets the number of digits in each group to the left of the decimal in currency values.</summary>
	/// <returns>The number of digits in each group to the left of the decimal in currency values. The default for <see cref="P:System.Globalization.NumberFormatInfo.InvariantInfo" /> is a one-dimensional array with only one element, which is set to 3.</returns>
	/// <exception cref="T:System.ArgumentNullException">The property is being set to null. </exception>
	/// <exception cref="T:System.ArgumentException">The property is being set and the array contains an entry that is less than 0 or greater than 9.-or- The property is being set and the array contains an entry, other than the last entry, that is set to 0. </exception>
	/// <exception cref="T:System.InvalidOperationException">The property is being set and the <see cref="T:System.Globalization.NumberFormatInfo" /> is read-only. </exception>
	public int[] CurrencyGroupSizes
	{
		get
		{
			return (int[])RawCurrencyGroupSizes.Clone();
		}
		set
		{
			RawCurrencyGroupSizes = value;
		}
	}

	internal int[] RawCurrencyGroupSizes
	{
		get
		{
			return currencyGroupSizes;
		}
		set
		{
			if (value == null)
			{
				throw new ArgumentNullException("The value specified for the property is a null reference");
			}
			if (isReadOnly)
			{
				throw new InvalidOperationException("The current instance is read-only and a set operation was attempted");
			}
			if (value.Length == 0)
			{
				currencyGroupSizes = new int[0];
				return;
			}
			int num = value.Length - 1;
			for (int i = 0; i < num; i++)
			{
				if (value[i] < 1 || value[i] > 9)
				{
					throw new ArgumentOutOfRangeException("One of the elements in the array specified is not between 1 and 9");
				}
			}
			if (value[num] < 0 || value[num] > 9)
			{
				throw new ArgumentOutOfRangeException("Last element in the array specified is not between 0 and 9");
			}
			currencyGroupSizes = (int[])value.Clone();
		}
	}

	/// <summary>Gets or sets the format pattern for negative currency values.</summary>
	/// <returns>The format pattern for negative currency values. The default for <see cref="P:System.Globalization.NumberFormatInfo.InvariantInfo" /> is 0, which represents "($n)", where "$" is the <see cref="P:System.Globalization.NumberFormatInfo.CurrencySymbol" /> and <paramref name="n" /> is a number.</returns>
	/// <exception cref="T:System.ArgumentOutOfRangeException">The property is being set to a value that is less than 0 or greater than 15. </exception>
	/// <exception cref="T:System.InvalidOperationException">The property is being set and the <see cref="T:System.Globalization.NumberFormatInfo" /> is read-only. </exception>
	public int CurrencyNegativePattern
	{
		get
		{
			return currencyNegativePattern;
		}
		set
		{
			if (value < 0 || value > 15)
			{
				throw new ArgumentOutOfRangeException("The value specified for the property is less than 0 or greater than 15");
			}
			if (isReadOnly)
			{
				throw new InvalidOperationException("The current instance is read-only and a set operation was attempted");
			}
			currencyNegativePattern = value;
		}
	}

	/// <summary>Gets or sets the format pattern for positive currency values.</summary>
	/// <returns>The format pattern for positive currency values. The default for <see cref="P:System.Globalization.NumberFormatInfo.InvariantInfo" /> is 0, which represents "$n", where "$" is the <see cref="P:System.Globalization.NumberFormatInfo.CurrencySymbol" /> and <paramref name="n" /> is a number.</returns>
	/// <exception cref="T:System.ArgumentOutOfRangeException">The property is being set to a value that is less than 0 or greater than 3. </exception>
	/// <exception cref="T:System.InvalidOperationException">The property is being set and the <see cref="T:System.Globalization.NumberFormatInfo" /> is read-only. </exception>
	public int CurrencyPositivePattern
	{
		get
		{
			return currencyPositivePattern;
		}
		set
		{
			if (value < 0 || value > 3)
			{
				throw new ArgumentOutOfRangeException("The value specified for the property is less than 0 or greater than 3");
			}
			if (isReadOnly)
			{
				throw new InvalidOperationException("The current instance is read-only and a set operation was attempted");
			}
			currencyPositivePattern = value;
		}
	}

	/// <summary>Gets or sets the string to use as the currency symbol.</summary>
	/// <returns>The string to use as the currency symbol. The default for <see cref="P:System.Globalization.NumberFormatInfo.InvariantInfo" /> is "¤".</returns>
	/// <exception cref="T:System.ArgumentNullException">The property is being set to null. </exception>
	/// <exception cref="T:System.InvalidOperationException">The property is being set and the <see cref="T:System.Globalization.NumberFormatInfo" /> is read-only. </exception>
	public string CurrencySymbol
	{
		get
		{
			return currencySymbol;
		}
		set
		{
			if (value == null)
			{
				throw new ArgumentNullException("The value specified for the property is a null reference");
			}
			if (isReadOnly)
			{
				throw new InvalidOperationException("The current instance is read-only and a set operation was attempted");
			}
			currencySymbol = value;
		}
	}

	/// <summary>Gets a read-only <see cref="T:System.Globalization.NumberFormatInfo" /> that formats values based on the current culture.</summary>
	/// <returns>A read-only <see cref="T:System.Globalization.NumberFormatInfo" /> based on the <see cref="T:System.Globalization.CultureInfo" /> of the current thread.</returns>
	public static NumberFormatInfo CurrentInfo
	{
		get
		{
			NumberFormatInfo numberFormat = Thread.CurrentThread.CurrentCulture.NumberFormat;
			numberFormat.isReadOnly = true;
			return numberFormat;
		}
	}

	/// <summary>Gets the default read-only <see cref="T:System.Globalization.NumberFormatInfo" /> that is culture-independent (invariant).</summary>
	/// <returns>The default read-only <see cref="T:System.Globalization.NumberFormatInfo" /> that is culture-independent (invariant).</returns>
	public static NumberFormatInfo InvariantInfo
	{
		get
		{
			NumberFormatInfo numberFormatInfo = new NumberFormatInfo();
			numberFormatInfo.NumberNegativePattern = 1;
			numberFormatInfo.isReadOnly = true;
			return numberFormatInfo;
		}
	}

	/// <summary>Gets a value indicating whether the <see cref="T:System.Globalization.NumberFormatInfo" /> is read-only.</summary>
	/// <returns>true if the <see cref="T:System.Globalization.NumberFormatInfo" /> is read-only; otherwise, false.</returns>
	public bool IsReadOnly => isReadOnly;

	/// <summary>Gets or sets the string that represents the IEEE NaN (not a number) value.</summary>
	/// <returns>The string that represents the IEEE NaN (not a number) value. The default for <see cref="P:System.Globalization.NumberFormatInfo.InvariantInfo" /> is "NaN".</returns>
	/// <exception cref="T:System.ArgumentNullException">The property is being set to null. </exception>
	/// <exception cref="T:System.InvalidOperationException">The property is being set and the <see cref="T:System.Globalization.NumberFormatInfo" /> is read-only. </exception>
	public string NaNSymbol
	{
		get
		{
			return nanSymbol;
		}
		set
		{
			if (value == null)
			{
				throw new ArgumentNullException("The value specified for the property is a null reference");
			}
			if (isReadOnly)
			{
				throw new InvalidOperationException("The current instance is read-only and a set operation was attempted");
			}
			nanSymbol = value;
		}
	}

	/// <summary>Gets or sets the string that represents negative infinity.</summary>
	/// <returns>The string that represents negative infinity. The default for <see cref="P:System.Globalization.NumberFormatInfo.InvariantInfo" /> is "-Infinity".</returns>
	/// <exception cref="T:System.ArgumentNullException">The property is being set to null. </exception>
	/// <exception cref="T:System.InvalidOperationException">The property is being set and the <see cref="T:System.Globalization.NumberFormatInfo" /> is read-only. </exception>
	public string NegativeInfinitySymbol
	{
		get
		{
			return negativeInfinitySymbol;
		}
		set
		{
			if (value == null)
			{
				throw new ArgumentNullException("The value specified for the property is a null reference");
			}
			if (isReadOnly)
			{
				throw new InvalidOperationException("The current instance is read-only and a set operation was attempted");
			}
			negativeInfinitySymbol = value;
		}
	}

	/// <summary>Gets or sets the string that denotes that the associated number is negative.</summary>
	/// <returns>The string that denotes that the associated number is negative. The default for <see cref="P:System.Globalization.NumberFormatInfo.InvariantInfo" /> is "-".</returns>
	/// <exception cref="T:System.ArgumentNullException">The property is being set to null. </exception>
	/// <exception cref="T:System.InvalidOperationException">The property is being set and the <see cref="T:System.Globalization.NumberFormatInfo" /> is read-only. </exception>
	public string NegativeSign
	{
		get
		{
			return negativeSign;
		}
		set
		{
			if (value == null)
			{
				throw new ArgumentNullException("The value specified for the property is a null reference");
			}
			if (isReadOnly)
			{
				throw new InvalidOperationException("The current instance is read-only and a set operation was attempted");
			}
			negativeSign = value;
		}
	}

	/// <summary>Gets or sets the number of decimal places to use in numeric values.</summary>
	/// <returns>The number of decimal places to use in numeric values. The default for <see cref="P:System.Globalization.NumberFormatInfo.InvariantInfo" /> is 2.</returns>
	/// <exception cref="T:System.ArgumentOutOfRangeException">The property is being set to a value that is less than 0 or greater than 99. </exception>
	/// <exception cref="T:System.InvalidOperationException">The property is being set and the <see cref="T:System.Globalization.NumberFormatInfo" /> is read-only. </exception>
	public int NumberDecimalDigits
	{
		get
		{
			return numberDecimalDigits;
		}
		set
		{
			if (value < 0 || value > 99)
			{
				throw new ArgumentOutOfRangeException("The value specified for the property is less than 0 or greater than 99");
			}
			if (isReadOnly)
			{
				throw new InvalidOperationException("The current instance is read-only and a set operation was attempted");
			}
			numberDecimalDigits = value;
		}
	}

	/// <summary>Gets or sets the string to use as the decimal separator in numeric values.</summary>
	/// <returns>The string to use as the decimal separator in numeric values. The default for <see cref="P:System.Globalization.NumberFormatInfo.InvariantInfo" /> is ".".</returns>
	/// <exception cref="T:System.ArgumentNullException">The property is being set to null. </exception>
	/// <exception cref="T:System.InvalidOperationException">The property is being set and the <see cref="T:System.Globalization.NumberFormatInfo" /> is read-only. </exception>
	/// <exception cref="T:System.ArgumentException">The property is being set to an empty string.</exception>
	public string NumberDecimalSeparator
	{
		get
		{
			return numberDecimalSeparator;
		}
		set
		{
			if (value == null)
			{
				throw new ArgumentNullException("The value specified for the property is a null reference");
			}
			if (isReadOnly)
			{
				throw new InvalidOperationException("The current instance is read-only and a set operation was attempted");
			}
			numberDecimalSeparator = value;
		}
	}

	/// <summary>Gets or sets the string that separates groups of digits to the left of the decimal in numeric values.</summary>
	/// <returns>The string that separates groups of digits to the left of the decimal in numeric values. The default for <see cref="P:System.Globalization.NumberFormatInfo.InvariantInfo" /> is ",".</returns>
	/// <exception cref="T:System.ArgumentNullException">The property is being set to null. </exception>
	/// <exception cref="T:System.InvalidOperationException">The property is being set and the <see cref="T:System.Globalization.NumberFormatInfo" /> is read-only. </exception>
	public string NumberGroupSeparator
	{
		get
		{
			return numberGroupSeparator;
		}
		set
		{
			if (value == null)
			{
				throw new ArgumentNullException("The value specified for the property is a null reference");
			}
			if (isReadOnly)
			{
				throw new InvalidOperationException("The current instance is read-only and a set operation was attempted");
			}
			numberGroupSeparator = value;
		}
	}

	/// <summary>Gets or sets the number of digits in each group to the left of the decimal in numeric values.</summary>
	/// <returns>The number of digits in each group to the left of the decimal in numeric values. The default for <see cref="P:System.Globalization.NumberFormatInfo.InvariantInfo" /> is a one-dimensional array with only one element, which is set to 3.</returns>
	/// <exception cref="T:System.ArgumentNullException">The property is being set to null. </exception>
	/// <exception cref="T:System.ArgumentException">The property is being set and the array contains an entry that is less than 0 or greater than 9.-or- The property is being set and the array contains an entry, other than the last entry, that is set to 0. </exception>
	/// <exception cref="T:System.InvalidOperationException">The property is being set and the <see cref="T:System.Globalization.NumberFormatInfo" /> is read-only. </exception>
	public int[] NumberGroupSizes
	{
		get
		{
			return (int[])RawNumberGroupSizes.Clone();
		}
		set
		{
			RawNumberGroupSizes = value;
		}
	}

	internal int[] RawNumberGroupSizes
	{
		get
		{
			return numberGroupSizes;
		}
		set
		{
			if (value == null)
			{
				throw new ArgumentNullException("The value specified for the property is a null reference");
			}
			if (isReadOnly)
			{
				throw new InvalidOperationException("The current instance is read-only and a set operation was attempted");
			}
			if (value.Length == 0)
			{
				numberGroupSizes = new int[0];
				return;
			}
			int num = value.Length - 1;
			for (int i = 0; i < num; i++)
			{
				if (value[i] < 1 || value[i] > 9)
				{
					throw new ArgumentOutOfRangeException("One of the elements in the array specified is not between 1 and 9");
				}
			}
			if (value[num] < 0 || value[num] > 9)
			{
				throw new ArgumentOutOfRangeException("Last element in the array specified is not between 0 and 9");
			}
			numberGroupSizes = (int[])value.Clone();
		}
	}

	/// <summary>Gets or sets the format pattern for negative numeric values.</summary>
	/// <returns>The format pattern for negative numeric values. The default for <see cref="P:System.Globalization.NumberFormatInfo.InvariantInfo" /> is 1, which represents "-n", where <paramref name="n" /> is a number.</returns>
	/// <exception cref="T:System.ArgumentOutOfRangeException">The property is being set to a value that is less than 0 or greater than 4. </exception>
	/// <exception cref="T:System.InvalidOperationException">The property is being set and the <see cref="T:System.Globalization.NumberFormatInfo" /> is read-only. </exception>
	public int NumberNegativePattern
	{
		get
		{
			return numberNegativePattern;
		}
		set
		{
			if (value < 0 || value > 4)
			{
				throw new ArgumentOutOfRangeException("The value specified for the property is less than 0 or greater than 15");
			}
			if (isReadOnly)
			{
				throw new InvalidOperationException("The current instance is read-only and a set operation was attempted");
			}
			numberNegativePattern = value;
		}
	}

	/// <summary>Gets or sets the number of decimal places to use in percent values. </summary>
	/// <returns>The number of decimal places to use in percent values. The default for <see cref="P:System.Globalization.NumberFormatInfo.InvariantInfo" /> is 2.</returns>
	/// <exception cref="T:System.ArgumentOutOfRangeException">The property is being set to a value that is less than 0 or greater than 99. </exception>
	/// <exception cref="T:System.InvalidOperationException">The property is being set and the <see cref="T:System.Globalization.NumberFormatInfo" /> is read-only. </exception>
	public int PercentDecimalDigits
	{
		get
		{
			return percentDecimalDigits;
		}
		set
		{
			if (value < 0 || value > 99)
			{
				throw new ArgumentOutOfRangeException("The value specified for the property is less than 0 or greater than 99");
			}
			if (isReadOnly)
			{
				throw new InvalidOperationException("The current instance is read-only and a set operation was attempted");
			}
			percentDecimalDigits = value;
		}
	}

	/// <summary>Gets or sets the string to use as the decimal separator in percent values. </summary>
	/// <returns>The string to use as the decimal separator in percent values. The default for <see cref="P:System.Globalization.NumberFormatInfo.InvariantInfo" /> is ".".</returns>
	/// <exception cref="T:System.ArgumentNullException">The property is being set to null. </exception>
	/// <exception cref="T:System.InvalidOperationException">The property is being set and the <see cref="T:System.Globalization.NumberFormatInfo" /> is read-only. </exception>
	/// <exception cref="T:System.ArgumentException">The property is being set to an empty string.</exception>
	public string PercentDecimalSeparator
	{
		get
		{
			return percentDecimalSeparator;
		}
		set
		{
			if (value == null)
			{
				throw new ArgumentNullException("The value specified for the property is a null reference");
			}
			if (isReadOnly)
			{
				throw new InvalidOperationException("The current instance is read-only and a set operation was attempted");
			}
			percentDecimalSeparator = value;
		}
	}

	/// <summary>Gets or sets the string that separates groups of digits to the left of the decimal in percent values. </summary>
	/// <returns>The string that separates groups of digits to the left of the decimal in percent values. The default for <see cref="P:System.Globalization.NumberFormatInfo.InvariantInfo" /> is ",".</returns>
	/// <exception cref="T:System.ArgumentNullException">The property is being set to null. </exception>
	/// <exception cref="T:System.InvalidOperationException">The property is being set and the <see cref="T:System.Globalization.NumberFormatInfo" /> is read-only. </exception>
	public string PercentGroupSeparator
	{
		get
		{
			return percentGroupSeparator;
		}
		set
		{
			if (value == null)
			{
				throw new ArgumentNullException("The value specified for the property is a null reference");
			}
			if (isReadOnly)
			{
				throw new InvalidOperationException("The current instance is read-only and a set operation was attempted");
			}
			percentGroupSeparator = value;
		}
	}

	/// <summary>Gets or sets the number of digits in each group to the left of the decimal in percent values. </summary>
	/// <returns>The number of digits in each group to the left of the decimal in percent values. The default for <see cref="P:System.Globalization.NumberFormatInfo.InvariantInfo" /> is a one-dimensional array with only one element, which is set to 3.</returns>
	/// <exception cref="T:System.ArgumentNullException">The property is being set to null. </exception>
	/// <exception cref="T:System.ArgumentException">The property is being set and the array contains an entry that is less than 0 or greater than 9.-or- The property is being set and the array contains an entry, other than the last entry, that is set to 0. </exception>
	/// <exception cref="T:System.InvalidOperationException">The property is being set and the <see cref="T:System.Globalization.NumberFormatInfo" /> is read-only. </exception>
	public int[] PercentGroupSizes
	{
		get
		{
			return (int[])RawPercentGroupSizes.Clone();
		}
		set
		{
			RawPercentGroupSizes = value;
		}
	}

	internal int[] RawPercentGroupSizes
	{
		get
		{
			return percentGroupSizes;
		}
		set
		{
			if (value == null)
			{
				throw new ArgumentNullException("The value specified for the property is a null reference");
			}
			if (isReadOnly)
			{
				throw new InvalidOperationException("The current instance is read-only and a set operation was attempted");
			}
			if (this == CultureInfo.CurrentCulture.NumberFormat)
			{
				throw new Exception("HERE the value was modified");
			}
			if (value.Length == 0)
			{
				percentGroupSizes = new int[0];
				return;
			}
			int num = value.Length - 1;
			for (int i = 0; i < num; i++)
			{
				if (value[i] < 1 || value[i] > 9)
				{
					throw new ArgumentOutOfRangeException("One of the elements in the array specified is not between 1 and 9");
				}
			}
			if (value[num] < 0 || value[num] > 9)
			{
				throw new ArgumentOutOfRangeException("Last element in the array specified is not between 0 and 9");
			}
			percentGroupSizes = (int[])value.Clone();
		}
	}

	/// <summary>Gets or sets the format pattern for negative percent values.</summary>
	/// <returns>The format pattern for negative percent values. The default for <see cref="P:System.Globalization.NumberFormatInfo.InvariantInfo" /> is 0, which represents "-n %", where "%" is the <see cref="P:System.Globalization.NumberFormatInfo.PercentSymbol" /> and <paramref name="n" /> is a number.</returns>
	/// <exception cref="T:System.ArgumentOutOfRangeException">The property is being set to a value that is less than 0 or greater than 11. </exception>
	/// <exception cref="T:System.InvalidOperationException">The property is being set and the <see cref="T:System.Globalization.NumberFormatInfo" /> is read-only. </exception>
	public int PercentNegativePattern
	{
		get
		{
			return percentNegativePattern;
		}
		set
		{
			if (value < 0 || value > 2)
			{
				throw new ArgumentOutOfRangeException("The value specified for the property is less than 0 or greater than 15");
			}
			if (isReadOnly)
			{
				throw new InvalidOperationException("The current instance is read-only and a set operation was attempted");
			}
			percentNegativePattern = value;
		}
	}

	/// <summary>Gets or sets the format pattern for positive percent values.</summary>
	/// <returns>The format pattern for positive percent values. The default for <see cref="P:System.Globalization.NumberFormatInfo.InvariantInfo" /> is 0, which represents "n %", where "%" is the <see cref="P:System.Globalization.NumberFormatInfo.PercentSymbol" /> and <paramref name="n" /> is a number.</returns>
	/// <exception cref="T:System.ArgumentOutOfRangeException">The property is being set to a value that is less than 0 or greater than 3. </exception>
	/// <exception cref="T:System.InvalidOperationException">The property is being set and the <see cref="T:System.Globalization.NumberFormatInfo" /> is read-only. </exception>
	public int PercentPositivePattern
	{
		get
		{
			return percentPositivePattern;
		}
		set
		{
			if (value < 0 || value > 2)
			{
				throw new ArgumentOutOfRangeException("The value specified for the property is less than 0 or greater than 3");
			}
			if (isReadOnly)
			{
				throw new InvalidOperationException("The current instance is read-only and a set operation was attempted");
			}
			percentPositivePattern = value;
		}
	}

	/// <summary>Gets or sets the string to use as the percent symbol.</summary>
	/// <returns>The string to use as the percent symbol. The default for <see cref="P:System.Globalization.NumberFormatInfo.InvariantInfo" /> is "%".</returns>
	/// <exception cref="T:System.ArgumentNullException">The property is being set to null. </exception>
	/// <exception cref="T:System.InvalidOperationException">The property is being set and the <see cref="T:System.Globalization.NumberFormatInfo" /> is read-only. </exception>
	public string PercentSymbol
	{
		get
		{
			return percentSymbol;
		}
		set
		{
			if (value == null)
			{
				throw new ArgumentNullException("The value specified for the property is a null reference");
			}
			if (isReadOnly)
			{
				throw new InvalidOperationException("The current instance is read-only and a set operation was attempted");
			}
			percentSymbol = value;
		}
	}

	/// <summary>Gets or sets the string to use as the per mille symbol.</summary>
	/// <returns>The string to use as the per mille symbol. The default for <see cref="P:System.Globalization.NumberFormatInfo.InvariantInfo" /> is "‰", which is the Unicode character U+2030.</returns>
	/// <exception cref="T:System.ArgumentNullException">The property is being set to null. </exception>
	/// <exception cref="T:System.InvalidOperationException">The property is being set and the <see cref="T:System.Globalization.NumberFormatInfo" /> is read-only. </exception>
	public string PerMilleSymbol
	{
		get
		{
			return perMilleSymbol;
		}
		set
		{
			if (value == null)
			{
				throw new ArgumentNullException("The value specified for the property is a null reference");
			}
			if (isReadOnly)
			{
				throw new InvalidOperationException("The current instance is read-only and a set operation was attempted");
			}
			perMilleSymbol = value;
		}
	}

	/// <summary>Gets or sets the string that represents positive infinity.</summary>
	/// <returns>The string that represents positive infinity. The default for <see cref="P:System.Globalization.NumberFormatInfo.InvariantInfo" /> is "Infinity".</returns>
	/// <exception cref="T:System.ArgumentNullException">The property is being set to null. </exception>
	/// <exception cref="T:System.InvalidOperationException">The property is being set and the <see cref="T:System.Globalization.NumberFormatInfo" /> is read-only. </exception>
	public string PositiveInfinitySymbol
	{
		get
		{
			return positiveInfinitySymbol;
		}
		set
		{
			if (value == null)
			{
				throw new ArgumentNullException("The value specified for the property is a null reference");
			}
			if (isReadOnly)
			{
				throw new InvalidOperationException("The current instance is read-only and a set operation was attempted");
			}
			positiveInfinitySymbol = value;
		}
	}

	/// <summary>Gets or sets the string that denotes that the associated number is positive.</summary>
	/// <returns>The string that denotes that the associated number is positive. The default for <see cref="P:System.Globalization.NumberFormatInfo.InvariantInfo" /> is "+".</returns>
	/// <exception cref="T:System.InvalidOperationException">The property is being set and the <see cref="T:System.Globalization.NumberFormatInfo" /> is read-only. </exception>
	public string PositiveSign
	{
		get
		{
			return positiveSign;
		}
		set
		{
			if (value == null)
			{
				throw new ArgumentNullException("The value specified for the property is a null reference");
			}
			if (isReadOnly)
			{
				throw new InvalidOperationException("The current instance is read-only and a set operation was attempted");
			}
			positiveSign = value;
		}
	}

	internal NumberFormatInfo(int lcid, bool read_only)
	{
		isReadOnly = read_only;
		if (lcid != 127)
		{
			lcid = 127;
		}
		int num = lcid;
		if (num == 127)
		{
			isReadOnly = false;
			currencyDecimalDigits = 2;
			currencyDecimalSeparator = ".";
			currencyGroupSeparator = ",";
			currencyGroupSizes = new int[1] { 3 };
			currencyNegativePattern = 0;
			currencyPositivePattern = 0;
			currencySymbol = "$";
			nanSymbol = "NaN";
			negativeInfinitySymbol = "-Infinity";
			negativeSign = "-";
			numberDecimalDigits = 2;
			numberDecimalSeparator = ".";
			numberGroupSeparator = ",";
			numberGroupSizes = new int[1] { 3 };
			numberNegativePattern = 1;
			percentDecimalDigits = 2;
			percentDecimalSeparator = ".";
			percentGroupSeparator = ",";
			percentGroupSizes = new int[1] { 3 };
			percentNegativePattern = 0;
			percentPositivePattern = 0;
			percentSymbol = "%";
			perMilleSymbol = "‰";
			positiveInfinitySymbol = "Infinity";
			positiveSign = "+";
		}
	}

	internal NumberFormatInfo(bool read_only)
		: this(127, read_only)
	{
	}

	/// <summary>Initializes a new writable instance of the <see cref="T:System.Globalization.NumberFormatInfo" /> class that is culture-independent (invariant).</summary>
	public NumberFormatInfo()
		: this(read_only: false)
	{
	}

	private void InitPatterns()
	{
		string[] array = decimalFormats.Split(new char[1] { ';' }, 2);
		string[] array2;
		string[] array3;
		if (array.Length == 2)
		{
			array2 = array[0].Split(new char[1] { '.' }, 2);
			if (array2.Length == 2)
			{
				numberDecimalDigits = 0;
				for (int i = 0; i < array2[1].Length && array2[1][i] == digitPattern[0]; i++)
				{
					numberDecimalDigits++;
				}
				array3 = array2[0].Split(',');
				if (array3.Length > 1)
				{
					numberGroupSizes = new int[array3.Length - 1];
					for (int j = 0; j < numberGroupSizes.Length; j++)
					{
						string text = array3[j + 1];
						numberGroupSizes[j] = text.Length;
					}
				}
				else
				{
					numberGroupSizes = new int[1];
				}
				if (array[1].StartsWith("(") && array[1].EndsWith(")"))
				{
					numberNegativePattern = 0;
				}
				else if (array[1].StartsWith("- "))
				{
					numberNegativePattern = 2;
				}
				else if (array[1].StartsWith("-"))
				{
					numberNegativePattern = 1;
				}
				else if (array[1].EndsWith(" -"))
				{
					numberNegativePattern = 4;
				}
				else if (array[1].EndsWith("-"))
				{
					numberNegativePattern = 3;
				}
				else
				{
					numberNegativePattern = 1;
				}
			}
		}
		array = currencyFormats.Split(new char[1] { ';' }, 2);
		if (array.Length == 2)
		{
			array2 = array[0].Split(new char[1] { '.' }, 2);
			if (array2.Length == 2)
			{
				currencyDecimalDigits = 0;
				for (int k = 0; k < array2[1].Length && array2[1][k] == zeroPattern[0]; k++)
				{
					currencyDecimalDigits++;
				}
				array3 = array2[0].Split(',');
				if (array3.Length > 1)
				{
					currencyGroupSizes = new int[array3.Length - 1];
					for (int l = 0; l < currencyGroupSizes.Length; l++)
					{
						string text2 = array3[l + 1];
						currencyGroupSizes[l] = text2.Length;
					}
				}
				else
				{
					currencyGroupSizes = new int[1];
				}
				if (array[1].StartsWith("(¤ ") && array[1].EndsWith(")"))
				{
					currencyNegativePattern = 14;
				}
				else if (array[1].StartsWith("(¤") && array[1].EndsWith(")"))
				{
					currencyNegativePattern = 0;
				}
				else if (array[1].StartsWith("¤ ") && array[1].EndsWith("-"))
				{
					currencyNegativePattern = 11;
				}
				else if (array[1].StartsWith("¤") && array[1].EndsWith("-"))
				{
					currencyNegativePattern = 3;
				}
				else if (array[1].StartsWith("(") && array[1].EndsWith(" ¤"))
				{
					currencyNegativePattern = 15;
				}
				else if (array[1].StartsWith("(") && array[1].EndsWith("¤"))
				{
					currencyNegativePattern = 4;
				}
				else if (array[1].StartsWith("-") && array[1].EndsWith(" ¤"))
				{
					currencyNegativePattern = 8;
				}
				else if (array[1].StartsWith("-") && array[1].EndsWith("¤"))
				{
					currencyNegativePattern = 5;
				}
				else if (array[1].StartsWith("-¤ "))
				{
					currencyNegativePattern = 9;
				}
				else if (array[1].StartsWith("-¤"))
				{
					currencyNegativePattern = 1;
				}
				else if (array[1].StartsWith("¤ -"))
				{
					currencyNegativePattern = 12;
				}
				else if (array[1].StartsWith("¤-"))
				{
					currencyNegativePattern = 2;
				}
				else if (array[1].EndsWith(" ¤-"))
				{
					currencyNegativePattern = 10;
				}
				else if (array[1].EndsWith("¤-"))
				{
					currencyNegativePattern = 7;
				}
				else if (array[1].EndsWith("- ¤"))
				{
					currencyNegativePattern = 13;
				}
				else if (array[1].EndsWith("-¤"))
				{
					currencyNegativePattern = 6;
				}
				else
				{
					currencyNegativePattern = 0;
				}
				if (array[0].StartsWith("¤ "))
				{
					currencyPositivePattern = 2;
				}
				else if (array[0].StartsWith("¤"))
				{
					currencyPositivePattern = 0;
				}
				else if (array[0].EndsWith(" ¤"))
				{
					currencyPositivePattern = 3;
				}
				else if (array[0].EndsWith("¤"))
				{
					currencyPositivePattern = 1;
				}
				else
				{
					currencyPositivePattern = 0;
				}
			}
		}
		if (percentFormats.StartsWith("%"))
		{
			percentPositivePattern = 2;
			percentNegativePattern = 2;
		}
		else if (percentFormats.EndsWith(" %"))
		{
			percentPositivePattern = 0;
			percentNegativePattern = 0;
		}
		else if (percentFormats.EndsWith("%"))
		{
			percentPositivePattern = 1;
			percentNegativePattern = 1;
		}
		else
		{
			percentPositivePattern = 0;
			percentNegativePattern = 0;
		}
		array2 = percentFormats.Split(new char[1] { '.' }, 2);
		if (array2.Length != 2)
		{
			return;
		}
		percentDecimalDigits = 0;
		for (int m = 0; m < array2[1].Length && array2[1][m] == digitPattern[0]; m++)
		{
			percentDecimalDigits++;
		}
		array3 = array2[0].Split(',');
		if (array3.Length > 1)
		{
			percentGroupSizes = new int[array3.Length - 1];
			for (int n = 0; n < percentGroupSizes.Length; n++)
			{
				string text3 = array3[n + 1];
				percentGroupSizes[n] = text3.Length;
			}
		}
		else
		{
			percentGroupSizes = new int[1];
		}
	}

	/// <summary>Gets an object of the specified type that provides a number formatting service.</summary>
	/// <returns>The current <see cref="T:System.Globalization.NumberFormatInfo" />, if <paramref name="formatType" /> is the same as the type of the current <see cref="T:System.Globalization.NumberFormatInfo" />; otherwise, null.</returns>
	/// <param name="formatType">The <see cref="T:System.Type" /> of the required formatting service. </param>
	public object GetFormat(Type formatType)
	{
		return (formatType != typeof(NumberFormatInfo)) ? null : this;
	}

	/// <summary>Creates a shallow copy of the <see cref="T:System.Globalization.NumberFormatInfo" />.</summary>
	/// <returns>A new <see cref="T:System.Globalization.NumberFormatInfo" /> copied from the original <see cref="T:System.Globalization.NumberFormatInfo" />.</returns>
	public object Clone()
	{
		NumberFormatInfo numberFormatInfo = (NumberFormatInfo)MemberwiseClone();
		numberFormatInfo.isReadOnly = false;
		return numberFormatInfo;
	}

	/// <summary>Returns a read-only <see cref="T:System.Globalization.NumberFormatInfo" /> wrapper.</summary>
	/// <returns>A read-only <see cref="T:System.Globalization.NumberFormatInfo" /> wrapper around <paramref name="nfi" />.</returns>
	/// <param name="nfi">The <see cref="T:System.Globalization.NumberFormatInfo" /> to wrap. </param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="nfi" /> is null. </exception>
	public static NumberFormatInfo ReadOnly(NumberFormatInfo nfi)
	{
		NumberFormatInfo numberFormatInfo = (NumberFormatInfo)nfi.Clone();
		numberFormatInfo.isReadOnly = true;
		return numberFormatInfo;
	}

	/// <summary>Gets the <see cref="T:System.Globalization.NumberFormatInfo" /> associated with the specified <see cref="T:System.IFormatProvider" />.</summary>
	/// <returns>The <see cref="T:System.Globalization.NumberFormatInfo" /> associated with the specified <see cref="T:System.IFormatProvider" />.</returns>
	/// <param name="formatProvider">The <see cref="T:System.IFormatProvider" /> used to get the <see cref="T:System.Globalization.NumberFormatInfo" />.-or- null to get <see cref="P:System.Globalization.NumberFormatInfo.CurrentInfo" />. </param>
	public static NumberFormatInfo GetInstance(IFormatProvider formatProvider)
	{
		if (formatProvider != null)
		{
			NumberFormatInfo numberFormatInfo = (NumberFormatInfo)formatProvider.GetFormat(typeof(NumberFormatInfo));
			if (numberFormatInfo != null)
			{
				return numberFormatInfo;
			}
		}
		return CurrentInfo;
	}
}

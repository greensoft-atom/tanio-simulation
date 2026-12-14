using System.Runtime.CompilerServices;
using System.Runtime.InteropServices;
using System.Runtime.Serialization;

namespace System.Text;

/// <summary>Represents a mutable string of characters. This class cannot be inherited.</summary>
/// <filterpriority>1</filterpriority>
[Serializable]
[ComVisible(true)]
[MonoTODO("Serialization format not compatible with .NET")]
public sealed class StringBuilder : ISerializable
{
	private const int constDefaultCapacity = 16;

	private int _length;

	private string _str;

	private string _cached_str;

	private int _maxCapacity;

	/// <summary>Gets the maximum capacity of this instance.</summary>
	/// <returns>The maximum number of characters this instance can hold.</returns>
	/// <filterpriority>2</filterpriority>
	public int MaxCapacity => _maxCapacity;

	/// <summary>Gets or sets the maximum number of characters that can be contained in the memory allocated by the current instance.</summary>
	/// <returns>The maximum number of characters that can be contained in the memory allocated by the current instance.</returns>
	/// <exception cref="T:System.ArgumentOutOfRangeException">The value specified for a set operation is less than the current length of this instance.-or- The value specified for a set operation is greater than the maximum capacity. </exception>
	/// <filterpriority>2</filterpriority>
	public int Capacity
	{
		get
		{
			if (_str.Length == 0)
			{
				return Math.Min(_maxCapacity, 16);
			}
			return _str.Length;
		}
		set
		{
			if (value < _length)
			{
				throw new ArgumentException("Capacity must be larger than length");
			}
			if (value > _maxCapacity)
			{
				throw new ArgumentOutOfRangeException("value", "Should be less than or equal to MaxCapacity");
			}
			InternalEnsureCapacity(value);
		}
	}

	/// <summary>Gets or sets the length of the current <see cref="T:System.Text.StringBuilder" /> object.</summary>
	/// <returns>The length of this instance.</returns>
	/// <exception cref="T:System.ArgumentOutOfRangeException">The value specified for a set operation is less than zero or greater than <see cref="P:System.Text.StringBuilder.MaxCapacity" />. </exception>
	/// <filterpriority>1</filterpriority>
	public int Length
	{
		get
		{
			return _length;
		}
		set
		{
			if (value < 0 || value > _maxCapacity)
			{
				throw new ArgumentOutOfRangeException();
			}
			if (value != _length)
			{
				if (value < _length)
				{
					InternalEnsureCapacity(value);
					_length = value;
				}
				else
				{
					Append('\0', value - _length);
				}
			}
		}
	}

	/// <summary>Gets or sets the character at the specified character position in this instance.</summary>
	/// <returns>The Unicode character at position <paramref name="index" />.</returns>
	/// <param name="index">The position of the character. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="index" /> is outside the bounds of this instance while setting a character. </exception>
	/// <exception cref="T:System.IndexOutOfRangeException">
	///   <paramref name="index" /> is outside the bounds of this instance while getting a character. </exception>
	/// <filterpriority>2</filterpriority>
	[IndexerName("Chars")]
	public char this[int index]
	{
		get
		{
			if (index >= _length || index < 0)
			{
				throw new IndexOutOfRangeException();
			}
			return _str[index];
		}
		set
		{
			if (index >= _length || index < 0)
			{
				throw new IndexOutOfRangeException();
			}
			if (_cached_str != null)
			{
				InternalEnsureCapacity(_length);
			}
			_str.InternalSetChar(index, value);
		}
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.Text.StringBuilder" /> class from the specified substring and capacity.</summary>
	/// <param name="value">The string that contains the substring used to initialize the value of this instance. If <paramref name="value" /> is null, the new <see cref="T:System.Text.StringBuilder" /> will contain the empty string (that is, it contains <see cref="F:System.String.Empty" />). </param>
	/// <param name="startIndex">The position within <paramref name="value" /> where the substring begins. </param>
	/// <param name="length">The number of characters in the substring. </param>
	/// <param name="capacity">The suggested starting size of the <see cref="T:System.Text.StringBuilder" />. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="capacity" /> is less than zero.-or- <paramref name="startIndex" /> plus <paramref name="length" /> is not a position within <paramref name="value" />. </exception>
	public StringBuilder(string value, int startIndex, int length, int capacity)
		: this(value, startIndex, length, capacity, int.MaxValue)
	{
	}

	private StringBuilder(string value, int startIndex, int length, int capacity, int maxCapacity)
	{
		if (value == null)
		{
			value = string.Empty;
		}
		if (startIndex < 0)
		{
			throw new ArgumentOutOfRangeException("startIndex", startIndex, "StartIndex cannot be less than zero.");
		}
		if (length < 0)
		{
			throw new ArgumentOutOfRangeException("length", length, "Length cannot be less than zero.");
		}
		if (capacity < 0)
		{
			throw new ArgumentOutOfRangeException("capacity", capacity, "capacity must be greater than zero.");
		}
		if (maxCapacity < 1)
		{
			throw new ArgumentOutOfRangeException("maxCapacity", "maxCapacity is less than one.");
		}
		if (capacity > maxCapacity)
		{
			throw new ArgumentOutOfRangeException("capacity", "Capacity exceeds maximum capacity.");
		}
		if (startIndex > value.Length - length)
		{
			throw new ArgumentOutOfRangeException("startIndex", startIndex, "StartIndex and length must refer to a location within the string.");
		}
		if (capacity == 0)
		{
			if (maxCapacity > 16)
			{
				capacity = 16;
			}
			else
			{
				_str = (_cached_str = string.Empty);
			}
		}
		_maxCapacity = maxCapacity;
		if (_str == null)
		{
			_str = string.InternalAllocateStr((length <= capacity) ? capacity : length);
		}
		if (length > 0)
		{
			string.CharCopy(_str, 0, value, startIndex, length);
		}
		_length = length;
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.Text.StringBuilder" /> class.</summary>
	public StringBuilder()
		: this(null)
	{
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.Text.StringBuilder" /> class using the specified capacity.</summary>
	/// <param name="capacity">The suggested starting size of this instance. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="capacity" /> is less than zero. </exception>
	public StringBuilder(int capacity)
		: this(string.Empty, 0, 0, capacity)
	{
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.Text.StringBuilder" /> class that starts with a specified capacity and can grow to a specified maximum.</summary>
	/// <param name="capacity">The suggested starting size of the <see cref="T:System.Text.StringBuilder" />. </param>
	/// <param name="maxCapacity">The maximum number of characters the current string can contain. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="maxCapacity" /> is less than one, <paramref name="capacity" /> is less than zero, or <paramref name="capacity" /> is greater than <paramref name="maxCapacity" />. </exception>
	public StringBuilder(int capacity, int maxCapacity)
		: this(string.Empty, 0, 0, capacity, maxCapacity)
	{
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.Text.StringBuilder" /> class using the specified string.</summary>
	/// <param name="value">The string used to initialize the value of the instance. If <paramref name="value" /> is null, the new <see cref="T:System.Text.StringBuilder" /> will contain the empty string (that is, it contains <see cref="F:System.String.Empty" />). </param>
	public StringBuilder(string value)
	{
		if (value == null)
		{
			value = string.Empty;
		}
		_length = value.Length;
		_str = (_cached_str = value);
		_maxCapacity = int.MaxValue;
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.Text.StringBuilder" /> class using the specified string and capacity.</summary>
	/// <param name="value">The string used to initialize the value of the instance. If <paramref name="value" /> is null, the new <see cref="T:System.Text.StringBuilder" /> will contain the empty string (that is, it contains <see cref="F:System.String.Empty" />). </param>
	/// <param name="capacity">The suggested starting size of the <see cref="T:System.Text.StringBuilder" />. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="capacity" /> is less than zero. </exception>
	public StringBuilder(string value, int capacity)
		: this((value != null) ? value : string.Empty, 0, value?.Length ?? 0, capacity)
	{
	}

	private StringBuilder(SerializationInfo info, StreamingContext context)
	{
		string text = info.GetString("m_StringValue");
		if (text == null)
		{
			text = string.Empty;
		}
		_length = text.Length;
		_str = (_cached_str = text);
		_maxCapacity = info.GetInt32("m_MaxCapacity");
		if (_maxCapacity < 0)
		{
			_maxCapacity = int.MaxValue;
		}
		Capacity = info.GetInt32("Capacity");
	}

	/// <summary>Populates a <see cref="T:System.Runtime.Serialization.SerializationInfo" /> object with the data necessary to deserialize the current <see cref="T:System.Text.StringBuilder" /> object.</summary>
	/// <param name="info">The object to populate with serialization information.</param>
	/// <param name="context">The place to store and retrieve serialized data. Reserved for future use.</param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="info" /> is null. </exception>
	void ISerializable.GetObjectData(SerializationInfo info, StreamingContext context)
	{
		info.AddValue("m_MaxCapacity", _maxCapacity);
		info.AddValue("Capacity", Capacity);
		info.AddValue("m_StringValue", ToString());
		info.AddValue("m_currentThread", 0);
	}

	/// <summary>Converts the value of this instance to a <see cref="T:System.String" />.</summary>
	/// <returns>A string whose value is the same as this instance.</returns>
	/// <filterpriority>1</filterpriority>
	public override string ToString()
	{
		if (_length == 0)
		{
			return string.Empty;
		}
		if (_cached_str != null)
		{
			return _cached_str;
		}
		if (_length < _str.Length >> 1)
		{
			_cached_str = _str.SubstringUnchecked(0, _length);
			return _cached_str;
		}
		_cached_str = _str;
		_str.InternalSetLength(_length);
		return _str;
	}

	/// <summary>Converts the value of a substring of this instance to a <see cref="T:System.String" />.</summary>
	/// <returns>A string whose value is the same as the specified substring of this instance.</returns>
	/// <param name="startIndex">The starting position of the substring in this instance. </param>
	/// <param name="length">The length of the substring. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="startIndex" /> or <paramref name="length" /> is less than zero.-or- The sum of <paramref name="startIndex" /> and <paramref name="length" /> is greater than the length of the current instance. </exception>
	/// <filterpriority>1</filterpriority>
	public string ToString(int startIndex, int length)
	{
		if (startIndex < 0 || length < 0 || startIndex > _length - length)
		{
			throw new ArgumentOutOfRangeException();
		}
		if (startIndex == 0 && length == _length)
		{
			return ToString();
		}
		return _str.SubstringUnchecked(startIndex, length);
	}

	/// <summary>Ensures that the capacity of this instance of <see cref="T:System.Text.StringBuilder" /> is at least the specified value.</summary>
	/// <returns>The new capacity of this instance.</returns>
	/// <param name="capacity">The minimum capacity to ensure. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="capacity" /> is less than zero.-or- Enlarging the value of this instance would exceed <see cref="P:System.Text.StringBuilder.MaxCapacity" />. </exception>
	/// <filterpriority>2</filterpriority>
	public int EnsureCapacity(int capacity)
	{
		if (capacity < 0)
		{
			throw new ArgumentOutOfRangeException("Capacity must be greater than 0.");
		}
		if (capacity <= _str.Length)
		{
			return _str.Length;
		}
		InternalEnsureCapacity(capacity);
		return _str.Length;
	}

	/// <summary>Returns a value indicating whether this instance is equal to a specified object.</summary>
	/// <returns>true if this instance and <paramref name="sb" /> have equal string, <see cref="P:System.Text.StringBuilder.Capacity" />, and <see cref="P:System.Text.StringBuilder.MaxCapacity" /> values; otherwise, false.</returns>
	/// <param name="sb">An object to compare with this instance or null. </param>
	/// <filterpriority>2</filterpriority>
	public bool Equals(StringBuilder sb)
	{
		if (sb == null)
		{
			return false;
		}
		if (_length == sb.Length && _str == sb._str)
		{
			return true;
		}
		return false;
	}

	/// <summary>Removes the specified range of characters from this instance.</summary>
	/// <returns>A reference to this instance after the excise operation has completed.</returns>
	/// <param name="startIndex">The zero-based position in this instance where removal begins. </param>
	/// <param name="length">The number of characters to remove. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">If <paramref name="startIndex" /> or <paramref name="length" /> is less than zero, or <paramref name="startIndex" /> + <paramref name="length" /> is greater than the length of this instance. </exception>
	/// <filterpriority>1</filterpriority>
	public StringBuilder Remove(int startIndex, int length)
	{
		if (startIndex < 0 || length < 0 || startIndex > _length - length)
		{
			throw new ArgumentOutOfRangeException();
		}
		if (_cached_str != null)
		{
			InternalEnsureCapacity(_length);
		}
		if (_length - (startIndex + length) > 0)
		{
			string.CharCopy(_str, startIndex, _str, startIndex + length, _length - (startIndex + length));
		}
		_length -= length;
		return this;
	}

	/// <summary>Replaces all occurrences of a specified character in this instance with another specified character.</summary>
	/// <returns>A reference to this instance with <paramref name="oldChar" /> replaced by <paramref name="newChar" />.</returns>
	/// <param name="oldChar">The character to replace. </param>
	/// <param name="newChar">The character that replaces <paramref name="oldChar" />. </param>
	/// <filterpriority>1</filterpriority>
	public StringBuilder Replace(char oldChar, char newChar)
	{
		return Replace(oldChar, newChar, 0, _length);
	}

	/// <summary>Replaces, within a substring of this instance, all occurrences of a specified character with another specified character.</summary>
	/// <returns>A reference to this instance with <paramref name="oldChar" /> replaced by <paramref name="newChar" /> in the range from <paramref name="startIndex" /> to <paramref name="startIndex" /> + <paramref name="count" /> -1.</returns>
	/// <param name="oldChar">The character to replace. </param>
	/// <param name="newChar">The character that replaces <paramref name="oldChar" />. </param>
	/// <param name="startIndex">The position in this instance where the substring begins. </param>
	/// <param name="count">The length of the substring. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="startIndex" /> + <paramref name="count" /> is greater than the length of the value of this instance.-or- <paramref name="startIndex" /> or <paramref name="count" /> is less than zero. </exception>
	/// <filterpriority>1</filterpriority>
	public StringBuilder Replace(char oldChar, char newChar, int startIndex, int count)
	{
		if (startIndex > _length - count || startIndex < 0 || count < 0)
		{
			throw new ArgumentOutOfRangeException();
		}
		if (_cached_str != null)
		{
			InternalEnsureCapacity(_str.Length);
		}
		for (int i = startIndex; i < startIndex + count; i++)
		{
			if (_str[i] == oldChar)
			{
				_str.InternalSetChar(i, newChar);
			}
		}
		return this;
	}

	/// <summary>Replaces all occurrences of a specified string in this instance with another specified string.</summary>
	/// <returns>A reference to this instance with all instances of <paramref name="oldValue" /> replaced by <paramref name="newValue" />.</returns>
	/// <param name="oldValue">The string to replace. </param>
	/// <param name="newValue">The string that replaces <paramref name="oldValue" />, or null. </param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="oldValue" /> is null. </exception>
	/// <exception cref="T:System.ArgumentException">The length of <paramref name="oldvalue" /> is zero. </exception>
	/// <exception cref="T:System.ArgumentOutOfRangeException">Enlarging the value of this instance would exceed <see cref="P:System.Text.StringBuilder.MaxCapacity" />. </exception>
	/// <filterpriority>1</filterpriority>
	public StringBuilder Replace(string oldValue, string newValue)
	{
		return Replace(oldValue, newValue, 0, _length);
	}

	/// <summary>Replaces, within a substring of this instance, all occurrences of a specified string with another specified string.</summary>
	/// <returns>A reference to this instance with all instances of <paramref name="oldValue" /> replaced by <paramref name="newValue" /> in the range from <paramref name="startIndex" /> to <paramref name="startIndex" /> + <paramref name="count" /> - 1.</returns>
	/// <param name="oldValue">The string to replace. </param>
	/// <param name="newValue">The string that replaces <paramref name="oldValue" />, or null. </param>
	/// <param name="startIndex">The position in this instance where the substring begins. </param>
	/// <param name="count">The length of the substring. </param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="oldValue" /> is null. </exception>
	/// <exception cref="T:System.ArgumentException">The length of <paramref name="oldvalue" /> is zero. </exception>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="startIndex" /> or <paramref name="count" /> is less than zero.-or- <paramref name="startIndex" /> plus <paramref name="count" /> indicates a character position not within this instance.-or- Enlarging the value of this instance would exceed <see cref="P:System.Text.StringBuilder.MaxCapacity" />. </exception>
	/// <filterpriority>1</filterpriority>
	public StringBuilder Replace(string oldValue, string newValue, int startIndex, int count)
	{
		if (oldValue == null)
		{
			throw new ArgumentNullException("The old value cannot be null.");
		}
		if (startIndex < 0 || count < 0 || startIndex > _length - count)
		{
			throw new ArgumentOutOfRangeException();
		}
		if (oldValue.Length == 0)
		{
			throw new ArgumentException("The old value cannot be zero length.");
		}
		string text = _str.Substring(startIndex, count);
		string text2 = text.Replace(oldValue, newValue);
		if ((object)text2 == text)
		{
			return this;
		}
		InternalEnsureCapacity(text2.Length + (_length - count));
		if (text2.Length < count)
		{
			string.CharCopy(_str, startIndex + text2.Length, _str, startIndex + count, _length - startIndex - count);
		}
		else if (text2.Length > count)
		{
			string.CharCopyReverse(_str, startIndex + text2.Length, _str, startIndex + count, _length - startIndex - count);
		}
		string.CharCopy(_str, startIndex, text2, 0, text2.Length);
		_length = text2.Length + (_length - count);
		return this;
	}

	/// <summary>Appends the string representation of the Unicode characters in a specified array to the end of this instance.</summary>
	/// <returns>A reference to this instance after the append operation has completed.</returns>
	/// <param name="value">The array of characters to append. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">Enlarging the value of this instance would exceed <see cref="P:System.Text.StringBuilder.MaxCapacity" />. </exception>
	/// <filterpriority>1</filterpriority>
	public StringBuilder Append(char[] value)
	{
		if (value == null)
		{
			return this;
		}
		int num = _length + value.Length;
		if (_cached_str != null || _str.Length < num)
		{
			InternalEnsureCapacity(num);
		}
		string.CharCopy(_str, _length, value, 0, value.Length);
		_length = num;
		return this;
	}

	/// <summary>Appends a copy of the specified string to the end of this instance.</summary>
	/// <returns>A reference to this instance after the append operation has completed.</returns>
	/// <param name="value">The string to append. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">Enlarging the value of this instance would exceed <see cref="P:System.Text.StringBuilder.MaxCapacity" />. </exception>
	/// <filterpriority>1</filterpriority>
	public StringBuilder Append(string value)
	{
		if (value == null)
		{
			return this;
		}
		if (_length == 0 && value.Length < _maxCapacity && value.Length > _str.Length)
		{
			_length = value.Length;
			_str = (_cached_str = value);
			return this;
		}
		int num = _length + value.Length;
		if (_cached_str != null || _str.Length < num)
		{
			InternalEnsureCapacity(num);
		}
		string.CharCopy(_str, _length, value, 0, value.Length);
		_length = num;
		return this;
	}

	/// <summary>Appends the string representation of a specified Boolean value to the end of this instance.</summary>
	/// <returns>A reference to this instance after the append operation has completed.</returns>
	/// <param name="value">The Boolean value to append. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">Enlarging the value of this instance would exceed <see cref="P:System.Text.StringBuilder.MaxCapacity" />. </exception>
	/// <filterpriority>1</filterpriority>
	public StringBuilder Append(bool value)
	{
		return Append(value.ToString());
	}

	/// <summary>Appends the string representation of a specified 8-bit unsigned integer to the end of this instance.</summary>
	/// <returns>A reference to this instance after the append operation has completed.</returns>
	/// <param name="value">The value to append. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">Enlarging the value of this instance would exceed <see cref="P:System.Text.StringBuilder.MaxCapacity" />. </exception>
	/// <filterpriority>1</filterpriority>
	public StringBuilder Append(byte value)
	{
		return Append(value.ToString());
	}

	/// <summary>Appends the string representation of a specified decimal number to the end of this instance.</summary>
	/// <returns>A reference to this instance after the append operation has completed.</returns>
	/// <param name="value">The value to append. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">Enlarging the value of this instance would exceed <see cref="P:System.Text.StringBuilder.MaxCapacity" />. </exception>
	/// <filterpriority>1</filterpriority>
	public StringBuilder Append(decimal value)
	{
		return Append(value.ToString());
	}

	/// <summary>Appends the string representation of a specified double-precision floating-point number to the end of this instance.</summary>
	/// <returns>A reference to this instance after the append operation has completed.</returns>
	/// <param name="value">The value to append. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">Enlarging the value of this instance would exceed <see cref="P:System.Text.StringBuilder.MaxCapacity" />. </exception>
	/// <filterpriority>1</filterpriority>
	public StringBuilder Append(double value)
	{
		return Append(value.ToString());
	}

	/// <summary>Appends the string representation of a specified 16-bit signed integer to the end of this instance.</summary>
	/// <returns>A reference to this instance after the append operation has completed.</returns>
	/// <param name="value">The value to append. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">Enlarging the value of this instance would exceed <see cref="P:System.Text.StringBuilder.MaxCapacity" />. </exception>
	/// <filterpriority>1</filterpriority>
	public StringBuilder Append(short value)
	{
		return Append(value.ToString());
	}

	/// <summary>Appends the string representation of a specified 32-bit signed integer to the end of this instance.</summary>
	/// <returns>A reference to this instance after the append operation has completed.</returns>
	/// <param name="value">The value to append. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">Enlarging the value of this instance would exceed <see cref="P:System.Text.StringBuilder.MaxCapacity" />. </exception>
	/// <filterpriority>1</filterpriority>
	public StringBuilder Append(int value)
	{
		return Append(value.ToString());
	}

	/// <summary>Appends the string representation of a specified 64-bit signed integer to the end of this instance.</summary>
	/// <returns>A reference to this instance after the append operation has completed.</returns>
	/// <param name="value">The value to append. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">Enlarging the value of this instance would exceed <see cref="P:System.Text.StringBuilder.MaxCapacity" />. </exception>
	/// <filterpriority>1</filterpriority>
	public StringBuilder Append(long value)
	{
		return Append(value.ToString());
	}

	/// <summary>Appends the string representation of a specified object to the end of this instance.</summary>
	/// <returns>A reference to this instance after the append operation has completed.</returns>
	/// <param name="value">The object to append. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">Enlarging the value of this instance would exceed <see cref="P:System.Text.StringBuilder.MaxCapacity" />. </exception>
	/// <filterpriority>1</filterpriority>
	public StringBuilder Append(object value)
	{
		if (value == null)
		{
			return this;
		}
		return Append(value.ToString());
	}

	/// <summary>Appends the string representation of a specified 8-bit signed integer to the end of this instance.</summary>
	/// <returns>A reference to this instance after the append operation has completed.</returns>
	/// <param name="value">The value to append. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">Enlarging the value of this instance would exceed <see cref="P:System.Text.StringBuilder.MaxCapacity" />. </exception>
	/// <filterpriority>1</filterpriority>
	[CLSCompliant(false)]
	public StringBuilder Append(sbyte value)
	{
		return Append(value.ToString());
	}

	/// <summary>Appends the string representation of a specified single-precision floating-point number to the end of this instance.</summary>
	/// <returns>A reference to this instance after the append operation has completed.</returns>
	/// <param name="value">The value to append. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">Enlarging the value of this instance would exceed <see cref="P:System.Text.StringBuilder.MaxCapacity" />. </exception>
	/// <filterpriority>1</filterpriority>
	public StringBuilder Append(float value)
	{
		return Append(value.ToString());
	}

	/// <summary>Appends the string representation of a specified 16-bit unsigned integer to the end of this instance.</summary>
	/// <returns>A reference to this instance after the append operation has completed.</returns>
	/// <param name="value">The value to append. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">Enlarging the value of this instance would exceed <see cref="P:System.Text.StringBuilder.MaxCapacity" />. </exception>
	/// <filterpriority>1</filterpriority>
	[CLSCompliant(false)]
	public StringBuilder Append(ushort value)
	{
		return Append(value.ToString());
	}

	/// <summary>Appends the string representation of a specified 32-bit unsigned integer to the end of this instance.</summary>
	/// <returns>A reference to this instance after the append operation has completed.</returns>
	/// <param name="value">The value to append. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">Enlarging the value of this instance would exceed <see cref="P:System.Text.StringBuilder.MaxCapacity" />. </exception>
	/// <filterpriority>1</filterpriority>
	[CLSCompliant(false)]
	public StringBuilder Append(uint value)
	{
		return Append(value.ToString());
	}

	/// <summary>Appends the string representation of a specified 64-bit unsigned integer to the end of this instance.</summary>
	/// <returns>A reference to this instance after the append operation has completed.</returns>
	/// <param name="value">The value to append. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">Enlarging the value of this instance would exceed <see cref="P:System.Text.StringBuilder.MaxCapacity" />. </exception>
	/// <filterpriority>1</filterpriority>
	[CLSCompliant(false)]
	public StringBuilder Append(ulong value)
	{
		return Append(value.ToString());
	}

	/// <summary>Appends the string representation of a specified Unicode character to the end of this instance.</summary>
	/// <returns>A reference to this instance after the append operation has completed.</returns>
	/// <param name="value">The Unicode character to append. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">Enlarging the value of this instance would exceed <see cref="P:System.Text.StringBuilder.MaxCapacity" />. </exception>
	/// <filterpriority>1</filterpriority>
	public StringBuilder Append(char value)
	{
		int num = _length + 1;
		if (_cached_str != null || _str.Length < num)
		{
			InternalEnsureCapacity(num);
		}
		_str.InternalSetChar(_length, value);
		_length = num;
		return this;
	}

	/// <summary>Appends a specified number of copies of the string representation of a Unicode character to the end of this instance.</summary>
	/// <returns>A reference to this instance after the append operation has completed.</returns>
	/// <param name="value">The character to append. </param>
	/// <param name="repeatCount">The number of times to append <paramref name="value" />. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="repeatCount" /> is less than zero.-or- Enlarging the value of this instance would exceed <see cref="P:System.Text.StringBuilder.MaxCapacity" />. </exception>
	/// <exception cref="T:System.OutOfMemoryException">Out of memory.</exception>
	/// <filterpriority>1</filterpriority>
	public StringBuilder Append(char value, int repeatCount)
	{
		if (repeatCount < 0)
		{
			throw new ArgumentOutOfRangeException();
		}
		InternalEnsureCapacity(_length + repeatCount);
		for (int i = 0; i < repeatCount; i++)
		{
			_str.InternalSetChar(_length++, value);
		}
		return this;
	}

	/// <summary>Appends the string representation of a specified subarray of Unicode characters to the end of this instance.</summary>
	/// <returns>A reference to this instance after the append operation has completed.</returns>
	/// <param name="value">A character array. </param>
	/// <param name="startIndex">The zero-based starting position in <paramref name="value" />. </param>
	/// <param name="charCount">The number of characters to append. </param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="value" /> is null, and <paramref name="startIndex" /> and <paramref name="charCount" /> are not zero. </exception>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="charCount" /> is less than zero.-or- <paramref name="startIndex" /> is less than zero.-or- <paramref name="startIndex" /> + <paramref name="charCount" /> is greater than the length of <paramref name="value" />.-or- Enlarging the value of this instance would exceed <see cref="P:System.Text.StringBuilder.MaxCapacity" />. </exception>
	/// <filterpriority>1</filterpriority>
	public StringBuilder Append(char[] value, int startIndex, int charCount)
	{
		if (value == null)
		{
			if (startIndex != 0 || charCount != 0)
			{
				throw new ArgumentNullException("value");
			}
			return this;
		}
		if (charCount < 0 || startIndex < 0 || startIndex > value.Length - charCount)
		{
			throw new ArgumentOutOfRangeException();
		}
		int num = _length + charCount;
		InternalEnsureCapacity(num);
		string.CharCopy(_str, _length, value, startIndex, charCount);
		_length = num;
		return this;
	}

	/// <summary>Appends a copy of a specified substring to the end of this instance.</summary>
	/// <returns>A reference to this instance after the append operation has completed.</returns>
	/// <param name="value">The string that contains the substring to append. </param>
	/// <param name="startIndex">The zero-based starting position of the substring within <paramref name="value" />. </param>
	/// <param name="count">The number of characters in <paramref name="value" /> to append. </param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="value" /> is null, and <paramref name="startIndex" /> and <paramref name="count" /> are not zero. </exception>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="count" /> less than zero.-or- <paramref name="startIndex" /> less than zero.-or- <paramref name="startIndex" /> + <paramref name="count" /> is greater than the length of <paramref name="value" />.-or- Enlarging the value of this instance would exceed <see cref="P:System.Text.StringBuilder.MaxCapacity" />. </exception>
	/// <filterpriority>1</filterpriority>
	public StringBuilder Append(string value, int startIndex, int count)
	{
		if (value == null)
		{
			if (startIndex != 0 && count != 0)
			{
				throw new ArgumentNullException("value");
			}
			return this;
		}
		if (count < 0 || startIndex < 0 || startIndex > value.Length - count)
		{
			throw new ArgumentOutOfRangeException();
		}
		int num = _length + count;
		if (_cached_str != null || _str.Length < num)
		{
			InternalEnsureCapacity(num);
		}
		string.CharCopy(_str, _length, value, startIndex, count);
		_length = num;
		return this;
	}

	/// <summary>Appends the default line terminator to the end of the current <see cref="T:System.Text.StringBuilder" /> object.</summary>
	/// <returns>A reference to this instance after the append operation has completed.</returns>
	/// <exception cref="T:System.ArgumentOutOfRangeException">Enlarging the value of this instance would exceed <see cref="P:System.Text.StringBuilder.MaxCapacity" />. </exception>
	/// <filterpriority>1</filterpriority>
	[ComVisible(false)]
	public StringBuilder AppendLine()
	{
		return Append(Environment.NewLine);
	}

	/// <summary>Appends a copy of the specified string followed by the default line terminator to the end of the current <see cref="T:System.Text.StringBuilder" /> object.</summary>
	/// <returns>A reference to this instance after the append operation has completed.</returns>
	/// <param name="value">The <see cref="T:System.String" /> to append. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">Enlarging the value of this instance would exceed <see cref="P:System.Text.StringBuilder.MaxCapacity" />. </exception>
	/// <filterpriority>1</filterpriority>
	[ComVisible(false)]
	public StringBuilder AppendLine(string value)
	{
		return Append(value).Append(Environment.NewLine);
	}

	/// <summary>Appends the string returned by processing a composite format string, which contains zero or more format items, to this instance. Each format item is replaced by the string representation of a corresponding argument in a parameter array.</summary>
	/// <returns>A reference to this instance with <paramref name="format" /> appended. Each format item in <paramref name="format" /> is replaced by the string representation of the corresponding object argument.</returns>
	/// <param name="format">A composite format string (see Remarks). </param>
	/// <param name="args">An array of objects to format. </param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="format" /> or <paramref name="args" /> is null. </exception>
	/// <exception cref="T:System.FormatException">
	///   <paramref name="format" /> is invalid. -or-The index of a format item is less than 0 (zero), or greater than or equal to the length of the <paramref name="args" /> array.</exception>
	/// <exception cref="T:System.ArgumentOutOfRangeException">The length of the expanded string would exceed <see cref="P:System.Text.StringBuilder.MaxCapacity" />. </exception>
	/// <filterpriority>2</filterpriority>
	public StringBuilder AppendFormat(string format, params object[] args)
	{
		return AppendFormat(null, format, args);
	}

	/// <summary>Appends the string returned by processing a composite format string, which contains zero or more format items, to this instance. Each format item is replaced by the string representation of a corresponding argument in a parameter array using a specified format provider.</summary>
	/// <returns>A reference to this instance after the append operation has completed. After the append operation, this instance contains any data that existed before the operation, suffixed by a copy of <paramref name="format" />, where each format item is replaced by the string representation of the corresponding object argument. </returns>
	/// <param name="provider">An object that supplies culture-specific formatting information. </param>
	/// <param name="format">A composite format string (see Remarks). </param>
	/// <param name="args">An array of objects to format.</param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="format" /> is null. </exception>
	/// <exception cref="T:System.FormatException">
	///   <paramref name="format" /> is invalid.-or-The index of a format item is less than 0 (zero), or greater than or equal to the length of the <paramref name="args" /> array. </exception>
	/// <exception cref="T:System.ArgumentOutOfRangeException">The length of the expanded  string would exceed <see cref="P:System.Text.StringBuilder.MaxCapacity" />. </exception>
	/// <filterpriority>2</filterpriority>
	public StringBuilder AppendFormat(IFormatProvider provider, string format, params object[] args)
	{
		string.FormatHelper(this, provider, format, args);
		return this;
	}

	/// <summary>Appends the string returned by processing a composite format string, which contains zero or more format items, to this instance. Each format item is replaced by the string representation of a single argument.</summary>
	/// <returns>A reference to this instance with <paramref name="format" /> appended. Each format item in <paramref name="format" /> is replaced by the string representation of <paramref name="arg0" />.</returns>
	/// <param name="format">A composite format string (see Remarks). </param>
	/// <param name="arg0">An object to format. </param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="format" /> is null. </exception>
	/// <exception cref="T:System.FormatException">
	///   <paramref name="format" /> is invalid. -or-The index of a format item is less than 0 (zero), or greater than or equal to 1.</exception>
	/// <exception cref="T:System.ArgumentOutOfRangeException">The length of the expanded string would exceed <see cref="P:System.Text.StringBuilder.MaxCapacity" />. </exception>
	/// <filterpriority>2</filterpriority>
	public StringBuilder AppendFormat(string format, object arg0)
	{
		return AppendFormat(null, format, arg0);
	}

	/// <summary>Appends the string returned by processing a composite format string, which contains zero or more format items, to this instance. Each format item is replaced by the string representation of either of two arguments.</summary>
	/// <returns>A reference to this instance with <paramref name="format" /> appended. Each format item in <paramref name="format" /> is replaced by the string representation of the corresponding object argument.</returns>
	/// <param name="format">A composite format string (see Remarks). </param>
	/// <param name="arg0">The first object to format. </param>
	/// <param name="arg1">The second object to format. </param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="format" /> is null. </exception>
	/// <exception cref="T:System.FormatException">
	///   <paramref name="format" /> is invalid. -or-The index of a format item is less than 0 (zero), or greater than or equal to 2.</exception>
	/// <exception cref="T:System.ArgumentOutOfRangeException">The length of the expanded string would exceed <see cref="P:System.Text.StringBuilder.MaxCapacity" />. </exception>
	/// <filterpriority>2</filterpriority>
	public StringBuilder AppendFormat(string format, object arg0, object arg1)
	{
		return AppendFormat(null, format, arg0, arg1);
	}

	/// <summary>Appends the string returned by processing a composite format string, which contains zero or more format items, to this instance. Each format item is replaced by the string representation of either of three arguments.</summary>
	/// <returns>A reference to this instance with <paramref name="format" /> appended. Each format item in <paramref name="format" /> is replaced by the string representation of the corresponding object argument.</returns>
	/// <param name="format">A composite format string (see Remarks). </param>
	/// <param name="arg0">The first object to format. </param>
	/// <param name="arg1">The second object to format. </param>
	/// <param name="arg2">The third object to format. </param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="format" /> is null. </exception>
	/// <exception cref="T:System.FormatException">
	///   <paramref name="format" /> is invalid. -or-The index of a format item is less than 0 (zero), or greater than or equal to 3.</exception>
	/// <exception cref="T:System.ArgumentOutOfRangeException">The length of the expanded string would exceed <see cref="P:System.Text.StringBuilder.MaxCapacity" />. </exception>
	/// <filterpriority>2</filterpriority>
	public StringBuilder AppendFormat(string format, object arg0, object arg1, object arg2)
	{
		return AppendFormat(null, format, arg0, arg1, arg2);
	}

	/// <summary>Inserts the string representation of a specified array of Unicode characters into this instance at the specified character position.</summary>
	/// <returns>A reference to this instance after the insert operation has completed.</returns>
	/// <param name="index">The position in this instance where insertion begins. </param>
	/// <param name="value">The character array to insert. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="index" /> is less than zero or greater than the length of this instance.-or- Enlarging the value of this instance would exceed <see cref="P:System.Text.StringBuilder.MaxCapacity" />. </exception>
	/// <filterpriority>1</filterpriority>
	public StringBuilder Insert(int index, char[] value)
	{
		return Insert(index, new string(value));
	}

	/// <summary>Inserts a string into this instance at the specified character position.</summary>
	/// <returns>A reference to this instance after the insert operation has completed.</returns>
	/// <param name="index">The position in this instance where insertion begins. </param>
	/// <param name="value">The string to insert. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="index" /> is less than zero or greater than the current length of this instance. -or-The current length of this <see cref="T:System.Text.StringBuilder" /> object plus the length of <paramref name="value" /> exceeds <see cref="P:System.Text.StringBuilder.MaxCapacity" />.</exception>
	/// <filterpriority>1</filterpriority>
	public StringBuilder Insert(int index, string value)
	{
		if (index > _length || index < 0)
		{
			throw new ArgumentOutOfRangeException();
		}
		if (value == null || value.Length == 0)
		{
			return this;
		}
		InternalEnsureCapacity(_length + value.Length);
		string.CharCopyReverse(_str, index + value.Length, _str, index, _length - index);
		string.CharCopy(_str, index, value, 0, value.Length);
		_length += value.Length;
		return this;
	}

	/// <summary>Inserts the string representation of a Boolean value into this instance at the specified character position.</summary>
	/// <returns>A reference to this instance after the insert operation has completed.</returns>
	/// <param name="index">The position in this instance where insertion begins. </param>
	/// <param name="value">The value to insert. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="index" /> is less than zero or greater than the length of this instance.-or- Enlarging the value of this instance would exceed <see cref="P:System.Text.StringBuilder.MaxCapacity" />. </exception>
	/// <filterpriority>1</filterpriority>
	public StringBuilder Insert(int index, bool value)
	{
		return Insert(index, value.ToString());
	}

	/// <summary>Inserts the string representation of a specified 8-bit unsigned integer into this instance at the specified character position.</summary>
	/// <returns>A reference to this instance after the insert operation has completed.</returns>
	/// <param name="index">The position in this instance where insertion begins. </param>
	/// <param name="value">The value to insert. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="index" /> is less than zero or greater than the length of this instance.-or- Enlarging the value of this instance would exceed <see cref="P:System.Text.StringBuilder.MaxCapacity" />. </exception>
	/// <filterpriority>1</filterpriority>
	public StringBuilder Insert(int index, byte value)
	{
		return Insert(index, value.ToString());
	}

	/// <summary>Inserts the string representation of a specified Unicode character into this instance at the specified character position.</summary>
	/// <returns>A reference to this instance after the insert operation has completed.</returns>
	/// <param name="index">The position in this instance where insertion begins. </param>
	/// <param name="value">The value to insert. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="index" /> is less than zero or greater than the length of this instance.-or- Enlarging the value of this instance would exceed <see cref="P:System.Text.StringBuilder.MaxCapacity" />. </exception>
	/// <filterpriority>1</filterpriority>
	public StringBuilder Insert(int index, char value)
	{
		if (index > _length || index < 0)
		{
			throw new ArgumentOutOfRangeException("index");
		}
		InternalEnsureCapacity(_length + 1);
		string.CharCopyReverse(_str, index + 1, _str, index, _length - index);
		_str.InternalSetChar(index, value);
		_length++;
		return this;
	}

	/// <summary>Inserts the string representation of a decimal number into this instance at the specified character position.</summary>
	/// <returns>A reference to this instance after the insert operation has completed.</returns>
	/// <param name="index">The position in this instance where insertion begins. </param>
	/// <param name="value">The value to insert. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="index" /> is less than zero or greater than the length of this instance.-or- Enlarging the value of this instance would exceed <see cref="P:System.Text.StringBuilder.MaxCapacity" />. </exception>
	/// <filterpriority>1</filterpriority>
	public StringBuilder Insert(int index, decimal value)
	{
		return Insert(index, value.ToString());
	}

	/// <summary>Inserts the string representation of a double-precision floating-point number into this instance at the specified character position.</summary>
	/// <returns>A reference to this instance after the insert operation has completed.</returns>
	/// <param name="index">The position in this instance where insertion begins. </param>
	/// <param name="value">The value to insert. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="index" /> is less than zero or greater than the length of this instance.-or- Enlarging the value of this instance would exceed <see cref="P:System.Text.StringBuilder.MaxCapacity" />. </exception>
	/// <filterpriority>1</filterpriority>
	public StringBuilder Insert(int index, double value)
	{
		return Insert(index, value.ToString());
	}

	/// <summary>Inserts the string representation of a specified 16-bit signed integer into this instance at the specified character position.</summary>
	/// <returns>A reference to this instance after the insert operation has completed.</returns>
	/// <param name="index">The position in this instance where insertion begins. </param>
	/// <param name="value">The value to insert. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="index" /> is less than zero or greater than the length of this instance.-or- Enlarging the value of this instance would exceed <see cref="P:System.Text.StringBuilder.MaxCapacity" />. </exception>
	/// <filterpriority>1</filterpriority>
	public StringBuilder Insert(int index, short value)
	{
		return Insert(index, value.ToString());
	}

	/// <summary>Inserts the string representation of a specified 32-bit signed integer into this instance at the specified character position.</summary>
	/// <returns>A reference to this instance after the insert operation has completed.</returns>
	/// <param name="index">The position in this instance where insertion begins. </param>
	/// <param name="value">The value to insert. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="index" /> is less than zero or greater than the length of this instance.-or- Enlarging the value of this instance would exceed <see cref="P:System.Text.StringBuilder.MaxCapacity" />. </exception>
	/// <filterpriority>1</filterpriority>
	public StringBuilder Insert(int index, int value)
	{
		return Insert(index, value.ToString());
	}

	/// <summary>Inserts the string representation of a 64-bit signed integer into this instance at the specified character position.</summary>
	/// <returns>A reference to this instance after the insert operation has completed.</returns>
	/// <param name="index">The position in this instance where insertion begins. </param>
	/// <param name="value">The value to insert. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="index" /> is less than zero or greater than the length of this instance.-or- Enlarging the value of this instance would exceed <see cref="P:System.Text.StringBuilder.MaxCapacity" />. </exception>
	/// <filterpriority>1</filterpriority>
	public StringBuilder Insert(int index, long value)
	{
		return Insert(index, value.ToString());
	}

	/// <summary>Inserts the string representation of an object into this instance at the specified character position.</summary>
	/// <returns>A reference to this instance after the insert operation has completed.</returns>
	/// <param name="index">The position in this instance where insertion begins. </param>
	/// <param name="value">The object to insert or null. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="index" /> is less than zero or greater than the length of this instance.-or- Enlarging the value of this instance would exceed <see cref="P:System.Text.StringBuilder.MaxCapacity" />. </exception>
	/// <filterpriority>1</filterpriority>
	public StringBuilder Insert(int index, object value)
	{
		return Insert(index, value.ToString());
	}

	/// <summary>Inserts the string representation of a specified 8-bit signed integer into this instance at the specified character position.</summary>
	/// <returns>A reference to this instance after the insert operation has completed.</returns>
	/// <param name="index">The position in this instance where insertion begins. </param>
	/// <param name="value">The value to insert. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="index" /> is less than zero or greater than the length of this instance.-or- Enlarging the value of this instance would exceed <see cref="P:System.Text.StringBuilder.MaxCapacity" />. </exception>
	/// <filterpriority>1</filterpriority>
	[CLSCompliant(false)]
	public StringBuilder Insert(int index, sbyte value)
	{
		return Insert(index, value.ToString());
	}

	/// <summary>Inserts the string representation of a single-precision floating point number into this instance at the specified character position.</summary>
	/// <returns>A reference to this instance after the insert operation has completed.</returns>
	/// <param name="index">The position in this instance where insertion begins. </param>
	/// <param name="value">The value to insert. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="index" /> is less than zero or greater than the length of this instance.-or- Enlarging the value of this instance would exceed <see cref="P:System.Text.StringBuilder.MaxCapacity" />. </exception>
	/// <filterpriority>1</filterpriority>
	public StringBuilder Insert(int index, float value)
	{
		return Insert(index, value.ToString());
	}

	/// <summary>Inserts the string representation of a 16-bit unsigned integer into this instance at the specified character position.</summary>
	/// <returns>A reference to this instance after the insert operation has completed.</returns>
	/// <param name="index">The position in this instance where insertion begins. </param>
	/// <param name="value">The value to insert. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="index" /> is less than zero or greater than the length of this instance.-or- Enlarging the value of this instance would exceed <see cref="P:System.Text.StringBuilder.MaxCapacity" />. </exception>
	/// <filterpriority>1</filterpriority>
	[CLSCompliant(false)]
	public StringBuilder Insert(int index, ushort value)
	{
		return Insert(index, value.ToString());
	}

	/// <summary>Inserts the string representation of a 32-bit unsigned integer into this instance at the specified character position.</summary>
	/// <returns>A reference to this instance after the insert operation has completed.</returns>
	/// <param name="index">The position in this instance where insertion begins. </param>
	/// <param name="value">The value to insert. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="index" /> is less than zero or greater than the length of this instance.-or- Enlarging the value of this instance would exceed <see cref="P:System.Text.StringBuilder.MaxCapacity" />. </exception>
	/// <filterpriority>1</filterpriority>
	[CLSCompliant(false)]
	public StringBuilder Insert(int index, uint value)
	{
		return Insert(index, value.ToString());
	}

	/// <summary>Inserts the string representation of a 64-bit unsigned integer into this instance at the specified character position.</summary>
	/// <returns>A reference to this instance after the insert operation has completed.</returns>
	/// <param name="index">The position in this instance where insertion begins. </param>
	/// <param name="value">The value to insert. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="index" /> is less than zero or greater than the length of this instance.-or- Enlarging the value of this instance would exceed <see cref="P:System.Text.StringBuilder.MaxCapacity" />. </exception>
	/// <filterpriority>1</filterpriority>
	[CLSCompliant(false)]
	public StringBuilder Insert(int index, ulong value)
	{
		return Insert(index, value.ToString());
	}

	/// <summary>Inserts one or more copies of a specified string into this instance at the specified character position.</summary>
	/// <returns>A reference to this instance after insertion has completed.</returns>
	/// <param name="index">The position in this instance where insertion begins. </param>
	/// <param name="value">The string to insert. </param>
	/// <param name="count">The number of times to insert <paramref name="value" />. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="index" /> is less than zero or greater than the current length of this instance.-or- <paramref name="count" /> is less than zero. -or-The current length of this <see cref="T:System.Text.StringBuilder" /> object plus the length of <paramref name="value" /> times <paramref name="count" /> exceeds <see cref="P:System.Text.StringBuilder.MaxCapacity" />.</exception>
	/// <filterpriority>1</filterpriority>
	public StringBuilder Insert(int index, string value, int count)
	{
		if (count < 0)
		{
			throw new ArgumentOutOfRangeException();
		}
		if (value != null && value != string.Empty)
		{
			for (int i = 0; i < count; i++)
			{
				Insert(index, value);
			}
		}
		return this;
	}

	/// <summary>Inserts the string representation of a specified subarray of Unicode characters into this instance at the specified character position.</summary>
	/// <returns>A reference to this instance after the insert operation has completed.</returns>
	/// <param name="index">The position in this instance where insertion begins. </param>
	/// <param name="value">A character array. </param>
	/// <param name="startIndex">The starting index within <paramref name="value" />. </param>
	/// <param name="charCount">The number of characters to insert. </param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="value" /> is null, and <paramref name="startIndex" /> and <paramref name="charCount" /> are not zero. </exception>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="index" />, <paramref name="startIndex" />, or <paramref name="charCount" /> is less than zero.-or- <paramref name="index" /> is greater than the length of this instance.-or- <paramref name="startIndex" /> plus <paramref name="charCount" /> is not a position within <paramref name="value" />.-or- Enlarging the value of this instance would exceed <see cref="P:System.Text.StringBuilder.MaxCapacity" />. </exception>
	/// <filterpriority>1</filterpriority>
	public StringBuilder Insert(int index, char[] value, int startIndex, int charCount)
	{
		if (value == null)
		{
			if (startIndex == 0 && charCount == 0)
			{
				return this;
			}
			throw new ArgumentNullException("value");
		}
		if (charCount < 0 || startIndex < 0 || startIndex > value.Length - charCount)
		{
			throw new ArgumentOutOfRangeException();
		}
		return Insert(index, new string(value, startIndex, charCount));
	}

	private void InternalEnsureCapacity(int size)
	{
		if (size > _str.Length || (object)_cached_str == _str)
		{
			int num = _str.Length;
			if (size > num)
			{
				if ((object)_cached_str == _str && num < 16)
				{
					num = 16;
				}
				num <<= 1;
				if (size > num)
				{
					num = size;
				}
				if (num >= int.MaxValue || num < 0)
				{
					num = int.MaxValue;
				}
				if (num > _maxCapacity && size <= _maxCapacity)
				{
					num = _maxCapacity;
				}
				if (num > _maxCapacity)
				{
					throw new ArgumentOutOfRangeException("size", "capacity was less than the current size.");
				}
			}
			string text = string.InternalAllocateStr(num);
			if (_length > 0)
			{
				string.CharCopy(text, 0, _str, 0, _length);
			}
			_str = text;
		}
		_cached_str = null;
	}

	/// <summary>Copies the characters from a specified segment of this instance to a specified segment of a destination <see cref="T:System.Char" /> array.</summary>
	/// <param name="sourceIndex">The starting position in this instance where characters will be copied from. The index is zero-based.</param>
	/// <param name="destination">The <see cref="T:System.Char" /> array where characters will be copied to.</param>
	/// <param name="destinationIndex">The starting position in <paramref name="destination" /> where characters will be copied to. The index is zero-based.</param>
	/// <param name="count">The number of characters to be copied.</param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="destination" /> is null.</exception>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="sourceIndex" />, <paramref name="destinationIndex" />, or <paramref name="count" />, is less than zero.-or-<paramref name="sourceIndex" /> is greater than the length of this instance.</exception>
	/// <exception cref="T:System.ArgumentException">
	///   <paramref name="sourceIndex" /> + <paramref name="count" /> is greater than the length of this instance.-or-<paramref name="destinationIndex" /> + <paramref name="count" /> is greater than the length of <paramref name="destination" />.</exception>
	/// <filterpriority>1</filterpriority>
	[ComVisible(false)]
	public void CopyTo(int sourceIndex, char[] destination, int destinationIndex, int count)
	{
		if (destination == null)
		{
			throw new ArgumentNullException("destination");
		}
		if (Length - count < sourceIndex || destination.Length - count < destinationIndex || sourceIndex < 0 || destinationIndex < 0 || count < 0)
		{
			throw new ArgumentOutOfRangeException();
		}
		for (int i = 0; i < count; i++)
		{
			destination[destinationIndex + i] = _str[sourceIndex + i];
		}
	}
}

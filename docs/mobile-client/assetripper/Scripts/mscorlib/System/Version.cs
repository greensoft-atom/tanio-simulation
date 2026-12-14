using System.Runtime.InteropServices;

namespace System;

/// <summary>Represents the version number for an assembly, operating system, or the common language runtime. This class cannot be inherited.</summary>
/// <filterpriority>1</filterpriority>
[Serializable]
[ComVisible(true)]
public sealed class Version : IComparable, ICloneable, IComparable<Version>, IEquatable<Version>
{
	private const int UNDEFINED = -1;

	private int _Major;

	private int _Minor;

	private int _Build;

	private int _Revision;

	/// <summary>Gets the value of the build component of the version number for the current <see cref="T:System.Version" /> object.</summary>
	/// <returns>The build number, or -1 if the build number is undefined.</returns>
	/// <filterpriority>1</filterpriority>
	public int Build => _Build;

	/// <summary>Gets the value of the major component of the version number for the current <see cref="T:System.Version" /> object.</summary>
	/// <returns>The major version number.</returns>
	/// <filterpriority>1</filterpriority>
	public int Major => _Major;

	/// <summary>Gets the value of the minor component of the version number for the current <see cref="T:System.Version" /> object.</summary>
	/// <returns>The minor version number.</returns>
	/// <filterpriority>1</filterpriority>
	public int Minor => _Minor;

	/// <summary>Gets the value of the revision component of the version number for the current <see cref="T:System.Version" /> object.</summary>
	/// <returns>The revision number, or -1 if the revision number is undefined.</returns>
	/// <filterpriority>1</filterpriority>
	public int Revision => _Revision;

	/// <summary>Gets the high 16 bits of the revision number.</summary>
	/// <returns>A 16-bit signed integer.</returns>
	public short MajorRevision => (short)(_Revision >> 16);

	/// <summary>Gets the low 16 bits of the revision number.</summary>
	/// <returns>A 16-bit signed integer.</returns>
	public short MinorRevision => (short)_Revision;

	/// <summary>Initializes a new instance of the <see cref="T:System.Version" /> class.</summary>
	public Version()
	{
		CheckedSet(2, 0, 0, -1, -1);
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.Version" /> class using the specified string.</summary>
	/// <param name="version">A string containing the major, minor, build, and revision numbers, where each number is delimited with a period character ('.'). </param>
	/// <exception cref="T:System.ArgumentException">
	///   <paramref name="version" /> has fewer than two components or more than four components. </exception>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="version" /> is null. </exception>
	/// <exception cref="T:System.ArgumentOutOfRangeException">A major, minor, build, or revision component is less than zero. </exception>
	/// <exception cref="T:System.FormatException">At least one component of <paramref name="version" /> does not parse to an integer. </exception>
	/// <exception cref="T:System.OverflowException">At least one component of <paramref name="version" /> represents a number greater than <see cref="F:System.Int32.MaxValue" />.</exception>
	public Version(string version)
	{
		int major = -1;
		int minor = -1;
		int build = -1;
		int revision = -1;
		if (version == null)
		{
			throw new ArgumentNullException("version");
		}
		string[] array = version.Split('.');
		int num = array.Length;
		if (num < 2 || num > 4)
		{
			throw new ArgumentException(Locale.GetText("There must be 2, 3 or 4 components in the version string."));
		}
		if (num > 0)
		{
			major = int.Parse(array[0]);
		}
		if (num > 1)
		{
			minor = int.Parse(array[1]);
		}
		if (num > 2)
		{
			build = int.Parse(array[2]);
		}
		if (num > 3)
		{
			revision = int.Parse(array[3]);
		}
		CheckedSet(num, major, minor, build, revision);
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.Version" /> class using the specified major and minor values.</summary>
	/// <param name="major">The major version number. </param>
	/// <param name="minor">The minor version number. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="major" /> or <paramref name="minor" /> is less than zero. </exception>
	public Version(int major, int minor)
	{
		CheckedSet(2, major, minor, 0, 0);
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.Version" /> class using the specified major, minor, and build values.</summary>
	/// <param name="major">The major version number. </param>
	/// <param name="minor">The minor version number. </param>
	/// <param name="build">The build number. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="major" />, <paramref name="minor" />, or <paramref name="build" /> is less than zero. </exception>
	public Version(int major, int minor, int build)
	{
		CheckedSet(3, major, minor, build, 0);
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.Version" /> class with the specified major, minor, build, and revision numbers.</summary>
	/// <param name="major">The major version number. </param>
	/// <param name="minor">The minor version number. </param>
	/// <param name="build">The build number. </param>
	/// <param name="revision">The revision number. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="major" />, <paramref name="minor" />, <paramref name="build" />, or <paramref name="revision" /> is less than zero. </exception>
	public Version(int major, int minor, int build, int revision)
	{
		CheckedSet(4, major, minor, build, revision);
	}

	private void CheckedSet(int defined, int major, int minor, int build, int revision)
	{
		if (major < 0)
		{
			throw new ArgumentOutOfRangeException("major");
		}
		_Major = major;
		if (minor < 0)
		{
			throw new ArgumentOutOfRangeException("minor");
		}
		_Minor = minor;
		if (defined == 2)
		{
			_Build = -1;
			_Revision = -1;
			return;
		}
		if (build < 0)
		{
			throw new ArgumentOutOfRangeException("build");
		}
		_Build = build;
		if (defined == 3)
		{
			_Revision = -1;
			return;
		}
		if (revision < 0)
		{
			throw new ArgumentOutOfRangeException("revision");
		}
		_Revision = revision;
	}

	/// <summary>Returns a new <see cref="T:System.Version" /> object whose value is the same as the current <see cref="T:System.Version" /> object.</summary>
	/// <returns>A new <see cref="T:System.Object" /> whose values are a copy of the current <see cref="T:System.Version" /> object.</returns>
	/// <filterpriority>2</filterpriority>
	public object Clone()
	{
		if (_Build == -1)
		{
			return new Version(_Major, _Minor);
		}
		if (_Revision == -1)
		{
			return new Version(_Major, _Minor, _Build);
		}
		return new Version(_Major, _Minor, _Build, _Revision);
	}

	/// <summary>Compares the current <see cref="T:System.Version" /> object to a specified object and returns an indication of their relative values.</summary>
	/// <returns>Return Value Description Less than zero The current <see cref="T:System.Version" /> object is a version before <paramref name="version" />. Zero The current <see cref="T:System.Version" /> object is the same version as <paramref name="version" />. Greater than zero The current <see cref="T:System.Version" /> object is a version subsequent to <paramref name="version" />.-or- <paramref name="version" /> is null. </returns>
	/// <param name="version">An object to compare, or null. </param>
	/// <exception cref="T:System.ArgumentException">
	///   <paramref name="version" /> is not of type <see cref="T:System.Version" />. </exception>
	/// <filterpriority>1</filterpriority>
	public int CompareTo(object version)
	{
		if (version == null)
		{
			return 1;
		}
		if (!(version is Version))
		{
			throw new ArgumentException(Locale.GetText("Argument to Version.CompareTo must be a Version."));
		}
		return CompareTo((Version)version);
	}

	/// <summary>Returns a value indicating whether the current <see cref="T:System.Version" /> object is equal to a specified object.</summary>
	/// <returns>true if the current <see cref="T:System.Version" /> object and <paramref name="obj" /> are both <see cref="T:System.Version" /> objects, and every component of the current <see cref="T:System.Version" /> object matches the corresponding component of <paramref name="obj" />; otherwise, false.</returns>
	/// <param name="obj">An object to compare with the current <see cref="T:System.Version" /> object, or null. </param>
	/// <filterpriority>1</filterpriority>
	public override bool Equals(object obj)
	{
		return Equals(obj as Version);
	}

	/// <summary>Compares the current <see cref="T:System.Version" /> object to a specified <see cref="T:System.Version" /> object and returns an indication of their relative values.</summary>
	/// <returns>Return Value Description Less than zero The current <see cref="T:System.Version" /> object is a version before <paramref name="value" />. Zero The current <see cref="T:System.Version" /> object is the same version as <paramref name="value" />. Greater than zero The current <see cref="T:System.Version" /> object is a version subsequent to <paramref name="value" />. -or-<paramref name="value" /> is null.</returns>
	/// <param name="value">A <see cref="T:System.Version" /> object to compare to the current <see cref="T:System.Version" /> object, or null.</param>
	/// <filterpriority>1</filterpriority>
	public int CompareTo(Version value)
	{
		if (value == null)
		{
			return 1;
		}
		if (_Major > value._Major)
		{
			return 1;
		}
		if (_Major < value._Major)
		{
			return -1;
		}
		if (_Minor > value._Minor)
		{
			return 1;
		}
		if (_Minor < value._Minor)
		{
			return -1;
		}
		if (_Build > value._Build)
		{
			return 1;
		}
		if (_Build < value._Build)
		{
			return -1;
		}
		if (_Revision > value._Revision)
		{
			return 1;
		}
		if (_Revision < value._Revision)
		{
			return -1;
		}
		return 0;
	}

	/// <summary>Returns a value indicating whether the current <see cref="T:System.Version" /> object and a specified <see cref="T:System.Version" /> object represent the same value.</summary>
	/// <returns>true if every component of the current <see cref="T:System.Version" /> object matches the corresponding component of the <paramref name="obj" /> parameter; otherwise, false.</returns>
	/// <param name="obj">A <see cref="T:System.Version" /> object to compare to the current <see cref="T:System.Version" /> object, or null.</param>
	/// <filterpriority>1</filterpriority>
	public bool Equals(Version obj)
	{
		return obj != null && obj._Major == _Major && obj._Minor == _Minor && obj._Build == _Build && obj._Revision == _Revision;
	}

	/// <summary>Returns a hash code for the current <see cref="T:System.Version" /> object.</summary>
	/// <returns>A 32-bit signed integer hash code.</returns>
	/// <filterpriority>2</filterpriority>
	public override int GetHashCode()
	{
		return (_Revision << 24) | (_Build << 16) | (_Minor << 8) | _Major;
	}

	/// <summary>Converts the value of the current <see cref="T:System.Version" /> object to its equivalent <see cref="T:System.String" /> representation.</summary>
	/// <returns>The <see cref="T:System.String" /> representation of the values of the major, minor, build, and revision components of the current <see cref="T:System.Version" /> object, as depicted in the following format. Each component is separated by a period character ('.'). Square brackets ('[' and ']') indicate a component that will not appear in the return value if the component is not defined: major.minor[.build[.revision]] For example, if you create a <see cref="T:System.Version" /> object using the constructor Version(1,1), the returned string is "1.1". If you create a <see cref="T:System.Version" /> object using the constructor Version(1,3,4,2), the returned string is "1.3.4.2".</returns>
	/// <filterpriority>1</filterpriority>
	public override string ToString()
	{
		string text = _Major + "." + _Minor;
		if (_Build != -1)
		{
			text = text + "." + _Build;
		}
		if (_Revision != -1)
		{
			text = text + "." + _Revision;
		}
		return text;
	}

	/// <summary>Converts the value of the current <see cref="T:System.Version" /> object to its equivalent <see cref="T:System.String" /> representation. A specified count indicates the number of components to return.</summary>
	/// <returns>The <see cref="T:System.String" /> representation of the values of the major, minor, build, and revision components of the current <see cref="T:System.Version" /> object, each separated by a period character ('.'). The <paramref name="fieldCount" /> parameter determines how many components are returned.fieldCount Return Value 0 An empty string (""). 1 major 2 major.minor 3 major.minor.build 4 major.minor.build.revision For example, if you create <see cref="T:System.Version" /> object using the constructor Version(1,3,5), ToString(2) returns "1.3" and ToString(4) throws an exception.</returns>
	/// <param name="fieldCount">The number of components to return. The <paramref name="fieldCount" /> ranges from 0 to 4. </param>
	/// <exception cref="T:System.ArgumentException">
	///   <paramref name="fieldCount" /> is less than 0, or more than 4.-or- <paramref name="fieldCount" /> is more than the number of components defined in the current <see cref="T:System.Version" /> object. </exception>
	/// <filterpriority>1</filterpriority>
	public string ToString(int fieldCount)
	{
		switch (fieldCount)
		{
		case 0:
			return string.Empty;
		case 1:
			return _Major.ToString();
		case 2:
			return _Major + "." + _Minor;
		case 3:
			if (_Build == -1)
			{
				throw new ArgumentException(Locale.GetText("fieldCount is larger than the number of components defined in this instance."));
			}
			return _Major + "." + _Minor + "." + _Build;
		case 4:
			if (_Build == -1 || _Revision == -1)
			{
				throw new ArgumentException(Locale.GetText("fieldCount is larger than the number of components defined in this instance."));
			}
			return _Major + "." + _Minor + "." + _Build + "." + _Revision;
		default:
			throw new ArgumentException(Locale.GetText("Invalid fieldCount parameter: ") + fieldCount);
		}
	}

	internal static Version CreateFromString(string info)
	{
		int major = 0;
		int minor = 0;
		int build = 0;
		int revision = 0;
		int num = 1;
		int num2 = -1;
		if (info == null)
		{
			return new Version(0, 0, 0, 0);
		}
		foreach (char c in info)
		{
			if (char.IsDigit(c))
			{
				num2 = ((num2 >= 0) ? (num2 * 10 + (c - 48)) : (c - 48));
			}
			else if (num2 >= 0)
			{
				switch (num)
				{
				case 1:
					major = num2;
					break;
				case 2:
					minor = num2;
					break;
				case 3:
					build = num2;
					break;
				case 4:
					revision = num2;
					break;
				}
				num2 = -1;
				num++;
			}
			if (num == 5)
			{
				break;
			}
		}
		if (num2 >= 0)
		{
			switch (num)
			{
			case 1:
				major = num2;
				break;
			case 2:
				minor = num2;
				break;
			case 3:
				build = num2;
				break;
			case 4:
				revision = num2;
				break;
			}
		}
		return new Version(major, minor, build, revision);
	}

	/// <summary>Determines whether two specified <see cref="T:System.Version" /> objects are equal.</summary>
	/// <returns>true if <paramref name="v1" /> equals <paramref name="v2" />; otherwise, false.</returns>
	/// <param name="v1">The first <see cref="T:System.Version" /> object. </param>
	/// <param name="v2">The second <see cref="T:System.Version" /> object. </param>
	/// <filterpriority>3</filterpriority>
	public static bool operator ==(Version v1, Version v2)
	{
		return object.Equals(v1, v2);
	}

	/// <summary>Determines whether two specified <see cref="T:System.Version" /> objects are not equal.</summary>
	/// <returns>true if <paramref name="v1" /> does not equal <paramref name="v2" />; otherwise, false.</returns>
	/// <param name="v1">The first <see cref="T:System.Version" /> object. </param>
	/// <param name="v2">The second <see cref="T:System.Version" /> object. </param>
	/// <filterpriority>3</filterpriority>
	public static bool operator !=(Version v1, Version v2)
	{
		return !object.Equals(v1, v2);
	}

	/// <summary>Determines whether the first specified <see cref="T:System.Version" /> object is greater than the second specified <see cref="T:System.Version" /> object.</summary>
	/// <returns>true if <paramref name="v1" /> is greater than <paramref name="v2" />; otherwise, false.</returns>
	/// <param name="v1">The first <see cref="T:System.Version" /> object. </param>
	/// <param name="v2">The second <see cref="T:System.Version" /> object. </param>
	/// <filterpriority>3</filterpriority>
	public static bool operator >(Version v1, Version v2)
	{
		return v1.CompareTo(v2) > 0;
	}

	/// <summary>Determines whether the first specified <see cref="T:System.Version" /> object is greater than or equal to the second specified <see cref="T:System.Version" /> object.</summary>
	/// <returns>true if <paramref name="v1" /> is greater than or equal to <paramref name="v2" />; otherwise, false.</returns>
	/// <param name="v1">The first <see cref="T:System.Version" /> object. </param>
	/// <param name="v2">The second <see cref="T:System.Version" /> object. </param>
	/// <filterpriority>3</filterpriority>
	public static bool operator >=(Version v1, Version v2)
	{
		return v1.CompareTo(v2) >= 0;
	}

	/// <summary>Determines whether the first specified <see cref="T:System.Version" /> object is less than the second specified <see cref="T:System.Version" /> object.</summary>
	/// <returns>true if <paramref name="v1" /> is less than <paramref name="v2" />; otherwise, false.</returns>
	/// <param name="v1">The first <see cref="T:System.Version" /> object. </param>
	/// <param name="v2">The second <see cref="T:System.Version" /> object. </param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="v1" /> is null. </exception>
	/// <filterpriority>3</filterpriority>
	public static bool operator <(Version v1, Version v2)
	{
		return v1.CompareTo(v2) < 0;
	}

	/// <summary>Determines whether the first specified <see cref="T:System.Version" /> object is less than or equal to the second <see cref="T:System.Version" /> object.</summary>
	/// <returns>true if <paramref name="v1" /> is less than or equal to <paramref name="v2" />; otherwise, false.</returns>
	/// <param name="v1">The first <see cref="T:System.Version" /> object. </param>
	/// <param name="v2">The second <see cref="T:System.Version" /> object. </param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="v1" /> is null. </exception>
	/// <filterpriority>3</filterpriority>
	public static bool operator <=(Version v1, Version v2)
	{
		return v1.CompareTo(v2) <= 0;
	}
}

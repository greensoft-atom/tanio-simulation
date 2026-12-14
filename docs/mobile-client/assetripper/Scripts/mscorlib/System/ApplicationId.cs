using System.Runtime.InteropServices;
using System.Text;

namespace System;

/// <summary>Contains information used to uniquely identify a manifest-based application. This class cannot be inherited.</summary>
/// <filterpriority>2</filterpriority>
[Serializable]
[ComVisible(true)]
public sealed class ApplicationId
{
	private byte[] _token;

	private string _name;

	private Version _version;

	private string _proc;

	private string _culture;

	/// <summary>Gets a string representing the culture information for the application.</summary>
	/// <returns>The culture information for the application.</returns>
	/// <filterpriority>2</filterpriority>
	public string Culture => _culture;

	/// <summary>Gets the name of the application.</summary>
	/// <returns>The name of the application.</returns>
	/// <filterpriority>2</filterpriority>
	public string Name => _name;

	/// <summary>Gets the target processor architecture for the application.</summary>
	/// <returns>The processor architecture of the application.</returns>
	/// <filterpriority>2</filterpriority>
	public string ProcessorArchitecture => _proc;

	/// <summary>Gets the public key token for the application.</summary>
	/// <returns>A byte array containing the public key token for the application.</returns>
	/// <filterpriority>2</filterpriority>
	public byte[] PublicKeyToken => (byte[])_token.Clone();

	/// <summary>Gets the version of the application.</summary>
	/// <returns>A <see cref="T:System.Version" /> that specifies the version of the application.</returns>
	/// <filterpriority>2</filterpriority>
	public Version Version => _version;

	/// <summary>Initializes a new instance of the <see cref="T:System.ApplicationId" /> class.</summary>
	/// <param name="publicKeyToken">The array of bytes representing the raw public key data. </param>
	/// <param name="name">The name of the application. </param>
	/// <param name="version">A <see cref="T:System.Version" /> object that specifies the version of the application. </param>
	/// <param name="processorArchitecture">The processor architecture of the application. </param>
	/// <param name="culture">The culture of the application. </param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="name " />is null.-or-<paramref name="version " />is null.-or-<paramref name="publicKeyToken " />is null.</exception>
	/// <exception cref="T:System.ArgumentException">
	///   <paramref name="name " />is an empty string.</exception>
	public ApplicationId(byte[] publicKeyToken, string name, Version version, string processorArchitecture, string culture)
	{
		if (publicKeyToken == null)
		{
			throw new ArgumentNullException("publicKeyToken");
		}
		if (name == null)
		{
			throw new ArgumentNullException("name");
		}
		if (version == null)
		{
			throw new ArgumentNullException("version");
		}
		_token = (byte[])publicKeyToken.Clone();
		_name = name;
		_version = version;
		_proc = processorArchitecture;
		_culture = culture;
	}

	/// <summary>Creates and returns an identical copy of the current application identity.</summary>
	/// <returns>An <see cref="T:System.ApplicationId" /> object that represents an exact copy of the original.</returns>
	/// <filterpriority>2</filterpriority>
	public ApplicationId Copy()
	{
		return new ApplicationId(_token, _name, _version, _proc, _culture);
	}

	/// <summary>Determines whether the specified <see cref="T:System.ApplicationId" /> object is equivalent to the current <see cref="T:System.ApplicationId" />.</summary>
	/// <returns>true if the specified <see cref="T:System.ApplicationId" /> object is equivalent to the current <see cref="T:System.ApplicationId" />; otherwise, false.</returns>
	/// <param name="o">The <see cref="T:System.ApplicationId" /> object to compare to the current <see cref="T:System.ApplicationId" />. </param>
	/// <filterpriority>2</filterpriority>
	public override bool Equals(object o)
	{
		if (o == null)
		{
			return false;
		}
		if (!(o is ApplicationId applicationId))
		{
			return false;
		}
		if (_name != applicationId._name)
		{
			return false;
		}
		if (_proc != applicationId._proc)
		{
			return false;
		}
		if (_culture != applicationId._culture)
		{
			return false;
		}
		if (!_version.Equals(applicationId._version))
		{
			return false;
		}
		if (_token.Length != applicationId._token.Length)
		{
			return false;
		}
		for (int i = 0; i < _token.Length; i++)
		{
			if (_token[i] != applicationId._token[i])
			{
				return false;
			}
		}
		return true;
	}

	/// <summary>Gets the hash code for the current application identity.</summary>
	/// <returns>The hash code for the current application identity.</returns>
	/// <filterpriority>2</filterpriority>
	public override int GetHashCode()
	{
		int num = _name.GetHashCode() ^ _version.GetHashCode();
		for (int i = 0; i < _token.Length; i++)
		{
			num ^= _token[i];
		}
		return num;
	}

	/// <summary>Creates and returns a string representation of the application identity.</summary>
	/// <returns>A string representation of the application identity.</returns>
	/// <filterpriority>2</filterpriority>
	public override string ToString()
	{
		StringBuilder stringBuilder = new StringBuilder();
		stringBuilder.Append(_name);
		if (_culture != null)
		{
			stringBuilder.AppendFormat(", culture=\"{0}\"", _culture);
		}
		stringBuilder.AppendFormat(", version=\"{0}\", publicKeyToken=\"", _version);
		for (int i = 0; i < _token.Length; i++)
		{
			stringBuilder.Append(_token[i].ToString("X2"));
		}
		if (_proc != null)
		{
			stringBuilder.AppendFormat("\", processorArchitecture =\"{0}\"", _proc);
		}
		else
		{
			stringBuilder.Append("\"");
		}
		return stringBuilder.ToString();
	}
}

using System.Globalization;
using System.Runtime.InteropServices;
using System.Security.Permissions;
using Mono.Security;

namespace System.Security.Policy;

/// <summary>Provides the Web site from which a code assembly originates as evidence for policy evaluation. This class cannot be inherited.</summary>
[Serializable]
[ComVisible(true)]
public sealed class Site : IBuiltInEvidence, IIdentityPermissionFactory
{
	internal string origin_site;

	/// <summary>Gets the site from which the code assembly originates.</summary>
	/// <returns>The name of the site from which the code assembly originates.</returns>
	public string Name => origin_site;

	/// <summary>Initializes a new instance of the <see cref="T:System.Security.Policy.Site" /> class with the Web site from which a code assembly originates.</summary>
	/// <param name="name">The Web site of origin for the associated code assembly. </param>
	/// <exception cref="T:System.ArgumentNullException">The <paramref name="name" /> parameter is null. </exception>
	public Site(string name)
	{
		if (name == null)
		{
			throw new ArgumentNullException("url");
		}
		if (!IsValid(name))
		{
			throw new ArgumentException(Locale.GetText("name is not valid"));
		}
		origin_site = name;
	}

	int IBuiltInEvidence.GetRequiredSize(bool verbose)
	{
		return ((!verbose) ? 1 : 3) + origin_site.Length;
	}

	[MonoTODO("IBuiltInEvidence")]
	int IBuiltInEvidence.InitFromBuffer(char[] buffer, int position)
	{
		return 0;
	}

	[MonoTODO("IBuiltInEvidence")]
	int IBuiltInEvidence.OutputToBuffer(char[] buffer, int position, bool verbose)
	{
		return 0;
	}

	/// <summary>Creates a new <see cref="T:System.Security.Policy.Site" /> from the specified URL.</summary>
	/// <returns>The new <see cref="T:System.Security.Policy.Site" />.</returns>
	/// <param name="url">The URL from which to create the new <see cref="T:System.Security.Policy.Site" />. </param>
	/// <exception cref="T:System.ArgumentException">The <paramref name="url" /> parameter is not a valid URL. -or-The <paramref name="url" /> parameter is a file name.</exception>
	public static Site CreateFromUrl(string url)
	{
		if (url == null)
		{
			throw new ArgumentNullException("url");
		}
		if (url.Length == 0)
		{
			throw new FormatException(Locale.GetText("Empty URL."));
		}
		string text = UrlToSite(url);
		if (text == null)
		{
			string message = string.Format(Locale.GetText("Invalid URL '{0}'."), url);
			throw new ArgumentException(message, "url");
		}
		return new Site(text);
	}

	/// <summary>Creates an equivalent copy of the <see cref="T:System.Security.Policy.Site" />.</summary>
	/// <returns>A new, identical copy of the <see cref="T:System.Security.Policy.Site" />.</returns>
	public object Copy()
	{
		return new Site(origin_site);
	}

	/// <summary>Creates an identity permission that corresponds to the current <see cref="T:System.Security.Policy.Site" />.</summary>
	/// <returns>A <see cref="T:System.Security.Permissions.SiteIdentityPermission" /> for the specified <see cref="T:System.Security.Policy.Site" />.</returns>
	/// <param name="evidence">The <see cref="T:System.Security.Policy.Evidence" /> from which to construct the identity permission. </param>
	public IPermission CreateIdentityPermission(Evidence evidence)
	{
		return new SiteIdentityPermission(origin_site);
	}

	/// <summary>Compares the current <see cref="T:System.Security.Policy.Site" /> to the specified object for equivalence.</summary>
	/// <returns>true if the two instances of the <see cref="T:System.Security.Policy.Site" /> class are equal; otherwise, false.</returns>
	/// <param name="o">The <see cref="T:System.Security.Policy.Site" /> to test for equivalence with the current object. </param>
	public override bool Equals(object o)
	{
		if (!(o is Site site))
		{
			return false;
		}
		return string.Compare(site.Name, origin_site, ignoreCase: true, CultureInfo.InvariantCulture) == 0;
	}

	/// <summary>Returns the hash code of the current Web site name.</summary>
	/// <returns>The hash code of the current Web site name.</returns>
	public override int GetHashCode()
	{
		return origin_site.GetHashCode();
	}

	/// <summary>Returns a string representation of the current <see cref="T:System.Security.Policy.Site" />.</summary>
	/// <returns>A representation the current <see cref="T:System.Security.Policy.Site" />.</returns>
	public override string ToString()
	{
		SecurityElement securityElement = new SecurityElement("System.Security.Policy.Site");
		securityElement.AddAttribute("version", "1");
		securityElement.AddChild(new SecurityElement("Name", origin_site));
		return securityElement.ToString();
	}

	internal static bool IsValid(string name)
	{
		if (name == string.Empty)
		{
			return false;
		}
		if (name.Length == 1 && name == ".")
		{
			return false;
		}
		string[] array = name.Split('.');
		for (int i = 0; i < array.Length; i++)
		{
			string text = array[i];
			if (i == 0 && text == "*")
			{
				continue;
			}
			string text2 = text;
			foreach (char value in text2)
			{
				int num = Convert.ToInt32(value);
				switch (num)
				{
				case 33:
				case 35:
				case 36:
				case 37:
				case 38:
				case 39:
				case 40:
				case 41:
				case 45:
					continue;
				}
				if ((num < 48 || num > 57) && (num < 64 || num > 90) && (num < 94 || num > 95) && (num < 97 || num > 123) && (num < 125 || num > 126))
				{
					return false;
				}
			}
		}
		return true;
	}

	internal static string UrlToSite(string url)
	{
		if (url == null)
		{
			return null;
		}
		Uri uri = new Uri(url);
		if (uri.Scheme == Uri.UriSchemeFile)
		{
			return null;
		}
		string host = uri.Host;
		return (!IsValid(host)) ? null : host;
	}
}

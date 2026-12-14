using System;
using System.Text.RegularExpressions;
using UnityEngine.Scripting;

namespace UnityEngineInternal;

internal static class WebRequestUtils
{
	private static Regex domainRegex = new Regex("^\\s*\\w+(?:\\.\\w+)+(\\/.*)?$");

	[RequiredByNativeCode]
	internal static string RedirectTo(string baseUri, string redirectUri)
	{
		Uri uri = ((redirectUri[0] != '/') ? new Uri(redirectUri, UriKind.RelativeOrAbsolute) : new Uri(redirectUri, UriKind.Relative));
		if (uri.IsAbsoluteUri)
		{
			return uri.AbsoluteUri;
		}
		Uri baseUri2 = new Uri(baseUri, UriKind.Absolute);
		Uri uri2 = new Uri(baseUri2, uri);
		return uri2.AbsoluteUri;
	}

	internal static string MakeInitialUrl(string targetUrl, string localUrl)
	{
		if (targetUrl.StartsWith("jar:file://"))
		{
			return targetUrl;
		}
		if (targetUrl.StartsWith("blob:http"))
		{
			return targetUrl;
		}
		Uri uri = new Uri(localUrl);
		Uri uri2 = null;
		if (targetUrl[0] == '/')
		{
			uri2 = new Uri(uri, targetUrl);
		}
		if (uri2 == null && domainRegex.IsMatch(targetUrl))
		{
			targetUrl = uri.Scheme + "://" + targetUrl;
		}
		FormatException ex = null;
		try
		{
			if (uri2 == null && targetUrl[0] != '.')
			{
				uri2 = new Uri(targetUrl);
			}
		}
		catch (FormatException ex2)
		{
			ex = ex2;
		}
		if (uri2 == null)
		{
			try
			{
				uri2 = new Uri(uri, targetUrl);
			}
			catch (FormatException)
			{
				throw ex;
			}
		}
		return (!targetUrl.Contains("%")) ? uri2.AbsoluteUri : uri2.OriginalString;
	}
}

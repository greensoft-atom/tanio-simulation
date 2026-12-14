using System;
using System.Collections;
using System.Collections.Generic;
using System.IO;
using System.Text;
using UnityEngine.Networking;

namespace UnityEngine;

public class WWW : CustomYieldInstruction, IDisposable
{
	private UnityWebRequest _uwr;

	private AssetBundle _assetBundle;

	private Dictionary<string, string> _responseHeaders;

	public AssetBundle assetBundle
	{
		get
		{
			if (_assetBundle == null)
			{
				if (!WaitUntilDoneIfPossible())
				{
					return null;
				}
				if (_uwr.isNetworkError)
				{
					return null;
				}
				if (_uwr.downloadHandler is DownloadHandlerAssetBundle downloadHandlerAssetBundle)
				{
					_assetBundle = downloadHandlerAssetBundle.assetBundle;
				}
				else
				{
					byte[] array = bytes;
					if (array == null)
					{
						return null;
					}
					_assetBundle = AssetBundle.LoadFromMemory(array);
				}
			}
			return _assetBundle;
		}
	}

	public byte[] bytes
	{
		get
		{
			if (!WaitUntilDoneIfPossible())
			{
				return new byte[0];
			}
			if (_uwr.isNetworkError)
			{
				return new byte[0];
			}
			DownloadHandler downloadHandler = _uwr.downloadHandler;
			if (downloadHandler == null)
			{
				return new byte[0];
			}
			return downloadHandler.data;
		}
	}

	[Obsolete("WWW.size is obsolete. Please use WWW.bytesDownloaded instead")]
	public int size => bytesDownloaded;

	public int bytesDownloaded => (int)_uwr.downloadedBytes;

	public string error
	{
		get
		{
			if (!_uwr.isDone)
			{
				return null;
			}
			if (_uwr.isNetworkError)
			{
				return _uwr.error;
			}
			if (_uwr.responseCode >= 400)
			{
				return $"{_uwr.responseCode} {GetStatusCodeName(_uwr.responseCode)}";
			}
			return null;
		}
	}

	public bool isDone => _uwr.isDone;

	public float progress
	{
		get
		{
			float num = _uwr.downloadProgress;
			if (num < 0f)
			{
				num = 0f;
			}
			return num;
		}
	}

	public Dictionary<string, string> responseHeaders
	{
		get
		{
			if (!isDone)
			{
				return new Dictionary<string, string>();
			}
			if (_responseHeaders == null)
			{
				_responseHeaders = _uwr.GetResponseHeaders();
				if (_responseHeaders != null)
				{
					_responseHeaders["STATUS"] = $"HTTP/1.1 {_uwr.responseCode} {GetStatusCodeName(_uwr.responseCode)}";
				}
				else
				{
					_responseHeaders = new Dictionary<string, string>();
				}
			}
			return _responseHeaders;
		}
	}

	[Obsolete("Please use WWW.text instead. (UnityUpgradable) -> text", true)]
	public string data => text;

	public string text
	{
		get
		{
			if (!WaitUntilDoneIfPossible())
			{
				return "";
			}
			if (_uwr.isNetworkError)
			{
				return "";
			}
			DownloadHandler downloadHandler = _uwr.downloadHandler;
			if (downloadHandler == null)
			{
				return "";
			}
			return downloadHandler.text;
		}
	}

	public Texture2D texture => CreateTextureFromDownloadedData(markNonReadable: false);

	public Texture2D textureNonReadable => CreateTextureFromDownloadedData(markNonReadable: true);

	public ThreadPriority threadPriority { get; set; }

	public float uploadProgress
	{
		get
		{
			float num = _uwr.uploadProgress;
			if (num < 0f)
			{
				num = 0f;
			}
			return num;
		}
	}

	public string url => _uwr.url;

	public override bool keepWaiting => !_uwr.isDone;

	[Obsolete("Obsolete msg (UnityUpgradable) -> * UnityEngine.WWWAudioExtensions.GetAudioClip(UnityEngine.WWW)", true)]
	public Object audioClip => null;

	public WWW(string url)
	{
		_uwr = UnityWebRequest.Get(url);
		_uwr.Send();
	}

	public WWW(string url, WWWForm form)
	{
		_uwr = UnityWebRequest.Post(url, form);
		_uwr.Send();
	}

	public WWW(string url, byte[] postData)
	{
		_uwr = new UnityWebRequest(url, "POST");
		UploadHandler uploadHandler = new UploadHandlerRaw(postData)
		{
			contentType = "application/x-www-form-urlencoded"
		};
		_uwr.uploadHandler = uploadHandler;
		_uwr.downloadHandler = new DownloadHandlerBuffer();
		_uwr.Send();
	}

	[Obsolete("This overload is deprecated. Use UnityEngine.WWW.WWW(string, byte[], System.Collections.Generic.Dictionary<string, string>) instead.")]
	public WWW(string url, byte[] postData, Hashtable headers)
	{
		_uwr = new UnityWebRequest(url, (postData != null) ? "POST" : "GET");
		UploadHandler uploadHandler = new UploadHandlerRaw(postData)
		{
			contentType = "application/x-www-form-urlencoded"
		};
		_uwr.uploadHandler = uploadHandler;
		_uwr.downloadHandler = new DownloadHandlerBuffer();
		foreach (object key in headers.Keys)
		{
			_uwr.SetRequestHeader((string)key, (string)headers[key]);
		}
		_uwr.Send();
	}

	public WWW(string url, byte[] postData, Dictionary<string, string> headers)
	{
		_uwr = new UnityWebRequest(url, (postData != null) ? "POST" : "GET");
		UploadHandler uploadHandler = new UploadHandlerRaw(postData)
		{
			contentType = "application/x-www-form-urlencoded"
		};
		_uwr.uploadHandler = uploadHandler;
		_uwr.downloadHandler = new DownloadHandlerBuffer();
		foreach (KeyValuePair<string, string> header in headers)
		{
			_uwr.SetRequestHeader(header.Key, header.Value);
		}
		_uwr.Send();
	}

	internal WWW(string url, string name, Hash128 hash, uint crc)
	{
		_uwr = UnityWebRequest.GetAssetBundle(url, new CachedAssetBundle(name, hash), crc);
		_uwr.Send();
	}

	private Texture2D CreateTextureFromDownloadedData(bool markNonReadable)
	{
		if (!WaitUntilDoneIfPossible())
		{
			return new Texture2D(2, 2);
		}
		if (_uwr.isNetworkError)
		{
			return null;
		}
		DownloadHandler downloadHandler = _uwr.downloadHandler;
		if (downloadHandler == null)
		{
			return null;
		}
		Texture2D texture2D = new Texture2D(2, 2);
		texture2D.LoadImage(downloadHandler.data, markNonReadable);
		return texture2D;
	}

	public void LoadImageIntoTexture(Texture2D texture)
	{
		if (!WaitUntilDoneIfPossible())
		{
			return;
		}
		if (_uwr.isNetworkError)
		{
			Debug.LogError("Cannot load image: download failed");
			return;
		}
		DownloadHandler downloadHandler = _uwr.downloadHandler;
		if (downloadHandler == null)
		{
			Debug.LogError("Cannot load image: internal error");
		}
		else
		{
			texture.LoadImage(downloadHandler.data, markNonReadable: false);
		}
	}

	public void Dispose()
	{
		_uwr.Dispose();
	}

	internal Object GetAudioClipInternal(bool threeD, bool stream, bool compressed, AudioType audioType)
	{
		return WebRequestWWW.InternalCreateAudioClipUsingDH(_uwr.downloadHandler, _uwr.url, stream, compressed, audioType);
	}

	private bool WaitUntilDoneIfPossible()
	{
		if (_uwr.isDone)
		{
			return true;
		}
		if (url.StartsWith("file://", StringComparison.OrdinalIgnoreCase))
		{
			while (!_uwr.isDone)
			{
			}
			return true;
		}
		Debug.LogError("You are trying to load data from a www stream which has not completed the download yet.\nYou need to yield the download or wait until isDone returns true.");
		return false;
	}

	private string GetStatusCodeName(long statusCode)
	{
		if (statusCode >= 400 && statusCode <= 416)
		{
			switch ((int)(statusCode - 400))
			{
			case 0:
				return "Bad Request";
			case 1:
				return "Unauthorized";
			case 2:
				return "Payment Required";
			case 3:
				return "Forbidden";
			case 4:
				return "Not Found";
			case 5:
				return "Method Not Allowed";
			case 6:
				return "Not Acceptable";
			case 7:
				return "Proxy Authentication Required";
			case 8:
				return "Request Timeout";
			case 9:
				return "Conflict";
			case 10:
				return "Gone";
			case 11:
				return "Length Required";
			case 12:
				return "Precondition Failed";
			case 13:
				return "Request Entity Too Large";
			case 14:
				return "Request-URI Too Long";
			case 15:
				return "Unsupported Media Type";
			case 16:
				return "Requested Range Not Satisfiable";
			}
		}
		if (statusCode >= 200 && statusCode <= 206)
		{
			switch ((int)(statusCode - 200))
			{
			case 0:
				return "OK";
			case 1:
				return "Created";
			case 2:
				return "Accepted";
			case 3:
				return "Non-Authoritative Information";
			case 4:
				return "No Content";
			case 5:
				return "Reset Content";
			case 6:
				return "Partial Content";
			}
		}
		if (statusCode >= 300 && statusCode <= 307)
		{
			switch ((int)(statusCode - 300))
			{
			case 0:
				return "Multiple Choices";
			case 1:
				return "Moved Permanently";
			case 2:
				return "Found";
			case 3:
				return "See Other";
			case 4:
				return "Not Modified";
			case 5:
				return "Use Proxy";
			case 7:
				return "Temporary Redirect";
			}
		}
		if (statusCode >= 500 && statusCode <= 505)
		{
			switch ((int)(statusCode - 500))
			{
			case 0:
				return "Internal Server Error";
			case 1:
				return "Not Implemented";
			case 2:
				return "Bad Gateway";
			case 3:
				return "Service Unavailable";
			case 4:
				return "Gateway Timeout";
			case 5:
				return "HTTP Version Not Supported";
			}
		}
		if (statusCode == 41)
		{
			return "Expectation Failed";
		}
		return "";
	}

	public static string EscapeURL(string s)
	{
		return EscapeURL(s, Encoding.UTF8);
	}

	public static string EscapeURL(string s, Encoding e)
	{
		if (s == null)
		{
			return null;
		}
		if (s == "")
		{
			return "";
		}
		if (e == null)
		{
			return null;
		}
		return WWWTranscoder.URLEncode(s, e);
	}

	public static string UnEscapeURL(string s)
	{
		return UnEscapeURL(s, Encoding.UTF8);
	}

	public static string UnEscapeURL(string s, Encoding e)
	{
		if (s == null)
		{
			return null;
		}
		if (s.IndexOf('%') == -1 && s.IndexOf('+') == -1)
		{
			return s;
		}
		return WWWTranscoder.URLDecode(s, e);
	}

	public static WWW LoadFromCacheOrDownload(string url, int version)
	{
		return LoadFromCacheOrDownload(url, version, 0u);
	}

	public static WWW LoadFromCacheOrDownload(string url, int version, uint crc)
	{
		Hash128 hash = new Hash128(0u, 0u, 0u, (uint)version);
		return LoadFromCacheOrDownload(url, hash, crc);
	}

	public static WWW LoadFromCacheOrDownload(string url, Hash128 hash)
	{
		return LoadFromCacheOrDownload(url, hash, 0u);
	}

	public static WWW LoadFromCacheOrDownload(string url, Hash128 hash, uint crc)
	{
		return new WWW(url, "", hash, crc);
	}

	public static WWW LoadFromCacheOrDownload(string url, CachedAssetBundle cachedBundle, uint crc = 0u)
	{
		return new WWW(url, cachedBundle.name, cachedBundle.hash, crc);
	}

	private static string[] FlattenedHeadersFrom(Dictionary<string, string> headers)
	{
		if (headers == null)
		{
			return null;
		}
		string[] array = new string[headers.Count * 2];
		int num = 0;
		foreach (KeyValuePair<string, string> header in headers)
		{
			array[num++] = header.Key.ToString();
			array[num++] = header.Value.ToString();
		}
		return array;
	}

	internal static Dictionary<string, string> ParseHTTPHeaderString(string input)
	{
		if (input == null)
		{
			throw new ArgumentException("input was null to ParseHTTPHeaderString");
		}
		Dictionary<string, string> dictionary = new Dictionary<string, string>(StringComparer.OrdinalIgnoreCase);
		StringReader stringReader = new StringReader(input);
		int num = 0;
		while (true)
		{
			string text = stringReader.ReadLine();
			if (text == null)
			{
				break;
			}
			if (num++ == 0 && text.StartsWith("HTTP"))
			{
				dictionary["STATUS"] = text;
				continue;
			}
			int num2 = text.IndexOf(": ");
			if (num2 != -1)
			{
				string key = text.Substring(0, num2).ToUpper();
				string text2 = text.Substring(num2 + 2);
				if (dictionary.TryGetValue(key, out var value))
				{
					text2 = value + "," + text2;
				}
				dictionary[key] = text2;
			}
		}
		return dictionary;
	}
}

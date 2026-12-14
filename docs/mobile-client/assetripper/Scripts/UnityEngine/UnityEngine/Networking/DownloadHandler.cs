using System;
using System.Runtime.CompilerServices;
using System.Runtime.InteropServices;
using System.Text;
using UnityEngine.Scripting;

namespace UnityEngine.Networking;

[StructLayout(LayoutKind.Sequential)]
public class DownloadHandler : IDisposable
{
	[NonSerialized]
	internal IntPtr m_Ptr;

	public extern bool isDone
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
	}

	public byte[] data => GetData();

	public string text => GetText();

	internal DownloadHandler()
	{
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	internal extern void InternalCreateBuffer();

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	internal extern void InternalCreateScript();

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	internal extern void InternalCreateAssetBundle(string url, uint crc);

	internal void InternalCreateAssetBundleCached(string url, string name, Hash128 hash, uint crc)
	{
		INTERNAL_CALL_InternalCreateAssetBundleCached(this, url, name, ref hash, crc);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void INTERNAL_CALL_InternalCreateAssetBundleCached(DownloadHandler self, string url, string name, ref Hash128 hash, uint crc);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[ThreadAndSerializationSafe]
	[GeneratedByOldBindingsGenerator]
	private extern void InternalDestroy();

	~DownloadHandler()
	{
		InternalDestroy();
	}

	public void Dispose()
	{
		InternalDestroy();
		GC.SuppressFinalize(this);
	}

	protected virtual byte[] GetData()
	{
		return null;
	}

	protected virtual string GetText()
	{
		byte[] array = GetData();
		if (array != null && array.Length > 0)
		{
			return GetTextEncoder().GetString(array, 0, array.Length);
		}
		return "";
	}

	private Encoding GetTextEncoder()
	{
		string contentType = GetContentType();
		if (!string.IsNullOrEmpty(contentType))
		{
			int num = contentType.IndexOf("charset", StringComparison.OrdinalIgnoreCase);
			if (num > -1)
			{
				int num2 = contentType.IndexOf('=', num);
				if (num2 > -1)
				{
					string text = contentType.Substring(num2 + 1).Trim().Trim('\'', '"')
						.Trim();
					int num3 = text.IndexOf(';');
					if (num3 > -1)
					{
						text = text.Substring(0, num3);
					}
					try
					{
						return Encoding.GetEncoding(text);
					}
					catch (ArgumentException ex)
					{
						Debug.LogWarning($"Unsupported encoding '{text}': {ex.Message}");
					}
				}
			}
		}
		return Encoding.UTF8;
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private extern string GetContentType();

	[UsedByNativeCode]
	protected virtual bool ReceiveData(byte[] data, int dataLength)
	{
		return true;
	}

	[UsedByNativeCode]
	protected virtual void ReceiveContentLength(int contentLength)
	{
	}

	[UsedByNativeCode]
	protected virtual void CompleteContent()
	{
	}

	[UsedByNativeCode]
	protected virtual float GetProgress()
	{
		return 0f;
	}

	protected static T GetCheckedDownloader<T>(UnityWebRequest www) where T : DownloadHandler
	{
		if (www == null)
		{
			throw new NullReferenceException("Cannot get content from a null UnityWebRequest object");
		}
		if (!www.isDone)
		{
			throw new InvalidOperationException("Cannot get content from an unfinished UnityWebRequest object");
		}
		if (www.isNetworkError)
		{
			throw new InvalidOperationException(www.error);
		}
		return (T)www.downloadHandler;
	}
}

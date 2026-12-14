using System.Runtime.CompilerServices;
using UnityEngine.Scripting;

namespace UnityEngine.Networking;

internal static class WebRequestWWW
{
	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	internal static extern AudioClip InternalCreateAudioClipUsingDH(DownloadHandler dh, string url, bool stream, bool compressed, AudioType audioType);
}

using System.Runtime.CompilerServices;
using UnityEngine.Scripting;

namespace UnityEngine.Playables;

public static class AudioPlayableGraphExtensions
{
	internal static bool InternalCreateAudioOutput(ref PlayableGraph graph, string name, out PlayableOutputHandle handle)
	{
		return INTERNAL_CALL_InternalCreateAudioOutput(ref graph, name, out handle);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern bool INTERNAL_CALL_InternalCreateAudioOutput(ref PlayableGraph graph, string name, out PlayableOutputHandle handle);
}

using System.Runtime.CompilerServices;
using UnityEngine.Playables;
using UnityEngine.Scripting;

namespace UnityEngine.Animations;

public static class AnimationPlayableGraphExtensions
{
	internal static bool InternalCreateAnimationOutput(ref PlayableGraph graph, string name, out PlayableOutputHandle handle)
	{
		return INTERNAL_CALL_InternalCreateAnimationOutput(ref graph, name, out handle);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern bool INTERNAL_CALL_InternalCreateAnimationOutput(ref PlayableGraph graph, string name, out PlayableOutputHandle handle);

	internal static void SyncUpdateAndTimeMode(this PlayableGraph graph, Animator animator)
	{
		InternalSyncUpdateAndTimeMode(ref graph, animator);
	}

	internal static void InternalSyncUpdateAndTimeMode(ref PlayableGraph graph, Animator animator)
	{
		INTERNAL_CALL_InternalSyncUpdateAndTimeMode(ref graph, animator);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void INTERNAL_CALL_InternalSyncUpdateAndTimeMode(ref PlayableGraph graph, Animator animator);

	internal static PlayableHandle CreateAnimationMotionXToDeltaPlayable(this PlayableGraph graph)
	{
		PlayableHandle handle = PlayableHandle.Null;
		if (!InternalCreateAnimationMotionXToDeltaPlayable(ref graph, ref handle))
		{
			return PlayableHandle.Null;
		}
		handle.SetInputCount(1);
		return handle;
	}

	private static bool InternalCreateAnimationMotionXToDeltaPlayable(ref PlayableGraph graph, ref PlayableHandle handle)
	{
		return INTERNAL_CALL_InternalCreateAnimationMotionXToDeltaPlayable(ref graph, ref handle);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern bool INTERNAL_CALL_InternalCreateAnimationMotionXToDeltaPlayable(ref PlayableGraph graph, ref PlayableHandle handle);

	private static void InternalDestroyOutput(ref PlayableGraph graph, ref PlayableOutputHandle handle)
	{
		INTERNAL_CALL_InternalDestroyOutput(ref graph, ref handle);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void INTERNAL_CALL_InternalDestroyOutput(ref PlayableGraph graph, ref PlayableOutputHandle handle);

	internal static void DestroyOutput(this PlayableGraph graph, PlayableOutputHandle handle)
	{
		InternalDestroyOutput(ref graph, ref handle);
	}

	private static int InternalAnimationOutputCount(ref PlayableGraph graph)
	{
		return INTERNAL_CALL_InternalAnimationOutputCount(ref graph);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern int INTERNAL_CALL_InternalAnimationOutputCount(ref PlayableGraph graph);

	private static bool InternalGetAnimationOutput(ref PlayableGraph graph, int index, out PlayableOutputHandle handle)
	{
		return INTERNAL_CALL_InternalGetAnimationOutput(ref graph, index, out handle);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern bool INTERNAL_CALL_InternalGetAnimationOutput(ref PlayableGraph graph, int index, out PlayableOutputHandle handle);
}

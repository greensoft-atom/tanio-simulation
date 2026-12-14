using System.Runtime.CompilerServices;
using UnityEngine.Scripting;

namespace UnityEngine;

public class RuntimeAnimatorController : Object
{
	public extern AnimationClip[] animationClips
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
	}
}

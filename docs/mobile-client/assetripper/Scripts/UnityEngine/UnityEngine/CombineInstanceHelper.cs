using System.Runtime.CompilerServices;
using UnityEngine.Scripting;

namespace UnityEngine;

internal struct CombineInstanceHelper
{
	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	internal static extern Mesh GetMesh(int instanceID);
}

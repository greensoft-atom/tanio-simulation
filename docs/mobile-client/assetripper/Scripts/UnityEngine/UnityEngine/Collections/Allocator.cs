using UnityEngine.Scripting;

namespace UnityEngine.Collections;

[UsedByNativeCode]
public enum Allocator
{
	Invalid = 0,
	None = 1,
	Temp = 2,
	TempJob = 3,
	Persistent = 4
}

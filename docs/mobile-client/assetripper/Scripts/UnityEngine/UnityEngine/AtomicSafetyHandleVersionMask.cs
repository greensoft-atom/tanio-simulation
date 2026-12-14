using System;

namespace UnityEngine;

[Flags]
internal enum AtomicSafetyHandleVersionMask
{
	Read = 1,
	Write = 2,
	ReadAndWrite = Read | Write,
	WriteInv = ~Write,
	ReadInv = ~Read,
	ReadAndWriteInv = ~ReadAndWrite
}

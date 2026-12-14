using System;
using System.Runtime.CompilerServices;
using UnityEngine.Scripting;

namespace UnityEngine;

[UsedByNativeCode]
internal struct AtomicSafetyHandle
{
	internal IntPtr versionNode;

	internal AtomicSafetyHandleVersionMask version;

	internal static AtomicSafetyHandle Create()
	{
		Create_Injected(out var ret);
		return ret;
	}

	internal static void Release(AtomicSafetyHandle handle)
	{
		Release_Injected(ref handle);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	internal static extern void PrepareUndisposable(ref AtomicSafetyHandle handle);

	[MethodImpl(MethodImplOptions.InternalCall)]
	internal static extern void UseSecondaryVersion(ref AtomicSafetyHandle handle);

	[MethodImpl(MethodImplOptions.InternalCall)]
	internal static extern void BumpSecondaryVersion(ref AtomicSafetyHandle handle);

	internal static void EnforceAllBufferJobsHaveCompletedAndRelease(AtomicSafetyHandle handle)
	{
		EnforceAllBufferJobsHaveCompletedAndRelease_Injected(ref handle);
	}

	internal static void CheckReadAndThrowNoEarlyOut(AtomicSafetyHandle handle)
	{
		CheckReadAndThrowNoEarlyOut_Injected(ref handle);
	}

	internal static void CheckWriteAndThrowNoEarlyOut(AtomicSafetyHandle handle)
	{
		CheckWriteAndThrowNoEarlyOut_Injected(ref handle);
	}

	internal static void CheckDeallocateAndThrow(AtomicSafetyHandle handle)
	{
		CheckDeallocateAndThrow_Injected(ref handle);
	}

	internal unsafe static void CheckReadAndThrow(AtomicSafetyHandle handle)
	{
		AtomicSafetyHandleVersionMask* ptr = (AtomicSafetyHandleVersionMask*)(void*)handle.versionNode;
		if ((handle.version & AtomicSafetyHandleVersionMask.Read) == 0 && handle.version != (*ptr & AtomicSafetyHandleVersionMask.ReadInv))
		{
			CheckReadAndThrowNoEarlyOut(handle);
		}
	}

	internal unsafe static void CheckWriteAndThrow(AtomicSafetyHandle handle)
	{
		AtomicSafetyHandleVersionMask* ptr = (AtomicSafetyHandleVersionMask*)(void*)handle.versionNode;
		if ((handle.version & AtomicSafetyHandleVersionMask.Write) == 0 && handle.version != (*ptr & AtomicSafetyHandleVersionMask.WriteInv))
		{
			CheckWriteAndThrowNoEarlyOut(handle);
		}
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	private static extern void Create_Injected(out AtomicSafetyHandle ret);

	[MethodImpl(MethodImplOptions.InternalCall)]
	private static extern void Release_Injected(ref AtomicSafetyHandle handle);

	[MethodImpl(MethodImplOptions.InternalCall)]
	private static extern void EnforceAllBufferJobsHaveCompletedAndRelease_Injected(ref AtomicSafetyHandle handle);

	[MethodImpl(MethodImplOptions.InternalCall)]
	private static extern void CheckReadAndThrowNoEarlyOut_Injected(ref AtomicSafetyHandle handle);

	[MethodImpl(MethodImplOptions.InternalCall)]
	private static extern void CheckWriteAndThrowNoEarlyOut_Injected(ref AtomicSafetyHandle handle);

	[MethodImpl(MethodImplOptions.InternalCall)]
	private static extern void CheckDeallocateAndThrow_Injected(ref AtomicSafetyHandle handle);
}

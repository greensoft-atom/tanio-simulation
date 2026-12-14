using System.Runtime.CompilerServices;
using UnityEngine.Scripting;

namespace UnityEngine;

public struct Cache
{
	private int m_Handle;

	internal int handle => m_Handle;

	public bool valid => IsValidInternal(m_Handle);

	public bool readOnly => IsReadonlyInternal(m_Handle);

	public string path => GetPathInternal(m_Handle);

	public int index => GetIndexInternal(m_Handle);

	public long spaceFree => GetSpaceFreeInternal(m_Handle);

	public long maximumAvailableStorageSpace
	{
		get
		{
			return GetMaximumDiskSpaceAvailableInternal(m_Handle);
		}
		set
		{
			SetMaximumDiskSpaceAvailableInternal(m_Handle, value);
		}
	}

	public long spaceOccupied => GetCachingDiskSpaceUsedInternal(m_Handle);

	public int expirationDelay
	{
		get
		{
			return GetExpirationDelay(m_Handle);
		}
		set
		{
			SetExpirationDelay(m_Handle, value);
		}
	}

	public bool ready => IsReadyInternal(m_Handle);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern bool IsValidInternal(int handle);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern bool IsReadonlyInternal(int handle);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern string GetPathInternal(int handle);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern int GetIndexInternal(int handle);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern long GetSpaceFreeInternal(int handle);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern long GetMaximumDiskSpaceAvailableInternal(int handle);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void SetMaximumDiskSpaceAvailableInternal(int handle, long value);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern long GetCachingDiskSpaceUsedInternal(int handle);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern int GetExpirationDelay(int handle);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void SetExpirationDelay(int handle, int expiration);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern bool IsReadyInternal(int handle);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern bool ClearCacheInternal(int handle);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern bool ClearCacheExpirationInternal(int handle, int expiration);

	public bool ClearCache()
	{
		return ClearCacheInternal(m_Handle);
	}

	public bool ClearCache(int expiration)
	{
		return ClearCacheExpirationInternal(m_Handle, expiration);
	}

	public static bool operator ==(Cache lhs, Cache rhs)
	{
		return lhs.handle == rhs.handle;
	}

	public static bool operator !=(Cache lhs, Cache rhs)
	{
		return lhs.handle != rhs.handle;
	}

	public override int GetHashCode()
	{
		return m_Handle;
	}

	public override bool Equals(object other)
	{
		if (!(other is Cache cache))
		{
			return false;
		}
		return handle == cache.handle;
	}
}

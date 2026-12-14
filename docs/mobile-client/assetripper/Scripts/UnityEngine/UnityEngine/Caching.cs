using System;
using System.Collections.Generic;
using System.IO;
using System.Runtime.CompilerServices;
using UnityEngine.Scripting;

namespace UnityEngine;

public sealed class Caching
{
	[Obsolete("this API is not for public use.")]
	public static extern CacheIndex[] index
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
	}

	[Obsolete("This property is only used for the current cache, use GetSpaceFree() with cache index to get unused bytes per cache.")]
	public static extern long spaceFree
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
	}

	[Obsolete("This property is only used for the current cache, use Cache.maximumAvailableStorageSpace to get/set the maximum available storage space per cache.")]
	public static extern long maximumAvailableDiskSpace
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		set;
	}

	[Obsolete("This property is only used for the current cache, use Cache.spaceOccupied to get used bytes per cache.")]
	public static extern long spaceOccupied
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
	}

	[Obsolete("Please use Cache.spaceAvailable to get unused bytes per cache.")]
	public static extern int spaceAvailable
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
	}

	[Obsolete("Please use use Cache.spaceOccupied to get used bytes per cache")]
	public static extern int spaceUsed
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
	}

	[Obsolete("This property is only used for the current cache, use Cache.expirationDelay to get/set the expiration delay per cache.")]
	public static extern int expirationDelay
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		set;
	}

	public static extern bool compressionEnabled
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		set;
	}

	public static extern bool ready
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
	}

	public static extern int cacheCount
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
	}

	public static Cache defaultCache
	{
		get
		{
			INTERNAL_get_defaultCache(out var value);
			return value;
		}
	}

	public static Cache currentCacheForWriting
	{
		get
		{
			INTERNAL_get_currentCacheForWriting(out var value);
			return value;
		}
		set
		{
			INTERNAL_set_currentCacheForWriting(ref value);
		}
	}

	[Obsolete("This property is only used by web player which is not used any more.", true)]
	public static bool enabled => true;

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	public static extern bool ClearCache();

	public static bool ClearCache(int expiration)
	{
		return ClearCacheExpiration(expiration);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern bool ClearCacheExpiration(int expiration);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[Obsolete("This function is obsolete and will always return -1. Use IsVersionCached instead.")]
	[GeneratedByOldBindingsGenerator]
	public static extern int GetVersionFromCache(string url);

	public static bool ClearCachedVersion(string assetBundleName, Hash128 hash)
	{
		return INTERNAL_CALL_ClearCachedVersion(assetBundleName, ref hash);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern bool INTERNAL_CALL_ClearCachedVersion(string assetBundleName, ref Hash128 hash);

	public static bool ClearOtherCachedVersions(string assetBundleName, Hash128 hash)
	{
		return INTERNAL_CALL_ClearOtherCachedVersions(assetBundleName, ref hash);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern bool INTERNAL_CALL_ClearOtherCachedVersions(string assetBundleName, ref Hash128 hash);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	public static extern bool ClearAllCachedVersions(string assetBundleName);

	public static void GetCachedVersions(string assetBundleName, List<Hash128> outCachedVersions)
	{
		if (string.IsNullOrEmpty(assetBundleName))
		{
			throw new ArgumentException("Input AssetBundle name cannot be null or empty.");
		}
		if (outCachedVersions == null)
		{
			throw new ArgumentNullException("Input outCachedVersions cannot be null.");
		}
		GetCachedVersionsInternal(assetBundleName, outCachedVersions);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	internal static extern Hash128[] GetCachedVersions(string assetBundleName);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	internal static extern void GetCachedVersionsInternal(string assetBundleName, object cachedVersions);

	[Obsolete("This function is obsolete. Please use IsVersionCached with Hash128 instead.")]
	public static bool IsVersionCached(string url, int version)
	{
		Hash128 hash = new Hash128(0u, 0u, 0u, (uint)version);
		return IsVersionCached(url, "", hash);
	}

	public static bool IsVersionCached(string url, Hash128 hash)
	{
		if (string.IsNullOrEmpty(url))
		{
			throw new ArgumentException("Input AssetBundle url cannot be null or empty.");
		}
		return IsVersionCached(url, "", hash);
	}

	public static bool IsVersionCached(CachedAssetBundle cachedBundle)
	{
		if (string.IsNullOrEmpty(cachedBundle.name))
		{
			throw new ArgumentException("Input AssetBundle name cannot be null or empty.");
		}
		return IsVersionCached("", cachedBundle.name, cachedBundle.hash);
	}

	internal static bool IsVersionCached(string url, string name, Hash128 hash)
	{
		return INTERNAL_CALL_IsVersionCached(url, name, ref hash);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern bool INTERNAL_CALL_IsVersionCached(string url, string name, ref Hash128 hash);

	[Obsolete("This function is obsolete. Please use MarkAsUsed with Hash128 instead.")]
	public static bool MarkAsUsed(string url, int version)
	{
		Hash128 hash = new Hash128(0u, 0u, 0u, (uint)version);
		return MarkAsUsed(url, "", hash);
	}

	public static bool MarkAsUsed(string url, Hash128 hash)
	{
		if (string.IsNullOrEmpty(url))
		{
			throw new ArgumentException("Input AssetBundle url cannot be null or empty.");
		}
		return MarkAsUsed(url, "", hash);
	}

	public static bool MarkAsUsed(CachedAssetBundle cachedBundle)
	{
		if (string.IsNullOrEmpty(cachedBundle.name))
		{
			throw new ArgumentException("Input AssetBundle name cannot be null or empty.");
		}
		return MarkAsUsed("", cachedBundle.name, cachedBundle.hash);
	}

	internal static bool MarkAsUsed(string url, string name, Hash128 hash)
	{
		return INTERNAL_CALL_MarkAsUsed(url, name, ref hash);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern bool INTERNAL_CALL_MarkAsUsed(string url, string name, ref Hash128 hash);

	public static Cache AddCache(string cachePath)
	{
		if (string.IsNullOrEmpty(cachePath))
		{
			throw new ArgumentNullException("Cache path cannot be null or empty.");
		}
		bool isReadonly = false;
		if (cachePath.Replace('\\', '/').StartsWith(Application.streamingAssetsPath))
		{
			isReadonly = true;
		}
		else
		{
			if (!Directory.Exists(cachePath))
			{
				throw new ArgumentException("Cache path '" + cachePath + "' doesn't exist.");
			}
			if ((File.GetAttributes(cachePath) & FileAttributes.ReadOnly) == FileAttributes.ReadOnly)
			{
				isReadonly = true;
			}
		}
		if (GetCacheByPath(cachePath).valid)
		{
			throw new InvalidOperationException("Cache with path '" + cachePath + "' has already been added.");
		}
		return AddCache_Internal(cachePath, isReadonly);
	}

	private static Cache AddCache_Internal(string cachePath, bool isReadonly)
	{
		INTERNAL_CALL_AddCache_Internal(cachePath, isReadonly, out var value);
		return value;
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void INTERNAL_CALL_AddCache_Internal(string cachePath, bool isReadonly, out Cache value);

	public static Cache GetCacheAt(int cacheIndex)
	{
		INTERNAL_CALL_GetCacheAt(cacheIndex, out var value);
		return value;
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void INTERNAL_CALL_GetCacheAt(int cacheIndex, out Cache value);

	public static Cache GetCacheByPath(string cachePath)
	{
		INTERNAL_CALL_GetCacheByPath(cachePath, out var value);
		return value;
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void INTERNAL_CALL_GetCacheByPath(string cachePath, out Cache value);

	public static void GetAllCachePaths(List<string> cachePaths)
	{
		cachePaths.Clear();
		for (int i = 0; i < cacheCount; i++)
		{
			cachePaths.Add(GetCacheAt(i).path);
		}
	}

	public static bool RemoveCache(Cache cache)
	{
		return INTERNAL_CALL_RemoveCache(ref cache);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern bool INTERNAL_CALL_RemoveCache(ref Cache cache);

	public static void MoveCacheBefore(Cache src, Cache dst)
	{
		INTERNAL_CALL_MoveCacheBefore(ref src, ref dst);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void INTERNAL_CALL_MoveCacheBefore(ref Cache src, ref Cache dst);

	public static void MoveCacheAfter(Cache src, Cache dst)
	{
		INTERNAL_CALL_MoveCacheAfter(ref src, ref dst);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void INTERNAL_CALL_MoveCacheAfter(ref Cache src, ref Cache dst);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void INTERNAL_get_defaultCache(out Cache value);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void INTERNAL_get_currentCacheForWriting(out Cache value);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void INTERNAL_set_currentCacheForWriting(ref Cache value);

	[Obsolete("This WebPlayer function is not used any more.", true)]
	public static bool Authorize(string name, string domain, long size, string signature)
	{
		return true;
	}

	[Obsolete("This WebPlayer function is not used any more.", true)]
	public static bool Authorize(string name, string domain, long size, int expiration, string signature)
	{
		return true;
	}

	[Obsolete("This WebPlayer function is not used any more.", true)]
	public static bool Authorize(string name, string domain, int size, int expiration, string signature)
	{
		return true;
	}

	[Obsolete("This WebPlayer function is not used any more.", true)]
	public static bool Authorize(string name, string domain, int size, string signature)
	{
		return true;
	}

	[Obsolete("This function is obsolete. Please use ClearCache.  (UnityUpgradable) -> ClearCache()")]
	public static bool CleanCache()
	{
		return ClearCache();
	}

	[Obsolete("This API is not for public use.")]
	public static bool CleanNamedCache(string name)
	{
		return false;
	}

	[Obsolete("This function is obsolete and has no effect.")]
	public static bool DeleteFromCache(string url)
	{
		return false;
	}
}

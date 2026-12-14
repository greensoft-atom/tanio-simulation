using System;
using System.Diagnostics;
using System.Runtime.CompilerServices;
using System.Threading;
using UnityEngine.Scripting;

namespace UnityEngine;

[UsedByNativeCode]
public sealed class Display
{
	public delegate void DisplaysUpdatedDelegate();

	internal IntPtr nativeDisplay;

	public static Display[] displays = new Display[1]
	{
		new Display()
	};

	private static Display _mainDisplay = displays[0];

	[DebuggerBrowsable(DebuggerBrowsableState.Never)]
	private static DisplaysUpdatedDelegate onDisplaysUpdated__BackingField = null;

	public int renderingWidth
	{
		get
		{
			int w = 0;
			int h = 0;
			GetRenderingExtImpl(nativeDisplay, out w, out h);
			return w;
		}
	}

	public int renderingHeight
	{
		get
		{
			int w = 0;
			int h = 0;
			GetRenderingExtImpl(nativeDisplay, out w, out h);
			return h;
		}
	}

	public int systemWidth
	{
		get
		{
			int w = 0;
			int h = 0;
			GetSystemExtImpl(nativeDisplay, out w, out h);
			return w;
		}
	}

	public int systemHeight
	{
		get
		{
			int w = 0;
			int h = 0;
			GetSystemExtImpl(nativeDisplay, out w, out h);
			return h;
		}
	}

	public RenderBuffer colorBuffer
	{
		get
		{
			GetRenderingBuffersImpl(nativeDisplay, out var color, out var _);
			return color;
		}
	}

	public RenderBuffer depthBuffer
	{
		get
		{
			GetRenderingBuffersImpl(nativeDisplay, out var _, out var depth);
			return depth;
		}
	}

	public bool active => GetActiveImp(nativeDisplay);

	public static Display main => _mainDisplay;

	public static event DisplaysUpdatedDelegate onDisplaysUpdated
	{
		add
		{
			DisplaysUpdatedDelegate displaysUpdatedDelegate = onDisplaysUpdated__BackingField;
			DisplaysUpdatedDelegate displaysUpdatedDelegate2;
			do
			{
				displaysUpdatedDelegate2 = displaysUpdatedDelegate;
				displaysUpdatedDelegate = Interlocked.CompareExchange(ref onDisplaysUpdated__BackingField, (DisplaysUpdatedDelegate)Delegate.Combine(displaysUpdatedDelegate2, value), displaysUpdatedDelegate);
			}
			while ((object)displaysUpdatedDelegate != displaysUpdatedDelegate2);
		}
		remove
		{
			DisplaysUpdatedDelegate displaysUpdatedDelegate = onDisplaysUpdated__BackingField;
			DisplaysUpdatedDelegate displaysUpdatedDelegate2;
			do
			{
				displaysUpdatedDelegate2 = displaysUpdatedDelegate;
				displaysUpdatedDelegate = Interlocked.CompareExchange(ref onDisplaysUpdated__BackingField, (DisplaysUpdatedDelegate)Delegate.Remove(displaysUpdatedDelegate2, value), displaysUpdatedDelegate);
			}
			while ((object)displaysUpdatedDelegate != displaysUpdatedDelegate2);
		}
	}

	internal Display()
	{
		nativeDisplay = new IntPtr(0);
	}

	internal Display(IntPtr nativeDisplay)
	{
		this.nativeDisplay = nativeDisplay;
	}

	public void Activate()
	{
		ActivateDisplayImpl(nativeDisplay, 0, 0, 60);
	}

	public void Activate(int width, int height, int refreshRate)
	{
		ActivateDisplayImpl(nativeDisplay, width, height, refreshRate);
	}

	public void SetParams(int width, int height, int x, int y)
	{
		SetParamsImpl(nativeDisplay, width, height, x, y);
	}

	public void SetRenderingResolution(int w, int h)
	{
		SetRenderingResolutionImpl(nativeDisplay, w, h);
	}

	[Obsolete("MultiDisplayLicense has been deprecated.", false)]
	public static bool MultiDisplayLicense()
	{
		return true;
	}

	public static Vector3 RelativeMouseAt(Vector3 inputMouseCoordinates)
	{
		int rx = 0;
		int ry = 0;
		int x = (int)inputMouseCoordinates.x;
		int y = (int)inputMouseCoordinates.y;
		Vector3 result = default;
		result.z = RelativeMouseAtImpl(x, y, out rx, out ry);
		result.x = rx;
		result.y = ry;
		return result;
	}

	[RequiredByNativeCode]
	private static void RecreateDisplayList(IntPtr[] nativeDisplay)
	{
		displays = new Display[nativeDisplay.Length];
		for (int i = 0; i < nativeDisplay.Length; i++)
		{
			displays[i] = new Display(nativeDisplay[i]);
		}
		_mainDisplay = displays[0];
	}

	[RequiredByNativeCode]
	private static void FireDisplaysUpdated()
	{
		if (onDisplaysUpdated__BackingField != null)
		{
			onDisplaysUpdated__BackingField();
		}
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void GetSystemExtImpl(IntPtr nativeDisplay, out int w, out int h);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void GetRenderingExtImpl(IntPtr nativeDisplay, out int w, out int h);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void GetRenderingBuffersImpl(IntPtr nativeDisplay, out RenderBuffer color, out RenderBuffer depth);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void SetRenderingResolutionImpl(IntPtr nativeDisplay, int w, int h);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void ActivateDisplayImpl(IntPtr nativeDisplay, int width, int height, int refreshRate);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void SetParamsImpl(IntPtr nativeDisplay, int width, int height, int x, int y);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern int RelativeMouseAtImpl(int x, int y, out int rx, out int ry);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern bool GetActiveImp(IntPtr nativeDisplay);
}

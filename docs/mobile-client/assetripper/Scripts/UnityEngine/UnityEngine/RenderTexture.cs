using System;
using System.Runtime.CompilerServices;
using UnityEngine.Internal;
using UnityEngine.Rendering;
using UnityEngine.Scripting;

namespace UnityEngine;

[UsedByNativeCode]
public class RenderTexture : Texture
{
	public override int width
	{
		get
		{
			return Internal_GetWidth(this);
		}
		set
		{
			Internal_SetWidth(this, value);
		}
	}

	public override int height
	{
		get
		{
			return Internal_GetHeight(this);
		}
		set
		{
			Internal_SetHeight(this, value);
		}
	}

	public VRTextureUsage vrUsage
	{
		get
		{
			return Internal_GetVRUsage(this);
		}
		set
		{
			Internal_SetVRUsage(this, value);
		}
	}

	public extern int depth
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		set;
	}

	public extern bool isPowerOfTwo
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		set;
	}

	public extern bool sRGB
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
	}

	public extern RenderTextureFormat format
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		set;
	}

	public extern bool useMipMap
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		set;
	}

	public extern bool autoGenerateMips
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		set;
	}

	public override TextureDimension dimension
	{
		get
		{
			return Internal_GetDimension(this);
		}
		set
		{
			Internal_SetDimension(this, value);
		}
	}

	[Obsolete("Use RenderTexture.dimension instead.")]
	public extern bool isCubemap
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		set;
	}

	[Obsolete("Use RenderTexture.dimension instead.")]
	public extern bool isVolume
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		set;
	}

	public extern int volumeDepth
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		set;
	}

	public extern RenderTextureMemoryless memorylessMode
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		set;
	}

	public extern int antiAliasing
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		set;
	}

	public extern bool enableRandomWrite
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		set;
	}

	public RenderBuffer colorBuffer
	{
		get
		{
			GetColorBuffer(out var res);
			return res;
		}
	}

	public RenderBuffer depthBuffer
	{
		get
		{
			GetDepthBuffer(out var res);
			return res;
		}
	}

	public static extern RenderTexture active
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		set;
	}

	[Obsolete("RenderTexture.enabled is always now, no need to use it")]
	public static extern bool enabled
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		set;
	}

	public RenderTextureDescriptor descriptor
	{
		get
		{
			return GetDescriptor();
		}
		set
		{
			ValidateRenderTextureDesc(value);
			SetRenderTextureDescriptor(value);
		}
	}

	public RenderTexture(int width, int height, int depth, RenderTextureFormat format, RenderTextureReadWrite readWrite)
	{
		Internal_CreateRenderTexture(this);
		this.width = width;
		this.height = height;
		this.depth = depth;
		this.format = format;
		bool flag = readWrite == RenderTextureReadWrite.sRGB;
		if (readWrite == RenderTextureReadWrite.Default)
		{
			flag = QualitySettings.activeColorSpace == ColorSpace.Linear;
		}
		Internal_SetSRGBReadWrite(this, flag);
	}

	public RenderTexture(int width, int height, int depth, RenderTextureFormat format)
	{
		Internal_CreateRenderTexture(this);
		this.width = width;
		this.height = height;
		this.depth = depth;
		this.format = format;
		Internal_SetSRGBReadWrite(this, QualitySettings.activeColorSpace == ColorSpace.Linear);
	}

	public RenderTexture(int width, int height, int depth)
	{
		Internal_CreateRenderTexture(this);
		this.width = width;
		this.height = height;
		this.depth = depth;
		format = RenderTextureFormat.Default;
		Internal_SetSRGBReadWrite(this, QualitySettings.activeColorSpace == ColorSpace.Linear);
	}

	protected internal RenderTexture()
	{
	}

	public RenderTexture(RenderTextureDescriptor desc)
	{
		ValidateRenderTextureDesc(desc);
		Internal_CreateRenderTexture(this);
		SetRenderTextureDescriptor(desc);
	}

	public RenderTexture(RenderTexture textureToCopy)
	{
		if (textureToCopy == null)
		{
			throw new ArgumentNullException("textureToCopy");
		}
		ValidateRenderTextureDesc(textureToCopy.descriptor);
		Internal_CreateRenderTexture(this);
		SetRenderTextureDescriptor(textureToCopy.descriptor);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void Internal_CreateRenderTexture([Writable] RenderTexture rt);

	private void SetRenderTextureDescriptor(RenderTextureDescriptor desc)
	{
		INTERNAL_CALL_SetRenderTextureDescriptor(this, ref desc);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void INTERNAL_CALL_SetRenderTextureDescriptor(RenderTexture self, ref RenderTextureDescriptor desc);

	private RenderTextureDescriptor GetDescriptor()
	{
		INTERNAL_CALL_GetDescriptor(this, out var value);
		return value;
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void INTERNAL_CALL_GetDescriptor(RenderTexture self, out RenderTextureDescriptor value);

	[ExcludeFromDocs]
	public static RenderTexture GetTemporary(int width, int height, int depthBuffer, RenderTextureFormat format, RenderTextureReadWrite readWrite, int antiAliasing, RenderTextureMemoryless memorylessMode)
	{
		VRTextureUsage vRTextureUsage = VRTextureUsage.None;
		return GetTemporary(width, height, depthBuffer, format, readWrite, antiAliasing, memorylessMode, vRTextureUsage);
	}

	[ExcludeFromDocs]
	public static RenderTexture GetTemporary(int width, int height, int depthBuffer, RenderTextureFormat format, RenderTextureReadWrite readWrite, int antiAliasing)
	{
		VRTextureUsage vRTextureUsage = VRTextureUsage.None;
		RenderTextureMemoryless renderTextureMemoryless = RenderTextureMemoryless.None;
		return GetTemporary(width, height, depthBuffer, format, readWrite, antiAliasing, renderTextureMemoryless, vRTextureUsage);
	}

	[ExcludeFromDocs]
	public static RenderTexture GetTemporary(int width, int height, int depthBuffer, RenderTextureFormat format, RenderTextureReadWrite readWrite)
	{
		VRTextureUsage vRTextureUsage = VRTextureUsage.None;
		RenderTextureMemoryless renderTextureMemoryless = RenderTextureMemoryless.None;
		int num = 1;
		return GetTemporary(width, height, depthBuffer, format, readWrite, num, renderTextureMemoryless, vRTextureUsage);
	}

	[ExcludeFromDocs]
	public static RenderTexture GetTemporary(int width, int height, int depthBuffer, RenderTextureFormat format)
	{
		VRTextureUsage vRTextureUsage = VRTextureUsage.None;
		RenderTextureMemoryless renderTextureMemoryless = RenderTextureMemoryless.None;
		int num = 1;
		RenderTextureReadWrite readWrite = RenderTextureReadWrite.Default;
		return GetTemporary(width, height, depthBuffer, format, readWrite, num, renderTextureMemoryless, vRTextureUsage);
	}

	[ExcludeFromDocs]
	public static RenderTexture GetTemporary(int width, int height, int depthBuffer)
	{
		VRTextureUsage vRTextureUsage = VRTextureUsage.None;
		RenderTextureMemoryless renderTextureMemoryless = RenderTextureMemoryless.None;
		int num = 1;
		RenderTextureReadWrite readWrite = RenderTextureReadWrite.Default;
		RenderTextureFormat renderTextureFormat = RenderTextureFormat.Default;
		return GetTemporary(width, height, depthBuffer, renderTextureFormat, readWrite, num, renderTextureMemoryless, vRTextureUsage);
	}

	[ExcludeFromDocs]
	public static RenderTexture GetTemporary(int width, int height)
	{
		VRTextureUsage vRTextureUsage = VRTextureUsage.None;
		RenderTextureMemoryless renderTextureMemoryless = RenderTextureMemoryless.None;
		int num = 1;
		RenderTextureReadWrite readWrite = RenderTextureReadWrite.Default;
		RenderTextureFormat renderTextureFormat = RenderTextureFormat.Default;
		int num2 = 0;
		return GetTemporary(width, height, num2, renderTextureFormat, readWrite, num, renderTextureMemoryless, vRTextureUsage);
	}

	public static RenderTexture GetTemporary(int width, int height, [DefaultValue("0")] int depthBuffer, [DefaultValue("RenderTextureFormat.Default")] RenderTextureFormat format, [DefaultValue("RenderTextureReadWrite.Default")] RenderTextureReadWrite readWrite, [DefaultValue("1")] int antiAliasing, [DefaultValue("RenderTextureMemoryless.None")] RenderTextureMemoryless memorylessMode, [DefaultValue("VRTextureUsage.None")] VRTextureUsage vrUsage)
	{
		RenderTextureDescriptor desc = new RenderTextureDescriptor(width, height);
		desc.depthBufferBits = depthBuffer;
		desc.vrUsage = vrUsage;
		desc.colorFormat = format;
		desc.sRGB = readWrite != RenderTextureReadWrite.Linear;
		desc.msaaSamples = antiAliasing;
		desc.memoryless = memorylessMode;
		return GetTemporary(desc);
	}

	private static RenderTexture GetTemporary_Internal(RenderTextureDescriptor desc)
	{
		return INTERNAL_CALL_GetTemporary_Internal(ref desc);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern RenderTexture INTERNAL_CALL_GetTemporary_Internal(ref RenderTextureDescriptor desc);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	public static extern void ReleaseTemporary(RenderTexture temp);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern int Internal_GetWidth(RenderTexture mono);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void Internal_SetWidth(RenderTexture mono, int width);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern int Internal_GetHeight(RenderTexture mono);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void Internal_SetHeight(RenderTexture mono, int width);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern VRTextureUsage Internal_GetVRUsage(RenderTexture mono);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void Internal_SetVRUsage(RenderTexture mono, VRTextureUsage vrUsage);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void Internal_SetSRGBReadWrite(RenderTexture mono, bool sRGB);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern TextureDimension Internal_GetDimension(RenderTexture rt);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void Internal_SetDimension(RenderTexture rt, TextureDimension dim);

	public bool Create()
	{
		return INTERNAL_CALL_Create(this);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern bool INTERNAL_CALL_Create(RenderTexture self);

	public void Release()
	{
		INTERNAL_CALL_Release(this);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void INTERNAL_CALL_Release(RenderTexture self);

	public bool IsCreated()
	{
		return INTERNAL_CALL_IsCreated(this);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern bool INTERNAL_CALL_IsCreated(RenderTexture self);

	public void DiscardContents()
	{
		INTERNAL_CALL_DiscardContents(this);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void INTERNAL_CALL_DiscardContents(RenderTexture self);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	public extern void DiscardContents(bool discardColor, bool discardDepth);

	public void MarkRestoreExpected()
	{
		INTERNAL_CALL_MarkRestoreExpected(this);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void INTERNAL_CALL_MarkRestoreExpected(RenderTexture self);

	public void GenerateMips()
	{
		INTERNAL_CALL_GenerateMips(this);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void INTERNAL_CALL_GenerateMips(RenderTexture self);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private extern void GetColorBuffer(out RenderBuffer res);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private extern void GetDepthBuffer(out RenderBuffer res);

	public IntPtr GetNativeDepthBufferPtr()
	{
		INTERNAL_CALL_GetNativeDepthBufferPtr(this, out var value);
		return value;
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void INTERNAL_CALL_GetNativeDepthBufferPtr(RenderTexture self, out IntPtr value);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	public extern void SetGlobalShaderProperty(string propertyName);

	[Obsolete("GetTexelOffset always returns zero now, no point in using it.")]
	public Vector2 GetTexelOffset()
	{
		return Vector2.zero;
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	public static extern bool SupportsStencil(RenderTexture rt);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern VRTextureUsage GetActiveVRUsage();

	[Obsolete("SetBorderColor is no longer supported.", true)]
	public void SetBorderColor(Color color)
	{
	}

	public static RenderTexture GetTemporary(RenderTextureDescriptor desc)
	{
		ValidateRenderTextureDesc(desc);
		desc.createdFromScript = true;
		return GetTemporary_Internal(desc);
	}

	private static void ValidateRenderTextureDesc(RenderTextureDescriptor desc)
	{
		if (desc.width <= 0)
		{
			throw new ArgumentException("RenderTextureDesc width must be greater than zero.", "desc.width");
		}
		if (desc.height <= 0)
		{
			throw new ArgumentException("RenderTextureDesc height must be greater than zero.", "desc.height");
		}
		if (desc.volumeDepth <= 0)
		{
			throw new ArgumentException("RenderTextureDesc volumeDepth must be greater than zero.", "desc.volumeDepth");
		}
		if (desc.msaaSamples != 1 && desc.msaaSamples != 2 && desc.msaaSamples != 4 && desc.msaaSamples != 8)
		{
			throw new ArgumentException("RenderTextureDesc msaaSamples must be 1, 2, 4, or 8.", "desc.msaaSamples");
		}
		if (desc.depthBufferBits != 0 && desc.depthBufferBits != 16 && desc.depthBufferBits != 24)
		{
			throw new ArgumentException("RenderTextureDesc depthBufferBits must be 0, 16, or 24.", "desc.depthBufferBits");
		}
	}
}

using System;
using System.Runtime.CompilerServices;
using UnityEngine.Rendering;
using UnityEngine.Scripting;

namespace UnityEngine.Experimental.Rendering;

public struct ScriptableRenderContext
{
	private IntPtr m_Ptr;

	internal ScriptableRenderContext(IntPtr ptr)
	{
		m_Ptr = ptr;
	}

	public void Submit()
	{
		CheckValid();
		Submit_Internal();
	}

	public void DrawRenderers(ref DrawRendererSettings settings)
	{
		CheckValid();
		DrawRenderers_Internal(ref settings);
	}

	public void DrawShadows(ref DrawShadowsSettings settings)
	{
		CheckValid();
		DrawShadows_Internal(ref settings);
	}

	public void ExecuteCommandBuffer(CommandBuffer commandBuffer)
	{
		CheckValid();
		ExecuteCommandBuffer_Internal(commandBuffer);
	}

	public void SetupCameraProperties(Camera camera)
	{
		CheckValid();
		SetupCameraProperties_Internal(camera);
	}

	public void DrawSkybox(Camera camera)
	{
		CheckValid();
		DrawSkybox_Internal(camera);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private extern void Submit_Internal();

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private extern void DrawRenderers_Internal(ref DrawRendererSettings settings);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private extern void DrawShadows_Internal(ref DrawShadowsSettings settings);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private extern void ExecuteCommandBuffer_Internal(CommandBuffer commandBuffer);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private extern void SetupCameraProperties_Internal(Camera camera);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private extern void DrawSkybox_Internal(Camera camera);

	internal void CheckValid()
	{
		if (m_Ptr.ToInt64() == 0)
		{
			throw new ArgumentException("Invalid ScriptableRenderContext.  This can be caused by allocating a context in user code.");
		}
	}
}

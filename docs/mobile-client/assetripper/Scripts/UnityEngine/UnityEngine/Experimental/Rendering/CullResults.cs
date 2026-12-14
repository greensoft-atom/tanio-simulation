using System;
using System.Runtime.CompilerServices;
using UnityEngine.Scripting;

namespace UnityEngine.Experimental.Rendering;

[UsedByNativeCode]
public struct CullResults
{
	public VisibleLight[] visibleLights;

	public VisibleLight[] visibleOffscreenVertexLights;

	public VisibleReflectionProbe[] visibleReflectionProbes;

	internal IntPtr cullResults;

	public unsafe static bool GetCullingParameters(Camera camera, out CullingParameters cullingParameters)
	{
		return GetCullingParameters_Internal(camera, out cullingParameters, sizeof(CullingParameters));
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern bool GetCullingParameters_Internal(Camera camera, out CullingParameters cullingParameters, int managedCullingParametersSize);

	internal static void Internal_Cull(ref CullingParameters parameters, ScriptableRenderContext renderLoop, out CullResults results)
	{
		INTERNAL_CALL_Internal_Cull(ref parameters, ref renderLoop, out results);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void INTERNAL_CALL_Internal_Cull(ref CullingParameters parameters, ref ScriptableRenderContext renderLoop, out CullResults results);

	public static CullResults Cull(ref CullingParameters parameters, ScriptableRenderContext renderLoop)
	{
		Internal_Cull(ref parameters, renderLoop, out var results);
		return results;
	}

	public static bool Cull(Camera camera, ScriptableRenderContext renderLoop, out CullResults results)
	{
		results.cullResults = IntPtr.Zero;
		results.visibleLights = null;
		results.visibleOffscreenVertexLights = null;
		results.visibleReflectionProbes = null;
		if (!GetCullingParameters(camera, out var cullingParameters))
		{
			return false;
		}
		results = Cull(ref cullingParameters, renderLoop);
		return true;
	}

	public bool GetShadowCasterBounds(int lightIndex, out Bounds outBounds)
	{
		return GetShadowCasterBounds(cullResults, lightIndex, out outBounds);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern bool GetShadowCasterBounds(IntPtr cullResults, int lightIndex, out Bounds bounds);

	public int GetLightIndicesCount()
	{
		return GetLightIndicesCount(cullResults);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern int GetLightIndicesCount(IntPtr cullResults);

	public void FillLightIndices(ComputeBuffer computeBuffer)
	{
		FillLightIndices(cullResults, computeBuffer);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void FillLightIndices(IntPtr cullResults, ComputeBuffer computeBuffer);

	internal int[] GetLightIndexMap()
	{
		return GetLightIndexMap(cullResults);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern int[] GetLightIndexMap(IntPtr cullResults);

	internal void SetLightIndexMap(int[] mapping)
	{
		SetLightIndexMap(cullResults, mapping);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void SetLightIndexMap(IntPtr cullResults, int[] mapping);

	public bool ComputeSpotShadowMatricesAndCullingPrimitives(int activeLightIndex, out Matrix4x4 viewMatrix, out Matrix4x4 projMatrix, out ShadowSplitData shadowSplitData)
	{
		return ComputeSpotShadowMatricesAndCullingPrimitives(cullResults, activeLightIndex, out viewMatrix, out projMatrix, out shadowSplitData);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern bool ComputeSpotShadowMatricesAndCullingPrimitives(IntPtr cullResults, int activeLightIndex, out Matrix4x4 viewMatrix, out Matrix4x4 projMatrix, out ShadowSplitData shadowSplitData);

	public bool ComputePointShadowMatricesAndCullingPrimitives(int activeLightIndex, CubemapFace cubemapFace, float fovBias, out Matrix4x4 viewMatrix, out Matrix4x4 projMatrix, out ShadowSplitData shadowSplitData)
	{
		return ComputePointShadowMatricesAndCullingPrimitives(cullResults, activeLightIndex, cubemapFace, fovBias, out viewMatrix, out projMatrix, out shadowSplitData);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern bool ComputePointShadowMatricesAndCullingPrimitives(IntPtr cullResults, int activeLightIndex, CubemapFace cubemapFace, float fovBias, out Matrix4x4 viewMatrix, out Matrix4x4 projMatrix, out ShadowSplitData shadowSplitData);

	public bool ComputeDirectionalShadowMatricesAndCullingPrimitives(int activeLightIndex, int splitIndex, int splitCount, Vector3 splitRatio, int shadowResolution, float shadowNearPlaneOffset, out Matrix4x4 viewMatrix, out Matrix4x4 projMatrix, out ShadowSplitData shadowSplitData)
	{
		return ComputeDirectionalShadowMatricesAndCullingPrimitives(cullResults, activeLightIndex, splitIndex, splitCount, splitRatio, shadowResolution, shadowNearPlaneOffset, out viewMatrix, out projMatrix, out shadowSplitData);
	}

	private static bool ComputeDirectionalShadowMatricesAndCullingPrimitives(IntPtr cullResults, int activeLightIndex, int splitIndex, int splitCount, Vector3 splitRatio, int shadowResolution, float shadowNearPlaneOffset, out Matrix4x4 viewMatrix, out Matrix4x4 projMatrix, out ShadowSplitData shadowSplitData)
	{
		return INTERNAL_CALL_ComputeDirectionalShadowMatricesAndCullingPrimitives(cullResults, activeLightIndex, splitIndex, splitCount, ref splitRatio, shadowResolution, shadowNearPlaneOffset, out viewMatrix, out projMatrix, out shadowSplitData);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern bool INTERNAL_CALL_ComputeDirectionalShadowMatricesAndCullingPrimitives(IntPtr cullResults, int activeLightIndex, int splitIndex, int splitCount, ref Vector3 splitRatio, int shadowResolution, float shadowNearPlaneOffset, out Matrix4x4 viewMatrix, out Matrix4x4 projMatrix, out ShadowSplitData shadowSplitData);
}

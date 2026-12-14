using System;
using System.Runtime.CompilerServices;
using System.Runtime.InteropServices;
using UnityEngine.Scripting;

namespace UnityEngine.Experimental.Rendering;

[UsedByNativeCode]
public struct CullingParameters
{
	[StructLayout(LayoutKind.Sequential, Size = 160)]
	[UnsafeValueType]
	[CompilerGenerated]
	public struct _003C_cullingPlanes_003E__FixedBuffer0
	{
		public float FixedElementField;
	}

	[StructLayout(LayoutKind.Sequential, Size = 128)]
	[UnsafeValueType]
	[CompilerGenerated]
	public struct _003C_layerFarCullDistances_003E__FixedBuffer1
	{
		public float FixedElementField;
	}

	public int isOrthographic;

	public LODParameters lodParameters;

	private _003C_cullingPlanes_003E__FixedBuffer0 _cullingPlanes;

	public int cullingPlaneCount;

	public int cullingMask;

	private long sceneMask;

	private _003C_layerFarCullDistances_003E__FixedBuffer1 _layerFarCullDistances;

	private int layerCull;

	public Matrix4x4 cullingMatrix;

	public Vector3 position;

	public float shadowDistance;

	private int _cullingFlags;

	private int _cameraInstanceID;

	public ReflectionProbeSortOptions reflectionProbeSortOptions;

	public unsafe float GetLayerCullDistance(int layerIndex)
	{
		if (layerIndex < 0 || layerIndex >= 32)
		{
			throw new IndexOutOfRangeException("Invalid layer index");
		}
		fixed (float* layerFarCullDistances = &_layerFarCullDistances.FixedElementField)
		{
			return System.Runtime.CompilerServices.Unsafe.Add(ref *layerFarCullDistances, layerIndex);
		}
	}

	public unsafe void SetLayerCullDistance(int layerIndex, float distance)
	{
		if (layerIndex < 0 || layerIndex >= 32)
		{
			throw new IndexOutOfRangeException("Invalid layer index");
		}
		fixed (float* layerFarCullDistances = &_layerFarCullDistances.FixedElementField)
		{
			System.Runtime.CompilerServices.Unsafe.Add(ref *layerFarCullDistances, layerIndex) = distance;
		}
	}

	public unsafe Plane GetCullingPlane(int index)
	{
		if (index < 0 || index >= cullingPlaneCount || index >= 10)
		{
			throw new IndexOutOfRangeException("Invalid plane index");
		}
		fixed (float* cullingPlanes = &_cullingPlanes.FixedElementField)
		{
			return new Plane(new Vector3(System.Runtime.CompilerServices.Unsafe.Add(ref *cullingPlanes, index * 4), System.Runtime.CompilerServices.Unsafe.Add(ref *cullingPlanes, index * 4 + 1), System.Runtime.CompilerServices.Unsafe.Add(ref *cullingPlanes, index * 4 + 2)), System.Runtime.CompilerServices.Unsafe.Add(ref *cullingPlanes, index * 4 + 3));
		}
	}

	public unsafe void SetCullingPlane(int index, Plane plane)
	{
		if (index < 0 || index >= cullingPlaneCount || index >= 10)
		{
			throw new IndexOutOfRangeException("Invalid plane index");
		}
		fixed (float* cullingPlanes = &_cullingPlanes.FixedElementField)
		{
			System.Runtime.CompilerServices.Unsafe.Add(ref *cullingPlanes, index * 4) = plane.normal.x;
			System.Runtime.CompilerServices.Unsafe.Add(ref *cullingPlanes, index * 4 + 1) = plane.normal.y;
			System.Runtime.CompilerServices.Unsafe.Add(ref *cullingPlanes, index * 4 + 2) = plane.normal.z;
			System.Runtime.CompilerServices.Unsafe.Add(ref *cullingPlanes, index * 4 + 3) = plane.distance;
		}
	}
}

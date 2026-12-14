using System;
using System.Runtime.CompilerServices;
using UnityEngine.Scripting;

namespace UnityEngine.Experimental.Rendering;

public struct DrawRendererSettings
{
	public DrawRendererSortSettings sorting;

	public ShaderPassName shaderPassName;

	public InputFilter inputFilter;

	public RendererConfiguration rendererConfiguration;

	public DrawRendererFlags flags;

	private IntPtr _cullResults;

	public CullResults cullResults
	{
		set
		{
			_cullResults = value.cullResults;
		}
	}

	public DrawRendererSettings(CullResults cullResults, Camera camera, ShaderPassName shaderPassName)
	{
		_cullResults = cullResults.cullResults;
		this.shaderPassName = shaderPassName;
		rendererConfiguration = RendererConfiguration.None;
		flags = DrawRendererFlags.EnableInstancing;
		inputFilter = InputFilter.Default();
		InitializeSortSettings(camera, out sorting);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void InitializeSortSettings(Camera camera, out DrawRendererSortSettings sortSettings);
}

namespace UnityEngine.AI;

internal struct NavMeshBuildDebugSettings
{
	private int m_ShowInputGeom;

	private int m_ShowVoxels;

	private int m_ShowRegions;

	private int m_ShowRawContours;

	private int m_ShowContours;

	private int m_ShowPolyMesh;

	private int m_ShowPolyMeshDetail;

	private int m_UseFocus;

	private Vector3 m_FocusPoint;

	public bool showInputGeom
	{
		get
		{
			return m_ShowInputGeom != 0;
		}
		set
		{
			m_ShowInputGeom = (value ? 1 : 0);
		}
	}

	public bool showVoxels
	{
		get
		{
			return m_ShowVoxels != 0;
		}
		set
		{
			m_ShowVoxels = (value ? 1 : 0);
		}
	}

	public bool showRegions
	{
		get
		{
			return m_ShowRegions != 0;
		}
		set
		{
			m_ShowRegions = (value ? 1 : 0);
		}
	}

	public bool showRawContours
	{
		get
		{
			return m_ShowRawContours != 0;
		}
		set
		{
			m_ShowRawContours = (value ? 1 : 0);
		}
	}

	public bool showContours
	{
		get
		{
			return m_ShowContours != 0;
		}
		set
		{
			m_ShowContours = (value ? 1 : 0);
		}
	}

	public bool showPolyMesh
	{
		get
		{
			return m_ShowPolyMesh != 0;
		}
		set
		{
			m_ShowPolyMesh = (value ? 1 : 0);
		}
	}

	public bool showPolyMeshDetail
	{
		get
		{
			return m_ShowPolyMeshDetail != 0;
		}
		set
		{
			m_ShowPolyMeshDetail = (value ? 1 : 0);
		}
	}

	public bool useFocus
	{
		get
		{
			return m_UseFocus != 0;
		}
		set
		{
			m_UseFocus = (value ? 1 : 0);
		}
	}

	public Vector3 focusPoint
	{
		get
		{
			return m_FocusPoint;
		}
		set
		{
			m_FocusPoint = value;
		}
	}
}

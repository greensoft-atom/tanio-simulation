using UnityEngine.Scripting;

namespace UnityEngine;

[UsedByNativeCode]
public struct ClothSphereColliderPair
{
	private SphereCollider m_First = null;

	private SphereCollider m_Second = null;

	public SphereCollider first
	{
		get
		{
			return m_First;
		}
		set
		{
			m_First = value;
		}
	}

	public SphereCollider second
	{
		get
		{
			return m_Second;
		}
		set
		{
			m_Second = value;
		}
	}

	public ClothSphereColliderPair(SphereCollider a)
	{
		first = a;
		second = null;
	}

	public ClothSphereColliderPair(SphereCollider a, SphereCollider b)
	{
		first = a;
		second = b;
	}
}

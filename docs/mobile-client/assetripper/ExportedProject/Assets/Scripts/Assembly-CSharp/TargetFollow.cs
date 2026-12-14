using UnityEngine;

public class TargetFollow : MonoBehaviour
{
	private Transform thisTransform;

	private Vector3 StartPosition;

	public Transform target;

	public bool breakParent;

	private void Awake()
	{
		if (breakParent)
		{
			base.transform.SetParent(null);
		}
		thisTransform = base.transform;
		StartPosition = thisTransform.position;
	}

	private void LateUpdate()
	{
		if (thisTransform != null && target != null)
		{
			thisTransform.position = new Vector3(target.position.x, StartPosition.y, target.position.z);
		}
	}
}

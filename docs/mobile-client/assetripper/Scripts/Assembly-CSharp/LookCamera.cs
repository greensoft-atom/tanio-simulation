using UnityEngine;

public class LookCamera : MonoBehaviour
{
	private Transform thisTransform;

	private Transform target;

	private void Awake()
	{
		thisTransform = base.transform;
		target = GameObject.FindWithTag("MainCamera").transform;
	}

	private void Update()
	{
		thisTransform.LookAt(target, -Vector3.up);
	}
}

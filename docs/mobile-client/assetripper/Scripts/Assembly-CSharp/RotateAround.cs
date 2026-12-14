using UnityEngine;

public class RotateAround : MonoBehaviour
{
	private Transform thisTransform;

	[Header("Values")]
	public Transform target;

	public float speed;

	private void Awake()
	{
		thisTransform = base.transform;
	}

	private void Update()
	{
		thisTransform.RotateAround(target.position, Vector3.up, speed * Time.deltaTime);
	}
}

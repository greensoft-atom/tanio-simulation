using UnityEngine;

public class MPShapeLogic : MonoBehaviour
{
	private Transform thisTransform;

	private Transform thisMesh;

	private Rigidbody thisRB;

	private float rotationDirection = 1f;

	private float rotationSpeed;

	private float rotationMinSpeed = 10f;

	private float rotationMaxSpeed = 50f;

	private void Awake()
	{
		thisTransform = base.transform;
		thisMesh = thisTransform.GetChild(0);
		thisRB = GetComponent<Rigidbody>();
		thisRB.isKinematic = true;
	}

	private void OnEnable()
	{
		SetRotation();
	}

	private void Update()
	{
		thisMesh.Rotate(new Vector3(0f, rotationSpeed, 0f) * Time.deltaTime);
	}

	private void SetRotation()
	{
		rotationSpeed = Random.Range(rotationMinSpeed, rotationMaxSpeed);
		if (Random.value < 0.5f)
		{
			rotationDirection *= -1f;
		}
	}
}

using System.Collections;
using UnityEngine;

public class ShapeLogic : MonoBehaviour
{
	private GameValues_Manager gameValues_Manager;

	private Shapes_Manager shapes_Manager;

	private Transform thisTransform;

	private Transform thisMesh;

	private Rigidbody thisRB;

	private Vector3 moveDirection;

	private float boost;

	private float startBoost = 1f;

	private float speed = 0.5f;

	private float minForce = 1f;

	private float maxForce = 2f;

	private float rotationDirection = 1f;

	private float rotationSpeed;

	private float rotationMinSpeed = 10f;

	private float rotationMaxSpeed = 50f;

	private float timeCounter;

	private float timeChange;

	private float minTimechange = 1f;

	private float maxtimeChange = 100f;

	private WaitForSeconds delay = new WaitForSeconds(0.1f);

	private void Awake()
	{
		gameValues_Manager = GameObject.FindWithTag("GameValues_Manager").GetComponent<GameValues_Manager>();
		shapes_Manager = GameObject.FindWithTag("Shapes_Manager").GetComponent<Shapes_Manager>();
		thisTransform = base.transform;
		thisMesh = thisTransform.GetChild(0);
		thisRB = GetComponent<Rigidbody>();
		thisRB.isKinematic = true;
		boost = startBoost;
	}

	private void OnTriggerEnter(Collider other)
	{
		if (other.CompareTag("Shape"))
		{
			float num = Random.Range(minForce, maxForce);
			Vector3 vector = (thisTransform.position - other.transform.position).normalized * num;
			vector.y = 0f;
			BoostSpeed(5f);
			MoveAwayFromShape(vector);
			shapes_Manager.ShapesValues[other.name].shapeLogic.MoveAwayFromShape(-vector);
		}
	}

	private void OnEnable()
	{
		SetRotation();
		RandomDirection();
	}

	private void Update()
	{
		Vector3 vector = moveDirection * Time.deltaTime * speed * boost;
		Vector3 vector2 = thisTransform.position + vector;
		bool flag = false;
		if (vector2.x >= gameValues_Manager.ReturnLevelBounds().x)
		{
			vector2.x = gameValues_Manager.ReturnLevelBounds().x;
			flag = true;
		}
		if (vector2.x <= 0f - gameValues_Manager.ReturnLevelBounds().x)
		{
			vector2.x = 0f - gameValues_Manager.ReturnLevelBounds().x;
			flag = true;
		}
		if (vector2.z >= gameValues_Manager.ReturnLevelBounds().z)
		{
			vector2.z = gameValues_Manager.ReturnLevelBounds().z;
			flag = true;
		}
		if (vector2.z <= 0f - gameValues_Manager.ReturnLevelBounds().z)
		{
			vector2.z = 0f - gameValues_Manager.ReturnLevelBounds().z;
			flag = true;
		}
		if (flag)
		{
			RandomDirection();
		}
		thisTransform.Translate(vector);
		thisMesh.Rotate(new Vector3(0f, rotationSpeed, 0f) * Time.deltaTime);
		timeCounter += Time.deltaTime;
		if (timeCounter > timeChange)
		{
			RandomDirection();
		}
	}

	private void SetRotation()
	{
		rotationSpeed = Random.Range(rotationMinSpeed, rotationMaxSpeed);
		if (Random.value < 0.5f)
		{
			rotationDirection *= -1f;
		}
	}

	private void RandomDirection()
	{
		timeCounter = 0f;
		timeChange = Random.Range(minTimechange, maxtimeChange);
		moveDirection = new Vector3(Random.Range(-1f, 1f), 0f, Random.Range(-1f, 1f));
	}

	public void MoveAwayFromShape(Vector3 direction)
	{
		float num = Random.Range(minForce, maxForce);
		moveDirection = direction.normalized * num;
	}

	public void BoostSpeed(float tempBoost)
	{
		StartCoroutine(BoostSpeed_CR(tempBoost));
	}

	private IEnumerator BoostSpeed_CR(float tempBoost)
	{
		float time = 0f;
		float duration = 0.5f;
		while (time < 1f)
		{
			time += Time.deltaTime / duration;
			boost = Mathf.Lerp(tempBoost, startBoost, time);
			yield return delay;
		}
	}
}

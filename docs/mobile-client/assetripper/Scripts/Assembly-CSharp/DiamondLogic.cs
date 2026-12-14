using System.Collections;
using UnityEngine;

public class DiamondLogic : MonoBehaviour
{
	private GameValues_Manager gameValues_Manager;

	private GameUi_Manager gameUi_Manager;

	private Shapes_Manager shapes_Manager;

	private Diamonds_Manager diamonds_Manager;

	private Particles_Manager particles_Manager;

	private Audio_Manager audio_Manager;

	private GameObject thisGO;

	private Transform thisTransform;

	private Rigidbody thisRB;

	private Vector3 moveDirection;

	private float boost;

	private float startBoost = 1f;

	private float speed = 1f;

	private float minForce = 1f;

	private float maxForce = 2f;

	private float rotationDirection = 1f;

	private float rotationSpeed;

	private float rotationMinSpeed = 40f;

	private float rotationMaxSpeed = 80f;

	private float timeCounter;

	private float timeChange;

	private float minTimechange = 1f;

	private float maxtimeChange = 100f;

	private void Awake()
	{
		gameValues_Manager = GameObject.FindWithTag("GameValues_Manager").GetComponent<GameValues_Manager>();
		gameUi_Manager = GameObject.FindWithTag("GameUi_Manager").GetComponent<GameUi_Manager>();
		shapes_Manager = GameObject.FindWithTag("Shapes_Manager").GetComponent<Shapes_Manager>();
		diamonds_Manager = GameObject.FindGameObjectWithTag("Diamonds_Manager").GetComponent<Diamonds_Manager>();
		particles_Manager = GameObject.FindWithTag("Particles_Manager").GetComponent<Particles_Manager>();
		audio_Manager = GameObject.FindWithTag("Audio_Manager").GetComponent<Audio_Manager>();
		thisGO = base.gameObject;
		thisTransform = base.transform;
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
			BoostSpeed(1f);
			MoveAwayFromShape(vector);
			shapes_Manager.ShapesValues[other.name].shapeLogic.MoveAwayFromShape(-vector);
		}
		else if (other.CompareTag("Diamond") || other.CompareTag("Enemy"))
		{
			float num2 = Random.Range(minForce, maxForce);
			Vector3 direction = (thisTransform.position - other.transform.position).normalized * num2;
			direction.y = 0f;
			BoostSpeed(1f);
			MoveAwayFromShape(direction);
		}
		else if (other.CompareTag("Player"))
		{
			gameUi_Manager.Consumables++;
			particles_Manager.PlayDiamondParticle(thisTransform.position);
			diamonds_Manager.SetDiamond(thisGO);
			audio_Manager.Consumable();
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
		thisTransform.position += vector;
		thisTransform.Rotate(new Vector3(0f, rotationSpeed, 0f) * Time.deltaTime, Space.World);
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
			yield return null;
		}
	}
}

using UnityEngine;

public class MPDiamondLogic : MonoBehaviour
{
	private Audio_Manager audio_Manager;

	private Particles_Manager particles_Manager;

	private Transform thisTransform;

	private Rigidbody thisRB;

	private float rotationDirection = 1f;

	private float rotationSpeed;

	private float rotationMinSpeed = 40f;

	private float rotationMaxSpeed = 80f;

	[Header("Values")]
	public MeshRenderer diamondRenderer;

	public ServerDiamond serverDiamond { get; set; }

	private void Awake()
	{
		audio_Manager = GameObject.FindWithTag("Audio_Manager").GetComponent<Audio_Manager>();
		particles_Manager = GameObject.FindWithTag("Particles_Manager").GetComponent<Particles_Manager>();
		thisTransform = base.transform;
		thisRB = GetComponent<Rigidbody>();
		thisRB.isKinematic = true;
	}

	private void OnEnable()
	{
		SetRotation();
	}

	private void Update()
	{
		thisTransform.Rotate(new Vector3(0f, rotationSpeed, 0f) * Time.deltaTime, Space.World);
	}

	private void SetRotation()
	{
		rotationSpeed = Random.Range(rotationMinSpeed, rotationMaxSpeed);
		if (Random.value < 0.5f)
		{
			rotationDirection *= -1f;
		}
	}

	private void PlayAudio()
	{
		if (diamondRenderer.isVisible)
		{
			audio_Manager.Consumable();
		}
	}

	private void PlayParticle()
	{
		if (diamondRenderer.isVisible)
		{
			particles_Manager.PlayDiamondParticle(thisTransform.position);
		}
	}

	public void SetPosition()
	{
		PlayAudio();
		PlayParticle();
		float y = thisTransform.position.y;
		thisTransform.position = new Vector3(serverDiamond.positionValues.xPos, y, serverDiamond.positionValues.zPos);
	}

	public void InitSetPosition()
	{
		float y = thisTransform.position.y;
		thisTransform.position = new Vector3(serverDiamond.positionValues.xPos, y, serverDiamond.positionValues.zPos);
	}
}

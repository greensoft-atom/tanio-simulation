using UnityEngine;

public class MPShapeTakeDamage : MonoBehaviour
{
	private float healthPercent = 1f;

	private Audio_Manager audio_Manager;

	private Particles_Manager particles_Manager;

	private Transform thisTransform;

	private Color32 particleColor;

	[Header("Values")]
	public Shapes shape;

	public GameObject healthCanvas;

	public Transform healthBar;

	public MeshRenderer shapeRenderer;

	public ServerShape serverShape { get; set; }

	private void Awake()
	{
		audio_Manager = GameObject.FindWithTag("Audio_Manager").GetComponent<Audio_Manager>();
		particles_Manager = GameObject.FindWithTag("Particles_Manager").GetComponent<Particles_Manager>();
		thisTransform = base.transform;
		SetHealthCanvas(state: false);
		SetGameValues();
		ResetHealthBar();
	}

	private void SetGameValues()
	{
		if (shape == Shapes.Cube)
		{
			particleColor = new Color32(byte.MaxValue, byte.MaxValue, 0, byte.MaxValue);
		}
		else if (shape == Shapes.Pyramid)
		{
			particleColor = new Color32(byte.MaxValue, 0, 0, byte.MaxValue);
		}
		else if (shape == Shapes.IcoSphere)
		{
			particleColor = new Color32(byte.MaxValue, 0, byte.MaxValue, byte.MaxValue);
		}
	}

	private void ResetHealthBar()
	{
		Vector3 localScale = healthBar.localScale;
		float x = 1f;
		healthBar.localScale = new Vector3(x, localScale.y, localScale.z);
	}

	private void PlayAudio()
	{
		if (shapeRenderer.isVisible)
		{
			audio_Manager.Shape();
		}
	}

	private void PlayParticle()
	{
		if (shapeRenderer.isVisible)
		{
			particles_Manager.PlayShapeParticle(thisTransform.position, particleColor);
		}
	}

	public void SetHealthCanvas(bool state)
	{
		healthCanvas.SetActive(state);
	}

	public bool IsFull()
	{
		bool result = false;
		if (healthPercent == 1f)
		{
			result = true;
		}
		return result;
	}

	public void SetPercentHealth(float percent)
	{
		healthPercent = percent;
	}

	public void TakeDamage()
	{
		if (!healthCanvas.activeInHierarchy && shapeRenderer.isVisible)
		{
			SetHealthCanvas(state: true);
		}
		Vector3 localScale = healthBar.localScale;
		float x = healthPercent;
		healthBar.localScale = new Vector3(x, localScale.y, localScale.z);
	}

	public void SetPosition()
	{
		healthPercent = 1f;
		SetHealthCanvas(state: false);
		PlayAudio();
		PlayParticle();
		ResetHealthBar();
		float y = thisTransform.position.y;
		thisTransform.position = new Vector3(serverShape.positionValues.xPos, y, serverShape.positionValues.zPos);
	}

	public void InitSetPosition()
	{
		healthPercent = 1f;
		SetHealthCanvas(state: false);
		ResetHealthBar();
		float y = thisTransform.position.y;
		thisTransform.position = new Vector3(serverShape.positionValues.xPos, y, serverShape.positionValues.zPos);
	}
}

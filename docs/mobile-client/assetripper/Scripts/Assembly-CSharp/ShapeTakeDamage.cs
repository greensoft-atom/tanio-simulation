using UnityEngine;

public class ShapeTakeDamage : MonoBehaviour
{
	private Shapes_Manager shapes_Manager;

	private Particles_Manager particles_Manager;

	private GameObject thisGO;

	private Transform thisTransform;

	private int maxHealth;

	private int health;

	private int exp;

	private Color32 particleColor;

	[Header("Values")]
	public Shapes shape;

	public GameObject healthCanvas;

	public Transform healthBar;

	public MeshRenderer shapeRenderer;

	private void Awake()
	{
		shapes_Manager = GameObject.FindWithTag("Shapes_Manager").GetComponent<Shapes_Manager>();
		particles_Manager = GameObject.FindWithTag("Particles_Manager").GetComponent<Particles_Manager>();
		thisGO = base.gameObject;
		thisTransform = base.transform;
		healthCanvas.SetActive(value: false);
		SetGameValues();
	}

	private void OnTriggerEnter(Collider other)
	{
		if ((other.tag.Equals("Bullet") || other.tag.Equals("Player") || other.tag.Equals("Enemy") || other.tag.Equals("MobTriangle") || other.tag.Equals("MobSquare")) && !healthCanvas.activeInHierarchy && shapeRenderer.isVisible)
		{
			healthCanvas.SetActive(value: true);
		}
	}

	public float TakeDamage(float damage)
	{
		float result = 0f;
		health -= (int)damage;
		Vector3 localScale = healthBar.localScale;
		float x = (float)health / (float)maxHealth;
		healthBar.localScale = new Vector3(x, localScale.y, localScale.z);
		if (health <= 0)
		{
			RespawnLogic();
			return exp;
		}
		return result;
	}

	private void SetGameValues()
	{
		if (shape == Shapes.Cube)
		{
			maxHealth = 10;
			health = 10;
			exp = 10;
			particleColor = new Color32(byte.MaxValue, byte.MaxValue, 0, byte.MaxValue);
			Vector3 localScale = healthBar.localScale;
			float x = (float)health / (float)maxHealth;
			healthBar.localScale = new Vector3(x, localScale.y, localScale.z);
		}
		else if (shape == Shapes.Pyramid)
		{
			maxHealth = 20;
			health = 20;
			exp = 25;
			particleColor = new Color32(byte.MaxValue, 0, 0, byte.MaxValue);
			Vector3 localScale2 = healthBar.localScale;
			float x2 = (float)health / (float)maxHealth;
			healthBar.localScale = new Vector3(x2, localScale2.y, localScale2.z);
		}
		else if (shape == Shapes.IcoSphere)
		{
			maxHealth = 100;
			health = 100;
			exp = 150;
			particleColor = new Color32(byte.MaxValue, 0, byte.MaxValue, byte.MaxValue);
			Vector3 localScale3 = healthBar.localScale;
			float x3 = (float)health / (float)maxHealth;
			healthBar.localScale = new Vector3(x3, localScale3.y, localScale3.z);
		}
	}

	private void RespawnLogic()
	{
		if (shapeRenderer.isVisible)
		{
			particles_Manager.PlayShapeParticle(thisTransform.position, particleColor);
		}
		thisGO.SetActive(value: false);
		healthCanvas.SetActive(value: false);
		shapes_Manager.SetShape(thisGO);
		SetGameValues();
	}

	public bool IsFull()
	{
		bool result = false;
		if (maxHealth == health)
		{
			result = true;
		}
		return result;
	}
}

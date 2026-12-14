using UnityEngine;

public class Particles_Manager : MonoBehaviour
{
	[Header("Values")]
	public GameObject[] LoseParticles;

	public GameObject[] ShapeParticles;

	public GameObject[] DiamondParticles;

	private ParticlesValues[] LoseParticlesValues;

	private ParticlesValues[] ShapeParticlesValues;

	private ParticlesValues[] DiamondParticleValues;

	private void Awake()
	{
		InitializeParticlesValues();
	}

	private void InitializeParticlesValues()
	{
		LoseParticlesValues = new ParticlesValues[LoseParticles.Length];
		ShapeParticlesValues = new ParticlesValues[ShapeParticles.Length];
		DiamondParticleValues = new ParticlesValues[DiamondParticles.Length];
		for (int i = 0; i < LoseParticles.Length; i++)
		{
			ParticlesValues particlesValues = new ParticlesValues();
			particlesValues.thisGO = LoseParticles[i];
			particlesValues.thisTransform = LoseParticles[i].transform;
			particlesValues.thisParticle = LoseParticles[i].GetComponent<ParticleSystem>();
			LoseParticlesValues[i] = particlesValues;
		}
		for (int j = 0; j < ShapeParticles.Length; j++)
		{
			ParticlesValues particlesValues2 = new ParticlesValues();
			particlesValues2.thisGO = ShapeParticles[j];
			particlesValues2.thisTransform = ShapeParticles[j].transform;
			particlesValues2.thisParticle = ShapeParticles[j].GetComponent<ParticleSystem>();
			ShapeParticlesValues[j] = particlesValues2;
		}
		for (int k = 0; k < DiamondParticles.Length; k++)
		{
			ParticlesValues particlesValues3 = new ParticlesValues();
			particlesValues3.thisGO = DiamondParticles[k];
			particlesValues3.thisTransform = DiamondParticles[k].transform;
			particlesValues3.thisParticle = DiamondParticles[k].GetComponent<ParticleSystem>();
			DiamondParticleValues[k] = particlesValues3;
		}
	}

	public void PlayLoseParticle(Vector3 position)
	{
		bool flag = true;
		for (int i = 0; i < 5; i++)
		{
			int num = Random.Range(0, LoseParticlesValues.Length);
			if (!LoseParticlesValues[num].thisParticle.IsAlive())
			{
				LoseParticlesValues[num].thisGO.SetActive(value: true);
				LoseParticlesValues[num].thisTransform.position = position;
				LoseParticlesValues[num].thisParticle.Play();
				flag = false;
				break;
			}
		}
		if (flag)
		{
			for (int j = 0; j < LoseParticlesValues.Length; j++)
			{
				LoseParticlesValues[j].thisGO.SetActive(value: false);
			}
			LoseParticlesValues[0].thisGO.SetActive(value: true);
			LoseParticlesValues[0].thisTransform.position = position;
			LoseParticlesValues[0].thisParticle.Play();
		}
	}

	public void PlayShapeParticle(Vector3 position, Color32 color)
	{
		bool flag = true;
		for (int i = 0; i < 5; i++)
		{
			int num = Random.Range(0, ShapeParticlesValues.Length);
			if (!ShapeParticlesValues[num].thisParticle.IsAlive())
			{
				ShapeParticlesValues[num].thisParticle.startColor = color;
				ShapeParticlesValues[num].thisGO.SetActive(value: true);
				ShapeParticlesValues[num].thisTransform.position = position;
				ShapeParticlesValues[num].thisParticle.Play();
				flag = false;
				break;
			}
		}
		if (flag)
		{
			for (int j = 0; j < ShapeParticlesValues.Length; j++)
			{
				ShapeParticlesValues[j].thisGO.SetActive(value: false);
			}
			ShapeParticlesValues[0].thisParticle.startColor = color;
			ShapeParticlesValues[0].thisGO.SetActive(value: true);
			ShapeParticlesValues[0].thisTransform.position = position;
			ShapeParticlesValues[0].thisParticle.Play();
		}
	}

	public void PlayDiamondParticle(Vector3 position)
	{
		bool flag = true;
		for (int i = 0; i < DiamondParticleValues.Length; i++)
		{
			if (!DiamondParticleValues[i].thisParticle.IsAlive())
			{
				DiamondParticleValues[i].thisGO.SetActive(value: true);
				DiamondParticleValues[i].thisTransform.position = position;
				DiamondParticleValues[i].thisParticle.Play();
				flag = false;
				break;
			}
		}
		if (flag)
		{
			for (int j = 0; j < DiamondParticleValues.Length; j++)
			{
				DiamondParticleValues[j].thisGO.SetActive(value: false);
			}
			DiamondParticleValues[0].thisGO.SetActive(value: true);
			DiamondParticleValues[0].thisTransform.position = position;
			DiamondParticleValues[0].thisParticle.Play();
		}
	}
}

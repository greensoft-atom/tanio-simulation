using System.Collections;
using TMPro;
using UnityEngine;

public class Protection_Manager : MonoBehaviour
{
	[Header("Values")]
	public ParticleSystem neverDieParticle;

	public TextMeshPro neverDieText;

	[HideInInspector]
	public bool isProtected;

	public void StartProtection()
	{
		isProtected = true;
		neverDieParticle.Play();
		neverDieText.color = Color.white;
		neverDieText.gameObject.SetActive(value: true);
	}

	public void StopProtection()
	{
		isProtected = false;
		StopNeverDieParticle();
		StopNeverDieTextAnimation();
	}

	public void DestroyProtectionText()
	{
		Object.Destroy(neverDieText.gameObject);
	}

	private void StopNeverDieParticle()
	{
		neverDieParticle.Stop();
	}

	private void StopNeverDieTextAnimation()
	{
		if (base.gameObject.activeInHierarchy)
		{
			StopCoroutine("NeverDieTextAnimation_CR");
			StartCoroutine("NeverDieTextAnimation_CR");
		}
	}

	private IEnumerator NeverDieTextAnimation_CR()
	{
		Color start = neverDieText.color;
		Color target = new Color(1f, 1f, 1f, 0f);
		float time = 0f;
		float animationTime = 0.5f;
		while (time < 1f)
		{
			time += Time.deltaTime / animationTime;
			neverDieText.color = Color.Lerp(start, target, time);
			yield return null;
		}
		neverDieText.gameObject.SetActive(value: false);
	}
}

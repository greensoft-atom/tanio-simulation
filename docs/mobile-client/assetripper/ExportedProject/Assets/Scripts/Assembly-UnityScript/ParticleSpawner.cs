using System;
using UnityEngine;
using UnityScript.Lang;

[Serializable]
public class ParticleSpawner : MonoBehaviour
{
	public GameObject[] particles;

	public int maxButtons;

	public bool showInfo;

	private int page;

	private int pages;

	private string currentPSInfo;

	private GameObject currentPS;

	public ParticleSpawner()
	{
		maxButtons = 10;
	}

	public virtual void Start()
	{
		System.Array.Sort(particles, (GameObject g1, GameObject g2) => string.Compare(g1.name, g2.name));
		pages = (int)Mathf.Ceil((Extensions.get_length((System.Array)particles) - 1) / maxButtons);
	}

	public virtual void OnGUI()
	{
		Time.timeScale = GUI.VerticalSlider(new Rect(185f, 50f, 20f, 150f), Time.timeScale, 2f, 0f);
		if (Extensions.get_length((System.Array)particles) > maxButtons)
		{
			if (GUI.Button(new Rect(20f, (maxButtons + 1) * 18, 75f, 18f), "Prev"))
			{
				if (page > 0)
				{
					page--;
				}
				else
				{
					page = pages;
				}
			}
			if (GUI.Button(new Rect(95f, (maxButtons + 1) * 18, 75f, 18f), "Next"))
			{
				if (page < pages)
				{
					page++;
				}
				else
				{
					page = 0;
				}
			}
			GUI.Label(new Rect(60f, (maxButtons + 2) * 18, 150f, 22f), "Page" + (page + 1) + " / " + (pages + 1));
		}
		showInfo = GUI.Toggle(new Rect(185f, 20f, 75f, 25f), showInfo, "Info");
		if (showInfo)
		{
			GUI.Label(new Rect(250f, 20f, 500f, 500f), currentPSInfo);
		}
		int num = Extensions.get_length((System.Array)particles) - page * maxButtons;
		if (num > maxButtons)
		{
			num = maxButtons;
		}
		for (int i = 0; i < num; i++)
		{
			if (GUI.Button(new Rect(20f, i * 18 + 18, 150f, 18f), particles[i + page * maxButtons].transform.name))
			{
				if ((bool)currentPS)
				{
					UnityEngine.Object.Destroy(currentPS);
				}
				GameObject gameObject = (currentPS = UnityEngine.Object.Instantiate(particles[i + page * maxButtons]));
				PlayPS((ParticleSystem)gameObject.GetComponent(typeof(ParticleSystem)), i + page * maxButtons + 1);
				InfoPS((ParticleSystem)gameObject.GetComponent(typeof(ParticleSystem)), i + page * maxButtons + 1);
			}
		}
	}

	public virtual void PlayPS(ParticleSystem _ps, int _nr)
	{
		Time.timeScale = 1f;
		_ps.Play();
	}

	public virtual void InfoPS(ParticleSystem _ps, int _nr)
	{
		currentPSInfo = "System" + ": " + _nr + "/" + Extensions.get_length((System.Array)particles) + "\n" + "Name: " + _ps.gameObject.name + "\n\n" + "Main PS Sub Particles: " + _ps.transform.childCount + "\n" + "Main PS Materials: " + Extensions.get_length((System.Array)_ps.GetComponent<Renderer>().materials) + "\n" + "Main PS Shader: " + _ps.GetComponent<Renderer>().material.shader.name;
		if (Extensions.get_length((System.Array)_ps.GetComponent<Renderer>().materials) >= 2)
		{
			currentPSInfo += "\n\n *Plasma not mobile optimized*";
		}
		currentPSInfo += "\n\n Use mouse wheel to zoom, click and hold to rotate";
		currentPSInfo = currentPSInfo.Replace("(Clone)", string.Empty);
	}

	public virtual void Main()
	{
	}

	internal int _0024Start_0024closure_00242(GameObject g1, GameObject g2)
	{
		return string.Compare(g1.name, g2.name);
	}
}

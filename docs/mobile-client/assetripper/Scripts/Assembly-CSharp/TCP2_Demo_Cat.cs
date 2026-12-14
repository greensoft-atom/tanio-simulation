using System;
using UnityEngine;
using UnityEngine.UI;

public class TCP2_Demo_Cat : MonoBehaviour
{
	[Serializable]
	public class Ambience
	{
		public string name;

		public GameObject[] activate;

		public Material skybox;
	}

	[Serializable]
	public class ShaderStyle
	{
		[Serializable]
		public class CharacterSettings
		{
			public Material material;

			public Renderer[] renderers;
		}

		public string name;

		public CharacterSettings[] settings;
	}

	public Ambience[] ambiences;

	public int amb;

	[Space]
	public ShaderStyle[] styles;

	public int style;

	[Space]
	public GameObject shadedGroup;

	public GameObject flatGroup;

	[Space]
	public GameObject[] cats;

	public GameObject[] unityChans;

	public GameObject unityChanCopyright;

	[Space]
	public AnimationClip[] catAnimations;

	private int catAnim;

	public AnimationClip[] unityChanAnimations;

	private int uchanAnim;

	private float animTime;

	[Space]
	public Light[] dirLights;

	public Light[] otherLights;

	public Transform rotatingPointLights;

	[Space]
	public Button[] ambiencesButtons;

	public Button[] stylesButtons;

	public Button[] characterButtons;

	public Button[] textureButtons;

	public Button[] animationButtons;

	[Space]
	public Canvas canvas;

	public bool animate { get; set; }

	public bool rotateLights { get; set; }

	public bool rotatePointLights { get; set; }

	private void Awake()
	{
		rotatePointLights = true;
		rotateLights = false;
		animate = true;
		SetAmbience(0);
		SetStyle(0);
		SetCat(cat: true);
		SetFlat(flat: false);
		SetAnimation(0);
	}

	private void Update()
	{
		if (rotateLights)
		{
			Light[] array = dirLights;
			foreach (Light light in array)
			{
				light.transform.Rotate(Vector3.up * Time.deltaTime * -30f, Space.World);
			}
		}
		if (rotatePointLights)
		{
			rotatingPointLights.transform.Rotate(Vector3.up * 50f * Time.deltaTime, Space.World);
		}
		if (animate)
		{
			animTime += Time.deltaTime;
			UpdateAnimation();
		}
		if (Input.GetKeyDown(KeyCode.Tab))
		{
			if (Input.GetKey(KeyCode.LeftShift) || Input.GetKey(KeyCode.RightShift))
			{
				SetStyle(--style);
			}
			else
			{
				SetStyle(++style);
			}
		}
		if (Input.GetKeyDown(KeyCode.H))
		{
			canvas.enabled = !canvas.enabled;
		}
	}

	private void UpdateAnimation()
	{
		GameObject[] array = cats;
		foreach (GameObject gameObject in array)
		{
			if (gameObject.activeInHierarchy)
			{
				catAnimations[catAnim].SampleAnimation(gameObject, animTime);
			}
		}
		GameObject[] array2 = unityChans;
		foreach (GameObject gameObject2 in array2)
		{
			if (gameObject2.activeInHierarchy)
			{
				unityChanAnimations[uchanAnim].SampleAnimation(gameObject2, animTime);
			}
		}
	}

	public void SetAmbience(int index)
	{
		Ambience[] array = ambiences;
		foreach (Ambience ambience in array)
		{
			GameObject[] activate = ambience.activate;
			foreach (GameObject gameObject in activate)
			{
				gameObject.SetActive(value: false);
			}
		}
		amb = index % ambiences.Length;
		Ambience ambience2 = ambiences[amb];
		GameObject[] activate2 = ambience2.activate;
		foreach (GameObject gameObject2 in activate2)
		{
			gameObject2.SetActive(value: true);
		}
		RenderSettings.skybox = ambience2.skybox;
		DynamicGI.UpdateEnvironment();
		for (int l = 0; l < ambiencesButtons.Length; l++)
		{
			ColorBlock colors = ambiencesButtons[l].colors;
			colors.colorMultiplier = ((l != index) ? 0.6f : 0.96f);
			ambiencesButtons[l].colors = colors;
		}
	}

	public void SetStyle(int index)
	{
		if (index < 0)
		{
			index = styles.Length - 1;
		}
		if (index >= styles.Length)
		{
			index = 0;
		}
		style = index;
		ShaderStyle shaderStyle = styles[style];
		ShaderStyle.CharacterSettings[] settings = shaderStyle.settings;
		foreach (ShaderStyle.CharacterSettings characterSettings in settings)
		{
			Renderer[] renderers = characterSettings.renderers;
			foreach (Renderer renderer in renderers)
			{
				renderer.sharedMaterial = characterSettings.material;
			}
		}
		for (int k = 0; k < stylesButtons.Length; k++)
		{
			ColorBlock colors = stylesButtons[k].colors;
			colors.colorMultiplier = ((k != index) ? 0.6f : 0.96f);
			stylesButtons[k].colors = colors;
		}
	}

	public void SetFlat(bool flat)
	{
		shadedGroup.SetActive(!flat);
		flatGroup.SetActive(flat);
		UpdateAnimation();
		for (int i = 0; i < textureButtons.Length; i++)
		{
			ColorBlock colors = textureButtons[i].colors;
			colors.colorMultiplier = (((i != 1 || !flat) && (i != 0 || flat)) ? 0.6f : 0.96f);
			textureButtons[i].colors = colors;
		}
	}

	public void SetCat(bool cat)
	{
		GameObject[] array = cats;
		foreach (GameObject gameObject in array)
		{
			gameObject.SetActive(cat);
		}
		GameObject[] array2 = unityChans;
		foreach (GameObject gameObject2 in array2)
		{
			gameObject2.SetActive(!cat);
		}
		UpdateAnimation();
		unityChanCopyright.SetActive(!cat);
		for (int k = 0; k < characterButtons.Length; k++)
		{
			ColorBlock colors = characterButtons[k].colors;
			colors.colorMultiplier = (((k != 0 || !cat) && (k != 1 || cat)) ? 0.6f : 0.96f);
			characterButtons[k].colors = colors;
		}
	}

	public void SetLightShadows(bool on)
	{
		Light[] array = dirLights;
		foreach (Light light in array)
		{
			light.shadows = (on ? LightShadows.Soft : LightShadows.None);
		}
		Light[] array2 = otherLights;
		foreach (Light light2 in array2)
		{
			light2.shadows = (on ? LightShadows.Soft : LightShadows.None);
		}
	}

	public void SetAnimation(int index)
	{
		catAnim = index;
		if (catAnim >= catAnimations.Length)
		{
			catAnim = 0;
		}
		if (catAnim < 0)
		{
			catAnim = catAnimations.Length - 1;
		}
		uchanAnim = index;
		if (uchanAnim >= unityChanAnimations.Length)
		{
			uchanAnim = 0;
		}
		if (uchanAnim < 0)
		{
			uchanAnim = unityChanAnimations.Length - 1;
		}
		for (int i = 0; i < animationButtons.Length; i++)
		{
			ColorBlock colors = animationButtons[i].colors;
			colors.colorMultiplier = ((i != index) ? 0.6f : 0.96f);
			animationButtons[i].colors = colors;
		}
	}
}

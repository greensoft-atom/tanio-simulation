using UnityEngine;

namespace Colr
{
	public class ScreenColorTransition : MonoBehaviour
	{
		public Color color;

		public bool fadeIn;

		[Range(0f, 10f)]
		public float duration = 1f;

		private Material material;

		private float alpha;

		private float delta;

		public void BeginFadeIn(float time, Color color)
		{
			this.color = color;
			BeginFadeIn(time);
		}

		private void Awake()
		{
			Shader shader = Shader.Find("Hidden/ScreenColorTransition");
			if (shader == null)
			{
				base.enabled = false;
				return;
			}
			material = new Material(shader);
			if (material == null)
			{
				base.enabled = false;
			}
			else if (fadeIn)
			{
				alpha = 1f;
				delta = -1f / duration;
			}
			else
			{
				alpha = 0f;
				base.enabled = false;
			}
		}

		private void Update()
		{
			alpha = Mathf.Clamp01(alpha + delta * Time.deltaTime);
			if (alpha == 0f)
			{
				base.enabled = false;
			}
		}

		public void BeginFadeOut()
		{
			delta = 1f / duration;
			base.enabled = true;
		}

		public void BeginFadeOut(float duration)
		{
			delta = 1f / duration;
			base.enabled = true;
		}

		public void BeginFadeOut(float time, Color color)
		{
			this.color = color;
			BeginFadeOut(time);
		}

		public void BeginFadeIn()
		{
			delta = -1f / duration;
			base.enabled = true;
		}

		public void BeginFadeIn(float duration)
		{
			delta = -1f / duration;
			base.enabled = true;
		}

		private void OnRenderImage(RenderTexture source, RenderTexture destination)
		{
			material.color = color;
			material.SetFloat("_Alpha", alpha);
			Graphics.Blit(source, destination, material);
		}
	}
}

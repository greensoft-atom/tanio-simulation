namespace UnityEngine.Experimental.UIElements;

internal class IMImage : IMElement
{
	public Texture image { get; set; }

	public ScaleMode scaleMode { get; set; }

	public float imageAspect { get; set; }

	public bool alphaBlend { get; set; }

	public IMImage()
	{
		scaleMode = ScaleMode.ScaleAndCrop;
	}

	protected override int DoGenerateControlID()
	{
		return 0;
	}

	internal override void DoRepaint(IStylePainter args)
	{
		if (image == null)
		{
			Debug.LogWarning("null texture passed to GUI.DrawTexture");
			return;
		}
		if (imageAspect == 0f)
		{
			imageAspect = (float)image.width / (float)image.height;
		}
		Material mat = ((!alphaBlend) ? GUI.blitMaterial : GUI.blendMaterial);
		float num = base.position.width / base.position.height;
		Internal_DrawTextureArguments args2 = new Internal_DrawTextureArguments
		{
			leftBorder = 0,
			rightBorder = 0,
			topBorder = 0,
			bottomBorder = 0,
			color = GUI.color,
			texture = image,
			mat = mat
		};
		switch (scaleMode)
		{
		case ScaleMode.StretchToFill:
			args2.screenRect = base.position;
			args2.sourceRect = new Rect(0f, 0f, 1f, 1f);
			Graphics.Internal_DrawTexture(ref args2);
			break;
		case ScaleMode.ScaleAndCrop:
			if (num > imageAspect)
			{
				float num4 = imageAspect / num;
				args2.screenRect = base.position;
				args2.sourceRect = new Rect(0f, (1f - num4) * 0.5f, 1f, num4);
				Graphics.Internal_DrawTexture(ref args2);
			}
			else
			{
				float num5 = num / imageAspect;
				args2.screenRect = base.position;
				args2.sourceRect = new Rect(0.5f - num5 * 0.5f, 0f, num5, 1f);
				Graphics.Internal_DrawTexture(ref args2);
			}
			break;
		case ScaleMode.ScaleToFit:
			if (num > imageAspect)
			{
				float num2 = imageAspect / num;
				args2.screenRect = new Rect(base.position.xMin + base.position.width * (1f - num2) * 0.5f, base.position.yMin, num2 * base.position.width, base.position.height);
				args2.sourceRect = new Rect(0f, 0f, 1f, 1f);
				Graphics.Internal_DrawTexture(ref args2);
			}
			else
			{
				float num3 = num / imageAspect;
				args2.screenRect = new Rect(base.position.xMin, base.position.yMin + base.position.height * (1f - num3) * 0.5f, base.position.width, num3 * base.position.height);
				args2.sourceRect = new Rect(0f, 0f, 1f, 1f);
				Graphics.Internal_DrawTexture(ref args2);
			}
			break;
		}
	}
}

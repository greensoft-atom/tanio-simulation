namespace UnityEngine.Experimental.UIElements;

public class Image : VisualElement
{
	public Texture image { get; set; }

	public ScaleMode scaleMode { get; set; }

	public Image()
	{
		scaleMode = ScaleMode.ScaleAndCrop;
	}

	internal override void DoRepaint(IStylePainter painter)
	{
		if (image == null)
		{
			Debug.LogWarning("null texture passed to GUI.DrawTexture");
		}
		else
		{
			painter.DrawTexture(base.contentRect, image, GUI.color, scaleMode);
		}
	}
}

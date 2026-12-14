using System;
using UnityEngine;

[Serializable]
public class Loading_Gui
{
	[Header("Panels")]
	public GameObject thisPanel;

	public RectTransform titleRect;

	[Header("Canvas Groups")]
	public CanvasGroup thisCanvasGroup;

	[Header("Values")]
	public float Loading_Delay;
}

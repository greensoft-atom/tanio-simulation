using System;
using UnityEngine;
using UnityEngine.UI;

[Serializable]
public class AIDifficulty_Gui
{
	[Header("Panels")]
	public GameObject thisPanel;

	[Header("Canvas Groups")]
	public CanvasGroup thisCanvasGroup;

	[Header("Toggles")]
	public Toggle notShowAgain_Toggle;

	[Header("Buttons")]
	public Button nextDifficulty_Btn;

	public Button previousDifficulty_Btn;

	public Button ok_Btn;

	[Header("Images")]
	public Image difficultyImage;
}

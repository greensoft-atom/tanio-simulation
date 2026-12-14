using System;
using UnityEngine;
using UnityEngine.UI;

[Serializable]
public class Settings_Gui
{
	[Header("Panels")]
	public GameObject thisPanel;

	[Header("Canvas Groups")]
	public CanvasGroup thisCanvasGroup;

	[Header("Buttons")]
	public Button nextRegion_Btn;

	public Button previousRegion_Btn;

	public Button nextDifficulty_Btn;

	public Button previousDifficulty_Btn;

	public Button back_Btn;

	[Header("Toggles")]
	public Toggle music_Toggle;

	public Toggle sound_Toggle;

	[Header("Images")]
	public Image regionImage;

	public Image difficultyImage;

	[Header("Values")]
	public Sprite beginner;

	public Sprite intermediate;

	public Sprite ranked;

	public Sprite musicIsOn;

	public Sprite musicIsOff;

	public Sprite soundIsOn;

	public Sprite soundIsOff;

	public Sprite eu;

	public Sprite usa;
}

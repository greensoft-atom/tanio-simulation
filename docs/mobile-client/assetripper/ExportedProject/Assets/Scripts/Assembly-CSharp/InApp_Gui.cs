using System;
using UnityEngine;
using UnityEngine.UI;

[Serializable]
public class InApp_Gui
{
	[Header("Panels")]
	public GameObject thisPanel;

	[Header("Canvas Groups")]
	public CanvasGroup thisCanvasGroup;

	[Header("Buttons")]
	public Button unlockAll_Btn;

	public Button unlockClassic;

	public Button unlockLegendary;

	public Button unlockHats;

	public Button packGemsLow;

	public Button packGemsMid;

	public Button packGemsHigh;

	public Button noAds_Btn;

	public Button skip_Btn;

	public Button maxStats_Btn;
}

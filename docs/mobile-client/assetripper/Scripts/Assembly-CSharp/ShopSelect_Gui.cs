using System;
using TMPro;
using UnityEngine;
using UnityEngine.UI;

[Serializable]
public class ShopSelect_Gui
{
	[Header("Panels")]
	public GameObject thisPanel;

	[Header("Canvas Groups")]
	public CanvasGroup thisCanvasGroup;

	[Header("Buttons")]
	public Button back_Btn;

	public Button unlockAll_Btn;

	public Button restorePurchases_Btn;

	public Button shopClassic_Btn;

	public Button shopLegendary_Btn;

	public Button shopHats_Btn;

	public Button percentClassic_Btn;

	public Button percentLegendary_Btn;

	public Button percentHats_Btn;

	[Header("Texts")]
	public TextMeshProUGUI classicPercent_Txt;

	public TextMeshProUGUI legendaryPercent_Txt;

	public TextMeshProUGUI hatsPercent_Txt;
}

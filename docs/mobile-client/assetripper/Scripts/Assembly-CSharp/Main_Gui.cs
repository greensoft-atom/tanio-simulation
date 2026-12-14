using System;
using TMPro;
using UnityEngine;
using UnityEngine.UI;

[Serializable]
public class Main_Gui
{
	[Header("Panels")]
	public GameObject thisPanel;

	public RectTransform thisRect;

	[Header("Canvas Groups")]
	public CanvasGroup thisCanvasGroup;

	[Header("Buttons")]
	public Button play_Btn;

	public Button playMultiPlayer;

	public Button settings_Btn;

	public Button shop_Btn;

	public Button upgradeStats_Btn;

	public Button tutorial_Btn;

	public Button leaderboard_Btn;

	public Button inAppGui_Btn;

	public Button promotion_Btn;

	[Header("Texts")]
	public TextMeshProUGUI titleText;

	public InputField playerNameInput;
}

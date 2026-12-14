using System;
using TMPro;
using UnityEngine;
using UnityEngine.UI;

[Serializable]
public class Tutorial_Gui
{
	public class UpgradeButton
	{
		public Button btn;

		public RectTransform btnRect;

		public Image btnImg;

		public TextMeshProUGUI btnText;
	}

	[Header("Panels")]
	public GameObject thisPanel;

	public GameObject controlPanel;

	public GameObject upgradesPanel;

	public GameObject buffsPanel;

	public GameObject UpgradeButtonParentGO;

	public GameObject[] UpgradeButtonsGOs;

	[Header("Canvas Groups")]
	public CanvasGroup thisCanvasGroup;

	public CanvasGroup controlToggleCanvasGroup;

	public CanvasGroup upgradesToggleCanvasGroup;

	public CanvasGroup buffsToggleCanvasGroup;

	[Header("Toggles")]
	public Toggle controls_Toggle;

	public Toggle upgrades_Toggle;

	public Toggle buffs_Toggle;

	[Header("Buttons")]
	public Button previousUpgrade_Btn;

	public Button skip_Btn;

	public UpgradeButton UpgradeButtonParent { get; set; }

	public UpgradeButton[] UpgradeButtons { get; set; }

	public void InitializeUpgradeButtons()
	{
		UpgradeButtonParent = new UpgradeButton();
		UpgradeButtons = new UpgradeButton[UpgradeButtonsGOs.Length];
		UpgradeButton upgradeButton = new UpgradeButton();
		upgradeButton.btn = UpgradeButtonParentGO.GetComponent<Button>();
		upgradeButton.btnRect = UpgradeButtonParentGO.GetComponent<RectTransform>();
		upgradeButton.btnImg = UpgradeButtonParentGO.GetComponent<Image>();
		upgradeButton.btnText = UpgradeButtonParentGO.transform.GetChild(0).GetComponent<TextMeshProUGUI>();
		UpgradeButtonParent = upgradeButton;
		for (int i = 0; i < UpgradeButtonsGOs.Length; i++)
		{
			UpgradeButton upgradeButton2 = new UpgradeButton();
			upgradeButton2.btn = UpgradeButtonsGOs[i].GetComponent<Button>();
			upgradeButton2.btnRect = UpgradeButtonsGOs[i].GetComponent<RectTransform>();
			upgradeButton2.btnImg = UpgradeButtonsGOs[i].GetComponent<Image>();
			upgradeButton2.btnText = UpgradeButtonsGOs[i].transform.GetChild(0).GetComponent<TextMeshProUGUI>();
			UpgradeButtons[i] = upgradeButton2;
		}
	}
}

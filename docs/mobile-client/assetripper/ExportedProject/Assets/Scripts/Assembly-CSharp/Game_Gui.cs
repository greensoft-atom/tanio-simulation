using System;
using TMPro;
using UnityEngine;
using UnityEngine.UI;

[Serializable]
public class Game_Gui
{
	public class UpgradeButton
	{
		public Button btn;

		public RectTransform btnRect;

		public Image btnImg;

		public TextMeshProUGUI btnText;

		public BaseUpgrade baseUpgrade;
	}

	public class BuffButton
	{
		public Button btn;

		public RectTransform btnRect;

		public Image btnImg;

		public TextMeshProUGUI btnText;

		public BuffInfo baseBuff;
	}

	[Header("Panels")]
	public GameObject thisPanel;

	public GameObject connectScreen;

	public RectTransform levelUpPanelRect;

	[Header("Canvas Groups")]
	public CanvasGroup thisCanvasGroup;

	public CanvasGroup upgradeCanvasGroup;

	[Header("Buttons")]
	public GameObject[] UpgradeButtonsGO;

	public GameObject[] BuffButtonsGO;

	public Button levelUpPanel_Btn;

	public Button closeConnect_Btn;

	[Header("Sliders Buttons")]
	public Button maxHealthButton;

	public Button healthRegenButton;

	public Button movementSpeedButton;

	public Button bodyDamageButton;

	public Button bulletDamageButton;

	public Button reloadButton;

	public Button bulletSpeedButton;

	public Button penetrationButton;

	[Header("Upgrade Sliders")]
	public Slider maxHealthBar;

	public Slider healthRegenBar;

	public Slider movementSpeedBar;

	public Slider bodyDamageBar;

	public Slider bulletDamageBar;

	public Slider reloadBar;

	public Slider bulletSpeedBar;

	public Slider penetrationBar;

	[Header("Other Sliders")]
	public Slider healthSlider;

	public Slider expSlider;

	public GameObject star1;

	public GameObject star2;

	public GameObject star3;

	[Header("Texts")]
	public TextMeshProUGUI upgradesLeftText;

	public TextMeshProUGUI playerNameText;

	public TextMeshProUGUI healthText;

	public TextMeshProUGUI levelText;

	[Header("Values")]
	public Joystick joystick;

	public int rateLevel;

	public Vector3 StartPosition { get; set; }

	public Vector3 TopOutPosition { get; set; }

	public UpgradeButton[] UpgradeButtons { get; set; }

	public BuffButton[] BuffsButtons { get; set; }

	public void InitializeValues()
	{
		Vector2 size = levelUpPanelRect.root.GetComponent<RectTransform>().rect.size;
		Vector2 size2 = levelUpPanelRect.rect.size;
		float num = 5f;
		StartPosition = new Vector3(levelUpPanelRect.localPosition.x, size.y / 2f - num, levelUpPanelRect.localPosition.z);
		TopOutPosition = new Vector3(StartPosition.x, size.y / 2f + size2.y + num, StartPosition.z);
	}

	public void InitializeUpgradeButtons()
	{
		UpgradeButtons = new UpgradeButton[UpgradeButtonsGO.Length];
		for (int i = 0; i < UpgradeButtonsGO.Length; i++)
		{
			UpgradeButton upgradeButton = new UpgradeButton();
			upgradeButton.btn = UpgradeButtonsGO[i].GetComponent<Button>();
			upgradeButton.btnRect = UpgradeButtonsGO[i].GetComponent<RectTransform>();
			upgradeButton.btnImg = UpgradeButtonsGO[i].GetComponent<Image>();
			upgradeButton.btnText = UpgradeButtonsGO[i].transform.GetChild(0).GetComponent<TextMeshProUGUI>();
			upgradeButton.baseUpgrade = null;
			UpgradeButtons[i] = upgradeButton;
		}
	}

	public void InitializeBuffsButtons()
	{
		BuffsButtons = new BuffButton[BuffButtonsGO.Length];
		for (int i = 0; i < BuffButtonsGO.Length; i++)
		{
			BuffButton buffButton = new BuffButton();
			buffButton.btn = BuffButtonsGO[i].GetComponent<Button>();
			buffButton.btnRect = BuffButtonsGO[i].GetComponent<RectTransform>();
			buffButton.btnImg = BuffButtonsGO[i].GetComponent<Image>();
			buffButton.btnText = BuffButtonsGO[i].transform.GetChild(0).GetComponent<TextMeshProUGUI>();
			buffButton.baseBuff = null;
			BuffsButtons[i] = buffButton;
		}
	}
}

using DG.Tweening;
using UnityEngine;

public class GameUi_Manager : MonoBehaviour
{
	[Header("References")]
	public GameController gameController;

	public PackagesManager packagesManager;

	public Audio_Manager audio_Manager;

	public ConnectionScreen connectionScreen;

	[Header("Main Guis")]
	public Game_Gui game_Gui;

	public int Consumables { get; set; }

	public int Score { get; set; }

	public bool stateClose { get; set; }

	private void Awake()
	{
		Consumables = 0;
		Score = 0;
	}

	private void Start()
	{
		CanvasInitialize();
	}

	private void CanvasInitialize()
	{
		game_Gui.InitializeValues();
		game_Gui.InitializeUpgradeButtons();
		game_Gui.InitializeBuffsButtons();
		for (int i = 0; i < game_Gui.UpgradeButtons.Length; i++)
		{
			int index = i;
			game_Gui.UpgradeButtons[i].btn.onClick.AddListener(() =>
			{
				CloseUpgradePanel();
				audio_Manager.Upgrade();
				gameController.playerReferencesManager.upgradeManager.SetBaseUpgrade(game_Gui.UpgradeButtons[index].baseUpgrade);
			});
		}
		for (int num = 0; num < game_Gui.BuffsButtons.Length; num++)
		{
			int index2 = num;
			game_Gui.BuffsButtons[num].btn.onClick.AddListener(() =>
			{
				CloseUpgradePanel();
				audio_Manager.Upgrade();
				gameController.playerReferencesManager.upgradeManager.SetBuff(game_Gui.BuffsButtons[index2].baseBuff);
			});
		}
		game_Gui.levelUpPanel_Btn.onClick.AddListener(() =>
		{
			LevelUpPanelAnimation();
		});
		if (game_Gui.closeConnect_Btn != null)
		{
			game_Gui.closeConnect_Btn.onClick.AddListener(() =>
			{
				connectionScreen.Abort();
				CloseConnectScreen();
			});
		}
	}

	public void ResetEnergyBars()
	{
		game_Gui.maxHealthBar.value = 0f;
		game_Gui.healthRegenBar.value = 0f;
		game_Gui.bodyDamageBar.value = 0f;
		game_Gui.bulletSpeedBar.value = 0f;
		game_Gui.bulletDamageBar.value = 0f;
		game_Gui.reloadBar.value = 0f;
		game_Gui.movementSpeedBar.value = 0f;
		game_Gui.penetrationBar.value = 0f;
		game_Gui.maxHealthButton.interactable = true;
		game_Gui.healthRegenButton.interactable = true;
		game_Gui.bodyDamageButton.interactable = true;
		game_Gui.bulletSpeedButton.interactable = true;
		game_Gui.bulletDamageButton.interactable = true;
		game_Gui.reloadButton.interactable = true;
		game_Gui.movementSpeedButton.interactable = true;
		game_Gui.penetrationButton.interactable = true;
	}

	public void ResetLevelUpPanel()
	{
		stateClose = true;
		game_Gui.levelUpPanelRect.localPosition = game_Gui.TopOutPosition;
	}

	public void LevelUpPanelAnimation()
	{
		float duration = 0.5f;
		if (stateClose)
		{
			game_Gui.levelUpPanelRect.DOKill();
			game_Gui.levelUpPanelRect.DOLocalMove(game_Gui.StartPosition, duration).SetEase(Ease.OutCirc);
			stateClose = false;
		}
		else
		{
			game_Gui.levelUpPanelRect.DOKill();
			game_Gui.levelUpPanelRect.DOLocalMove(game_Gui.TopOutPosition, duration).SetEase(Ease.OutCirc);
			stateClose = true;
		}
	}

	public void OpenBuffsButtons(BuffInfo[] buffs)
	{
		int num = buffs.Length;
		OpenUpgradePanelAnimation();
		float x = game_Gui.BuffsButtons[0].btnRect.rect.size.x;
		float num2 = 10f;
		float num3 = x * (float)(num - 1) + num2 * (float)(num - 1);
		for (int i = 0; i < num; i++)
		{
			float x2 = (0f - num3) / 2f + (float)i * (x + num2);
			game_Gui.BuffsButtons[i].btn.gameObject.SetActive(value: true);
			game_Gui.BuffsButtons[i].btnRect.localPosition = new Vector3(x2, 0f, 0f);
			game_Gui.BuffsButtons[i].btnImg.sprite = buffs[i].sprite;
			game_Gui.BuffsButtons[i].btnText.text = buffs[i].title;
			game_Gui.BuffsButtons[i].baseBuff = buffs[i];
		}
	}

	public void OpenUpgradesButtons(BaseUpgrade[] upgradesList)
	{
		int num = upgradesList.Length;
		OpenUpgradePanelAnimation();
		float x = game_Gui.UpgradeButtons[0].btnRect.rect.size.x;
		float num2 = 10f;
		float num3 = x * (float)(num - 1) + num2 * (float)(num - 1);
		for (int i = 0; i < num; i++)
		{
			float x2 = (0f - num3) / 2f + (float)i * (x + num2);
			game_Gui.UpgradeButtons[i].btn.gameObject.SetActive(value: true);
			game_Gui.UpgradeButtons[i].btnRect.localPosition = new Vector3(x2, 0f, 0f);
			game_Gui.UpgradeButtons[i].btnImg.sprite = upgradesList[i].sprite;
			game_Gui.UpgradeButtons[i].btnText.text = upgradesList[i].title;
			game_Gui.UpgradeButtons[i].baseUpgrade = upgradesList[i];
		}
	}

	public void OpenUpgradePanelAnimation()
	{
		float duration = 0.5f;
		game_Gui.upgradeCanvasGroup.transform.DOKill();
		game_Gui.upgradeCanvasGroup.interactable = true;
		game_Gui.upgradeCanvasGroup.DOFade(1f, duration).SetEase(Ease.OutCirc);
		for (int i = 0; i < game_Gui.UpgradeButtons.Length; i++)
		{
			game_Gui.UpgradeButtons[i].btn.gameObject.SetActive(value: false);
		}
		for (int j = 0; j < game_Gui.BuffsButtons.Length; j++)
		{
			game_Gui.BuffsButtons[j].btn.gameObject.SetActive(value: false);
		}
	}

	public void CloseUpgradePanel()
	{
		float duration = 0.5f;
		game_Gui.upgradeCanvasGroup.transform.DOKill();
		game_Gui.upgradeCanvasGroup.interactable = false;
		game_Gui.upgradeCanvasGroup.DOFade(0f, duration).SetEase(Ease.OutCirc);
	}

	public void ResetUpgradePanel()
	{
		game_Gui.upgradeCanvasGroup.transform.DOKill();
		game_Gui.upgradeCanvasGroup.interactable = false;
		game_Gui.upgradeCanvasGroup.alpha = 0f;
	}

	public void Rate()
	{
		if (packagesManager.whichStore == App_Stores.Amazon)
		{
			Application.OpenURL(packagesManager.AmazonUrlRate);
		}
		else if (packagesManager.whichStore == App_Stores.Google)
		{
			Application.OpenURL(packagesManager.GoogleUrlRate);
		}
		else if (packagesManager.whichStore == App_Stores.IOS)
		{
			Application.OpenURL(packagesManager.IOSUrlRate);
		}
	}

	public void OpenRatePopUp(int Level)
	{
		if (Level >= game_Gui.rateLevel && PlayerPrefs_Settings.LoadShowRatePopUp())
		{
			NativeRatePopUp();
		}
	}

	public void NativeRatePopUp()
	{
		string title = "Do you Like this Game?";
		string message = "Please take a moment to rate it.\nThank you!";
		string[] buttons = new string[3] { "Rate App", "Later", "No,Thanks" };
		NPBinding.UI.ShowAlertDialogWithMultipleButtons(title, message, buttons, RatePopUpClosed);
	}

	public void MessagePopUp()
	{
		NPBinding.UI.ShowAlertDialogWithSingleButton("Not Available !", "Coming Soon !", "Ok", (string _buttonPressed) =>
		{
		});
	}

	private void RatePopUpClosed(string _buttonPressed)
	{
		switch (_buttonPressed)
		{
		case "Rate App":
			PlayerPrefs_Settings.SaveCanShowRatePopUp(status: false);
			Rate();
			break;
		case "No,Thanks":
			PlayerPrefs_Settings.SaveCanShowRatePopUp(status: false);
			break;
		case "Later":
			PlayerPrefs_Settings.SaveCanShowRatePopUp(status: false);
			break;
		}
	}

	private void UpdateRequiredPopUpClosed(string _buttonPressed)
	{
		switch (_buttonPressed)
		{
		case "Update Now":
			Rate();
			break;
		case "Later":
			break;
		}
	}

	public void OpenConnectScreen()
	{
		game_Gui.connectScreen.SetActive(value: true);
	}

	public void CloseConnectScreen()
	{
		game_Gui.connectScreen.SetActive(value: false);
	}

	public void UpdateRequiredPopUp()
	{
		NPBinding.UI.ShowAlertDialogWithMultipleButtons("Update found!", "You need to update the app first!", new string[2] { "Update Now", "Later" }, UpdateRequiredPopUpClosed);
	}

	public void ServerDownPopUp()
	{
		NPBinding.UI.ShowAlertDialogWithSingleButton("Server is down", "The server is down for maintenance.\nPlease try again later.", "OK", (string _buttonPressed) =>
		{
		});
	}

	public void UnknownErrorPopUp()
	{
		NPBinding.UI.ShowAlertDialogWithSingleButton("Unknown error", "Please check your internet connection or try again later.", "OK", (string _buttonPressed) =>
		{
		});
	}

	public void WrongDataPopUp()
	{
		NPBinding.UI.ShowAlertDialogWithSingleButton("Wrong data", "Username and password don't match, try again.", "OK", (string _buttonPressed) =>
		{
		});
	}

	public void CustomPopUp(string title, string message)
	{
		NPBinding.UI.ShowAlertDialogWithSingleButton(title, message, "OK", (string _buttonPressed) =>
		{
		});
	}
}

using System.Collections;
using System.Collections.Generic;
using DG.Tweening;
using TMPro;
using UnityEngine;
using UnityEngine.SceneManagement;
using UnityEngine.UI;

public class Ui_Manager : MonoBehaviour
{
	private enum ShopSelected
	{
		Classic = 0,
		Legendary = 1,
		Hats = 2
	}

	[Header("Store Stuff")]
	public ALManager alManager;

	public InAppManager inAppManager;

	[Header("References")]
	public GameValues_Manager gameValues_Manager;

	public GameUi_Manager gameUi_Manager;

	public GameController gameController;

	public PlayerPrefs_Players playerPrefs_Players;

	public PackagesManager packagesManager;

	public Audio_Manager audio_Manager;

	public SmoothCameraFollow smoothCameraFollow;

	[Header("Nikos References")]
	public ConnectionScreen connectionScreen;

	public ShareManager shareManager;

	[Header("Main Guis")]
	public Main_Gui main_Gui;

	public Settings_Gui settings_Gui;

	public AIDifficulty_Gui aiDifficulty_Gui;

	public InApp_Gui inApp_Gui;

	public ShopSelect_Gui shopSelect_Gui;

	public Shop_Gui shop_Gui;

	public ShopUnlock_Gui shopUnlock_Gui;

	public UpgradeStats_Gui upgradeStas_Gui;

	public GameOver_Gui gameOver_Gui;

	public Tutorial_Gui tutorial_Gui;

	public Animation_Gui animation_Gui;

	public Loading_Gui loading_Gui;

	public PopUpVideo_Gui popUpVideo_Gui;

	[Header("Values")]
	public bool GetConsumables;

	public bool PlayOffline;

	private Chartboost_Manager chartboost_Manager;

	private UnityAds_Manager unityAds_Manager;

	private Admob_Manager admob_Manager;

	private List<GameObject> UnLockedImagesClassic = new List<GameObject>();

	private List<GameObject> UnLockedImagesLegendary = new List<GameObject>();

	private List<GameObject> UnLockedImagesHats = new List<GameObject>();

	private int popUpVideoCnt;

	private int roundsCounter = 2;

	private int roundsAds = 2;

	private float lastTimeInterstitial;

	private float timeBetweenInterstitial = 300f;

	private WaitForSeconds delay = new WaitForSeconds(1f);

	private WhichGuiIsOpen whichGuiIsOpen { get; set; }

	public LastPressed_AdButton Last_AdButton { get; set; }

	private void Awake()
	{
		SetWhichGuiIsOpen(WhichGuiIsOpen.CanQuit);
		DOTween.SetTweensCapacity(4000, 4000);
		if (PlayerPrefs_Saves.LoadRunOnlyOnce())
		{
			InitRegion();
			PlayerPrefs_Saves.SaveRunOnlyOnce(status: false);
		}
		if (PlayerPrefs_Saves.LoadPlayer_Name() != string.Empty)
		{
			main_Gui.playerNameInput.text = PlayerPrefs_Saves.LoadPlayer_Name();
		}
		if (GameObject.FindWithTag("ALManager") != null)
		{
			alManager = GameObject.FindWithTag("ALManager").GetComponent<ALManager>();
		}
		if (GameObject.FindWithTag("ChartBoost_Manager") != null)
		{
			chartboost_Manager = GameObject.FindWithTag("ChartBoost_Manager").GetComponent<Chartboost_Manager>();
		}
		if (GameObject.FindWithTag("UnityAds_Manager") != null)
		{
			unityAds_Manager = GameObject.FindWithTag("UnityAds_Manager").GetComponent<UnityAds_Manager>();
		}
		if (GameObject.FindWithTag("Admob_Manager") != null)
		{
			admob_Manager = GameObject.FindWithTag("Admob_Manager").GetComponent<Admob_Manager>();
		}
	}

	private void Start()
	{
		SetSelectedBody();
		InitToggles();
		CanvasInitialize();
		Loading();
		SetStateRestoreBtn();
		if (PlayerPrefs_Saves.LoadAreStatsMaxed())
		{
			SetUpgradeValues();
		}
		if (!PlayerPrefs_Saves.LoadLockedPlayers())
		{
			UnlockAllPlayers(playSound: false);
		}
		if (!PlayerPrefs_Saves.LoadLockedClassicPlayers())
		{
			UnlockAllPlayersClassic(playSound: false);
		}
		if (!PlayerPrefs_Saves.LoadLockedLegendaryPlayers())
		{
			UnlockAllPlayersLegendary(playSound: false);
		}
		if (!PlayerPrefs_Saves.LoadLockedHatsPlayers())
		{
			UnlockAllPlayersHats(playSound: false);
		}
	}

	private void OnEnable()
	{
		Chartboost_Manager.rewardedEvent += RewardedCompleted;
		UnityAds_Manager.rewardedEvent += RewardedCompleted;
	}

	private void OnDisable()
	{
		Chartboost_Manager.rewardedEvent -= RewardedCompleted;
		UnityAds_Manager.rewardedEvent -= RewardedCompleted;
	}

	private void Update()
	{
		if (Input.GetKeyDown(KeyCode.Escape))
		{
			Android_BackButton();
		}
	}

	private void SetConsumablesTexts()
	{
		shop_Gui.consumables_Txt.text = string.Empty + PlayerPrefs_Saves.LoadConsumables();
		upgradeStas_Gui.consumables_Txt.text = string.Empty + PlayerPrefs_Saves.LoadConsumables();
	}

	private void CanvasInitialize()
	{
		main_Gui.play_Btn.onClick.AddListener(() =>
		{
			CustomEventsManager.Send_PlayOffline();
			Resets();
			CheckCanPlay();
			audio_Manager.MenuClick();
		});
		main_Gui.playMultiPlayer.onClick.AddListener(() =>
		{
			CustomEventsManager.Send_PlayOnline();
			PlayMultiPlayer();
			audio_Manager.MenuClick();
		});
		main_Gui.settings_Btn.onClick.AddListener(() =>
		{
			OpenSettings();
			audio_Manager.MenuClick();
		});
		main_Gui.shop_Btn.onClick.AddListener(() =>
		{
			OpenShopSelect();
			audio_Manager.MenuClick();
		});
		main_Gui.upgradeStats_Btn.onClick.AddListener(() =>
		{
			OpenUpgradeStats();
			audio_Manager.MenuClick();
		});
		main_Gui.tutorial_Btn.onClick.AddListener(() =>
		{
			OpenTutorial();
			audio_Manager.MenuClick();
		});
		main_Gui.leaderboard_Btn.onClick.AddListener(() =>
		{
			LeaderBoards();
			audio_Manager.MenuClick();
		});
		main_Gui.inAppGui_Btn.onClick.AddListener(() =>
		{
			OpenInAppGui();
			audio_Manager.MenuClick();
		});
		main_Gui.promotion_Btn.onClick.AddListener(() =>
		{
			chartboost_Manager.ManageInterstitial_Promotion();
			audio_Manager.MenuClick();
		});
		SetUpRegionImage();
		settings_Gui.nextRegion_Btn.onClick.AddListener(() =>
		{
			ChangeRegion();
			audio_Manager.MenuClick();
		});
		settings_Gui.previousRegion_Btn.onClick.AddListener(() =>
		{
			ChangeRegion();
			audio_Manager.MenuClick();
		});
		SetUpDifficultyImage();
		settings_Gui.nextDifficulty_Btn.onClick.AddListener(() =>
		{
			NextDifficulty();
			audio_Manager.MenuClick();
		});
		settings_Gui.previousDifficulty_Btn.onClick.AddListener(() =>
		{
			PreviousDifficulty();
			audio_Manager.MenuClick();
		});
		settings_Gui.back_Btn.onClick.AddListener(() =>
		{
			CloseSettings();
			audio_Manager.MenuClick();
		});
		settings_Gui.music_Toggle.onValueChanged.AddListener((bool status) =>
		{
			HandleMusic(status);
			audio_Manager.MenuClick();
		});
		settings_Gui.sound_Toggle.onValueChanged.AddListener((bool status) =>
		{
			HandleSound(status);
			audio_Manager.MenuClick();
		});
		aiDifficulty_Gui.nextDifficulty_Btn.onClick.AddListener(() =>
		{
			NextDifficulty();
			audio_Manager.MenuClick();
		});
		aiDifficulty_Gui.previousDifficulty_Btn.onClick.AddListener(() =>
		{
			PreviousDifficulty();
			audio_Manager.MenuClick();
		});
		aiDifficulty_Gui.ok_Btn.onClick.AddListener(() =>
		{
			CloseAIDifficulty();
			audio_Manager.MenuClick();
		});
		inApp_Gui.unlockAll_Btn.onClick.AddListener(() =>
		{
			PurchasePlayers();
			audio_Manager.MenuClick();
		});
		inApp_Gui.unlockClassic.onClick.AddListener(() =>
		{
			PurchasePlayersClassic();
			audio_Manager.MenuClick();
		});
		inApp_Gui.unlockLegendary.onClick.AddListener(() =>
		{
			PurchasePlayersLegendary();
			audio_Manager.MenuClick();
		});
		inApp_Gui.unlockHats.onClick.AddListener(() =>
		{
			PurchasePlayersHats();
			audio_Manager.MenuClick();
		});
		inApp_Gui.noAds_Btn.onClick.AddListener(() =>
		{
			PurchaseNoAds();
			audio_Manager.MenuClick();
		});
		inApp_Gui.packGemsLow.onClick.AddListener(() =>
		{
			PurchasePackGemsLow();
			audio_Manager.MenuClick();
		});
		inApp_Gui.packGemsMid.onClick.AddListener(() =>
		{
			PurchasePackGemsMid();
			audio_Manager.MenuClick();
		});
		inApp_Gui.packGemsHigh.onClick.AddListener(() =>
		{
			PurchasePackGemsHigh();
			audio_Manager.MenuClick();
		});
		inApp_Gui.maxStats_Btn.onClick.AddListener(() =>
		{
			PurchaseMaxStats();
			audio_Manager.MenuClick();
		});
		inApp_Gui.skip_Btn.onClick.AddListener(() =>
		{
			CloseInAppGui();
			audio_Manager.MenuClick();
		});
		shopSelect_Gui.back_Btn.onClick.AddListener(() =>
		{
			CloseShopSelect();
			audio_Manager.MenuClick();
		});
		shopSelect_Gui.shopClassic_Btn.onClick.AddListener(() =>
		{
			SetSelectedShop(ShopSelected.Classic);
			SetPercentTexts();
			audio_Manager.MenuClick();
		});
		shopSelect_Gui.shopLegendary_Btn.onClick.AddListener(() =>
		{
			SetSelectedShop(ShopSelected.Legendary);
			SetPercentTexts();
			audio_Manager.MenuClick();
		});
		shopSelect_Gui.shopHats_Btn.onClick.AddListener(() =>
		{
			SetSelectedShop(ShopSelected.Hats);
			SetPercentTexts();
			audio_Manager.MenuClick();
		});
		shopSelect_Gui.percentClassic_Btn.onClick.AddListener(() =>
		{
			SetSelectedShop(ShopSelected.Classic);
			audio_Manager.MenuClick();
		});
		shopSelect_Gui.percentLegendary_Btn.onClick.AddListener(() =>
		{
			SetSelectedShop(ShopSelected.Legendary);
			audio_Manager.MenuClick();
		});
		shopSelect_Gui.percentHats_Btn.onClick.AddListener(() =>
		{
			SetSelectedShop(ShopSelected.Hats);
			audio_Manager.MenuClick();
		});
		shopSelect_Gui.unlockAll_Btn.onClick.AddListener(() =>
		{
			PurchasePlayers();
			SetPercentTexts();
			audio_Manager.MenuClick();
		});
		shopSelect_Gui.restorePurchases_Btn.onClick.AddListener(() =>
		{
			RestorePurchases();
			audio_Manager.MenuClick();
		});
		shop_Gui.InitializeButtonsValues();
		shop_Gui.CloseDefault_Items();
		ShopClassic_Initialize();
		ShopLegendary_Initialize();
		ShopHats_Initialize();
		shop_Gui.back_Btn.onClick.AddListener(() =>
		{
			CloseShop();
			audio_Manager.MenuClick();
		});
		shop_Gui.unlockClassic.onClick.AddListener(() =>
		{
			PurchasePlayersClassic();
			audio_Manager.MenuClick();
		});
		shop_Gui.unlockLegendary.onClick.AddListener(() =>
		{
			PurchasePlayersLegendary();
			audio_Manager.MenuClick();
		});
		shop_Gui.unlockHats.onClick.AddListener(() =>
		{
			PurchasePlayersHats();
			audio_Manager.MenuClick();
		});
		shopUnlock_Gui.ok_Btn.onClick.AddListener(() =>
		{
			CloseShopAfterUnlock();
			audio_Manager.MenuClick();
		});
		upgradeStas_Gui.HealthValues.InitValues();
		upgradeStas_Gui.HealValues.InitValues();
		upgradeStas_Gui.SpeedValues.InitValues();
		upgradeStas_Gui.DamageValues.InitValues();
		upgradeStas_Gui.BodyDamageValues.InitValues();
		upgradeStas_Gui.AttackSpeedValues.InitValues();
		upgradeStas_Gui.BulletSpeedValues.InitValues();
		upgradeStas_Gui.BulletPenetrationValues.InitValues();
		upgradeStas_Gui.HealthValues.upgrade_Btn.onClick.AddListener(() =>
		{
			UpgradeHealthStat(upgradeStas_Gui.HealthValues.upgrade_Btn.GetComponent<Image>());
			audio_Manager.MenuClick();
		});
		upgradeStas_Gui.HealValues.upgrade_Btn.onClick.AddListener(() =>
		{
			UpgradeHealStat(upgradeStas_Gui.HealValues.upgrade_Btn.GetComponent<Image>());
			audio_Manager.MenuClick();
		});
		upgradeStas_Gui.SpeedValues.upgrade_Btn.onClick.AddListener(() =>
		{
			UpgradeSpeedStat(upgradeStas_Gui.SpeedValues.upgrade_Btn.GetComponent<Image>());
			audio_Manager.MenuClick();
		});
		upgradeStas_Gui.BodyDamageValues.upgrade_Btn.onClick.AddListener(() =>
		{
			UpgradeBodyDamageStat(upgradeStas_Gui.BodyDamageValues.upgrade_Btn.GetComponent<Image>());
			audio_Manager.MenuClick();
		});
		upgradeStas_Gui.DamageValues.upgrade_Btn.onClick.AddListener(() =>
		{
			UpgradeDamageStat(upgradeStas_Gui.DamageValues.upgrade_Btn.GetComponent<Image>());
			audio_Manager.MenuClick();
		});
		upgradeStas_Gui.AttackSpeedValues.upgrade_Btn.onClick.AddListener(() =>
		{
			UpgradeAttackSpeedStat(upgradeStas_Gui.AttackSpeedValues.upgrade_Btn.GetComponent<Image>());
			audio_Manager.MenuClick();
		});
		upgradeStas_Gui.BulletSpeedValues.upgrade_Btn.onClick.AddListener(() =>
		{
			UpgradeBulletSpeedStat(upgradeStas_Gui.BulletSpeedValues.upgrade_Btn.GetComponent<Image>());
			audio_Manager.MenuClick();
		});
		upgradeStas_Gui.BulletPenetrationValues.upgrade_Btn.onClick.AddListener(() =>
		{
			UpgradeBulletPenetrationStat(upgradeStas_Gui.BulletPenetrationValues.upgrade_Btn.GetComponent<Image>());
			audio_Manager.MenuClick();
		});
		upgradeStas_Gui.maxStats_Btn.onClick.AddListener(() =>
		{
			PurchaseMaxStats();
			audio_Manager.MenuClick();
		});
		upgradeStas_Gui.back_Btn.onClick.AddListener(() =>
		{
			CloseUpgradeStats();
			audio_Manager.MenuClick();
		});
		gameOver_Gui.restart_Btn.onClick.AddListener(() =>
		{
			gameUi_Manager.ResetUpgradePanel();
			gameUi_Manager.ResetEnergyBars();
			gameUi_Manager.ResetLevelUpPanel();
			Restart();
			audio_Manager.MenuClick();
		});
		gameOver_Gui.menu_Btn.onClick.AddListener(() =>
		{
			Menu();
			audio_Manager.MenuClick();
		});
		gameOver_Gui.rate_Btn.onClick.AddListener(() =>
		{
			CustomEventsManager.Send_RateGameOverButton(isMulti: false);
			gameUi_Manager.Rate();
			audio_Manager.MenuClick();
		});
		gameOver_Gui.share_Btn.onClick.AddListener(() =>
		{
			CustomEventsManager.Send_ShareGameOverButton(isMulti: false);
			shareManager.Share(gameUi_Manager.Score);
			audio_Manager.MenuClick();
		});
		gameOver_Gui.revive_Btn.onClick.AddListener(() =>
		{
			Last_AdButton = LastPressed_AdButton.Revive;
			AdLogic();
			audio_Manager.MenuClick();
		});
		gameOver_Gui.consumables_Btn.onClick.AddListener(() =>
		{
			Last_AdButton = LastPressed_AdButton.EarnConsumable;
			AdLogic();
			audio_Manager.MenuClick();
		});
		tutorial_Gui.InitializeUpgradeButtons();
		tutorial_Gui.controls_Toggle.onValueChanged.AddListener((bool status) =>
		{
			ControlPanel(status);
			audio_Manager.MenuClick();
		});
		tutorial_Gui.upgrades_Toggle.onValueChanged.AddListener((bool status) =>
		{
			UpgradesPanel(status);
			audio_Manager.MenuClick();
		});
		tutorial_Gui.buffs_Toggle.onValueChanged.AddListener((bool status) =>
		{
			BuffsPanel(status);
			audio_Manager.MenuClick();
		});
		tutorial_Gui.UpgradeButtonParent.btn.onClick.AddListener(() =>
		{
			PreviousUpgradeClicked();
			audio_Manager.MenuClick();
		});
		tutorial_Gui.previousUpgrade_Btn.onClick.AddListener(() =>
		{
			PreviousUpgradeClicked();
			audio_Manager.MenuClick();
		});
		tutorial_Gui.skip_Btn.onClick.AddListener(() =>
		{
			CloseTutorial();
			audio_Manager.MenuClick();
		});
		TargetTogglesGOs();
		SetTutorialUpgradesUI(gameController.tutorialUpgrade);
	}

	public void RestorePurchases()
	{
		if (packagesManager.whichStore == App_Stores.IOS)
		{
			inAppManager.RestorePurchases();
		}
	}

	public void SetStateRestoreBtn()
	{
		if (packagesManager.whichStore == App_Stores.IOS)
		{
			shopSelect_Gui.restorePurchases_Btn.gameObject.SetActive(value: true);
		}
		else
		{
			shopSelect_Gui.restorePurchases_Btn.gameObject.SetActive(value: false);
		}
	}

	public void UnlockMaxStats()
	{
		PlayerPrefs_Saves.SaveAreStatsMaxed(status: true);
		PlayerPrefs.Save();
		SetUpgradeValues();
	}

	public void UnlockNoAds()
	{
		PlayerPrefs_Saves.SaveCanShowAds(status: false);
		PlayerPrefs.Save();
	}

	public void UnlockAllPlayers(bool playSound)
	{
		for (int i = 0; i < UnLockedImagesClassic.Count; i++)
		{
			UnLockedImagesClassic[i].SetActive(value: false);
		}
		for (int j = 0; j < playerPrefs_Players.Players_SetUp.Length; j++)
		{
			playerPrefs_Players.Players_SetUp[j].status = "unlocked";
		}
		for (int k = 0; k < UnLockedImagesLegendary.Count; k++)
		{
			UnLockedImagesLegendary[k].SetActive(value: false);
		}
		for (int l = 0; l < playerPrefs_Players.PlayersLegendary_SetUp.Length; l++)
		{
			playerPrefs_Players.PlayersLegendary_SetUp[l].status = "unlocked";
		}
		for (int m = 0; m < UnLockedImagesHats.Count; m++)
		{
			UnLockedImagesHats[m].SetActive(value: false);
		}
		for (int n = 0; n < playerPrefs_Players.PlayersHats_SetUp.Length; n++)
		{
			playerPrefs_Players.PlayersHats_SetUp[n].status = "unlocked";
		}
		PlayerPrefs_Saves.SaveLockedPlayers(status: false);
		PlayerPrefs.Save();
		if (playSound)
		{
			audio_Manager.PlayerBuy();
		}
	}

	public void UnlockAllPlayersClassic(bool playSound)
	{
		for (int i = 0; i < UnLockedImagesClassic.Count; i++)
		{
			UnLockedImagesClassic[i].SetActive(value: false);
		}
		for (int j = 0; j < playerPrefs_Players.Players_SetUp.Length; j++)
		{
			playerPrefs_Players.Players_SetUp[j].status = "unlocked";
		}
		PlayerPrefs_Saves.SaveLockedClassicPlayers(status: false);
		PlayerPrefs.Save();
		if (playSound)
		{
			audio_Manager.PlayerBuy();
		}
	}

	public void UnlockAllPlayersLegendary(bool playSound)
	{
		for (int i = 0; i < UnLockedImagesLegendary.Count; i++)
		{
			UnLockedImagesLegendary[i].SetActive(value: false);
		}
		for (int j = 0; j < playerPrefs_Players.PlayersLegendary_SetUp.Length; j++)
		{
			playerPrefs_Players.PlayersLegendary_SetUp[j].status = "unlocked";
		}
		PlayerPrefs_Saves.SaveLockedLegendaryPlayers(status: false);
		PlayerPrefs.Save();
		if (playSound)
		{
			audio_Manager.PlayerBuy();
		}
	}

	public void UnlockAllPlayersHats(bool playSound)
	{
		for (int i = 0; i < UnLockedImagesHats.Count; i++)
		{
			UnLockedImagesHats[i].SetActive(value: false);
		}
		for (int j = 0; j < playerPrefs_Players.PlayersHats_SetUp.Length; j++)
		{
			playerPrefs_Players.PlayersHats_SetUp[j].status = "unlocked";
		}
		PlayerPrefs_Saves.SaveLockedHatsPlayers(status: false);
		PlayerPrefs.Save();
		if (playSound)
		{
			audio_Manager.PlayerBuy();
		}
	}

	public void PurchaseMaxStats()
	{
		if (packagesManager.whichStore == App_Stores.Google || packagesManager.whichStore == App_Stores.IOS)
		{
			inAppManager.PurchaseMaxStats();
		}
		else
		{
			gameUi_Manager.MessagePopUp();
		}
	}

	public void PurchaseNoAds()
	{
		if (packagesManager.whichStore == App_Stores.Google || packagesManager.whichStore == App_Stores.IOS)
		{
			inAppManager.PurchaseNoAds();
		}
		else
		{
			gameUi_Manager.MessagePopUp();
		}
	}

	public void PurchasePlayers()
	{
		if (packagesManager.whichStore == App_Stores.Google || packagesManager.whichStore == App_Stores.IOS)
		{
			inAppManager.PurchaseAllPlayers();
		}
		else
		{
			gameUi_Manager.MessagePopUp();
		}
	}

	public void PurchasePlayersClassic()
	{
		if (packagesManager.whichStore == App_Stores.Google || packagesManager.whichStore == App_Stores.IOS)
		{
			inAppManager.PurchaseAllPlayers_Classic();
		}
		else
		{
			gameUi_Manager.MessagePopUp();
		}
	}

	public void PurchasePlayersLegendary()
	{
		if (packagesManager.whichStore == App_Stores.Google || packagesManager.whichStore == App_Stores.IOS)
		{
			inAppManager.PurchaseAllPlayers_Models();
		}
		else
		{
			gameUi_Manager.MessagePopUp();
		}
	}

	public void PurchasePlayersHats()
	{
		if (packagesManager.whichStore == App_Stores.Google || packagesManager.whichStore == App_Stores.IOS)
		{
			inAppManager.PurchaseAllPlayers_Hats();
		}
		else
		{
			gameUi_Manager.MessagePopUp();
		}
	}

	public void PurchasePackGemsLow()
	{
		if (packagesManager.whichStore == App_Stores.Google || packagesManager.whichStore == App_Stores.IOS)
		{
			inAppManager.PurchaseGemPack_1200();
		}
		else
		{
			gameUi_Manager.MessagePopUp();
		}
	}

	public void PurchasePackGemsMid()
	{
		if (packagesManager.whichStore == App_Stores.Google || packagesManager.whichStore == App_Stores.IOS)
		{
			inAppManager.PurchaseGemPack_3000();
		}
		else
		{
			gameUi_Manager.MessagePopUp();
		}
	}

	public void PurchasePackGemsHigh()
	{
		if (packagesManager.whichStore == App_Stores.Google || packagesManager.whichStore == App_Stores.IOS)
		{
			inAppManager.PurchaseGemPack_8000();
		}
		else
		{
			gameUi_Manager.MessagePopUp();
		}
	}

	public void ResetMaxStats()
	{
		PlayerPrefs_Saves.SaveAreStatsMaxed(status: false);
		PlayerPrefs.Save();
	}

	public void ResetNoAds()
	{
		PlayerPrefs_Saves.SaveCanShowAds(status: true);
		PlayerPrefs.Save();
	}

	public void ResetAllPlayers()
	{
		playerPrefs_Players.ResetPlayersSave();
		PlayerPrefs_Saves.SaveLockedPlayers(status: true);
		PlayerPrefs.Save();
	}

	public void ResetAllPlayersClassic()
	{
		playerPrefs_Players.ResetPlayersSave();
		PlayerPrefs_Saves.SaveLockedClassicPlayers(status: true);
		PlayerPrefs.Save();
	}

	public void ResetAllPlayersLegendary()
	{
		playerPrefs_Players.ResetPlayersSave();
		PlayerPrefs_Saves.SaveLockedLegendaryPlayers(status: true);
		PlayerPrefs.Save();
	}

	public void ResetAllPlayersHats()
	{
		playerPrefs_Players.ResetPlayersSave();
		PlayerPrefs_Saves.SaveLockedHatsPlayers(status: true);
		PlayerPrefs.Save();
	}

	private void Resets()
	{
		gameUi_Manager.ResetUpgradePanel();
		gameUi_Manager.ResetEnergyBars();
		gameUi_Manager.ResetLevelUpPanel();
	}

	private void CheckCanPlay()
	{
		Play();
		CloseMainMenu();
	}

	private void Play()
	{
		main_Gui.thisCanvasGroup.interactable = false;
		SetPlayerName();
		SpawnPlayer();
	}

	private void PlayMultiPlayer()
	{
		if (PlayOffline)
		{
			SceneManager.LoadScene("MultiplayerScene");
		}
		else
		{
			connectionScreen.Connect();
		}
	}

	private void SetPlayerName()
	{
		string text = main_Gui.titleText.text;
		if (!main_Gui.playerNameInput.text.TrimEnd().Equals(string.Empty))
		{
			text = main_Gui.playerNameInput.text;
			PlayerPrefs_Saves.SavePlayer_Name(text);
			PlayerPrefs.Save();
		}
		gameUi_Manager.game_Gui.playerNameText.text = text;
		gameController.playerReferencesManager.playerMovement.displayName = text;
	}

	private void SpawnPlayer()
	{
		bool flag = false;
		while (!flag)
		{
			flag = gameValues_Manager.SetPlayer(gameController.player.gameObject);
		}
		smoothCameraFollow.SetPlayer(gameController.player);
		gameController.player.gameObject.SetActive(value: true);
		gameController.playerReferencesManager.playerMovement.InitializeValues();
	}

	private void CloseMainMenu()
	{
		StopCoroutine("CloseMainMenu_CR");
		StartCoroutine("CloseMainMenu_CR");
	}

	private IEnumerator CloseMainMenu_CR()
	{
		float t = 0f;
		float lerpDuration = 0.4f;
		while (t < 1f)
		{
			t += Time.deltaTime / lerpDuration;
			main_Gui.thisCanvasGroup.alpha = Mathf.Lerp(1f, 0f, t);
			yield return null;
		}
		main_Gui.thisPanel.SetActive(value: false);
		main_Gui.thisCanvasGroup.interactable = true;
		main_Gui.thisCanvasGroup.alpha = 1f;
		gameUi_Manager.game_Gui.thisPanel.SetActive(value: true);
		gameUi_Manager.game_Gui.thisCanvasGroup.interactable = true;
		gameUi_Manager.game_Gui.thisCanvasGroup.alpha = 0f;
		t = 0f;
		lerpDuration = 0.4f;
		while (t < 1f)
		{
			t += Time.deltaTime / lerpDuration;
			gameUi_Manager.game_Gui.thisCanvasGroup.alpha = Mathf.Lerp(0f, 1f, t);
			yield return null;
		}
	}

	public void Achievements()
	{
		alManager.ShowAchievements();
	}

	public void LeaderBoards()
	{
		alManager.ShowLeaderboards();
	}

	private void InitRegion()
	{
		if (packagesManager.whichStore == App_Stores.IOS || packagesManager.whichStore == App_Stores.Amazon)
		{
			connectionScreen.region = ServerRegion.USA;
			settings_Gui.regionImage.sprite = settings_Gui.usa;
			PlayerPrefs_Saves.SaveServerRegion("USA");
		}
		else if (packagesManager.whichStore == App_Stores.Google)
		{
			connectionScreen.region = ServerRegion.EU;
			settings_Gui.regionImage.sprite = settings_Gui.eu;
			PlayerPrefs_Saves.SaveServerRegion("EU");
		}
	}

	private void ChangeRegion()
	{
		switch (connectionScreen.region)
		{
		case ServerRegion.EU:
			connectionScreen.region = ServerRegion.USA;
			settings_Gui.regionImage.sprite = settings_Gui.usa;
			PlayerPrefs_Saves.SaveServerRegion("USA");
			break;
		case ServerRegion.USA:
			connectionScreen.region = ServerRegion.EU;
			settings_Gui.regionImage.sprite = settings_Gui.eu;
			PlayerPrefs_Saves.SaveServerRegion("EU");
			break;
		}
	}

	private void SetUpRegionImage()
	{
		ServerRegion serverRegion = ReturnServerRegion();
		connectionScreen.region = serverRegion;
		switch (serverRegion)
		{
		case ServerRegion.USA:
			settings_Gui.regionImage.sprite = settings_Gui.usa;
			break;
		case ServerRegion.EU:
			settings_Gui.regionImage.sprite = settings_Gui.eu;
			break;
		}
	}

	private ServerRegion ReturnServerRegion()
	{
		string text = PlayerPrefs_Saves.LoadServerRegion();
		if (text == "USA")
		{
			return ServerRegion.USA;
		}
		return ServerRegion.EU;
	}

	private void SetUpDifficultyImage()
	{
		if (gameController.ReturnDifficultyUI() == Difficutly.BEGINNER)
		{
			settings_Gui.difficultyImage.sprite = settings_Gui.beginner;
			aiDifficulty_Gui.difficultyImage.sprite = settings_Gui.beginner;
		}
		else if (gameController.ReturnDifficultyUI() == Difficutly.INTERMEDIATE)
		{
			settings_Gui.difficultyImage.sprite = settings_Gui.intermediate;
			aiDifficulty_Gui.difficultyImage.sprite = settings_Gui.intermediate;
		}
		else
		{
			settings_Gui.difficultyImage.sprite = settings_Gui.ranked;
			aiDifficulty_Gui.difficultyImage.sprite = settings_Gui.ranked;
		}
	}

	private void NextDifficulty()
	{
		if (gameController.ReturnDifficultyUI() == Difficutly.BEGINNER)
		{
			gameController.SetDifficultyUI(Difficutly.INTERMEDIATE);
			settings_Gui.difficultyImage.sprite = settings_Gui.intermediate;
			aiDifficulty_Gui.difficultyImage.sprite = settings_Gui.intermediate;
		}
		else if (gameController.ReturnDifficultyUI() == Difficutly.INTERMEDIATE)
		{
			gameController.SetDifficultyUI(Difficutly.RANKED);
			settings_Gui.difficultyImage.sprite = settings_Gui.ranked;
			aiDifficulty_Gui.difficultyImage.sprite = settings_Gui.ranked;
		}
		else
		{
			gameController.SetDifficultyUI(Difficutly.BEGINNER);
			settings_Gui.difficultyImage.sprite = settings_Gui.beginner;
			aiDifficulty_Gui.difficultyImage.sprite = settings_Gui.beginner;
		}
	}

	private void PreviousDifficulty()
	{
		if (gameController.ReturnDifficultyUI() == Difficutly.INTERMEDIATE)
		{
			gameController.SetDifficultyUI(Difficutly.BEGINNER);
			settings_Gui.difficultyImage.sprite = settings_Gui.beginner;
			aiDifficulty_Gui.difficultyImage.sprite = settings_Gui.beginner;
		}
		else if (gameController.ReturnDifficultyUI() == Difficutly.RANKED)
		{
			gameController.SetDifficultyUI(Difficutly.INTERMEDIATE);
			settings_Gui.difficultyImage.sprite = settings_Gui.intermediate;
			aiDifficulty_Gui.difficultyImage.sprite = settings_Gui.intermediate;
		}
		else
		{
			gameController.SetDifficultyUI(Difficutly.RANKED);
			settings_Gui.difficultyImage.sprite = settings_Gui.ranked;
			aiDifficulty_Gui.difficultyImage.sprite = settings_Gui.ranked;
		}
	}

	private void InitToggles()
	{
		if (PlayerPrefs_Settings.LoadSoundSetUp())
		{
			settings_Gui.sound_Toggle.isOn = true;
			settings_Gui.sound_Toggle.GetComponent<Image>().sprite = settings_Gui.soundIsOn;
		}
		else
		{
			settings_Gui.sound_Toggle.isOn = false;
			settings_Gui.sound_Toggle.GetComponent<Image>().sprite = settings_Gui.soundIsOff;
		}
		if (PlayerPrefs_Settings.LoadMusicSetUp())
		{
			settings_Gui.music_Toggle.isOn = true;
			settings_Gui.music_Toggle.GetComponent<Image>().sprite = settings_Gui.musicIsOn;
		}
		else
		{
			settings_Gui.music_Toggle.isOn = false;
			settings_Gui.music_Toggle.GetComponent<Image>().sprite = settings_Gui.musicIsOff;
		}
	}

	private void HandleMusic(bool status)
	{
		if (status)
		{
			audio_Manager.SetBackGroundMusicVolume(audio_Manager.backgroundMusicVolume);
			settings_Gui.music_Toggle.GetComponent<Image>().sprite = settings_Gui.musicIsOn;
			PlayerPrefs_Settings.SaveMusicSetUp(status: true);
		}
		else
		{
			audio_Manager.SetBackGroundMusicVolume(0f);
			settings_Gui.music_Toggle.GetComponent<Image>().sprite = settings_Gui.musicIsOff;
			PlayerPrefs_Settings.SaveMusicSetUp(status: false);
		}
	}

	private void HandleSound(bool status)
	{
		if (status)
		{
			audio_Manager.SetAudioListernerVolume(1f);
			settings_Gui.sound_Toggle.GetComponent<Image>().sprite = settings_Gui.soundIsOn;
			PlayerPrefs_Settings.SaveSoundSetUp(status: true);
		}
		else
		{
			audio_Manager.SetAudioListernerVolume(0f);
			settings_Gui.sound_Toggle.GetComponent<Image>().sprite = settings_Gui.soundIsOff;
			PlayerPrefs_Settings.SaveSoundSetUp(status: false);
		}
	}

	private void OpenSettings()
	{
		StopCoroutine("OpenSettings_CR");
		StartCoroutine("OpenSettings_CR");
	}

	private void CloseSettings()
	{
		StopCoroutine("CloseSettings_CR");
		StartCoroutine("CloseSettings_CR");
	}

	private IEnumerator OpenSettings_CR()
	{
		SetWhichGuiIsOpen(WhichGuiIsOpen.Between);
		animation_Gui.thisPanel.SetActive(value: true);
		animation_Gui.thisCanvasGroup.alpha = 0f;
		float t = 0f;
		float lerpDuration = 0.25f;
		while (t < 1f)
		{
			t += Time.deltaTime / lerpDuration;
			animation_Gui.thisCanvasGroup.alpha = Mathf.Lerp(0f, 1f, t);
			yield return null;
		}
		main_Gui.thisPanel.SetActive(value: false);
		settings_Gui.thisPanel.SetActive(value: true);
		t = 0f;
		while (t < 1f)
		{
			t += Time.deltaTime / lerpDuration;
			animation_Gui.thisCanvasGroup.alpha = Mathf.Lerp(1f, 0f, t);
			yield return null;
		}
		animation_Gui.thisPanel.SetActive(value: false);
		SetWhichGuiIsOpen(WhichGuiIsOpen.Settings_Gui);
	}

	private IEnumerator CloseSettings_CR()
	{
		SetWhichGuiIsOpen(WhichGuiIsOpen.Between);
		animation_Gui.thisPanel.SetActive(value: true);
		animation_Gui.thisCanvasGroup.alpha = 0f;
		float t = 0f;
		float lerpDuration = 0.25f;
		while (t < 1f)
		{
			t += Time.deltaTime / lerpDuration;
			animation_Gui.thisCanvasGroup.alpha = Mathf.Lerp(0f, 1f, t);
			yield return null;
		}
		main_Gui.thisPanel.SetActive(value: true);
		settings_Gui.thisPanel.SetActive(value: false);
		t = 0f;
		while (t < 1f)
		{
			t += Time.deltaTime / lerpDuration;
			animation_Gui.thisCanvasGroup.alpha = Mathf.Lerp(1f, 0f, t);
			yield return null;
		}
		animation_Gui.thisPanel.SetActive(value: false);
		SetWhichGuiIsOpen(WhichGuiIsOpen.CanQuit);
	}

	private void OpenAIDifficulty()
	{
		StopCoroutine("OpenAIDifficulty_CR");
		StartCoroutine("OpenAIDifficulty_CR");
	}

	private void CloseAIDifficulty()
	{
		PlayerPrefs_Settings.SaveCanShowAIPopUp(!aiDifficulty_Gui.notShowAgain_Toggle.isOn);
		Play();
		StopCoroutine("CloseAIDifficulty_CR");
		StartCoroutine("CloseAIDifficulty_CR");
	}

	private IEnumerator OpenAIDifficulty_CR()
	{
		SetWhichGuiIsOpen(WhichGuiIsOpen.Between);
		animation_Gui.thisPanel.SetActive(value: true);
		animation_Gui.thisCanvasGroup.alpha = 0f;
		float t = 0f;
		float lerpDuration = 0.25f;
		while (t < 1f)
		{
			t += Time.deltaTime / lerpDuration;
			animation_Gui.thisCanvasGroup.alpha = Mathf.Lerp(0f, 1f, t);
			yield return null;
		}
		main_Gui.thisPanel.SetActive(value: false);
		aiDifficulty_Gui.thisPanel.SetActive(value: true);
		t = 0f;
		while (t < 1f)
		{
			t += Time.deltaTime / lerpDuration;
			animation_Gui.thisCanvasGroup.alpha = Mathf.Lerp(1f, 0f, t);
			yield return null;
		}
		animation_Gui.thisPanel.SetActive(value: false);
		SetWhichGuiIsOpen(WhichGuiIsOpen.AIDifficulty);
	}

	private IEnumerator CloseAIDifficulty_CR()
	{
		SetWhichGuiIsOpen(WhichGuiIsOpen.Between);
		aiDifficulty_Gui.thisCanvasGroup.interactable = false;
		float t = 0f;
		float lerpDuration = 0.4f;
		while (t < 1f)
		{
			t += Time.deltaTime / lerpDuration;
			aiDifficulty_Gui.thisCanvasGroup.alpha = Mathf.Lerp(1f, 0f, t);
			yield return null;
		}
		aiDifficulty_Gui.thisPanel.SetActive(value: false);
		aiDifficulty_Gui.thisCanvasGroup.interactable = true;
		aiDifficulty_Gui.thisCanvasGroup.alpha = 1f;
		gameUi_Manager.game_Gui.thisPanel.SetActive(value: true);
		gameUi_Manager.game_Gui.thisCanvasGroup.interactable = true;
		gameUi_Manager.game_Gui.thisCanvasGroup.alpha = 0f;
		t = 0f;
		lerpDuration = 0.4f;
		while (t < 1f)
		{
			t += Time.deltaTime / lerpDuration;
			gameUi_Manager.game_Gui.thisCanvasGroup.alpha = Mathf.Lerp(0f, 1f, t);
			yield return null;
		}
		animation_Gui.thisPanel.SetActive(value: false);
		SetWhichGuiIsOpen(WhichGuiIsOpen.CanQuit);
	}

	private void OpenInAppGui()
	{
		StopCoroutine("OpenInAppGui_CR");
		StartCoroutine("OpenInAppGui_CR");
	}

	private void CloseInAppGui()
	{
		StopCoroutine("CloseInAppGui_CR");
		StartCoroutine("CloseInAppGui_CR");
	}

	private IEnumerator OpenInAppGui_CR()
	{
		SetWhichGuiIsOpen(WhichGuiIsOpen.Between);
		animation_Gui.thisPanel.SetActive(value: true);
		animation_Gui.thisCanvasGroup.alpha = 0f;
		float t = 0f;
		float lerpDuration = 0.25f;
		while (t < 1f)
		{
			t += Time.deltaTime / lerpDuration;
			animation_Gui.thisCanvasGroup.alpha = Mathf.Lerp(0f, 1f, t);
			yield return null;
		}
		main_Gui.thisPanel.SetActive(value: false);
		inApp_Gui.thisPanel.SetActive(value: true);
		t = 0f;
		while (t < 1f)
		{
			t += Time.deltaTime / lerpDuration;
			animation_Gui.thisCanvasGroup.alpha = Mathf.Lerp(1f, 0f, t);
			yield return null;
		}
		animation_Gui.thisPanel.SetActive(value: false);
		SetWhichGuiIsOpen(WhichGuiIsOpen.InApp_Gui);
	}

	private IEnumerator CloseInAppGui_CR()
	{
		SetWhichGuiIsOpen(WhichGuiIsOpen.Between);
		animation_Gui.thisPanel.SetActive(value: true);
		animation_Gui.thisCanvasGroup.alpha = 0f;
		float t = 0f;
		float lerpDuration = 0.25f;
		while (t < 1f)
		{
			t += Time.deltaTime / lerpDuration;
			animation_Gui.thisCanvasGroup.alpha = Mathf.Lerp(0f, 1f, t);
			yield return null;
		}
		main_Gui.thisPanel.SetActive(value: true);
		inApp_Gui.thisPanel.SetActive(value: false);
		t = 0f;
		while (t < 1f)
		{
			t += Time.deltaTime / lerpDuration;
			animation_Gui.thisCanvasGroup.alpha = Mathf.Lerp(1f, 0f, t);
			yield return null;
		}
		animation_Gui.thisPanel.SetActive(value: false);
		SetWhichGuiIsOpen(WhichGuiIsOpen.CanQuit);
	}

	private void OpenShopSelect()
	{
		SetPercentTexts();
		StopCoroutine("OpenShopSelect_CR");
		StartCoroutine("OpenShopSelect_CR");
	}

	private void CloseShopSelect()
	{
		StopCoroutine("CloseShopSelect_CR");
		StartCoroutine("CloseShopSelect_CR");
	}

	private IEnumerator OpenShopSelect_CR()
	{
		SetWhichGuiIsOpen(WhichGuiIsOpen.Between);
		animation_Gui.thisPanel.SetActive(value: true);
		animation_Gui.thisCanvasGroup.alpha = 0f;
		float t = 0f;
		float lerpDuration = 0.25f;
		while (t < 1f)
		{
			t += Time.deltaTime / lerpDuration;
			animation_Gui.thisCanvasGroup.alpha = Mathf.Lerp(0f, 1f, t);
			yield return null;
		}
		main_Gui.thisPanel.SetActive(value: false);
		shopSelect_Gui.thisPanel.SetActive(value: true);
		t = 0f;
		while (t < 1f)
		{
			t += Time.deltaTime / lerpDuration;
			animation_Gui.thisCanvasGroup.alpha = Mathf.Lerp(1f, 0f, t);
			yield return null;
		}
		animation_Gui.thisPanel.SetActive(value: false);
		SetWhichGuiIsOpen(WhichGuiIsOpen.ShopSelect_Gui);
	}

	private IEnumerator CloseShopSelect_CR()
	{
		SetWhichGuiIsOpen(WhichGuiIsOpen.Between);
		animation_Gui.thisPanel.SetActive(value: true);
		animation_Gui.thisCanvasGroup.alpha = 0f;
		float t = 0f;
		float lerpDuration = 0.25f;
		while (t < 1f)
		{
			t += Time.deltaTime / lerpDuration;
			animation_Gui.thisCanvasGroup.alpha = Mathf.Lerp(0f, 1f, t);
			yield return null;
		}
		main_Gui.thisPanel.SetActive(value: true);
		shopSelect_Gui.thisPanel.SetActive(value: false);
		t = 0f;
		while (t < 1f)
		{
			t += Time.deltaTime / lerpDuration;
			animation_Gui.thisCanvasGroup.alpha = Mathf.Lerp(1f, 0f, t);
			yield return null;
		}
		animation_Gui.thisPanel.SetActive(value: false);
		SetWhichGuiIsOpen(WhichGuiIsOpen.CanQuit);
	}

	private void SetSelectedShop(ShopSelected tempShop)
	{
		OpenShop();
		shop_Gui.scrollViewClassic.gameObject.SetActive(value: false);
		shop_Gui.scrollViewLegendary.gameObject.SetActive(value: false);
		shop_Gui.scrollViewHats.gameObject.SetActive(value: false);
		shop_Gui.unlockClassic.gameObject.SetActive(value: false);
		shop_Gui.unlockLegendary.gameObject.SetActive(value: false);
		shop_Gui.unlockHats.gameObject.SetActive(value: false);
		switch (tempShop)
		{
		case ShopSelected.Classic:
			shop_Gui.maskScroll.content = shop_Gui.scrollViewClassic;
			shop_Gui.scrollViewClassic.gameObject.SetActive(value: true);
			shop_Gui.unlockClassic.gameObject.SetActive(value: true);
			shop_Gui.title_Txt.text = "Classic";
			break;
		case ShopSelected.Legendary:
			shop_Gui.maskScroll.content = shop_Gui.scrollViewLegendary;
			shop_Gui.scrollViewLegendary.gameObject.SetActive(value: true);
			shop_Gui.unlockLegendary.gameObject.SetActive(value: true);
			shop_Gui.title_Txt.text = "Awesome";
			break;
		case ShopSelected.Hats:
			shop_Gui.maskScroll.content = shop_Gui.scrollViewHats;
			shop_Gui.scrollViewHats.gameObject.SetActive(value: true);
			shop_Gui.unlockHats.gameObject.SetActive(value: true);
			shop_Gui.title_Txt.text = "Stylish";
			break;
		}
		if (!PlayerPrefs_Saves.LoadLockedPlayers())
		{
			shop_Gui.unlockClassic.gameObject.SetActive(value: false);
			shop_Gui.unlockLegendary.gameObject.SetActive(value: false);
			shop_Gui.unlockHats.gameObject.SetActive(value: false);
		}
	}

	private void SetPercentTexts()
	{
		shopSelect_Gui.classicPercent_Txt.text = PercentUnlockedClassic().ToString("F0") + "%";
		shopSelect_Gui.legendaryPercent_Txt.text = PercentUnlockedLegendary().ToString("F0") + "%";
		shopSelect_Gui.hatsPercent_Txt.text = PercentUnlockedHats().ToString("F0") + "%";
	}

	private void OpenShop()
	{
		SetConsumablesTexts();
		StopCoroutine("OpenShop_CR");
		StartCoroutine("OpenShop_CR");
	}

	private void CloseShop()
	{
		StopCoroutine("CloseShop_CR");
		StartCoroutine("CloseShop_CR");
	}

	private IEnumerator OpenShop_CR()
	{
		SetWhichGuiIsOpen(WhichGuiIsOpen.Between);
		animation_Gui.thisPanel.SetActive(value: true);
		animation_Gui.thisCanvasGroup.alpha = 0f;
		float t = 0f;
		float lerpDuration = 0.3f;
		while (t < 1f)
		{
			t += Time.deltaTime / lerpDuration;
			animation_Gui.thisCanvasGroup.alpha = Mathf.Lerp(0f, 1f, t);
			yield return null;
		}
		shopSelect_Gui.thisPanel.SetActive(value: false);
		shop_Gui.thisPanel.SetActive(value: true);
		t = 0f;
		while (t < 1f)
		{
			t += Time.deltaTime / lerpDuration;
			animation_Gui.thisCanvasGroup.alpha = Mathf.Lerp(1f, 0f, t);
			yield return null;
		}
		animation_Gui.thisPanel.SetActive(value: false);
		SetWhichGuiIsOpen(WhichGuiIsOpen.Shop_Gui);
	}

	private IEnumerator CloseShop_CR()
	{
		SetWhichGuiIsOpen(WhichGuiIsOpen.Between);
		animation_Gui.thisPanel.SetActive(value: true);
		animation_Gui.thisCanvasGroup.alpha = 0f;
		float t = 0f;
		float lerpDuration = 0.3f;
		while (t < 1f)
		{
			t += Time.deltaTime / lerpDuration;
			animation_Gui.thisCanvasGroup.alpha = Mathf.Lerp(0f, 1f, t);
			yield return null;
		}
		shopSelect_Gui.thisPanel.SetActive(value: true);
		shop_Gui.thisPanel.SetActive(value: false);
		t = 0f;
		while (t < 1f)
		{
			t += Time.deltaTime / lerpDuration;
			animation_Gui.thisCanvasGroup.alpha = Mathf.Lerp(1f, 0f, t);
			yield return null;
		}
		animation_Gui.thisPanel.SetActive(value: false);
		SetWhichGuiIsOpen(WhichGuiIsOpen.ShopSelect_Gui);
	}

	private void CloseShopAfterSelect()
	{
		StopCoroutine("CloseShopAfterSelect_CR");
		StartCoroutine("CloseShopAfterSelect_CR");
	}

	private IEnumerator CloseShopAfterSelect_CR()
	{
		SetWhichGuiIsOpen(WhichGuiIsOpen.Between);
		animation_Gui.thisPanel.SetActive(value: true);
		animation_Gui.thisCanvasGroup.alpha = 0f;
		float t = 0f;
		float lerpDuration = 0.3f;
		while (t < 1f)
		{
			t += Time.deltaTime / lerpDuration;
			animation_Gui.thisCanvasGroup.alpha = Mathf.Lerp(0f, 1f, t);
			yield return null;
		}
		main_Gui.thisPanel.SetActive(value: true);
		shop_Gui.thisPanel.SetActive(value: false);
		t = 0f;
		while (t < 1f)
		{
			t += Time.deltaTime / lerpDuration;
			animation_Gui.thisCanvasGroup.alpha = Mathf.Lerp(1f, 0f, t);
			yield return null;
		}
		animation_Gui.thisPanel.SetActive(value: false);
		SetWhichGuiIsOpen(WhichGuiIsOpen.CanQuit);
	}

	private void OpenShopAfterUnlock()
	{
		StopCoroutine("OpenShopAfterUnlock_CR");
		StartCoroutine("OpenShopAfterUnlock_CR");
	}

	private IEnumerator OpenShopAfterUnlock_CR()
	{
		SetWhichGuiIsOpen(WhichGuiIsOpen.Between);
		animation_Gui.thisPanel.SetActive(value: true);
		animation_Gui.thisCanvasGroup.alpha = 0f;
		float t = 0f;
		float lerpDuration = 0.3f;
		while (t < 1f)
		{
			t += Time.deltaTime / lerpDuration;
			animation_Gui.thisCanvasGroup.alpha = Mathf.Lerp(0f, 1f, t);
			yield return null;
		}
		shopUnlock_Gui.thisPanel.SetActive(value: true);
		shopUnlock_Gui.unlockCamera.SetActive(value: true);
		shop_Gui.thisPanel.SetActive(value: false);
		t = 0f;
		while (t < 1f)
		{
			t += Time.deltaTime / lerpDuration;
			animation_Gui.thisCanvasGroup.alpha = Mathf.Lerp(1f, 0f, t);
			yield return null;
		}
		animation_Gui.thisPanel.SetActive(value: false);
		SetWhichGuiIsOpen(WhichGuiIsOpen.ShopUnlock_Gui);
	}

	private void CloseShopAfterUnlock()
	{
		StopCoroutine("CloseShopAfterUnlock_CR");
		StartCoroutine("CloseShopAfterUnlock_CR");
	}

	private IEnumerator CloseShopAfterUnlock_CR()
	{
		SetWhichGuiIsOpen(WhichGuiIsOpen.Between);
		animation_Gui.thisPanel.SetActive(value: true);
		animation_Gui.thisCanvasGroup.alpha = 0f;
		float t = 0f;
		float lerpDuration = 0.3f;
		while (t < 1f)
		{
			t += Time.deltaTime / lerpDuration;
			animation_Gui.thisCanvasGroup.alpha = Mathf.Lerp(0f, 1f, t);
			yield return null;
		}
		shopUnlock_Gui.thisPanel.SetActive(value: false);
		shopUnlock_Gui.unlockCamera.SetActive(value: false);
		main_Gui.thisPanel.SetActive(value: true);
		t = 0f;
		while (t < 1f)
		{
			t += Time.deltaTime / lerpDuration;
			animation_Gui.thisCanvasGroup.alpha = Mathf.Lerp(1f, 0f, t);
			yield return null;
		}
		animation_Gui.thisPanel.SetActive(value: false);
		SetWhichGuiIsOpen(WhichGuiIsOpen.CanQuit);
	}

	private void ShopClassic_Initialize()
	{
		int num = playerPrefs_Players.Players_SetUp.Length;
		Vector2 size = shop_Gui.scrollViewClassic.rect.size;
		int num2 = 3;
		float num3 = 2f * Mathf.Abs(shop_Gui.btnY);
		int num4 = num;
		num4 /= num2;
		if (num % num2 == 0)
		{
			num4--;
		}
		for (int i = 0; i < num4; i++)
		{
			num3 += shop_Gui.btnDiffY;
		}
		if (num3 <= size.y)
		{
			num3 = size.y;
		}
		shop_Gui.scrollViewClassic.SetSizeWithCurrentAnchors(RectTransform.Axis.Horizontal, size.x);
		shop_Gui.scrollViewClassic.SetSizeWithCurrentAnchors(RectTransform.Axis.Vertical, num3);
		int num5 = 0;
		float x = 0f;
		float num6 = shop_Gui.btnY;
		for (int j = 0; j < num; j++)
		{
			if (j % num2 == 0)
			{
				x = shop_Gui.btn1PosX;
			}
			else if (j % num2 == 1)
			{
				x = shop_Gui.btn2PosX;
			}
			else if (j % num2 == 2)
			{
				x = shop_Gui.btn3PosX;
			}
			if (num5 == num2)
			{
				num6 -= shop_Gui.btnDiffY;
				num5 = 0;
			}
			GameObject gameObject = Object.Instantiate(shop_Gui.btn1_Row1.gameObject);
			gameObject.transform.SetParent(shop_Gui.scrollViewClassic.transform, worldPositionStays: true);
			gameObject.SetActive(value: true);
			gameObject.name = "Button " + playerPrefs_Players.Players_SetUp[j].columnName;
			Button component = gameObject.GetComponent<Button>();
			Image component2 = gameObject.GetComponentsInChildren<Transform>(includeInactive: true)[1].gameObject.GetComponent<Image>();
			GameObject unLockItems = gameObject.GetComponentsInChildren<Transform>(includeInactive: true)[2].gameObject;
			TextMeshProUGUI component3 = gameObject.GetComponentsInChildren<Transform>(includeInactive: true)[4].gameObject.GetComponent<TextMeshProUGUI>();
			UnLockedImagesClassic.Add(unLockItems);
			PlayersSetUp value = playerPrefs_Players.Players_SetUp[j];
			component.onClick.AddListener(() =>
			{
				Unlock_Selected(value, unLockItems, unLockItems.GetComponent<Image>());
			});
			component2.sprite = value.shopSprite;
			if (value.status.Equals("unlocked"))
			{
				unLockItems.SetActive(value: false);
			}
			else if (value.status.Equals("locked"))
			{
				unLockItems.SetActive(value: true);
			}
			component3.text = string.Empty + value.price;
			RectTransform component4 = gameObject.GetComponent<RectTransform>();
			component4.SetSizeWithCurrentAnchors(RectTransform.Axis.Horizontal, shop_Gui.btn_Size.x);
			component4.SetSizeWithCurrentAnchors(RectTransform.Axis.Vertical, shop_Gui.btn_Size.y);
			component4.localPosition = new Vector3(x, num6, 0f);
			num5++;
		}
	}

	private void ShopLegendary_Initialize()
	{
		int num = playerPrefs_Players.PlayersLegendary_SetUp.Length;
		Vector2 size = shop_Gui.scrollViewLegendary.rect.size;
		int num2 = 3;
		float num3 = 2f * Mathf.Abs(shop_Gui.btnY);
		int num4 = num;
		num4 /= num2;
		if (num % num2 == 0)
		{
			num4--;
		}
		for (int i = 0; i < num4; i++)
		{
			num3 += shop_Gui.btnDiffY;
		}
		if (num3 <= size.y)
		{
			num3 = size.y;
		}
		shop_Gui.scrollViewLegendary.SetSizeWithCurrentAnchors(RectTransform.Axis.Horizontal, size.x);
		shop_Gui.scrollViewLegendary.SetSizeWithCurrentAnchors(RectTransform.Axis.Vertical, num3);
		int num5 = 0;
		float x = 0f;
		float num6 = shop_Gui.btnY;
		for (int j = 0; j < num; j++)
		{
			if (j % num2 == 0)
			{
				x = shop_Gui.btn1PosX;
			}
			else if (j % num2 == 1)
			{
				x = shop_Gui.btn2PosX;
			}
			else if (j % num2 == 2)
			{
				x = shop_Gui.btn3PosX;
			}
			if (num5 == num2)
			{
				num6 -= shop_Gui.btnDiffY;
				num5 = 0;
			}
			GameObject gameObject = Object.Instantiate(shop_Gui.btn1_Row1.gameObject);
			gameObject.transform.SetParent(shop_Gui.scrollViewLegendary.transform, worldPositionStays: true);
			gameObject.SetActive(value: true);
			gameObject.name = "Button " + playerPrefs_Players.PlayersLegendary_SetUp[j].columnName;
			Button component = gameObject.GetComponent<Button>();
			Image component2 = gameObject.GetComponentsInChildren<Transform>(includeInactive: true)[1].gameObject.GetComponent<Image>();
			GameObject unLockItems = gameObject.GetComponentsInChildren<Transform>(includeInactive: true)[2].gameObject;
			TextMeshProUGUI component3 = gameObject.GetComponentsInChildren<Transform>(includeInactive: true)[4].gameObject.GetComponent<TextMeshProUGUI>();
			UnLockedImagesLegendary.Add(unLockItems);
			PlayersSetUp value = playerPrefs_Players.PlayersLegendary_SetUp[j];
			component.onClick.AddListener(() =>
			{
				Unlock_Selected(value, unLockItems, unLockItems.GetComponent<Image>());
			});
			component2.sprite = value.shopSprite;
			if (value.status.Equals("unlocked"))
			{
				unLockItems.SetActive(value: false);
			}
			else if (value.status.Equals("locked"))
			{
				unLockItems.SetActive(value: true);
			}
			component3.text = string.Empty + value.price;
			RectTransform component4 = gameObject.GetComponent<RectTransform>();
			component4.SetSizeWithCurrentAnchors(RectTransform.Axis.Horizontal, shop_Gui.btn_Size.x);
			component4.SetSizeWithCurrentAnchors(RectTransform.Axis.Vertical, shop_Gui.btn_Size.y);
			component4.localPosition = new Vector3(x, num6, 0f);
			num5++;
		}
	}

	private void ShopHats_Initialize()
	{
		int num = playerPrefs_Players.PlayersHats_SetUp.Length;
		Vector2 size = shop_Gui.scrollViewHats.rect.size;
		int num2 = 3;
		float num3 = 2f * Mathf.Abs(shop_Gui.btnY);
		int num4 = num;
		num4 /= num2;
		if (num % num2 == 0)
		{
			num4--;
		}
		for (int i = 0; i < num4; i++)
		{
			num3 += shop_Gui.btnDiffY;
		}
		if (num3 <= size.y)
		{
			num3 = size.y;
		}
		shop_Gui.scrollViewHats.SetSizeWithCurrentAnchors(RectTransform.Axis.Horizontal, size.x);
		shop_Gui.scrollViewHats.SetSizeWithCurrentAnchors(RectTransform.Axis.Vertical, num3);
		int num5 = 0;
		float x = 0f;
		float num6 = shop_Gui.btnY;
		for (int j = 0; j < num; j++)
		{
			if (j % num2 == 0)
			{
				x = shop_Gui.btn1PosX;
			}
			else if (j % num2 == 1)
			{
				x = shop_Gui.btn2PosX;
			}
			else if (j % num2 == 2)
			{
				x = shop_Gui.btn3PosX;
			}
			if (num5 == num2)
			{
				num6 -= shop_Gui.btnDiffY;
				num5 = 0;
			}
			GameObject gameObject = Object.Instantiate(shop_Gui.btn1_Row1.gameObject);
			gameObject.transform.SetParent(shop_Gui.scrollViewHats.transform, worldPositionStays: true);
			gameObject.SetActive(value: true);
			gameObject.name = "Button " + playerPrefs_Players.PlayersHats_SetUp[j].columnName;
			Button component = gameObject.GetComponent<Button>();
			Image component2 = gameObject.GetComponentsInChildren<Transform>(includeInactive: true)[1].gameObject.GetComponent<Image>();
			GameObject unLockItems = gameObject.GetComponentsInChildren<Transform>(includeInactive: true)[2].gameObject;
			TextMeshProUGUI component3 = gameObject.GetComponentsInChildren<Transform>(includeInactive: true)[4].gameObject.GetComponent<TextMeshProUGUI>();
			UnLockedImagesHats.Add(unLockItems);
			PlayersSetUp value = playerPrefs_Players.PlayersHats_SetUp[j];
			component.onClick.AddListener(() =>
			{
				Unlock_Selected(value, unLockItems, unLockItems.GetComponent<Image>());
			});
			component2.sprite = value.shopSprite;
			if (value.status.Equals("unlocked"))
			{
				unLockItems.SetActive(value: false);
			}
			else if (value.status.Equals("locked"))
			{
				unLockItems.SetActive(value: true);
			}
			component3.text = string.Empty + value.price;
			RectTransform component4 = gameObject.GetComponent<RectTransform>();
			component4.SetSizeWithCurrentAnchors(RectTransform.Axis.Horizontal, shop_Gui.btn_Size.x);
			component4.SetSizeWithCurrentAnchors(RectTransform.Axis.Vertical, shop_Gui.btn_Size.y);
			component4.localPosition = new Vector3(x, num6, 0f);
			num5++;
		}
	}

	private void Unlock_Selected(PlayersSetUp value, GameObject unLockItems, Image Unlock_Img)
	{
		bool flag = false;
		if (value.status.Equals("unlocked"))
		{
			flag = true;
			audio_Manager.PlayerSelect();
			CloseShopAfterSelect();
		}
		else if (value.status.Equals("locked"))
		{
			if (PlayerPrefs_Saves.LoadConsumables() >= value.price)
			{
				PlayerPrefs_Saves.SaveConsumables(-value.price);
				PlayerPrefs_Players.UnLockPlayer(value.columnName);
				unLockItems.SetActive(value: false);
				value.status = "unlocked";
				flag = true;
				audio_Manager.PlayerBuy();
				OpenShopAfterUnlock();
			}
			else if (PlayerPrefs_Saves.LoadConsumables() < value.price)
			{
				StartCoroutine(FailBuy_CR(Unlock_Img));
				audio_Manager.PlayerCancel();
			}
		}
		if (flag)
		{
			SetConsumablesTexts();
			PlayerPrefs_Players.SaveSelectedPlayer_Name(value.columnName);
			SetSelectedBody();
		}
	}

	private IEnumerator FailBuy_CR(Image tempImage)
	{
		Color startColor = shop_Gui.failBuyStart;
		Color targetColor = shop_Gui.failBuyTarget;
		float t = 0f;
		float lerpDuration = 0.1f;
		while (t < 1f)
		{
			t += Time.deltaTime / lerpDuration;
			tempImage.color = Color.Lerp(startColor, targetColor, t);
			yield return null;
		}
		t = 0f;
		while (t < 1f)
		{
			t += Time.deltaTime / lerpDuration;
			tempImage.color = Color.Lerp(targetColor, startColor, t);
			yield return null;
		}
	}

	private void SetSelectedBody()
	{
		string value = PlayerPrefs_Players.LoadSelectedPlayer_Name();
		string bodyName = null;
		bool flag = false;
		for (int i = 0; i < playerPrefs_Players.AllShopPlayers.Count; i++)
		{
			if (playerPrefs_Players.AllShopPlayers[i].columnName.Equals(value))
			{
				bodyName = playerPrefs_Players.AllShopPlayers[i].columnName;
				flag = true;
				break;
			}
		}
		if (!flag)
		{
			PlayerPrefs_Players.SaveSelectedPlayer_Name(playerPrefs_Players.AllShopPlayers[0].columnName);
			bodyName = playerPrefs_Players.AllShopPlayers[0].columnName;
			MonoBehaviour.print("No Player Found");
		}
		DeactivateChilds(gameController.player.Find("Mesh").Find("Bodies"));
		ActivateChilds(gameController.player.Find("Mesh").Find("Bodies").Find(bodyName));
		DeactivateChilds(shopUnlock_Gui.shopPlayer.transform.Find("Mesh").Find("Bodies"));
		ActivateChilds(shopUnlock_Gui.shopPlayer.transform.Find("Mesh").Find("Bodies").Find(bodyName));
		gameController.playerReferencesManager.playerMovement.SetUpMeshValues(gameController.player.Find("Mesh").Find("Bodies").Find(bodyName));
		gameController.player.GetComponent<AllReferencesManager>().SetRotationType(playerPrefs_Players.ReturnRotateType(bodyName), gameController.player.Find("Mesh").Find("Bodies").Find(bodyName));
		gameController.player.GetComponent<AllReferencesManager>().InitiazeTransforms();
	}

	private void DeactivateChilds(Transform parent)
	{
		Transform[] componentsInChildren = parent.GetComponentsInChildren<Transform>(includeInactive: true);
		for (int i = 1; i < componentsInChildren.Length; i++)
		{
			componentsInChildren[i].gameObject.SetActive(value: false);
		}
	}

	private void ActivateChilds(Transform parent)
	{
		Transform[] componentsInChildren = parent.GetComponentsInChildren<Transform>(includeInactive: true);
		for (int i = 0; i < componentsInChildren.Length; i++)
		{
			componentsInChildren[i].gameObject.SetActive(value: true);
		}
	}

	private float PercentUnlockedClassic()
	{
		int num = 0;
		for (int i = 0; i < UnLockedImagesClassic.Count; i++)
		{
			if (!UnLockedImagesClassic[i].activeSelf)
			{
				num++;
			}
		}
		return (float)num / (float)UnLockedImagesClassic.Count * 100f;
	}

	private float PercentUnlockedLegendary()
	{
		int num = 0;
		for (int i = 0; i < UnLockedImagesLegendary.Count; i++)
		{
			if (!UnLockedImagesLegendary[i].activeSelf)
			{
				num++;
			}
		}
		return (float)num / (float)UnLockedImagesLegendary.Count * 100f;
	}

	private float PercentUnlockedHats()
	{
		int num = 0;
		for (int i = 0; i < UnLockedImagesHats.Count; i++)
		{
			if (!UnLockedImagesHats[i].activeSelf)
			{
				num++;
			}
		}
		return (float)num / (float)UnLockedImagesHats.Count * 100f;
	}

	private void OpenUpgradeStats()
	{
		SetConsumablesTexts();
		SetUpgradeValues();
		StopCoroutine("OpenUpgradeStats_CR");
		StartCoroutine("OpenUpgradeStats_CR");
	}

	private void CloseUpgradeStats()
	{
		StopCoroutine("CloseUpgradeStats_CR");
		StartCoroutine("CloseUpgradeStats_CR");
	}

	private IEnumerator OpenUpgradeStats_CR()
	{
		SetWhichGuiIsOpen(WhichGuiIsOpen.Between);
		animation_Gui.thisPanel.SetActive(value: true);
		animation_Gui.thisCanvasGroup.alpha = 0f;
		float t = 0f;
		float lerpDuration = 0.3f;
		while (t < 1f)
		{
			t += Time.deltaTime / lerpDuration;
			animation_Gui.thisCanvasGroup.alpha = Mathf.Lerp(0f, 1f, t);
			yield return null;
		}
		main_Gui.thisPanel.SetActive(value: false);
		upgradeStas_Gui.thisPanel.SetActive(value: true);
		t = 0f;
		while (t < 1f)
		{
			t += Time.deltaTime / lerpDuration;
			animation_Gui.thisCanvasGroup.alpha = Mathf.Lerp(1f, 0f, t);
			yield return null;
		}
		animation_Gui.thisPanel.SetActive(value: false);
		SetWhichGuiIsOpen(WhichGuiIsOpen.UpgradeStats_Gui);
	}

	private IEnumerator CloseUpgradeStats_CR()
	{
		SetWhichGuiIsOpen(WhichGuiIsOpen.Between);
		animation_Gui.thisPanel.SetActive(value: true);
		animation_Gui.thisCanvasGroup.alpha = 0f;
		float t = 0f;
		float lerpDuration = 0.3f;
		while (t < 1f)
		{
			t += Time.deltaTime / lerpDuration;
			animation_Gui.thisCanvasGroup.alpha = Mathf.Lerp(0f, 1f, t);
			yield return null;
		}
		main_Gui.thisPanel.SetActive(value: true);
		upgradeStas_Gui.thisPanel.SetActive(value: false);
		t = 0f;
		while (t < 1f)
		{
			t += Time.deltaTime / lerpDuration;
			animation_Gui.thisCanvasGroup.alpha = Mathf.Lerp(1f, 0f, t);
			yield return null;
		}
		animation_Gui.thisPanel.SetActive(value: false);
		SetWhichGuiIsOpen(WhichGuiIsOpen.CanQuit);
	}

	private void UpgradeHealthStat(Image Unlock_Img)
	{
		int num = PlayerPrefs_Saves.LoadHealthLvL() + 1;
		if (num >= UpgradeStats.prices.Length)
		{
			StartCoroutine(FailBuy_CR(Unlock_Img));
			audio_Manager.PlayerCancel();
			return;
		}
		int num2 = UpgradeStats.prices[num];
		if (PlayerPrefs_Saves.LoadConsumables() >= num2)
		{
			PlayerPrefs_Saves.SaveConsumables(-num2);
			PlayerPrefs_Saves.SaveHealthLvL(num);
			PlayerPrefs.Save();
			SetUpgradeValues();
			SetConsumablesTexts();
		}
		else
		{
			StartCoroutine(FailBuy_CR(Unlock_Img));
			audio_Manager.PlayerCancel();
		}
	}

	private void UpgradeHealStat(Image Unlock_Img)
	{
		int num = PlayerPrefs_Saves.LoadHealLvL() + 1;
		if (num >= UpgradeStats.prices.Length)
		{
			StartCoroutine(FailBuy_CR(Unlock_Img));
			audio_Manager.PlayerCancel();
			return;
		}
		int num2 = UpgradeStats.prices[num];
		if (PlayerPrefs_Saves.LoadConsumables() >= num2)
		{
			PlayerPrefs_Saves.SaveConsumables(-num2);
			PlayerPrefs_Saves.SaveHealLvL(num);
			PlayerPrefs.Save();
			SetUpgradeValues();
			SetConsumablesTexts();
		}
		else
		{
			StartCoroutine(FailBuy_CR(Unlock_Img));
			audio_Manager.PlayerCancel();
		}
	}

	private void UpgradeSpeedStat(Image Unlock_Img)
	{
		int num = PlayerPrefs_Saves.LoadSpeedLvL() + 1;
		if (num >= UpgradeStats.prices.Length)
		{
			StartCoroutine(FailBuy_CR(Unlock_Img));
			audio_Manager.PlayerCancel();
			return;
		}
		int num2 = UpgradeStats.prices[num];
		if (PlayerPrefs_Saves.LoadConsumables() >= num2)
		{
			PlayerPrefs_Saves.SaveConsumables(-num2);
			PlayerPrefs_Saves.SaveSpeedLvL(num);
			PlayerPrefs.Save();
			SetUpgradeValues();
			SetConsumablesTexts();
		}
		else
		{
			StartCoroutine(FailBuy_CR(Unlock_Img));
			audio_Manager.PlayerCancel();
		}
	}

	private void UpgradeBodyDamageStat(Image Unlock_Img)
	{
		int num = PlayerPrefs_Saves.LoadBodyDamageLvL() + 1;
		if (num >= UpgradeStats.prices.Length)
		{
			StartCoroutine(FailBuy_CR(Unlock_Img));
			audio_Manager.PlayerCancel();
			return;
		}
		int num2 = UpgradeStats.prices[num];
		if (PlayerPrefs_Saves.LoadConsumables() >= num2)
		{
			PlayerPrefs_Saves.SaveConsumables(-num2);
			PlayerPrefs_Saves.SaveBodyDamageLvL(num);
			PlayerPrefs.Save();
			SetUpgradeValues();
			SetConsumablesTexts();
		}
		else
		{
			StartCoroutine(FailBuy_CR(Unlock_Img));
			audio_Manager.PlayerCancel();
		}
	}

	private void UpgradeDamageStat(Image Unlock_Img)
	{
		int num = PlayerPrefs_Saves.LoadDamageLvL() + 1;
		if (num >= UpgradeStats.prices.Length)
		{
			StartCoroutine(FailBuy_CR(Unlock_Img));
			audio_Manager.PlayerCancel();
			return;
		}
		int num2 = UpgradeStats.prices[num];
		if (PlayerPrefs_Saves.LoadConsumables() >= num2)
		{
			PlayerPrefs_Saves.SaveConsumables(-num2);
			PlayerPrefs_Saves.SaveDamageLvL(num);
			PlayerPrefs.Save();
			SetUpgradeValues();
			SetConsumablesTexts();
		}
		else
		{
			StartCoroutine(FailBuy_CR(Unlock_Img));
			audio_Manager.PlayerCancel();
		}
	}

	private void UpgradeAttackSpeedStat(Image Unlock_Img)
	{
		int num = PlayerPrefs_Saves.LoadAttackSpeedLvL() + 1;
		if (num >= UpgradeStats.prices.Length)
		{
			StartCoroutine(FailBuy_CR(Unlock_Img));
			audio_Manager.PlayerCancel();
			return;
		}
		int num2 = UpgradeStats.prices[num];
		if (PlayerPrefs_Saves.LoadConsumables() >= num2)
		{
			PlayerPrefs_Saves.SaveConsumables(-num2);
			PlayerPrefs_Saves.SaveAttackSpeedLvL(num);
			PlayerPrefs.Save();
			SetUpgradeValues();
			SetConsumablesTexts();
		}
		else
		{
			StartCoroutine(FailBuy_CR(Unlock_Img));
			audio_Manager.PlayerCancel();
		}
	}

	private void UpgradeBulletSpeedStat(Image Unlock_Img)
	{
		int num = PlayerPrefs_Saves.LoadBulletSpeedLvL() + 1;
		if (num >= UpgradeStats.prices.Length)
		{
			StartCoroutine(FailBuy_CR(Unlock_Img));
			audio_Manager.PlayerCancel();
			return;
		}
		int num2 = UpgradeStats.prices[num];
		if (PlayerPrefs_Saves.LoadConsumables() >= num2)
		{
			PlayerPrefs_Saves.SaveConsumables(-num2);
			PlayerPrefs_Saves.SaveBulletSpeedLvL(num);
			PlayerPrefs.Save();
			SetUpgradeValues();
			SetConsumablesTexts();
		}
		else
		{
			StartCoroutine(FailBuy_CR(Unlock_Img));
			audio_Manager.PlayerCancel();
		}
	}

	private void UpgradeBulletPenetrationStat(Image Unlock_Img)
	{
		int num = PlayerPrefs_Saves.LoadBulletPenetrationLvL() + 1;
		if (num >= UpgradeStats.prices.Length)
		{
			StartCoroutine(FailBuy_CR(Unlock_Img));
			audio_Manager.PlayerCancel();
			return;
		}
		int num2 = UpgradeStats.prices[num];
		if (PlayerPrefs_Saves.LoadConsumables() >= num2)
		{
			PlayerPrefs_Saves.SaveConsumables(-num2);
			PlayerPrefs_Saves.SaveBulletPenetrationLvL(num);
			PlayerPrefs.Save();
			SetUpgradeValues();
			SetConsumablesTexts();
		}
		else
		{
			StartCoroutine(FailBuy_CR(Unlock_Img));
			audio_Manager.PlayerCancel();
		}
	}

	private void SetUpgradeValues()
	{
		int num = PlayerPrefs_Saves.LoadHealthLvL() + 1;
		int num2 = PlayerPrefs_Saves.LoadHealLvL() + 1;
		int num3 = PlayerPrefs_Saves.LoadSpeedLvL() + 1;
		int num4 = PlayerPrefs_Saves.LoadBodyDamageLvL() + 1;
		int num5 = PlayerPrefs_Saves.LoadDamageLvL() + 1;
		int num6 = PlayerPrefs_Saves.LoadAttackSpeedLvL() + 1;
		int num7 = PlayerPrefs_Saves.LoadBulletSpeedLvL() + 1;
		int num8 = PlayerPrefs_Saves.LoadBulletPenetrationLvL() + 1;
		if (PlayerPrefs_Saves.LoadAreStatsMaxed())
		{
			int num9 = UpgradeStats.prices.Length;
			num = num9;
			num2 = num9;
			num3 = num9;
			num4 = num9;
			num5 = num9;
			num6 = num9;
			num7 = num9;
			num8 = num9;
		}
		if (num >= UpgradeStats.prices.Length)
		{
			float num10 = upgradeStas_Gui.simpleCannon.maxHealth + UpgradeStats.ReturnHealthValue(num - 1);
			upgradeStas_Gui.HealthValues.info_Txt.text = "Health : " + num10.ToString("F1") + "  <color=red>Maxed</color>";
			upgradeStas_Gui.HealthValues.upgrade_Btn.gameObject.SetActive(value: false);
			upgradeStas_Gui.HealthValues.check_Img.gameObject.SetActive(value: true);
		}
		else
		{
			float num11 = upgradeStas_Gui.simpleCannon.maxHealth + UpgradeStats.ReturnHealthValue(num - 1);
			float num12 = upgradeStas_Gui.simpleCannon.maxHealth + UpgradeStats.ReturnHealthValue(num) - num11;
			upgradeStas_Gui.HealthValues.info_Txt.text = "Health : " + num11.ToString("F1") + "  <color=red>+" + num12.ToString("F1") + "</color>";
			upgradeStas_Gui.HealthValues.price_Txt.text = string.Empty + UpgradeStats.prices[num];
		}
		if (num2 >= UpgradeStats.prices.Length)
		{
			float num13 = upgradeStas_Gui.simpleCannon.healthRegen + UpgradeStats.ReturnHealValue(num2 - 1);
			upgradeStas_Gui.HealValues.info_Txt.text = "Heal : " + num13.ToString("F1") + "  <color=red>Maxed</color>";
			upgradeStas_Gui.HealValues.upgrade_Btn.gameObject.SetActive(value: false);
			upgradeStas_Gui.HealValues.check_Img.gameObject.SetActive(value: true);
		}
		else
		{
			float num14 = upgradeStas_Gui.simpleCannon.healthRegen + UpgradeStats.ReturnHealValue(num2 - 1);
			float num15 = upgradeStas_Gui.simpleCannon.healthRegen + UpgradeStats.ReturnHealValue(num2) - num14;
			upgradeStas_Gui.HealValues.info_Txt.text = "Heal : " + num14.ToString("F1") + "  <color=red>+" + num15.ToString("F1") + "</color>";
			upgradeStas_Gui.HealValues.price_Txt.text = string.Empty + UpgradeStats.prices[num2];
		}
		if (num3 >= UpgradeStats.prices.Length)
		{
			float num16 = upgradeStas_Gui.simpleCannon.movementSpeed + UpgradeStats.ReturnSpeedValue(num3 - 1);
			upgradeStas_Gui.SpeedValues.info_Txt.text = "Speed : " + num16.ToString("F1") + "  <color=red>Maxed</color>";
			upgradeStas_Gui.SpeedValues.upgrade_Btn.gameObject.SetActive(value: false);
			upgradeStas_Gui.SpeedValues.check_Img.gameObject.SetActive(value: true);
		}
		else
		{
			float num17 = upgradeStas_Gui.simpleCannon.movementSpeed + UpgradeStats.ReturnSpeedValue(num3 - 1);
			float num18 = upgradeStas_Gui.simpleCannon.movementSpeed + UpgradeStats.ReturnSpeedValue(num3) - num17;
			upgradeStas_Gui.SpeedValues.info_Txt.text = "Speed : " + num17.ToString("F1") + "  <color=red>+" + num18.ToString("F1") + "</color>";
			upgradeStas_Gui.SpeedValues.price_Txt.text = string.Empty + UpgradeStats.prices[num3];
		}
		if (num4 >= UpgradeStats.prices.Length)
		{
			float num19 = upgradeStas_Gui.simpleCannon.bodyDamange + UpgradeStats.ReturnBodyDamageValue(num4 - 1);
			upgradeStas_Gui.BodyDamageValues.info_Txt.text = "Body Damage : " + num19.ToString("F1") + "  <color=red>Maxed</color>";
			upgradeStas_Gui.BodyDamageValues.upgrade_Btn.gameObject.SetActive(value: false);
			upgradeStas_Gui.BodyDamageValues.check_Img.gameObject.SetActive(value: true);
		}
		else
		{
			float num20 = upgradeStas_Gui.simpleCannon.bodyDamange + UpgradeStats.ReturnBodyDamageValue(num4 - 1);
			float num21 = upgradeStas_Gui.simpleCannon.bodyDamange + UpgradeStats.ReturnBodyDamageValue(num4) - num20;
			upgradeStas_Gui.BodyDamageValues.info_Txt.text = "BodyDamage : " + num20.ToString("F1") + "  <color=red>+" + num21.ToString("F1") + "</color>";
			upgradeStas_Gui.BodyDamageValues.price_Txt.text = string.Empty + UpgradeStats.prices[num4];
		}
		if (num5 >= UpgradeStats.prices.Length)
		{
			float num22 = upgradeStas_Gui.simpleCannon.bulletDamage + UpgradeStats.ReturnDamageValue(num5 - 1);
			upgradeStas_Gui.DamageValues.info_Txt.text = "Damage : " + num22.ToString("F1") + "  <color=red>Maxed</color>";
			upgradeStas_Gui.DamageValues.upgrade_Btn.gameObject.SetActive(value: false);
			upgradeStas_Gui.DamageValues.check_Img.gameObject.SetActive(value: true);
		}
		else
		{
			float num23 = upgradeStas_Gui.simpleCannon.bulletDamage + UpgradeStats.ReturnDamageValue(num5 - 1);
			float num24 = upgradeStas_Gui.simpleCannon.bulletDamage + UpgradeStats.ReturnDamageValue(num5) - num23;
			upgradeStas_Gui.DamageValues.info_Txt.text = "Damage : " + num23.ToString("F1") + "  <color=red>+" + num24.ToString("F1") + "</color>";
			upgradeStas_Gui.DamageValues.price_Txt.text = string.Empty + UpgradeStats.prices[num5];
		}
		if (num6 >= UpgradeStats.prices.Length)
		{
			float num25 = upgradeStas_Gui.simpleCannon.reload + UpgradeStats.ReturnAttackSpeedValue(num6 - 1);
			upgradeStas_Gui.AttackSpeedValues.info_Txt.text = "Attack Speed : " + num25.ToString("F1") + "  <color=red>Maxed</color>";
			upgradeStas_Gui.AttackSpeedValues.upgrade_Btn.gameObject.SetActive(value: false);
			upgradeStas_Gui.AttackSpeedValues.check_Img.gameObject.SetActive(value: true);
		}
		else
		{
			float num26 = upgradeStas_Gui.simpleCannon.reload + UpgradeStats.ReturnAttackSpeedValue(num6 - 1);
			float num27 = upgradeStas_Gui.simpleCannon.reload + UpgradeStats.ReturnAttackSpeedValue(num6) - num26;
			upgradeStas_Gui.AttackSpeedValues.info_Txt.text = "Attack Speed : " + num26.ToString("F1") + "  <color=red>+" + num27.ToString("F1") + "</color>";
			upgradeStas_Gui.AttackSpeedValues.price_Txt.text = string.Empty + UpgradeStats.prices[num6];
		}
		if (num7 >= UpgradeStats.prices.Length)
		{
			float num28 = upgradeStas_Gui.simpleCannon.bulletSpeed + UpgradeStats.ReturnBulletSpeedValue(num7 - 1);
			upgradeStas_Gui.BulletSpeedValues.info_Txt.text = "Bullet Speed : " + num28.ToString("F1") + "  <color=red>Maxed</color>";
			upgradeStas_Gui.BulletSpeedValues.upgrade_Btn.gameObject.SetActive(value: false);
			upgradeStas_Gui.BulletSpeedValues.check_Img.gameObject.SetActive(value: true);
		}
		else
		{
			float num29 = upgradeStas_Gui.simpleCannon.bulletSpeed + UpgradeStats.ReturnBulletSpeedValue(num7 - 1);
			float num30 = upgradeStas_Gui.simpleCannon.bulletSpeed + UpgradeStats.ReturnBulletSpeedValue(num7) - num29;
			upgradeStas_Gui.BulletSpeedValues.info_Txt.text = "Bullet Speed : " + num29.ToString("F1") + "  <color=red>+" + num30.ToString("F1") + "</color>";
			upgradeStas_Gui.BulletSpeedValues.price_Txt.text = string.Empty + UpgradeStats.prices[num7];
		}
		if (num8 >= UpgradeStats.prices.Length)
		{
			float num31 = upgradeStas_Gui.simpleCannon.penetration + UpgradeStats.ReturnBulletPenetrationValue(num8 - 1);
			upgradeStas_Gui.BulletPenetrationValues.info_Txt.text = "Bullet Penetration : " + num31.ToString("F1") + "  <color=red>Maxed</color>";
			upgradeStas_Gui.BulletPenetrationValues.upgrade_Btn.gameObject.SetActive(value: false);
			upgradeStas_Gui.BulletPenetrationValues.check_Img.gameObject.SetActive(value: true);
		}
		else
		{
			float num32 = upgradeStas_Gui.simpleCannon.penetration + UpgradeStats.ReturnBulletPenetrationValue(num8 - 1);
			float num33 = upgradeStas_Gui.simpleCannon.penetration + UpgradeStats.ReturnBulletPenetrationValue(num8) - num32;
			upgradeStas_Gui.BulletPenetrationValues.info_Txt.text = "Bullet Penetration : " + num32.ToString("F1") + "  <color=red>+" + num33.ToString("F1") + "</color>";
			upgradeStas_Gui.BulletPenetrationValues.price_Txt.text = string.Empty + UpgradeStats.prices[num8];
		}
		SetStars();
	}

	private void SetStars()
	{
		float alpha = 0.4f;
		int num = gameController.playerReferencesManager.statsManager.SetUpgradeLevels();
		int num2 = upgradeStas_Gui.StarsCanvasGroup.Length;
		if (PlayerPrefs_Saves.LoadAreStatsMaxed())
		{
			num = num2;
		}
		for (int i = 0; i < num2; i++)
		{
			upgradeStas_Gui.StarsCanvasGroup[i].alpha = alpha;
		}
		for (int j = 0; j < num; j++)
		{
			upgradeStas_Gui.StarsCanvasGroup[j].alpha = 1f;
		}
	}

	public void SaveGameOver()
	{
		PlayerPrefs_Saves.SaveConsumables(gameUi_Manager.Consumables);
		bool flag = false;
		int score = gameUi_Manager.Score;
		if (gameController.ReturnDifficulty() == Difficutly.BEGINNER)
		{
			flag = PlayerPrefs_Saves.SaveBestScoreBEGINNER(score);
		}
		else if (gameController.ReturnDifficulty() == Difficutly.INTERMEDIATE)
		{
			flag = PlayerPrefs_Saves.SaveBestScoreINTERMEDIATE(score);
		}
		else if (gameController.ReturnDifficulty() == Difficutly.RANKED)
		{
			flag = PlayerPrefs_Saves.SaveBestScoreRANKED(score);
			alManager.Synchronize();
		}
		if (flag)
		{
			gameOver_Gui.HighScore.SetActive(value: true);
		}
		else
		{
			gameOver_Gui.HighScore.SetActive(value: false);
		}
		PlayerPrefs.Save();
	}

	public void SetGameOver()
	{
		Interstitial_AdLogic();
		IsRewardedVideo_Available();
		if (gameController.ReturnDifficulty() == Difficutly.BEGINNER)
		{
			gameOver_Gui.bestScore_Txt.text = "Best  " + PrettyScore.BeautifyScore(PlayerPrefs_Saves.LoadBestScoreBEGINNER());
			gameOver_Gui.difficultyImage.sprite = gameOver_Gui.beginner;
		}
		else if (gameController.ReturnDifficulty() == Difficutly.INTERMEDIATE)
		{
			gameOver_Gui.bestScore_Txt.text = "Best  " + PrettyScore.BeautifyScore(PlayerPrefs_Saves.LoadBestScoreINTERMEDIATE());
			gameOver_Gui.difficultyImage.sprite = gameOver_Gui.intermediate;
		}
		else if (gameController.ReturnDifficulty() == Difficutly.RANKED)
		{
			gameOver_Gui.bestScore_Txt.text = "Best  " + PrettyScore.BeautifyScore(PlayerPrefs_Saves.LoadBestScoreRANKED());
			gameOver_Gui.difficultyImage.sprite = gameOver_Gui.ranked;
		}
		gameOver_Gui.score_Txt.text = "Score  " + PrettyScore.BeautifyScore(gameUi_Manager.Score);
		gameOver_Gui.SetRewardNumber(gameUi_Manager.Score);
	}

	public void GameOverBegin()
	{
		SetWhichGuiIsOpen(WhichGuiIsOpen.Between);
		float duration = 0.6f;
		gameUi_Manager.game_Gui.thisCanvasGroup.interactable = false;
		gameUi_Manager.game_Gui.thisCanvasGroup.DOFade(0f, duration).SetEase(Ease.InCirc).OnComplete(() =>
		{
			GameOverEnd();
		});
	}

	private void GameOverEnd()
	{
		SaveGameOver();
		SetGameOver();
		gameUi_Manager.game_Gui.thisPanel.SetActive(value: false);
		float duration = 1.2f;
		float num = 1f;
		gameOver_Gui.thisPanel.SetActive(value: true);
		gameOver_Gui.thisCanvasGroup.interactable = true;
		gameOver_Gui.thisCanvasGroup.alpha = 0f;
		gameOver_Gui.thisCanvasGroup.DOFade(1f, duration).SetDelay(num).SetEase(Ease.OutCirc);
		gameOver_Gui.thisRect.localScale = Vector3.one * 1.2f;
		gameOver_Gui.thisRect.DOScale(Vector3.one, duration).SetDelay(num).SetEase(Ease.OutCirc);
	}

	private void Restart()
	{
		SetWhichGuiIsOpen(WhichGuiIsOpen.CanQuit);
		gameUi_Manager.Consumables = 0;
		gameOver_Gui.thisCanvasGroup.interactable = false;
		SpawnPlayerRestart();
	}

	private void SpawnPlayerRestart()
	{
		bool flag = false;
		while (!flag)
		{
			flag = gameValues_Manager.SetPlayer(gameController.player.gameObject);
		}
		smoothCameraFollow.SetPlayer(gameController.player);
		gameController.player.gameObject.SetActive(value: true);
		gameController.playerReferencesManager.playerMovement.InitializeValues();
		RestartGame();
	}

	private void RestartGame()
	{
		StopCoroutine("RestartGame_CR");
		StartCoroutine("RestartGame_CR");
	}

	private IEnumerator RestartGame_CR()
	{
		float t = 0f;
		float lerpDuration = 0.4f;
		while (t < 1f)
		{
			t += Time.deltaTime / lerpDuration;
			gameOver_Gui.thisCanvasGroup.alpha = Mathf.Lerp(1f, 0f, t);
			yield return null;
		}
		gameOver_Gui.thisPanel.SetActive(value: false);
		gameOver_Gui.thisCanvasGroup.interactable = true;
		gameOver_Gui.thisCanvasGroup.alpha = 1f;
		gameUi_Manager.game_Gui.thisPanel.SetActive(value: true);
		gameUi_Manager.game_Gui.thisCanvasGroup.interactable = true;
		gameUi_Manager.game_Gui.thisCanvasGroup.alpha = 0f;
		t = 0f;
		lerpDuration = 0.4f;
		while (t < 1f)
		{
			t += Time.deltaTime / lerpDuration;
			gameUi_Manager.game_Gui.thisCanvasGroup.alpha = Mathf.Lerp(0f, 1f, t);
			yield return null;
		}
		ResetAdButtons();
	}

	public void Menu()
	{
		SetWhichGuiIsOpen(WhichGuiIsOpen.CanQuit);
		gameUi_Manager.Score = 0;
		gameUi_Manager.Consumables = 0;
		StopCoroutine("Menu_CR");
		StartCoroutine("Menu_CR");
	}

	private IEnumerator Menu_CR()
	{
		animation_Gui.thisPanel.SetActive(value: true);
		float t = 0f;
		float lerpDuration = 0.3f;
		while (t < 1f)
		{
			t += Time.deltaTime / lerpDuration;
			animation_Gui.thisCanvasGroup.alpha = Mathf.Lerp(0f, 1f, Mathf.SmoothStep(0f, 1f, t));
			yield return null;
		}
		gameOver_Gui.thisPanel.SetActive(value: false);
		main_Gui.thisPanel.SetActive(value: true);
		main_Gui.thisCanvasGroup.alpha = 1f;
		main_Gui.thisCanvasGroup.interactable = true;
		t = 0f;
		while (t < 1f)
		{
			t += Time.deltaTime / lerpDuration;
			animation_Gui.thisCanvasGroup.alpha = Mathf.Lerp(1f, 0f, Mathf.SmoothStep(0f, 1f, t));
			yield return null;
		}
		animation_Gui.thisPanel.SetActive(value: false);
		ResetAdButtons();
	}

	public void Revive()
	{
		SetWhichGuiIsOpen(WhichGuiIsOpen.CanQuit);
		gameUi_Manager.Consumables = 0;
		gameOver_Gui.thisCanvasGroup.interactable = false;
		SpawnPlayerRevive();
	}

	private void SpawnPlayerRevive()
	{
		bool flag = false;
		while (!flag)
		{
			flag = gameValues_Manager.SetPlayer(gameController.player.gameObject);
		}
		smoothCameraFollow.SetPlayer(gameController.player);
		gameController.player.gameObject.SetActive(value: true);
		gameController.playerReferencesManager.playerMovement.Revive();
		StopCoroutine("Revive_CR");
		StartCoroutine("Revive_CR");
	}

	private IEnumerator Revive_CR()
	{
		float t = 0f;
		float lerpDuration = 0.4f;
		while (t < 1f)
		{
			t += Time.deltaTime / lerpDuration;
			gameOver_Gui.thisCanvasGroup.alpha = Mathf.Lerp(1f, 0f, t);
			yield return null;
		}
		gameOver_Gui.thisPanel.SetActive(value: false);
		gameOver_Gui.thisCanvasGroup.interactable = true;
		gameOver_Gui.thisCanvasGroup.alpha = 1f;
		gameUi_Manager.game_Gui.thisPanel.SetActive(value: true);
		gameUi_Manager.game_Gui.thisCanvasGroup.interactable = true;
		gameUi_Manager.game_Gui.thisCanvasGroup.alpha = 0f;
		t = 0f;
		lerpDuration = 0.4f;
		while (t < 1f)
		{
			t += Time.deltaTime / lerpDuration;
			gameUi_Manager.game_Gui.thisCanvasGroup.alpha = Mathf.Lerp(0f, 1f, t);
			yield return null;
		}
	}

	private void OpenTutorial()
	{
		SetWhichGuiIsOpen(WhichGuiIsOpen.Tutorial_Gui);
		tutorial_Gui.thisPanel.SetActive(value: true);
	}

	private void CloseTutorial()
	{
		SetWhichGuiIsOpen(WhichGuiIsOpen.CanQuit);
		tutorial_Gui.thisPanel.SetActive(value: false);
	}

	private void TargetTogglesGOs()
	{
		ResetTogglesGOs();
		switch (PlayerPrefs_Settings.LoadTutorialStartMenu())
		{
		case 0:
			tutorial_Gui.controlPanel.SetActive(value: true);
			tutorial_Gui.controlToggleCanvasGroup.alpha = 1f;
			break;
		case 1:
			tutorial_Gui.upgradesPanel.SetActive(value: true);
			tutorial_Gui.upgradesToggleCanvasGroup.alpha = 1f;
			break;
		case 2:
			tutorial_Gui.buffsPanel.SetActive(value: true);
			tutorial_Gui.buffsToggleCanvasGroup.alpha = 1f;
			break;
		}
	}

	private void ResetTogglesGOs()
	{
		tutorial_Gui.controlPanel.SetActive(value: false);
		tutorial_Gui.upgradesPanel.SetActive(value: false);
		tutorial_Gui.buffsPanel.SetActive(value: false);
		float alpha = 0.4f;
		tutorial_Gui.controlToggleCanvasGroup.alpha = alpha;
		tutorial_Gui.upgradesToggleCanvasGroup.alpha = alpha;
		tutorial_Gui.buffsToggleCanvasGroup.alpha = alpha;
	}

	private void ControlPanel(bool status)
	{
		if (status)
		{
			ResetTogglesGOs();
			tutorial_Gui.controlPanel.SetActive(value: true);
			tutorial_Gui.controlToggleCanvasGroup.alpha = 1f;
			PlayerPrefs_Settings.SaveTutorialStartMenu(0);
		}
	}

	private void UpgradesPanel(bool status)
	{
		if (status)
		{
			ResetTogglesGOs();
			tutorial_Gui.upgradesPanel.SetActive(value: true);
			tutorial_Gui.upgradesToggleCanvasGroup.alpha = 1f;
			PlayerPrefs_Settings.SaveTutorialStartMenu(1);
		}
	}

	private void BuffsPanel(bool status)
	{
		if (status)
		{
			ResetTogglesGOs();
			tutorial_Gui.buffsPanel.SetActive(value: true);
			tutorial_Gui.buffsToggleCanvasGroup.alpha = 1f;
			PlayerPrefs_Settings.SaveTutorialStartMenu(2);
		}
	}

	public void UpgradeClicked(BaseUpgrade parent)
	{
		gameController.tutorialUpgrade = parent;
		SetTutorialUpgradesUI(gameController.tutorialUpgrade);
	}

	public void PreviousUpgradeClicked()
	{
		gameController.tutorialUpgrade = gameController.GetUpgradeParent(gameController.tutorialUpgrade);
		if (gameController.tutorialUpgrade != null)
		{
			SetTutorialUpgradesUI(gameController.tutorialUpgrade);
		}
	}

	public void SetTutorialUpgradesUI(BaseUpgrade parent)
	{
		tutorial_Gui.UpgradeButtonParent.btnImg.sprite = parent.sprite;
		tutorial_Gui.UpgradeButtonParent.btnText.text = parent.title;
		BaseUpgrade[] children = gameController.GetAvailableUpgrades(gameController.tutorialUpgrade);
		int num = children.Length;
		for (int i = 0; i < tutorial_Gui.UpgradeButtonsGOs.Length; i++)
		{
			tutorial_Gui.UpgradeButtonsGOs[i].SetActive(value: false);
		}
		float x = tutorial_Gui.UpgradeButtons[0].btnRect.rect.size.x;
		float num2 = 100f;
		float num3 = x * (float)(num - 1) + num2 * (float)(num - 1);
		for (int j = 0; j < num; j++)
		{
			int index = j;
			float x2 = (0f - num3) / 2f + (float)j * (x + num2);
			float y = tutorial_Gui.UpgradeButtonsGOs[j].GetComponent<RectTransform>().localPosition.y;
			float z = 0f;
			tutorial_Gui.UpgradeButtons[j].btn.gameObject.SetActive(value: true);
			tutorial_Gui.UpgradeButtons[j].btnRect.localPosition = new Vector3(x2, y, z);
			tutorial_Gui.UpgradeButtons[j].btnImg.sprite = children[j].sprite;
			tutorial_Gui.UpgradeButtons[j].btnText.text = children[j].title;
			tutorial_Gui.UpgradeButtons[j].btn.onClick.RemoveAllListeners();
			tutorial_Gui.UpgradeButtons[j].btn.onClick.AddListener(() =>
			{
				UpgradeClicked(children[index]);
				audio_Manager.MenuClick();
			});
		}
	}

	private void Loading()
	{
		StopCoroutine("Loading_CR");
		StartCoroutine("Loading_CR");
	}

	private IEnumerator Loading_CR()
	{
		main_Gui.thisPanel.SetActive(value: true);
		settings_Gui.thisPanel.SetActive(value: true);
		aiDifficulty_Gui.thisPanel.SetActive(value: true);
		inApp_Gui.thisPanel.SetActive(value: true);
		gameUi_Manager.game_Gui.thisPanel.SetActive(value: true);
		shopSelect_Gui.thisPanel.SetActive(value: true);
		shop_Gui.thisPanel.SetActive(value: true);
		shopUnlock_Gui.thisPanel.SetActive(value: true);
		upgradeStas_Gui.thisPanel.SetActive(value: true);
		gameOver_Gui.thisPanel.SetActive(value: true);
		tutorial_Gui.thisPanel.SetActive(value: true);
		animation_Gui.thisPanel.SetActive(value: true);
		loading_Gui.thisPanel.SetActive(value: true);
		settings_Gui.thisCanvasGroup.alpha = 0f;
		aiDifficulty_Gui.thisCanvasGroup.alpha = 0f;
		inApp_Gui.thisCanvasGroup.alpha = 0f;
		gameUi_Manager.game_Gui.thisCanvasGroup.alpha = 0f;
		shopSelect_Gui.thisCanvasGroup.alpha = 0f;
		shop_Gui.thisCanvasGroup.alpha = 0f;
		shopUnlock_Gui.thisCanvasGroup.alpha = 0f;
		upgradeStas_Gui.thisCanvasGroup.alpha = 0f;
		gameOver_Gui.thisCanvasGroup.alpha = 0f;
		tutorial_Gui.thisCanvasGroup.alpha = 0f;
		animation_Gui.thisCanvasGroup.alpha = 0f;
		loading_Gui.thisCanvasGroup.alpha = 0f;
		yield return new WaitForSeconds(loading_Gui.Loading_Delay);
		settings_Gui.thisCanvasGroup.alpha = 1f;
		aiDifficulty_Gui.thisCanvasGroup.alpha = 1f;
		inApp_Gui.thisCanvasGroup.alpha = 1f;
		gameUi_Manager.game_Gui.thisCanvasGroup.alpha = 1f;
		shopSelect_Gui.thisCanvasGroup.alpha = 1f;
		shop_Gui.thisCanvasGroup.alpha = 1f;
		shopUnlock_Gui.thisCanvasGroup.alpha = 1f;
		upgradeStas_Gui.thisCanvasGroup.alpha = 1f;
		gameOver_Gui.thisCanvasGroup.alpha = 1f;
		tutorial_Gui.thisCanvasGroup.alpha = 1f;
		animation_Gui.thisCanvasGroup.alpha = 1f;
		loading_Gui.thisCanvasGroup.alpha = 1f;
		settings_Gui.thisPanel.SetActive(value: false);
		aiDifficulty_Gui.thisPanel.SetActive(value: false);
		inApp_Gui.thisPanel.SetActive(value: false);
		gameUi_Manager.game_Gui.thisPanel.SetActive(value: false);
		shopSelect_Gui.thisPanel.SetActive(value: false);
		shop_Gui.thisPanel.SetActive(value: false);
		shopUnlock_Gui.thisPanel.SetActive(value: false);
		upgradeStas_Gui.thisPanel.SetActive(value: false);
		gameOver_Gui.thisPanel.SetActive(value: false);
		tutorial_Gui.thisPanel.SetActive(value: false);
		animation_Gui.thisPanel.SetActive(value: false);
		loading_Gui.thisPanel.SetActive(value: false);
	}

	private void SetWhichGuiIsOpen(WhichGuiIsOpen guiIsOpen)
	{
		whichGuiIsOpen = guiIsOpen;
	}

	private void Android_BackButton()
	{
		switch (whichGuiIsOpen)
		{
		case WhichGuiIsOpen.Between:
			break;
		case WhichGuiIsOpen.CanQuit:
			Application.Quit();
			break;
		case WhichGuiIsOpen.Settings_Gui:
			CloseSettings();
			break;
		case WhichGuiIsOpen.AIDifficulty:
			CloseAIDifficulty();
			break;
		case WhichGuiIsOpen.InApp_Gui:
			CloseInAppGui();
			break;
		case WhichGuiIsOpen.Game_Gui:
			break;
		case WhichGuiIsOpen.ShopSelect_Gui:
			CloseShopSelect();
			break;
		case WhichGuiIsOpen.Shop_Gui:
			CloseShop();
			break;
		case WhichGuiIsOpen.ShopUnlock_Gui:
			CloseShopAfterUnlock();
			break;
		case WhichGuiIsOpen.UpgradeStats_Gui:
			CloseUpgradeStats();
			break;
		case WhichGuiIsOpen.Tutorial_Gui:
			CloseTutorial();
			break;
		}
	}

	private void SetState_RewardedButtons(bool state)
	{
		if (state)
		{
			gameOver_Gui.revive_Btn.gameObject.SetActive(value: true);
			gameOver_Gui.consumables_Btn.gameObject.SetActive(value: true);
		}
		else
		{
			gameOver_Gui.revive_Btn.gameObject.SetActive(value: false);
			gameOver_Gui.consumables_Btn.gameObject.SetActive(value: false);
		}
	}

	public void ResetAdButtons()
	{
		gameOver_Gui.consumables_Btn.GetComponent<CanvasGroup>().interactable = true;
		gameOver_Gui.consumables_Btn.GetComponent<CanvasGroup>().alpha = 1f;
		gameOver_Gui.revive_Btn.GetComponent<CanvasGroup>().interactable = true;
		gameOver_Gui.revive_Btn.GetComponent<CanvasGroup>().alpha = 1f;
	}

	private void AdLogic()
	{
		if (!PlayerPrefs_Saves.LoadCanShowAds())
		{
			RewardedCompleted();
		}
		else if (unityAds_Manager.HasRewardedVideo())
		{
			unityAds_Manager.ShowRewardAds();
		}
		else if (chartboost_Manager.HasRewardedVideo())
		{
			chartboost_Manager.ShowRewardedVideo();
		}
	}

	public void IsRewardedVideo_Available()
	{
		if (!PlayerPrefs_Saves.LoadCanShowAds())
		{
			SetState_RewardedButtons(state: true);
			return;
		}
		bool flag = chartboost_Manager.HasRewardedVideo();
		bool flag2 = unityAds_Manager.HasRewardedVideo();
		if (!flag && !flag2)
		{
			SetState_RewardedButtons(state: false);
		}
		else if (flag || flag2)
		{
			SetState_RewardedButtons(state: true);
		}
	}

	public void RewardedCompleted()
	{
		if (Last_AdButton == LastPressed_AdButton.EarnConsumable)
		{
			CustomEventsManager.Send_VideoConsumables(gameOver_Gui.finalReward, isMulti: false);
			gameOver_Gui.consumables_Btn.GetComponent<CanvasGroup>().interactable = false;
			gameOver_Gui.consumables_Btn.GetComponent<CanvasGroup>().alpha = gameOver_Gui.alphaAdButtons;
			PlayerPrefs_Saves.SaveConsumables(gameOver_Gui.finalReward);
		}
		else if (Last_AdButton == LastPressed_AdButton.Revive)
		{
			CustomEventsManager.Send_VideoRevive(isMulti: false);
			gameOver_Gui.revive_Btn.GetComponent<CanvasGroup>().interactable = false;
			gameOver_Gui.revive_Btn.GetComponent<CanvasGroup>().alpha = gameOver_Gui.alphaAdButtons;
			Revive();
		}
		IsRewardedVideo_Available();
		PlayerPrefs.Save();
	}

	public void PopUpVideo()
	{
		float num = 1f;
		bool flag = gameOver_Gui.revive_Btn.gameObject.activeSelf && gameOver_Gui.revive_Btn.GetComponent<CanvasGroup>().interactable;
		bool flag2 = gameOver_Gui.consumables_Btn.gameObject.activeSelf && gameOver_Gui.consumables_Btn.GetComponent<CanvasGroup>().interactable;
		if (!flag && !flag2)
		{
			return;
		}
		if (popUpVideoCnt == 0)
		{
			if (flag)
			{
				popUpVideo_Gui.title_Text.text = "Revive available!";
				popUpVideo_Gui.info_Text.text = "Watch a small video and keep on playing!";
				popUpVideo_Gui.no_Button.onClick.RemoveAllListeners();
				popUpVideo_Gui.no_Button.onClick.AddListener(() =>
				{
					CustomEventsManager.Send_PopUpVideoRevive(accepted: false, isMulti: false);
					popUpVideo_Gui.parent.gameObject.SetActive(value: false);
				});
				popUpVideo_Gui.yes_Button.onClick.RemoveAllListeners();
				popUpVideo_Gui.yes_Button.onClick.AddListener(() =>
				{
					popUpVideoCnt = 0;
					CustomEventsManager.Send_PopUpVideoRevive(accepted: true, isMulti: false);
					popUpVideo_Gui.parent.gameObject.SetActive(value: false);
					Last_AdButton = LastPressed_AdButton.Revive;
					AdLogic();
					audio_Manager.MenuClick();
				});
			}
			else if (flag2)
			{
				popUpVideo_Gui.title_Text.text = "Free gems!";
				popUpVideo_Gui.info_Text.text = "Watch a small video and get <color=orange>" + gameOver_Gui.finalReward + "</color> free gems!";
				popUpVideo_Gui.no_Button.onClick.RemoveAllListeners();
				popUpVideo_Gui.no_Button.onClick.AddListener(() =>
				{
					CustomEventsManager.Send_PopUpVideoConsumables(accepted: false, isMulti: false);
					popUpVideo_Gui.parent.gameObject.SetActive(value: false);
				});
				popUpVideo_Gui.yes_Button.onClick.RemoveAllListeners();
				popUpVideo_Gui.yes_Button.onClick.AddListener(() =>
				{
					popUpVideoCnt = 0;
					CustomEventsManager.Send_PopUpVideoConsumables(accepted: true, isMulti: false);
					popUpVideo_Gui.parent.gameObject.SetActive(value: false);
					Last_AdButton = LastPressed_AdButton.EarnConsumable;
					AdLogic();
					audio_Manager.MenuClick();
				});
			}
			popUpVideo_Gui.parent_Image.color = new Color(1f, 1f, 1f, 0f);
			popUpVideo_Gui.panel.transform.localScale = new Vector3(0f, 0f, 1f);
			popUpVideo_Gui.parent.SetActive(value: true);
			popUpVideo_Gui.parent_Image.DOFade(0.3f, 0.3f).SetDelay(num);
			popUpVideo_Gui.panel.transform.DOScale(new Vector3(1f, 1f, 1f), 0.3f).SetEase(Ease.InOutQuad).SetDelay(num);
		}
		if (++popUpVideoCnt == 5)
		{
			popUpVideoCnt = 0;
		}
	}

	public void Interstitial_AdLogic()
	{
		if (PlayerPrefs_Saves.LoadCanShowAds())
		{
			roundsCounter++;
			if (!chartboost_Manager.HasInterstitial())
			{
				chartboost_Manager.CacheIntersitial();
			}
			if (!admob_Manager.HasInterstitial())
			{
				admob_Manager.RequestInterstitial();
			}
			if (roundsCounter >= roundsAds || Time.time - lastTimeInterstitial >= timeBetweenInterstitial)
			{
				StopCoroutine("ShowInterstitial_CR");
				StartCoroutine("ShowInterstitial_CR");
				roundsCounter = 0;
				lastTimeInterstitial = Time.time;
			}
		}
	}

	private IEnumerator ShowInterstitial_CR()
	{
		yield return delay;
		bool chartboostHas = chartboost_Manager.HasInterstitial();
		bool admobHas = admob_Manager.HasInterstitial();
		if (chartboostHas && packagesManager.whichStore != App_Stores.Google)
		{
			chartboost_Manager.ShowInterstitial();
		}
		else if (admobHas)
		{
			admob_Manager.ShowInterstitial();
		}
	}

	public void ShowBanner()
	{
		if (PlayerPrefs_Saves.LoadCanShowAds())
		{
			admob_Manager.ShowBanner();
		}
	}

	public void HideBanner()
	{
		admob_Manager.HideBanner();
	}
}

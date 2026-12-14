using System.Collections;
using DG.Tweening;
using UnityEngine;
using UnityEngine.SceneManagement;

public class MPUi_Manager : MonoBehaviour
{
	[Header("References")]
	public GameValues_Manager gameValues_Manager;

	public GameUi_Manager gameUi_Manager;

	public GameController gameController;

	public PlayerPrefs_Players playerPrefs_Players;

	public PackagesManager packagesManager;

	public Audio_Manager audio_Manager;

	public SmoothCameraFollow smoothCameraFollow;

	[Header("Nikos References")]
	public ShareManager shareManager;

	public MessageHandler messageHandler;

	[Header("Main Guis")]
	public MPGameOver_Gui mpGameOver_Gui;

	public Animation_Gui animation_Gui;

	public Loading_Gui loading_Gui;

	public PopUpVideo_Gui mpPopUpVideo_Gui;

	private Chartboost_Manager chartboost_Manager;

	private UnityAds_Manager unityAds_Manager;

	private Admob_Manager admob_Manager;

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
		CanvasInitialize();
		gameUi_Manager.Consumables = 0;
		gameUi_Manager.Score = 0;
		gameUi_Manager.ResetUpgradePanel();
		gameUi_Manager.ResetEnergyBars();
		gameUi_Manager.ResetLevelUpPanel();
		Play();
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

	private void CanvasInitialize()
	{
		mpGameOver_Gui.restart_Btn.onClick.AddListener(() =>
		{
			messageHandler.isGameOverUI = false;
			gameUi_Manager.ResetUpgradePanel();
			gameUi_Manager.ResetEnergyBars();
			gameUi_Manager.ResetLevelUpPanel();
			Restart();
			audio_Manager.MenuClick();
		});
		mpGameOver_Gui.menu_Btn.onClick.AddListener(() =>
		{
			Menu();
			audio_Manager.MenuClick();
		});
		mpGameOver_Gui.rate_Btn.onClick.AddListener(() =>
		{
			CustomEventsManager.Send_RateGameOverButton(isMulti: true);
			gameUi_Manager.Rate();
			audio_Manager.MenuClick();
		});
		mpGameOver_Gui.share_Btn.onClick.AddListener(() =>
		{
			CustomEventsManager.Send_ShareGameOverButton(isMulti: true);
			shareManager.Share(gameUi_Manager.Score);
			audio_Manager.MenuClick();
		});
		mpGameOver_Gui.revive_Btn.onClick.AddListener(() =>
		{
			Last_AdButton = LastPressed_AdButton.Revive;
			AdLogic();
			audio_Manager.MenuClick();
		});
		mpGameOver_Gui.consumables_Btn.onClick.AddListener(() =>
		{
			Last_AdButton = LastPressed_AdButton.EarnConsumable;
			AdLogic();
			audio_Manager.MenuClick();
		});
	}

	private void Play()
	{
		PlayerPrefs_Saves.SaveDifficulty(gameController.ReturnDifficultyUI());
		gameController.SetDifficulty(gameController.ReturnDifficultyUI());
		SetPlayerName();
		SpawnPlayer();
		messageHandler.Begin();
	}

	private void SetPlayerName()
	{
		string text = "War.io";
		if (!PlayerPrefs_Saves.LoadPlayer_Name().TrimEnd().Equals(string.Empty))
		{
			text = PlayerPrefs_Saves.LoadPlayer_Name();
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
		StartGame();
	}

	private void StartGame()
	{
		StopCoroutine("StartGame_CR");
		StartCoroutine("StartGame_CR");
	}

	private IEnumerator StartGame_CR()
	{
		gameUi_Manager.game_Gui.thisPanel.SetActive(value: true);
		gameUi_Manager.game_Gui.thisCanvasGroup.interactable = true;
		gameUi_Manager.game_Gui.thisCanvasGroup.alpha = 0f;
		float t = 0f;
		float lerpDuration = 0.4f;
		while (t < 1f)
		{
			t += Time.deltaTime / lerpDuration;
			gameUi_Manager.game_Gui.thisCanvasGroup.alpha = Mathf.Lerp(0f, 1f, t);
			yield return null;
		}
	}

	public void SaveGameOver()
	{
		PlayerPrefs_Saves.SaveConsumables(gameUi_Manager.Consumables);
		bool flag = false;
		if (PlayerPrefs_Saves.SaveBestScoreMP(gameUi_Manager.Score))
		{
			mpGameOver_Gui.HighScore.SetActive(value: true);
		}
		else
		{
			mpGameOver_Gui.HighScore.SetActive(value: false);
		}
		PlayerPrefs.Save();
	}

	public void SetGameOver()
	{
		Interstitial_AdLogic();
		IsRewardedVideo_Available();
		mpGameOver_Gui.score_Txt.text = "Score  " + PrettyScore.BeautifyScore(gameUi_Manager.Score);
		mpGameOver_Gui.bestScore_Txt.text = "Best  " + PrettyScore.BeautifyScore(PlayerPrefs_Saves.LoadBestScoreMP());
		mpGameOver_Gui.SetRewardNumber(gameUi_Manager.Score);
	}

	public void GameOverBegin()
	{
		SetWhichGuiIsOpen(WhichGuiIsOpen.Between);
		messageHandler.isGameOverUI = true;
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
		mpGameOver_Gui.thisPanel.SetActive(value: true);
		mpGameOver_Gui.thisCanvasGroup.interactable = true;
		mpGameOver_Gui.thisCanvasGroup.alpha = 0f;
		mpGameOver_Gui.thisCanvasGroup.DOFade(1f, duration).SetDelay(num).SetEase(Ease.OutCirc);
		mpGameOver_Gui.thisRect.localScale = Vector3.one * 1.2f;
		mpGameOver_Gui.thisRect.DOScale(Vector3.one, duration).SetDelay(num).SetEase(Ease.OutCirc);
		PopUpVideo();
	}

	private void Restart()
	{
		SetWhichGuiIsOpen(WhichGuiIsOpen.CanQuit);
		gameUi_Manager.Consumables = 0;
		mpGameOver_Gui.thisCanvasGroup.interactable = false;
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
			mpGameOver_Gui.thisCanvasGroup.alpha = Mathf.Lerp(1f, 0f, t);
			yield return null;
		}
		mpGameOver_Gui.thisPanel.SetActive(value: false);
		mpGameOver_Gui.thisCanvasGroup.interactable = true;
		mpGameOver_Gui.thisCanvasGroup.alpha = 1f;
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
		PlayerPrefs_Saves.SaveBestScoreMP(gameUi_Manager.Score);
		SetWhichGuiIsOpen(WhichGuiIsOpen.CanQuit);
		gameUi_Manager.Score = 0;
		gameUi_Manager.Consumables = 0;
		NetworkUtils.Disconnect();
		SceneManager.LoadScene("MainScene");
	}

	public void Revive()
	{
		SetWhichGuiIsOpen(WhichGuiIsOpen.CanQuit);
		gameUi_Manager.Consumables = 0;
		mpGameOver_Gui.thisCanvasGroup.interactable = false;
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
			mpGameOver_Gui.thisCanvasGroup.alpha = Mathf.Lerp(1f, 0f, t);
			yield return null;
		}
		mpGameOver_Gui.thisPanel.SetActive(value: false);
		mpGameOver_Gui.thisCanvasGroup.interactable = true;
		mpGameOver_Gui.thisCanvasGroup.alpha = 1f;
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

	private void Loading()
	{
		StopCoroutine("Loading_CR");
		StartCoroutine("Loading_CR");
	}

	private IEnumerator Loading_CR()
	{
		gameUi_Manager.game_Gui.thisPanel.SetActive(value: true);
		mpGameOver_Gui.thisPanel.SetActive(value: true);
		animation_Gui.thisPanel.SetActive(value: true);
		loading_Gui.thisPanel.SetActive(value: true);
		gameUi_Manager.game_Gui.thisCanvasGroup.alpha = 0f;
		mpGameOver_Gui.thisCanvasGroup.alpha = 0f;
		animation_Gui.thisCanvasGroup.alpha = 0f;
		loading_Gui.thisCanvasGroup.alpha = 0f;
		yield return new WaitForSeconds(loading_Gui.Loading_Delay);
		gameUi_Manager.game_Gui.thisCanvasGroup.alpha = 1f;
		mpGameOver_Gui.thisCanvasGroup.alpha = 1f;
		animation_Gui.thisCanvasGroup.alpha = 1f;
		loading_Gui.thisCanvasGroup.alpha = 1f;
		gameUi_Manager.game_Gui.thisPanel.SetActive(value: false);
		mpGameOver_Gui.thisPanel.SetActive(value: false);
		animation_Gui.thisPanel.SetActive(value: false);
		loading_Gui.thisPanel.SetActive(value: false);
	}

	private void SetWhichGuiIsOpen(WhichGuiIsOpen guiIsOpen)
	{
		whichGuiIsOpen = guiIsOpen;
	}

	private void Android_BackButton()
	{
		WhichGuiIsOpen whichGuiIsOpen = this.whichGuiIsOpen;
		if (whichGuiIsOpen != WhichGuiIsOpen.Between && whichGuiIsOpen == WhichGuiIsOpen.CanQuit)
		{
			Menu();
		}
	}

	private void SetState_RewardedButtons(bool state)
	{
		if (state)
		{
			mpGameOver_Gui.revive_Btn.gameObject.SetActive(value: true);
			mpGameOver_Gui.consumables_Btn.gameObject.SetActive(value: true);
		}
		else
		{
			mpGameOver_Gui.revive_Btn.gameObject.SetActive(value: false);
			mpGameOver_Gui.consumables_Btn.gameObject.SetActive(value: false);
		}
	}

	public void ResetAdButtons()
	{
		mpGameOver_Gui.consumables_Btn.GetComponent<CanvasGroup>().interactable = true;
		mpGameOver_Gui.consumables_Btn.GetComponent<CanvasGroup>().alpha = 1f;
		mpGameOver_Gui.revive_Btn.GetComponent<CanvasGroup>().interactable = true;
		mpGameOver_Gui.revive_Btn.GetComponent<CanvasGroup>().alpha = 1f;
	}

	private void AdLogic()
	{
		if (!PlayerPrefs_Saves.LoadCanShowAds())
		{
			RewardedCompleted();
		}
		else if (chartboost_Manager.HasRewardedVideo())
		{
			chartboost_Manager.ShowRewardedVideo();
		}
		else if (unityAds_Manager.HasRewardedVideo())
		{
			unityAds_Manager.ShowRewardAds();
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
			CustomEventsManager.Send_VideoConsumables(mpGameOver_Gui.finalReward, isMulti: true);
			mpGameOver_Gui.consumables_Btn.GetComponent<CanvasGroup>().interactable = false;
			mpGameOver_Gui.consumables_Btn.GetComponent<CanvasGroup>().alpha = mpGameOver_Gui.alphaAdButtons;
			PlayerPrefs_Saves.SaveConsumables(mpGameOver_Gui.finalReward);
		}
		else if (Last_AdButton == LastPressed_AdButton.Revive)
		{
			CustomEventsManager.Send_VideoRevive(isMulti: true);
			mpGameOver_Gui.revive_Btn.GetComponent<CanvasGroup>().interactable = false;
			mpGameOver_Gui.revive_Btn.GetComponent<CanvasGroup>().alpha = mpGameOver_Gui.alphaAdButtons;
			Revive();
		}
		IsRewardedVideo_Available();
		PlayerPrefs.Save();
	}

	public void PopUpVideo()
	{
		float num = 1f;
		bool flag = mpGameOver_Gui.revive_Btn.gameObject.activeSelf && mpGameOver_Gui.revive_Btn.GetComponent<CanvasGroup>().interactable;
		bool flag2 = mpGameOver_Gui.consumables_Btn.gameObject.activeSelf && mpGameOver_Gui.consumables_Btn.GetComponent<CanvasGroup>().interactable;
		if (!flag && !flag2)
		{
			return;
		}
		if (popUpVideoCnt == 0)
		{
			if (flag)
			{
				mpPopUpVideo_Gui.title_Text.text = "Revive available!";
				mpPopUpVideo_Gui.info_Text.text = "Watch a small video and keep on playing!";
				mpPopUpVideo_Gui.no_Button.onClick.RemoveAllListeners();
				mpPopUpVideo_Gui.no_Button.onClick.AddListener(() =>
				{
					CustomEventsManager.Send_PopUpVideoRevive(accepted: false, isMulti: true);
					mpPopUpVideo_Gui.parent.gameObject.SetActive(value: false);
				});
				mpPopUpVideo_Gui.yes_Button.onClick.RemoveAllListeners();
				mpPopUpVideo_Gui.yes_Button.onClick.AddListener(() =>
				{
					CustomEventsManager.Send_PopUpVideoRevive(accepted: true, isMulti: true);
					mpPopUpVideo_Gui.parent.gameObject.SetActive(value: false);
					Last_AdButton = LastPressed_AdButton.Revive;
					AdLogic();
					audio_Manager.MenuClick();
				});
			}
			else if (flag2)
			{
				mpPopUpVideo_Gui.title_Text.text = "Free gems!";
				mpPopUpVideo_Gui.info_Text.text = "Watch a small video and get <color=orange>" + mpGameOver_Gui.finalReward + "</color> free gems!";
				mpPopUpVideo_Gui.no_Button.onClick.RemoveAllListeners();
				mpPopUpVideo_Gui.no_Button.onClick.AddListener(() =>
				{
					CustomEventsManager.Send_PopUpVideoConsumables(accepted: false, isMulti: true);
					mpPopUpVideo_Gui.parent.gameObject.SetActive(value: false);
				});
				mpPopUpVideo_Gui.yes_Button.onClick.RemoveAllListeners();
				mpPopUpVideo_Gui.yes_Button.onClick.AddListener(() =>
				{
					CustomEventsManager.Send_PopUpVideoConsumables(accepted: true, isMulti: true);
					mpPopUpVideo_Gui.parent.gameObject.SetActive(value: false);
					Last_AdButton = LastPressed_AdButton.EarnConsumable;
					AdLogic();
					audio_Manager.MenuClick();
				});
			}
			mpPopUpVideo_Gui.parent_Image.color = new Color(1f, 1f, 1f, 0f);
			mpPopUpVideo_Gui.panel.transform.localScale = new Vector3(0f, 0f, 1f);
			mpPopUpVideo_Gui.parent.SetActive(value: true);
			mpPopUpVideo_Gui.parent_Image.DOFade(0.3f, 0.3f).SetDelay(num);
			mpPopUpVideo_Gui.panel.transform.DOScale(new Vector3(1f, 1f, 1f), 0.3f).SetEase(Ease.InOutQuad).SetDelay(num);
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
}

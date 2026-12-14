using System.Collections.Generic;
using UnityEngine;

public class UpgradeManager : MonoBehaviour
{
	public AllReferencesManager localReferencesManager;

	[Header("BUFFS")]
	public GameObject buffDamage;

	public GameObject buffSpeed;

	public GameObject buffHealth;

	public GameObject buffHeal;

	[HideInInspector]
	public BaseUpgrade currentBaseUpgrade;

	[HideInInspector]
	public BuffInfo currentBuff;

	[HideInInspector]
	public float exp;

	[HideInInspector]
	public int level = 1;

	[HideInInspector]
	public int maxLevel;

	private float expForNextLevel;

	private int currentStage = -1;

	private CannonInfo currentCanon;

	private int maxUpgrades = 60;

	private int countUpgrades;

	private int maxed = 10;

	private int upgradesLeft;

	private int MAX_HEALTH;

	private int HEALTH_REGEN;

	private int BODY_DAMAGE;

	private int BULLET_SPEED;

	private int BULLET_DAMAGE;

	private int RELOAD;

	private int MOVEMENT_SPEED;

	private int PENETRATION;

	[Header("DEBUG")]
	public bool levelUp;

	public bool die;

	public bool maxedLevel;

	public bool delayMaxedLevel;

	private void Awake()
	{
		maxLevel = 70;
		if (delayMaxedLevel)
		{
			Invoke("Test", 3f);
		}
	}

	private void Test()
	{
		maxedLevel = true;
	}

	private void Update()
	{
		if (localReferencesManager.isPlayer)
		{
			if (Input.GetKeyDown(KeyCode.L))
			{
				levelUp = true;
			}
			if (Input.GetKeyDown(KeyCode.M))
			{
				maxedLevel = true;
			}
			if (Input.GetKeyDown(KeyCode.O))
			{
				die = true;
			}
		}
		if (levelUp)
		{
			levelUp = false;
			Debug_EarnLevel(1);
		}
		if (die)
		{
			die = false;
			Debug_Die();
		}
		if (maxedLevel)
		{
			maxedLevel = false;
			Debug_EarnLevel(maxLevel - level);
		}
	}

	public void OnBecameInvisible()
	{
		if (localReferencesManager.isAI && currentBaseUpgrade.cannonType == CannonType.MOB_GENERATING_CANNONS)
		{
			localReferencesManager.mobGeneratingManager.Stop();
		}
	}

	public void OnBecameVisible()
	{
		if (localReferencesManager.isAI && currentBaseUpgrade.cannonType == CannonType.MOB_GENERATING_CANNONS)
		{
			localReferencesManager.mobGeneratingManager.Begin();
		}
	}

	public void Revive()
	{
		if (currentBaseUpgrade.cannonType == CannonType.MOB_GENERATING_CANNONS)
		{
			localReferencesManager.mobGeneratingManager.Begin();
		}
		ApplyBuffParticles();
	}

	public void Reset()
	{
		RemoveBuffParticles();
		currentBuff = null;
		currentStage = -1;
		countUpgrades = 0;
		upgradesLeft = 0;
		expForNextLevel = 0f;
		exp = 0f;
		level = 1;
		if (localReferencesManager.isPlayer)
		{
			localReferencesManager.gameUi_Manager.game_Gui.upgradesLeftText.text = upgradesLeft + string.Empty;
		}
		ResetUpgrades();
		FixScale();
		SetBaseUpgrade(localReferencesManager.gameController.GetFirstUpgrade());
	}

	private void ResetUpgrades()
	{
		MAX_HEALTH = 0;
		HEALTH_REGEN = 0;
		BODY_DAMAGE = 0;
		BULLET_SPEED = 0;
		BULLET_DAMAGE = 0;
		RELOAD = 0;
		MOVEMENT_SPEED = 0;
		PENETRATION = 0;
	}

	public void Upgrade(UpgradeType type)
	{
		if (upgradesLeft <= 0)
		{
			return;
		}
		if (type == UpgradeType.MAX_HEALTH && MAX_HEALTH < maxed)
		{
			UpgradeMaxHealth(1, onlyStats: false);
		}
		else if (type == UpgradeType.HEALTH_REGEN && HEALTH_REGEN < maxed)
		{
			UpgradeHealthRegen(1, onlyStats: false);
		}
		else if (type == UpgradeType.BODY_DAMAGE && BODY_DAMAGE < maxed)
		{
			UpgradeBodyDamage(1, onlyStats: false);
		}
		else if (type == UpgradeType.BULLET_SPEED && BULLET_SPEED < maxed)
		{
			UpgradeBulletSpeed(1, onlyStats: false);
		}
		else if (type == UpgradeType.BULLET_DAMAGE && BULLET_DAMAGE < maxed)
		{
			UpgradeBulletDamage(1, onlyStats: false);
		}
		else if (type == UpgradeType.RELOAD && RELOAD < maxed)
		{
			UpgradeReload(1, onlyStats: false);
		}
		else if (type == UpgradeType.MOVEMENT_SPEED && MOVEMENT_SPEED < maxed)
		{
			UpgradeMovementSpeed(1, onlyStats: false);
		}
		else
		{
			if (type != UpgradeType.PENETRATION || PENETRATION >= maxed)
			{
				return;
			}
			UpgradePenetration(1, onlyStats: false);
		}
		DecreaseUpgradesLeft();
		CheckMaxDisableButtons();
	}

	public void RegainUpgrades()
	{
		UpgradeMaxHealth(MAX_HEALTH, onlyStats: true);
		UpgradeHealthRegen(HEALTH_REGEN, onlyStats: true);
		UpgradeBodyDamage(BODY_DAMAGE, onlyStats: true);
		UpgradeBulletSpeed(BULLET_SPEED, onlyStats: true);
		UpgradeBulletDamage(BULLET_DAMAGE, onlyStats: true);
		UpgradeReload(RELOAD, onlyStats: true);
		UpgradeMovementSpeed(MOVEMENT_SPEED, onlyStats: true);
		UpgradePenetration(PENETRATION, onlyStats: true);
	}

	private void UpgradeMaxHealth(int amount, bool onlyStats)
	{
		localReferencesManager.statsManager.IncreaseHealth((float)amount * currentBaseUpgrade.upgradeMaxHealth);
		if (!onlyStats)
		{
			MAX_HEALTH += amount;
			if (localReferencesManager.playerMovement != null)
			{
				localReferencesManager.gameUi_Manager.game_Gui.maxHealthBar.value = MAX_HEALTH;
			}
		}
	}

	private void UpgradeHealthRegen(int amount, bool onlyStats)
	{
		localReferencesManager.statsManager.IncreaseHealthRegen((float)amount * currentBaseUpgrade.upgradeHealthRegen);
		if (!onlyStats)
		{
			HEALTH_REGEN += amount;
			if (localReferencesManager.playerMovement != null)
			{
				localReferencesManager.gameUi_Manager.game_Gui.healthRegenBar.value = HEALTH_REGEN;
			}
		}
	}

	private void UpgradeBodyDamage(int amount, bool onlyStats)
	{
		localReferencesManager.statsManager.IncreaseBodyDamage((float)amount * currentBaseUpgrade.upgradeBodyDamange);
		if (!onlyStats)
		{
			BODY_DAMAGE += amount;
			if (localReferencesManager.playerMovement != null)
			{
				localReferencesManager.gameUi_Manager.game_Gui.bodyDamageBar.value = BODY_DAMAGE;
			}
		}
	}

	private void UpgradeBulletSpeed(int amount, bool onlyStats)
	{
		localReferencesManager.statsManager.IncreaseBulletSpeed((float)amount * currentBaseUpgrade.upgradeBulletSpeed);
		if (!onlyStats)
		{
			BULLET_SPEED += amount;
			if (localReferencesManager.playerMovement != null)
			{
				localReferencesManager.gameUi_Manager.game_Gui.bulletSpeedBar.value = BULLET_SPEED;
			}
		}
	}

	private void UpgradeBulletDamage(int amount, bool onlyStats)
	{
		localReferencesManager.statsManager.IncreaseBulletDamage((float)amount * currentBaseUpgrade.upgradeBulletDamage);
		if (!onlyStats)
		{
			BULLET_DAMAGE += amount;
			if (localReferencesManager.playerMovement != null)
			{
				localReferencesManager.gameUi_Manager.game_Gui.bulletDamageBar.value = BULLET_DAMAGE;
			}
		}
	}

	private void UpgradeReload(int amount, bool onlyStats)
	{
		localReferencesManager.statsManager.IncreaseReload((float)amount * currentBaseUpgrade.upgradeReload);
		if (!onlyStats)
		{
			RELOAD += amount;
			if (localReferencesManager.playerMovement != null)
			{
				localReferencesManager.gameUi_Manager.game_Gui.reloadBar.value = RELOAD;
			}
		}
	}

	private void UpgradeMovementSpeed(int amount, bool onlyStats)
	{
		localReferencesManager.statsManager.IncreaseMovementSpeed((float)amount * currentBaseUpgrade.upgradeMovementSpeed);
		if (!onlyStats)
		{
			MOVEMENT_SPEED += amount;
			if (localReferencesManager.playerMovement != null)
			{
				localReferencesManager.gameUi_Manager.game_Gui.movementSpeedBar.value = MOVEMENT_SPEED;
			}
		}
	}

	private void UpgradePenetration(int amount, bool onlyStats)
	{
		localReferencesManager.statsManager.IncreasePenetration((float)amount * currentBaseUpgrade.upgradePenetration);
		if (!onlyStats)
		{
			PENETRATION += amount;
			if (localReferencesManager.playerMovement != null)
			{
				localReferencesManager.gameUi_Manager.game_Gui.penetrationBar.value = PENETRATION;
			}
		}
	}

	private void IncreaseUpgradesLeft()
	{
		if (countUpgrades >= maxUpgrades)
		{
			return;
		}
		upgradesLeft++;
		if (localReferencesManager.isPlayer)
		{
			localReferencesManager.gameUi_Manager.game_Gui.upgradesLeftText.text = upgradesLeft + string.Empty;
			if (localReferencesManager.gameUi_Manager.stateClose)
			{
				localReferencesManager.gameUi_Manager.LevelUpPanelAnimation();
			}
		}
		countUpgrades++;
	}

	private void DecreaseUpgradesLeft()
	{
		upgradesLeft--;
		if (localReferencesManager.playerMovement != null)
		{
			localReferencesManager.gameUi_Manager.game_Gui.upgradesLeftText.text = upgradesLeft + string.Empty;
			if (upgradesLeft == 0 && !localReferencesManager.gameUi_Manager.stateClose)
			{
				localReferencesManager.gameUi_Manager.LevelUpPanelAnimation();
			}
		}
	}

	public void SetExp(float exp)
	{
		if (this.exp < exp)
		{
			EarnExp(exp - this.exp);
		}
	}

	public void EarnExp(float exp)
	{
		if (localReferencesManager.isAI && localReferencesManager.gameController.playerReferencesManager.upgradeManager.level + 10 < maxLevel && this.exp + exp >= localReferencesManager.gameController.GetTotalExpForLevel(localReferencesManager.gameController.playerReferencesManager.upgradeManager.level + 10))
		{
			return;
		}
		this.exp += exp;
		if (localReferencesManager.isPlayer)
		{
			localReferencesManager.playerMovement.SetExp(this.exp);
		}
		else if (localReferencesManager.isAI)
		{
			localReferencesManager.aiMovement.SetExp(this.exp);
		}
		expForNextLevel += exp;
		bool flag;
		do
		{
			flag = false;
			if (localReferencesManager.isPlayer)
			{
				if (level < maxLevel)
				{
					localReferencesManager.gameUi_Manager.game_Gui.expSlider.value = (int)expForNextLevel;
				}
				else
				{
					localReferencesManager.gameUi_Manager.game_Gui.expSlider.value = 0f;
				}
			}
			if (expForNextLevel >= localReferencesManager.gameController.ExpPerLevel(level))
			{
				expForNextLevel -= localReferencesManager.gameController.ExpPerLevel(level);
				flag = true;
				LevelUp();
			}
		}
		while (flag);
	}

	private void LevelUp()
	{
		if (level == maxLevel)
		{
			return;
		}
		level++;
		FixScale();
		if (!localReferencesManager.isOnlinePlayer)
		{
			localReferencesManager.statsManager.IncreaseHealth(10f);
			if (level == 2)
			{
				IncreaseUpgradesLeft();
				IncreaseUpgradesLeft();
			}
			else if (level > 50)
			{
				if (level % 2 == 0)
				{
					IncreaseUpgradesLeft();
				}
			}
			else
			{
				IncreaseUpgradesLeft();
			}
		}
		if (localReferencesManager.isPlayer)
		{
			localReferencesManager.playerMovement.LevelUp();
		}
		else if (localReferencesManager.isAI)
		{
			localReferencesManager.aiMovement.LevelUp();
		}
		if (!localReferencesManager.isOnlinePlayer)
		{
			CheckForBaseUpgradeOrBuff();
		}
	}

	private void CheckForBaseUpgradeOrBuff()
	{
		bool flag = true;
		if (((level >= 15 && currentStage <= 0) || (level >= 30 && currentStage <= 1) || (level >= 45 && currentStage <= 2)) && NextBaseUpgrade())
		{
			flag = false;
		}
		if (level >= 60 && (currentBuff == null || currentBuff.type == BuffType.NOTHING) && flag)
		{
			NextBuff();
		}
	}

	private bool NextBaseUpgrade()
	{
		bool result;
		if (localReferencesManager.isPlayer)
		{
			BaseUpgrade[] availableUpgrades = localReferencesManager.gameController.GetAvailableUpgrades(currentBaseUpgrade);
			if (availableUpgrades.Length > 0)
			{
				result = true;
				localReferencesManager.gameUi_Manager.OpenUpgradesButtons(availableUpgrades);
			}
			else
			{
				result = false;
			}
		}
		else if (localReferencesManager.isAI)
		{
			BaseUpgrade randomUpgrade = localReferencesManager.gameController.GetRandomUpgrade(currentBaseUpgrade);
			if (randomUpgrade != null)
			{
				result = true;
				SetBaseUpgrade(randomUpgrade);
			}
			else
			{
				result = false;
			}
		}
		else
		{
			result = false;
		}
		return result;
	}

	public void SetBaseUpgrade(BaseUpgrade bu)
	{
		currentStage++;
		currentBaseUpgrade = bu;
		SetCanons(bu.name);
		if (currentBaseUpgrade.cannonType == CannonType.MOB_GENERATING_CANNONS)
		{
			if (!localReferencesManager.isOnlinePlayer)
			{
				localReferencesManager.mobGeneratingManager.Stop();
				if (localReferencesManager.isPlayer || (localReferencesManager.isAI && localReferencesManager.visibilityManager.isVisible))
				{
					localReferencesManager.mobGeneratingManager.Begin();
				}
			}
		}
		else
		{
			if (!localReferencesManager.isOnlinePlayer)
			{
				localReferencesManager.mobGeneratingManager.Stop();
			}
			localReferencesManager.shootManager.SetCanons(currentCanon);
		}
		if (localReferencesManager.isPlayer)
		{
			localReferencesManager.smoothCameraFollow.IncreaseFieldOfView(currentBaseUpgrade.FOV);
			if (AllReferencesManager.isMulti)
			{
				localReferencesManager.multiplayerController.Send_Upgrade(currentBaseUpgrade.name);
			}
		}
		if (!localReferencesManager.isOnlinePlayer)
		{
			localReferencesManager.statsManager.InitializeStats();
			RegainUpgrades();
			ApplyBuff();
			localReferencesManager.statsManager.IncreaseHealth(10f * (float)level);
			CheckForBaseUpgradeOrBuff();
		}
	}

	public void SetCanons(string ID)
	{
		if (currentCanon != null)
		{
			currentCanon.parent.SetActive(value: false);
		}
		Transform transform = base.transform.GetChild(0).GetChild(0).Find(ID);
		transform.gameObject.SetActive(value: true);
		Transform[] array = new Transform[transform.childCount];
		for (int i = 0; i < array.Length; i++)
		{
			array[i] = transform.GetChild(i);
		}
		Transform[] array2 = new Transform[array.Length];
		for (int j = 0; j < array.Length; j++)
		{
			array2[j] = array[j].GetChild(0);
		}
		currentCanon = new CannonInfo(transform.gameObject, array, array2);
	}

	private void NextBuff()
	{
		if (localReferencesManager.isPlayer)
		{
			localReferencesManager.gameUi_Manager.OpenBuffsButtons(localReferencesManager.gameController.GetAvailableBuffs());
		}
		else if (localReferencesManager.isAI)
		{
			BuffInfo randomBuff = localReferencesManager.gameController.GetRandomBuff();
			SetBuff(randomBuff);
		}
	}

	public void SetBuff(BuffInfo buff)
	{
		currentBuff = buff;
		ApplyBuff();
	}

	private void ApplyBuff()
	{
		if (currentBuff == null || currentBuff.type == BuffType.NOTHING)
		{
			return;
		}
		if (!localReferencesManager.isOnlinePlayer)
		{
			localReferencesManager.statsManager.ApplyBuff(currentBuff);
			if (AllReferencesManager.isMulti)
			{
				localReferencesManager.multiplayerController.Send_Buff(currentBuff.ID);
			}
		}
		ApplyBuffParticles();
	}

	private void ApplyBuffParticles()
	{
		if (currentBuff != null && currentBuff.type != BuffType.NOTHING)
		{
			if (currentBuff.type == BuffType.DAMAGE)
			{
				buffDamage.SetActive(value: true);
			}
			else if (currentBuff.type == BuffType.SPEED)
			{
				buffSpeed.SetActive(value: true);
			}
			else if (currentBuff.type == BuffType.HEALTH)
			{
				buffHealth.SetActive(value: true);
			}
			else if (currentBuff.type == BuffType.HEAL)
			{
				buffHeal.SetActive(value: true);
			}
		}
	}

	private void RemoveBuffParticles()
	{
		buffDamage.SetActive(value: false);
		buffSpeed.SetActive(value: false);
		buffHealth.SetActive(value: false);
		buffHeal.SetActive(value: false);
	}

	private void FixScale()
	{
		float num = 0.011f * (float)(level - 1);
		if (num > 0.5f)
		{
			num = 0.5f;
		}
		localReferencesManager.thisTr.localScale = Vector3.one * (0.5f + num);
	}

	private void CheckMaxDisableButtons()
	{
		if (MAX_HEALTH == maxed && localReferencesManager.playerMovement != null)
		{
			localReferencesManager.gameUi_Manager.game_Gui.maxHealthButton.interactable = false;
		}
		if (HEALTH_REGEN == maxed && localReferencesManager.playerMovement != null)
		{
			localReferencesManager.gameUi_Manager.game_Gui.healthRegenButton.interactable = false;
		}
		if (BODY_DAMAGE == maxed && localReferencesManager.playerMovement != null)
		{
			localReferencesManager.gameUi_Manager.game_Gui.bodyDamageButton.interactable = false;
		}
		if (BULLET_SPEED == maxed && localReferencesManager.playerMovement != null)
		{
			localReferencesManager.gameUi_Manager.game_Gui.bulletSpeedButton.interactable = false;
		}
		if (BULLET_DAMAGE == maxed && localReferencesManager.playerMovement != null)
		{
			localReferencesManager.gameUi_Manager.game_Gui.bulletDamageButton.interactable = false;
		}
		if (RELOAD == maxed && localReferencesManager.playerMovement != null)
		{
			localReferencesManager.gameUi_Manager.game_Gui.reloadButton.interactable = false;
		}
		if (MOVEMENT_SPEED == maxed && localReferencesManager.playerMovement != null)
		{
			localReferencesManager.gameUi_Manager.game_Gui.movementSpeedButton.interactable = false;
		}
		if (PENETRATION == maxed && localReferencesManager.playerMovement != null)
		{
			localReferencesManager.gameUi_Manager.game_Gui.penetrationButton.interactable = false;
		}
	}

	public List<UpgradeType> GetAvailableUpgrades()
	{
		List<UpgradeType> list = new List<UpgradeType>();
		if (MAX_HEALTH < maxed)
		{
			list.Add(UpgradeType.MAX_HEALTH);
		}
		if (HEALTH_REGEN < maxed)
		{
			list.Add(UpgradeType.HEALTH_REGEN);
		}
		if (BODY_DAMAGE < maxed)
		{
			list.Add(UpgradeType.BODY_DAMAGE);
		}
		if (BULLET_SPEED < maxed)
		{
			list.Add(UpgradeType.BULLET_SPEED);
		}
		if (BULLET_DAMAGE < maxed)
		{
			list.Add(UpgradeType.BULLET_DAMAGE);
		}
		if (RELOAD < maxed)
		{
			list.Add(UpgradeType.RELOAD);
		}
		if (MOVEMENT_SPEED < maxed && Random.Range(0f, 1f) >= 0.5f)
		{
			list.Add(UpgradeType.MOVEMENT_SPEED);
		}
		if (MOVEMENT_SPEED < maxed)
		{
			list.Add(UpgradeType.PENETRATION);
		}
		return list;
	}

	public void Debug_EarnLevel(int levels)
	{
		int num = level;
		for (int i = 0; i < levels; i++)
		{
			EarnExp(localReferencesManager.gameController.ExpPerLevel(num + i));
		}
	}

	public void Debug_Die()
	{
		if (localReferencesManager.isPlayer)
		{
			localReferencesManager.playerMovement.Die();
		}
		else if (localReferencesManager.isAI)
		{
			localReferencesManager.aiMovement.Die();
		}
		if (AllReferencesManager.isMulti)
		{
			localReferencesManager.multiplayerController.Send_Died(0, 0);
		}
	}
}

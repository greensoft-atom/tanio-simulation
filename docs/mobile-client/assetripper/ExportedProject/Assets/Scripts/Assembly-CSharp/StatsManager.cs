using System.Collections;
using UnityEngine;

public class StatsManager : MonoBehaviour
{
	[Header("References")]
	public AllReferencesManager localReferencesManager;

	[Header("Enemies Health Bar")]
	public GameObject canvasEnemy;

	public Transform healthBarEnemy;

	public GameObject star1;

	public GameObject star2;

	public GameObject star3;

	[HideInInspector]
	public bool neverDie;

	[HideInInspector]
	public float penalty;

	private float _maxHealth;

	private float _healthRegen;

	private float _bodyDamange;

	private float _bulletSpeed;

	private float _bulletDamage;

	private float _reload;

	private float _movementSpeed;

	private float _penetration;

	private float mass = 1f;

	private float drag = 2f;

	private bool isDead;

	[Header("DEBUG")]
	public bool unbeatable;

	private int maxHealthUpgradeLevel;

	private int damageUpgradeLevel;

	private int speedUpgradeLevel;

	private int bodyDamageUpgradeLevel;

	private int healUpgradeLevel;

	private int attackSpeedUpgradeLevel;

	private int bulletSpeedUpgradeLevel;

	private int penetrationUpgradeLevel;

	[HideInInspector]
	public int stars;

	private BuffInfo currentBuff;

	private float easyPenalty = 0.75f;

	private int easyPenaltyEndLevel = 30;

	private float hardPenalty = -0.25f;

	private float hardPenaltyEndTime = 300f;

	private WaitForSeconds waitHealthRegen = new WaitForSeconds(5f);

	public float bulletTime { get; set; }

	public float maxVelocity { get; set; }

	public float health { get; set; }

	public float healthPercent
	{
		get
		{
			return health / maxHealth;
		}
	}

	public float maxHealth
	{
		get
		{
			return ApplyMultipliers(_maxHealth, UpgradeType.MAX_HEALTH);
		}
	}

	public float healthRegen
	{
		get
		{
			return ApplyMultipliers(_healthRegen, UpgradeType.HEALTH_REGEN);
		}
	}

	public float bodyDamange
	{
		get
		{
			return ApplyMultipliers(_bodyDamange, UpgradeType.BODY_DAMAGE);
		}
	}

	public float bulletSpeed
	{
		get
		{
			return ApplyMultipliers(_bulletSpeed, UpgradeType.BULLET_SPEED);
		}
	}

	public float bulletDamage
	{
		get
		{
			return ApplyMultipliers(_bulletDamage, UpgradeType.BULLET_DAMAGE);
		}
	}

	public float reload
	{
		get
		{
			return ApplyMultipliers(_reload, UpgradeType.RELOAD);
		}
	}

	public float timeBetweenSots
	{
		get
		{
			if (reload > 0f)
			{
				return 1f / reload;
			}
			return 1f;
		}
	}

	public float movementSpeed
	{
		get
		{
			return ApplyMultipliers(_movementSpeed, UpgradeType.MOVEMENT_SPEED);
		}
	}

	public float penetration
	{
		get
		{
			return ApplyMultipliers(_penetration, UpgradeType.PENETRATION);
		}
	}

	private void Awake()
	{
		bulletTime = 5f;
		if (localReferencesManager.isPlayer)
		{
			localReferencesManager.visibilityManager.isVisible = true;
			SetUpgradeLevels();
		}
	}

	private void Start()
	{
		maxVelocity = (movementSpeed + localReferencesManager.upgradeManager.currentBaseUpgrade.shootForce) / mass / drag;
	}

	public void OnBecameInvisible()
	{
		if (localReferencesManager.isAI)
		{
			localReferencesManager.visibilityManager.isVisible = false;
			canvasEnemy.SetActive(false);
		}
	}

	public void OnBecameVisible()
	{
		if (localReferencesManager.isAI)
		{
			localReferencesManager.visibilityManager.isVisible = true;
			canvasEnemy.SetActive(true);
			CheckResetSlider();
			localReferencesManager.aiMovement.SetExp(localReferencesManager.upgradeManager.exp);
		}
	}

	public void InitializeStats()
	{
		if (health != health)
		{
			ResetHealth();
		}
		float num = health / maxHealth;
		_maxHealth = localReferencesManager.upgradeManager.currentBaseUpgrade.maxHealth;
		health = maxHealth * num;
		_healthRegen = localReferencesManager.upgradeManager.currentBaseUpgrade.healthRegen;
		_bodyDamange = localReferencesManager.upgradeManager.currentBaseUpgrade.bodyDamange;
		_bulletSpeed = localReferencesManager.upgradeManager.currentBaseUpgrade.bulletSpeed;
		_bulletDamage = localReferencesManager.upgradeManager.currentBaseUpgrade.bulletDamage;
		_reload = localReferencesManager.upgradeManager.currentBaseUpgrade.reload;
		_movementSpeed = localReferencesManager.upgradeManager.currentBaseUpgrade.movementSpeed;
		_penetration = localReferencesManager.upgradeManager.currentBaseUpgrade.penetration;
	}

	public void ResetHealth()
	{
		health = maxHealth;
		CheckResetSlider();
		StopCoroutine("HealthRegen");
	}

	public void Reset()
	{
		currentBuff = null;
		InitializeStats();
		ResetHealth();
	}

	public void ResetDead()
	{
		isDead = false;
	}

	public int SetUpgradeLevels()
	{
		if (localReferencesManager.isAI)
		{
			maxHealthUpgradeLevel = localReferencesManager.gameController.GetDifficulty_StatsUpgradeLevel();
			damageUpgradeLevel = localReferencesManager.gameController.GetDifficulty_StatsUpgradeLevel();
			speedUpgradeLevel = localReferencesManager.gameController.GetDifficulty_StatsUpgradeLevel();
			bodyDamageUpgradeLevel = localReferencesManager.gameController.GetDifficulty_StatsUpgradeLevel();
			healUpgradeLevel = localReferencesManager.gameController.GetDifficulty_StatsUpgradeLevel();
			attackSpeedUpgradeLevel = localReferencesManager.gameController.GetDifficulty_StatsUpgradeLevel();
			bulletSpeedUpgradeLevel = localReferencesManager.gameController.GetDifficulty_StatsUpgradeLevel();
			penetrationUpgradeLevel = localReferencesManager.gameController.GetDifficulty_StatsUpgradeLevel();
		}
		else if (localReferencesManager.isPlayer)
		{
			star1 = localReferencesManager.gameUi_Manager.game_Gui.star1;
			star2 = localReferencesManager.gameUi_Manager.game_Gui.star2;
			star3 = localReferencesManager.gameUi_Manager.game_Gui.star3;
			if (PlayerPrefs_Saves.LoadAreStatsMaxed())
			{
				penetrationUpgradeLevel = (bulletSpeedUpgradeLevel = (attackSpeedUpgradeLevel = (healUpgradeLevel = (bodyDamageUpgradeLevel = (speedUpgradeLevel = (damageUpgradeLevel = (maxHealthUpgradeLevel = UpgradeStats.prices.Length - 1)))))));
			}
			else
			{
				maxHealthUpgradeLevel = PlayerPrefs_Saves.LoadHealthLvL();
				damageUpgradeLevel = PlayerPrefs_Saves.LoadDamageLvL();
				speedUpgradeLevel = PlayerPrefs_Saves.LoadSpeedLvL();
				bodyDamageUpgradeLevel = PlayerPrefs_Saves.LoadBodyDamageLvL();
				healUpgradeLevel = PlayerPrefs_Saves.LoadHealLvL();
				attackSpeedUpgradeLevel = PlayerPrefs_Saves.LoadAttackSpeedLvL();
				bulletSpeedUpgradeLevel = PlayerPrefs_Saves.LoadBulletSpeedLvL();
				penetrationUpgradeLevel = PlayerPrefs_Saves.LoadBulletPenetrationLvL();
			}
		}
		int num = maxHealthUpgradeLevel + damageUpgradeLevel + speedUpgradeLevel + bodyDamageUpgradeLevel + healUpgradeLevel + attackSpeedUpgradeLevel + bulletSpeedUpgradeLevel + penetrationUpgradeLevel;
		if (num == 8 * (localReferencesManager.gameController.maxUpgradeStats - 1))
		{
			star1.SetActive(false);
			star2.SetActive(false);
			star3.SetActive(true);
			stars = 3;
		}
		else if (num >= 8 * (localReferencesManager.gameController.maxUpgradeStats - 1) / 2)
		{
			star1.SetActive(false);
			star3.SetActive(false);
			star2.SetActive(true);
			stars = 2;
		}
		else if (num > 0)
		{
			star3.SetActive(false);
			star2.SetActive(false);
			star1.SetActive(true);
			stars = 1;
		}
		return stars;
	}

	public float TakeDamage(float dmg, Vector3 direction, float force)
	{
		if (isDead)
		{
			return 0f;
		}
		if (unbeatable)
		{
			return 0f;
		}
		if (neverDie)
		{
			return 0f;
		}
		if (localReferencesManager.isPlayer)
		{
			localReferencesManager.playerMovement.DamageTween();
		}
		else if (localReferencesManager.isAI)
		{
			localReferencesManager.aiMovement.DamageTween();
		}
		direction.y = 0f;
		localReferencesManager.thisRb.AddForce(force * direction.normalized, ForceMode.Impulse);
		health -= dmg;
		if (health < 0f)
		{
			health = 0f;
		}
		CheckChangeSlider();
		if (health > 0f)
		{
			StopCoroutine("HealthRegen");
			if (base.gameObject.activeSelf)
			{
				StartCoroutine("HealthRegen");
			}
			return 0f;
		}
		isDead = true;
		return localReferencesManager.upgradeManager.exp + 10f;
	}

	public void IncreaseHealth(float amount)
	{
		if (health != health)
		{
			ResetHealth();
		}
		float num = health / maxHealth;
		_maxHealth += amount;
		health = maxHealth * num;
		CheckResetSlider();
	}

	public void IncreaseHealthRegen(float amount)
	{
		_healthRegen += amount;
	}

	public void IncreaseBodyDamage(float amount)
	{
		_bodyDamange += amount;
	}

	public void IncreaseBulletSpeed(float amount)
	{
		_bulletSpeed += amount;
	}

	public void IncreaseBulletDamage(float amount)
	{
		_bulletDamage += amount;
	}

	public void IncreaseReload(float amount)
	{
		_reload += amount;
	}

	public void IncreaseMovementSpeed(float amount)
	{
		_movementSpeed += amount;
		maxVelocity = (movementSpeed + localReferencesManager.upgradeManager.currentBaseUpgrade.shootForce) / mass / drag;
	}

	public void IncreasePenetration(float amount)
	{
		_penetration += amount;
	}

	public void ApplyBuff(BuffInfo buff)
	{
		float num = maxHealth * buff.maxHealth;
		health += num;
		currentBuff = buff;
		InitSlider();
	}

	public float ApplyMultipliers(float val, UpgradeType type)
	{
		float val2 = val;
		val2 = ApplyBuff(val2, type);
		val2 = ApplyUpgradedStats(val2, type);
		val2 = ApplyPenalty(val2);
		return ApplyDifficulty(val2);
	}

	public float ApplyBuff(float val, UpgradeType type)
	{
		float num = val;
		if (currentBuff != null && currentBuff.type != BuffType.NOTHING)
		{
			switch (type)
			{
			case UpgradeType.MAX_HEALTH:
				num += num * currentBuff.maxHealth;
				break;
			case UpgradeType.HEALTH_REGEN:
				num += num * currentBuff.healthRegen;
				break;
			case UpgradeType.BODY_DAMAGE:
				num += num * currentBuff.bodyDamange;
				break;
			case UpgradeType.BULLET_DAMAGE:
				num += num * currentBuff.bulletDamage;
				break;
			case UpgradeType.BULLET_SPEED:
				num += num * currentBuff.bulletSpeed;
				break;
			case UpgradeType.MOVEMENT_SPEED:
				num += num * currentBuff.movementSpeed;
				break;
			case UpgradeType.PENETRATION:
				num += num * currentBuff.penetration;
				break;
			case UpgradeType.RELOAD:
				num += num * currentBuff.reload;
				break;
			}
		}
		return num;
	}

	public float ApplyPenalty(float val)
	{
		if (localReferencesManager.isPlayer)
		{
			penalty = 0f;
		}
		else
		{
			SetPenalty();
		}
		return val - val * penalty;
	}

	public void SetPenalty()
	{
		if (localReferencesManager.isAI)
		{
			if (localReferencesManager.gameController.hittedMaxLevelTime == 0f)
			{
				penalty = Mathf.Lerp(easyPenalty, 0f, (float)localReferencesManager.upgradeManager.level / (float)easyPenaltyEndLevel);
			}
			else
			{
				penalty = Mathf.Lerp(0f, hardPenalty, (Time.time - localReferencesManager.gameController.hittedMaxLevelTime) / hardPenaltyEndTime);
			}
		}
	}

	public float ApplyDifficulty(float val)
	{
		if (localReferencesManager.isPlayer)
		{
			return val;
		}
		return val * localReferencesManager.gameController.GetDifficulty_StatsMultiplayer();
	}

	public float ApplyUpgradedStats(float val, UpgradeType type)
	{
		float num = val;
		switch (type)
		{
		case UpgradeType.MAX_HEALTH:
			num += UpgradeStats.ReturnHealthValue(maxHealthUpgradeLevel);
			break;
		case UpgradeType.BODY_DAMAGE:
			num += UpgradeStats.ReturnBodyDamageValue(bodyDamageUpgradeLevel);
			break;
		case UpgradeType.BULLET_DAMAGE:
			num += UpgradeStats.ReturnDamageValue(damageUpgradeLevel);
			break;
		case UpgradeType.MOVEMENT_SPEED:
			num += UpgradeStats.ReturnSpeedValue(speedUpgradeLevel);
			break;
		case UpgradeType.HEALTH_REGEN:
			num += UpgradeStats.ReturnHealValue(healUpgradeLevel);
			break;
		case UpgradeType.RELOAD:
			num += UpgradeStats.ReturnAttackSpeedValue(attackSpeedUpgradeLevel);
			break;
		case UpgradeType.BULLET_SPEED:
			num += UpgradeStats.ReturnBulletSpeedValue(bulletSpeedUpgradeLevel);
			break;
		case UpgradeType.PENETRATION:
			num += UpgradeStats.ReturnBulletPenetrationValue(penetrationUpgradeLevel);
			break;
		}
		return num;
	}

	private void CheckChangeSlider()
	{
		if (!(localReferencesManager.aiMovement != null) || localReferencesManager.visibilityManager.isVisible)
		{
			if (localReferencesManager.isPlayer)
			{
				localReferencesManager.gameUi_Manager.game_Gui.healthSlider.value = (int)health;
				localReferencesManager.gameUi_Manager.game_Gui.healthText.text = (int)health + "/" + (int)maxHealth;
			}
			else if (localReferencesManager.isAI)
			{
				Vector3 localScale = healthBarEnemy.localScale;
				float x = health / maxHealth;
				healthBarEnemy.localScale = new Vector3(x, localScale.y, localScale.z);
			}
		}
	}

	private void CheckResetSlider()
	{
		if (!localReferencesManager.isAI || localReferencesManager.visibilityManager.isVisible)
		{
			InitSlider();
		}
	}

	private void InitSlider()
	{
		if (localReferencesManager.isPlayer)
		{
			localReferencesManager.gameUi_Manager.game_Gui.healthSlider.maxValue = (int)maxHealth;
			localReferencesManager.gameUi_Manager.game_Gui.healthSlider.value = (int)health;
			localReferencesManager.gameUi_Manager.game_Gui.healthText.text = (int)health + "/" + (int)maxHealth;
		}
		else if (localReferencesManager.isAI)
		{
			Vector3 localScale = healthBarEnemy.localScale;
			float x = health / maxHealth;
			healthBarEnemy.localScale = new Vector3(x, localScale.y, localScale.z);
		}
	}

	private IEnumerator HealthRegen()
	{
		yield return waitHealthRegen;
		while (health < maxHealth)
		{
			yield return null;
			health += healthRegen * Time.deltaTime * maxHealth / 100f;
			if (health > maxHealth)
			{
				health = maxHealth;
			}
			CheckChangeSlider();
		}
	}
}

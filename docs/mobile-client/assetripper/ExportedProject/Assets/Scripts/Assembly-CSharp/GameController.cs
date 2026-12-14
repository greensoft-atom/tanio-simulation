using System;
using System.Collections;
using System.Collections.Generic;
using System.Linq;
using TMPro;
using UnityEngine;

public class GameController : MonoBehaviour
{
	public class CustomLevel
	{
		public int level;

		public float exp;

		public CustomLevel(int level, float exp)
		{
			this.level = level;
			this.exp = exp;
		}
	}

	[HideInInspector]
	public Dictionary<string, BulletInfo> bulletsInRoom = new Dictionary<string, BulletInfo>();

	[HideInInspector]
	public Dictionary<string, MobInfo> mobsInRoom = new Dictionary<string, MobInfo>();

	[HideInInspector]
	public Dictionary<string, GameObject> bulletsAndMobsInRoom = new Dictionary<string, GameObject>();

	private int bullet_mob_counter = 99;

	private int bullet_mob_counter_multi;

	public BaseUpgrade[] baseUpgrades;

	public BuffInfo[] buffs;

	private AIEnemies_Manager aiEnemies_Manager;

	private string currentDifficulty;

	private string currentDifficultyUI;

	private CustomLevel[] customLevels = new CustomLevel[7]
	{
		new CustomLevel(9, 250f),
		new CustomLevel(19, 1500f),
		new CustomLevel(29, 5000f),
		new CustomLevel(39, 10000f),
		new CustomLevel(49, 20000f),
		new CustomLevel(59, 35000f),
		new CustomLevel(69, 60000f)
	};

	[Header("UI")]
	public TextMeshProUGUI[] playersTexts;

	[Header("VALUES")]
	public float shootY;

	public float huntDistance;

	public float shapeDistance;

	public LayerMask shapesLayer;

	[Header("Player Values")]
	public Transform player;

	public AllReferencesManager playerReferencesManager;

	[HideInInspector]
	public int maxUpgradeStats = 5;

	[HideInInspector]
	public Transform[] Enemies;

	[HideInInspector]
	public float hittedMaxLevelTime;

	[HideInInspector]
	public BaseUpgrade tutorialUpgrade;

	private UnityEngine.Object lockOBJ = new UnityEngine.Object();

	private WaitForSeconds wait_1 = new WaitForSeconds(1f);

	private float minDistance = 30f;

	private float maxDistance = 50f;

	private int minAI;

	private int maxAI = 5;

	private Vector3 targetPos = Vector3.zero;

	private void Awake()
	{
		currentDifficulty = PlayerPrefs_Saves.LoadDifficulty();
		currentDifficultyUI = currentDifficulty;
		if (!currentDifficulty.Equals(Difficutly.RANKED))
		{
			PlayerPrefs_Saves.SaveDifficulty(Difficutly.RANKED);
			SetDifficulty(Difficutly.RANKED);
			PlayerPrefs.Save();
		}
		player.gameObject.SetActive(false);
		tutorialUpgrade = GetFirstUpgrade();
	}

	private void Start()
	{
		if (!AllReferencesManager.isMulti)
		{
			aiEnemies_Manager = GameObject.FindGameObjectWithTag("AIEnemies_Manager").GetComponent<AIEnemies_Manager>();
			StartCoroutine("RefreshScores_AI");
			StartCoroutine("RefreshAI");
		}
		else
		{
			StartCoroutine("RefreshScores_Multi");
		}
	}

	public void HittedMaxLevel(bool hitted)
	{
		if (hitted)
		{
			hittedMaxLevelTime = Time.time;
		}
		else
		{
			hittedMaxLevelTime = 0f;
		}
	}

	public int GetNextBulletID()
	{
		lock (lockOBJ)
		{
			bullet_mob_counter++;
			if (!AllReferencesManager.isMulti)
			{
				return bullet_mob_counter;
			}
			return Convert.ToInt32(string.Format("{0}{1}", NetworkUtils.localPlayerID, bullet_mob_counter));
		}
	}

	public int GetNextMultiplayerBulletID()
	{
		return ++bullet_mob_counter_multi;
	}

	public void AddBullet(string key, BulletInfo value)
	{
		if (!bulletsInRoom.ContainsKey(key))
		{
			bulletsInRoom.Add(key, value);
			lock (bulletsAndMobsInRoom)
			{
				bulletsAndMobsInRoom.Add(key, value.gameObject);
			}
		}
	}

	public void AddMob(string key, MobInfo value)
	{
		if (mobsInRoom.ContainsKey(key))
		{
			return;
		}
		mobsInRoom.Add(key, value);
		if (!bulletsAndMobsInRoom.ContainsKey(key))
		{
			lock (bulletsAndMobsInRoom)
			{
				bulletsAndMobsInRoom.Add(key, value.gameObject);
			}
		}
	}

	public void DisableBullet(string key)
	{
		if (!bulletsAndMobsInRoom.ContainsKey(key))
		{
			int num = int.Parse(key);
			foreach (KeyValuePair<string, BulletInfo> item in bulletsInRoom)
			{
				if (item.Value.ID == num)
				{
					key = item.Key;
					break;
				}
			}
		}
		if (bulletsAndMobsInRoom.ContainsKey(key))
		{
			bulletsAndMobsInRoom[key].SetActive(false);
		}
		else
		{
			DebugCanvas.Log("GameController DisableBullet does not contail key");
		}
	}

	public void SetDifficulty(string difficulty)
	{
		currentDifficulty = difficulty;
	}

	public float GetDifficulty_StatsMultiplayer()
	{
		float result = 1f;
		if (currentDifficulty == Difficutly.BEGINNER)
		{
			result = 0.75f;
		}
		else if (currentDifficulty == Difficutly.INTERMEDIATE)
		{
			result = 1f;
		}
		else if (currentDifficulty == Difficutly.RANKED)
		{
			result = 1.25f;
		}
		return result;
	}

	public Quaternion GetDifficulty_RandomLookDir()
	{
		Vector3 euler = Vector3.zero;
		if (currentDifficulty == Difficutly.BEGINNER)
		{
			euler = new Vector3(0f, UnityEngine.Random.Range(-20f, 20f), 0f);
		}
		else if (currentDifficulty == Difficutly.INTERMEDIATE)
		{
			euler = new Vector3(0f, UnityEngine.Random.Range(-10f, 10f), 0f);
		}
		else if (currentDifficulty == Difficutly.RANKED)
		{
			euler = Vector3.zero;
		}
		return Quaternion.Euler(euler);
	}

	public float GetDifficulty_RunSpeedMultiplier(float distance)
	{
		float result = 1f;
		if (currentDifficulty == Difficutly.BEGINNER)
		{
			result = ((!(distance <= 12f)) ? 0.5f : 0.7f);
		}
		else if (currentDifficulty == Difficutly.INTERMEDIATE)
		{
			result = ((distance <= 6f) ? 0.8f : ((distance <= 12f) ? 0.7f : ((!(distance <= 20f)) ? 0.5f : 0.6f)));
		}
		else if (currentDifficulty == Difficutly.RANKED)
		{
			return result = 1f;
		}
		return result;
	}

	public int GetDifficulty_StatsUpgradeLevel()
	{
		int result = 0;
		if (currentDifficulty == Difficutly.INTERMEDIATE)
		{
			result = UnityEngine.Random.Range(0, 3);
		}
		else if (currentDifficulty == Difficutly.RANKED)
		{
			result = UnityEngine.Random.Range(0, maxUpgradeStats);
		}
		return result;
	}

	public string ReturnDifficulty()
	{
		return currentDifficulty;
	}

	public string ReturnDifficultyUI()
	{
		return currentDifficultyUI;
	}

	public void SetDifficultyUI(string difficultyUI)
	{
		currentDifficultyUI = difficultyUI;
	}

	public BaseUpgrade GetFirstUpgrade()
	{
		for (int i = 0; i < baseUpgrades.Length; i++)
		{
			if (baseUpgrades[i].parent == string.Empty)
			{
				return baseUpgrades[i];
			}
		}
		return baseUpgrades[0];
	}

	public BaseUpgrade GetRandomUpgrade(BaseUpgrade bu)
	{
		List<BaseUpgrade> list = new List<BaseUpgrade>();
		string text = bu.name;
		for (int i = 0; i < baseUpgrades.Length; i++)
		{
			if (baseUpgrades[i].parent == text)
			{
				list.Add(baseUpgrades[i]);
			}
		}
		if (list.Count == 0)
		{
			return null;
		}
		return list[UnityEngine.Random.Range(0, list.Count)];
	}

	public BaseUpgrade[] GetAvailableUpgrades(BaseUpgrade bu)
	{
		if (bu == null)
		{
			return null;
		}
		List<BaseUpgrade> list = new List<BaseUpgrade>();
		string text = bu.name;
		for (int i = 0; i < baseUpgrades.Length; i++)
		{
			if (baseUpgrades[i].parent == text)
			{
				list.Add(baseUpgrades[i]);
			}
		}
		return list.ToArray();
	}

	public BaseUpgrade GetUpgradeParent(BaseUpgrade bu)
	{
		if (bu == null)
		{
			return null;
		}
		string parent = bu.parent;
		if (parent == null)
		{
			return null;
		}
		for (int i = 0; i < baseUpgrades.Length; i++)
		{
			if (baseUpgrades[i].name == parent)
			{
				return baseUpgrades[i];
			}
		}
		return null;
	}

	public BaseUpgrade GetUpgradeByName(string name)
	{
		for (int i = 0; i < baseUpgrades.Length; i++)
		{
			if (baseUpgrades[i].name.Equals(name))
			{
				return baseUpgrades[i];
			}
		}
		DebugCanvas.Log("GetUpgradeByName IS NULL");
		return null;
	}

	public BuffInfo GetRandomBuff()
	{
		return buffs[UnityEngine.Random.Range(0, buffs.Length)];
	}

	public BuffInfo[] GetAvailableBuffs()
	{
		return buffs;
	}

	public BuffInfo GetBuffByID(int ID)
	{
		for (int i = 0; i < buffs.Length; i++)
		{
			if (buffs[i].ID == ID)
			{
				return buffs[i];
			}
		}
		return null;
	}

	public float ExpPerLevel(int level)
	{
		CustomLevel customLevel = customLevels[0];
		int num = 0;
		for (int i = 0; i < customLevels.Length; i++)
		{
			if (level <= customLevels[i].level)
			{
				num = i;
				customLevel = customLevels[i];
				break;
			}
		}
		float num2 = 0f;
		int num3 = 0;
		if (num > 0)
		{
			num2 += customLevels[num - 1].exp;
			num3 += customLevels[num - 1].level;
		}
		float exp = customLevel.exp - num2;
		int level2 = customLevel.level - num3;
		float magicNumber = GetMagicNumber(level2, exp);
		return magicNumber * (float)(level - num3);
	}

	private float GetMagicNumber(int level, float exp)
	{
		return exp / ((float)level / 2f * (float)(level + 1));
	}

	public float GetTotalExpForLevel(int level)
	{
		float num = 0f;
		for (int i = 0; i < level; i++)
		{
			num += ExpPerLevel(i);
		}
		return num;
	}

	private IEnumerator RefreshAI()
	{
		while (true)
		{
			yield return wait_1;
			if (player != null)
			{
				targetPos = player.position;
			}
			IOrderedEnumerable<KeyValuePair<string, AIMovement>> items = aiEnemies_Manager.EnemiesAI.OrderBy((KeyValuePair<string, AIMovement> pair) => Vector3.Distance(pair.Value.referencesManager.thisTr.position, targetPos));
			int counter = 0;
			foreach (KeyValuePair<string, AIMovement> item in items)
			{
				AIMovement aimovement = item.Value;
				float dist = Vector3.Distance(aimovement.referencesManager.thisTr.position, targetPos);
				if (dist <= minDistance || (dist <= maxDistance && counter < maxAI) || counter < minAI)
				{
					aimovement.canPlay = true;
					counter++;
				}
				else
				{
					aimovement.canPlay = false;
				}
			}
		}
	}

	private IEnumerator RefreshScores_AI()
	{
		while (true)
		{
			yield return wait_1;
			IOrderedEnumerable<KeyValuePair<string, AIMovement>> items = aiEnemies_Manager.EnemiesAI.OrderByDescending((KeyValuePair<string, AIMovement> pair) => pair.Value.referencesManager.upgradeManager.exp);
			float playerScore = playerReferencesManager.upgradeManager.exp;
			int i = 0;
			bool playerdAdded = false;
			foreach (KeyValuePair<string, AIMovement> item in items)
			{
				AIMovement aimovement = item.Value;
				if (playerScore >= aimovement.referencesManager.upgradeManager.exp && !playerdAdded)
				{
					playerdAdded = true;
					playersTexts[i].text = playerReferencesManager.playerMovement.displayName + " [" + PrettyScore.BeautifyScore(playerScore) + "]";
					i++;
					if (i >= 10)
					{
						break;
					}
				}
				playersTexts[i].text = aimovement.displayName + " [" + PrettyScore.BeautifyScore(aimovement.referencesManager.upgradeManager.exp) + "]";
				i++;
				if (i >= 10)
				{
					break;
				}
			}
			if (!playerdAdded && i < 10)
			{
				playersTexts[i].text = playerReferencesManager.playerMovement.displayName + " [" + PrettyScore.BeautifyScore(playerScore) + "]";
				i++;
			}
			for (int num = i; num < 10; num++)
			{
				playersTexts[num].text = string.Empty;
			}
		}
	}

	private IEnumerator RefreshScores_Multi()
	{
		while (true)
		{
			yield return wait_1;
			IOrderedEnumerable<KeyValuePair<int, PlayerInfo>> items = NetworkUtils.PlayersInRoom.OrderByDescending((KeyValuePair<int, PlayerInfo> pair) => pair.Value.referencesManager.upgradeManager.exp);
			float playerScore = playerReferencesManager.upgradeManager.exp;
			int i = 0;
			bool playerdAdded = false;
			foreach (KeyValuePair<int, PlayerInfo> item in items)
			{
				PlayerInfo playerInfo = item.Value;
				if (!playerdAdded && playerScore >= playerInfo.referencesManager.upgradeManager.exp)
				{
					playerdAdded = true;
					playersTexts[i].text = NetworkUtils.localPlayerName + " [" + PrettyScore.BeautifyScore(playerScore) + "]";
					i++;
					if (i >= 10)
					{
						break;
					}
				}
				playersTexts[i].text = playerInfo.displayName + " [" + PrettyScore.BeautifyScore(playerInfo.referencesManager.upgradeManager.exp) + "]";
				i++;
				if (i >= 10)
				{
					break;
				}
			}
			if (!playerdAdded && i < 10)
			{
				playersTexts[i].text = NetworkUtils.localPlayerName + " [" + PrettyScore.BeautifyScore(playerScore) + "]";
				i++;
			}
			for (int num = i; num < 10; num++)
			{
				playersTexts[num].text = string.Empty;
			}
		}
	}
}

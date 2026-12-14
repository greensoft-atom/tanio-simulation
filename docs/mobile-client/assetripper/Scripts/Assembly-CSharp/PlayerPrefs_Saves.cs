using UnityEngine;

public class PlayerPrefs_Saves
{
	private const string Consumables = "Consumables";

	private const string CanShowAds = "CanShowAds";

	private const string AreStatsMaxed = "AreStatsMaxed";

	private const string LockedPlayers = "LockedPlayers";

	private const string LockedClassicPlayers = "LockedClassicPlayers";

	private const string LockedLegendaryPlayers = "LockedLegendaryPlayers";

	private const string LockedHatsPlayers = "LockedHatsPlayers";

	private const string PlayerName = "PlayerName";

	private const string Difficutly = "Difficutly";

	private const string BestScoreBEGINNER = "BestScoreBEGINNER";

	private const string BestScoreINTERMEDIATE = "BestScoreINTERMEDIATE";

	private const string BestScoreRANKED = "BestScoreRANKED";

	private const string BestScoreMP = "BestScoreMP";

	private const string HealthLvL = "HealthLvL";

	private const string HealLvL = "HealLvL";

	private const string SpeedLvL = "SpeedLvL";

	private const string BodyDamageLvL = "BodyDamageLvL";

	private const string DamageLvL = "DamageLvL";

	private const string AttackSpeedLvL = "AttackSpeedLvL";

	private const string BulletSpeedLvL = "BulletSpeedLvL";

	private const string BulletPenetrationLvL = "BulletPenetrationLvL";

	private const string ServerRegion = "ServerRegion";

	private const string RunOnlyOnce = "RunOnlyOnce";

	public static void Saves_Creation()
	{
		int num = 0;
		if (!PlayerPrefs.HasKey("Consumables"))
		{
			PlayerPrefs.SetInt("Consumables", 0);
			num++;
		}
		if (!PlayerPrefs.HasKey("CanShowAds"))
		{
			SaveCanShowAds(status: true);
			num++;
		}
		if (!PlayerPrefs.HasKey("AreStatsMaxed"))
		{
			SaveAreStatsMaxed(status: false);
			num++;
		}
		if (!PlayerPrefs.HasKey("LockedPlayers"))
		{
			SaveLockedPlayers(status: true);
			num++;
		}
		if (!PlayerPrefs.HasKey("LockedClassicPlayers"))
		{
			SaveLockedClassicPlayers(status: true);
			num++;
		}
		if (!PlayerPrefs.HasKey("LockedLegendaryPlayers"))
		{
			SaveLockedLegendaryPlayers(status: true);
			num++;
		}
		if (!PlayerPrefs.HasKey("LockedHatsPlayers"))
		{
			SaveLockedHatsPlayers(status: true);
			num++;
		}
		if (!PlayerPrefs.HasKey("PlayerName"))
		{
			SavePlayer_Name(string.Empty);
			num++;
		}
		if (!PlayerPrefs.HasKey("Difficutly"))
		{
			PlayerPrefs.SetString("Difficutly", "RANKED");
			num++;
		}
		if (!PlayerPrefs.HasKey("BestScoreBEGINNER"))
		{
			PlayerPrefs.SetInt("BestScoreBEGINNER", 0);
			num++;
		}
		if (!PlayerPrefs.HasKey("BestScoreINTERMEDIATE"))
		{
			PlayerPrefs.SetInt("BestScoreINTERMEDIATE", PlayerPrefs.GetInt("BestScore"));
			num++;
		}
		if (!PlayerPrefs.HasKey("BestScoreRANKED"))
		{
			PlayerPrefs.SetInt("BestScoreRANKED", 0);
			num++;
		}
		if (!PlayerPrefs.HasKey("BestScoreMP"))
		{
			PlayerPrefs.SetInt("BestScoreMP", 0);
			num++;
		}
		if (!PlayerPrefs.HasKey("HealthLvL"))
		{
			PlayerPrefs.SetInt("HealthLvL", 0);
			num++;
		}
		if (!PlayerPrefs.HasKey("HealLvL"))
		{
			PlayerPrefs.SetInt("HealLvL", 0);
			num++;
		}
		if (!PlayerPrefs.HasKey("SpeedLvL"))
		{
			PlayerPrefs.SetInt("SpeedLvL", 0);
			num++;
		}
		if (!PlayerPrefs.HasKey("BodyDamageLvL"))
		{
			PlayerPrefs.SetInt("BodyDamageLvL", 0);
			num++;
		}
		if (!PlayerPrefs.HasKey("DamageLvL"))
		{
			PlayerPrefs.SetInt("DamageLvL", 0);
			num++;
		}
		if (!PlayerPrefs.HasKey("AttackSpeedLvL"))
		{
			PlayerPrefs.SetInt("AttackSpeedLvL", 0);
			num++;
		}
		if (!PlayerPrefs.HasKey("BulletSpeedLvL"))
		{
			PlayerPrefs.SetInt("BulletSpeedLvL", 0);
			num++;
		}
		if (!PlayerPrefs.HasKey("BulletPenetrationLvL"))
		{
			PlayerPrefs.SetInt("BulletPenetrationLvL", 0);
			num++;
		}
		if (!PlayerPrefs.HasKey("ServerRegion"))
		{
			PlayerPrefs.SetString("ServerRegion", "USA");
			num++;
		}
		if (!PlayerPrefs.HasKey("RunOnlyOnce"))
		{
			SaveRunOnlyOnce(status: true);
			num++;
		}
		if (num == 23)
		{
			Debug.Log("PlayerPrefs Saves Created");
			PlayerPrefs.Save();
		}
	}

	public static void SaveConsumables(int newConsumables)
	{
		int num = LoadConsumables();
		num += newConsumables;
		PlayerPrefs.SetInt("Consumables", num);
	}

	public static int LoadConsumables()
	{
		return PlayerPrefs.GetInt("Consumables");
	}

	public static void SaveCanShowAds(bool status)
	{
		int value = (status ? 1 : 0);
		PlayerPrefs.SetInt("CanShowAds", value);
	}

	public static bool LoadCanShowAds()
	{
		return PlayerPrefs.GetInt("CanShowAds") == 1;
	}

	public static void SaveAreStatsMaxed(bool status)
	{
		int value = (status ? 1 : 0);
		PlayerPrefs.SetInt("AreStatsMaxed", value);
	}

	public static bool LoadAreStatsMaxed()
	{
		return PlayerPrefs.GetInt("AreStatsMaxed") == 1;
	}

	public static void SavePlayer_Name(string name)
	{
		PlayerPrefs.SetString("PlayerName", name);
	}

	public static string LoadPlayer_Name()
	{
		return PlayerPrefs.GetString("PlayerName");
	}

	public static void SaveLockedPlayers(bool status)
	{
		int value = (status ? 1 : 0);
		PlayerPrefs.SetInt("LockedPlayers", value);
	}

	public static bool LoadLockedPlayers()
	{
		return PlayerPrefs.GetInt("LockedPlayers") == 1;
	}

	public static void SaveLockedClassicPlayers(bool status)
	{
		int value = (status ? 1 : 0);
		PlayerPrefs.SetInt("LockedClassicPlayers", value);
	}

	public static bool LoadLockedClassicPlayers()
	{
		return PlayerPrefs.GetInt("LockedClassicPlayers") == 1;
	}

	public static void SaveLockedLegendaryPlayers(bool status)
	{
		int value = (status ? 1 : 0);
		PlayerPrefs.SetInt("LockedLegendaryPlayers", value);
	}

	public static bool LoadLockedLegendaryPlayers()
	{
		return PlayerPrefs.GetInt("LockedLegendaryPlayers") == 1;
	}

	public static void SaveLockedHatsPlayers(bool status)
	{
		int value = (status ? 1 : 0);
		PlayerPrefs.SetInt("LockedHatsPlayers", value);
	}

	public static bool LoadLockedHatsPlayers()
	{
		return PlayerPrefs.GetInt("LockedHatsPlayers") == 1;
	}

	public static void SaveDifficulty(string difficulty)
	{
		PlayerPrefs.SetString("Difficutly", difficulty);
	}

	public static string LoadDifficulty()
	{
		return PlayerPrefs.GetString("Difficutly");
	}

	public static bool SaveBestScoreBEGINNER(int score)
	{
		bool result = false;
		if (score > LoadBestScoreBEGINNER())
		{
			PlayerPrefs.SetInt("BestScoreBEGINNER", score);
			result = true;
		}
		return result;
	}

	public static int LoadBestScoreBEGINNER()
	{
		return PlayerPrefs.GetInt("BestScoreBEGINNER");
	}

	public static bool SaveBestScoreINTERMEDIATE(int score)
	{
		bool result = false;
		if (score > LoadBestScoreINTERMEDIATE())
		{
			PlayerPrefs.SetInt("BestScoreINTERMEDIATE", score);
			result = true;
		}
		return result;
	}

	public static int LoadBestScoreINTERMEDIATE()
	{
		return PlayerPrefs.GetInt("BestScoreINTERMEDIATE");
	}

	public static bool SaveBestScoreRANKED(int score)
	{
		bool result = false;
		if (score > LoadBestScoreRANKED())
		{
			PlayerPrefs.SetInt("BestScoreRANKED", score);
			result = true;
		}
		return result;
	}

	public static int LoadBestScoreRANKED()
	{
		return PlayerPrefs.GetInt("BestScoreRANKED");
	}

	public static bool SaveBestScoreMP(int score)
	{
		bool result = false;
		if (score > LoadBestScoreMP())
		{
			PlayerPrefs.SetInt("BestScoreMP", score);
			result = true;
		}
		return result;
	}

	public static int LoadBestScoreMP()
	{
		return PlayerPrefs.GetInt("BestScoreMP");
	}

	public static void SaveHealthLvL(int lvl)
	{
		PlayerPrefs.SetInt("HealthLvL", lvl);
	}

	public static int LoadHealthLvL()
	{
		return PlayerPrefs.GetInt("HealthLvL");
	}

	public static void SaveHealLvL(int lvl)
	{
		PlayerPrefs.SetInt("HealLvL", lvl);
	}

	public static int LoadHealLvL()
	{
		return PlayerPrefs.GetInt("HealLvL");
	}

	public static void SaveSpeedLvL(int lvl)
	{
		PlayerPrefs.SetInt("SpeedLvL", lvl);
	}

	public static int LoadSpeedLvL()
	{
		return PlayerPrefs.GetInt("SpeedLvL");
	}

	public static void SaveBodyDamageLvL(int lvl)
	{
		PlayerPrefs.SetInt("BodyDamageLvL", lvl);
	}

	public static int LoadBodyDamageLvL()
	{
		return PlayerPrefs.GetInt("BodyDamageLvL");
	}

	public static void SaveDamageLvL(int lvl)
	{
		PlayerPrefs.SetInt("DamageLvL", lvl);
	}

	public static int LoadDamageLvL()
	{
		return PlayerPrefs.GetInt("DamageLvL");
	}

	public static void SaveAttackSpeedLvL(int lvl)
	{
		PlayerPrefs.SetInt("AttackSpeedLvL", lvl);
	}

	public static int LoadAttackSpeedLvL()
	{
		return PlayerPrefs.GetInt("AttackSpeedLvL");
	}

	public static void SaveBulletSpeedLvL(int lvl)
	{
		PlayerPrefs.SetInt("BulletSpeedLvL", lvl);
	}

	public static int LoadBulletSpeedLvL()
	{
		return PlayerPrefs.GetInt("BulletSpeedLvL");
	}

	public static void SaveBulletPenetrationLvL(int lvl)
	{
		PlayerPrefs.SetInt("BulletPenetrationLvL", lvl);
	}

	public static int LoadBulletPenetrationLvL()
	{
		return PlayerPrefs.GetInt("BulletPenetrationLvL");
	}

	public static void SaveServerRegion(string region)
	{
		PlayerPrefs.SetString("ServerRegion", region);
	}

	public static string LoadServerRegion()
	{
		return PlayerPrefs.GetString("ServerRegion");
	}

	public static void SaveRunOnlyOnce(bool status)
	{
		int value = (status ? 1 : 0);
		PlayerPrefs.SetInt("RunOnlyOnce", value);
	}

	public static bool LoadRunOnlyOnce()
	{
		return PlayerPrefs.GetInt("RunOnlyOnce") == 1;
	}
}

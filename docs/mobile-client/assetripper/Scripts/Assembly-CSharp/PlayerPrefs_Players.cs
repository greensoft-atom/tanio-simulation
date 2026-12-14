using System.Collections.Generic;
using UnityEngine;

public class PlayerPrefs_Players : MonoBehaviour
{
	[Header("Values")]
	public string DefaultColumn;

	[Header("Players")]
	public PlayersSetUp[] Players_SetUp;

	public PlayersSetUp[] PlayersLegendary_SetUp;

	public PlayersSetUp[] PlayersHats_SetUp;

	public List<PlayersSetUp> AllShopPlayers = new List<PlayersSetUp>();

	public SortOrder SortOrder;

	public static string SelectedPlayer_Name = "SelectedPlayer_Name";

	public void PlayersSave_Creation()
	{
		int num = 0;
		if (!PlayerPrefs.HasKey(SelectedPlayer_Name))
		{
			SaveSelectedPlayer_Name(DefaultColumn);
			num++;
		}
		for (int i = 0; i < Players_SetUp.Length; i++)
		{
			string columnName = Players_SetUp[i].columnName;
			string status = Players_SetUp[i].status;
			if (!PlayerPrefs.HasKey(columnName))
			{
				PlayerPrefs.SetString(columnName, status);
				num++;
			}
			AllShopPlayers.Add(Players_SetUp[i]);
		}
		for (int j = 0; j < PlayersLegendary_SetUp.Length; j++)
		{
			string columnName2 = PlayersLegendary_SetUp[j].columnName;
			string status2 = PlayersLegendary_SetUp[j].status;
			if (!PlayerPrefs.HasKey(columnName2))
			{
				PlayerPrefs.SetString(columnName2, status2);
				num++;
			}
			AllShopPlayers.Add(PlayersLegendary_SetUp[j]);
		}
		for (int k = 0; k < PlayersHats_SetUp.Length; k++)
		{
			string columnName3 = PlayersHats_SetUp[k].columnName;
			string status3 = PlayersHats_SetUp[k].status;
			if (!PlayerPrefs.HasKey(columnName3))
			{
				PlayerPrefs.SetString(columnName3, status3);
				num++;
			}
			AllShopPlayers.Add(PlayersHats_SetUp[k]);
		}
		if (num == Players_SetUp.Length + PlayersLegendary_SetUp.Length + PlayersHats_SetUp.Length + 1)
		{
			Debug.Log("PlayerPrefs Players Created");
			PlayerPrefs.Save();
		}
	}

	public void PlayersLoad_Status()
	{
		for (int i = 0; i < Players_SetUp.Length; i++)
		{
			string columnName = Players_SetUp[i].columnName;
			if (PlayerPrefs.HasKey(columnName))
			{
				Players_SetUp[i].status = PlayerPrefs.GetString(columnName);
			}
		}
		for (int j = 0; j < PlayersLegendary_SetUp.Length; j++)
		{
			string columnName2 = PlayersLegendary_SetUp[j].columnName;
			if (PlayerPrefs.HasKey(columnName2))
			{
				PlayersLegendary_SetUp[j].status = PlayerPrefs.GetString(columnName2);
			}
		}
		for (int k = 0; k < PlayersLegendary_SetUp.Length; k++)
		{
			string columnName3 = PlayersLegendary_SetUp[k].columnName;
			if (PlayerPrefs.HasKey(columnName3))
			{
				PlayersLegendary_SetUp[k].status = PlayerPrefs.GetString(columnName3);
			}
		}
	}

	public void ResetPlayersSave()
	{
		SaveSelectedPlayer_Name(DefaultColumn);
	}

	public string[] ReturnUnLockedPlayers()
	{
		int num = 0;
		for (int i = 0; i < AllShopPlayers.Count; i++)
		{
			string columnName = AllShopPlayers[i].columnName;
			if (PlayerPrefs.GetString(columnName).Equals("unlocked"))
			{
				num++;
			}
		}
		string[] array = new string[num];
		num = 0;
		for (int j = 0; j < AllShopPlayers.Count; j++)
		{
			string columnName2 = AllShopPlayers[j].columnName;
			if (PlayerPrefs.GetString(columnName2).Equals("unlocked"))
			{
				array[num] = columnName2;
				num++;
			}
		}
		return array;
	}

	public string[] ReturnAllPlayers()
	{
		string[] array = new string[AllShopPlayers.Count];
		for (int i = 0; i < AllShopPlayers.Count; i++)
		{
			string columnName = AllShopPlayers[i].columnName;
			array[i] = columnName;
		}
		return array;
	}

	public RotateType ReturnRotateType(string BodyName)
	{
		RotateType result = RotateType.CANNON;
		for (int i = 0; i < AllShopPlayers.Count; i++)
		{
			if (AllShopPlayers[i].columnName.Equals(BodyName))
			{
				result = AllShopPlayers[i].rotateType;
				break;
			}
		}
		return result;
	}

	public static void SaveSelectedPlayer_Name(string name)
	{
		PlayerPrefs.SetString(SelectedPlayer_Name, name);
	}

	public static string LoadSelectedPlayer_Name()
	{
		return PlayerPrefs.GetString(SelectedPlayer_Name);
	}

	public static void UnLockPlayer(string columnName)
	{
		PlayerPrefs.SetString(columnName, "unlocked");
	}

	public void Sort()
	{
		if (SortOrder == SortOrder.Ascending)
		{
			SortAscending();
		}
		else if (SortOrder == SortOrder.Descending)
		{
			SortDescending();
		}
	}

	private void SortAscending()
	{
		for (int i = 0; i < Players_SetUp.Length; i++)
		{
			for (int j = i + 1; j < Players_SetUp.Length; j++)
			{
				if (Players_SetUp[i].price > Players_SetUp[j].price)
				{
					PlayersSetUp playersSetUp = Players_SetUp[i];
					Players_SetUp[i] = Players_SetUp[j];
					Players_SetUp[j] = playersSetUp;
				}
			}
		}
		for (int k = 0; k < PlayersLegendary_SetUp.Length; k++)
		{
			for (int l = k + 1; l < PlayersLegendary_SetUp.Length; l++)
			{
				if (PlayersLegendary_SetUp[k].price > PlayersLegendary_SetUp[l].price)
				{
					PlayersSetUp playersSetUp2 = PlayersLegendary_SetUp[k];
					PlayersLegendary_SetUp[k] = PlayersLegendary_SetUp[l];
					PlayersLegendary_SetUp[l] = playersSetUp2;
				}
			}
		}
		for (int m = 0; m < PlayersHats_SetUp.Length; m++)
		{
			for (int n = m + 1; n < PlayersHats_SetUp.Length; n++)
			{
				if (PlayersHats_SetUp[m].price > PlayersHats_SetUp[n].price)
				{
					PlayersSetUp playersSetUp3 = PlayersHats_SetUp[m];
					PlayersHats_SetUp[m] = PlayersHats_SetUp[n];
					PlayersHats_SetUp[n] = playersSetUp3;
				}
			}
		}
	}

	private void SortDescending()
	{
		for (int i = 0; i < Players_SetUp.Length; i++)
		{
			for (int j = i + 1; j < Players_SetUp.Length; j++)
			{
				if (Players_SetUp[i].price < Players_SetUp[j].price)
				{
					PlayersSetUp playersSetUp = Players_SetUp[i];
					Players_SetUp[i] = Players_SetUp[j];
					Players_SetUp[j] = playersSetUp;
				}
			}
		}
		for (int k = 0; k < PlayersLegendary_SetUp.Length; k++)
		{
			for (int l = k + 1; l < PlayersLegendary_SetUp.Length; l++)
			{
				if (PlayersLegendary_SetUp[k].price < PlayersLegendary_SetUp[l].price)
				{
					PlayersSetUp playersSetUp2 = PlayersLegendary_SetUp[k];
					PlayersLegendary_SetUp[k] = PlayersLegendary_SetUp[l];
					PlayersLegendary_SetUp[l] = playersSetUp2;
				}
			}
		}
		for (int m = 0; m < PlayersHats_SetUp.Length; m++)
		{
			for (int n = m + 1; n < PlayersHats_SetUp.Length; n++)
			{
				if (PlayersHats_SetUp[m].price < PlayersHats_SetUp[n].price)
				{
					PlayersSetUp playersSetUp3 = PlayersHats_SetUp[m];
					PlayersHats_SetUp[m] = PlayersHats_SetUp[n];
					PlayersHats_SetUp[n] = playersSetUp3;
				}
			}
		}
	}
}

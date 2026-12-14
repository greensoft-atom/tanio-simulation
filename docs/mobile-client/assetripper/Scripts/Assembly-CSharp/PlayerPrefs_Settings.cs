using UnityEngine;

public class PlayerPrefs_Settings
{
	private const string SoundSetUp = "SoundSetUp";

	private const string MusicSetUp = "MusicSetUp";

	private const string StartTutorial = "StartTutorial";

	private const string CanShowRatePopUp = "CanShowRatePopUp";

	private const string CanShowAIPopUp = "CanShowAIPopUp";

	private const string TutorialStartMenu = "TutorialStartMenu";

	public static void Settings_Creation()
	{
		int num = 0;
		if (!PlayerPrefs.HasKey("SoundSetUp"))
		{
			SaveSoundSetUp(status: true);
			num++;
		}
		if (!PlayerPrefs.HasKey("MusicSetUp"))
		{
			SaveMusicSetUp(status: true);
			num++;
		}
		if (!PlayerPrefs.HasKey("StartTutorial"))
		{
			SaveStartTutorial(status: true);
			num++;
		}
		if (!PlayerPrefs.HasKey("CanShowRatePopUp"))
		{
			SaveCanShowRatePopUp(status: true);
			num++;
		}
		if (!PlayerPrefs.HasKey("CanShowAIPopUp"))
		{
			SaveCanShowAIPopUp(status: true);
			num++;
		}
		if (!PlayerPrefs.HasKey("TutorialStartMenu"))
		{
			SaveTutorialStartMenu(0);
			num++;
		}
		if (num == 6)
		{
			Debug.Log("PlayerPrefs Settings Created");
			PlayerPrefs.Save();
		}
	}

	public static void SaveSoundSetUp(bool status)
	{
		int value = (status ? 1 : 0);
		PlayerPrefs.SetInt("SoundSetUp", value);
	}

	public static bool LoadSoundSetUp()
	{
		return PlayerPrefs.GetInt("SoundSetUp") == 1;
	}

	public static void SaveMusicSetUp(bool status)
	{
		int value = (status ? 1 : 0);
		PlayerPrefs.SetInt("MusicSetUp", value);
	}

	public static bool LoadMusicSetUp()
	{
		return PlayerPrefs.GetInt("MusicSetUp") == 1;
	}

	public static void SaveStartTutorial(bool status)
	{
		int value = (status ? 1 : 0);
		PlayerPrefs.SetInt("StartTutorial", value);
	}

	public static bool LoadStartTutorial()
	{
		return PlayerPrefs.GetInt("StartTutorial") == 1;
	}

	public static void SaveCanShowRatePopUp(bool status)
	{
		int value = (status ? 1 : 0);
		PlayerPrefs.SetInt("CanShowRatePopUp", value);
	}

	public static bool LoadShowRatePopUp()
	{
		return PlayerPrefs.GetInt("CanShowRatePopUp") == 1;
	}

	public static void SaveCanShowAIPopUp(bool status)
	{
		int value = (status ? 1 : 0);
		PlayerPrefs.SetInt("CanShowAIPopUp", value);
	}

	public static bool LoadShowAIPopUp()
	{
		return PlayerPrefs.GetInt("CanShowAIPopUp") == 1;
	}

	public static void SaveTutorialStartMenu(int index)
	{
		PlayerPrefs.SetInt("TutorialStartMenu", index);
	}

	public static int LoadTutorialStartMenu()
	{
		return PlayerPrefs.GetInt("TutorialStartMenu");
	}
}

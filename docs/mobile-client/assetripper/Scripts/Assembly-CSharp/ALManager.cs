using UnityEngine;
using UnityEngine.SceneManagement;
using VoxelBusters.NativePlugins;

public class ALManager : MonoBehaviour
{
	private class CustomAchievement
	{
		public string appleID;

		public string googleID;

		public int score;

		public CustomAchievement(string appleID, string googleID, int score)
		{
			this.appleID = appleID;
			this.googleID = googleID;
			this.score = score;
		}
	}

	private static bool once;

	private const string LEADERBOARD_RANKED = "leaderboard_diep_ranked";

	private const string LEADERBOARD_RANKED_GOOGLE = "CgkIrv-kv84KEAIQBw";

	private CustomAchievement[] ACHIEVEMENTS_POINTS = new CustomAchievement[0];

	private void Awake()
	{
		Object.DontDestroyOnLoad(base.gameObject);
		Initialize();
	}

	private void OnEnable()
	{
		SceneManager.sceneLoaded += OnSceneLoaded;
	}

	private void OnDisable()
	{
		SceneManager.sceneLoaded -= OnSceneLoaded;
	}

	private void OnSceneLoaded(Scene scene, LoadSceneMode mode)
	{
		if (scene.buildIndex == 1)
		{
			if (!once)
			{
				once = true;
				SignIn();
			}
			if (NPBinding.GameServices.LocalUser.IsAuthenticated)
			{
				Synchronize();
			}
		}
	}

	private void Initialize()
	{
		int num = ACHIEVEMENTS_POINTS.Length;
		AchievementMetadata[] array = new AchievementMetadata[num];
		for (int i = 0; i < num; i++)
		{
			AchievementMetadata achievementMetadata = new AchievementMetadata();
			achievementMetadata.NoOfSteps = 1;
			achievementMetadata.GlobalID = ACHIEVEMENTS_POINTS[i].appleID;
			achievementMetadata.PlatformIDs = new PlatformValue[2]
			{
				PlatformValue.Android(ACHIEVEMENTS_POINTS[i].googleID),
				PlatformValue.IOS(ACHIEVEMENTS_POINTS[i].appleID)
			};
			array[i] = achievementMetadata;
		}
		NPBinding.GameServices.SetAchievementMetadataCollection(array);
		LeaderboardMetadata[] array2 = new LeaderboardMetadata[1]
		{
			new LeaderboardMetadata()
		};
		array2[0].GlobalID = "leaderboard_diep_ranked";
		array2[0].PlatformIDs = new PlatformValue[2]
		{
			PlatformValue.Android("CgkIrv-kv84KEAIQBw"),
			PlatformValue.IOS("leaderboard_diep_ranked")
		};
		NPBinding.GameServices.SetLeaderboardMetadataCollection(array2);
	}

	public void SignIn()
	{
		if (NPBinding.GameServices.LocalUser.IsAuthenticated)
		{
			return;
		}
		NPBinding.GameServices.LocalUser.Authenticate((bool _success, string _error) =>
		{
			if (_success)
			{
				Synchronize();
			}
		});
	}

	public void SignOut()
	{
		if (NPBinding.GameServices.LocalUser.IsAuthenticated)
		{
			NPBinding.GameServices.LocalUser.SignOut((bool _success, string _error) =>
			{
			});
		}
	}

	public void ShowAchievements()
	{
		if (NPBinding.GameServices.LocalUser.IsAuthenticated)
		{
			NPBinding.GameServices.ShowAchievementsUI((string _error) =>
			{
			});
		}
		else
		{
			SignIn();
		}
	}

	public void ShowLeaderboards()
	{
		if (NPBinding.GameServices.LocalUser.IsAuthenticated)
		{
			NPBinding.GameServices.ShowLeaderboardUIWithGlobalID("leaderboard_diep_ranked", eLeaderboardTimeScope.ALL_TIME, (string _error) =>
			{
			});
		}
		else
		{
			SignIn();
		}
	}

	public void Synchronize()
	{
		if (NPBinding.GameServices.LocalUser.IsAuthenticated)
		{
			SynchAchievements();
			SynchLeaderboards();
		}
	}

	private void SynchAchievements()
	{
	}

	private void SynchLeaderboards()
	{
		int num = PlayerPrefs_Saves.LoadBestScoreRANKED();
		if (num > 0)
		{
			NPBinding.GameServices.ReportScoreWithGlobalID("leaderboard_diep_ranked", num, (bool _success, string _error) =>
			{
			});
		}
	}

	public void DebugMe(string str)
	{
		Debug.Log("RAPPSTD " + str);
	}
}

using System;
using System.Diagnostics;
using System.Threading;
using UnityEngine;
using UnityEngine.Advertisements;

public class UnityAds_Manager : MonoBehaviour
{
	public delegate void RewardedEvent();

	[DebuggerBrowsable(DebuggerBrowsableState.Never)]
	private static RewardedEvent rewardedEvent__BackingField;

	public static event RewardedEvent rewardedEvent
	{
		add
		{
			RewardedEvent rewardedEvent = rewardedEvent__BackingField;
			RewardedEvent rewardedEvent2;
			do
			{
				rewardedEvent2 = rewardedEvent;
				rewardedEvent = Interlocked.CompareExchange(ref rewardedEvent__BackingField, (RewardedEvent)Delegate.Combine(rewardedEvent2, value), rewardedEvent);
			}
			while ((object)rewardedEvent != rewardedEvent2);
		}
		remove
		{
			RewardedEvent rewardedEvent = rewardedEvent__BackingField;
			RewardedEvent rewardedEvent2;
			do
			{
				rewardedEvent2 = rewardedEvent;
				rewardedEvent = Interlocked.CompareExchange(ref rewardedEvent__BackingField, (RewardedEvent)Delegate.Remove(rewardedEvent2, value), rewardedEvent);
			}
			while ((object)rewardedEvent != rewardedEvent2);
		}
	}

	private void Awake()
	{
		UnityEngine.Object.DontDestroyOnLoad(base.gameObject);
	}

	public void ShowRewardAds()
	{
		ShowOptions showOptions = new ShowOptions();
		showOptions.resultCallback = HandleShowResult;
		ShowOptions showOptions2 = showOptions;
		Advertisement.Show("rewardedVideo", showOptions2);
	}

	private void HandleShowResult(ShowResult result)
	{
		switch (result)
		{
		case ShowResult.Finished:
			CustomDebugLog.AppendBuilder("Unity", "Ad Finished");
			if (rewardedEvent__BackingField != null)
			{
				rewardedEvent__BackingField();
			}
			break;
		case ShowResult.Skipped:
			CustomDebugLog.AppendBuilder("Unity", "Ad Skipped");
			break;
		case ShowResult.Failed:
			CustomDebugLog.AppendBuilder("Unity", "Ad Failed");
			break;
		}
	}

	public bool HasRewardedVideo()
	{
		if (Advertisement.IsReady("rewardedVideo"))
		{
			return true;
		}
		return false;
	}
}

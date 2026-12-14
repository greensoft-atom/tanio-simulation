using System;
using System.Diagnostics;
using System.Threading;
using ChartboostSDK;
using UnityEngine;

public class Chartboost_Manager : MonoBehaviour
{
	public delegate void RewardedEvent();

	public delegate void CacheEvent();

	[DebuggerBrowsable(DebuggerBrowsableState.Never)]
	private static RewardedEvent rewardedEvent__BackingField;

	[DebuggerBrowsable(DebuggerBrowsableState.Never)]
	private static CacheEvent FailedCacheEvent_MoreGames__BackingField;

	[DebuggerBrowsable(DebuggerBrowsableState.Never)]
	private static CacheEvent SucceededCacheEvent_MoreGames__BackingField;

	private string locationPromotion = "Promotion";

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

	public static event CacheEvent FailedCacheEvent_MoreGames
	{
		add
		{
			CacheEvent cacheEvent = FailedCacheEvent_MoreGames__BackingField;
			CacheEvent cacheEvent2;
			do
			{
				cacheEvent2 = cacheEvent;
				cacheEvent = Interlocked.CompareExchange(ref FailedCacheEvent_MoreGames__BackingField, (CacheEvent)Delegate.Combine(cacheEvent2, value), cacheEvent);
			}
			while ((object)cacheEvent != cacheEvent2);
		}
		remove
		{
			CacheEvent cacheEvent = FailedCacheEvent_MoreGames__BackingField;
			CacheEvent cacheEvent2;
			do
			{
				cacheEvent2 = cacheEvent;
				cacheEvent = Interlocked.CompareExchange(ref FailedCacheEvent_MoreGames__BackingField, (CacheEvent)Delegate.Remove(cacheEvent2, value), cacheEvent);
			}
			while ((object)cacheEvent != cacheEvent2);
		}
	}

	public static event CacheEvent SucceededCacheEvent_MoreGames
	{
		add
		{
			CacheEvent cacheEvent = SucceededCacheEvent_MoreGames__BackingField;
			CacheEvent cacheEvent2;
			do
			{
				cacheEvent2 = cacheEvent;
				cacheEvent = Interlocked.CompareExchange(ref SucceededCacheEvent_MoreGames__BackingField, (CacheEvent)Delegate.Combine(cacheEvent2, value), cacheEvent);
			}
			while ((object)cacheEvent != cacheEvent2);
		}
		remove
		{
			CacheEvent cacheEvent = SucceededCacheEvent_MoreGames__BackingField;
			CacheEvent cacheEvent2;
			do
			{
				cacheEvent2 = cacheEvent;
				cacheEvent = Interlocked.CompareExchange(ref SucceededCacheEvent_MoreGames__BackingField, (CacheEvent)Delegate.Remove(cacheEvent2, value), cacheEvent);
			}
			while ((object)cacheEvent != cacheEvent2);
		}
	}

	private void didFailToLoadInterstitial(CBLocation location, CBImpressionError error)
	{
		UnityEngine.Debug.Log(string.Format("tb93 didFailToLoadInterstitial: {0} at location: {1}", error, location));
		CustomDebugLog.AppendBuilder("ChartBoost", string.Format("tb93 didFailToLoadInterstitial: {0} at location: {1}", error, location));
		if (location != CBLocation.Default)
		{
		}
	}

	private void didCacheInterstitial(CBLocation location)
	{
		UnityEngine.Debug.Log("tb93 didCacheInterstitial: " + location);
		CustomDebugLog.AppendBuilder("ChartBoost", string.Format("tb93 didCacheInterstitial: " + location));
		if (location != CBLocation.Default)
		{
		}
	}

	private void didCloseInterstitial(CBLocation location)
	{
		UnityEngine.Debug.Log("tb93 didCloseInterstitial: " + location);
		if (location == CBLocation.locationFromName(locationPromotion))
		{
			CacheIntersitial_Promotion();
		}
	}

	private void didFailToLoadMoreApps(CBLocation location, CBImpressionError error)
	{
		UnityEngine.Debug.Log(string.Format("didFailToLoadMoreApps: {0} at location: {1}", error, location));
		CustomDebugLog.AppendBuilder("ChartBoost", string.Format("tb93 didFailToLoadMoreApps: {0} at location: {1}", error, location));
		if (FailedCacheEvent_MoreGames__BackingField != null)
		{
			FailedCacheEvent_MoreGames__BackingField();
		}
	}

	private void didCacheMoreApps(CBLocation location)
	{
		UnityEngine.Debug.Log(string.Format("didCacheMoreApps at location: {0}", location));
		CustomDebugLog.AppendBuilder("ChartBoost", string.Format("tb93 didCacheMoreApps: " + location));
		if (SucceededCacheEvent_MoreGames__BackingField != null)
		{
			SucceededCacheEvent_MoreGames__BackingField();
		}
	}

	private void didCacheRewardedVideo(CBLocation location)
	{
		UnityEngine.Debug.Log("didCacheRewardedVideo: " + location);
		CustomDebugLog.AppendBuilder("ChartBoost", string.Format("didCacheRewardedVideo: " + location));
	}

	private void didFailToLoadRewardedVideo(CBLocation location, CBImpressionError error)
	{
		UnityEngine.Debug.Log(string.Format("didFailToLoadRewardedVideo: {0} at location {1}", error, location));
		CustomDebugLog.AppendBuilder("ChartBoost", string.Format("didFailToLoadRewardedVideo: {0} at location {1}", error, location));
		if (error != CBImpressionError.NoAdFound)
		{
			CustomDebugLog.AppendBuilder("ChartBoost", " Video Crashed " + error);
		}
	}

	private void didCompleteRewardedVideo(CBLocation location, int reward)
	{
		UnityEngine.Debug.Log(string.Format("didCompleteRewardedVideo: reward {0} at location {1}", reward, location));
		CustomDebugLog.AppendBuilder("ChartBoost", string.Format("didCompleteRewardedVideo: reward {0} at location {1}", reward, location));
		CacheRewardedVideo();
		if (rewardedEvent__BackingField != null)
		{
			rewardedEvent__BackingField();
		}
	}

	private void didDismissInterstitial(CBLocation location)
	{
		UnityEngine.Debug.Log("tb93 didDismissInterstitial: " + location);
	}

	private void didClickInterstitial(CBLocation location)
	{
		UnityEngine.Debug.Log("tb93 didClickInterstitial: " + location);
	}

	private bool shouldDisplayInterstitial(CBLocation location)
	{
		UnityEngine.Debug.Log("tb93 shouldDisplayInterstitial: " + location);
		return true;
	}

	private void didDisplayInterstitial(CBLocation location)
	{
		UnityEngine.Debug.Log("tb93 didDisplayInterstitial: " + location);
	}

	private void didDismissMoreApps(CBLocation location)
	{
		UnityEngine.Debug.Log(string.Format("didDismissMoreApps at location: {0}", location));
	}

	private void didCloseMoreApps(CBLocation location)
	{
		UnityEngine.Debug.Log(string.Format("didCloseMoreApps at location: {0}", location));
	}

	private void didClickMoreApps(CBLocation location)
	{
		UnityEngine.Debug.Log(string.Format("didClickMoreApps at location: {0}", location));
	}

	private bool shouldDisplayMoreApps(CBLocation location)
	{
		UnityEngine.Debug.Log(string.Format("shouldDisplayMoreApps at location: {0}", location));
		return true;
	}

	private void didDisplayMoreApps(CBLocation location)
	{
		UnityEngine.Debug.Log("didDisplayMoreApps: " + location);
	}

	private void didFailToRecordClick(CBLocation location, CBImpressionError error)
	{
		UnityEngine.Debug.Log(string.Format("didFailToRecordClick: {0} at location: {1}", error, location));
	}

	private void didDismissRewardedVideo(CBLocation location)
	{
		UnityEngine.Debug.Log("didDismissRewardedVideo: " + location);
	}

	private void didCloseRewardedVideo(CBLocation location)
	{
		UnityEngine.Debug.Log("didCloseRewardedVideo: " + location);
	}

	private void didClickRewardedVideo(CBLocation location)
	{
		UnityEngine.Debug.Log("didClickRewardedVideo: " + location);
	}

	private bool shouldDisplayRewardedVideo(CBLocation location)
	{
		UnityEngine.Debug.Log("shouldDisplayRewardedVideo: " + location);
		return true;
	}

	private void didDisplayRewardedVideo(CBLocation location)
	{
		UnityEngine.Debug.Log("didDisplayRewardedVideo: " + location);
	}

	private void didCacheInPlay(CBLocation location)
	{
		UnityEngine.Debug.Log("didCacheInPlay called: " + location);
	}

	private void didFailToLoadInPlay(CBLocation location, CBImpressionError error)
	{
		UnityEngine.Debug.Log(string.Format("didFailToLoadInPlay: {0} at location: {1}", error, location));
	}

	private void didPauseClickForConfirmation()
	{
		UnityEngine.Debug.Log("didPauseClickForConfirmation called");
	}

	private void willDisplayVideo(CBLocation location)
	{
		UnityEngine.Debug.Log("willDisplayVideo: " + location);
	}

	public void CacheIntersitial()
	{
		Chartboost.cacheInterstitial(CBLocation.Default);
	}

	public void ShowInterstitial()
	{
		Chartboost.showInterstitial(CBLocation.Default);
	}

	public bool HasInterstitial()
	{
		if (!Chartboost.hasInterstitial(CBLocation.Default))
		{
			return false;
		}
		return true;
	}

	public void CacheIntersitial_Promotion()
	{
		Chartboost.cacheInterstitial(CBLocation.locationFromName(locationPromotion));
	}

	public void ShowInterstitial_Promotion()
	{
		Chartboost.showInterstitial(CBLocation.locationFromName(locationPromotion));
	}

	public bool HasInterstitial_Promotion()
	{
		if (!Chartboost.hasInterstitial(CBLocation.locationFromName(locationPromotion)))
		{
			return false;
		}
		return true;
	}

	public void ManageInterstitial_Promotion()
	{
		if (HasInterstitial_Promotion())
		{
			ShowInterstitial_Promotion();
		}
		else
		{
			CacheIntersitial_Promotion();
		}
	}

	public void CacheRewardedVideo()
	{
		if (!Chartboost.hasRewardedVideo(CBLocation.Default))
		{
			Chartboost.cacheRewardedVideo(CBLocation.Default);
		}
	}

	public void ShowRewardedVideo()
	{
		Chartboost.showRewardedVideo(CBLocation.Default);
	}

	public bool HasRewardedVideo()
	{
		if (Chartboost.hasRewardedVideo(CBLocation.Default))
		{
			return true;
		}
		CacheRewardedVideo();
		return false;
	}

	public void CacheMoreGames()
	{
		Chartboost.cacheMoreApps(CBLocation.Default);
	}

	public bool ShowMoreGames()
	{
		bool result = false;
		if (Chartboost.hasMoreApps(CBLocation.Default))
		{
			Chartboost.showMoreApps(CBLocation.Default);
			result = true;
		}
		return result;
	}

	private void Awake()
	{
		UnityEngine.Object.DontDestroyOnLoad(base.gameObject);
		Invoke("CacheRewardedVideo", 1f);
		Invoke("CacheIntersitial", 1f);
		Invoke("CacheIntersitial_Promotion", 1f);
	}

	private void OnEnable()
	{
		Chartboost.didFailToLoadInterstitial += didFailToLoadInterstitial;
		Chartboost.didCacheInterstitial += didCacheInterstitial;
		Chartboost.didFailToLoadMoreApps += didFailToLoadMoreApps;
		Chartboost.didCacheMoreApps += didCacheMoreApps;
		Chartboost.didDismissInterstitial += didDismissInterstitial;
		Chartboost.didCloseInterstitial += didCloseInterstitial;
		Chartboost.didClickInterstitial += didClickInterstitial;
		Chartboost.shouldDisplayInterstitial += shouldDisplayInterstitial;
		Chartboost.didDisplayInterstitial += didDisplayInterstitial;
		Chartboost.didDismissMoreApps += didDismissMoreApps;
		Chartboost.didCloseMoreApps += didCloseMoreApps;
		Chartboost.didClickMoreApps += didClickMoreApps;
		Chartboost.shouldDisplayMoreApps += shouldDisplayMoreApps;
		Chartboost.didDisplayMoreApps += didDisplayMoreApps;
		Chartboost.didFailToLoadRewardedVideo += didFailToLoadRewardedVideo;
		Chartboost.didDismissRewardedVideo += didDismissRewardedVideo;
		Chartboost.didCloseRewardedVideo += didCloseRewardedVideo;
		Chartboost.didClickRewardedVideo += didClickRewardedVideo;
		Chartboost.didCacheRewardedVideo += didCacheRewardedVideo;
		Chartboost.shouldDisplayRewardedVideo += shouldDisplayRewardedVideo;
		Chartboost.didCompleteRewardedVideo += didCompleteRewardedVideo;
		Chartboost.didDisplayRewardedVideo += didDisplayRewardedVideo;
		Chartboost.didCacheInPlay += didCacheInPlay;
		Chartboost.didFailToLoadInPlay += didFailToLoadInPlay;
		Chartboost.didPauseClickForConfirmation += didPauseClickForConfirmation;
	}

	private void OnDisable()
	{
		Chartboost.didFailToLoadInterstitial -= didFailToLoadInterstitial;
		Chartboost.didCacheInterstitial -= didCacheInterstitial;
		Chartboost.didFailToLoadMoreApps -= didFailToLoadMoreApps;
		Chartboost.didCacheMoreApps -= didCacheMoreApps;
		Chartboost.didDismissInterstitial -= didDismissInterstitial;
		Chartboost.didCloseInterstitial -= didCloseInterstitial;
		Chartboost.didClickInterstitial -= didClickInterstitial;
		Chartboost.shouldDisplayInterstitial -= shouldDisplayInterstitial;
		Chartboost.didDisplayInterstitial -= didDisplayInterstitial;
		Chartboost.didDismissMoreApps -= didDismissMoreApps;
		Chartboost.didCloseMoreApps -= didCloseMoreApps;
		Chartboost.didClickMoreApps -= didClickMoreApps;
		Chartboost.shouldDisplayMoreApps -= shouldDisplayMoreApps;
		Chartboost.didDisplayMoreApps -= didDisplayMoreApps;
		Chartboost.didFailToLoadRewardedVideo -= didFailToLoadRewardedVideo;
		Chartboost.didDismissRewardedVideo -= didDismissRewardedVideo;
		Chartboost.didCloseRewardedVideo -= didCloseRewardedVideo;
		Chartboost.didClickRewardedVideo -= didClickRewardedVideo;
		Chartboost.didCacheRewardedVideo -= didCacheRewardedVideo;
		Chartboost.shouldDisplayRewardedVideo -= shouldDisplayRewardedVideo;
		Chartboost.didCompleteRewardedVideo -= didCompleteRewardedVideo;
		Chartboost.didDisplayRewardedVideo -= didDisplayRewardedVideo;
		Chartboost.didCacheInPlay -= didCacheInPlay;
		Chartboost.didFailToLoadInPlay -= didFailToLoadInPlay;
		Chartboost.didPauseClickForConfirmation -= didPauseClickForConfirmation;
	}
}

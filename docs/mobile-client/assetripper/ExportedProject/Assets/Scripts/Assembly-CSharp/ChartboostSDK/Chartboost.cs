using System;
using System.Collections;
using System.Diagnostics;
using System.Threading;
using UnityEngine;
using UnityEngine.EventSystems;

namespace ChartboostSDK
{
	public class Chartboost : MonoBehaviour
	{
		[DebuggerBrowsable(DebuggerBrowsableState.Never)]
		private static Action<bool> didInitialize__BackingField;

		[DebuggerBrowsable(DebuggerBrowsableState.Never)]
		private static Func<CBLocation, bool> shouldDisplayInterstitial__BackingField;

		[DebuggerBrowsable(DebuggerBrowsableState.Never)]
		private static Action<CBLocation> didDisplayInterstitial__BackingField;

		[DebuggerBrowsable(DebuggerBrowsableState.Never)]
		private static Action<CBLocation> didCacheInterstitial__BackingField;

		[DebuggerBrowsable(DebuggerBrowsableState.Never)]
		private static Action<CBLocation> didClickInterstitial__BackingField;

		[DebuggerBrowsable(DebuggerBrowsableState.Never)]
		private static Action<CBLocation> didCloseInterstitial__BackingField;

		[DebuggerBrowsable(DebuggerBrowsableState.Never)]
		private static Action<CBLocation> didDismissInterstitial__BackingField;

		[DebuggerBrowsable(DebuggerBrowsableState.Never)]
		private static Action<CBLocation, CBImpressionError> didFailToLoadInterstitial__BackingField;

		[DebuggerBrowsable(DebuggerBrowsableState.Never)]
		private static Action<CBLocation, CBClickError> didFailToRecordClick__BackingField;

		[DebuggerBrowsable(DebuggerBrowsableState.Never)]
		private static Func<CBLocation, bool> shouldDisplayMoreApps__BackingField;

		[DebuggerBrowsable(DebuggerBrowsableState.Never)]
		private static Action<CBLocation> didDisplayMoreApps__BackingField;

		[DebuggerBrowsable(DebuggerBrowsableState.Never)]
		private static Action<CBLocation> didCacheMoreApps__BackingField;

		[DebuggerBrowsable(DebuggerBrowsableState.Never)]
		private static Action<CBLocation> didClickMoreApps__BackingField;

		[DebuggerBrowsable(DebuggerBrowsableState.Never)]
		private static Action<CBLocation> didCloseMoreApps__BackingField;

		[DebuggerBrowsable(DebuggerBrowsableState.Never)]
		private static Action<CBLocation> didDismissMoreApps__BackingField;

		[DebuggerBrowsable(DebuggerBrowsableState.Never)]
		private static Action<CBLocation, CBImpressionError> didFailToLoadMoreApps__BackingField;

		[DebuggerBrowsable(DebuggerBrowsableState.Never)]
		private static Func<CBLocation, bool> shouldDisplayRewardedVideo__BackingField;

		[DebuggerBrowsable(DebuggerBrowsableState.Never)]
		private static Action<CBLocation> didDisplayRewardedVideo__BackingField;

		[DebuggerBrowsable(DebuggerBrowsableState.Never)]
		private static Action<CBLocation> didCacheRewardedVideo__BackingField;

		[DebuggerBrowsable(DebuggerBrowsableState.Never)]
		private static Action<CBLocation> didClickRewardedVideo__BackingField;

		[DebuggerBrowsable(DebuggerBrowsableState.Never)]
		private static Action<CBLocation> didCloseRewardedVideo__BackingField;

		[DebuggerBrowsable(DebuggerBrowsableState.Never)]
		private static Action<CBLocation> didDismissRewardedVideo__BackingField;

		[DebuggerBrowsable(DebuggerBrowsableState.Never)]
		private static Action<CBLocation, int> didCompleteRewardedVideo__BackingField;

		[DebuggerBrowsable(DebuggerBrowsableState.Never)]
		private static Action<CBLocation, CBImpressionError> didFailToLoadRewardedVideo__BackingField;

		[DebuggerBrowsable(DebuggerBrowsableState.Never)]
		private static Action<CBLocation> didCacheInPlay__BackingField;

		[DebuggerBrowsable(DebuggerBrowsableState.Never)]
		private static Action<CBLocation, CBImpressionError> didFailToLoadInPlay__BackingField;

		[DebuggerBrowsable(DebuggerBrowsableState.Never)]
		private static Action<CBLocation> willDisplayVideo__BackingField;

		[DebuggerBrowsable(DebuggerBrowsableState.Never)]
		private static Action didPauseClickForConfirmation__BackingField;

		private static bool showingAgeGate;

		private static Chartboost instance;

		private static bool isPaused;

		private static bool shouldPause;

		private static float lastTimeScale;

		private static EventSystem kEventSystem;

		public static event Action<bool> didInitialize
		{
			add
			{
				Action<bool> action = didInitialize__BackingField;
				Action<bool> action2;
				do
				{
					action2 = action;
					action = Interlocked.CompareExchange(ref didInitialize__BackingField, (Action<bool>)Delegate.Combine(action2, value), action);
				}
				while ((object)action != action2);
			}
			remove
			{
				Action<bool> action = didInitialize__BackingField;
				Action<bool> action2;
				do
				{
					action2 = action;
					action = Interlocked.CompareExchange(ref didInitialize__BackingField, (Action<bool>)Delegate.Remove(action2, value), action);
				}
				while ((object)action != action2);
			}
		}

		public static event Func<CBLocation, bool> shouldDisplayInterstitial
		{
			add
			{
				Func<CBLocation, bool> func = shouldDisplayInterstitial__BackingField;
				Func<CBLocation, bool> func2;
				do
				{
					func2 = func;
					func = Interlocked.CompareExchange(ref shouldDisplayInterstitial__BackingField, (Func<CBLocation, bool>)Delegate.Combine(func2, value), func);
				}
				while ((object)func != func2);
			}
			remove
			{
				Func<CBLocation, bool> func = shouldDisplayInterstitial__BackingField;
				Func<CBLocation, bool> func2;
				do
				{
					func2 = func;
					func = Interlocked.CompareExchange(ref shouldDisplayInterstitial__BackingField, (Func<CBLocation, bool>)Delegate.Remove(func2, value), func);
				}
				while ((object)func != func2);
			}
		}

		[Obsolete("didDisplayInterstitial is not Available on Android Unity")]
		public static event Action<CBLocation> didDisplayInterstitial
		{
			add
			{
				Action<CBLocation> action = didDisplayInterstitial__BackingField;
				Action<CBLocation> action2;
				do
				{
					action2 = action;
					action = Interlocked.CompareExchange(ref didDisplayInterstitial__BackingField, (Action<CBLocation>)Delegate.Combine(action2, value), action);
				}
				while ((object)action != action2);
			}
			remove
			{
				Action<CBLocation> action = didDisplayInterstitial__BackingField;
				Action<CBLocation> action2;
				do
				{
					action2 = action;
					action = Interlocked.CompareExchange(ref didDisplayInterstitial__BackingField, (Action<CBLocation>)Delegate.Remove(action2, value), action);
				}
				while ((object)action != action2);
			}
		}

		public static event Action<CBLocation> didCacheInterstitial
		{
			add
			{
				Action<CBLocation> action = didCacheInterstitial__BackingField;
				Action<CBLocation> action2;
				do
				{
					action2 = action;
					action = Interlocked.CompareExchange(ref didCacheInterstitial__BackingField, (Action<CBLocation>)Delegate.Combine(action2, value), action);
				}
				while ((object)action != action2);
			}
			remove
			{
				Action<CBLocation> action = didCacheInterstitial__BackingField;
				Action<CBLocation> action2;
				do
				{
					action2 = action;
					action = Interlocked.CompareExchange(ref didCacheInterstitial__BackingField, (Action<CBLocation>)Delegate.Remove(action2, value), action);
				}
				while ((object)action != action2);
			}
		}

		public static event Action<CBLocation> didClickInterstitial
		{
			add
			{
				Action<CBLocation> action = didClickInterstitial__BackingField;
				Action<CBLocation> action2;
				do
				{
					action2 = action;
					action = Interlocked.CompareExchange(ref didClickInterstitial__BackingField, (Action<CBLocation>)Delegate.Combine(action2, value), action);
				}
				while ((object)action != action2);
			}
			remove
			{
				Action<CBLocation> action = didClickInterstitial__BackingField;
				Action<CBLocation> action2;
				do
				{
					action2 = action;
					action = Interlocked.CompareExchange(ref didClickInterstitial__BackingField, (Action<CBLocation>)Delegate.Remove(action2, value), action);
				}
				while ((object)action != action2);
			}
		}

		public static event Action<CBLocation> didCloseInterstitial
		{
			add
			{
				Action<CBLocation> action = didCloseInterstitial__BackingField;
				Action<CBLocation> action2;
				do
				{
					action2 = action;
					action = Interlocked.CompareExchange(ref didCloseInterstitial__BackingField, (Action<CBLocation>)Delegate.Combine(action2, value), action);
				}
				while ((object)action != action2);
			}
			remove
			{
				Action<CBLocation> action = didCloseInterstitial__BackingField;
				Action<CBLocation> action2;
				do
				{
					action2 = action;
					action = Interlocked.CompareExchange(ref didCloseInterstitial__BackingField, (Action<CBLocation>)Delegate.Remove(action2, value), action);
				}
				while ((object)action != action2);
			}
		}

		public static event Action<CBLocation> didDismissInterstitial
		{
			add
			{
				Action<CBLocation> action = didDismissInterstitial__BackingField;
				Action<CBLocation> action2;
				do
				{
					action2 = action;
					action = Interlocked.CompareExchange(ref didDismissInterstitial__BackingField, (Action<CBLocation>)Delegate.Combine(action2, value), action);
				}
				while ((object)action != action2);
			}
			remove
			{
				Action<CBLocation> action = didDismissInterstitial__BackingField;
				Action<CBLocation> action2;
				do
				{
					action2 = action;
					action = Interlocked.CompareExchange(ref didDismissInterstitial__BackingField, (Action<CBLocation>)Delegate.Remove(action2, value), action);
				}
				while ((object)action != action2);
			}
		}

		public static event Action<CBLocation, CBImpressionError> didFailToLoadInterstitial
		{
			add
			{
				Action<CBLocation, CBImpressionError> action = didFailToLoadInterstitial__BackingField;
				Action<CBLocation, CBImpressionError> action2;
				do
				{
					action2 = action;
					action = Interlocked.CompareExchange(ref didFailToLoadInterstitial__BackingField, (Action<CBLocation, CBImpressionError>)Delegate.Combine(action2, value), action);
				}
				while ((object)action != action2);
			}
			remove
			{
				Action<CBLocation, CBImpressionError> action = didFailToLoadInterstitial__BackingField;
				Action<CBLocation, CBImpressionError> action2;
				do
				{
					action2 = action;
					action = Interlocked.CompareExchange(ref didFailToLoadInterstitial__BackingField, (Action<CBLocation, CBImpressionError>)Delegate.Remove(action2, value), action);
				}
				while ((object)action != action2);
			}
		}

		public static event Action<CBLocation, CBClickError> didFailToRecordClick
		{
			add
			{
				Action<CBLocation, CBClickError> action = didFailToRecordClick__BackingField;
				Action<CBLocation, CBClickError> action2;
				do
				{
					action2 = action;
					action = Interlocked.CompareExchange(ref didFailToRecordClick__BackingField, (Action<CBLocation, CBClickError>)Delegate.Combine(action2, value), action);
				}
				while ((object)action != action2);
			}
			remove
			{
				Action<CBLocation, CBClickError> action = didFailToRecordClick__BackingField;
				Action<CBLocation, CBClickError> action2;
				do
				{
					action2 = action;
					action = Interlocked.CompareExchange(ref didFailToRecordClick__BackingField, (Action<CBLocation, CBClickError>)Delegate.Remove(action2, value), action);
				}
				while ((object)action != action2);
			}
		}

		[Obsolete("shouldDisplayMoreApps is deprecated and no-op.")]
		public static event Func<CBLocation, bool> shouldDisplayMoreApps
		{
			add
			{
				Func<CBLocation, bool> func = shouldDisplayMoreApps__BackingField;
				Func<CBLocation, bool> func2;
				do
				{
					func2 = func;
					func = Interlocked.CompareExchange(ref shouldDisplayMoreApps__BackingField, (Func<CBLocation, bool>)Delegate.Combine(func2, value), func);
				}
				while ((object)func != func2);
			}
			remove
			{
				Func<CBLocation, bool> func = shouldDisplayMoreApps__BackingField;
				Func<CBLocation, bool> func2;
				do
				{
					func2 = func;
					func = Interlocked.CompareExchange(ref shouldDisplayMoreApps__BackingField, (Func<CBLocation, bool>)Delegate.Remove(func2, value), func);
				}
				while ((object)func != func2);
			}
		}

		[Obsolete("didDisplayMoreApps is not Available on Android Unity")]
		public static event Action<CBLocation> didDisplayMoreApps
		{
			add
			{
				Action<CBLocation> action = didDisplayMoreApps__BackingField;
				Action<CBLocation> action2;
				do
				{
					action2 = action;
					action = Interlocked.CompareExchange(ref didDisplayMoreApps__BackingField, (Action<CBLocation>)Delegate.Combine(action2, value), action);
				}
				while ((object)action != action2);
			}
			remove
			{
				Action<CBLocation> action = didDisplayMoreApps__BackingField;
				Action<CBLocation> action2;
				do
				{
					action2 = action;
					action = Interlocked.CompareExchange(ref didDisplayMoreApps__BackingField, (Action<CBLocation>)Delegate.Remove(action2, value), action);
				}
				while ((object)action != action2);
			}
		}

		[Obsolete("didCacheMoreApps is deprecated and no-op.")]
		public static event Action<CBLocation> didCacheMoreApps
		{
			add
			{
				Action<CBLocation> action = didCacheMoreApps__BackingField;
				Action<CBLocation> action2;
				do
				{
					action2 = action;
					action = Interlocked.CompareExchange(ref didCacheMoreApps__BackingField, (Action<CBLocation>)Delegate.Combine(action2, value), action);
				}
				while ((object)action != action2);
			}
			remove
			{
				Action<CBLocation> action = didCacheMoreApps__BackingField;
				Action<CBLocation> action2;
				do
				{
					action2 = action;
					action = Interlocked.CompareExchange(ref didCacheMoreApps__BackingField, (Action<CBLocation>)Delegate.Remove(action2, value), action);
				}
				while ((object)action != action2);
			}
		}

		[Obsolete("didClickMoreApps is deprecated and no-op.")]
		public static event Action<CBLocation> didClickMoreApps
		{
			add
			{
				Action<CBLocation> action = didClickMoreApps__BackingField;
				Action<CBLocation> action2;
				do
				{
					action2 = action;
					action = Interlocked.CompareExchange(ref didClickMoreApps__BackingField, (Action<CBLocation>)Delegate.Combine(action2, value), action);
				}
				while ((object)action != action2);
			}
			remove
			{
				Action<CBLocation> action = didClickMoreApps__BackingField;
				Action<CBLocation> action2;
				do
				{
					action2 = action;
					action = Interlocked.CompareExchange(ref didClickMoreApps__BackingField, (Action<CBLocation>)Delegate.Remove(action2, value), action);
				}
				while ((object)action != action2);
			}
		}

		[Obsolete("didCloseMoreApps is deprecated and no-op.")]
		public static event Action<CBLocation> didCloseMoreApps
		{
			add
			{
				Action<CBLocation> action = didCloseMoreApps__BackingField;
				Action<CBLocation> action2;
				do
				{
					action2 = action;
					action = Interlocked.CompareExchange(ref didCloseMoreApps__BackingField, (Action<CBLocation>)Delegate.Combine(action2, value), action);
				}
				while ((object)action != action2);
			}
			remove
			{
				Action<CBLocation> action = didCloseMoreApps__BackingField;
				Action<CBLocation> action2;
				do
				{
					action2 = action;
					action = Interlocked.CompareExchange(ref didCloseMoreApps__BackingField, (Action<CBLocation>)Delegate.Remove(action2, value), action);
				}
				while ((object)action != action2);
			}
		}

		[Obsolete("didDismissMoreApps is deprecated and no-op.")]
		public static event Action<CBLocation> didDismissMoreApps
		{
			add
			{
				Action<CBLocation> action = didDismissMoreApps__BackingField;
				Action<CBLocation> action2;
				do
				{
					action2 = action;
					action = Interlocked.CompareExchange(ref didDismissMoreApps__BackingField, (Action<CBLocation>)Delegate.Combine(action2, value), action);
				}
				while ((object)action != action2);
			}
			remove
			{
				Action<CBLocation> action = didDismissMoreApps__BackingField;
				Action<CBLocation> action2;
				do
				{
					action2 = action;
					action = Interlocked.CompareExchange(ref didDismissMoreApps__BackingField, (Action<CBLocation>)Delegate.Remove(action2, value), action);
				}
				while ((object)action != action2);
			}
		}

		[Obsolete("didFailToLoadMoreApps is deprecated and no-op.")]
		public static event Action<CBLocation, CBImpressionError> didFailToLoadMoreApps
		{
			add
			{
				Action<CBLocation, CBImpressionError> action = didFailToLoadMoreApps__BackingField;
				Action<CBLocation, CBImpressionError> action2;
				do
				{
					action2 = action;
					action = Interlocked.CompareExchange(ref didFailToLoadMoreApps__BackingField, (Action<CBLocation, CBImpressionError>)Delegate.Combine(action2, value), action);
				}
				while ((object)action != action2);
			}
			remove
			{
				Action<CBLocation, CBImpressionError> action = didFailToLoadMoreApps__BackingField;
				Action<CBLocation, CBImpressionError> action2;
				do
				{
					action2 = action;
					action = Interlocked.CompareExchange(ref didFailToLoadMoreApps__BackingField, (Action<CBLocation, CBImpressionError>)Delegate.Remove(action2, value), action);
				}
				while ((object)action != action2);
			}
		}

		public static event Func<CBLocation, bool> shouldDisplayRewardedVideo
		{
			add
			{
				Func<CBLocation, bool> func = shouldDisplayRewardedVideo__BackingField;
				Func<CBLocation, bool> func2;
				do
				{
					func2 = func;
					func = Interlocked.CompareExchange(ref shouldDisplayRewardedVideo__BackingField, (Func<CBLocation, bool>)Delegate.Combine(func2, value), func);
				}
				while ((object)func != func2);
			}
			remove
			{
				Func<CBLocation, bool> func = shouldDisplayRewardedVideo__BackingField;
				Func<CBLocation, bool> func2;
				do
				{
					func2 = func;
					func = Interlocked.CompareExchange(ref shouldDisplayRewardedVideo__BackingField, (Func<CBLocation, bool>)Delegate.Remove(func2, value), func);
				}
				while ((object)func != func2);
			}
		}

		[Obsolete("didDisplayRewardedVideo is not Available on Android Unity")]
		public static event Action<CBLocation> didDisplayRewardedVideo
		{
			add
			{
				Action<CBLocation> action = didDisplayRewardedVideo__BackingField;
				Action<CBLocation> action2;
				do
				{
					action2 = action;
					action = Interlocked.CompareExchange(ref didDisplayRewardedVideo__BackingField, (Action<CBLocation>)Delegate.Combine(action2, value), action);
				}
				while ((object)action != action2);
			}
			remove
			{
				Action<CBLocation> action = didDisplayRewardedVideo__BackingField;
				Action<CBLocation> action2;
				do
				{
					action2 = action;
					action = Interlocked.CompareExchange(ref didDisplayRewardedVideo__BackingField, (Action<CBLocation>)Delegate.Remove(action2, value), action);
				}
				while ((object)action != action2);
			}
		}

		public static event Action<CBLocation> didCacheRewardedVideo
		{
			add
			{
				Action<CBLocation> action = didCacheRewardedVideo__BackingField;
				Action<CBLocation> action2;
				do
				{
					action2 = action;
					action = Interlocked.CompareExchange(ref didCacheRewardedVideo__BackingField, (Action<CBLocation>)Delegate.Combine(action2, value), action);
				}
				while ((object)action != action2);
			}
			remove
			{
				Action<CBLocation> action = didCacheRewardedVideo__BackingField;
				Action<CBLocation> action2;
				do
				{
					action2 = action;
					action = Interlocked.CompareExchange(ref didCacheRewardedVideo__BackingField, (Action<CBLocation>)Delegate.Remove(action2, value), action);
				}
				while ((object)action != action2);
			}
		}

		public static event Action<CBLocation> didClickRewardedVideo
		{
			add
			{
				Action<CBLocation> action = didClickRewardedVideo__BackingField;
				Action<CBLocation> action2;
				do
				{
					action2 = action;
					action = Interlocked.CompareExchange(ref didClickRewardedVideo__BackingField, (Action<CBLocation>)Delegate.Combine(action2, value), action);
				}
				while ((object)action != action2);
			}
			remove
			{
				Action<CBLocation> action = didClickRewardedVideo__BackingField;
				Action<CBLocation> action2;
				do
				{
					action2 = action;
					action = Interlocked.CompareExchange(ref didClickRewardedVideo__BackingField, (Action<CBLocation>)Delegate.Remove(action2, value), action);
				}
				while ((object)action != action2);
			}
		}

		public static event Action<CBLocation> didCloseRewardedVideo
		{
			add
			{
				Action<CBLocation> action = didCloseRewardedVideo__BackingField;
				Action<CBLocation> action2;
				do
				{
					action2 = action;
					action = Interlocked.CompareExchange(ref didCloseRewardedVideo__BackingField, (Action<CBLocation>)Delegate.Combine(action2, value), action);
				}
				while ((object)action != action2);
			}
			remove
			{
				Action<CBLocation> action = didCloseRewardedVideo__BackingField;
				Action<CBLocation> action2;
				do
				{
					action2 = action;
					action = Interlocked.CompareExchange(ref didCloseRewardedVideo__BackingField, (Action<CBLocation>)Delegate.Remove(action2, value), action);
				}
				while ((object)action != action2);
			}
		}

		public static event Action<CBLocation> didDismissRewardedVideo
		{
			add
			{
				Action<CBLocation> action = didDismissRewardedVideo__BackingField;
				Action<CBLocation> action2;
				do
				{
					action2 = action;
					action = Interlocked.CompareExchange(ref didDismissRewardedVideo__BackingField, (Action<CBLocation>)Delegate.Combine(action2, value), action);
				}
				while ((object)action != action2);
			}
			remove
			{
				Action<CBLocation> action = didDismissRewardedVideo__BackingField;
				Action<CBLocation> action2;
				do
				{
					action2 = action;
					action = Interlocked.CompareExchange(ref didDismissRewardedVideo__BackingField, (Action<CBLocation>)Delegate.Remove(action2, value), action);
				}
				while ((object)action != action2);
			}
		}

		public static event Action<CBLocation, int> didCompleteRewardedVideo
		{
			add
			{
				Action<CBLocation, int> action = didCompleteRewardedVideo__BackingField;
				Action<CBLocation, int> action2;
				do
				{
					action2 = action;
					action = Interlocked.CompareExchange(ref didCompleteRewardedVideo__BackingField, (Action<CBLocation, int>)Delegate.Combine(action2, value), action);
				}
				while ((object)action != action2);
			}
			remove
			{
				Action<CBLocation, int> action = didCompleteRewardedVideo__BackingField;
				Action<CBLocation, int> action2;
				do
				{
					action2 = action;
					action = Interlocked.CompareExchange(ref didCompleteRewardedVideo__BackingField, (Action<CBLocation, int>)Delegate.Remove(action2, value), action);
				}
				while ((object)action != action2);
			}
		}

		public static event Action<CBLocation, CBImpressionError> didFailToLoadRewardedVideo
		{
			add
			{
				Action<CBLocation, CBImpressionError> action = didFailToLoadRewardedVideo__BackingField;
				Action<CBLocation, CBImpressionError> action2;
				do
				{
					action2 = action;
					action = Interlocked.CompareExchange(ref didFailToLoadRewardedVideo__BackingField, (Action<CBLocation, CBImpressionError>)Delegate.Combine(action2, value), action);
				}
				while ((object)action != action2);
			}
			remove
			{
				Action<CBLocation, CBImpressionError> action = didFailToLoadRewardedVideo__BackingField;
				Action<CBLocation, CBImpressionError> action2;
				do
				{
					action2 = action;
					action = Interlocked.CompareExchange(ref didFailToLoadRewardedVideo__BackingField, (Action<CBLocation, CBImpressionError>)Delegate.Remove(action2, value), action);
				}
				while ((object)action != action2);
			}
		}

		public static event Action<CBLocation> didCacheInPlay
		{
			add
			{
				Action<CBLocation> action = didCacheInPlay__BackingField;
				Action<CBLocation> action2;
				do
				{
					action2 = action;
					action = Interlocked.CompareExchange(ref didCacheInPlay__BackingField, (Action<CBLocation>)Delegate.Combine(action2, value), action);
				}
				while ((object)action != action2);
			}
			remove
			{
				Action<CBLocation> action = didCacheInPlay__BackingField;
				Action<CBLocation> action2;
				do
				{
					action2 = action;
					action = Interlocked.CompareExchange(ref didCacheInPlay__BackingField, (Action<CBLocation>)Delegate.Remove(action2, value), action);
				}
				while ((object)action != action2);
			}
		}

		public static event Action<CBLocation, CBImpressionError> didFailToLoadInPlay
		{
			add
			{
				Action<CBLocation, CBImpressionError> action = didFailToLoadInPlay__BackingField;
				Action<CBLocation, CBImpressionError> action2;
				do
				{
					action2 = action;
					action = Interlocked.CompareExchange(ref didFailToLoadInPlay__BackingField, (Action<CBLocation, CBImpressionError>)Delegate.Combine(action2, value), action);
				}
				while ((object)action != action2);
			}
			remove
			{
				Action<CBLocation, CBImpressionError> action = didFailToLoadInPlay__BackingField;
				Action<CBLocation, CBImpressionError> action2;
				do
				{
					action2 = action;
					action = Interlocked.CompareExchange(ref didFailToLoadInPlay__BackingField, (Action<CBLocation, CBImpressionError>)Delegate.Remove(action2, value), action);
				}
				while ((object)action != action2);
			}
		}

		public static event Action<CBLocation> willDisplayVideo
		{
			add
			{
				Action<CBLocation> action = willDisplayVideo__BackingField;
				Action<CBLocation> action2;
				do
				{
					action2 = action;
					action = Interlocked.CompareExchange(ref willDisplayVideo__BackingField, (Action<CBLocation>)Delegate.Combine(action2, value), action);
				}
				while ((object)action != action2);
			}
			remove
			{
				Action<CBLocation> action = willDisplayVideo__BackingField;
				Action<CBLocation> action2;
				do
				{
					action2 = action;
					action = Interlocked.CompareExchange(ref willDisplayVideo__BackingField, (Action<CBLocation>)Delegate.Remove(action2, value), action);
				}
				while ((object)action != action2);
			}
		}

		public static event Action didPauseClickForConfirmation
		{
			add
			{
				Action action = didPauseClickForConfirmation__BackingField;
				Action action2;
				do
				{
					action2 = action;
					action = Interlocked.CompareExchange(ref didPauseClickForConfirmation__BackingField, (Action)Delegate.Combine(action2, value), action);
				}
				while ((object)action != action2);
			}
			remove
			{
				Action action = didPauseClickForConfirmation__BackingField;
				Action action2;
				do
				{
					action2 = action;
					action = Interlocked.CompareExchange(ref didPauseClickForConfirmation__BackingField, (Action)Delegate.Remove(action2, value), action);
				}
				while ((object)action != action2);
			}
		}

		public static bool isInitialized()
		{
			return CBExternal.isInitialized();
		}

		public static bool isAnyViewVisible()
		{
			return CBExternal.isAnyViewVisible();
		}

		public static void cacheInterstitial(CBLocation location)
		{
			CBExternal.cacheInterstitial(location);
		}

		public static bool hasInterstitial(CBLocation location)
		{
			return CBExternal.hasInterstitial(location);
		}

		public static void showInterstitial(CBLocation location)
		{
			CBExternal.showInterstitial(location);
		}

		[Obsolete("cacheMoreApps is deprecated and no-op.")]
		public static void cacheMoreApps(CBLocation location)
		{
		}

		[Obsolete("hasMoreApps is deprecated and no-op.")]
		public static bool hasMoreApps(CBLocation location)
		{
			return false;
		}

		[Obsolete("showMoreApps is deprecated and no-op.")]
		public static void showMoreApps(CBLocation location)
		{
		}

		public static void cacheRewardedVideo(CBLocation location)
		{
			CBExternal.cacheRewardedVideo(location);
		}

		public static bool hasRewardedVideo(CBLocation location)
		{
			return CBExternal.hasRewardedVideo(location);
		}

		public static void showRewardedVideo(CBLocation location)
		{
			CBExternal.showRewardedVideo(location);
		}

		public static void cacheInPlay(CBLocation location)
		{
			CBExternal.cacheInPlay(location);
		}

		public static bool hasInPlay(CBLocation location)
		{
			return CBExternal.hasInPlay(location);
		}

		public static CBInPlay getInPlay(CBLocation location)
		{
			return CBExternal.getInPlay(location);
		}

		public static void didPassAgeGate(bool pass)
		{
			if (showingAgeGate)
			{
				doShowAgeGate(false);
				CBExternal.didPassAgeGate(pass);
			}
		}

		[Obsolete("Age Gate is only available in iOS")]
		public static void setShouldPauseClickForConfirmation(bool shouldPause)
		{
		}

		public static string getCustomId()
		{
			return CBExternal.getCustomId();
		}

		public static void setCustomId(string customId)
		{
			CBExternal.setCustomId(customId);
		}

		public static bool getAutoCacheAds()
		{
			return CBExternal.getAutoCacheAds();
		}

		public static void setAutoCacheAds(bool autoCacheAds)
		{
			CBExternal.setAutoCacheAds(autoCacheAds);
		}

		public static void setShouldRequestInterstitialsInFirstSession(bool shouldRequest)
		{
			CBExternal.setShouldRequestInterstitialsInFirstSession(shouldRequest);
		}

		[Obsolete("setShouldDisplayLoadingViewForMoreApps is deprecated and no-op.")]
		public static void setShouldDisplayLoadingViewForMoreApps(bool shouldDisplay)
		{
		}

		public static void setShouldPrefetchVideoContent(bool shouldPrefetch)
		{
			CBExternal.setShouldPrefetchVideoContent(shouldPrefetch);
		}

		public static void trackLevelInfo(string eventLabel, CBLevelType type, int mainLevel, int subLevel, string description)
		{
			CBExternal.trackLevelInfo(eventLabel, type, mainLevel, subLevel, description);
		}

		public static void trackLevelInfo(string eventLabel, CBLevelType type, int mainLevel, string description)
		{
			CBExternal.trackLevelInfo(eventLabel, type, mainLevel, description);
		}

		public static void trackInAppGooglePlayPurchaseEvent(string title, string description, string price, string currency, string productID, string purchaseData, string purchaseSignature)
		{
			CBExternal.trackInAppGooglePlayPurchaseEvent(title, description, price, currency, productID, purchaseData, purchaseSignature);
		}

		public static void trackInAppAmazonStorePurchaseEvent(string title, string description, string price, string currency, string productID, string userID, string purchaseToken)
		{
			CBExternal.trackInAppAmazonStorePurchaseEvent(title, description, price, currency, productID, userID, purchaseToken);
		}

		public static void setMediation(CBMediation mediator, string version)
		{
			CBExternal.setMediation(mediator, version);
		}

		public static void restrictDataCollection(bool limit)
		{
			CBExternal.restrictDataCollection(limit);
		}

		public static void setMuted(bool mute)
		{
			CBExternal.setMuted(mute);
		}

		public static Chartboost Create()
		{
			if (instance == null)
			{
				GameObject gameObject = new GameObject("Chartboost");
				instance = gameObject.AddComponent<Chartboost>();
			}
			else
			{
				UnityEngine.Debug.LogWarning("CHARTBOOST: Chartboost instance already exists. Create() ignored");
			}
			return instance;
		}

		public static Chartboost CreateWithAppId(string appId, string appSignature)
		{
			CBSettings.setAppId(appId, appSignature);
			return Create();
		}

		private void Awake()
		{
			if (instance == null)
			{
				instance = this;
				CBExternal.init();
				CBExternal.setGameObjectName(base.gameObject.name);
				UnityEngine.Object.DontDestroyOnLoad(base.gameObject);
				showingAgeGate = false;
			}
			else
			{
				UnityEngine.Object.Destroy(base.gameObject);
			}
		}

		private void OnDestroy()
		{
			if (this == instance)
			{
				instance = null;
				CBExternal.destroy();
			}
		}

		private void OnDisable()
		{
			if (this == instance)
			{
				instance = null;
				CBExternal.destroy();
			}
		}

		private static CBImpressionError impressionErrorFromInt(object errorObj)
		{
			bool flag = Application.platform == RuntimePlatform.IPhonePlayer;
			int num;
			try
			{
				num = Convert.ToInt32(errorObj);
			}
			catch
			{
				num = -1;
			}
			int num2 = 10;
			if (!flag)
			{
				num2 = 18;
			}
			if (num < 0 || num > num2)
			{
				return CBImpressionError.Internal;
			}
			if (flag && num == 8)
			{
				return CBImpressionError.UserCancellation;
			}
			if (flag && num == 9)
			{
				return CBImpressionError.InvalidLocation;
			}
			if (flag && num == 10)
			{
				return CBImpressionError.PrefetchingIncomplete;
			}
			return (CBImpressionError)num;
		}

		private static CBClickError clickErrorFromInt(object errorObj)
		{
			int num;
			try
			{
				num = Convert.ToInt32(errorObj);
			}
			catch
			{
				num = -1;
			}
			int num2 = 3;
			if (num < 0 || num > num2)
			{
				return CBClickError.Internal;
			}
			return (CBClickError)num;
		}

		private void didInitializeEvent(string data)
		{
			if (didInitialize__BackingField != null)
			{
				didInitialize__BackingField(Convert.ToBoolean(data));
			}
		}

		private void didFailToLoadInterstitialEvent(string dataString)
		{
			Hashtable hashtable = (Hashtable)CBJSON.Deserialize(dataString);
			CBImpressionError arg = impressionErrorFromInt(hashtable["errorCode"]);
			if (didFailToLoadInterstitial__BackingField != null)
			{
				didFailToLoadInterstitial__BackingField(CBLocation.locationFromName(hashtable["location"] as string), arg);
			}
		}

		private void didDismissInterstitialEvent(string location)
		{
			doUnityPause(false, false);
			if (didDismissInterstitial__BackingField != null)
			{
				didDismissInterstitial__BackingField(CBLocation.locationFromName(location));
			}
		}

		private void didClickInterstitialEvent(string location)
		{
			if (didClickInterstitial__BackingField != null)
			{
				didClickInterstitial__BackingField(CBLocation.locationFromName(location));
			}
		}

		private void didCloseInterstitialEvent(string location)
		{
			if (didCloseInterstitial__BackingField != null)
			{
				didCloseInterstitial__BackingField(CBLocation.locationFromName(location));
			}
		}

		private void didCacheInterstitialEvent(string location)
		{
			if (didCacheInterstitial__BackingField != null)
			{
				didCacheInterstitial__BackingField(CBLocation.locationFromName(location));
			}
		}

		private void shouldDisplayInterstitialEvent(string location)
		{
			bool flag = true;
			if (shouldDisplayInterstitial__BackingField != null)
			{
				flag = shouldDisplayInterstitial__BackingField(CBLocation.locationFromName(location));
			}
			CBExternal.chartBoostShouldDisplayInterstitialCallbackResult(flag);
			if (flag)
			{
				showInterstitial(CBLocation.locationFromName(location));
			}
		}

		public void didDisplayInterstitialEvent(string location)
		{
			doUnityPause(true, true);
			if (didDisplayInterstitial__BackingField != null)
			{
				didDisplayInterstitial__BackingField(CBLocation.locationFromName(location));
			}
		}

		private void didFailToRecordClickEvent(string dataString)
		{
			Hashtable hashtable = (Hashtable)CBJSON.Deserialize(dataString);
			CBClickError arg = clickErrorFromInt(hashtable["errorCode"]);
			if (didFailToRecordClick__BackingField != null)
			{
				didFailToRecordClick__BackingField(CBLocation.locationFromName(hashtable["location"] as string), arg);
			}
		}

		private void didFailToLoadRewardedVideoEvent(string dataString)
		{
			Hashtable hashtable = (Hashtable)CBJSON.Deserialize(dataString);
			CBImpressionError arg = impressionErrorFromInt(hashtable["errorCode"]);
			if (didFailToLoadRewardedVideo__BackingField != null)
			{
				didFailToLoadRewardedVideo__BackingField(CBLocation.locationFromName(hashtable["location"] as string), arg);
			}
		}

		private void didDismissRewardedVideoEvent(string location)
		{
			doUnityPause(false, false);
			if (didDismissRewardedVideo__BackingField != null)
			{
				didDismissRewardedVideo__BackingField(CBLocation.locationFromName(location));
			}
		}

		private void didClickRewardedVideoEvent(string location)
		{
			if (didClickRewardedVideo__BackingField != null)
			{
				didClickRewardedVideo__BackingField(CBLocation.locationFromName(location));
			}
		}

		private void didCloseRewardedVideoEvent(string location)
		{
			if (didCloseRewardedVideo__BackingField != null)
			{
				didCloseRewardedVideo__BackingField(CBLocation.locationFromName(location));
			}
		}

		private void didCacheRewardedVideoEvent(string location)
		{
			if (didCacheRewardedVideo__BackingField != null)
			{
				didCacheRewardedVideo__BackingField(CBLocation.locationFromName(location));
			}
		}

		private void shouldDisplayRewardedVideoEvent(string location)
		{
			bool flag = true;
			if (shouldDisplayRewardedVideo__BackingField != null)
			{
				flag = shouldDisplayRewardedVideo__BackingField(CBLocation.locationFromName(location));
			}
			CBExternal.chartBoostShouldDisplayRewardedVideoCallbackResult(flag);
			if (flag)
			{
				showRewardedVideo(CBLocation.locationFromName(location));
			}
		}

		private void didCompleteRewardedVideoEvent(string dataString)
		{
			Hashtable hashtable = (Hashtable)CBJSON.Deserialize(dataString);
			int arg;
			try
			{
				arg = Convert.ToInt32(hashtable["reward"]);
			}
			catch
			{
				arg = 0;
			}
			if (didCompleteRewardedVideo__BackingField != null)
			{
				didCompleteRewardedVideo__BackingField(CBLocation.locationFromName(hashtable["location"] as string), arg);
			}
		}

		private void didDisplayRewardedVideoEvent(string location)
		{
			doUnityPause(true, true);
			if (didDisplayRewardedVideo__BackingField != null)
			{
				didDisplayRewardedVideo__BackingField(CBLocation.locationFromName(location));
			}
		}

		private void didCacheInPlayEvent(string location)
		{
			if (didCacheInPlay__BackingField != null)
			{
				didCacheInPlay__BackingField(CBLocation.locationFromName(location));
			}
		}

		private void didFailToLoadInPlayEvent(string dataString)
		{
			Hashtable hashtable = (Hashtable)CBJSON.Deserialize(dataString);
			CBImpressionError arg = impressionErrorFromInt(hashtable["errorCode"]);
			if (didFailToLoadInPlay__BackingField != null)
			{
				didFailToLoadInPlay__BackingField(CBLocation.locationFromName(hashtable["location"] as string), arg);
			}
		}

		private void didPauseClickForConfirmationEvent()
		{
		}

		private void willDisplayVideoEvent(string location)
		{
			if (willDisplayVideo__BackingField != null)
			{
				willDisplayVideo__BackingField(CBLocation.locationFromName(location));
			}
		}

		private static void doUnityPause(bool pause, bool setShouldPause)
		{
			shouldPause = setShouldPause;
			if (pause && !isPaused)
			{
				lastTimeScale = Time.timeScale;
				Time.timeScale = 0f;
				isPaused = true;
				disableUI(true);
			}
			else if (!pause && isPaused)
			{
				Time.timeScale = lastTimeScale;
				isPaused = false;
				disableUI(false);
			}
		}

		private static void doShowAgeGate(bool visible)
		{
			if (shouldPause)
			{
				doUnityPause(!visible, true);
			}
			showingAgeGate = visible;
		}

		private static void disableUI(bool pause)
		{
			if (pause && (bool)EventSystem.current)
			{
				kEventSystem = EventSystem.current;
				kEventSystem.enabled = false;
			}
			else if (!pause && (bool)kEventSystem)
			{
				kEventSystem.enabled = true;
				EventSystem.current = kEventSystem;
			}
		}

		public static bool isImpressionVisible()
		{
			return isPaused;
		}
	}
}

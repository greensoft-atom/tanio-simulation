using System;
using System.Collections;
using System.Diagnostics;
using System.Threading;
using UnityEngine;
using VoxelBusters.NativePlugins.Internal;
using VoxelBusters.Utility;

namespace VoxelBusters.NativePlugins
{
	public abstract class AchievementDescription : NPObject
	{
		public delegate void LoadAchievementDescriptionsCompletion(AchievementDescription[] _descriptions, string _error);

		private Texture2D m_image;

		[DebuggerBrowsable(DebuggerBrowsableState.Never)]
		private DownloadTexture.Completion DownloadImageFinishedEvent__BackingField;

		public string GlobalIdentifier { get; protected set; }

		public abstract string Identifier { get; protected set; }

		public abstract string Title { get; protected set; }

		public abstract string AchievedDescription { get; protected set; }

		public abstract string UnachievedDescription { get; protected set; }

		public abstract bool IsHidden { get; protected set; }

		public string InstanceID { get; private set; }

		[Obsolete("This property is deprecated. Instead use NPBinding.GameServices.GetNoOfStepsForCompletingAchievement method.")]
		public abstract int MaximumPoints { get; protected set; }

		private event DownloadTexture.Completion DownloadImageFinishedEvent
		{
			add
			{
				DownloadTexture.Completion completion = DownloadImageFinishedEvent__BackingField;
				DownloadTexture.Completion completion2;
				do
				{
					completion2 = completion;
					completion = Interlocked.CompareExchange(ref DownloadImageFinishedEvent__BackingField, (DownloadTexture.Completion)Delegate.Combine(completion2, value), completion);
				}
				while ((object)completion != completion2);
			}
			remove
			{
				DownloadTexture.Completion completion = DownloadImageFinishedEvent__BackingField;
				DownloadTexture.Completion completion2;
				do
				{
					completion2 = completion;
					completion = Interlocked.CompareExchange(ref DownloadImageFinishedEvent__BackingField, (DownloadTexture.Completion)Delegate.Remove(completion2, value), completion);
				}
				while ((object)completion != completion2);
			}
		}

		protected AchievementDescription()
			: base(NPObjectManager.eCollectionType.GAME_SERVICES)
		{
		}

		public void GetImageAsync(DownloadTexture.Completion _onCompletion)
		{
			DownloadImageFinishedEvent__BackingField = _onCompletion;
			if (m_image != null)
			{
				DownloadImageFinishedEvent__BackingField(m_image, null);
			}
			else
			{
				RequestForImage();
			}
		}

		protected virtual void RequestForImage()
		{
		}

		public override string ToString()
		{
			return string.Format("[AchievementDescription: Identifier={0}, Title={1}, IsHidden={2}]", Identifier, Title, IsHidden);
		}

		protected virtual void RequestForImageFinished(IDictionary _dataDict)
		{
		}

		protected void RequestForImageFinished(URL _imagePathURL, string _error)
		{
			if (_error != null)
			{
				DownloadImageFinished(null, _error);
				return;
			}
			DownloadTexture downloadTexture = new DownloadTexture(_imagePathURL, true, true);
			downloadTexture.OnCompletion = (Texture2D _image, string _downloadError) =>
			{
				DownloadImageFinished(_image, _downloadError);
			};
			downloadTexture.StartRequest();
		}

		protected void DownloadImageFinished(Texture2D _image, string _error)
		{
			m_image = _image;
			if (DownloadImageFinishedEvent__BackingField != null)
			{
				DownloadImageFinishedEvent__BackingField(_image, _error);
			}
		}
	}
}

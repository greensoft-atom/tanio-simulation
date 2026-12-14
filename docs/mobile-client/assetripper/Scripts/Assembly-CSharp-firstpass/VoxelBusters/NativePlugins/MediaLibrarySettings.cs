using System;
using UnityEngine;

namespace VoxelBusters.NativePlugins;

[Serializable]
public class MediaLibrarySettings
{
	[Serializable]
	public class AndroidSettings
	{
		[SerializeField]
		[Tooltip("Youtube API key assigned to your application.")]
		private string m_youtubeAPIKey;

		[SerializeField]
		[Tooltip("If you set this to false, the images will be saved to default gallery. Else to app specific album.")]
		private bool m_saveToGallerySavesToAppFolder = true;

		internal string YoutubeAPIKey => m_youtubeAPIKey;

		internal bool SaveGalleryImagesToAppSpecificFolder => m_saveToGallerySavesToAppFolder;
	}

	[SerializeField]
	private AndroidSettings m_android = new AndroidSettings();

	internal AndroidSettings Android => m_android;
}

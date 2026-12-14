using System;
using UnityEngine;
using VoxelBusters.NativePlugins.Internal;

namespace VoxelBusters.NativePlugins;

[Serializable]
public class NotificationServiceSettings
{
	[Serializable]
	public class AndroidSettings
	{
		[SerializeField]
		[NotifyNPSettingsOnValueChange]
		[Tooltip("An array of sender IDs used to register physical device with GCM. Sender IDs are basically Google Project Numbers.")]
		private string[] m_senderIDs;

		private bool m_needsBigStyle;

		[SerializeField]
		[NotifyNPSettingsOnValueChange]
		[Tooltip("If enabled, device vibrates on receiving a notification.")]
		private bool m_allowVibration = true;

		[SerializeField]
		[NotifyNPSettingsOnValueChange]
		[Tooltip("The texture used as small icon in post Android L Devices.")]
		private Texture2D m_whiteSmallIcon;

		[SerializeField]
		[NotifyNPSettingsOnValueChange]
		[Tooltip("The texture used as small icon in pre Android L Devices.")]
		private Texture2D m_colouredSmallIcon;

		[Header("Payload Keys:")]
		[SerializeField]
		[Tooltip("The key used to capture ticker text property from the payload.")]
		private string m_tickerTextKey = "ticker_text";

		[SerializeField]
		[Tooltip("The key used to capture content text property from the payload.")]
		private string m_contentTextKey = "content_text";

		[SerializeField]
		[Tooltip("The key used to capture content title property from the payload.")]
		private string m_contentTitleKey = "content_title";

		[SerializeField]
		[Tooltip("The key used to capture user info dictionary from the payload.")]
		private string m_userInfoKey = "user_info";

		[SerializeField]
		[Tooltip("The key used to capture tag property from the payload.")]
		private string m_tagKey = "tag";

		internal string[] SenderIDList => m_senderIDs;

		internal bool NeedsBigStyle => m_needsBigStyle;

		internal bool AllowVibration => m_allowVibration;

		internal Texture2D WhiteSmallIcon => m_whiteSmallIcon;

		internal Texture2D ColouredSmallIcon => m_colouredSmallIcon;

		internal string TickerTextKey => m_tickerTextKey;

		internal string ContentTitleKey => m_contentTitleKey;

		internal string ContentTextKey => m_contentTextKey;

		internal string UserInfoKey => m_userInfoKey;

		internal string TagKey => m_tagKey;
	}

	[Serializable]
	public class iOSSettings
	{
		[SerializeField]
		[Tooltip("The key used to capture user info dictionary from the payload.")]
		private string m_userInfoKey = "user_info";

		internal string UserInfoKey => m_userInfoKey;
	}

	[SerializeField]
	private iOSSettings m_iOS = new iOSSettings();

	[SerializeField]
	private AndroidSettings m_android = new AndroidSettings();

	internal iOSSettings iOS => m_iOS;

	internal AndroidSettings Android => m_android;
}

using System;
using UnityEngine;
using UnityEngine.UI;

[Serializable]
public class ShopUnlock_Gui
{
	[Header("Panels")]
	public GameObject thisPanel;

	public GameObject unlockCamera;

	public GameObject shopPlayer;

	[Header("Canvas Groups")]
	public CanvasGroup thisCanvasGroup;

	[Header("Buttons")]
	public Button ok_Btn;
}
